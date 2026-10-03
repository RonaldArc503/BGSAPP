package com.ronaldcolocho.guerrerobarbershop.domain.face

enum class RecommendationEvent {
    SHOWN, SELECTED, OPENED_SERVICES, CUSTOMER_LIKED, CUSTOMER_DISLIKED,
    CUSTOMER_WORE_CUT, BARBER_USEFUL, BARBER_PARTIAL, BARBER_NOT_USEFUL
}

enum class RecommendationIssue(val label: String) {
    TOO_SHORT("Muy corto"), TOO_MUCH_MAINTENANCE("Mucho mantenimiento"),
    HAIR_MISMATCH("No va con mi cabello"), NOT_MY_STYLE("No es mi estilo"), OTHER("Otro")
}

enum class BarberAdjustment(val label: String) {
    MORE_TOP_VOLUME("Más volumen arriba"), LESS_SIDE_VOLUME("Menos volumen lateral"),
    HIGHER_FADE("Fade más alto"), LOWER_FADE("Fade más bajo"),
    HAIRLINE_ADAPTATION("Adaptación por entradas"), BEARD_ADAPTATION("Adaptación por barba"),
    TEXTURE_ADAPTATION("Adaptación por textura")
}

data class FaceRecommendationMetrics(
    val recommendationsShown: Int = 0,
    val recommendationsSelected: Int = 0,
    val servicesOpened: Int = 0,
    val manualShapeCorrections: Int = 0,
    val positiveFeedback: Int = 0,
    val negativeFeedback: Int = 0,
    val barberValidations: Int = 0,
    val completedCuts: Int = 0,
    val totalRating: Int = 0,
    val ratingCount: Int = 0
) {
    val averageRating: Float get() = if (ratingCount == 0) 0f else totalRating.toFloat() / ratingCount
}
