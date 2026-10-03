package com.ronaldcolocho.guerrerobarbershop.facefilter

data class TrackedLandmark(val x: Float, val y: Float, val z: Float)
data class HeadPose(val yawDegrees: Float = 0f, val pitchDegrees: Float = 0f, val rollDegrees: Float = 0f)
data class HeadTrackingFrame(
    val landmarks: List<TrackedLandmark>, val pose: HeadPose, val timestampMs: Long,
    val imageAspect: Float = 1f
)

enum class FaceMorphology(val label: String) {
    OVAL("Ovalado"), RECTANGULAR("Alargado"), SQUARE("Cuadrado"), ROUND("Redondo"),
    TRIANGULAR("Mandíbula ancha"), HEART("Corazón"), DIAMOND("Diamante"), UNKNOWN("Por estimar")
}
data class StyleSuggestion(val title: String, val subtitle: String, val morphology: FaceMorphology)
enum class ScanPhase { SEARCHING, POSITIONING, STABILIZING, LANDMARKS, PROPORTIONS, COMPLETED, UNDETERMINED, ERROR }

data class FilterFaceUiState(
    val tracking: HeadTrackingFrame? = null,
    val suggestion: StyleSuggestion = LiveMorphologyEstimator.suggestion(FaceMorphology.UNKNOWN),
    val manualMorphology: FaceMorphology? = null,
    val completedMorphology: FaceMorphology = FaceMorphology.UNKNOWN,
    val awaitingChoice: Boolean = false,
    val progress: Float = 0f,
    val guidance: String = "Coloca un solo rostro frente a la cámara",
    val message: String? = null,
    val phase: ScanPhase = ScanPhase.SEARCHING,
    val measurements: FaceProportions? = null,
    val confidence: Float = 0f
) {
    val completed: Boolean get() = completedMorphology != FaceMorphology.UNKNOWN
    fun effectiveMorphology(nowMs: Long): FaceMorphology =
        if (completed) manualMorphology ?: completedMorphology
        else if (message != null || !FilterGeometry.isRecent(tracking, nowMs)) FaceMorphology.UNKNOWN
        else manualMorphology ?: suggestion.morphology
}
