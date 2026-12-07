package com.ronaldcolocho.guerrerobarbershop.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.guerrerobarbershop.data.model.ServiceFirestoreDto
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class FirestoreServicesRemoteDataSource @Inject constructor(
    private val firestore: FirebaseFirestore
) : ServicesRemoteDataSource {

    override suspend fun getActiveServices(): List<ServiceFirestoreDto> {
        return firestore.collection(SERVICES_COLLECTION)
            .whereEqualTo("active", true)
            .limit(100)
            .get()
            .await()
            .documents
            .mapNotNull { document ->
                val price = document.get("price") as? Number ?: return@mapNotNull null
                ServiceFirestoreDto(
                    id = document.id,
                    name = document.getString("name")?.trim().orEmpty(),
                    description = document.getString("description")?.trim().orEmpty(),
                    price = price,
                    durationMinutes = (document.getLong("durationMinutes") ?: 0L).toInt(),
                    active = document.getBoolean("active") ?: false,
                    imageUrl = document.getString("imageUrl")
                )
            }
    }

    private companion object {
        const val SERVICES_COLLECTION = "services"
    }
}
