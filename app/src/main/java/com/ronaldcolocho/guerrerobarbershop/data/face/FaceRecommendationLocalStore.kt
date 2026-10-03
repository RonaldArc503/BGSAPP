package com.ronaldcolocho.guerrerobarbershop.data.face

import android.content.Context
import androidx.core.content.edit
import com.ronaldcolocho.guerrerobarbershop.domain.face.*

/**
 * Stores only declared style preferences and anonymous aggregate counters on this device.
 * It never receives or stores images, landmarks, facial ratios, shape results, user ids or comments.
 */
class FaceRecommendationLocalStore(context: Context) {
    private val preferences = context.getSharedPreferences("face_recommendation_local_v1", Context.MODE_PRIVATE)

    fun loadProfile(): HairStyleProfile = HairStyleProfile(
        texture = enumValueOrNull<HairTexture>(preferences.getString("profile_texture", null)),
        density = enumValueOrNull<HairDensity>(preferences.getString("profile_density", null)),
        currentLength = enumValueOrNull<HairLength>(preferences.getString("profile_current_length", null)),
        desiredLength = enumValueOrNull<HairLength>(preferences.getString("profile_desired_length", null)),
        maintenance = enumValueOrNull<MaintenanceLevel>(preferences.getString("profile_maintenance", null)),
        preferences = enumSet<StylePreference>(preferences.getStringSet("profile_styles", emptySet())),
        restrictions = enumSet<StyleRestriction>(preferences.getStringSet("profile_restrictions", emptySet()))
    )

    fun saveProfile(profile: HairStyleProfile) {
        preferences.edit {
            putString("profile_texture", profile.texture?.name)
            putString("profile_density", profile.density?.name)
            putString("profile_current_length", profile.currentLength?.name)
            putString("profile_desired_length", profile.desiredLength?.name)
            putString("profile_maintenance", profile.maintenance?.name)
            putStringSet("profile_styles", profile.preferences.mapTo(mutableSetOf()) { it.name })
            putStringSet("profile_restrictions", profile.restrictions.mapTo(mutableSetOf()) { it.name })
        }
    }

    fun clearProfile() {
        preferences.edit {
            remove("profile_texture")
            remove("profile_density")
            remove("profile_current_length")
            remove("profile_desired_length")
            remove("profile_maintenance")
            remove("profile_styles")
            remove("profile_restrictions")
        }
    }

    fun record(event: RecommendationEvent, haircutId: String? = null) {
        increment("event_${event.name}")
        if (haircutId != null) increment("haircut_${safeId(haircutId)}_${event.name}")
    }

    fun recordShapeCorrection() = increment("shape_corrections")

    fun recordIssue(issue: RecommendationIssue, haircutId: String) {
        increment("issue_${issue.name}")
        increment("haircut_${safeId(haircutId)}_issue_${issue.name}")
    }

    fun recordBarberAdjustments(adjustments: Set<BarberAdjustment>) {
        adjustments.forEach { increment("barber_adjustment_${it.name}") }
    }

    fun recordRating(rating: Int, wouldRepeat: Boolean) {
        require(rating in 1..5)
        increment("rating_count")
        add("rating_total", rating)
        increment(if (wouldRepeat) "would_repeat_yes" else "would_repeat_no")
    }

    fun metrics(): FaceRecommendationMetrics = FaceRecommendationMetrics(
        recommendationsShown = value("event_${RecommendationEvent.SHOWN.name}"),
        recommendationsSelected = value("event_${RecommendationEvent.SELECTED.name}"),
        servicesOpened = value("event_${RecommendationEvent.OPENED_SERVICES.name}"),
        manualShapeCorrections = value("shape_corrections"),
        positiveFeedback = value("event_${RecommendationEvent.CUSTOMER_LIKED.name}"),
        negativeFeedback = value("event_${RecommendationEvent.CUSTOMER_DISLIKED.name}"),
        barberValidations = RecommendationEvent.entries.filter { it.name.startsWith("BARBER_") }
            .sumOf { value("event_${it.name}") },
        completedCuts = value("event_${RecommendationEvent.CUSTOMER_WORE_CUT.name}"),
        totalRating = value("rating_total"),
        ratingCount = value("rating_count")
    )

    private fun increment(key: String) = add(key, 1)
    private fun add(key: String, amount: Int) = preferences.edit { putInt(key, value(key) + amount) }
    private fun value(key: String) = preferences.getInt(key, 0)
    private fun safeId(value: String) = value.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    private inline fun <reified T : Enum<T>> enumValueOrNull(value: String?): T? =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }

    private inline fun <reified T : Enum<T>> enumSet(values: Set<String>?): Set<T> =
        values.orEmpty().mapNotNullTo(mutableSetOf()) { enumValueOrNull<T>(it) }
}
