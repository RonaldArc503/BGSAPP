package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.ronaldcolocho.guerrerobarbershop.data.remote.ServicesRemoteDataSource
import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import com.ronaldcolocho.guerrerobarbershop.domain.repository.ServicesRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ServicesRepositoryImpl @Inject constructor(
    private val remoteDataSource: ServicesRemoteDataSource
) : ServicesRepository {
    private val mutex = Mutex()
    private var cached: List<Service>? = null
    private var fetchedAt = 0L

    override suspend fun getActiveServices(): Result<List<Service>> = mutex.withLock {
        val now = System.nanoTime() / 1_000_000
        cached?.takeIf { now - fetchedAt in 0 until 60_000 }?.let { return@withLock Result.success(it) }
        try {
            val fresh = remoteDataSource.getActiveServices().map { it.toDomain() }
            cached = fresh.takeIf { it.isNotEmpty() }
            fetchedAt = System.nanoTime() / 1_000_000
            Result.success(fresh)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (exception: Exception) { Result.failure(mapToUserFriendlyException(exception)) }
    }

    private fun mapToUserFriendlyException(exception: Exception): Exception = when (exception) {
        is FirebaseNetworkException -> Exception("No pudimos cargar los servicios. Revisa tu conexión e inténtalo de nuevo.")
        is FirebaseFirestoreException -> Exception("No pudimos cargar los servicios. Inténtalo nuevamente.")
        else -> Exception("Ocurrió un problema al cargar los servicios. Inténtalo nuevamente.")
    }
}
