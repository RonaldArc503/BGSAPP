package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.FavoriteCutsRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.FavoriteCutsState
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val loading: Boolean = true,
    val photos: List<GalleryPhoto> = emptyList(),
    val error: Boolean = false
)

@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val favoritesRepository: FavoriteCutsRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()
    val favoriteState: StateFlow<FavoriteCutsState> = favoritesRepository.state

    init {
        load()
    }

    fun load(forceRefresh: Boolean = false) = viewModelScope.launch {
        _uiState.value = _uiState.value.copy(loading = true, error = false)
        _uiState.value = try {
            GalleryUiState(loading = false, photos = galleryRepository.getPhotos(forceRefresh))
        } catch (_: Exception) {
            GalleryUiState(loading = false, error = true)
        }
    }

    fun setFavorite(photo: GalleryPhoto, isFavorite: Boolean) {
        viewModelScope.launch { favoritesRepository.setFavorite(photo.favoriteKey, isFavorite) }
    }
}
