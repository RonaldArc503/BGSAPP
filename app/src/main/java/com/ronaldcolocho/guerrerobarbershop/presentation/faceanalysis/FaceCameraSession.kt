package com.ronaldcolocho.guerrerobarbershop.presentation.faceanalysis

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.ronaldcolocho.guerrerobarbershop.data.face.FaceLandmarkerDataSource
import com.ronaldcolocho.guerrerobarbershop.domain.face.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** UI owns the session. Single executor serializes detector init, inference, capture and disposal. */
class FaceCameraSession(
    private val context: Context,
    private val previewView: PreviewView,
    private val owner: LifecycleOwner,
    private val onState: (FaceUiState) -> Unit
) {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = ContextCompat.getMainExecutor(context)
    private val debugBuild = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val closed = AtomicBoolean(false)
    private val failed = AtomicBoolean(false)
    private var detector: FaceLandmarkerDataSource? = null
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var cameraInfo: CameraInfo? = null
    private val cameraObserver = Observer<CameraState> {
        if (it.error != null) fail("La cámara está ocupada o no está disponible.")
    }
    private val validator = FaceValidator()
    private val geometryStabilizer = FaceGeometryStabilizer()
    private var lastFrame = 0L
    private var complete = false
    private var failures = 0
    private var candidateStatus: FaceStatus? = null
    private var candidateTime = 0L
    private var displayedStatus = FaceStatus.INITIALIZING
    private var lastStabilityLogAt = 0L

    fun start() {
        if (debugBuild) Log.d("FaceAnalysisFlow", "capturePipeline=stateflow-v2")
        executor.execute {
            try {
                detector = FaceLandmarkerDataSource(context.applicationContext)
                main.execute { if (!closed.get()) bindCamera() }
            } catch (_: Throwable) { fail("No pudimos iniciar el detector facial.") }
        }
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (closed.get()) return@addListener
            try {
                val cameraProvider = future.get()
                provider = cameraProvider
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    fail("Este dispositivo no tiene una cámara frontal disponible.")
                    return@addListener
                }
                val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val previewUseCase = Preview.Builder().setTargetRotation(rotation).build()
                val imageAnalysis = ImageAnalysis.Builder()
                    .setTargetRotation(rotation)
                    .setResolutionSelector(ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(android.util.Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build())
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                preview = previewUseCase
                analysis = imageAnalysis
                imageAnalysis.setAnalyzer(executor, ::analyze)
                previewUseCase.setSurfaceProvider(previewView.surfaceProvider)
                // Both use cases see the same sensor region, even with differing resolutions.
                val groupBuilder = UseCaseGroup.Builder()
                    .addUseCase(previewUseCase).addUseCase(imageAnalysis)
                previewView.viewPort?.let { groupBuilder.setViewPort(it) }
                val group = groupBuilder.build()
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, group)
                cameraInfo = camera.cameraInfo
                camera.cameraInfo.cameraState.observe(owner, cameraObserver)
            } catch (_: Throwable) { fail("No pudimos abrir la cámara. Intenta nuevamente.") }
        }, main)
    }

    private fun analyze(proxy: ImageProxy) {
        var raw: Bitmap? = null
        var upright: Bitmap? = null
        var stage = "frame"
        try {
            val now = SystemClock.elapsedRealtime()
            if (closed.get() || failed.get() || complete || now - lastFrame < 100) return
            lastFrame = now
            raw = proxy.toBitmap()
            val crop = proxy.cropRect
            upright = Bitmap.createBitmap(raw, crop.left, crop.top, crop.width(), crop.height(),
                Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) }, false)
            stage = "detect"
            val faces = requireNotNull(detector).detect(upright, now, proxy.imageInfo.rotationDegrees)
            failures = 0
            stage = "validate"
            val guidance = validator.evaluate(faces, now)
            logStability(guidance, now)
            val singleFace = faces.singleOrNull()
            if (guidance.progress == 0f) geometryStabilizer.reset()
            if (singleFace != null && guidance.status in setOf(FaceStatus.HOLD_STILL, FaceStatus.READY)) {
                geometryStabilizer.record(singleFace)
            }
            if (guidance.status == FaceStatus.READY && faces.size == 1) {
                // The analysis needs geometry only; retaining/copying a bitmap added memory work without being consumed.
                complete = true
                stage = "stabilize"
                val geometry = geometryStabilizer.stabilized() ?: faces.single()
                stage = "dispatch"
                if (debugBuild) Log.d("FaceAnalysisFlow", "READY -> CAPTURING captureStarted=true stateFlowDispatch=true")
                emit(FaceUiState(FaceStatus.CAPTURING, 1f, geometry))
                return
            } else {
                // Invalid frames disable capture immediately; message changes are debounced.
                if (candidateStatus != guidance.status) {
                    candidateStatus = guidance.status
                    candidateTime = now
                }
                if (guidance.status == FaceStatus.READY || displayedStatus == FaceStatus.READY ||
                    now - candidateTime >= 180 || displayedStatus == FaceStatus.INITIALIZING) {
                    displayedStatus = guidance.status
                }
                emit(FaceUiState(displayedStatus, guidance.progress, faces.singleOrNull()))
            }
        } catch (error: Exception) {
            if (debugBuild) Log.e("FaceAnalysisFlow", "ERROR stage=$stage exception=${error.javaClass.simpleName}", error)
            validator.reset()
            failures++
            if (failures >= 3) fail("No pudimos procesar la cámara. Intenta nuevamente.")
            else emit(FaceUiState(FaceStatus.HOLD_STILL))
        } catch (error: OutOfMemoryError) {
            if (debugBuild) Log.e("FaceAnalysisFlow", "ERROR stage=$stage exception=OutOfMemoryError", error)
            fail("No hay memoria suficiente para procesar la cámara.")
        } finally {
            if (upright !== raw) upright?.recycle()
            raw?.recycle()
            proxy.close()
        }
    }

    private fun emit(state: FaceUiState) = main.execute {
        if (!closed.get() && (!failed.get() || state.status == FaceStatus.ERROR)) onState(state)
    }
    private fun logStability(guidance: FaceGuidance, now: Long) {
        if (!debugBuild || now - lastStabilityLogAt < 250) return
        lastStabilityLogAt = now
        val d = guidance.diagnostics ?: return
        fun Float.logValue() = if (isFinite()) String.format(java.util.Locale.US, "%.2f", this) else "n/a"
        Log.d("FaceStability", "state=${d.state} faceCount=${d.faceCount} centered=${d.centered} sizeValid=${d.sizeValid} " +
            "poseValid=${d.poseValid} yaw=${d.yaw.logValue()} pitch=${d.pitch.logValue()} roll=${d.roll.logValue()} " +
            "expressionScore=${d.expressionScore.logValue()} " +
            "motionScore=${d.motionScore.logValue()} motionThreshold=${d.motionThreshold.logValue()} " +
            "stableFrames=${d.stableFrames} requiredStableFrames=${d.requiredStableFrames} " +
            "stableDurationMs=${d.stableDurationMs} requiredDurationMs=${d.requiredDurationMs} " +
            "qualityScore=${d.qualityScore.logValue()} ready=${d.ready} resetReason=${d.resetReason}")
    }
    private fun fail(message: String) {
        if (failed.compareAndSet(false, true)) emit(FaceUiState(FaceStatus.ERROR, error = message))
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        analysis?.clearAnalyzer()
        cameraInfo?.cameraState?.removeObserver(cameraObserver)
        preview?.let { provider?.unbind(it) }
        analysis?.let { provider?.unbind(it) }
        executor.execute {
            try { detector?.close() } finally {
                detector = null
                validator.reset()
                geometryStabilizer.reset()
            }
        }
        executor.shutdown()
    }
}
