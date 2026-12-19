package com.smartlpg.monitor.notifications

import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.smartlpg.monitor.SmartLpgApplication
import com.smartlpg.monitor.data.model.AlertType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmartLpgMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = application as? SmartLpgApplication ?: return
        serviceScope.launch {
            app.container.alertRepository.registerFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val rawType = data["alert_type"] ?: "SENSOR_ERROR"
        val alertType = AlertType.fromDb(rawType)
        val deviceName = data["device_name"]
        val title = message.notification?.title ?: data["title"]
        val body = message.notification?.body ?: data["body"]
        val uniqueId = (data["alert_id"] ?: message.messageId ?: rawType).hashCode()

        NotificationHelper.showAlertNotification(
            context = applicationContext,
            alertType = alertType,
            deviceName = deviceName,
            titleOverride = title,
            bodyOverride = body,
            notificationId = uniqueId,
        )
    }

    companion object {
        fun syncCurrentFcmToken(app: SmartLpgApplication) {
            runCatching {
                if (FirebaseApp.getApps(app).isEmpty()) return
                FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            app.container.alertRepository.registerFcmToken(token)
                        }
                    }
                }
            }
        }
    }
}
