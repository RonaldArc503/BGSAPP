package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

internal data class FeedPage(
    val documents: List<DocumentSnapshot> = emptyList(),
    val loading: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null
)

/** A live first page and explicit cursor pages. Session/revision guards reject late callbacks. */
internal class PagedFirestoreFeed(private val pageSize: Long = 30) {
    private val mutable = MutableStateFlow(FeedPage())
    val state = mutable.asStateFlow()
    private var listener: ListenerRegistration? = null
    private var source: Query? = null
    private var cursor: DocumentSnapshot? = null
    private var revision = 0L
    private var sessionId = 0L
    private var loadingMore = false

    fun start(query: Query?) {
        revision++
        val session = ++sessionId
        listener?.remove()
        listener = null
        source = query
        cursor = null
        loadingMore = false
        mutable.value = FeedPage(loading = query != null)
        if (query == null) return
        listener = query.limit(pageSize).addSnapshotListener { snapshot, error ->
            if (source !== query || session != sessionId) return@addSnapshotListener
            if (snapshot != null && snapshot.documentChanges.isEmpty() && !mutable.value.loading) return@addSnapshotListener
            // Any head change invalidates cursor pages. This prevents gaps after live inserts/deletes.
            revision++
            loadingMore = false
            if (error != null) {
                mutable.value = FeedPage(error = "No se pudieron cargar los datos. Intenta nuevamente.")
            } else {
                val docs = snapshot?.documents.orEmpty()
                cursor = docs.lastOrNull()
                mutable.value = FeedPage(documents = docs, hasMore = docs.size == pageSize.toInt())
            }
        }
    }

    fun remove(documentId: String) {
        val wasLoadingMore = loadingMore
        if (wasLoadingMore) {
            revision++
            loadingMore = false
        }
        mutable.update { page ->
            page.copy(
                documents = page.documents.filterNot { it.id == documentId },
                loading = page.loading && !wasLoadingMore
            )
        }
    }

    suspend fun loadMore() {
        val query = source ?: return
        val after = cursor ?: return
        if (loadingMore || !mutable.value.hasMore) return
        val currentRevision = revision
        loadingMore = true
        mutable.value = mutable.value.copy(loading = true, error = null)
        try {
            val docs = query.startAfter(after).limit(pageSize).get().await().documents
            if (currentRevision != revision || source !== query) return
            cursor = docs.lastOrNull() ?: cursor
            mutable.value = FeedPage(
                documents = (mutable.value.documents + docs).distinctBy { it.id },
                hasMore = docs.size == pageSize.toInt()
            )
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            if (currentRevision == revision) mutable.value = mutable.value.copy(loading = false, error = "No se pudo cargar más. Intenta nuevamente.")
        } finally {
            if (currentRevision == revision) {
                loadingMore = false
                mutable.value = mutable.value.copy(loading = false)
            }
        }
    }
}
