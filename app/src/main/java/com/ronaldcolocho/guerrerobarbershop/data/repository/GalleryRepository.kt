package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the small gallery catalog in memory briefly. Image bytes are deliberately not cached here:
 * Coil owns image memory and disk caching, which prevents duplicate caches.
 */
@Singleton
class GalleryRepository @Inject constructor() {
    private val cacheMutex = Mutex()
    private var cachedPhotos: List<GalleryPhoto>? = null
    private var cachedAtMillis = 0L

    suspend fun getPhotos(forceRefresh: Boolean = false): List<GalleryPhoto> = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val now = System.currentTimeMillis()
            cachedPhotos?.takeIf { !forceRefresh && now - cachedAtMillis < CATALOG_CACHE_TTL_MS }?.let {
                return@withLock it
            }

            fetchPhotos().also {
                cachedPhotos = it
                cachedAtMillis = now
            }
        }
    }

    private fun fetchPhotos(): List<GalleryPhoto> {
        val connection = (URL(PHOTOS_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            useCaches = true
        }
        return try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("No se pudo cargar la galería.")
            }
            val root = connection.inputStream.bufferedReader().use { it.readText() }
            val photosRoot = JSONObject(root)
            buildList {
                photosRoot.keys().forEach { category ->
                    val categoryObject = photosRoot.optJSONObject(category) ?: return@forEach
                    categoryObject.keys().forEach { id ->
                        val photo = categoryObject.optJSONObject(id) ?: return@forEach
                        val imageUrl = photo.optString("imageUrl").trim()
                        if (photo.optBoolean("active", true) && imageUrl.isNotEmpty()) {
                            add(
                                GalleryPhoto(
                                    id = id,
                                    category = category,
                                    imageUrl = imageUrl,
                                    title = photo.optString("title", category).trim().ifBlank { category },
                                    createdAt = photo.optLong("createdAt", 0L)
                                )
                            )
                        }
                    }
                }
            }.sortedByDescending { it.createdAt }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val PHOTOS_URL = "https://forgedream-default-rtdb.firebaseio.com/photos.json"
        const val CATALOG_CACHE_TTL_MS = 2 * 60 * 1000L
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
    }
}
