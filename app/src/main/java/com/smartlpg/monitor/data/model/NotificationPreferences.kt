package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationPreferences(
    @SerialName("user_id") val userId: String,
    @SerialName("leakage_alerts_enabled") val leakageAlertsEnabled: Boolean = true,
    @SerialName("low_gas_alerts_enabled") val lowGasAlertsEnabled: Boolean = true,
    @SerialName("critical_gas_alerts_enabled") val criticalGasAlertsEnabled: Boolean = true,
    @SerialName("device_offline_alerts_enabled") val deviceOfflineAlertsEnabled: Boolean = true,
    @SerialName("sensor_error_alerts_enabled") val sensorErrorAlertsEnabled: Boolean = true,
    @SerialName("updated_at") val updatedAt: String = "",
)
