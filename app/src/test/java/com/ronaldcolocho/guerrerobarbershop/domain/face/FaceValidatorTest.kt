package com.ronaldcolocho.guerrerobarbershop.domain.face

import org.junit.Assert.*
import org.junit.Test

class FaceValidatorTest {
    private fun face(cx: Float = .5f, cy: Float = .5f, width: Float = .45f,
        height: Float = .60f, pose: FacePose = FacePose(0f, 0f, 0f)) =
        FaceGeometry(emptyList(), FaceBox(cx-width/2, cy-height/2, cx+width/2, cy+height/2),
            pose, 480, 640, 0, 90)
    private fun status(vararg faces: FaceGeometry) = FaceValidator().evaluate(faces.toList(), 1000).status

    @Test fun expressiveFaceMustRelaxBeforeStabilityStarts() {
        val expressive = face(0.5f, 0.5f, 0.5f, 0.5f).copy(expressionScore = .8f)
        val validator = FaceValidator(expressionThreshold = .55f)
        assertEquals(FaceStatus.RELAX_EXPRESSION, validator.evaluate(listOf(expressive), 1000).status)
    }

    @Test fun noFace() { assertEquals(FaceStatus.NO_FACE, status()) }
    @Test fun multipleFaces() { assertEquals(FaceStatus.MULTIPLE_FACES, status(face(), face())) }
    @Test fun tooSmall() { assertEquals(FaceStatus.TOO_FAR, status(face(width=.15f, height=.2f))) }
    @Test fun tooLarge() { assertEquals(FaceStatus.TOO_CLOSE, status(face(height=.9f))) }
    @Test fun leftInUnmirroredFrameGuidesLeftInPreview() { assertEquals(FaceStatus.MOVE_LEFT, status(face(cx=.3f))) }
    @Test fun rightInUnmirroredFrameGuidesRightInPreview() { assertEquals(FaceStatus.MOVE_RIGHT, status(face(cx=.7f))) }
    @Test fun above() { assertEquals(FaceStatus.MOVE_DOWN, status(face(cy=.3f))) }
    @Test fun below() { assertEquals(FaceStatus.MOVE_UP, status(face(cy=.7f))) }
    @Test fun orientation() {
        listOf(FacePose(22f,0f,0f), FacePose(0f,22f,0f), FacePose(0f,0f,16f)).forEach {
            assertEquals(FaceStatus.LOOK_STRAIGHT, status(face(pose=it)))
        }
    }
    @Test fun validNeedsStability() { assertEquals(FaceStatus.HOLD_STILL, status(face())) }
    @Test fun insufficientTime() {
        val validator = FaceValidator()
        for (time in 0L..500L step 100) assertEquals(FaceStatus.HOLD_STILL, validator.evaluate(listOf(face()), time).status)
    }
    @Test fun readyAfter700Milliseconds() {
        val validator = FaceValidator()
        for (time in 0L..600L step 100) validator.evaluate(listOf(face()), time)
        assertEquals(FaceStatus.READY, validator.evaluate(listOf(face()), 700).status)
    }
    @Test fun droppedFramesResetStability() {
        val validator = FaceValidator()
        validator.evaluate(listOf(face()), 0)
        assertEquals(FaceStatus.HOLD_STILL, validator.evaluate(listOf(face()), 1000).status)
    }
    @Test fun motionResetsStability() {
        val validator = FaceValidator()
        for (time in 0L..600L step 100) validator.evaluate(listOf(face()), time)
        assertEquals(0f, validator.evaluate(listOf(face(cx=.55f)), 700).progress, .001f)
    }
    @Test fun diagnosticsExposeMotionResetWithoutChangingThresholds() {
        val validator = FaceValidator()
        validator.evaluate(listOf(face()), 0)
        val result = validator.evaluate(listOf(face(cx=.55f)), 100)
        assertEquals(StabilityResetReason.MOTION, result.diagnostics!!.resetReason)
        assertEquals(1, result.diagnostics!!.stableFrames)
        assertEquals(0L, result.diagnostics!!.stableDurationMs)
        assertEquals(1f, result.diagnostics!!.motionThreshold, .001f)
    }
    @Test fun diagnosticsExposeTimeGapReset() {
        val validator = FaceValidator()
        validator.evaluate(listOf(face()), 0)
        val result = validator.evaluate(listOf(face()), 1000)
        assertEquals(StabilityResetReason.TIME_GAP, result.diagnostics!!.resetReason)
        assertEquals(0L, result.diagnostics!!.stableDurationMs)
    }
    @Test fun invalidFrameRevokesReady() {
        val validator = FaceValidator()
        for (time in 0L..700L step 100) validator.evaluate(listOf(face()), time)
        assertEquals(FaceStatus.NO_FACE, validator.evaluate(emptyList(), 800).status)
        assertEquals(FaceStatus.HOLD_STILL, validator.evaluate(listOf(face()), 900).status)
    }
    @Test fun mirrorAppliedExactlyOnce() {
        val point = previewPoint(Landmark(.2f,.35f,0f))
        assertEquals(.8f, point.first, .001f)
        assertEquals(.35f, point.second, .001f)
    }
    @Test fun poseIgnoresScale() {
        // 30 degree yaw and uniform scale 2, column-major.
        val pose = poseFromMatrix(floatArrayOf(1.7320508f,0f,-1f,0f,
            0f,2f,0f,0f,1f,0f,1.7320508f,0f,0f,0f,0f,1f))
        assertEquals(30f, pose.yaw, .01f)
        assertEquals(0f, pose.pitch, .01f)
        assertEquals(0f, pose.roll, .01f)
    }
}
