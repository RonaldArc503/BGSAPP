package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class FavoriteCutsState(
    val isLoading: Boolean = true,
    val photoKeys: Set<String> = emptySet()
)

/** One shared, live source of truth for the authenticated user's favorite gallery cuts. */
@Singleton
class FavoriteCutsRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    private val _state = MutableStateFlow(FavoriteCutsState())
    val state: StateFlow<FavoriteCutsState> = _state.asStateFlow()

    private val writeMutex = Mutex()
    private var activeUid: String? = null
    private var favoritesRegistration: ListenerRegistration? = null
    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        observeUser(firebaseAuth.currentUser?.uid)
    }

    init {
        auth.addAuthStateListener(authListener)
        observeUser(auth.currentUser?.uid)
    }

    suspend fun setFavorite(photoKey: String, isFavorite: Boolean): Boolean = writeMutex.withLock {
        val uid = auth.currentUser?.uid ?: return@withLock false
        val previous = _state.value
        val updatedKeys = if (isFavorite) previous.photoKeys + photoKey else previous.photoKeys - photoKey
        _state.value = FavoriteCutsState(isLoading = false, photoKeys = updatedKeys)

        try {
            val update = if (isFavorite) {
                FieldValue.arrayUnion(photoKey)
            } else {
                FieldValue.arrayRemove(photoKey)
            }
            firestore.collection(USERS_COLLECTION).document(uid)
                .set(mapOf(FAVORITES_FIELD to update), SetOptions.merge())
                .await()
            true
        } catch (_: Exception) {
            if (activeUid == uid) _state.value = previous
            false
        }
    }

    private fun observeUser(uid: String?) {
        if (uid == activeUid && favoritesRegistration != null) return

        favoritesRegistration?.remove()
        favoritesRegistration = null
        activeUid = uid

        if (uid == null) {
            _state.value = FavoriteCutsState(isLoading = false)
            return
        }

        _state.value = FavoriteCutsState(isLoading = true)
        favoritesRegistration = firestore.collection(USERS_COLLECTION).document(uid)
            .addSnapshotListener { snapshot, error ->
                if (uid != activeUid) return@addSnapshotListener
                val keys = snapshot?.get(FAVORITES_FIELD)
                    .let { value -> (value as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty() }
                _state.value = FavoriteCutsState(
                    isLoading = false,
                    photoKeys = if (error == null) keys else _state.value.photoKeys
                )
            }
    }

    private companion object {
        const val USERS_COLLECTION = "users"
        const val FAVORITES_FIELD = "favoritePhotoIds"
    }
}
