package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.ronaldcolocho.guerrerobarbershop.data.remote.ServicesRemoteDataSource
import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import com.ronaldcolocho.guerrerobarbershop.domain.repository.ServicesRepository
import javax.inject.Inject

class ServicesRepositoryImpl @Inject constructor(
    private val remoteDataSource: ServicesRemoteDataSource
) : ServicesRepository {

    override suspend fun getActiveServices(): Result<List<Service>> = try {
        Result.success(remoteDataSource.getActiveServices().map { it.toDomain() })
    } catch (exception: Exception) {
        Result.failure(mapToUserFriendlyException(exception))
    }

    private fun mapToUserFriendlyException(exception: Exception): Exception = when (exception) {
        is FirebaseNetworkException -> Exception("No pudimos cargar los servicios. Revisa tu conexión e inténtalo de nuevo.")
        is FirebaseFirestoreException -> Exception("No pudimos cargar los servicios. Inténtalo nuevamente.")
        else -> Exception("Ocurrió un problema al cargar los servicios. Inténtalo nuevamente.")
    }
}
