package com.ronaldcolocho.guerrerobarbershop.data.repository

import android.content.Context
import android.util.AtomicFile
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryCategory
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.PUBLISHED_GALLERY_PHOTO_PREFIX
import com.ronaldcolocho.guerrerobarbershop.domain.model.builtInGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.domain.model.isGalleryCategoryId
import com.ronaldcolocho.guerrerobarbershop.domain.model.visibleInGallery
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Keeps both metadata sources cached while Coil manages the image bytes. */
@Singleton
class GalleryRepository @Inject constructor(@ApplicationContext context: Context) {
    private val legacy = GalleryCatalogCache(File(context.cacheDir, "gallery-catalog-v1.json"), ::fetchLegacyPhotos)
    private val published = GalleryCatalogCache(File(context.cacheDir, "gallery-published-v1.json"), ::fetchNewPhotos)
    private val categoryFile = AtomicFile(File(context.cacheDir, "gallery-categories-v1.json"))
    private val categoryLock = Mutex()
    private val currentCategories = MutableStateFlow(builtInGalleryCategories)
    val categories = currentCategories.asStateFlow()
    private var restoredCategories = false
    private var checkedCategoriesAt = 0L

    val photos = combine(legacy.photos, published.photos, categories) { older, newer, directory ->
        combinePhotos(older, newer)?.visibleInGallery(directory)
    }
        .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), SharingStarted.Eagerly, null)

    suspend fun getPhotos(forceRefresh: Boolean = false, includeHidden: Boolean = false): List<GalleryPhoto> = coroutineScope {
        val directory = async { getCategories(forceRefresh) }
        val older = async { runCatching { legacy.getPhotos(forceRefresh) } }
        val newer = async { runCatching { published.getPhotos(forceRefresh) } }
        val olderResult = older.await()
        val newerResult = newer.await()
        if (olderResult.isFailure && newerResult.isFailure) olderResult.getOrThrow()
        val all = combinePhotos(legacy.photos.value, published.photos.value).orEmpty()
        val activeDirectory = directory.await()
        if (includeHidden) all else all.visibleInGallery(activeDirectory)
    }

    suspend fun checkForPublishedPhotos() = coroutineScope {
        if (legacy.photos.value == null) {
            getPhotos()
        } else {
            val settings = async { getCategories() }
            published.getPhotos(forceRefresh = false)
            settings.await()
        }
        Unit
    }

    suspend fun refreshPublishedPhotos(): List<GalleryPhoto> = published.getPhotos(forceRefresh = true)

    suspend fun getCategories(forceRefresh: Boolean = false): List<GalleryCategory> = withContext(Dispatchers.IO) {
        categoryLock.withLock {
            if (!restoredCategories) {
                runCatching { parseCategories(JSONObject(categoryFile.readFully().toString(Charsets.UTF_8))) }
                    .onSuccess { currentCategories.value = it }
                restoredCategories = true
            }
            val now = System.currentTimeMillis()
            if (forceRefresh || now - checkedCategoriesAt !in 0 until CATEGORY_CHECK_INTERVAL_MS) {
                checkedCategoriesAt = now
                runCatching {
                    val data = readCatalog("$NEW_URL/categories", 12_000)
                    currentCategories.value = parseCategories(data)
                    val output = categoryFile.startWrite()
                    try {
                        output.write(data.toString().toByteArray(Charsets.UTF_8))
                        categoryFile.finishWrite(output)
                    } catch (error: Exception) {
                        categoryFile.failWrite(output)
                    }
                }
            }
            currentCategories.value
        }
    }

    private fun parseCategories(data: JSONObject): List<GalleryCategory> {
        val rows = data.getJSONArray("categories")
        check(rows.length() > 0)
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            val id = row.getString("id")
            val name = row.getString("name")
            check(isGalleryCategoryId(id) && name.isNotBlank())
            GalleryCategory(id, name, row.getBoolean("active"))
        }
    }

    suspend fun deletePublishedPhoto(id: String, uid: String) {
        val catalogId = publishedPhotoId(id)
        val reply = RenderGateway.post("api/admin/catalog/photos/delete", JSONObject().put("id", catalogId), expectedUid = uid)
        check(reply.optBoolean("success")) { "No se pudo confirmar el borrado." }
        published.removePhoto(id)
    }

    internal suspend fun changePublishedPhotoCategory(id: String, category: String, uid: String) {
        require(isGalleryCategoryId(category)) { "Elige una categoría válida." }
        val catalogId = publishedPhotoId(id)
        val body = JSONObject().put("id", catalogId).put("category", category)
        val reply = RenderGateway.post("api/admin/catalog/photos/category", body, expectedUid = uid)
        check(reply.optString("id") == catalogId && reply.optString("category") == category) {
            "No se pudo confirmar el cambio de categoría."
        }
        published.changeCategory(id, category)
    }

    private fun publishedPhotoId(id: String): String {
        val catalogId = id.removePrefix(PUBLISHED_GALLERY_PHOTO_PREFIX)
        require(id != catalogId && PHOTO_ID.matches(catalogId)) { "La foto no pertenece al catálogo administrable." }
        return catalogId
    }

    private fun combinePhotos(older: List<GalleryPhoto>?, newer: List<GalleryPhoto>?): List<GalleryPhoto>? =
        if (older == null && newer == null) null
        else (older.orEmpty() + newer.orEmpty()).sortedByDescending { it.createdAt }

    private fun fetchLegacyPhotos(): List<GalleryPhoto> {
        val root = readCatalog(LEGACY_URL, 15_000)
        return buildList {
            root.keys().forEach { category ->
                val rows = root.optJSONObject(category) ?: return@forEach
                for (id in rows.keys()) {
                    val photo = rows.optJSONObject(id) ?: continue
                    val imageUrl = photo.optString("imageUrl").trim()
                    if (category != "el_muro" && photo.optBoolean("active", true) &&
                        photo.isNull("deletedAt") && imageUrl.isNotEmpty()) {
                        add(GalleryPhoto(
                            id = id,
                            category = category,
                            imageUrl = imageUrl,
                            title = photo.optString("title", category).trim().ifBlank { category },
                            createdAt = photo.optLong("createdAt")
                        ))
                    }
                }
            }
        }
    }

    private fun fetchNewPhotos(): List<GalleryPhoto> = buildList {
        var cursor: String? = null
        val seen = mutableSetOf<String>()
        do {
            val url = cursor?.let { NEW_URL + "?after=" + it } ?: NEW_URL
            val page = readCatalog(url, 35_000)
            val rows = page.getJSONArray("rows")
            for (index in 0 until rows.length()) {
                val photo = rows.getJSONObject(index)
                val id = photo.optString("id")
                val imageUrl = photo.optString("imageUrl")
                val category = photo.optString("category")
                if (PHOTO_ID.matches(id) && category.isNotBlank() && imageUrl.startsWith(NEW_IMAGE_BASE)) {
                    add(GalleryPhoto(
                        id = PUBLISHED_GALLERY_PHOTO_PREFIX + id,
                        category = category,
                        imageUrl = imageUrl,
                        title = photo.optString("title", category).trim().ifBlank { category },
                        createdAt = photo.optLong("createdAt")
                    ))
                }
            }
            cursor = if (page.isNull("next")) null else page.getString("next")
            cursor?.let { check(PHOTO_ID.matches(it) && seen.add(it)) }
        } while (cursor != null)
    }

    private fun readCatalog(url: String, readTimeoutMs: Int): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = readTimeoutMs
            requestMethod = "GET"
        }
        return try {
            check(connection.responseCode in 200..299) { "No se pudo cargar la galería." }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LEGACY_URL = "https://forgedream-default-rtdb.firebaseio.com/photos.json"
        const val NEW_URL = "https://microservicio-render.onrender.com/api/gallery"
        const val NEW_IMAGE_BASE = "https://res.cloudinary.com/x5mkmw7u/image/upload/"
        const val CATEGORY_CHECK_INTERVAL_MS = 2 * 60 * 1000L
        val PHOTO_ID = Regex("[a-f0-9]{32}")
    }
}
