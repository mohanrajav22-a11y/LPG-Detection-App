package com.smartlpg.monitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val email: String,
    @SerialName("created_at") val createdAt: String = "",
)
