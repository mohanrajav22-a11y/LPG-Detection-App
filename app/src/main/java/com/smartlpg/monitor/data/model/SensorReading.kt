package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SensorReading(
    val id: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("total_weight_kg") val totalWeightKg: Double,
    @SerialName("gas_remaining_kg") val gasRemainingKg: Double,
    @SerialName("gas_percentage") val gasPercentage: Double,
    @SerialName("mq6_adc") val mq6Adc: Int,
    @SerialName("leakage_detected") val leakageDetected: Boolean,
    @SerialName("low_gas") val lowGas: Boolean,
    @SerialName("sensor_fault") val sensorFault: Boolean,
    @SerialName("created_at") val createdAt: String,
)
