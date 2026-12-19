package com.smartlpg.monitor.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smartlpg.monitor.MainActivity
import com.smartlpg.monitor.R
import com.smartlpg.monitor.data.model.AlertType

object NotificationHelper {
    const val CHANNEL_LEAKAGE = "lpg_alerts_leakage"
    const val CHANNEL_GENERAL = "lpg_alerts_general"
    const val EXTRA_NAV_DESTINATION = "extra_nav_destination"

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val leakageChannel = NotificationChannel(
            CHANNEL_LEAKAGE,
            context.getString(R.string.notification_channel_leakage_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_leakage_desc)
            enableLights(true)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 800)
            setSound(alarmSound, audioAttributes)
            setBypassDnd(true)
        }

        val generalChannel = NotificationChannel(
            CHANNEL_GENERAL,
            context.getString(R.string.notification_channel_general_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_general_desc)
            enableLights(true)
            enableVibration(true)
        }

        manager.createNotificationChannel(leakageChannel)
        manager.createNotificationChannel(generalChannel)
    }

    fun showAlertNotification(
        context: Context,
        alertType: AlertType,
        deviceName: String?,
        titleOverride: String? = null,
        bodyOverride: String? = null,
        notificationId: Int = alertType.ordinal + 1000,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val (defaultTitle, defaultBody) = when (alertType) {
            AlertType.LEAKAGE ->
                "LPG LEAKAGE DETECTED!" to
                    "Possible LPG leakage detected. Follow the recommended emergency safety procedure."
            AlertType.LOW_GAS ->
                "LPG Level Low" to "Your LPG cylinder is running low."
            AlertType.CRITICAL_GAS ->
                "LPG Almost Empty" to "Your remaining LPG level is critically low."
            AlertType.DEVICE_OFFLINE ->
                "Device Disconnected" to "Your LPG monitoring device has stopped communicating."
            AlertType.SENSOR_ERROR ->
                "Sensor Error" to "Please inspect the monitoring device."
        }

        val finalTitle = titleOverride?.takeIf { it.isNotBlank() } ?: defaultTitle
        val baseBody = bodyOverride?.takeIf { it.isNotBlank() } ?: defaultBody
        val finalBody = if (!deviceName.isNullOrBlank() && !baseBody.contains(deviceName)) {
            "$baseBody ($deviceName)"
        } else {
            baseBody
        }

        val isLeakage = alertType == AlertType.LEAKAGE
        val channelId = if (isLeakage) CHANNEL_LEAKAGE else CHANNEL_GENERAL

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_DESTINATION, "alerts")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_lpg_notification)
            .setContentTitle(finalTitle)
            .setContentText(finalBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(finalBody))
            .setPriority(
                if (isLeakage) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH,
            )
            .setCategory(
                if (isLeakage) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS,
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(!isLeakage)
            .setOngoing(isLeakage)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }
}
