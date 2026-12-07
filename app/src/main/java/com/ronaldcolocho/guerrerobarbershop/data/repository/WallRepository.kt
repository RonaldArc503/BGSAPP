package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class WallState(val photos: List<GalleryPhoto> = emptyList(), val loading: Boolean = false,
    val hasMore: Boolean = false, val error: String? = null)

@Singleton
class WallRepository @Inject constructor(private val auth: FirebaseAuth, private val firestore: FirebaseFirestore) {
    private val feed = PagedFirestoreFeed()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val state = feed.state.map { page ->
        WallState(page.documents.mapNotNull { doc ->
            doc.getString("imageUrl")?.takeIf(String::isNotBlank)?.let { url ->
                GalleryPhoto(doc.id, "el_muro", url, "Corte de ${doc.getString("userName") ?: "Cliente"}",
                    doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
            }
        }, page.loading, page.hasMore, page.error)
    }.stateIn(scope, SharingStarted.Eagerly, WallState())
    private val mutablePublished = MutableStateFlow<Set<String>>(emptySet())
    val publishedHaircutIds = mutablePublished.asStateFlow()
    private val publishedListeners = mutableListOf<ListenerRegistration>()
    private var activeUid: String? = null
    private var watchedIds = emptyList<String>()
    private var publishedGeneration = 0L

    init {
        auth.addAuthStateListener {
            activeUid = it.currentUser?.uid
            clearPublished()
            refresh()
        }
    }
    fun refresh() {
        feed.start(if (auth.currentUser != null) firestore.collection("wall_posts")
            .orderBy("createdAt", Query.Direction.DESCENDING) else null)
    }
    suspend fun loadMore() = feed.loadMore()

    /** Watch only records the user has actually loaded, in bounded queries of at most 30 IDs. */
    fun watchPublished(haircutIds: List<String>) {
        val uid = auth.currentUser?.uid ?: return
        val ids = haircutIds.distinct().sorted()
        if (ids == watchedIds && activeUid == uid) return
        clearPublished()
        watchedIds = ids
        activeUid = uid
        val generation = publishedGeneration
        val groups = mutableMapOf<Int, Set<String>>()
        ids.chunked(30).forEachIndexed { index, group ->
            publishedListeners += firestore.collection("wall_posts")
                .whereIn(FieldPath.documentId(), group.map { "${uid}_$it" })
                .limit(30)
                .addSnapshotListener { snapshot, error ->
                    if (generation != publishedGeneration || uid != auth.currentUser?.uid) return@addSnapshotListener
                    groups[index] = if (error == null) snapshot?.documents.orEmpty().mapNotNull { it.getString("haircutId") }.toSet() else emptySet()
                    mutablePublished.value = groups.values.flatten().toSet()
                }
        }
    }
    fun clearPublished() {
        publishedGeneration++
        publishedListeners.forEach { it.remove() }
        publishedListeners.clear()
        watchedIds = emptyList()
        mutablePublished.value = emptySet()
    }
    suspend fun publishToWall(haircut: Haircut, userName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(Exception("Inicia sesión para publicar."))
        return try {
            firestore.collection("wall_posts").document("${uid}_${haircut.id}").set(mapOf(
                "userId" to uid, "userName" to userName.take(120), "haircutId" to haircut.id,
                "imageUrl" to haircut.imageUrl, "createdAt" to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
    }
    suspend fun unpublishFromWall(haircutId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(Exception("Inicia sesión para continuar."))
        return try {
            firestore.collection("wall_posts").document("${uid}_$haircutId").delete().await()
            Result.success(Unit)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
    }
}
