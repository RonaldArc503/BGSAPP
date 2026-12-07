package com.ronaldcolocho.guerrerobarbershop.facefilter

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class RecommendationTest {
    private fun points(aspect: Float = 1f): List<TrackedLandmark> = MutableList(478) { TrackedLandmark(.5f, .5f, 0f) }.apply {
        this[234]=TrackedLandmark(.5f-.15f/aspect,.5f,0f)
        this[454]=TrackedLandmark(.5f+.15f/aspect,.5f,0f)
        this[10]=TrackedLandmark(.5f,.326f,0f)
        this[152]=TrackedLandmark(.5f,.674f,0f)
        this[127]=TrackedLandmark(.5f-.135f/aspect,.36f,0f)
        this[356]=TrackedLandmark(.5f+.135f/aspect,.36f,0f)
        this[172]=TrackedLandmark(.5f-.12f/aspect,.60f,0f)
        this[397]=TrackedLandmark(.5f+.12f/aspect,.60f,0f)
    }

    @Test fun everyShapeShowsOnlyCompatibleUniquePhotos() {
        for (shape in FaceMorphology.entries.filter { it != FaceMorphology.UNKNOWN }) {
            val photos = HaircutPhotoCatalog.forShape(shape)
            assertTrue("Too few photos for $shape", photos.size >= 3)
            assertTrue(photos.all { shape in it.recommendedFor })
            assertEquals(photos.size, photos.map { it.photoId }.toSet().size)
            assertTrue(HaircutPhotoCatalog.reasonFor(shape).isNotBlank())
        }
        assertTrue(HaircutPhotoCatalog.forShape(FaceMorphology.UNKNOWN).isEmpty())
        assertEquals(27, HaircutPhotoCatalog.photos.size)
        assertEquals(setOf(18), HaircutPhotoCatalog.photos.filter { it.recommendedFor.isEmpty() }.map { it.index }.toSet())
    }

    @Test fun reviewedPhotosMatchInventoryAndHaveBundledJpegFiles() {
        val project = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .first { File(it, "art/hair/reference-catalog.json").isFile }
        val inventory = File(project, "art/hair/reference-catalog.json").readText() +
            File(project, "art/hair/recommendation-extras.json").readText()
        HaircutPhotoCatalog.photos.forEach { photo ->
            assertTrue(inventory.contains('"' + photo.photoId + '"'))
            assertTrue(inventory.contains(photo.sourceUrl))
            assertTrue(photo.title.isNotBlank() && photo.detail.isNotBlank())
            if (photo.index >= 27) assertTrue(photo.credit?.isNotBlank() == true)
            val file = File(project, "feature/facefilter/src/main/assets/" + photo.assetPath.substringAfter("android_asset/"))
            assertTrue("Missing photo ${photo.index}", file.length() > 1000)
            file.inputStream().use { assertEquals(255, it.read()); assertEquals(216, it.read()) }
        }
    }

    @Test fun consensusUsesElapsedTimeNotDeviceFrameRate() {
        val fast = StableMorphology()
        repeat(50) { fast.observe(FaceMorphology.OVAL, it * 10L) }
        assertEquals(FaceMorphology.UNKNOWN, fast.confirmed)
        for (time in 500L..1000L step 100) fast.observe(FaceMorphology.OVAL, time)
        assertEquals(FaceMorphology.OVAL, fast.confirmed)
        val slow = StableMorphology()
        for (time in 0L..1000L step 250) slow.observe(FaceMorphology.ROUND, time)
        assertEquals(FaceMorphology.ROUND, slow.confirmed)
    }

    @Test fun changedMissingAndInterruptedFacesRequireNewConsensus() {
        val stable = StableMorphology()
        for (time in 0L..1000L step 200) stable.observe(FaceMorphology.OVAL, time)
        assertEquals(FaceMorphology.OVAL, stable.confirmed)
        stable.reset()
        stable.observe(FaceMorphology.DIAMOND, 1200)
        assertEquals(FaceMorphology.UNKNOWN, stable.confirmed)
        for (time in 1400L..2200L step 200) stable.observe(FaceMorphology.DIAMOND, time)
        assertEquals(FaceMorphology.DIAMOND, stable.confirmed)
        stable.observe(FaceMorphology.DIAMOND, 4000)
        assertEquals(FaceMorphology.UNKNOWN, stable.confirmed)
        stable.observe(FaceMorphology.UNKNOWN, 4200)
        assertEquals(0f, stable.progress, 0f)
        stable.observe(FaceMorphology.OVAL, 4100)
        assertEquals(FaceMorphology.UNKNOWN, stable.confirmed)
    }

    @Test fun unstableAlternatingShapesNeverProduceRecommendations() {
        val stable = StableMorphology()
        repeat(30) {
            stable.observe(if (it % 2 == 0) FaceMorphology.OVAL else FaceMorphology.ROUND, it * 200L)
            assertEquals(FaceMorphology.UNKNOWN, stable.confirmed)
        }
        assertTrue(stable.ambiguous)
    }

    @Test fun occasionalDifferentEstimatesDoNotRestartTheAnalysis() {
        val stable = StableMorphology()
        for (step in 0..10) stable.observe(if (step % 4 == 0) FaceMorphology.ROUND else FaceMorphology.OVAL, step * 100L)
        assertEquals(FaceMorphology.OVAL, stable.confirmed)
        assertFalse(stable.ambiguous)
    }

    @Test fun staleOrFailedTrackingCannotShowAutomaticOrManualPhotos() {
        val state = FilterFaceUiState(tracking = HeadTrackingFrame(points(), HeadPose(), 1000),
            suggestion = LiveMorphologyEstimator.suggestion(FaceMorphology.OVAL), manualMorphology = FaceMorphology.DIAMOND)
        assertEquals(FaceMorphology.DIAMOND, state.effectiveMorphology(1100))
        assertEquals(FaceMorphology.OVAL, state.copy(manualMorphology = null).effectiveMorphology(1100))
        assertEquals(FaceMorphology.UNKNOWN, state.effectiveMorphology(1700))
        assertEquals(FaceMorphology.UNKNOWN, state.effectiveMorphology(900))
        assertEquals(FaceMorphology.UNKNOWN, state.copy(tracking = null).effectiveMorphology(1100))
        assertEquals(FaceMorphology.UNKNOWN, state.copy(message = "failure").effectiveMorphology(1100))
    }

    @Test fun classificationUsesPixelAspectAndRejectsInvalidMeasurements() {
        val estimator = LiveMorphologyEstimator()
        assertEquals(estimator.estimate(points()).morphology, estimator.estimate(points(.6f), .6f).morphology)
        val invalid = points().toMutableList().apply { this[10] = TrackedLandmark(Float.NaN, .3f, 0f) }
        assertEquals(FaceMorphology.UNKNOWN, estimator.estimate(invalid).morphology)
        assertEquals(FaceMorphology.UNKNOWN, estimator.estimate(emptyList()).morphology)
        assertEquals(FaceMorphology.UNKNOWN, estimator.estimate(points(), 0f).morphology)
    }

    @Test fun completedResultSurvivesLookingAwayUntilNewSession() {
        val state = FilterFaceUiState(completedMorphology = FaceMorphology.ROUND)
        assertEquals(FaceMorphology.ROUND, state.effectiveMorphology(100000))
        assertEquals(FaceMorphology.SQUARE, state.copy(manualMorphology = FaceMorphology.SQUARE).effectiveMorphology(100000))
        assertEquals(FaceMorphology.UNKNOWN, FilterFaceUiState().effectiveMorphology(100000))
    }

    @Test fun poseGateRejectsMissingMatricesAndLargeTurns() {
        assertFalse(FilterGeometry.isFrontal(FilterGeometry.pose(null)))
        assertFalse(FilterGeometry.isFrontal(FilterGeometry.pose(FloatArray(16))))
        val a = Math.toRadians(30.0).toFloat()
        val c = cos(a); val s = sin(a)
        val pose = FilterGeometry.pose(floatArrayOf(c,0f,-s,0f,0f,1f,0f,0f,s,0f,c,0f,0f,0f,0f,1f))
        assertEquals(30f, pose.yawDegrees, .001f)
        assertFalse(FilterGeometry.isFrontal(pose))
        assertTrue(FilterGeometry.isFrontal(HeadPose()))
    }
}
