package com.ronaldcolocho.guerrerobarbershop.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryImagePreloader
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class HomeGalleryUiState(
    val loading: Boolean = true,
    val recentBarberPhotos: List<GalleryPhoto> = emptyList(),
    val barberCoverUrls: List<String> = emptyList()
)

/** A stable random sample from the latest Barbería photos, refreshed when Home is recreated. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val imagePreloader: GalleryImagePreloader
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeGalleryUiState())
    val state: StateFlow<HomeGalleryUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            galleryRepository.photos.filterNotNull().collect { photos ->
                val barberPhotos = photos.filter { it.category == BARBERIA_CATEGORY }
                val latest = barberPhotos
                    .sortedByDescending { it.createdAt }
                    .take(RECENT_POOL_SIZE)
                mutableState.value = HomeGalleryUiState(
                    loading = false,
                    recentBarberPhotos = latest.shuffled().take(CAROUSEL_SIZE),
                    barberCoverUrls = barberPhotos.map { it.imageUrl }.distinct()
                )
            }
        }
        viewModelScope.launch {
            try {
                galleryRepository.getPhotos()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false)
            }
        }
    }

    /** Collected only while Home is visible; downloads already started survive navigation. */
    suspend fun preloadGallery() {
        galleryRepository.photos.filterNotNull().collect { photos ->
            imagePreloader.prefetch(photos.filter { it.category == "hombre" })
        }
    }

    private companion object {
        const val BARBERIA_CATEGORY = "mis_cortes"
        const val RECENT_POOL_SIZE = 15
        const val CAROUSEL_SIZE = 6
    }
}
