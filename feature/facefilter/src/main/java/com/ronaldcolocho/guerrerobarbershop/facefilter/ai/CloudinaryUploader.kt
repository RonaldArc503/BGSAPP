package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class CloudinaryUploadResult(
    val url: String,
    val publicId: String,
    val uploadId: String,
    val version: Long,
    val signature: String
)

/** Render authorizes a limited upload; Cloudinary credentials stay on the server. */
class CloudinaryUploader {
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS).retryOnConnectionFailure(false).build()

    suspend fun uploadBitmap(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        try {
            val scale = minOf(1f, 2048f / maxOf(bitmap.width, bitmap.height))
            val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1), true) else bitmap
            val bytes = try {
                ByteArrayOutputStream().use { stream ->
                    check(resized.compress(Bitmap.CompressFormat.JPEG, 92, stream))
                    stream.toByteArray()
                }
            } finally { if (resized !== bitmap) resized.recycle() }
            val uploadId = UUID.randomUUID().toString()
            Result.success(send(bytes, uploadId, authorize("tryon", uploadId)).url)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
    }

    suspend fun uploadHaircut(
        jpeg: ByteArray,
        uploadId: String,
        uid: String,
        onUploading: () -> Unit
    ): CloudinaryUploadResult {
        val authorization = authorize("haircut", uploadId, expectedUid = uid)
        onUploading()
        return send(jpeg, uploadId, authorization)
    }

    private suspend fun authorize(
        purpose: String,
        uploadId: String,
        expectedUid: String? = null
    ): JSONObject = RenderGateway.post(
        "api/media/upload-signature",
        JSONObject().put("purpose", purpose).put("uploadId", uploadId),
        expectedUid = expectedUid
    )

    private suspend fun send(bytes: ByteArray, uploadId: String, authorization: JSONObject): CloudinaryUploadResult {
        check(bytes.isNotEmpty() && bytes.size <= 8 * 1024 * 1024) { "La fotografía es demasiado grande o inválida." }
        val params = authorization.getJSONObject("params")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("api_key", authorization.getString("apiKey"))
            .addFormDataPart("signature", authorization.getString("signature"))
        params.keys().forEach { key -> multipart.addFormDataPart(key, params.get(key).toString()) }
        multipart.addFormDataPart("file", "$uploadId.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
        val cloud = authorization.getString("cloudName")
        require(cloud.matches(Regex("[a-zA-Z0-9_-]+")))
        val request = Request.Builder().url("https://api.cloudinary.com/v1_1/$cloud/image/upload")
            .post(multipart.build()).build()
        return client.newCall(request).awaitResult { response ->
            check(response.isSuccessful) { "No pudimos subir la fotografía. Intenta nuevamente." }
            val result = JSONObject(response.body?.string().orEmpty())
            val publicId = result.getString("public_id")
            check(publicId == params.getString("public_id")) { "La fotografía recibida no coincide con la subida." }
            CloudinaryUploadResult(
                url = result.getString("secure_url"), publicId = publicId, uploadId = uploadId,
                version = result.getLong("version"), signature = result.getString("signature")
            )
        }
    }
}
