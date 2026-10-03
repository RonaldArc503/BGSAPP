package com.ronaldcolocho.guerrerobarbershop.data.face

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.ronaldcolocho.guerrerobarbershop.domain.face.*
import kotlin.math.*

/** Created, used and closed on the same serial camera executor. */
class FaceLandmarkerDataSource(context: Context) : AutoCloseable {
    private val detector = FaceLandmarker.createFromOptions(context,
        FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumFaces(2)
            .setMinFaceDetectionConfidence(.6f)
            .setMinFacePresenceConfidence(.6f)
            .setMinTrackingConfidence(.6f)
            .setOutputFaceBlendshapes(true)
            .setOutputFacialTransformationMatrixes(true)
            .build())

    fun detect(bitmap: Bitmap, time: Long, rotation: Int): List<FaceGeometry> {
        val image = BitmapImageBuilder(bitmap).build()
        try {
            val result = detector.detectForVideo(image, time)
            val matrices = result.facialTransformationMatrixes().orElse(emptyList())
            val blendshapes = result.faceBlendshapes().orElse(emptyList())
            return result.faceLandmarks().mapIndexed { index, external ->
                val points = external.map { Landmark(it.x(), it.y(), it.z()) }
                val matrix = matrices.getOrNull(index)
                    ?: throw IllegalStateException("Pose unavailable")
                val expressiveNames = setOf(
                    "jawOpen", "mouthSmileLeft", "mouthSmileRight", "mouthPucker",
                    "mouthFrownLeft", "mouthFrownRight", "browInnerUp"
                )
                val expressionScore = blendshapes.getOrNull(index).orEmpty()
                    .filter { it.categoryName() in expressiveNames }
                    .maxOfOrNull { it.score() } ?: 0f
                // MediaPipe pose matrix is column-major. Store angles in degrees.
                FaceGeometry(points,
                    FaceBox(points.minOf { it.x }, points.minOf { it.y },
                        points.maxOf { it.x }, points.maxOf { it.y }),
                    poseFromMatrix(matrix),
                    bitmap.width, bitmap.height, time, rotation, expressionScore)
            }
        } finally { image.close() }
    }
    override fun close() = detector.close()
}
