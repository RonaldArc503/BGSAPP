package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.ronaldcolocho.guerrerobarbershop.data.model.ServiceFirestoreDto
import com.ronaldcolocho.guerrerobarbershop.data.remote.ServicesRemoteDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ServicesRepositoryTest {
    private val service = ServiceFirestoreDto("cut", "Corte", "", 5, 30, true, null)

    @Test fun concurrentScreensShareOneFetch() = runBlocking {
        val calls = AtomicInteger()
        val source = object : ServicesRemoteDataSource {
            override suspend fun getActiveServices(): List<ServiceFirestoreDto> {
                calls.incrementAndGet()
                delay(40)
                return listOf(service)
            }
        }
        val repository = ServicesRepositoryImpl(source)
        val results = (1..10).map { async { repository.getActiveServices() } }.awaitAll()
        assertTrue(results.all { it.getOrThrow().single().id == "cut" })
        assertEquals(1, calls.get())
    }

    @Test fun failedLoadCanBeRetried() = runBlocking {
        var attempts = 0
        val repository = ServicesRepositoryImpl(object : ServicesRemoteDataSource {
            override suspend fun getActiveServices(): List<ServiceFirestoreDto> {
                if (++attempts == 1) error("offline")
                return listOf(service)
            }
        })
        assertTrue(repository.getActiveServices().isFailure)
        assertEquals("cut", repository.getActiveServices().getOrThrow().single().id)
        assertEquals(2, attempts)
    }

    @Test fun emptyCatalogCanBeRefetchedImmediately() = runBlocking {
        var catalog = emptyList<ServiceFirestoreDto>()
        val repository = ServicesRepositoryImpl(object : ServicesRemoteDataSource {
            override suspend fun getActiveServices() = catalog
        })

        assertTrue(repository.getActiveServices().getOrThrow().isEmpty())
        catalog = listOf(service)
        assertEquals("cut", repository.getActiveServices().getOrThrow().single().id)
    }

    @Test fun cancellationIsNotReportedAsNetworkFailure() = runBlocking {
        val repository = ServicesRepositoryImpl(object : ServicesRemoteDataSource {
            override suspend fun getActiveServices(): List<ServiceFirestoreDto> = throw CancellationException("cancelled")
        })
        try { repository.getActiveServices(); fail("Cancellation must propagate") }
        catch (_: CancellationException) { }
    }
}
