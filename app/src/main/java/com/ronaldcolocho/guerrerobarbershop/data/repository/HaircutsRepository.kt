package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUploadResult
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUploader
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class HaircutsState(
    val isLoading: Boolean = true,
    val haircuts: List<Haircut> = emptyList(),
    val hasMore: Boolean = false,
    val error: String? = null
)

internal fun DocumentSnapshot.toHaircut(): Haircut? =
    getString("imageUrl")?.takeIf(String::isNotBlank)?.let { url ->
        Haircut(id, url, getTimestamp("createdAt")?.toDate()?.time ?: 0L)
    }

@Singleton
class HaircutsRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    private val uploader = CloudinaryUploader()
    private val feed = PagedFirestoreFeed()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeUid: String? = null
    val state = feed.state.map { page ->
        HaircutsState(page.loading, page.documents.mapNotNull(DocumentSnapshot::toHaircut), page.hasMore, page.error)
    }.stateIn(scope, SharingStarted.Eagerly, HaircutsState())

    init { auth.addAuthStateListener { observeUser(it.currentUser?.uid) } }

    private fun observeUser(uid: String?) {
        activeUid = uid
        feed.start(uid?.let {
            firestore.collection("users").document(it).collection("haircuts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
        })
    }
    fun refresh() = observeUser(auth.currentUser?.uid)
    suspend fun loadMore() = feed.loadMore()

    val currentUserId: String? get() = auth.currentUser?.uid

    suspend fun prepareUploads() = RenderGateway.warmUp()

    suspend fun uploadHaircut(jpeg: ByteArray, uploadId: String, uid: String, onUploading: () -> Unit) =
        uploader.uploadHaircut(jpeg, uploadId, uid, onUploading)

    suspend fun saveHaircut(upload: CloudinaryUploadResult, uid: String) {
        RenderGateway.post(
            "api/haircuts",
            JSONObject().put("uploadId", upload.uploadId).put("publicId", upload.publicId)
                .put("version", upload.version).put("signature", upload.signature),
            expectedUid = uid
        )
    }

    suspend fun deleteHaircut(haircutId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            RenderGateway.post("api/haircuts/delete", JSONObject().put("haircutId", haircutId), expectedUid = uid)
            if (activeUid == uid) feed.remove(haircutId)
            true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { false }
    }
}
