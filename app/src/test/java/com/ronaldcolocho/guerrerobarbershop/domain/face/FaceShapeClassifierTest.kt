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
        FaceShape.OVAL -> measurements(1.34f, .92f, .77f, .70f, 124f, temple = .93f, upperJaw = .84f)
        FaceShape.ROUND -> measurements(1.14f, .93f, .81f, .77f, 131f, temple = .94f, upperJaw = .87f)
        FaceShape.SQUARE -> measurements(1.18f, .96f, .91f, .85f, 114f, temple = .97f, upperJaw = .94f)
        FaceShape.OBLONG -> measurements(1.48f, .95f, .89f, .83f, 115f, temple = .96f, upperJaw = .93f)
        FaceShape.HEART -> measurements(1.34f, 1.00f, .68f, .59f, 122f, temple = .98f, upperJaw = .76f)
        FaceShape.DIAMOND -> measurements(1.36f, .81f, .70f, .58f, 121f, temple = .85f, upperJaw = .78f)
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
        val result = classifier.classify(measurements(1.41f, .95f, .83f, .76f, 118f))
        assertEquals(FaceShape.UNDETERMINED, result.shape)
    }
    @Test fun roundSquareBoundaryIsNotForced() {
        val result = classifier.classify(measurements(1.16f, .95f, .86f, .81f, 123f))
        assertEquals(FaceShape.UNDETERMINED, result.shape)
    }
    @Test fun realisticOvalAndSquareFacesDoNotFallIntoRound() {
        val oval = measurements(1.28f, .93f, .78f, .70f, 122f, temple = .94f, upperJaw = .85f)
        assertEquals(FaceShape.OVAL, classifier.classify(oval).shape)

        val square = measurements(1.18f, .96f, .90f, .84f, 114f, temple = .97f, upperJaw = .94f)
        assertEquals(FaceShape.SQUARE, classifier.classify(square).shape)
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
