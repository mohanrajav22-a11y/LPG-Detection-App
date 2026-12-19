package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.data.model.SupportRequest
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class SupportRepository(
    private val supabase: SupabaseClient,
) {
    @Serializable
    private data class CreateSupportRequestPayload(
        @SerialName("user_id") val userId: String,
        @SerialName("device_id") val deviceId: String? = null,
        val subject: String,
        val description: String,
    )

    suspend fun submitSupportRequest(
        deviceId: String?,
        subject: String,
        description: String,
    ): Result<SupportRequest> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")
        supabase.from("support_requests")
            .insert(
                CreateSupportRequestPayload(
                    userId = uid,
                    deviceId = deviceId?.takeIf { it.isNotBlank() },
                    subject = subject.trim(),
                    description = description.trim(),
                ),
            ) {
                select()
            }
            .decodeSingle<SupportRequest>()
    }

    suspend fun getSupportRequests(): Result<List<SupportRequest>> = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Not authenticated.")
        supabase.from("support_requests")
            .select {
                filter { eq("user_id", uid) }
                order("created_at", Order.DESCENDING)
                limit(25)
            }
            .decodeList<SupportRequest>()
    }
}
