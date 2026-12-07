package com.ronaldcolocho.guerrerobarbershop.domain.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.User

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<User>
    suspend fun loginWithGoogle(idToken: String): Result<User>
    suspend fun linkGoogle(uid: String, idToken: String): Result<Unit>
    suspend fun register(name: String, email: String, password: String): Result<User>
    suspend fun getCurrentUser(): User?
    suspend fun logout(): Result<Unit>
}
