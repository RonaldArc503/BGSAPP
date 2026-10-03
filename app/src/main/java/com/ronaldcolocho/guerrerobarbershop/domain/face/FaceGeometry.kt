package com.ronaldcolocho.guerrerobarbershop.domain.face

import kotlin.math.*

data class Landmark(val x: Float, val y: Float, val z: Float)
data class FaceBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}
data class FacePose(val yaw: Float, val pitch: Float, val roll: Float)
data class FaceGeometry(
    val landmarks: List<Landmark>, val box: FaceBox, val pose: FacePose,
    val frameWidth: Int, val frameHeight: Int, val timestampMs: Long,
    val rotationDegrees: Int,
    /** Maximum expressive blendshape used only as a capture-quality gate. */
    val expressionScore: Float = 0f
)
enum class FaceStatus {
    INITIALIZING, NO_FACE, MULTIPLE_FACES, TOO_FAR, TOO_CLOSE,
    MOVE_LEFT, MOVE_RIGHT, MOVE_UP, MOVE_DOWN, LOOK_STRAIGHT, RELAX_EXPRESSION,
    HOLD_STILL, READY, CAPTURING, ANALYZING, CAPTURED, ERROR
}
enum class StabilityResetReason { NONE, NO_FACE, MULTIPLE_FACES, CENTER, SIZE, YAW, PITCH, ROLL, EXPRESSION, MOTION, LANDMARKS, TIME_GAP }

/** Debuggable snapshot of the validator's current decision; it contains no image or landmark data. */
data class FaceStabilityDiagnostics(
    val state: FaceStatus,
    val faceCount: Int,
    val centered: Boolean,
    val sizeValid: Boolean,
    val poseValid: Boolean,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    val expressionScore: Float,
    val motionScore: Float,
    val motionThreshold: Float,
    val stableFrames: Int,
    val requiredStableFrames: Int,
    val stableDurationMs: Long,
    val requiredDurationMs: Long,
    val qualityScore: Float,
    val ready: Boolean,
    val resetReason: StabilityResetReason
)
data class FaceGuidance(
    val status: FaceStatus,
    val progress: Float = 0f,
    val diagnostics: FaceStabilityDiagnostics? = null
)

/**
 * A short in-memory buffer used only after FaceValidator accepts a single, centred face.
 * Averaging normalized coordinates reduces landmark jitter without retaining images or
 * running classification on preview frames. A new stability window discards old samples.
 */
class FaceGeometryStabilizer(private val maxSamples: Int = 5) {
    private val samples = ArrayDeque<FaceGeometry>()
    init { require(maxSamples >= 3) }
    fun reset() = samples.clear()
    fun record(face: FaceGeometry) {
        if (samples.isNotEmpty() && samples.first().landmarks.size != face.landmarks.size) reset()
        samples.addLast(face)
        while (samples.size > maxSamples) samples.removeFirst()
    }
    fun stabilized(): FaceGeometry? {
        val source = samples.toList()
        if (source.size < 3 || source.any { it.landmarks.isEmpty() }) return source.lastOrNull()
        val latest = source.last()
        fun mean(value: (FaceGeometry) -> Float) = source.sumOf { value(it).toDouble() }.toFloat() / source.size
        val landmarks = latest.landmarks.indices.map { index -> Landmark(
            mean { it.landmarks[index].x }, mean { it.landmarks[index].y }, mean { it.landmarks[index].z }
        ) }
        return latest.copy(
            landmarks = landmarks,
            box = FaceBox(mean { it.box.left }, mean { it.box.top }, mean { it.box.right }, mean { it.box.bottom }),
            pose = FacePose(mean { it.pose.yaw }, mean { it.pose.pitch }, mean { it.pose.roll }),
            expressionScore = mean { it.expressionScore }
        )
    }
}

/** Coordinates are upright and unmirrored, relative to the shared CameraX viewport. */
class FaceValidator(private val expressionThreshold: Float? = null) {
    companion object {
        private const val REQUIRED_DURATION_MS = 700L
        private const val MAX_FRAME_GAP_MS = 350L
        private const val EXPECTED_FRAME_INTERVAL_MS = 100L
        private const val MOTION_THRESHOLD = 1f
        private const val MAX_YAW_DEGREES = 12f
        private const val MAX_PITCH_DEGREES = 12f
        private const val MAX_ROLL_DEGREES = 10f
    }
    private var stableSince: Long? = null
    private var anchor: FaceGeometry? = null
    private var lastTime = -1L
    private var stableFrames = 0
    fun reset() { stableSince = null; anchor = null; lastTime = -1L; stableFrames = 0 }
    fun evaluate(faces: List<FaceGeometry>, now: Long): FaceGuidance {
        val face = faces.singleOrNull()
        val centered = face?.let { it.box.cx >= .40f && it.box.cx <= .60f && it.box.cy >= .39f && it.box.cy <= .61f } ?: false
        val sizeValid = face?.let { it.box.height >= .36f && it.box.height <= .82f && it.box.width >= .23f && it.box.width <= .85f } ?: false
        val poseValid = face?.let {
            abs(it.pose.yaw) <= MAX_YAW_DEGREES && abs(it.pose.pitch) <= MAX_PITCH_DEGREES && abs(it.pose.roll) <= MAX_ROLL_DEGREES
        } ?: false
        val invalid: Pair<FaceStatus, StabilityResetReason>? = when {
            faces.isEmpty() -> FaceStatus.NO_FACE to StabilityResetReason.NO_FACE
            faces.size > 1 -> FaceStatus.MULTIPLE_FACES to StabilityResetReason.MULTIPLE_FACES
            face == null -> FaceStatus.NO_FACE to StabilityResetReason.NO_FACE
            !sizeValid && (face.box.height < .36f || face.box.width < .23f) -> FaceStatus.TOO_FAR to StabilityResetReason.SIZE
            !sizeValid -> FaceStatus.TOO_CLOSE to StabilityResetReason.SIZE
            face.box.cx < .40f -> FaceStatus.MOVE_LEFT to StabilityResetReason.CENTER // Preview mirrors only drawing coordinates.
            face.box.cx > .60f -> FaceStatus.MOVE_RIGHT to StabilityResetReason.CENTER
            face.box.cy < .39f -> FaceStatus.MOVE_DOWN to StabilityResetReason.CENTER
            face.box.cy > .61f -> FaceStatus.MOVE_UP to StabilityResetReason.CENTER
            abs(face.pose.yaw) > MAX_YAW_DEGREES -> FaceStatus.LOOK_STRAIGHT to StabilityResetReason.YAW
            abs(face.pose.pitch) > MAX_PITCH_DEGREES -> FaceStatus.LOOK_STRAIGHT to StabilityResetReason.PITCH
            abs(face.pose.roll) > MAX_ROLL_DEGREES -> FaceStatus.LOOK_STRAIGHT to StabilityResetReason.ROLL
            expressionThreshold != null && face.expressionScore > expressionThreshold ->
                FaceStatus.RELAX_EXPRESSION to StabilityResetReason.EXPRESSION
            else -> null
        }
        if (invalid != null) {
            val (status, reason) = invalid
            reset()
            return guidance(status, faces.size, centered, sizeValid, poseValid, face, 0f, 0L, reason)
        }
        val current = requireNotNull(face)
        val previous = anchor
        val motionScore = previous?.let {
            maxOf(
                abs(current.box.cx - it.box.cx) / .025f, abs(current.box.cy - it.box.cy) / .025f,
                abs(current.box.height - it.box.height) / .035f, abs(current.pose.yaw - it.pose.yaw) / 5f,
                abs(current.pose.pitch - it.pose.pitch) / 5f, abs(current.pose.roll - it.pose.roll) / 5f
            )
        } ?: 0f
        val timeGap = now - lastTime > MAX_FRAME_GAP_MS || now <= lastTime
        val moved = motionScore > MOTION_THRESHOLD
        val resetReason = when {
            stableSince == null -> StabilityResetReason.NONE
            timeGap -> StabilityResetReason.TIME_GAP
            moved -> StabilityResetReason.MOTION
            else -> StabilityResetReason.NONE
        }
        if (stableSince == null || timeGap || moved) {
            stableSince = now
            anchor = current
            stableFrames = 1
        } else {
            stableFrames++
        }
        lastTime = now
        val duration = now - requireNotNull(stableSince)
        val progress = (duration / REQUIRED_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        val status = if (progress >= 1) FaceStatus.READY else FaceStatus.HOLD_STILL
        return guidance(status, faces.size, centered, sizeValid, poseValid, current, motionScore, duration, resetReason)
            .copy(progress = progress)
    }
    private fun guidance(
        status: FaceStatus, faceCount: Int, centered: Boolean, sizeValid: Boolean, poseValid: Boolean,
        face: FaceGeometry?, motionScore: Float, duration: Long, resetReason: StabilityResetReason
    ): FaceGuidance {
        val ready = status == FaceStatus.READY
        val quality = if (centered && sizeValid && poseValid) (1f - motionScore).coerceIn(0f, 1f) else 0f
        return FaceGuidance(status, diagnostics = FaceStabilityDiagnostics(
            state = status, faceCount = faceCount, centered = centered, sizeValid = sizeValid, poseValid = poseValid,
            yaw = face?.pose?.yaw ?: Float.NaN, pitch = face?.pose?.pitch ?: Float.NaN, roll = face?.pose?.roll ?: Float.NaN,
            expressionScore = face?.expressionScore ?: Float.NaN,
            motionScore = motionScore, motionThreshold = MOTION_THRESHOLD, stableFrames = stableFrames,
            requiredStableFrames = (REQUIRED_DURATION_MS / EXPECTED_FRAME_INTERVAL_MS).toInt(),
            stableDurationMs = duration, requiredDurationMs = REQUIRED_DURATION_MS, qualityScore = quality,
            ready = ready, resetReason = resetReason
        ))
    }
}

/** Mirror only for display: geometry retained for 5B is never mirrored. */
fun previewPoint(point: Landmark): Pair<Float, Float> = (1f - point.x) to point.y

/** Remove uniform scale before extracting Euler angles from a column-major pose matrix. */
fun poseFromMatrix(matrix: FloatArray): FacePose {
    require(matrix.size == 16 && matrix.all { it.isFinite() })
    val scale = sqrt(matrix[0]*matrix[0] + matrix[1]*matrix[1] + matrix[2]*matrix[2])
    require(scale > .0001f)
    val yaw = asin((-matrix[2] / scale).coerceIn(-1f, 1f))
    val pitch = atan2(matrix[6], matrix[10])
    val roll = atan2(matrix[1], matrix[0])
    return FacePose(Math.toDegrees(yaw.toDouble()).toFloat(),
        Math.toDegrees(pitch.toDouble()).toFloat(), Math.toDegrees(roll.toDouble()).toFloat())
}
