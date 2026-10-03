package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.ronaldcolocho.guerrerobarbershop.data.remote.FirebaseAuthDataSource
import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val dataSource: FirebaseAuthDataSource
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<User> {
        return try {
            val user = dataSource.signIn(email, password)
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    override suspend fun register(name: String, email: String, password: String): Result<User> {
        return try {
            val user = dataSource.signUp(name, email, password)
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    override fun getCurrentUser(): User? {
        return dataSource.getCurrentUser()
    }

    override suspend fun logout(): Result<Unit> {
        return try {
            dataSource.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapFirebaseException(e))
        }
    }

    private fun mapFirebaseException(e: Exception): Exception {
        val userFriendlyMessage = when (e) {
            is FirebaseAuthInvalidUserException -> {
                "No existe una cuenta registrada con este correo electrónico."
            }
            is FirebaseAuthInvalidCredentialsException -> {
                "Credenciales incorrectas. Verifica tu correo y contraseña."
            }
            is FirebaseAuthUserCollisionException -> {
                "Este correo electrónico ya se encuentra registrado. Intenta iniciar sesión."
            }
            is FirebaseAuthWeakPasswordException -> {
                "La contraseña es demasiado débil. Usa al menos 6 caracteres."
            }
            is FirebaseNetworkException -> {
                "Error de conexión. Verifica tu conexión a internet e intenta nuevamente."
            }
            is FirebaseTooManyRequestsException -> {
                "Demasiados intentos fallidos. Por tu seguridad, espera unos minutos antes de volver a intentar."
            }
            is FirebaseAuthException -> {
                when (e.errorCode) {
                    "ERROR_USER_NOT_FOUND" -> "No existe una cuenta con este correo."
                    "ERROR_WRONG_PASSWORD" -> "Contraseña incorrecta."
                    "ERROR_EMAIL_ALREADY_IN_USE" -> "Este correo electrónico ya está registrado."
                    "ERROR_INVALID_EMAIL" -> "El formato de correo no es válido."
                    else -> "No se pudo completar la autenticación. Intenta nuevamente."
                }
            }
            is IllegalArgumentException -> {
                e.message ?: "Datos inválidos."
            }
            else -> {
                "Ocurrió un error inesperado al procesar la solicitud. Intenta nuevamente."
            }
        }
        return Exception(userFriendlyMessage)
    }
}
