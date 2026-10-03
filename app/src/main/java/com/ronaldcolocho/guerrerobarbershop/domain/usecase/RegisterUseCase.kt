package com.ronaldcolocho.guerrerobarbershop.domain.usecase

import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import javax.inject.Inject

class RegisterUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(
        name: String,
        email: String,
        password: String,
        confirmPassword: String
    ): Result<User> {
        val trimmedName = name.trim()
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()
        val trimmedConfirmPassword = confirmPassword.trim()

        if (trimmedName.isEmpty() || trimmedEmail.isEmpty() || trimmedPassword.isEmpty() || trimmedConfirmPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("Por favor completa todos los campos del registro."))
        }

        if (trimmedName.length < 2) {
            return Result.failure(IllegalArgumentException("El nombre debe tener al menos 2 caracteres."))
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            return Result.failure(IllegalArgumentException("El formato del correo electrónico no es válido."))
        }

        if (trimmedPassword.length < 6) {
            return Result.failure(IllegalArgumentException("La contraseña debe tener al menos 6 caracteres."))
        }

        if (trimmedPassword != trimmedConfirmPassword) {
            return Result.failure(IllegalArgumentException("Las contraseñas no coinciden. Verifícalas e intenta nuevamente."))
        }

        return authRepository.register(trimmedName, trimmedEmail, trimmedPassword)
    }
}
