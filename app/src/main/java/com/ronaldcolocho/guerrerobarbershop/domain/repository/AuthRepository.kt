package com.ronaldcolocho.guerrerobarbershop.domain.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.User

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<User>
    suspend fun register(name: String, email: String, password: String): Result<User>
    fun getCurrentUser(): User?
    suspend fun logout(): Result<Unit>
}
