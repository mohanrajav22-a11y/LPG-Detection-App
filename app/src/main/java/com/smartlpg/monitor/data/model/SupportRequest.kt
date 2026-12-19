package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SupportRequest(
    val id: String = "",
    @SerialName("user_id") val userId: String,
    @SerialName("device_id") val deviceId: String? = null,
    val subject: String,
    val description: String,
    val status: String = "open",
    @SerialName("created_at") val createdAt: String = "",
)
