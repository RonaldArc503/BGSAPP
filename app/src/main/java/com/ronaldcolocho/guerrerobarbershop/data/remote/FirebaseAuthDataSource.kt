package com.ronaldcolocho.guerrerobarbershop.data.remote

import com.ronaldcolocho.guerrerobarbershop.domain.model.User

interface FirebaseAuthDataSource {
    suspend fun signIn(email: String, password: String): User
    suspend fun signInWithGoogle(idToken: String): User
    suspend fun linkGoogle(uid: String, idToken: String)
    suspend fun signUp(name: String, email: String, password: String): User
    suspend fun getCurrentUser(): User?
    suspend fun signOut()
}
