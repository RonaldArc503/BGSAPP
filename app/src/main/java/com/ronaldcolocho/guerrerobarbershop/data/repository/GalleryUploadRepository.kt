package com.ronaldcolocho.guerrerobarbershop.data.repository

import android.content.Context
import android.net.Uri
import com.ronaldcolocho.guerrerobarbershop.domain.model.publishableGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class GalleryUploadPhoto(
    val key: String,
    val source: String,
    val file: File,
    val mimeType: String,
    val published: Boolean = false,
    val error: String? = null
)

internal class GalleryPhotoValidationException(message: String) : IllegalArgumentException(message)

internal class GalleryUploadRepository @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun prepare(uri: Uri, key: String): GalleryUploadPhoto = withContext(Dispatchers.IO) {
        val file = stagingFile(key)
        val source = context.contentResolver.openInputStream(uri) ?: throw IOException("No se pudo abrir la foto.")
        source.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var size = 0
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    size += read
                    if (size > MAX_PHOTO_BYTES) throw GalleryPhotoValidationException("La foto supera el límite de $MAX_PHOTO_MB MB.")
                    output.write(buffer, 0, read)
                }
            }
        }
        val mimeType = detectMimeType(file) ?: throw GalleryPhotoValidationException("La foto debe ser un archivo JPG, PNG o WebP válido.")
        GalleryUploadPhoto(key, uri.toString(), file, mimeType)
    }

    suspend fun publish(category: String, photo: GalleryUploadPhoto, uid: String) {
        val title = publishableGalleryCategories.getValue(category)
        val path = Uri.Builder().path("api/admin/catalog/photos")
            .appendQueryParameter("category", category)
            .appendQueryParameter("title", title)
            .build().toString()
        val result = RenderGateway.postImage(path, photo.file, photo.mimeType, photo.key, uid)
        check(result.optString("id").matches(PHOTO_ID)) { "La publicación quedó sin confirmar. Reintenta esta foto." }
    }

    fun discard(key: String) { stagingFile(key).delete() }

    private fun stagingFile(key: String) = File(context.cacheDir, "gallery-upload-$key")

    private fun detectMimeType(file: File): String? = RandomAccessFile(file, "r").use { image ->
        val length = image.length()
        if (length < 4) return@use null
        val header = ByteArray(minOf(length, 12L).toInt()).also(image::readFully)
        when {
            header[0] == 0xff.toByte() && header[1] == 0xd8.toByte() -> {
                image.seek(length - 2)
                if (image.readUnsignedShort() == 0xffd9) "image/jpeg" else null
            }
            header.size >= PNG_SIGNATURE.size && PNG_SIGNATURE.indices.all { header[it] == PNG_SIGNATURE[it] } -> "image/png"
            header.size == 12 && header.decodeToString(0, 4) == "RIFF" && header.decodeToString(8, 12) == "WEBP" -> "image/webp"
            else -> null
        }
    }

    private companion object {
        const val MAX_PHOTO_MB = 7
        const val MAX_PHOTO_BYTES = MAX_PHOTO_MB * 1024 * 1024
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val PHOTO_ID = Regex("[a-f0-9]{32}")
    }
}

internal suspend fun publishPendingGalleryPhotos(
    photos: List<GalleryUploadPhoto>,
    publish: suspend (GalleryUploadPhoto) -> Unit,
    onResult: (GalleryUploadPhoto) -> Unit
) {
    for (photo in photos) {
        if (photo.published) continue
        val updated = try {
            publish(photo)
            photo.copy(published = true, error = null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            photo.copy(error = "No se pudo confirmar la subida. Revisa la conexión y reintenta.")
        } catch (error: Exception) {
            photo.copy(error = error.message ?: "No se pudo publicar esta foto.")
        }
        onResult(updated)
    }
}
