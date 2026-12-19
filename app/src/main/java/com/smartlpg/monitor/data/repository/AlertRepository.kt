package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.data.model.AlertDto
import com.smartlpg.monitor.data.model.AlertItem
import com.smartlpg.monitor.data.model.AlertSeverity
import com.smartlpg.monitor.data.model.AlertType
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.NotificationPreferences
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class AlertRepository(
    private val supabase: SupabaseClient,
) {
    @Serializable
    private data class FcmTokenUpsert(
        @SerialName("user_id") val userId: String,
        @SerialName("fcm_token") val fcmToken: String,
        val platform: String = "android",
    )

    suspend fun getAlerts(
        deviceIdFilter: String? = null,
        limitCount: Int = 100,
    ): Result<List<AlertItem>> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")

        val devices = supabase.from("devices")
            .select {
                filter { eq("user_id", uid) }
            }
            .decodeList<Device>()
            .associateBy { it.id }

        val alertDtos = supabase.from("alerts")
            .select {
                filter {
                    eq("user_id", uid)
                    if (!deviceIdFilter.isNullOrBlank()) {
                        eq("device_id", deviceIdFilter)
                    }
                }
                order("created_at", Order.DESCENDING)
                limit(limitCount.toLong())
            }
            .decodeList<AlertDto>()

        alertDtos
            .map { dto ->
                AlertItem(
                    id = dto.id,
                    deviceId = dto.deviceId,
                    deviceName = devices[dto.deviceId]?.deviceName ?: "Unknown Device",
                    userId = dto.userId,
                    type = AlertType.fromDb(dto.alertType),
                    message = dto.message,
                    severity = AlertSeverity.fromDb(dto.severity),
                    isRead = dto.isRead,
                    createdAt = dto.createdAt,
                )
            }
            // Highest priority for active/unread LEAKAGE alerts first, then newest timestamp
            .sortedWith(
                compareBy<AlertItem> { if (it.type == AlertType.LEAKAGE && !it.isRead) 0 else 1 }
                    .thenByDescending { it.createdAt },
            )
    }

    suspend fun getUnreadAlertCount(): Result<Int> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching 0
        supabase.from("alerts")
            .select {
                filter {
                    eq("user_id", uid)
                    eq("is_read", false)
                }
            }
            .decodeList<AlertDto>()
            .size
    }

    /**
     * Marks non-leakage alerts (or historical non-active leakage alerts after sensor recovery) as read.
     * Active leakage alerts cannot be silenced or dismissed.
     */
    suspend fun markAlertAsRead(alert: AlertItem, isLeakageCurrentlyActive: Boolean): Result<Unit> =
        runCatching {
            if (alert.type == AlertType.LEAKAGE && isLeakageCurrentlyActive) {
                error("Active LPG leakage alerts cannot be silenced or dismissed until the sensor confirms normal gas levels.")
            }
            supabase.from("alerts")
                .update({
                    set("is_read", true)
                }) {
                    filter { eq("id", alert.id) }
                }
        }

    suspend fun markAllNonLeakageRead(): Result<Unit> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")
        supabase.from("alerts")
            .update({
                set("is_read", true)
            }) {
                filter {
                    eq("user_id", uid)
                    eq("is_read", false)
                    neq("alert_type", AlertType.LEAKAGE.dbValue)
                }
            }
    }

    suspend fun registerFcmToken(fcmToken: String): Result<Unit> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return@runCatching
        if (fcmToken.isBlank()) return@runCatching
        supabase.from("user_fcm_tokens").upsert(
            value = FcmTokenUpsert(userId = uid, fcmToken = fcmToken.trim()),
            onConflict = "user_id,fcm_token",
        )
    }

    suspend fun getNotificationPreferences(): Result<NotificationPreferences> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")
        val existing = supabase.from("notification_preferences")
            .select {
                filter { eq("user_id", uid) }
            }
            .decodeSingleOrNull<NotificationPreferences>()

        existing ?: NotificationPreferences(userId = uid).also { defaults ->
            supabase.from("notification_preferences").upsert(defaults)
        }
    }

    suspend fun updateNotificationPreferences(
        prefs: NotificationPreferences,
    ): Result<NotificationPreferences> = runCatching {
        // Emergency leakage notifications remain enabled for user safety
        val safePrefs = prefs.copy(leakageAlertsEnabled = true)
        supabase.from("notification_preferences")
            .upsert(safePrefs) {
                select()
            }
            .decodeSingle<NotificationPreferences>()
    }

    fun observeAlerts(): Flow<Unit> = callbackFlow {
        val uid = supabase.auth.currentUserOrNull()?.id
        if (uid == null) {
            close()
            return@callbackFlow
        }

        val channel = supabase.channel("alerts-$uid")
        val job = launch {
            runCatching {
                val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "alerts"
                    filter = "user_id=eq.$uid"
                }
                channel.subscribe()
                changes.collect {
                    trySend(Unit)
                }
            }
        }

        awaitClose {
            job.cancel()
            launch {
                runCatching { channel.unsubscribe() }
            }
        }
    }
}
