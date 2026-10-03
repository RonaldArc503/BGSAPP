package com.ronaldcolocho.guerrerobarbershop.data.remote

import com.ronaldcolocho.guerrerobarbershop.domain.model.User

interface FirebaseAuthDataSource {
    suspend fun signIn(email: String, password: String): User
    suspend fun signUp(name: String, email: String, password: String): User
    fun getCurrentUser(): User?
    suspend fun signOut()
}
