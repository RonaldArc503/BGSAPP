package com.ronaldcolocho.guerrerobarbershop.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.guerrerobarbershop.data.model.UserDto
import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FirebaseAuthDataSourceImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : FirebaseAuthDataSource {

    override suspend fun signIn(email: String, password: String): User {
        val authResult = firebaseAuth.signInWithEmailAndPassword(email, password).await()
        val firebaseUser = authResult.user ?: throw IllegalStateException("Error al autenticar usuario.")

        val snapshot = firestore.collection("users").document(firebaseUser.uid).get().await()
        return if (snapshot.exists()) {
            val userDto = snapshot.toObject(UserDto::class.java)
            userDto?.toDomain() ?: User(
                uid = firebaseUser.uid,
                name = firebaseUser.displayName ?: "",
                email = firebaseUser.email ?: email,
                role = "client"
            )
        } else {
            User(
                uid = firebaseUser.uid,
                name = firebaseUser.displayName ?: "",
                email = firebaseUser.email ?: email,
                role = "client"
            )
        }
    }

    override suspend fun signUp(name: String, email: String, password: String): User {
        val authResult = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
        val firebaseUser = authResult.user ?: throw IllegalStateException("Error al crear usuario en Firebase.")

        // Actualizar displayName en Firebase Auth
        val profileUpdates = UserProfileChangeRequest.Builder()
            .setDisplayName(name)
            .build()
        firebaseUser.updateProfile(profileUpdates).await()

        // Guardar perfil en Firestore users/{uid} con rol strictly "client"
        val userMap = hashMapOf(
            "uid" to firebaseUser.uid,
            "name" to name,
            "email" to email,
            "role" to "client",
            "createdAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("users").document(firebaseUser.uid).set(userMap).await()

        return User(
            uid = firebaseUser.uid,
            name = name,
            email = email,
            role = "client",
            createdAt = System.currentTimeMillis()
        )
    }

    override fun getCurrentUser(): User? {
        val firebaseUser = firebaseAuth.currentUser ?: return null
        return User(
            uid = firebaseUser.uid,
            name = firebaseUser.displayName ?: "",
            email = firebaseUser.email ?: "",
            role = "client"
        )
    }

    override suspend fun signOut() {
        firebaseAuth.signOut()
    }
}
