package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class DeviceSettings(
    val id: String = "",
    @SerialName("device_id") val deviceId: String,
    @SerialName("cylinder_capacity_kg") val cylinderCapacityKg: Double = 14.2,
    @SerialName("tare_weight_kg") val tareWeightKg: Double = 15.3,
    @SerialName("low_gas_threshold") val lowGasThreshold: Double = 20.0,
    @SerialName("critical_gas_threshold") val criticalGasThreshold: Double = 10.0,
    @SerialName("updated_at") val updatedAt: String = "",
)

enum class CylinderPreset(
    val label: String,
    val capacityKg: Double?,
    val typicalTareKg: Double?,
) {
    KG_5("5 kg", 5.0, 6.5),
    KG_10("10 kg", 10.0, 11.0),
    KG_14_2("14.2 kg", 14.2, 15.3),
    KG_19("19 kg", 19.0, 19.5),
    CUSTOM("Custom capacity", null, null);

    companion object {
        fun fromCapacity(capacityKg: Double): CylinderPreset {
            return entries.firstOrNull { preset ->
                preset.capacityKg != null && abs(preset.capacityKg - capacityKg) < 0.01
            } ?: CUSTOM
        }
    }
}
