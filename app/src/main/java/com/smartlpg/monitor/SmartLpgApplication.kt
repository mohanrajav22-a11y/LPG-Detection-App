package com.smartlpg.monitor

import android.app.Application
import com.google.firebase.FirebaseApp
import com.smartlpg.monitor.core.di.AppContainer
import com.smartlpg.monitor.notifications.NotificationHelper

class SmartLpgApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createNotificationChannels(this)
        // Initialize Firebase only when google-services.json is configured
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
    }
}
