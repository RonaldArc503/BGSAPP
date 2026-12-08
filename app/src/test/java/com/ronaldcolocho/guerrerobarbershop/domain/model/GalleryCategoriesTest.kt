package com.ronaldcolocho.guerrerobarbershop.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryCategoriesTest {
    @Test
    fun activeCategoryAppearsAfterItsFirstPhotoAndReturnsWhenReactivated() {
        val rizados = builtInGalleryCategories.first { it.id == "rizados" }
        val photo = GalleryPhoto("gb_cut", rizados.id, "https://example.invalid/rizo.jpg", "Corte")
        assertTrue(rizados.active)
        assertFalse(galleryChoices(emptyList(), listOf(rizados)).containsKey(rizados.id))
        assertEquals(mapOf("rizados" to "Rizados"), galleryChoices(listOf(photo), listOf(rizados)))
        assertEquals(emptyMap<String, String>(), galleryChoices(listOf(photo), listOf(rizados.copy(active = false))))
        assertEquals(mapOf("rizados" to "Rizos"), galleryChoices(listOf(photo), listOf(rizados.copy(name = "Rizos"))))
    }

    @Test
    fun photoKeepsItsFavoriteKeyWhenMovedOutOfACustomCategory() {
        val photo = GalleryPhoto("gb_cut", "rizados",
            "https://res.cloudinary.com/cloud/image/upload/v1/guerrero/galeria/rizos_largos/cut.webp", "Corte")
        assertEquals("rizos_largos:gb_cut", photo.favoriteKey)
    }
}
