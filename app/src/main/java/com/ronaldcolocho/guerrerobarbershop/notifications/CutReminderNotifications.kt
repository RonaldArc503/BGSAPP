package com.ronaldcolocho.guerrerobarbershop.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.guerrerobarbershop.GuerreroBarberShopApp
import com.ronaldcolocho.guerrerobarbershop.MainActivity
import com.ronaldcolocho.guerrerobarbershop.R

internal object CutReminderNotifications {
    private const val CHANNEL = "haircut_reminders"
    private const val ID = 6011
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Recordatorios de corte", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Un toque de humor los días 6, 7, 8 y 11 después de tu corte confirmado."
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
    fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            && NotificationManagerCompat.from(context).areNotificationsEnabled()
            && context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun cancel(context: Context) { NotificationManagerCompat.from(context).cancel(ID) }

    fun show(context: Context, uid: String, title: String, body: String) {
        if (!permitted(context)) return
        val open = PendingIntent.getActivity(context, ID, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val pause = PendingIntent.getBroadcast(context, ID, Intent(context, PauseCutRemindersReceiver::class.java)
            .putExtra("uid", uid), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_cut_reminder).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open)
            .setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_cut_reminder, "Pausar recordatorios", pause).build()
        try {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(ID)
            manager.notify(ID, notification)
        }
        catch (_: SecurityException) { /* Permission can be revoked between checking and posting. */ }
    }
}

class PauseCutRemindersReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra("uid") == FirebaseAuth.getInstance().currentUser?.uid) {
            (context.applicationContext as GuerreroBarberShopApp).cutReminders.pause()
        }
    }
}
