package com.ronaldcolocho.guerrerobarbershop

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GuerreroBarberShopApp : Application() {
    @javax.inject.Inject lateinit var cutReminders: com.ronaldcolocho.guerrerobarbershop.notifications.CutReminderRepository
    override fun onCreate() {
        super.onCreate()
        AppAttestation.install()
        cutReminders.start()
    }
}
