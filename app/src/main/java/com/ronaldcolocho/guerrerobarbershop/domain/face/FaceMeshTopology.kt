package com.ronaldcolocho.guerrerobarbershop.domain.face

/** Selected MediaPipe Face Mesh connections used for a readable geometry overlay. */
object FaceMeshTopology {
    val faceOval = listOf(
        10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
        397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
        172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109, 10
    )

    val rightEye = listOf(33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246, 33)
    val leftEye = listOf(263, 249, 390, 373, 374, 380, 381, 382, 362, 398, 384, 385, 386, 387, 388, 466, 263)
    val rightEyebrow = listOf(46, 53, 52, 65, 55, 70, 63, 105, 66, 107)
    val leftEyebrow = listOf(276, 283, 282, 295, 285, 300, 293, 334, 296, 336)
    val nose = listOf(168, 6, 197, 195, 5, 4, 1, 19, 94, 2)
    val symmetryAxis = listOf(10, 151, 9, 8, 168, 6, 197, 195, 5, 4, 1, 2, 164, 0, 17, 18, 200, 199, 175, 152)

    /** From upper contour to lower jaw; each pair represents one facial width band. */
    val measurementPairs = listOf(
        54 to 284,
        127 to 356,
        234 to 454,
        132 to 361,
        172 to 397,
        149 to 378
    )
}
