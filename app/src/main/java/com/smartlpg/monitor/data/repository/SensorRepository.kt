package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.data.model.SensorReading
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

enum class HistoryTimeFilter(val label: String, val duration: Duration) {
    LAST_1_HOUR("1H", 1.hours),
    LAST_6_HOURS("6H", 6.hours),
    LAST_24_HOURS("24H", 24.hours),
    LAST_7_DAYS("7D", 7.days),
    LAST_30_DAYS("30D", 30.days);

    val fullTitle: String
        get() = when (this) {
            LAST_1_HOUR -> "Last 1 hour"
            LAST_6_HOURS -> "Last 6 hours"
            LAST_24_HOURS -> "Last 24 hours"
            LAST_7_DAYS -> "Last 7 days"
            LAST_30_DAYS -> "Last 30 days"
        }
}

class SensorRepository(
    private val supabase: SupabaseClient,
) {
    suspend fun getLatestReading(deviceId: String): Result<SensorReading?> = runCatching {
        supabase.from("sensor_readings")
            .select {
                filter { eq("device_id", deviceId) }
                order("created_at", Order.DESCENDING)
                limit(1)
            }
            .decodeSingleOrNull<SensorReading>()
    }

    /**
     * Fetches recent readings over the past 14 days for accurate rolling consumption estimation.
     */
    suspend fun getConsumptionBaselineReadings(
        deviceId: String,
        limitCount: Int = 500,
    ): Result<List<SensorReading>> = runCatching {
        val sinceIso = (Clock.System.now() - 14.days).toString()
        supabase.from("sensor_readings")
            .select {
                filter {
                    eq("device_id", deviceId)
                    gte("created_at", sinceIso)
                }
                order("created_at", Order.ASCENDING)
                limit(limitCount.toLong())
            }
            .decodeList<SensorReading>()
    }

    /**
     * Fetches paginated historical sensor readings for the given time filter.
     */
    suspend fun getHistoricalReadings(
        deviceId: String,
        filter: HistoryTimeFilter,
        page: Int,
        pageSize: Int = AppConfig.HISTORY_PAGE_SIZE,
    ): Result<List<SensorReading>> = runCatching {
        val sinceIso = (Clock.System.now() - filter.duration).toString()
        val from = (page.toLong() * pageSize.toLong())
        val to = from + pageSize - 1L
        supabase.from("sensor_readings")
            .select {
                filter {
                    eq("device_id", deviceId)
                    gte("created_at", sinceIso)
                }
                order("created_at", Order.DESCENDING)
                range(from, to)
            }
            .decodeList<SensorReading>()
    }

    fun observeSensorReadings(deviceId: String): Flow<Unit> = callbackFlow {
        val channel = supabase.channel("sensor-readings-$deviceId")
        val job = launch {
            runCatching {
                val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "sensor_readings"
                    filter = "device_id=eq.$deviceId"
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
