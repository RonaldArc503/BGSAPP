package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.FavoriteCutsRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.FavoriteCutsState
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryImagePreloader
import com.ronaldcolocho.guerrerobarbershop.data.repository.WallRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryCategory
import com.ronaldcolocho.guerrerobarbershop.domain.model.builtInGalleryCategories
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val loading: Boolean = true,
    val photos: List<GalleryPhoto> = emptyList(),
    val categories: List<GalleryCategory> = builtInGalleryCategories,
    val error: Boolean = false,
    val wallLoading: Boolean = false,
    val wallHasMore: Boolean = false,
    val wallError: String? = null
)

@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val favoritesRepository: FavoriteCutsRepository,
    private val wallRepository: WallRepository,
    private val imagePreloader: GalleryImagePreloader
) : ViewModel() {
    private val isLoading = MutableStateFlow(true)
    private val hasError = MutableStateFlow(false)

    val favoriteState: StateFlow<FavoriteCutsState> = favoritesRepository.state

    val uiState: StateFlow<GalleryUiState> =
        combine(galleryRepository.photos, galleryRepository.categories, wallRepository.state, isLoading, hasError) { catalog, categories, wall, loading, error ->
            GalleryUiState(
                loading = loading,
                photos = wall.photos + catalog.orEmpty(),
                categories = categories,
                error = error,
                wallLoading = wall.loading,
                wallHasMore = wall.hasMore,
                wallError = wall.error
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            GalleryUiState(photos = wallRepository.state.value.photos + galleryRepository.photos.value.orEmpty())
        )

    suspend fun observeCatalog() {
        var firstCheck = true
        while (true) {
            try {
                if (firstCheck) galleryRepository.getPhotos()
                else galleryRepository.checkForPublishedPhotos()
                hasError.value = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                hasError.value = galleryRepository.photos.value == null
            } finally {
                isLoading.value = false
            }
            firstCheck = false
            delay(CATALOG_CHECK_INTERVAL_MS)
        }
    }

    fun prefetch(photos: List<GalleryPhoto>) = imagePreloader.prefetch(photos)
    fun loadMoreWall() { viewModelScope.launch { wallRepository.loadMore() } }
    fun retryWall() = wallRepository.refresh()

    fun setFavorite(photo: GalleryPhoto, isFavorite: Boolean) {
        viewModelScope.launch { favoritesRepository.setFavorite(photo.favoriteKey, isFavorite) }
    }

    private companion object {
        const val CATALOG_CHECK_INTERVAL_MS = 2 * 60 * 1000L
    }
}
