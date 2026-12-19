package com.smartlpg.monitor.core.util

import com.smartlpg.monitor.data.model.SensorReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsumptionEstimatorTest {

    @Test
    fun estimate_returnsInsufficientDataWhenHistoryTooShort() {
        val readings = listOf(
            SensorReading(
                id = "1",
                deviceId = "d1",
                totalWeightKg = 29.0,
                gasRemainingKg = 13.7,
                gasPercentage = 96.4,
                mq6Adc = 300,
                leakageDetected = false,
                lowGas = false,
                sensorFault = false,
                createdAt = "2026-12-10T08:00:00Z",
            ),
            SensorReading(
                id = "2",
                deviceId = "d1",
                totalWeightKg = 28.9,
                gasRemainingKg = 13.6,
                gasPercentage = 95.7,
                mq6Adc = 300,
                leakageDetected = false,
                lowGas = false,
                sensorFault = false,
                createdAt = "2026-12-10T08:30:00Z",
            ),
        )

        val result = ConsumptionEstimator.estimate(readings, currentRemainingKg = 13.6, tareWeightKg = 15.3)
        assertTrue(result is ConsumptionEstimate.InsufficientData)
        assertEquals("Calculating consumption", (result as ConsumptionEstimate.InsufficientData).headline)
    }

    @Test
    fun estimate_calculatesAccurateRollingConsumptionAndResetsAfterRefill() {
        val readings = listOf(
            // Old cylinder before refill
            SensorReading("0", "d1", 17.0, 1.7, 12.0, 300, false, true, false, "2026-12-07T00:00:00Z"),
            // Refill jump!
            SensorReading("1", "d1", 29.5, 14.2, 100.0, 300, false, false, false, "2026-12-08T00:00:00Z"),
            SensorReading("2", "d1", 29.0, 13.7, 96.5, 300, false, false, false, "2026-12-09T00:00:00Z"),
            SensorReading("3", "d1", 28.5, 13.2, 93.0, 300, false, false, false, "2026-12-10T00:00:00Z"),
        )

        val result = ConsumptionEstimator.estimate(readings, currentRemainingKg = 13.2, tareWeightKg = 15.3)
        assertTrue(result is ConsumptionEstimate.Available)
        val avail = result as ConsumptionEstimate.Available
        assertEquals(0.5, avail.averageDailyConsumptionKg, 0.01)
        assertEquals(26.4, avail.estimatedRemainingDays, 0.2)
        assertEquals(3, avail.sampleCount)
    }
}
