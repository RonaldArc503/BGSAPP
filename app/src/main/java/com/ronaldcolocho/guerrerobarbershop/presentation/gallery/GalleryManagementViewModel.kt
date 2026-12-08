package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryCategory
import com.ronaldcolocho.guerrerobarbershop.domain.model.canManageGalleryPhotos
import com.ronaldcolocho.guerrerobarbershop.domain.model.builtInGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.GetCurrentUserUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal const val CHANGE_GALLERY_CATEGORY_ARG = "changeGalleryCategory"

internal data class GalleryManagementState(
    val photos: List<GalleryPhoto> = emptyList(),
    val categories: List<GalleryCategory> = builtInGalleryCategories,
    val selected: Set<String> = emptySet(),
    val loading: Boolean = true,
    val updating: Boolean = false,
    val retryLoad: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

@HiltViewModel
internal class GalleryManagementViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val auth: FirebaseAuth,
    private val getCurrentUser: GetCurrentUserUseCase,
    private val gallery: GalleryRepository
) : ViewModel() {
    val changingCategory = savedStateHandle.get<Boolean>(CHANGE_GALLERY_CATEGORY_ARG) == true
    private val sessionUid = auth.currentUser?.uid
    private val mutableState = MutableStateFlow(GalleryManagementState())
    val state = mutableState.asStateFlow()
    private var operation: Job? = null
    private val authListener = FirebaseAuth.AuthStateListener {
        if (it.currentUser?.uid != sessionUid) {
            operation?.cancel()
            denyAccess()
        }
    }

    init {
        auth.addAuthStateListener(authListener)
        load()
    }

    fun load() {
        if (operation?.isActive == true) return
        if (!isCurrentSession()) {
            denyAccess()
            return
        }
        mutableState.value = GalleryManagementState()
        operation = viewModelScope.launch {
            try {
                val user = getCurrentUser()
                if (user?.uid != sessionUid || !user.canManageGalleryPhotos()) {
                    denyAccess()
                    return@launch
                }
                val published = gallery.refreshPublishedPhotos()
                val photos = if (changingCategory) gallery.getPhotos(includeHidden = true) else published
                val categories = gallery.getCategories(forceRefresh = !changingCategory)
                if (isCurrentSession()) mutableState.value = GalleryManagementState(photos = photos, categories = categories, loading = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (isCurrentSession()) mutableState.value = GalleryManagementState(
                    loading = false, retryLoad = true, error = "No pudimos cargar las fotos."
                )
            }
        }
    }

    fun toggleSelection(id: String) {
        val current = mutableState.value
        if (current.updating || !isCurrentSession() || current.photos.none { it.id == id && it.isPublishedCatalogPhoto }) return
        val selection = if (id in current.selected) current.selected - id else current.selected + id
        mutableState.value = current.copy(selected = selection)
    }

    fun clearSelection() {
        val current = mutableState.value
        if (!current.updating) mutableState.value = current.copy(selected = emptySet())
    }

    fun applySelection(category: String? = null) {
        val current = mutableState.value
        val uid = sessionUid ?: return
        if (current.updating || current.selected.isEmpty() || !isCurrentSession()) return
        if (changingCategory != (category != null) || (category != null && current.categories.none { it.id == category && it.active })) return
        mutableState.value = current.copy(updating = true, error = null, message = null)
        operation = viewModelScope.launch {
            var firstError: String? = null
            var updated = 0
            for (photo in current.photos.filter { it.id in current.selected }) {
                if (!isCurrentSession()) return@launch
                try {
                    val photos = mutableState.value.photos
                    val updatedPhotos = when {
                        category == null -> {
                            gallery.deletePublishedPhoto(photo.id, uid)
                            updated++
                            photos.filterNot { it.id == photo.id }
                        }
                        category != photo.category -> {
                            gallery.changePublishedPhotoCategory(photo.id, category, uid)
                            updated++
                            photos.map { if (it.id == photo.id) it.copy(category = category) else it }
                        }
                        else -> photos
                    }
                    val latest = mutableState.value
                    mutableState.value = latest.copy(photos = updatedPhotos, selected = latest.selected - photo.id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: IOException) {
                    if (firstError == null) firstError = "Revisa tu conexión y vuelve a intentarlo."
                } catch (error: Exception) {
                    if (firstError == null) firstError = error.message ?: "Vuelve a intentarlo."
                }
            }
            if (isCurrentSession()) {
                val latest = mutableState.value
                val message = when {
                    updated == 0 -> null
                    category != null -> {
                        val destination = current.categories.first { it.id == category }.name
                        if (updated == 1) "1 foto cambió a $destination." else "$updated fotos cambiaron a $destination."
                    }
                    updated == 1 -> "Se eliminó 1 foto."
                    else -> "Se eliminaron $updated fotos."
                }
                val action = if (category == null) "borrar" else "cambiar de categoría"
                mutableState.value = latest.copy(
                    updating = false,
                    message = message,
                    error = firstError?.let { "Fotos pendientes de $action: ${latest.selected.size}. $it" }
                )
            }
        }
    }

    private fun isCurrentSession() = sessionUid != null && auth.currentUser?.uid == sessionUid

    private fun denyAccess() {
        val action = if (changingCategory) "cambiar la categoría de las fotos" else "eliminar fotos"
        mutableState.value = GalleryManagementState(loading = false, error = "Solo los administradores pueden $action.")
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
    }
}
