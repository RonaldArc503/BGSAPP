package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Authenticated requests only. No secrets or personal request/response bodies in logs. */
object RenderGateway {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun warmUp() {
        val base = BarberAiClient.baseUrl.trimEnd('/')
        require(base.startsWith("https://")) { "El servicio requiere una conexión segura." }
        val request = Request.Builder().url("$base/health").build()
        client.newCall(request).awaitResult { }
    }

    suspend fun post(path: String, body: JSONObject, requestId: String? = null, expectedUid: String? = null): JSONObject =
        post(path, body.toString().toRequestBody("application/json".toMediaType()), requestId, expectedUid)

    suspend fun postImage(path: String, file: File, mimeType: String, requestId: String, expectedUid: String): JSONObject =
        post(path, file.asRequestBody(mimeType.toMediaType()), requestId, expectedUid)

    private suspend fun post(path: String, body: RequestBody, requestId: String?, expectedUid: String?): JSONObject {
        val user = FirebaseAuth.getInstance().currentUser ?: error("Inicia sesión para continuar.")
        check(expectedUid == null || user.uid == expectedUid) { "La sesión cambió. Intenta nuevamente." }
        val tokenTask = user.getIdToken(false)
        val appCheck = try { FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { null } // Enforcement is enabled on the server after provider registration.
        val token = tokenTask.await().token ?: error("No se pudo verificar tu sesión.")
        val base = BarberAiClient.baseUrl.trimEnd('/')
        require(base.startsWith("https://")) { "El servicio requiere una conexión segura." }
        val request = Request.Builder().url("$base/$path")
            .header("Authorization", "Bearer $token")
            .apply {
                appCheck?.let { header("X-Firebase-AppCheck", it) }
                requestId?.let { header("Idempotency-Key", it) }
            }
            .post(body).build()
        check(FirebaseAuth.getInstance().currentUser?.uid == user.uid) { "La sesión cambió. Intenta nuevamente." }
        val reply = client.newCall(request).awaitResult { response ->
            val result = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
            if (!response.isSuccessful) error(result?.optString("error")?.takeIf { it.isNotBlank() }
                ?: "No pudimos completar la solicitud. Intenta nuevamente.")
            result ?: error("El servicio devolvió una respuesta inválida.")
        }
        check(FirebaseAuth.getInstance().currentUser?.uid == user.uid) { "La sesión cambió. Intenta nuevamente." }
        return reply
    }
}

internal suspend fun <T> Call.awaitResult(read: (Response) -> T): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resumeWith(runCatching { response.use(read) })
            }
        })
    }
