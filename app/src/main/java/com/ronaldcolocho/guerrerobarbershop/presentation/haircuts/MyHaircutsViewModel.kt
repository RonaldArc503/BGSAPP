package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.HaircutsRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.WallRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.domain.model.WeeklyHaircutCollage
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUploadResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

enum class HaircutSaveState(val progressLabel: String? = null) {
    IDLE,
    AUTHORIZING("Preparando la subida…"),
    UPLOADING("Subiendo tu foto…"),
    SAVING("Guardando tu foto…"),
    RETRY
}

data class MyHaircutsUiState(
    val isLoading: Boolean = true,
    val saveState: HaircutSaveState = HaircutSaveState.IDLE,
    val haircuts: List<Haircut> = emptyList(),
    val weeklyCollages: List<WeeklyHaircutCollage> = emptyList(),
    val publishedHaircutIds: Set<String> = emptySet(),
    val pendingHaircutIds: Set<String> = emptySet(),
    val currentWeekPhotosCount: Int = 0,
    val maxPhotosPerWeek: Int = HaircutDateFormatter.MAX_PHOTOS_PER_WEEK,
    val isWeeklyLimitReached: Boolean = false,
    val errorMessage: String? = null,
    val hasMore: Boolean = false
) {
    val isUploading: Boolean get() = saveState.progressLabel != null
}

@HiltViewModel
class MyHaircutsViewModel @Inject constructor(
    private val repository: HaircutsRepository,
    private val wallRepository: WallRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    private class PendingPhoto(val uid: String, val jpeg: ByteArray) {
        val uploadId = UUID.randomUUID().toString()
        var receipt: CloudinaryUploadResult? = null
    }

    private val uploadState = MutableStateFlow(HaircutSaveState.IDLE)
    private var pendingPhoto: PendingPhoto? = null
    private val errorState = MutableStateFlow<String?>(null)
    private val pendingIds = MutableStateFlow<Set<String>>(emptySet())
    private val mutableFeedback = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val feedback = mutableFeedback.asSharedFlow()

    val uiState: StateFlow<MyHaircutsUiState> =
        combine(repository.state, wallRepository.publishedHaircutIds, uploadState, errorState, pendingIds) {
                state, publishedIds, uploading, error, pending ->
            val collages = HaircutDateFormatter.groupByWeek(state.haircuts)
            val currentMonday = HaircutDateFormatter.currentWeekMonday()
            val currentWeekCollage = collages.firstOrNull { it.startOfWeek == currentMonday }
            val currentCount = currentWeekCollage?.haircuts?.size ?: 0
            val limitReached = currentCount >= HaircutDateFormatter.MAX_PHOTOS_PER_WEEK

            MyHaircutsUiState(
                isLoading = state.isLoading,
                saveState = uploading,
                haircuts = state.haircuts,
                weeklyCollages = collages,
                publishedHaircutIds = publishedIds,
                pendingHaircutIds = pending,
                currentWeekPhotosCount = currentCount,
                maxPhotosPerWeek = HaircutDateFormatter.MAX_PHOTOS_PER_WEEK,
                isWeeklyLimitReached = limitReached,
                errorMessage = error ?: state.error,
                hasMore = state.hasMore
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyHaircutsUiState())

    init {
        viewModelScope.launch {
            try {
                repository.prepareUploads()
            } catch (_: IOException) {
                // The capture can still be saved if the connection recovers.
            }
        }
        viewModelScope.launch { repository.state.collect { wallRepository.watchPublished(it.haircuts.map(Haircut::id)) } }
    }
    fun loadMore() { viewModelScope.launch { repository.loadMore() } }
    fun refresh() = repository.refresh()
    override fun onCleared() {
        wallRepository.clearPublished()
        super.onCleared()
    }


    fun onPhotoCaptured(jpeg: ByteArray) {
        if (uploadState.value.progressLabel != null) return
        if (uiState.value.isWeeklyLimitReached) {
            errorState.value = "Límite alcanzado: Máximo ${HaircutDateFormatter.MAX_PHOTOS_PER_WEEK} fotos por semana."
            return
        }
        val uid = repository.currentUserId ?: return
        pendingPhoto = PendingPhoto(uid, jpeg)
        retryPhoto()
    }

    fun retryPhoto() {
        if (uploadState.value.progressLabel != null) return
        val photo = pendingPhoto ?: return
        if (repository.currentUserId != photo.uid) {
            pendingPhoto = null
            uploadState.value = HaircutSaveState.IDLE
            errorState.value = "La sesión cambió. Toma la foto nuevamente."
            return
        }
        uploadState.value = if (photo.receipt == null) HaircutSaveState.AUTHORIZING else HaircutSaveState.SAVING
        errorState.value = null
        viewModelScope.launch {
            try {
                val receipt = photo.receipt ?: repository.uploadHaircut(photo.jpeg, photo.uploadId, photo.uid) {
                    uploadState.value = HaircutSaveState.UPLOADING
                }.also { photo.receipt = it }
                uploadState.value = HaircutSaveState.SAVING
                repository.saveHaircut(receipt, photo.uid)
                finishPhoto()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (photo.receipt != null && repository.currentUserId == photo.uid &&
                    repository.state.value.haircuts.any { it.id == photo.uploadId }
                ) {
                    finishPhoto()
                } else {
                    uploadState.value = HaircutSaveState.RETRY
                    errorState.value = if (error is IOException) "Se interrumpió la conexión. Puedes reintentar con la misma foto."
                        else error.message ?: "No pudimos guardar la foto."
                }
            }
        }
    }

    private fun finishPhoto() {
        pendingPhoto = null
        uploadState.value = HaircutSaveState.IDLE
        mutableFeedback.tryEmit("Foto guardada.")
    }

    fun delete(haircut: Haircut) = runPhotoAction(haircut) {
        if (repository.deleteHaircut(haircut.id)) {
            mutableFeedback.tryEmit("Foto eliminada.")
        } else {
            errorState.value = "No se pudo eliminar la fotografía. Intenta nuevamente."
        }
    }

    fun setPublished(haircut: Haircut, published: Boolean) = runPhotoAction(haircut) {
        val result = if (published) {
            val user = authRepository.getCurrentUser()
            val name = user?.name?.takeIf { it.isNotBlank() } ?: "Cliente"
            wallRepository.publishToWall(haircut, name)
        } else {
            wallRepository.unpublishFromWall(haircut.id)
        }
        result.fold(
            onSuccess = {
                mutableFeedback.tryEmit(if (published) "Foto publicada en El Muro." else "Foto retirada de El Muro.")
            },
            onFailure = {
                errorState.value = if (published) "No se pudo publicar en El Muro." else "No se pudo retirar de El Muro."
            }
        )
    }

    private fun runPhotoAction(haircut: Haircut, action: suspend () -> Unit) {
        if (haircut.id in pendingIds.value) return
        pendingIds.value += haircut.id
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errorState.value = "No se pudo completar la acción. Intenta nuevamente."
            } finally {
                pendingIds.value -= haircut.id
            }
        }
    }

    fun clearError(message: String) {
        errorState.compareAndSet(message, null)
    }
}
