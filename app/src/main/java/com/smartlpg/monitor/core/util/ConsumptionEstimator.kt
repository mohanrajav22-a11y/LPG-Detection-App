package com.smartlpg.monitor.core.util

import com.smartlpg.monitor.data.model.SensorReading
import kotlinx.datetime.Instant
import kotlin.math.max

sealed interface ConsumptionEstimate {
    data class Available(
        val averageDailyConsumptionKg: Double,
        val estimatedRemainingHours: Double,
        val estimatedRemainingDays: Double,
        val sampleCount: Int,
        val observationSpanHours: Double,
    ) : ConsumptionEstimate

    data class InsufficientData(
        val headline: String = "Calculating consumption",
        val explanation: String,
    ) : ConsumptionEstimate
}

object ConsumptionEstimator {

    private const val MIN_OBSERVATION_SPAN_MS = 2L * 60L * 60L * 1000L // 2 hours
    private const val REFILL_JUMP_THRESHOLD_KG = 0.5
    private const val MIN_CONSUMPTION_DELTA_KG = 0.02
    private const val MS_PER_HOUR = 3_600_000.0
    private const val MS_PER_DAY = 86_400_000.0

    /**
     * Calculates rolling LPG consumption strictly from valid historical readings.
     * Never fabricates or randomizes estimates when data is insufficient.
     */
    fun estimate(
        readings: List<SensorReading>,
        currentRemainingKg: Double,
        tareWeightKg: Double? = null,
    ): ConsumptionEstimate {
        if (readings.size < 2) {
            return ConsumptionEstimate.InsufficientData(
                explanation = "Estimate is not yet available. Waiting for sufficient historical sensor readings.",
            )
        }

        val parsed = readings
            .filter { !it.sensorFault && it.totalWeightKg >= 0.0 }
            .mapNotNull { reading ->
                val epochMs = runCatching {
                    Instant.parse(reading.createdAt).toEpochMilliseconds()
                }.getOrNull() ?: return@mapNotNull null

                val remainingKg = if (tareWeightKg != null) {
                    GasCalculations.calculateRemainingLpgKg(reading.totalWeightKg, tareWeightKg)
                } else {
                    max(0.0, reading.gasRemainingKg)
                }
                TimestampedReading(epochMs, remainingKg)
            }
            .sortedBy { it.epochMs }

        if (parsed.size < 2) {
            return ConsumptionEstimate.InsufficientData(
                explanation = "Estimate is not yet available. Need at least 2 valid sensor readings.",
            )
        }

        // Isolate the current cylinder cycle (start after the most recent cylinder refill jump)
        var cycleStartIndex = 0
        for (i in 1 until parsed.size) {
            if (parsed[i].remainingKg - parsed[i - 1].remainingKg > REFILL_JUMP_THRESHOLD_KG) {
                cycleStartIndex = i
            }
        }

        val cycleReadings = parsed.subList(cycleStartIndex, parsed.size)
        if (cycleReadings.size < 2) {
            return ConsumptionEstimate.InsufficientData(
                explanation = "Cylinder recently refilled or replaced. Gathering new baseline readings.",
            )
        }

        val first = cycleReadings.first()
        val last = cycleReadings.last()
        val spanMs = last.epochMs - first.epochMs
        if (spanMs < MIN_OBSERVATION_SPAN_MS) {
            val spanMinutes = (spanMs / 60_000L).coerceAtLeast(0L)
            return ConsumptionEstimate.InsufficientData(
                explanation = "Estimate requires at least 2 hours of readings ($spanMinutes min recorded so far).",
            )
        }

        // Compute rolling weighted average over valid consecutive windows (>= 15 min apart)
        // combined with net cycle consumption so short idle periods don't skew the rate.
        val netUsedKg = first.remainingKg - last.remainingKg
        if (netUsedKg < MIN_CONSUMPTION_DELTA_KG) {
            return ConsumptionEstimate.InsufficientData(
                explanation = "No measurable gas consumption detected in the current monitoring window yet.",
            )
        }

        val overallRateKgPerDay = netUsedKg / (spanMs / MS_PER_DAY)

        // Also compute recent rolling window rate (last 24h if available) for responsiveness
        val recentCutoff = last.epochMs - 24L * 60L * 60L * 1000L
        val recentSlice = cycleReadings.filter { it.epochMs >= recentCutoff }
        val blendedDailyRate = if (recentSlice.size >= 2) {
            val recentSpanMs = recentSlice.last().epochMs - recentSlice.first().epochMs
            val recentUsedKg = recentSlice.first().remainingKg - recentSlice.last().remainingKg
            if (recentSpanMs >= MIN_OBSERVATION_SPAN_MS && recentUsedKg >= MIN_CONSUMPTION_DELTA_KG) {
                val recentRate = recentUsedKg / (recentSpanMs / MS_PER_DAY)
                (recentRate * 0.6) + (overallRateKgPerDay * 0.4)
            } else {
                overallRateKgPerDay
            }
        } else {
            overallRateKgPerDay
        }

        if (!blendedDailyRate.isFinite() || blendedDailyRate <= 0.0) {
            return ConsumptionEstimate.InsufficientData(
                explanation = "Estimate is not yet available due to insufficient consumption variance.",
            )
        }

        val safeRemainingKg = max(0.0, currentRemainingKg)
        val remainingDays = safeRemainingKg / blendedDailyRate
        val remainingHours = remainingDays * 24.0

        return ConsumptionEstimate.Available(
            averageDailyConsumptionKg = blendedDailyRate,
            estimatedRemainingHours = remainingHours,
            estimatedRemainingDays = remainingDays,
            sampleCount = cycleReadings.size,
            observationSpanHours = spanMs / MS_PER_HOUR,
        )
    }

    private data class TimestampedReading(
        val epochMs: Long,
        val remainingKg: Double,
    )
}
