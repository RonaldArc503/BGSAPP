package com.ronaldcolocho.guerrerobarbershop.domain.usecase

import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import javax.inject.Inject

class LoginUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(email: String, password: String): Result<User> {
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()

        if (trimmedEmail.isEmpty() || trimmedPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("Por favor completa todos los campos."))
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            return Result.failure(IllegalArgumentException("El formato del correo electrónico no es válido."))
        }

        return authRepository.login(trimmedEmail, trimmedPassword)
    }
}
