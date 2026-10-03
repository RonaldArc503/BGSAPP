package com.ronaldcolocho.guerrerobarbershop.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeGalleryUiState(
    val loading: Boolean = true,
    val recentBarberPhotos: List<GalleryPhoto> = emptyList()
)

/** A stable random sample from the latest Barbería photos, refreshed when Home is recreated. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeGalleryUiState())
    val state: StateFlow<HomeGalleryUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val photos = runCatching { galleryRepository.getPhotos() }.getOrDefault(emptyList())
            val latest = photos.asSequence()
                .filter { it.category == BARBERIA_CATEGORY }
                .sortedByDescending { it.createdAt }
                .take(RECENT_POOL_SIZE)
                .toList()
            mutableState.value = HomeGalleryUiState(
                loading = false,
                recentBarberPhotos = latest.shuffled().take(CAROUSEL_SIZE)
            )
        }
    }

    private companion object {
        const val BARBERIA_CATEGORY = "mis_cortes"
        const val RECENT_POOL_SIZE = 15
        const val CAROUSEL_SIZE = 6
    }
}
