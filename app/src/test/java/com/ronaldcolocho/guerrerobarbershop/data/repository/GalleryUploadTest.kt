package com.ronaldcolocho.guerrerobarbershop.data.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.model.canManageGalleryPhotos
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryUploadTest {
    @Test
    fun `only active administrators can open the upload flow`() {
        val admin = User("uid", "Nombre", "", role = "ADMIN")
        assertTrue(admin.canManageGalleryPhotos())
        assertFalse(admin.copy(status = "DISABLED").canManageGalleryPhotos())
        assertFalse(admin.copy(role = "barber").canManageGalleryPhotos())
        assertFalse(admin.copy(role = "client").canManageGalleryPhotos())
        assertFalse(null.canManageGalleryPhotos())
    }

    @Test
    fun `retry sends only an unconfirmed photo with its original key and file`() = runBlocking {
        val first = photo("one")
        val unconfirmed = photo("two")
        val last = photo("three")
        val batch = linkedMapOf(first.key to first, unconfirmed.key to unconfirmed, last.key to last)
        val attempts = mutableListOf<GalleryUploadPhoto>()
        val serverSavedKeys = mutableSetOf<String>()

        suspend fun upload(photo: GalleryUploadPhoto) {
            attempts += photo
            val newlySaved = serverSavedKeys.add(photo.key)
            if (photo.key == unconfirmed.key && newlySaved) throw IOException("Lost response after saving")
        }

        publishPendingGalleryPhotos(batch.values.toList(), ::upload) { batch[it.key] = it }
        assertEquals(listOf("one", "two", "three"), attempts.map { it.key })
        assertEquals(2, batch.values.count { it.published })
        assertNotNull(batch.getValue(unconfirmed.key).error)

        publishPendingGalleryPhotos(batch.values.toList(), ::upload) { batch[it.key] = it }
        assertEquals(listOf("one", "two", "three", "two"), attempts.map { it.key })
        assertEquals(attempts[1].file, attempts.last().file)
        assertEquals(attempts[1].mimeType, attempts.last().mimeType)
        assertEquals(3, serverSavedKeys.size)
        assertTrue(batch.values.all { it.published && it.error == null })
    }

    private fun photo(key: String) = GalleryUploadPhoto(key, "content://gallery/$key", File("$key.jpg"), "image/jpeg")
}
