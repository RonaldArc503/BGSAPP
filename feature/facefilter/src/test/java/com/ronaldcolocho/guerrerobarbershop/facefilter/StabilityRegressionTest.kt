package com.ronaldcolocho.guerrerobarbershop.facefilter

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class StabilityRegressionTest {
    private val oval = FaceProportions(1.34f, .92f, .93f, 1f, .77f, .77f * .70f, 123f, .02f)
    private fun scaled(m: FaceProportions, k: Float) = m.copy(length=m.length*k,
        forehead=m.forehead*k, temples=m.temples*k, cheeks=m.cheeks*k, jaw=m.jaw*k, chin=m.chin*k)

    @Test fun slowDriftCannotPassAsStableEvenWhenEveryAdjacentPairIsClose() {
        val window = StableProportions()
        for (step in 0..20) assertNull("Drift accepted at $step", window.observe(step*200L,
            oval.copy(length = oval.length + step*.018f)))
    }
    @Test fun changingJawAnglesCannotAverageIntoAFakeRoundFace() {
        val window = StableProportions()
        for (step in 0..10) assertNull(window.observe(step*200L,
            oval.copy(jawAngle = if(step%2==0) 112f else 140f)))
    }
    @Test fun invalidFrameResetsInsteadOfContaminatingNextResult() {
        val window = StableProportions()
        for (step in 0..4) window.observe(step*200L,oval)
        assertNull(window.observe(1000L,oval.copy(jaw=Float.NaN)))
        assertEquals(0,window.sampleCount)
        assertNull(window.observe(1200L,oval))
    }
    @Test fun equalProportionsRemainEqualAcrossCameraDistances() {
        val window = StableProportions()
        var result: FaceProportions? = null
        for(step in 0..5) result=window.observe(step*200L,scaled(oval,.2f+step*.04f))
        assertNotNull(result)
        assertEquals(oval.lengthRatio,result!!.lengthRatio,.0001f)
        assertEquals(oval.chinRatio,result.chinRatio,.0001f)
        assertTrue(window.supports(FaceMorphology.OVAL) { FaceProportionsClassifier().classify(it).shape })
        assertFalse(window.supports(FaceMorphology.ROUND) { FaceProportionsClassifier().classify(it).shape })
    }
    @Test fun boundaryDisagreementCannotConfirmAnAverageLabel() {
        val window=StableProportions()
        for(step in 0..5) window.observe(step*200L,oval.copy(length=1.32f+step*.002f))
        assertFalse(window.supports(FaceMorphology.OVAL) {
            if(it.lengthRatio<1.326f) FaceMorphology.OVAL else FaceMorphology.UNKNOWN
        })
    }
    @Test fun landmarksPreserveMeasurementsAcrossAspectMirrorRollAndScale() {
        fun face(aspect:Float, roll:Float, mirror:Boolean, scale:Float):List<TrackedLandmark> {
            val points=MutableList(478) {TrackedLandmark(.5f,.5f,0f)}
            fun put(index:Int,x:Float,y:Float) {
                val dx=x*scale; val dy=y*scale
                val px=dx*cos(roll)-dy*sin(roll); val py=dx*sin(roll)+dy*cos(roll)
                points[index]=TrackedLandmark(.5f+(if(mirror) -px else px)/aspect,.5f+py,0f)
            }
            put(10,0f,-.3f);put(152,0f,.3f)
            fun pair(a:Int,b:Int,width:Float,y:Float) { put(a,-width/2,y);put(b,width/2,y) }
            pair(234,454,.42f,0f);pair(93,323,.40f,0f)
            pair(54,284,.39f,-.18f);pair(103,332,.39f,-.16f)
            pair(127,356,.394f,-.12f);pair(172,397,.328f,.18f)
            pair(149,378,.23f,.23f)
            return points
        }
        val extractor=FaceProportionsExtractor()
        val reference=extractor.extract(face(1f,0f,false,1f),1f)!!
        for(aspect in listOf(.6f,1f,1.7f)) for(mirror in listOf(false,true))
            for(roll in listOf(-.15f,0f,.15f)) for(scale in listOf(.6f,1f)) {
                val actual=extractor.extract(face(aspect,roll,mirror,scale),aspect)!!
                assertEquals(reference.lengthRatio,actual.lengthRatio,.001f)
                assertEquals(reference.jawRatio,actual.jawRatio,.001f)
                assertEquals(reference.jawAngle,actual.jawAngle,.001f)
            }
    }
}
