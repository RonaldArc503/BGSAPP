package com.ronaldcolocho.guerrerobarbershop.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.data.repository.FavoriteCutsRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FavoriteCutsUiState(
    val isLoading: Boolean = true,
    val photos: List<GalleryPhoto> = emptyList(),
    val error: Boolean = false
)

@HiltViewModel
class FavoriteCutsViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
    private val favoritesRepository: FavoriteCutsRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(FavoriteCutsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            favoritesRepository.state.collectLatest { favorites ->
                if (favorites.isLoading) {
                    _uiState.value = FavoriteCutsUiState(isLoading = true)
                } else if (favorites.photoKeys.isEmpty()) {
                    _uiState.value = FavoriteCutsUiState(isLoading = false)
                } else {
                    loadPhotos(favorites.photoKeys)
                }
            }
        }
    }

    fun removeFavorite(photo: GalleryPhoto) {
        viewModelScope.launch { favoritesRepository.setFavorite(photo.favoriteKey, false) }
    }

    fun refresh() {
        val keys = favoritesRepository.state.value.photoKeys
        if (keys.isNotEmpty()) viewModelScope.launch { loadPhotos(keys, forceRefresh = true) }
    }

    private suspend fun loadPhotos(keys: Set<String>, forceRefresh: Boolean = false) {
        _uiState.value = _uiState.value.copy(isLoading = true, error = false)
        _uiState.value = try {
            FavoriteCutsUiState(
                isLoading = false,
                photos = galleryRepository.getPhotos(forceRefresh).filter { it.favoriteKey in keys }
            )
        } catch (_: Exception) {
            FavoriteCutsUiState(isLoading = false, error = true)
        }
    }
}
