package com.ronaldcolocho.guerrerobarbershop.notifications

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.messaging.FirebaseMessaging
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class CutReminderState(
    val loading: Boolean = true,
    val active: Boolean = false,
    val activating: Boolean = false,
    val pausePending: Boolean = false,
    val error: String? = null
)

@Singleton
class CutReminderRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("cut-reminders", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private var started = false
    private var activeUid: String? = null
    private var listener: ListenerRegistration? = null
    private var activation: Any? = null
    private var listenerRevision = 0L
    private val mutableState = MutableStateFlow(CutReminderState())
    val state = mutableState.asStateFlow()
    val installationId: String by lazy {
        val file = File(context.noBackupFilesDir, "cut-reminder-installation")
        file.takeIf { it.exists() }?.readText()?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
            ?: UUID.randomUUID().toString().also { file.writeText(it) }
    }

    fun start() {
        if (started) return
        started = true
        CutReminderNotifications.createChannel(context)
        auth.addAuthStateListener { observeUser(it.currentUser?.uid) }
    }

    private fun observeUser(uid: String?) {
        if (activeUid == uid && listener != null) return
        listener?.remove()
        listener = null
        val revision = ++listenerRevision
        if (activeUid != uid) {
            activeUid?.let { CutReminderWork.cancel(context, it) }
            CutReminderNotifications.cancel(context)
            activation = null
            activeUid = uid
            mutableState.value = CutReminderState(
                loading = uid != null && !prefs.contains("paused:$uid"),
                active = uid != null && !isLocallyPaused(uid),
                pausePending = uid != null && pendingPause(uid)
            )
        }
        if (uid == null) {
            mutableState.value = CutReminderState(loading = false)
            return
        }

        listener = firestore.collection("cutReminders").document(uid)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (uid != activeUid || revision != listenerRevision) return@addSnapshotListener
                val current = mutableState.value.copy(loading = false)
                if (error != null) {
                    mutableState.value = current.copy(error = "No pudimos consultar los recordatorios. Reintenta desde Configuración.")
                    return@addSnapshotListener
                }
                if (snapshot == null || snapshot.metadata.isFromCache || current.activating) {
                    mutableState.value = current
                    return@addSnapshotListener
                }
                val pending = pendingPause(uid)
                val active = !pending && snapshot.getBoolean("paused") == false &&
                    snapshot.getString("installationId") == installationId
                prefs.edit().putBoolean("paused:$uid", !active).apply()
                mutableState.value = current.copy(active = active, pausePending = pending)
                if (!active) {
                    CutReminderWork.cancelDelivery(context, uid)
                    CutReminderNotifications.cancel(context)
                }
            }
        CutReminderWork.sync(context, uid, pauseOnly = pendingPause(uid))
    }

    fun isLocallyPaused(uid: String) = prefs.getBoolean("paused:$uid", true)
    fun refresh() {
        listener?.remove()
        listener = null
        mutableState.value = mutableState.value.copy(error = null)
        observeUser(auth.currentUser?.uid)
    }
    fun pendingPause(uid: String) = prefs.getBoolean("pausePending:$uid", false)

    fun pause() {
        val uid = auth.currentUser?.uid ?: return
        if (activeUid == uid) {
            activation = null
            mutableState.value = mutableState.value.copy(
                active = false, activating = false, pausePending = true, error = null
            )
        }
        prefs.edit().putBoolean("paused:$uid", true).putBoolean("pausePending:$uid", true).commit()
        CutReminderWork.cancelDelivery(context, uid)
        CutReminderNotifications.cancel(context)
        CutReminderWork.sync(context, uid, pauseOnly = true)
        scope.launch {
            try { savePause(uid) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* WorkManager retries the pending pause. */ }
        }
    }

    suspend fun savePause(uid: String): Unit = withContext(Dispatchers.Main.immediate) {
        mutex.withLock {
            if (auth.currentUser?.uid != uid || !pendingPause(uid)) return@withLock
            RenderGateway.post(
                "api/reminders/preferences",
                JSONObject().put("action", "pause").put("installationId", installationId),
                expectedUid = uid
            )
            prefs.edit().putBoolean("pausePending:$uid", false).apply()
            if (activeUid == uid) {
                mutableState.value = mutableState.value.copy(active = false, pausePending = false)
            }
        }
    }

    fun enable() {
        val uid = auth.currentUser?.uid ?: return
        if (activeUid != uid || activation != null) return
        val request = Any()
        activation = request
        mutableState.value = mutableState.value.copy(loading = false, activating = true, error = null)
        scope.launch {
            try {
                // Token registration can take time. It must never delay a pause.
                val token = withTimeoutOrNull(15_000L) { FirebaseMessaging.getInstance().token.await() }
                    ?: error("Tiempo de espera del registro de notificaciones agotado.")
                mutex.withLock {
                    if (activation !== request || auth.currentUser?.uid != uid) return@withLock
                    RenderGateway.post(
                        "api/reminders/preferences",
                        JSONObject().put("action", "enable").put("installationId", installationId).put("token", token),
                        expectedUid = uid
                    )
                    // A pause pressed while the request was in flight is queued behind this write.
                    if (activation !== request || auth.currentUser?.uid != uid) return@withLock
                    prefs.edit().putBoolean("paused:$uid", false).putBoolean("pausePending:$uid", false).apply()
                    mutableState.value = mutableState.value.copy(active = true, pausePending = false)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (activation === request) {
                    mutableState.value = mutableState.value.copy(error = "No pudimos activar los recordatorios. Comprueba tu conexión e intenta nuevamente.")
                }
            } finally {
                if (activation === request) {
                    activation = null
                    mutableState.value = mutableState.value.copy(activating = false)
                }
            }
        }
    }

    suspend fun syncToken() {
        val uid = auth.currentUser?.uid ?: return
        if (isLocallyPaused(uid)) return
        val token = FirebaseMessaging.getInstance().token.await()
        RenderGateway.post("api/reminders/preferences", JSONObject().put("action", "sync")
            .put("installationId", installationId).put("token", token), expectedUid = uid)
    }
}
