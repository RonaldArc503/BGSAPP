package com.ronaldcolocho.guerrerobarbershop.domain.face

import org.junit.Assert.*
import org.junit.Test

class HaircutRecommendationEngineTest {
    private val engine = HaircutRecommendationEngine()
    @Test fun everyShapeHasUsefulNonDuplicateLocalRecommendations() {
        FaceShape.entries.forEach { shape ->
            val recommendations = engine.recommend(shape)
            assertTrue(recommendations.size in 3..6)
            assertEquals(recommendations.size, recommendations.map { it.id }.distinct().size)
            assertTrue(recommendations.all { it.name.isNotBlank() && it.reason.isNotBlank() && it.description.isNotBlank() })
        }
    }

    @Test fun restrictionsRemoveIncompatibleStyles() {
        val profile = HairStyleProfile(restrictions = setOf(
            StyleRestriction.NO_SKIN_FADE,
            StyleRestriction.NO_FRINGE,
            StyleRestriction.NO_HIGH_VOLUME
        ))
        val recommendations = engine.recommend(FaceShape.ROUND, profile, limit = 6)

        assertTrue(recommendations.none { it.id in setOf("mid_fade", "low_fade", "french_crop", "caesar", "quiff", "pompadour") })
        assertTrue(recommendations.size >= 3)
    }

    @Test fun declaredHairAndStylePreferencesChangeRankingAndExplanations() {
        val profile = HairStyleProfile(
            texture = HairTexture.WAVY,
            density = HairDensity.HIGH,
            maintenance = MaintenanceLevel.HIGH,
            preferences = setOf(StylePreference.ELEGANT)
        )
        val recommendations = engine.recommend(FaceShape.DIAMOND, profile)

        assertTrue(recommendations.first().score >= recommendations.last().score)
        assertTrue(recommendations.any { "ondulado" in it.reason })
        assertTrue(recommendations.any { "elegante" in it.reason })
    }
}
