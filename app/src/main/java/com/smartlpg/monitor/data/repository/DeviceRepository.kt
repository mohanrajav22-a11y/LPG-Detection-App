package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.core.supabase.SupabaseClientProvider
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.DeviceSettings
import com.smartlpg.monitor.data.model.PairDeviceResponse
import com.smartlpg.monitor.data.model.RegisterDeviceResponse
import com.smartlpg.monitor.data.model.RotateTokenResponse
import com.smartlpg.monitor.data.model.UpdateDeviceConfigResponse
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class DeviceRepository(
    private val supabase: SupabaseClient,
) {
    @Serializable
    private data class RegisterDeviceRequest(
        @SerialName("device_name") val deviceName: String,
        @SerialName("device_identifier") val deviceIdentifier: String,
        @SerialName("cylinder_capacity_kg") val cylinderCapacityKg: Double,
        @SerialName("tare_weight_kg") val tareWeightKg: Double,
        @SerialName("low_gas_threshold") val lowGasThreshold: Double,
        @SerialName("critical_gas_threshold") val criticalGasThreshold: Double,
    )

    @Serializable
    private data class UpdateDeviceConfigRequest(
        @SerialName("device_id") val deviceId: String,
        @SerialName("device_name") val deviceName: String,
        @SerialName("device_identifier") val deviceIdentifier: String,
        @SerialName("cylinder_capacity_kg") val cylinderCapacityKg: Double,
        @SerialName("tare_weight_kg") val tareWeightKg: Double,
        @SerialName("low_gas_threshold") val lowGasThreshold: Double,
        @SerialName("critical_gas_threshold") val criticalGasThreshold: Double,
    )

    @Serializable
    private data class RotateTokenRequest(
        @SerialName("device_id") val deviceId: String,
    )

    @Serializable
    private data class EdgeErrorResponse(
        val error: String? = null,
        val message: String? = null,
        val code: String? = null,
    )

    private fun cleanEdgeException(throwable: Throwable, fallback: String): IllegalStateException {
        val rawText = when (throwable) {
            is RestException -> throwable.description ?: throwable.error
            else -> throwable.message
        }.orEmpty()

        // Strip trailing URL / Headers diagnostic lines so JWT tokens are never shown in UI
        val firstBlock = rawText.substringBefore("\nURL:").trim()
        val parsed = runCatching {
            SupabaseClientProvider.json.decodeFromString<EdgeErrorResponse>(firstBlock)
        }.getOrNull()

        val friendlyMessage = when {
            parsed?.code == "NOT_FOUND" ||
                firstBlock.contains("Requested function was not found", ignoreCase = true) ->
                "Supabase Edge Function is not deployed yet. Please deploy the functions in supabase/functions/ to your Supabase project."
            !parsed?.error.isNullOrBlank() -> parsed!!.error!!
            !parsed?.message.isNullOrBlank() -> parsed!!.message!!
            firstBlock.isNotBlank() -> firstBlock
            else -> fallback
        }
        return IllegalStateException(friendlyMessage, throwable)
    }

    private suspend inline fun <reified T> invokeEdgeFunction(
        functionName: String,
        body: Any,
        fallbackError: String,
    ): Result<T> {
        return try {
            val response = supabase.functions.invoke(
                function = functionName,
                body = body,
            )
            if (!response.status.isSuccess()) {
                val rawErr = response.bodyAsText()
                val parsed = runCatching {
                    SupabaseClientProvider.json.decodeFromString<EdgeErrorResponse>(rawErr)
                }.getOrNull()
                val msg = parsed?.error ?: parsed?.message ?: rawErr.ifBlank { fallbackError }
                return Result.failure(IllegalStateException(msg))
            }
            Result.success(response.body<T>())
        } catch (t: Throwable) {
            Result.failure(cleanEdgeException(t, fallbackError))
        }
    }

    suspend fun getDevices(): Result<List<Device>> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")
        supabase.from("devices")
            .select {
                filter { eq("user_id", uid) }
                order("created_at", Order.ASCENDING)
            }
            .decodeList<Device>()
    }

    suspend fun getDeviceSettings(deviceId: String): Result<DeviceSettings?> = runCatching {
        supabase.from("device_settings")
            .select {
                filter { eq("device_id", deviceId) }
            }
            .decodeSingleOrNull<DeviceSettings>()
    }

    suspend fun getAllDeviceSettings(deviceIds: List<String>): Result<Map<String, DeviceSettings>> =
        runCatching {
            if (deviceIds.isEmpty()) return@runCatching emptyMap()
            supabase.from("device_settings")
                .select {
                    filter { isIn("device_id", deviceIds) }
                }
                .decodeList<DeviceSettings>()
                .associateBy { it.deviceId }
        }

    suspend fun registerDevice(
        deviceName: String,
        deviceIdentifier: String,
        cylinderCapacityKg: Double,
        tareWeightKg: Double,
        lowGasThreshold: Double = 20.0,
        criticalGasThreshold: Double = 10.0,
    ): Result<RegisterDeviceResponse> = invokeEdgeFunction(
        functionName = "register-device",
        body = RegisterDeviceRequest(
            deviceName = deviceName.trim(),
            deviceIdentifier = deviceIdentifier.trim(),
            cylinderCapacityKg = cylinderCapacityKg,
            tareWeightKg = tareWeightKg,
            lowGasThreshold = lowGasThreshold,
            criticalGasThreshold = criticalGasThreshold,
        ),
        fallbackError = "Failed to register device.",
    )

    suspend fun pairDevice(
        deviceIdentifier: String,
        deviceName: String,
        cylinderCapacityKg: Double,
        tareWeightKg: Double,
        lowGasThreshold: Double = 20.0,
        criticalGasThreshold: Double = 10.0,
    ): Result<PairDeviceResponse> = invokeEdgeFunction(
        functionName = "pair-device",
        body = RegisterDeviceRequest(
            deviceName = deviceName.trim(),
            deviceIdentifier = deviceIdentifier.trim().uppercase(),
            cylinderCapacityKg = cylinderCapacityKg,
            tareWeightKg = tareWeightKg,
            lowGasThreshold = lowGasThreshold,
            criticalGasThreshold = criticalGasThreshold,
        ),
        fallbackError = "Failed to pair device.",
    )

    suspend fun updateDeviceConfig(
        deviceId: String,
        deviceName: String,
        deviceIdentifier: String,
        cylinderCapacityKg: Double,
        tareWeightKg: Double,
        lowGasThreshold: Double,
        criticalGasThreshold: Double,
    ): Result<UpdateDeviceConfigResponse> = invokeEdgeFunction(
        functionName = "update-device-config",
        body = UpdateDeviceConfigRequest(
            deviceId = deviceId,
            deviceName = deviceName.trim(),
            deviceIdentifier = deviceIdentifier.trim(),
            cylinderCapacityKg = cylinderCapacityKg,
            tareWeightKg = tareWeightKg,
            lowGasThreshold = lowGasThreshold,
            criticalGasThreshold = criticalGasThreshold,
        ),
        fallbackError = "Failed to update cylinder configuration.",
    )

    suspend fun rotateDeviceToken(deviceId: String): Result<RotateTokenResponse> = invokeEdgeFunction(
        functionName = "rotate-device-token",
        body = RotateTokenRequest(deviceId = deviceId),
        fallbackError = "Failed to rotate device token.",
    )

    suspend fun deleteDevice(deviceId: String): Result<Unit> = runCatching {
        supabase.from("devices").delete {
            filter { eq("id", deviceId) }
        }
    }

    fun observeDeviceUpdates(): Flow<Unit> = callbackFlow {
        val uid = supabase.auth.currentUserOrNull()?.id
        if (uid == null) {
            close()
            return@callbackFlow
        }

        val channel = supabase.channel("devices-updates-$uid")
        val job = launch {
            runCatching {
                val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "devices"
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
