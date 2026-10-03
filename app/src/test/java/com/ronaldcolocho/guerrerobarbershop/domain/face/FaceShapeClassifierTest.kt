package com.ronaldcolocho.guerrerobarbershop.domain.face

import org.junit.Assert.*
import org.junit.Test

class FaceShapeClassifierTest {
    private val classifier = FaceShapeClassifier()
    private fun measurements(
        length: Float, forehead: Float, jaw: Float, chin: Float, angle: Float,
        temple: Float = forehead, upperJaw: Float = jaw, asymmetry: Float = 0f
    ) = FaceMeasurements(length, forehead, 1f, jaw, angle, chin * jaw, temple, upperJaw, asymmetry)
    private fun prototype(shape: FaceShape) = when (shape) {
        FaceShape.OVAL -> measurements(1.45f, .93f, .80f, .72f, 118f, temple=.93f, upperJaw=.86f)
        FaceShape.ROUND -> measurements(1.18f, .94f, .82f, .78f, 130f, temple=.94f, upperJaw=.88f)
        FaceShape.SQUARE -> measurements(1.22f, .98f, .94f, .88f, 105f, temple=.98f, upperJaw=.96f)
        FaceShape.OBLONG -> measurements(1.68f, .97f, .93f, .86f, 112f, temple=.97f, upperJaw=.96f)
        FaceShape.HEART -> measurements(1.40f, 1.05f, .68f, .58f, 120f, temple=1f, upperJaw=.78f)
        FaceShape.DIAMOND -> measurements(1.45f, .82f, .70f, .60f, 118f, temple=.86f, upperJaw=.82f)
        FaceShape.UNDETERMINED -> error("not a prototype")
    }
    @Test fun typicalShapesClassifyFromSyntheticMeasurements() {
        FaceShape.entries.filter { it != FaceShape.UNDETERMINED }.forEach { shape ->
            val result = classifier.classify(prototype(shape))
            assertEquals(shape, result.shape)
            assertTrue(result.confidence > .28f)
            assertTrue(result.scores.getValue(shape) >= .99f)
        }
    }
    @Test fun ovalOblongBoundaryIsNotForced() {
        val result = classifier.classify(measurements(1.56f, .95f, .86f, .79f, 115f))
        assertEquals(FaceShape.UNDETERMINED, result.shape)
    }
    @Test fun roundSquareBoundaryIsNotForced() {
        val result = classifier.classify(measurements(1.18f, .96f, .88f, .83f, 117f))
        assertEquals(FaceShape.UNDETERMINED, result.shape)
    }
    @Test fun shortFaceWithStrongTaperIsNotForcedToRound() {
        val tapered = measurements(1.20f, 1.04f, .68f, .58f, 120f, temple = 1f, upperJaw = .78f)
        assertNotEquals(FaceShape.ROUND, classifier.classify(tapered).shape)
    }
    @Test fun wideJawRemainsSquareEvenWithVisibleAsymmetry() {
        val square = measurements(1.22f, .98f, .94f, .88f, 105f, temple = .98f, upperJaw = .96f, asymmetry = .14f)
        assertEquals(FaceShape.SQUARE, classifier.classify(square).shape)
    }
    @Test fun invalidValuesProduceSafeUndeterminedResult() {
        val invalid = FaceMeasurements(Float.NaN, 1f, 1f, 1f, 110f, 1f)
        val result = classifier.classify(invalid)
        assertEquals(FaceShape.UNDETERMINED, result.shape)
        assertTrue(result.scores.isEmpty())
    }
    @Test fun missingLandmarksProduceSafeUndeterminedResult() {
        val face = FaceGeometry(emptyList(), FaceBox(0f, 0f, 1f, 1f), FacePose(0f, 0f, 0f), 480, 640, 0, 0)
        assertEquals(FaceShape.UNDETERMINED, classifier.classify(face).shape)
    }
}
