package com.ronaldcolocho.guerrerobarbershop.facefilter

import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUploader
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUrlHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudinaryUrlHelperTest {

    @Test
    fun `optimize injects f_auto q_auto and c_limit into standard cloudinary url`() {
        val original = "https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/cliente_hair_123.jpg"
        val expected = "https://res.cloudinary.com/x5mkmw7u/image/upload/f_auto,q_auto,w_1080,c_limit/v1729350000/cliente_hair_123.jpg"

        val result = CloudinaryUrlHelper.optimize(original)

        assertEquals(expected, result)
    }

    @Test
    fun `optimize respects custom width and quality`() {
        val original = "https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/cliente_hair_123.jpg"
        val expected = "https://res.cloudinary.com/x5mkmw7u/image/upload/f_auto,q_best,w_1440,c_limit/v1729350000/cliente_hair_123.jpg"

        val result = CloudinaryUrlHelper.optimize(original, maxWidth = 1440, quality = "best")

        assertEquals(expected, result)
    }

    @Test
    fun `optimize is idempotent and does not duplicate transformations`() {
        val original = "https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/cliente_hair_123.jpg"

        val firstPass = CloudinaryUrlHelper.optimize(original)
        val secondPass = CloudinaryUrlHelper.optimize(firstPass)

        assertEquals(firstPass, secondPass)
    }

    @Test
    fun `optimize ignores non-cloudinary urls`() {
        val unsplash = "https://images.unsplash.com/photo-1503951914875-452162b0f3f1?auto=format"
        assertEquals(unsplash, CloudinaryUrlHelper.optimize(unsplash))

        val firebaseStorage = "https://firebasestorage.googleapis.com/v0/b/app.appspot.com/o/pic.jpg?alt=media"
        assertEquals(firebaseStorage, CloudinaryUrlHelper.optimize(firebaseStorage))
    }

    @Test
    fun `optimize handles null and blank safely`() {
        assertEquals("", CloudinaryUrlHelper.optimize(null))
        assertEquals("", CloudinaryUrlHelper.optimize(""))
        assertEquals("", CloudinaryUrlHelper.optimize("   "))
    }

    @Test
    fun `rawUrl strips dynamic transformations`() {
        val transformed = "https://res.cloudinary.com/x5mkmw7u/image/upload/f_auto,q_auto,w_1080,c_limit/v1729350000/cliente_hair_123.jpg"
        val raw = CloudinaryUrlHelper.rawUrl(transformed)

        assertEquals("https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/cliente_hair_123.jpg", raw)
    }

    @Test
    fun `extractPublicId extracts id with and without transformations`() {
        val urlWithTransforms = "https://res.cloudinary.com/x5mkmw7u/image/upload/f_auto,q_auto,w_1080,c_limit/v1729350000/cliente_hair_999.jpg"
        assertEquals("cliente_hair_999", CloudinaryUrlHelper.extractPublicId(urlWithTransforms))

        val standardUrl = "https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/cliente_hair_999.jpg"
        assertEquals("cliente_hair_999", CloudinaryUrlHelper.extractPublicId(standardUrl))

        val folderUrl = "https://res.cloudinary.com/x5mkmw7u/image/upload/v1729350000/samples/ecommerce/cliente_hair_999.jpg"
        assertEquals("samples/ecommerce/cliente_hair_999", CloudinaryUrlHelper.extractPublicId(folderUrl))

        val unsplash = "https://images.unsplash.com/photo-1503951914875-452162b0f3f1"
        assertNull(CloudinaryUrlHelper.extractPublicId(unsplash))
    }

}
