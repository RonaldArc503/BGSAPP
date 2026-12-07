package com.ronaldcolocho.guerrerobarbershop.notifications

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class CutReminderMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        FirebaseAuth.getInstance().currentUser?.uid?.let { CutReminderWork.sync(applicationContext, it) }
    }
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] == "haircut_reminder" && message.data["uid"] == FirebaseAuth.getInstance().currentUser?.uid) {
            CutReminderWork.deliver(applicationContext, message.data)
        }
    }
}
