package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import javax.inject.Inject

data class RecordClient(val id: String, val name: String)

data class ClientDirectory(val clients: List<RecordClient>, val canDelete: Boolean)

data class ClientHaircutPage(val haircuts: List<Haircut>, val next: DocumentSnapshot?)

class ClientRecordsRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    suspend fun directory(): ClientDirectory {
        val uid = requireSession()
        val clients = mutableListOf<RecordClient>()
        var after: String? = null
        var canDelete: Boolean
        do {
            val body = JSONObject()
            after?.let { body.put("after", it) }
            val response = RenderGateway.post("api/expedientes/clients", body, expectedUid = uid)
            val page = response.getJSONArray("clients")
            for (index in 0 until page.length()) {
                val client = page.getJSONObject(index)
                val name = client.optString("name", "").trim().ifBlank { "Cliente sin nombre" }
                clients.add(RecordClient(client.getString("id"), name))
            }
            canDelete = response.getBoolean("canDelete")
            after = if (response.isNull("next")) null else response.getString("next")
        } while (after != null)
        return ClientDirectory(clients, canDelete)
    }

    suspend fun history(clientId: String, after: DocumentSnapshot?): ClientHaircutPage {
        val uid = requireSession()
        var query = firestore.collection("users").document(clientId).collection("haircuts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
        if (after != null) query = query.startAfter(after)
        val documents = query.limit(HISTORY_PAGE_SIZE.toLong()).get(Source.SERVER).await().documents
        check(auth.currentUser?.uid == uid) { "La sesión cambió. Intenta nuevamente." }
        return ClientHaircutPage(
            haircuts = documents.mapNotNull(DocumentSnapshot::toHaircut),
            next = documents.lastOrNull().takeIf { documents.size == HISTORY_PAGE_SIZE }
        )
    }

    suspend fun delete(clientId: String, haircutId: String) {
        RenderGateway.post(
            "api/haircuts/delete",
            JSONObject().put("clientId", clientId).put("haircutId", haircutId),
            expectedUid = requireSession()
        )
    }

    private fun requireSession(): String =
        checkNotNull(auth.currentUser?.uid) { "Inicia sesión para continuar." }

    private companion object {
        const val HISTORY_PAGE_SIZE = 30
    }
}
