package com.ronaldcolocho.guerrerobarbershop.notifications

import android.content.Context
import androidx.work.*
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.guerrerobarbershop.GuerreroBarberShopApp
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.RenderGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal object CutReminderWork {
    fun sync(context: Context, uid: String, pauseOnly: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<ReminderSyncWorker>()
            .setInputData(workDataOf("uid" to uid, "pauseOnly" to pauseOnly))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("reminder-sync:$uid").build()
        val name = if (pauseOnly) "reminder-pause:$uid" else "reminder-sync:$uid"
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
    fun deliver(context: Context, data: Map<String, String>) {
        val uid = data["uid"] ?: return
        val key = data["key"]?.takeIf { it.matches(Regex("[a-f0-9]{64}")) } ?: return
        val request = OneTimeWorkRequestBuilder<ReminderDeliveryWorker>()
            .setInputData(workDataOf("uid" to uid, "key" to key, "installationId" to data["installationId"]))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("reminder-delivery:$uid").build()
        WorkManager.getInstance(context).enqueueUniqueWork("reminder-delivery:$uid:$key", ExistingWorkPolicy.KEEP, request)
    }
    fun cancelDelivery(context: Context, uid: String) { WorkManager.getInstance(context).cancelAllWorkByTag("reminder-delivery:$uid") }
    fun cancel(context: Context, uid: String) {
        cancelDelivery(context, uid)
        WorkManager.getInstance(context).cancelAllWorkByTag("reminder-sync:$uid")
    }
}

class ReminderSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = inputData.getString("uid") ?: return Result.success()
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return Result.success()
        val repository = (applicationContext as GuerreroBarberShopApp).cutReminders
        return try {
            if (repository.pendingPause(uid)) repository.savePause(uid)
            else if (!inputData.getBoolean("pauseOnly", false)) repository.syncToken()
            Result.success()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { if (runAttemptCount < 6) Result.retry() else Result.failure() }
    }
}

class ReminderDeliveryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = inputData.getString("uid") ?: return Result.success()
        val key = inputData.getString("key") ?: return Result.success()
        val repository = (applicationContext as GuerreroBarberShopApp).cutReminders
        if (FirebaseAuth.getInstance().currentUser?.uid != uid || repository.isLocallyPaused(uid)
            || repository.installationId != inputData.getString("installationId") || !CutReminderNotifications.permitted(applicationContext)) return Result.success()
        val prefs = applicationContext.getSharedPreferences("cut-reminders", Context.MODE_PRIVATE)
        if (prefs.getString("lastDisplayed:$uid", null) == key) return Result.success()
        return try {
            val result = RenderGateway.post("api/reminders/validate", JSONObject().put("installationId", repository.installationId).put("key", key), expectedUid = uid)
            withContext(Dispatchers.Main.immediate) {
                if (!result.optBoolean("valid") || FirebaseAuth.getInstance().currentUser?.uid != uid ||
                    repository.isLocallyPaused(uid) ||
                    !CutReminderPolicy.canDisplay(result.optLong("cutAt"), result.optInt("day"), System.currentTimeMillis())
                ) return@withContext Result.success()

                // Check again before posting, together with the local pause on the main thread.
                if (prefs.getString("lastDisplayed:$uid", null) == key) return@withContext Result.success()
                if (!prefs.edit().putString("lastDisplayed:$uid", key).commit()) return@withContext Result.retry()
                CutReminderNotifications.show(applicationContext, uid, result.getString("title"), result.getString("body"))
                Result.success()
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { if (runAttemptCount < 3) Result.retry() else Result.success() }
    }
}
