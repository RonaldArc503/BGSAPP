package com.ronaldcolocho.guerrerobarbershop.data.remote

import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.guerrerobarbershop.data.model.UserDto
import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import kotlinx.coroutines.CancellationException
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
            val user = userDto?.toDomain() ?: User(
                uid = firebaseUser.uid,
                name = firebaseUser.displayName ?: "",
                email = firebaseUser.email ?: email,
                role = "client"
            )
            if (!user.status.equals("ACTIVE", ignoreCase = true)) {
                firebaseAuth.signOut()
                throw IllegalStateException("Esta cuenta fue desactivada. Contacta a la barbería.")
            }
            user
        } else {
            User(
                uid = firebaseUser.uid,
                name = firebaseUser.displayName ?: "",
                email = firebaseUser.email ?: email,
                role = "client"
            )
        }
    }

    override suspend fun signInWithGoogle(idToken: String): User {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val firebaseUser = firebaseAuth.signInWithCredential(credential).await().user
            ?: throw IllegalStateException("No pudimos iniciar sesión con Google.")
        return try {
            val profile = ensureGoogleProfile(firebaseUser)
            if (!profile.status.equals("ACTIVE", ignoreCase = true)) {
                throw IllegalStateException("Esta cuenta fue desactivada. Contacta a la barbería.")
            }
            profile
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (firebaseAuth.currentUser?.uid == firebaseUser.uid) firebaseAuth.signOut()
            throw error
        }
    }

    override suspend fun linkGoogle(uid: String, idToken: String) {
        val firebaseUser = firebaseAuth.currentUser?.takeIf { it.uid == uid }
            ?: throw IllegalStateException("Vuelve a iniciar sesión para vincular Google.")
        firebaseUser.linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    private suspend fun ensureGoogleProfile(firebaseUser: FirebaseUser): User {
        val uid = firebaseUser.uid
        val email = firebaseUser.email.orEmpty()
        val name = firebaseUser.displayName?.trim()?.take(100)?.ifBlank { "Cliente" } ?: "Cliente"
        val target = firestore.collection("users").document(uid)
        return firestore.runTransaction { transaction ->
            val snapshot = transaction.get(target)
            if (snapshot.exists()) {
                checkNotNull(snapshot.toObject(UserDto::class.java)?.toDomain()) { "No pudimos leer tu perfil." }
            } else {
                transaction.set(
                    target,
                    mapOf(
                        "uid" to uid,
                        "name" to name,
                        "email" to email,
                        "role" to "client",
                        "status" to "ACTIVE",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                User(uid = uid, name = name, email = email, role = "client", createdAt = System.currentTimeMillis())
            }
        }.await()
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
            "status" to "ACTIVE",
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

    override suspend fun getCurrentUser(): User? {
        val firebaseUser = firebaseAuth.currentUser ?: return null
        val snapshot = firestore.collection("users").document(firebaseUser.uid).get().await()
        if (!snapshot.exists() && firebaseUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
            val user = ensureGoogleProfile(firebaseUser)
            if (!user.status.equals("ACTIVE", ignoreCase = true)) {
                firebaseAuth.signOut()
                return null
            }
            return user
        }
        val user = snapshot.toObject(UserDto::class.java)?.toDomain() ?: User(
            uid = firebaseUser.uid,
            name = firebaseUser.displayName ?: "",
            email = firebaseUser.email ?: "",
            role = "client"
        )
        if (!user.status.equals("ACTIVE", ignoreCase = true)) {
            firebaseAuth.signOut()
            return null
        }
        return user
    }

    override suspend fun signOut() {
        val usedGoogle = firebaseAuth.currentUser?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
        firebaseAuth.signOut()
        if (usedGoogle) {
            try {
                CredentialManager.create(firebaseAuth.app.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (_: ClearCredentialException) {
                // Firebase has already ended the session.
            }
        }
    }
}
