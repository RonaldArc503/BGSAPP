package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryPhotoValidationException
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryUploadPhoto
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryUploadRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.publishPendingGalleryPhotos
import com.ronaldcolocho.guerrerobarbershop.domain.model.canManageGalleryPhotos
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.GetCurrentUserUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class GalleryUploadPhase {
    CHECKING_ACCESS, NO_ACCESS, EDITING, PREPARING, PUBLISHING, RESULTS, OPENING_GALLERY, GALLERY_READY
}

internal data class GalleryUploadState(
    val phase: GalleryUploadPhase = GalleryUploadPhase.CHECKING_ACCESS,
    val category: String? = null,
    val categories: Map<String, String> = emptyMap(),
    val photos: List<GalleryUploadPhoto> = emptyList(),
    val message: String? = null
) {
    val publishedCount get() = photos.count { it.published }
    val hasPendingResults get() = phase == GalleryUploadPhase.RESULTS && publishedCount < photos.size
    val busy get() = phase == GalleryUploadPhase.PREPARING || phase == GalleryUploadPhase.PUBLISHING || phase == GalleryUploadPhase.OPENING_GALLERY
}

@HiltViewModel
internal class GalleryUploadViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val getCurrentUser: GetCurrentUserUseCase,
    private val uploader: GalleryUploadRepository,
    private val gallery: GalleryRepository
) : ViewModel() {
    private val sessionUid = auth.currentUser?.uid
    private val mutableState = MutableStateFlow(GalleryUploadState())
    val state = mutableState.asStateFlow()
    private var operation: Job? = null
    private val authListener = FirebaseAuth.AuthStateListener {
        if (it.currentUser?.uid != sessionUid) {
            operation?.cancel()
            clearPhotos()
            mutableState.value = GalleryUploadState(GalleryUploadPhase.NO_ACCESS)
        }
    }

    init {
        auth.addAuthStateListener(authListener)
        verifyAccess()
    }

    fun verifyAccess() {
        if (!isCurrentSession()) {
            mutableState.value = GalleryUploadState(GalleryUploadPhase.NO_ACCESS)
            return
        }
        mutableState.value = GalleryUploadState()
        operation = viewModelScope.launch {
            val result = try {
                val user = getCurrentUser()
                if (user?.uid == sessionUid && user.canManageGalleryPhotos()) {
                    val categories = gallery.getCategories(forceRefresh = true).filter { it.active }.associate { it.id to it.name }
                    GalleryUploadState(GalleryUploadPhase.EDITING, categories = categories,
                        message = if (categories.isEmpty()) "No hay categorías habilitadas para publicar." else null)
                } else GalleryUploadState(GalleryUploadPhase.NO_ACCESS)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                GalleryUploadState(GalleryUploadPhase.NO_ACCESS, message = "No pudimos comprobar tu acceso. Reintenta.")
            }
            if (isCurrentSession()) mutableState.value = result
        }
    }

    fun selectCategory(category: String) {
        val current = mutableState.value
        if (current.phase == GalleryUploadPhase.EDITING && category in current.categories) {
            mutableState.value = current.copy(category = category)
        }
    }

    fun addPhotos(uris: List<Uri>) {
        val current = mutableState.value
        if (current.phase != GalleryUploadPhase.EDITING || current.category == null || !isCurrentSession()) return
        val existing = current.photos.mapTo(mutableSetOf()) { it.source }
        val pending = uris.filter { existing.add(it.toString()) }
        if (pending.isEmpty()) return
        mutableState.value = current.copy(phase = GalleryUploadPhase.PREPARING, message = null)
        operation = viewModelScope.launch {
            val errors = mutableListOf<String>()
            for (uri in pending) {
                val key = UUID.randomUUID().toString()
                var added = false
                try {
                    val photo = uploader.prepare(uri, key)
                    if (!isCurrentSession()) return@launch
                    mutableState.value = mutableState.value.let { it.copy(photos = it.photos + photo) }
                    added = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (invalid: GalleryPhotoValidationException) {
                    errors += requireNotNull(invalid.message)
                } catch (_: Exception) {
                    errors += "No pudimos leer o preparar la foto. Vuelve a seleccionarla."
                } finally {
                    if (!added) uploader.discard(key)
                }
            }
            val message = when (errors.size) {
                0 -> null
                1 -> errors.single()
                else -> "No se pudieron agregar ${errors.size} fotos.\n${errors.distinct().joinToString("\n")}"
            }
            mutableState.value = mutableState.value.copy(phase = GalleryUploadPhase.EDITING, message = message)
        }
    }

    fun removePhoto(key: String) {
        val current = mutableState.value
        if (current.phase != GalleryUploadPhase.EDITING) return
        uploader.discard(key)
        mutableState.value = current.copy(photos = current.photos.filterNot { it.key == key })
    }

    fun publish() {
        val current = mutableState.value
        val category = current.category ?: return
        val title = current.categories[category] ?: return
        val uid = sessionUid ?: return
        if (!isCurrentSession() || current.publishedCount == current.photos.size) return
        if (current.phase != GalleryUploadPhase.EDITING && current.phase != GalleryUploadPhase.RESULTS) return
        mutableState.value = current.copy(phase = GalleryUploadPhase.PUBLISHING, message = null)
        operation = viewModelScope.launch {
            publishPendingGalleryPhotos(current.photos, publish = { uploader.publish(category, title, it, uid) }) { uploaded ->
                val latest = mutableState.value
                mutableState.value = latest.copy(photos = latest.photos.map { if (it.key == uploaded.key) uploaded else it })
            }
            if (isCurrentSession()) mutableState.value = mutableState.value.copy(phase = GalleryUploadPhase.RESULTS)
        }
    }

    fun openGallery() {
        val current = mutableState.value
        if (current.phase != GalleryUploadPhase.RESULTS || current.hasPendingResults || !isCurrentSession()) return
        mutableState.value = current.copy(phase = GalleryUploadPhase.OPENING_GALLERY, message = null)
        operation = viewModelScope.launch {
            try {
                gallery.refreshPublishedPhotos()
                if (isCurrentSession()) mutableState.value = current.copy(phase = GalleryUploadPhase.GALLERY_READY)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (isCurrentSession()) mutableState.value = current.copy(message = "Las fotos se publicaron. Reintenta abrir la galería.")
            }
        }
    }

    private fun isCurrentSession(): Boolean = sessionUid != null && auth.currentUser?.uid == sessionUid

    private fun clearPhotos() {
        mutableState.value.photos.forEach { uploader.discard(it.key) }
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
        clearPhotos()
    }
}
