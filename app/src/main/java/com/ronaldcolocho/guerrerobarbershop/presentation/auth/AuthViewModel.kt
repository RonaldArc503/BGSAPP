package com.ronaldcolocho.guerrerobarbershop.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.GetCurrentUserUseCase
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.LoginUseCase
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.LogoutUseCase
import com.ronaldcolocho.guerrerobarbershop.domain.usecase.RegisterUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val user: User? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val registerUseCase: RegisterUseCase,
    private val getCurrentUserUseCase: GetCurrentUserUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        checkSession()
    }

    fun checkSession() {
        viewModelScope.launch {
            val currentUser = getCurrentUserUseCase()
            if (currentUser != null) {
                _uiState.update {
                    it.copy(
                        isAuthenticated = true,
                        user = currentUser,
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun login(email: String, password: String) {
        if (_uiState.value.isLoading) return

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = loginUseCase(email, password)
            result.fold(
                onSuccess = { user ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            user = user,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Error al iniciar sesión."
                        )
                    }
                }
            )
        }
    }

    fun register(name: String, email: String, password: String, confirmPassword: String) {
        if (_uiState.value.isLoading) return

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = registerUseCase(name, email, password, confirmPassword)
            result.fold(
                onSuccess = { user ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            user = user,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Error al registrar la cuenta."
                        )
                    }
                }
            )
        }
    }

    fun loginWithGoogle(idToken: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            authRepository.loginWithGoogle(idToken).fold(
                onSuccess = { user -> _uiState.value = AuthUiState(isAuthenticated = true, user = user) },
                onFailure = { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.message) }
                }
            )
        }
    }

    suspend fun linkGoogle(uid: String, idToken: String) = authRepository.linkGoogle(uid, idToken)

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun logout(onComplete: () -> Unit = {}) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            logoutUseCase()
            _uiState.update {
                AuthUiState(
                    isLoading = false,
                    isAuthenticated = false,
                    user = null,
                    errorMessage = null
                )
            }
            onComplete()
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
