package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class AlertType(val dbValue: String, val displayTitle: String, val priorityOrder: Int) {
    LEAKAGE("LEAKAGE", "LPG Leakage Detected", 0),
    CRITICAL_GAS("CRITICAL_GAS", "Critical Gas Level", 1),
    SENSOR_ERROR("SENSOR_ERROR", "Sensor Error", 2),
    LOW_GAS("LOW_GAS", "Low Gas Warning", 3),
    DEVICE_OFFLINE("DEVICE_OFFLINE", "Device Disconnected", 4);

    companion object {
        fun fromDb(value: String): AlertType {
            return entries.firstOrNull { it.dbValue.equals(value, ignoreCase = true) }
                ?: SENSOR_ERROR
        }
    }
}

enum class AlertSeverity(val dbValue: String) {
    CRITICAL("CRITICAL"),
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    LOW("LOW");

    companion object {
        fun fromDb(value: String): AlertSeverity {
            return entries.firstOrNull { it.dbValue.equals(value, ignoreCase = true) }
                ?: MEDIUM
        }
    }
}

@Serializable
data class AlertDto(
    val id: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("alert_type") val alertType: String,
    val message: String,
    val severity: String,
    @SerialName("is_read") val isRead: Boolean,
    @SerialName("created_at") val createdAt: String,
)

data class AlertItem(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val userId: String,
    val type: AlertType,
    val message: String,
    val severity: AlertSeverity,
    val isRead: Boolean,
    val createdAt: String,
)
