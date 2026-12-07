package com.ronaldcolocho.guerrerobarbershop.facefilter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceProportionsTest {
    private val classifier = FaceProportionsClassifier()
    private fun sample(length: Float, forehead: Float, temples: Float, jaw: Float,
                       chinRatio: Float, angle: Float) = FaceProportions(
        length = length, forehead = forehead, temples = temples, cheeks = 1f,
        jaw = jaw, chin = jaw * chinRatio, jawAngle = angle, asymmetry = .02f
    )

    @Test fun representativeShapesAreIndependentOfCamera() {
        val cases = listOf(
            FaceMorphology.ROUND to sample(1.12f, .92f, .93f, .80f, .76f, 128f),
            FaceMorphology.OVAL to sample(1.49f, .91f, .93f, .76f, .69f, 121f),
            FaceMorphology.SQUARE to sample(1.24f, .96f, .99f, .95f, .87f, 109f),
            FaceMorphology.RECTANGULAR to sample(1.62f, .95f, .97f, .90f, .82f, 115f),
            FaceMorphology.TRIANGULAR to sample(1.31f, .78f, .83f, 1.00f, .82f, 113f),
            FaceMorphology.HEART to sample(1.43f, 1.03f, .99f, .64f, .59f, 122f),
            FaceMorphology.DIAMOND to sample(1.40f, .76f, .82f, .68f, .56f, 121f)
        )
        cases.forEach { (expected, measurements) ->
            val actual = classifier.classify(measurements)
            assertEquals("Expected $expected; score=${actual.confidence}", expected, actual.shape)
            assertTrue(actual.confidence > .27f)
        }
    }

    @Test fun anOvalWithNarrowJawDoesNotFallIntoRound() {
        val result = classifier.classify(sample(1.39f, .94f, .95f, .79f, .71f, 119f))
        assertEquals(FaceMorphology.OVAL, result.shape)
    }

    @Test fun incompleteImplausibleAndAmbiguousMeasurementsStayUnknown() {
        assertEquals(FaceMorphology.UNKNOWN, classifier.classify(null).shape)
        assertEquals(FaceMorphology.UNKNOWN,
            classifier.classify(sample(1.2f, .94f, .95f, .81f, .77f, 130f)
                .copy(cheeks = 0f)).shape)
        assertEquals(FaceMorphology.UNKNOWN,
            classifier.classify(sample(1.23f, .94f, .95f, .81f, .75f, 127f)).shape)
    }

    @Test fun realisticOvalAndSquareFacesDoNotFallIntoRound() {
        val oval = classifier.classify(sample(1.28f, .91f, .92f, .78f, .71f, 125f))
        assertEquals(FaceMorphology.OVAL, oval.shape)

        val square = classifier.classify(sample(1.18f, .95f, .95f, .89f, .82f, 116f))
        assertEquals(FaceMorphology.SQUARE, square.shape)
    }

    @Test fun stableWindowNeedsSeveralCoherentFramesAndResetsOnJumps() {
        val stable = StableProportions()
        val oval = sample(1.43f, .93f, .94f, .78f, .70f, 118f)
        for (time in 0L..800L step 200L) assertNull(stable.observe(time, oval))
        assertEquals(FaceMorphology.OVAL,
            classifier.classify(stable.observe(1000L, oval)).shape)
        assertNull(stable.observe(1200L, oval.copy(length = 1.10f)))
        assertTrue(stable.progress < .25f)
        stable.reset()
        assertEquals(0f, stable.progress)
    }

    @Test fun extractorRejectsMissingLandmarksAndUsesImageAspect() {
        val extractor = FaceProportionsExtractor()
        assertNull(extractor.extract(emptyList(), 1f))
        assertNull(extractor.extract(List(478) { TrackedLandmark(Float.NaN, .5f, 0f) }, 1f))
        assertNull(extractor.extract(List(478) { TrackedLandmark(.5f, .5f, 0f) }, 0f))

        val points = MutableList(478) { TrackedLandmark(.5f, .5f, 0f) }
        fun put(index: Int, x: Float, y: Float) { points[index] = TrackedLandmark(x, y, 0f) }
        put(10, .5f, .2f); put(152, .5f, .8f)
        put(234, .29f, .5f); put(454, .71f, .5f)
        put(93, .30f, .5f); put(323, .70f, .5f)
        put(54, .305f, .32f); put(284, .695f, .32f)
        put(103, .305f, .34f); put(332, .695f, .34f)
        put(127, .303f, .38f); put(356, .697f, .38f)
        put(172, .336f, .68f); put(397, .664f, .68f)
        put(149, .385f, .73f); put(378, .615f, .73f)
        val normal = requireNotNull(extractor.extract(points, 1f))
        assertEquals(1.43f, normal.lengthRatio, .01f)
        assertEquals(.93f, normal.foreheadRatio, .01f)
        assertEquals(.78f, normal.jawRatio, .01f)
        val narrowFrame = points.map { it.copy(x = .5f + (it.x - .5f) / .6f) }
        val corrected = requireNotNull(extractor.extract(narrowFrame, .6f))
        assertEquals(normal.lengthRatio, corrected.lengthRatio, .001f)
        assertEquals(normal.jawRatio, corrected.jawRatio, .001f)
    }
}
