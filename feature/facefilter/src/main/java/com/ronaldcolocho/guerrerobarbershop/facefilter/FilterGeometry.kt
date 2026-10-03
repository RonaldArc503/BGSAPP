package com.ronaldcolocho.guerrerobarbershop.facefilter

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

internal object FilterGeometry {
    const val TRACKING_TIMEOUT_MS = 600L
    fun isRecent(frame: HeadTrackingFrame?, nowMs: Long): Boolean =
        frame != null && nowMs - frame.timestampMs in 0..TRACKING_TIMEOUT_MS
    fun isFrontal(pose: HeadPose): Boolean =
        abs(pose.yawDegrees) < 15f && abs(pose.pitchDegrees) < 15f && abs(pose.rollDegrees) < 12f

    /** MediaPipe column-major matrix, evaluated before any smoothing. */
    fun pose(matrix: FloatArray?): HeadPose {
        val invalid = HeadPose(Float.NaN, Float.NaN, Float.NaN)
        if (matrix == null || matrix.size != 16 || matrix.any { !it.isFinite() }) return invalid
        val scale = sqrt(matrix[0]*matrix[0] + matrix[1]*matrix[1] + matrix[2]*matrix[2])
        if (scale < .0001f) return invalid
        return HeadPose(
            yawDegrees = Math.toDegrees(asin((-matrix[2]/scale).coerceIn(-1f,1f)).toDouble()).toFloat(),
            pitchDegrees = Math.toDegrees(atan2(matrix[6],matrix[10]).toDouble()).toFloat(),
            rollDegrees = Math.toDegrees(atan2(matrix[1],matrix[0]).toDouble()).toFloat()
        )
    }
}
