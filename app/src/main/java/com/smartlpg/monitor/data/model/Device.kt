package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Device(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("device_name") val deviceName: String,
    @SerialName("device_identifier") val deviceIdentifier: String,
    @SerialName("connection_status") val connectionStatus: String = "offline",
    @SerialName("firmware_version") val firmwareVersion: String? = null,
    @SerialName("last_seen") val lastSeen: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class RegisterDeviceResponse(
    val device: Device,
    val settings: DeviceSettings,
    @SerialName("device_token") val deviceToken: String,
)

@Serializable
data class PairDeviceResponse(
    val device: Device,
    val settings: DeviceSettings,
)

@Serializable
data class RotateTokenResponse(
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_token") val deviceToken: String,
    @SerialName("rotated_at") val rotatedAt: String,
)

@Serializable
data class UpdateDeviceConfigResponse(
    val device: Device,
    val settings: DeviceSettings,
    @SerialName("recalculated_reading") val recalculatedReading: SensorReading? = null,
)
