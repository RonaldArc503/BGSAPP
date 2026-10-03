package com.ronaldcolocho.guerrerobarbershop.domain.face

data class HaircutRecommendation(
    val id: String,
    val name: String,
    val description: String,
    val reason: String,
    val imageUrl: String? = null,
    val score: Float = 0f,
    val maintenance: MaintenanceLevel = MaintenanceLevel.MEDIUM,
    val minimumLength: HairLength = HairLength.SHORT,
    val warnings: List<String> = emptyList()
)

private data class HaircutDefinition(
    val id: String,
    val name: String,
    val description: String,
    val shapes: Set<FaceShape>,
    val textures: Set<HairTexture>,
    val densities: Set<HairDensity>,
    val preferences: Set<StylePreference>,
    val maintenance: MaintenanceLevel,
    val minimumLength: HairLength,
    val skinFade: Boolean = false,
    val fringe: Boolean = false,
    val highVolume: Boolean = false
)

/** Transparent, deterministic ranking. No camera-derived data is persisted or sent anywhere. */
class HaircutRecommendationEngine {
    private val allTextures = HairTexture.entries.toSet()
    private val allDensities = HairDensity.entries.toSet()

    private val catalogue = listOf(
        HaircutDefinition("textured_crop", "Textured Crop", "Corte corto con textura y acabado versátil.",
            setOf(FaceShape.OVAL, FaceShape.SQUARE, FaceShape.HEART), allTextures, allDensities,
            setOf(StylePreference.MODERN, StylePreference.TEXTURED), MaintenanceLevel.LOW, HairLength.SHORT),
        HaircutDefinition("side_part", "Side Part", "Raya lateral con acabado clásico y ordenado.",
            setOf(FaceShape.OVAL, FaceShape.HEART, FaceShape.DIAMOND), setOf(HairTexture.STRAIGHT, HairTexture.WAVY), allDensities,
            setOf(StylePreference.CLASSIC, StylePreference.ELEGANT), MaintenanceLevel.MEDIUM, HairLength.MEDIUM),
        HaircutDefinition("quiff", "Quiff", "Volumen moderado peinado hacia arriba.",
            setOf(FaceShape.OVAL, FaceShape.DIAMOND), setOf(HairTexture.STRAIGHT, HairTexture.WAVY), setOf(HairDensity.MEDIUM, HairDensity.HIGH),
            setOf(StylePreference.MODERN, StylePreference.ELEGANT), MaintenanceLevel.HIGH, HairLength.MEDIUM, highVolume = true),
        HaircutDefinition("mid_fade", "Mid Fade", "Degradado limpio a media altura.",
            setOf(FaceShape.ROUND, FaceShape.OVAL, FaceShape.SQUARE), allTextures, allDensities,
            setOf(StylePreference.MODERN, StylePreference.FADE), MaintenanceLevel.MEDIUM, HairLength.SHORT, skinFade = true),
        HaircutDefinition("pompadour", "Pompadour", "Volumen alto y pulido en la parte superior.",
            setOf(FaceShape.ROUND, FaceShape.OVAL), setOf(HairTexture.STRAIGHT, HairTexture.WAVY), setOf(HairDensity.MEDIUM, HairDensity.HIGH),
            setOf(StylePreference.CLASSIC, StylePreference.ELEGANT), MaintenanceLevel.HIGH, HairLength.MEDIUM, highVolume = true),
        HaircutDefinition("french_crop", "French Crop", "Textura frontal corta y fácil de controlar.",
            setOf(FaceShape.ROUND, FaceShape.OBLONG, FaceShape.HEART), allTextures, allDensities,
            setOf(StylePreference.MODERN, StylePreference.TEXTURED), MaintenanceLevel.LOW, HairLength.SHORT, fringe = true),
        HaircutDefinition("crew_cut", "Crew Cut", "Corte corto, limpio y de bajo mantenimiento.",
            setOf(FaceShape.SQUARE, FaceShape.OVAL), allTextures, allDensities,
            setOf(StylePreference.CLASSIC), MaintenanceLevel.LOW, HairLength.VERY_SHORT),
        HaircutDefinition("taper_fade", "Taper Fade", "Transición suave en patillas y nuca.",
            setOf(FaceShape.SQUARE, FaceShape.HEART, FaceShape.OVAL), allTextures, allDensities,
            setOf(StylePreference.FADE, StylePreference.ELEGANT), MaintenanceLevel.MEDIUM, HairLength.SHORT),
        HaircutDefinition("caesar", "Caesar", "Flequillo corto y textura uniforme.",
            setOf(FaceShape.OBLONG, FaceShape.SQUARE), allTextures, allDensities,
            setOf(StylePreference.CLASSIC, StylePreference.TEXTURED), MaintenanceLevel.LOW, HairLength.SHORT, fringe = true),
        HaircutDefinition("low_fade", "Low Fade", "Degradado bajo y discreto con laterales limpios.",
            setOf(FaceShape.OBLONG, FaceShape.DIAMOND, FaceShape.ROUND), allTextures, allDensities,
            setOf(StylePreference.FADE, StylePreference.MODERN), MaintenanceLevel.MEDIUM, HairLength.SHORT, skinFade = true),
        HaircutDefinition("slick_back", "Slick Back", "Peinado hacia atrás con acabado definido.",
            setOf(FaceShape.DIAMOND, FaceShape.OVAL, FaceShape.HEART), setOf(HairTexture.STRAIGHT, HairTexture.WAVY), setOf(HairDensity.MEDIUM, HairDensity.HIGH),
            setOf(StylePreference.CLASSIC, StylePreference.ELEGANT), MaintenanceLevel.HIGH, HairLength.MEDIUM)
    )

    fun recommend(shape: FaceShape): List<HaircutRecommendation> = recommend(shape, HairStyleProfile()).take(3)

    fun recommend(shape: FaceShape, profile: HairStyleProfile, limit: Int = 5): List<HaircutRecommendation> {
        return catalogue.asSequence()
            .filterNot { StyleRestriction.NO_SKIN_FADE in profile.restrictions && it.skinFade }
            .filterNot { StyleRestriction.NO_FRINGE in profile.restrictions && it.fringe }
            .filterNot { StyleRestriction.NO_HIGH_VOLUME in profile.restrictions && it.highVolume }
            .map { definition -> definition.toRecommendation(shape, profile) }
            .sortedWith(compareByDescending<HaircutRecommendation> { it.score }.thenBy { it.name })
            .take(limit.coerceIn(3, 6))
            .toList()
    }

    private fun HaircutDefinition.toRecommendation(shape: FaceShape, profile: HairStyleProfile): HaircutRecommendation {
        var score = 1f
        val reasons = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        if (shape != FaceShape.UNDETERMINED && shape in shapes) {
            score += 4f
            reasons += "Complementa las proporciones asociadas a un rostro ${shape.label.lowercase()}."
        } else if (shape == FaceShape.UNDETERMINED) {
            score += 1f
            reasons += "Es una opción adaptable cuando no hay una forma predominante clara."
        }
        profile.texture?.let {
            if (it in textures) { score += 2f; reasons += "Funciona bien con cabello ${it.label.lowercase()}." }
            else warnings += "Puede requerir adaptación para cabello ${it.label.lowercase()}."
        }
        profile.density?.let {
            if (it in densities) { score += 1f; reasons += "Es compatible con densidad ${it.label.lowercase()}." }
            else warnings += "El barbero debe adaptar el volumen a tu densidad."
        }
        val preferenceMatches = profile.preferences.intersect(preferences)
        if (preferenceMatches.isNotEmpty()) {
            score += preferenceMatches.size * 1.5f
            reasons += "Coincide con tu estilo ${preferenceMatches.first().label.lowercase()}."
        }
        profile.maintenance?.let {
            if (maintenance.rank <= it.rank) { score += 1f; reasons += "Encaja con el mantenimiento que aceptas." }
            else warnings += "Requiere mantenimiento ${maintenance.label.lowercase()}."
        }
        profile.currentLength?.let {
            if (it.ordinal < minimumLength.ordinal) warnings += "Tal vez necesites dejar crecer el cabello antes."
        }
        if (reasons.isEmpty()) reasons += "Opción versátil que un barbero puede adaptar a tus preferencias."
        return HaircutRecommendation(
            id = id, name = name, description = description,
            reason = reasons.joinToString(" "), score = score,
            maintenance = maintenance, minimumLength = minimumLength, warnings = warnings.distinct()
        )
    }
}
