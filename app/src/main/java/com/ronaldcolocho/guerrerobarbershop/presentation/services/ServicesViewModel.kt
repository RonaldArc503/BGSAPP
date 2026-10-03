package com.ronaldcolocho.guerrerobarbershop.presentation.services

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.GetServicesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ServicesUiState(
    val isLoading: Boolean = true,
    val services: List<Service> = emptyList(),
    val errorMessage: String? = null
)

@HiltViewModel
class ServicesViewModel @Inject constructor(
    private val getServicesUseCase: GetServicesUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(ServicesUiState())
    val uiState: StateFlow<ServicesUiState> = _uiState.asStateFlow()

    init { loadServices() }

    fun loadServices() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            getServicesUseCase().fold(
                onSuccess = { services -> _uiState.value = ServicesUiState(isLoading = false, services = services) },
                onFailure = { error -> _uiState.value = ServicesUiState(isLoading = false, errorMessage = error.message ?: "No pudimos cargar los servicios.") }
            )
        }
    }
}
