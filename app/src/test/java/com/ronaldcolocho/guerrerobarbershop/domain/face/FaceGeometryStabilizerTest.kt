package com.ronaldcolocho.guerrerobarbershop.domain.face

import org.junit.Assert.assertEquals
import org.junit.Test

class FaceGeometryStabilizerTest {
    private fun face(x: Float) = FaceGeometry(
        landmarks = listOf(Landmark(x, .5f, 0f), Landmark(.5f, .6f, 0f)),
        box = FaceBox(x, .2f, x + .4f, .8f), pose = FacePose(x * 10f, 0f, 0f),
        frameWidth = 480, frameHeight = 640, timestampMs = 0L, rotationDegrees = 0
    )
    @Test fun averagesStableWindowInsteadOfUsingOneJitteryLandmark() {
        val stabilizer = FaceGeometryStabilizer(3)
        listOf(.48f, .52f, .50f).forEach { stabilizer.record(face(it)) }
        val result = stabilizer.stabilized()!!
        assertEquals(.50f, result.landmarks[0].x, .001f)
        assertEquals(.50f, result.box.left, .001f)
    }
    @Test fun resetDoesNotMixSeparateCaptures() {
        val stabilizer = FaceGeometryStabilizer(3)
        repeat(3) { stabilizer.record(face(.4f)) }
        stabilizer.reset()
        stabilizer.record(face(.6f))
        assertEquals(.6f, stabilizer.stabilized()!!.landmarks[0].x, .001f)
    }
}
