package com.ronaldcolocho.guerrerobarbershop.domain.face

enum class HairTexture(val label: String) {
    STRAIGHT("Liso"), WAVY("Ondulado"), CURLY("Rizado"), COILY("Afro / muy rizado")
}

enum class HairDensity(val label: String) {
    LOW("Baja"), MEDIUM("Media"), HIGH("Alta")
}

enum class HairLength(val label: String) {
    VERY_SHORT("Muy corto"), SHORT("Corto"), MEDIUM("Medio"), LONG("Largo")
}

enum class MaintenanceLevel(val label: String, val rank: Int) {
    LOW("Bajo", 0), MEDIUM("Medio", 1), HIGH("Alto", 2)
}

enum class StylePreference(val label: String) {
    CLASSIC("Clásico"), MODERN("Moderno"), FADE("Fade"), TEXTURED("Texturizado"), ELEGANT("Elegante")
}

enum class StyleRestriction(val label: String) {
    NO_SKIN_FADE("Sin rapado"), NO_FRINGE("Sin flequillo"), NO_HIGH_VOLUME("Sin mucho volumen")
}

/** Preferences are user-declared and are never inferred from the camera. */
data class HairStyleProfile(
    val texture: HairTexture? = null,
    val density: HairDensity? = null,
    val currentLength: HairLength? = null,
    val desiredLength: HairLength? = null,
    val maintenance: MaintenanceLevel? = null,
    val preferences: Set<StylePreference> = emptySet(),
    val restrictions: Set<StyleRestriction> = emptySet()
) {
    val isEmpty: Boolean get() = texture == null && density == null && currentLength == null &&
        desiredLength == null && maintenance == null && preferences.isEmpty() && restrictions.isEmpty()
}
