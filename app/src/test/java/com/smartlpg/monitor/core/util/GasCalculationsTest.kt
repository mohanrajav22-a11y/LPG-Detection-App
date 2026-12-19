package com.smartlpg.monitor.core.util

import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.DeviceSettings
import com.smartlpg.monitor.data.model.SensorReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GasCalculationsTest {

    @Test
    fun calculateRemainingLpgKg_clampsAtZeroWhenMeasuredBelowTare() {
        assertEquals(0.0, GasCalculations.calculateRemainingLpgKg(14.5, 15.3), 0.0001)
        assertEquals(14.2, GasCalculations.calculateRemainingLpgKg(29.5, 15.3), 0.0001)
    }

    @Test
    fun calculateGasPercentage_clampsBetweenZeroAndHundred() {
        assertEquals(0.0, GasCalculations.calculateGasPercentage(0.0, 14.2), 0.0001)
        assertEquals(50.0, GasCalculations.calculateGasPercentage(7.1, 14.2), 0.0001)
        assertEquals(100.0, GasCalculations.calculateGasPercentage(16.0, 14.2), 0.0001)
    }

    @Test
    fun determineGasStatus_prioritizesOfflineLeakageAndFaults() {
        val nowMs = 1_700_000_200_000L
        val onlineDevice = Device(
            id = "dev-1",
            userId = "user-1",
            deviceName = "Kitchen",
            deviceIdentifier = "ESP32-01",
            connectionStatus = "online",
            lastSeen = "2023-11-14T22:16:00Z", // ~1700000160s -> 40s old
        )
        val settings = DeviceSettings(
            deviceId = "dev-1",
            cylinderCapacityKg = 14.2,
            tareWeightKg = 15.3,
            lowGasThreshold = 20.0,
            criticalGasThreshold = 10.0,
        )

        assertTrue(GasCalculations.isDeviceOnline(onlineDevice, nowMs, 120L))

        val normalReading = SensorReading(
            id = "r1",
            deviceId = "dev-1",
            totalWeightKg = 25.0, // 9.7 kg left (~68.3%)
            gasRemainingKg = 9.7,
            gasPercentage = 68.3,
            mq6Adc = 350,
            leakageDetected = false,
            lowGas = false,
            sensorFault = false,
            createdAt = "2023-11-14T22:16:00Z",
        )
        assertEquals(
            GasStatus.NORMAL,
            GasCalculations.determineGasStatus(onlineDevice, normalReading, settings, nowMs),
        )

        val leakReading = normalReading.copy(leakageDetected = true)
        assertEquals(
            GasStatus.LEAKAGE_DETECTED,
            GasCalculations.determineGasStatus(onlineDevice, leakReading, settings, nowMs),
        )

        val faultReading = normalReading.copy(sensorFault = true)
        assertEquals(
            GasStatus.SENSOR_ERROR,
            GasCalculations.determineGasStatus(onlineDevice, faultReading, settings, nowMs),
        )

        val lowReading = normalReading.copy(totalWeightKg = 17.5) // 2.2 kg left (~15.5%)
        assertEquals(
            GasStatus.LOW_GAS,
            GasCalculations.determineGasStatus(onlineDevice, lowReading, settings, nowMs),
        )

        val criticalReading = normalReading.copy(totalWeightKg = 16.0) // 0.7 kg left (~4.9%)
        assertEquals(
            GasStatus.CRITICAL_GAS,
            GasCalculations.determineGasStatus(onlineDevice, criticalReading, settings, nowMs),
        )

        val staleDevice = onlineDevice.copy(lastSeen = "2023-11-14T22:10:00Z")
        assertFalse(GasCalculations.isDeviceOnline(staleDevice, nowMs, 120L))
        assertEquals(
            GasStatus.DEVICE_OFFLINE,
            GasCalculations.determineGasStatus(staleDevice, normalReading, settings, nowMs),
        )
    }
}
