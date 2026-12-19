package com.smartlpg.monitor.core.util

import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.DeviceSettings
import com.smartlpg.monitor.data.model.SensorReading
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.math.max

enum class GasStatus(val label: String) {
    NORMAL("Normal"),
    LOW_GAS("Low Gas"),
    CRITICAL_GAS("Critical Gas"),
    LEAKAGE_DETECTED("Leakage Detected"),
    DEVICE_OFFLINE("Device Offline"),
    SENSOR_ERROR("Sensor Error"),
}

object GasCalculations {

    /**
     * remaining_lpg = max(0, measured_weight - tare_weight)
     */
    fun calculateRemainingLpgKg(measuredWeightKg: Double, tareWeightKg: Double): Double {
        if (!measuredWeightKg.isFinite() || !tareWeightKg.isFinite()) return 0.0
        return max(0.0, measuredWeightKg - tareWeightKg)
    }

    /**
     * gas_percentage = clamp((remaining_lpg / cylinder_capacity) * 100, 0, 100)
     */
    fun calculateGasPercentage(remainingLpgKg: Double, cylinderCapacityKg: Double): Double {
        if (!remainingLpgKg.isFinite() || !cylinderCapacityKg.isFinite() || cylinderCapacityKg <= 0.0) {
            return 0.0
        }
        return ((remainingLpgKg / cylinderCapacityKg) * 100.0).coerceIn(0.0, 100.0)
    }

    fun isDeviceOnline(
        device: Device?,
        nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
        timeoutSeconds: Long = AppConfig.DEVICE_OFFLINE_TIMEOUT_SECONDS,
    ): Boolean {
        if (device == null) return false
        val lastSeenStr = device.lastSeen ?: return false
        val lastSeenEpoch = runCatching { Instant.parse(lastSeenStr).toEpochMilliseconds() }
            .getOrNull() ?: return false
        val ageMillis = nowEpochMillis - lastSeenEpoch
        return device.connectionStatus.equals("online", ignoreCase = true) &&
            ageMillis <= timeoutSeconds * 1000L
    }

    fun determineGasStatus(
        device: Device?,
        latestReading: SensorReading?,
        settings: DeviceSettings?,
        nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
        timeoutSeconds: Long = AppConfig.DEVICE_OFFLINE_TIMEOUT_SECONDS,
    ): GasStatus {
        val online = isDeviceOnline(device, nowEpochMillis, timeoutSeconds)
        if (!online) {
            return GasStatus.DEVICE_OFFLINE
        }
        if (latestReading == null) {
            return GasStatus.SENSOR_ERROR
        }
        if (latestReading.leakageDetected) {
            return GasStatus.LEAKAGE_DETECTED
        }
        if (latestReading.sensorFault) {
            return GasStatus.SENSOR_ERROR
        }

        val capacity = settings?.cylinderCapacityKg ?: 14.2
        val tare = settings?.tareWeightKg ?: 0.0
        val remaining = calculateRemainingLpgKg(latestReading.totalWeightKg, tare)
        val percentage = calculateGasPercentage(remaining, capacity)

        val criticalThreshold = settings?.criticalGasThreshold ?: 10.0
        val lowThreshold = settings?.lowGasThreshold ?: 20.0

        return when {
            percentage <= criticalThreshold -> GasStatus.CRITICAL_GAS
            percentage <= lowThreshold -> GasStatus.LOW_GAS
            else -> GasStatus.NORMAL
        }
    }
}
