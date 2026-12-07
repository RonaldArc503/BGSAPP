package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Publishes the saved catalog before a network refresh; only successful responses replace it. */
internal class GalleryCatalogCache(
    private val file: File,
    private val fetch: () -> List<GalleryPhoto>,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val mutex = Mutex()
    private val mutablePhotos = MutableStateFlow<List<GalleryPhoto>?>(null)
    val photos = mutablePhotos.asStateFlow()
    private var restored = false
    private var fetchedAt = 0L

    suspend fun getPhotos(forceRefresh: Boolean): List<GalleryPhoto> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!restored) {
                readSavedCatalog()
                restored = true
            }
            val age = now() - fetchedAt
            mutablePhotos.value?.takeIf { !forceRefresh && age in 0 until TTL_MS }?.let {
                return@withLock it
            }
            val fresh = fetch()
            fetchedAt = now()
            mutablePhotos.value = fresh
            // A full disk must not turn a successful network response into a screen error.
            runCatching { saveCatalog(fresh) }
            fresh
        }
    }

    suspend fun removePhoto(id: String) = updatePhotos { photos -> photos.filterNot { it.id == id } }

    suspend fun changeCategory(id: String, category: String) = updatePhotos { photos ->
        photos.map { photo -> if (photo.id == id) photo.copy(category = category) else photo }
    }

    private suspend fun updatePhotos(update: (List<GalleryPhoto>) -> List<GalleryPhoto>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = mutablePhotos.value ?: return@withLock
            val updated = update(current)
            if (updated != current) {
                mutablePhotos.value = updated
                runCatching { saveCatalog(updated) }
            }
        }
    }

    private fun readSavedCatalog() {
        runCatching {
            if (!file.isFile) return
            val root = JsonParser.parseString(file.readText()).asJsonObject
            check(root.get("version").asInt == 1)
            val savedAt = root.get("fetchedAt").asLong
            val saved = root.getAsJsonArray("photos").map { element ->
                val photo = element.asJsonObject
                GalleryPhoto(
                    id = photo.get("id").asString,
                    category = photo.get("category").asString,
                    imageUrl = photo.get("imageUrl").asString.also { check(it.isNotBlank()) },
                    title = photo.get("title").asString,
                    createdAt = photo.get("createdAt").asLong
                )
            }
            fetchedAt = savedAt
            mutablePhotos.value = saved
        }
    }

    private fun saveCatalog(photos: List<GalleryPhoto>) {
        val root = JsonObject().apply {
            addProperty("version", 1)
            addProperty("fetchedAt", fetchedAt)
            add("photos", JsonArray().apply {
                photos.forEach { photo ->
                    add(JsonObject().apply {
                        addProperty("id", photo.id)
                        addProperty("category", photo.category)
                        addProperty("imageUrl", photo.imageUrl)
                        addProperty("title", photo.title)
                        addProperty("createdAt", photo.createdAt)
                    })
                }
            })
        }
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(root.toString())
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private companion object {
        const val TTL_MS = 2 * 60 * 1000L
    }
}
