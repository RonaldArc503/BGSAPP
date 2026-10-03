package com.ronaldcolocho.guerrerobarbershop.presentation.faceanalysis

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.face.FaceRecommendationLocalStore
import com.ronaldcolocho.guerrerobarbershop.domain.face.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FaceUiState(
    val status: FaceStatus = FaceStatus.INITIALIZING,
    val progress: Float = 0f,
    val face: FaceGeometry? = null,
    val error: String? = null,
    val result: FaceShapeResult? = null,
    val selectedShape: FaceShape? = null,
    val styleProfile: HairStyleProfile = HairStyleProfile(),
    val saveStyleProfile: Boolean = false,
    val showStyleProfile: Boolean = false,
    val recommendations: List<HaircutRecommendation> = emptyList(),
    val selectedHaircutId: String? = null,
    val feedbackMessage: String? = null,
    val metrics: FaceRecommendationMetrics = FaceRecommendationMetrics()
)

@HiltViewModel
class FaceAnalysisViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context
) : ViewModel() {
    private val localStore = FaceRecommendationLocalStore(appContext)
    private val recommendationEngine = HaircutRecommendationEngine()
    private val savedProfile = localStore.loadProfile()
    private val mutable = MutableStateFlow(FaceUiState(
        styleProfile = savedProfile,
        saveStyleProfile = !savedProfile.isEmpty,
        metrics = localStore.metrics()
    ))
    val state = mutable.asStateFlow()
    private val debugBuild = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val shownThisAnalysis = mutableSetOf<String>()

    // No bitmap, Activity, camera or view is retained here.
    var capturedGeometry: FaceGeometry? = null
        private set
    private var generation = 0
    private var lastUpdate = 0L

    init {
        viewModelScope.launch {
            while (true) {
                delay(200)
                if (mutable.value.status in setOf(FaceStatus.READY, FaceStatus.CAPTURING, FaceStatus.HOLD_STILL)
                    && SystemClock.elapsedRealtime() - lastUpdate > 900) {
                    mutable.update { FaceUiState(
                        status = FaceStatus.NO_FACE,
                        styleProfile = it.styleProfile,
                        saveStyleProfile = it.saveStyleProfile,
                        metrics = it.metrics
                    ) }
                }
            }
        }
    }

    fun update(value: FaceUiState) {
        lastUpdate = SystemClock.elapsedRealtime()
        if (mutable.value.status in setOf(FaceStatus.CAPTURING, FaceStatus.ANALYZING, FaceStatus.CAPTURED)) {
            flowLog("previewIgnored currentState=${mutable.value.status} incomingState=${value.status}")
            return
        }
        if (value.status == FaceStatus.CAPTURING && value.face != null) {
            flowLog("cameraCaptureEvent=true latestValidFaceAvailable=true")
            captured(value.face)
            return
        }
        val current = mutable.value
        transitionTo(value.copy(
            styleProfile = current.styleProfile,
            saveStyleProfile = current.saveStyleProfile,
            metrics = current.metrics
        ), "preview")
    }

    fun captured(geometry: FaceGeometry) {
        if (mutable.value.status in setOf(FaceStatus.CAPTURING, FaceStatus.ANALYZING, FaceStatus.CAPTURED)) return
        val snapshot = geometry.copy(
            landmarks = geometry.landmarks.toList(), box = geometry.box.copy(), pose = geometry.pose.copy()
        )
        capturedGeometry = snapshot
        val token = generation
        val profile = mutable.value.styleProfile
        transitionTo(mutable.value.copy(status = FaceStatus.CAPTURING, progress = 1f, face = snapshot), "autoReady")
        viewModelScope.launch {
            try {
                val startedAt = SystemClock.elapsedRealtime()
                transitionTo(mutable.value.copy(status = FaceStatus.ANALYZING, face = snapshot), "captureSnapshotReady")
                val result = FaceShapeClassifier().classify(snapshot)
                val recommendations = recommendationEngine.recommend(result.shape, profile)
                delay((650L - (SystemClock.elapsedRealtime() - startedAt)).coerceAtLeast(0L))
                if (token == generation) {
                    recordShown(recommendations)
                    transitionTo(mutable.value.copy(
                        status = FaceStatus.CAPTURED,
                        progress = 1f,
                        face = snapshot,
                        result = result,
                        selectedShape = result.shape,
                        recommendations = recommendations,
                        metrics = localStore.metrics()
                    ), "analysisCompleted")
                }
            } catch (error: Exception) {
                Log.e("FaceAnalysisFlow", "ERROR stage=classification exception=${error.javaClass.simpleName}", error)
                if (token == generation) transitionTo(mutable.value.copy(
                    status = FaceStatus.ERROR, face = snapshot,
                    error = "No pudimos analizar el rostro. Intenta nuevamente."
                ), "classificationError")
            }
        }
    }

    fun selectShape(shape: FaceShape) {
        val current = mutable.value
        if (current.status != FaceStatus.CAPTURED || current.selectedShape == shape) return
        localStore.recordShapeCorrection()
        updateRecommendations(current.copy(selectedShape = shape, feedbackMessage = "Forma ajustada por ti."))
    }

    fun toggleStyleProfile() = mutable.update { it.copy(showStyleProfile = !it.showStyleProfile) }

    fun setSaveStyleProfile(save: Boolean) {
        if (save) localStore.saveProfile(mutable.value.styleProfile) else localStore.clearProfile()
        mutable.update { it.copy(saveStyleProfile = save, feedbackMessage = if (save) "Preferencias guardadas solo en este dispositivo." else "Preferencias guardadas eliminadas.") }
    }

    fun setTexture(value: HairTexture?) = changeProfile { it.copy(texture = value) }
    fun setDensity(value: HairDensity?) = changeProfile { it.copy(density = value) }
    fun setCurrentLength(value: HairLength?) = changeProfile { it.copy(currentLength = value) }
    fun setDesiredLength(value: HairLength?) = changeProfile { it.copy(desiredLength = value) }
    fun setMaintenance(value: MaintenanceLevel?) = changeProfile { it.copy(maintenance = value) }
    fun togglePreference(value: StylePreference) = changeProfile {
        it.copy(preferences = if (value in it.preferences) it.preferences - value else it.preferences + value)
    }
    fun toggleRestriction(value: StyleRestriction) = changeProfile {
        it.copy(restrictions = if (value in it.restrictions) it.restrictions - value else it.restrictions + value)
    }

    fun selectRecommendation(id: String) {
        localStore.record(RecommendationEvent.SELECTED, id)
        mutable.update { it.copy(selectedHaircutId = id, feedbackMessage = "Estilo guardado para esta consulta.", metrics = localStore.metrics()) }
    }

    fun likeRecommendation(id: String) {
        localStore.record(RecommendationEvent.CUSTOMER_LIKED, id)
        mutable.update { it.copy(feedbackMessage = "Gracias. Tu opinión ayudará a evaluar las sugerencias.", metrics = localStore.metrics()) }
    }

    fun dislikeRecommendation(id: String, issue: RecommendationIssue) {
        localStore.record(RecommendationEvent.CUSTOMER_DISLIKED, id)
        localStore.recordIssue(issue, id)
        mutable.update { it.copy(feedbackMessage = "Gracias. Registramos el motivo sin datos faciales.", metrics = localStore.metrics()) }
    }

    fun servicesOpened(id: String) {
        localStore.record(RecommendationEvent.OPENED_SERVICES, id)
        mutable.update { it.copy(metrics = localStore.metrics()) }
    }

    fun submitCustomerResult(id: String, rating: Int, wouldRepeat: Boolean) {
        localStore.record(RecommendationEvent.CUSTOMER_WORE_CUT, id)
        localStore.recordRating(rating, wouldRepeat)
        mutable.update { it.copy(feedbackMessage = "Valoración guardada de forma local y anónima.", metrics = localStore.metrics()) }
    }

    fun submitBarberFeedback(id: String, event: RecommendationEvent, adjustments: Set<BarberAdjustment>) {
        require(event in setOf(RecommendationEvent.BARBER_USEFUL, RecommendationEvent.BARBER_PARTIAL, RecommendationEvent.BARBER_NOT_USEFUL))
        localStore.record(event, id)
        localStore.recordBarberAdjustments(adjustments)
        mutable.update { it.copy(feedbackMessage = "Validación profesional registrada sin datos del rostro.", metrics = localStore.metrics()) }
    }

    fun consumeFeedbackMessage() = mutable.update { it.copy(feedbackMessage = null) }

    fun reset() {
        generation++
        capturedGeometry = null
        shownThisAnalysis.clear()
        val current = mutable.value
        transitionTo(FaceUiState(
            styleProfile = current.styleProfile,
            saveStyleProfile = current.saveStyleProfile,
            metrics = localStore.metrics()
        ), "userRetryOrScreenExit")
    }

    private fun changeProfile(transform: (HairStyleProfile) -> HairStyleProfile) {
        val nextProfile = transform(mutable.value.styleProfile)
        if (mutable.value.saveStyleProfile) localStore.saveProfile(nextProfile)
        updateRecommendations(mutable.value.copy(styleProfile = nextProfile))
    }

    private fun updateRecommendations(next: FaceUiState) {
        val shape = next.selectedShape ?: next.result?.shape ?: FaceShape.UNDETERMINED
        val recommendations = recommendationEngine.recommend(shape, next.styleProfile)
        recordShown(recommendations)
        mutable.value = next.copy(recommendations = recommendations, metrics = localStore.metrics())
    }

    private fun recordShown(recommendations: List<HaircutRecommendation>) {
        recommendations.forEach { recommendation ->
            if (shownThisAnalysis.add(recommendation.id)) localStore.record(RecommendationEvent.SHOWN, recommendation.id)
        }
    }

    private fun transitionTo(next: FaceUiState, reason: String) {
        val previous = mutable.value.status
        mutable.value = next
        if (previous != next.status) flowLog("previousState=$previous newState=${next.status} reason=$reason timestamp=${SystemClock.elapsedRealtime()}")
    }

    private fun flowLog(message: String) {
        if (debugBuild) Log.d("FaceAnalysisFlow", message)
    }
}
