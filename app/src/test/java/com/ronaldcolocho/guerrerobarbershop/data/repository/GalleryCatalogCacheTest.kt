package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GalleryCatalogCacheTest {
    @get:Rule val temporary = TemporaryFolder()
    private val photo = GalleryPhoto("one", "hombre", "https://example.com/one.jpg", "Corte \"Niños\"\n2026", 123L)
    private val saved = listOf(photo)
    private fun file() = File(temporary.root, "catalog.json")

    @Test fun `catalog survives a new instance without downloading again while fresh`() = runBlocking {
        GalleryCatalogCache(file(), { saved }, { 1_000L }).getPhotos(false)
        val reopened = GalleryCatalogCache(file(), { error("Must use disk") }, { 2_000L })
        assertEquals(saved, reopened.getPhotos(false))
        assertEquals(saved, reopened.photos.value)
    }

    @Test fun `expired saved photos are published before network refresh and survive failure`() = runBlocking {
        GalleryCatalogCache(file(), { saved }, { 1_000L }).getPhotos(false)
        lateinit var reopened: GalleryCatalogCache
        reopened = GalleryCatalogCache(file(), {
            assertEquals(saved, reopened.photos.value)
            throw IOException("Offline")
        }, { 200_000L })
        expectOffline { reopened.getPhotos(false) }
        assertEquals(saved, reopened.photos.value)
        val disk = GalleryCatalogCache(file(), { error("Saved catalog was lost") }, { 2_000L })
        assertEquals(saved, disk.getPhotos(false))
    }

    @Test fun `forced refresh replaces both memory and persisted catalog even while fresh`() = runBlocking {
        var response = saved
        val cache = GalleryCatalogCache(file(), { response }, { 1_000L })
        cache.getPhotos(false)
        response = listOf(photo.copy(id = "new", imageUrl = "https://example.com/new.jpg"))
        assertEquals(response, cache.getPhotos(true))
        assertEquals(response, cache.photos.value)
        val reopened = GalleryCatalogCache(file(), { error("Must use new saved catalog") }, { 2_000L })
        assertEquals(response, reopened.getPhotos(false))
    }

    @Test fun `automatic checks keep the visible catalog until a new photo arrives`() = runBlocking {
        var time = 1_000L
        var response = saved
        var checks = 0
        val cache = GalleryCatalogCache(file(), {
            checks++
            response.map { it.copy() }
        }, { time })
        val initial = cache.getPhotos(false)

        time += 120_000L
        cache.getPhotos(false)
        assertSame(initial, cache.photos.value)

        time += 120_000L
        response = listOf(photo.copy(id = "new", createdAt = 124L)) + saved
        cache.getPhotos(false)
        assertEquals(3, checks)
        assertEquals(response, cache.photos.value)
    }

    @Test fun `successful empty catalog removes previously saved photos`() = runBlocking {
        GalleryCatalogCache(file(), { saved }, { 1_000L }).getPhotos(false)
        val cache = GalleryCatalogCache(file(), { emptyList() }, { 2_000L })
        assertEquals(emptyList<GalleryPhoto>(), cache.getPhotos(true))
        val reopened = GalleryCatalogCache(file(), { error("Empty catalog is valid") }, { 3_000L })
        assertEquals(emptyList<GalleryPhoto>(), reopened.getPhotos(false))
    }

    @Test fun `confirmed deletion updates the current and saved catalog`() = runBlocking {
        val other = photo.copy(id = "keep")
        val cache = GalleryCatalogCache(file(), { saved + other }, { 1_000L })
        cache.getPhotos(false)
        cache.removePhoto(photo.id)
        assertEquals(listOf(other), cache.photos.value)
        val reopened = GalleryCatalogCache(file(), { error("Must use updated disk cache") }, { 2_000L })
        assertEquals(listOf(other), reopened.getPhotos(false))
    }

    @Test fun `category change keeps the same image and existing favorite in the saved catalog`() = runBlocking {
        val id = "b".repeat(32)
        val published = photo.copy(
            id = "gb_$id",
            imageUrl = "https://res.cloudinary.com/x5mkmw7u/image/upload/v123/guerrero/galeria/hombre/$id.webp"
        )
        val cache = GalleryCatalogCache(file(), { listOf(published, photo) }, { 1_000L })
        cache.getPhotos(false)
        cache.changeCategory(published.id, "ninos")
        val expected = listOf(published.copy(category = "ninos"), photo)
        assertEquals(expected, cache.photos.value)
        val reopened = GalleryCatalogCache(file(), { error("Must use updated disk cache") }, { 2_000L })
        val moved = reopened.getPhotos(false)
        assertEquals(expected, moved)
        assertEquals("hombre:gb_$id", moved.first().favoriteKey)
    }

    @Test fun `damaged disk cache is ignored and repaired by successful response`() = runBlocking {
        file().writeText("{incomplete")
        val cache = GalleryCatalogCache(file(), { saved }, { 1_000L })
        assertNull(cache.photos.value)
        assertEquals(saved, cache.getPhotos(false))
        val reopened = GalleryCatalogCache(file(), { error("Cache should be repaired") }, { 2_000L })
        assertEquals(saved, reopened.getPhotos(false))
    }

    @Test fun `concurrent Home and Gallery loads share a single download`() = runBlocking {
        val calls = AtomicInteger()
        val cache = GalleryCatalogCache(file(), { calls.incrementAndGet(); saved }, { 1_000L })
        val results = List(10) { async(Dispatchers.Default) { cache.getPhotos(false) } }.awaitAll()
        assertEquals(1, calls.get())
        results.forEach { assertEquals(saved, it) }
    }

    @Test fun `clock moving backwards does not leave catalog fresh indefinitely`() = runBlocking {
        GalleryCatalogCache(file(), { saved }, { 200_000L }).getPhotos(false)
        val updated = listOf(photo.copy(id = "after-clock-change"))
        assertEquals(updated, GalleryCatalogCache(file(), { updated }, { 1_000L }).getPhotos(false))
    }

    @Test fun `disk write failure still returns and publishes successful remote photos`() = runBlocking {
        val directory = File(temporary.root, "not-a-file").apply { mkdir() }
        val cache = GalleryCatalogCache(directory, { saved }, { 1_000L })
        assertEquals(saved, cache.getPhotos(false))
        assertEquals(saved, cache.photos.value)
    }

    @Test fun `failed first load does not publish an empty successful catalog`() = runBlocking {
        val cache = GalleryCatalogCache(file(), { throw IOException("Offline") }, { 1_000L })
        expectOffline { cache.getPhotos(false) }
        assertNull(cache.photos.value)
        assertEquals(false, file().exists())
    }

    private suspend fun expectOffline(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected IOException")
        } catch (_: IOException) {
            // A failed refresh is reported while the last successful catalog stays available.
        }
    }
}
