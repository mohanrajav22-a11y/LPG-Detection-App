package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.data.model.Profile
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.SessionStatus
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthenticationRepository(
    private val supabase: SupabaseClient,
    private val preferences: UserPreferencesDataStore,
) {
    val sessionStatus: StateFlow<SessionStatus>
        get() = supabase.auth.sessionStatus

    fun currentUserId(): String? = supabase.auth.currentUserOrNull()?.id

    fun currentUserEmail(): String? = supabase.auth.currentUserOrNull()?.email

    suspend fun login(email: String, password: String): Result<Unit> = runCatching {
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun register(
        fullName: String,
        email: String,
        password: String,
    ): Result<Unit> = runCatching {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        supabase.auth.signUpWith(Email) {
            this.email = cleanEmail
            this.password = password
            data = buildJsonObject {
                put("full_name", cleanName)
            }
        }
        // Ensure profile row exists even if auth hook timing lags slightly
        val uid = supabase.auth.currentUserOrNull()?.id
        if (uid != null) {
            runCatching {
                supabase.from("profiles").upsert(
                    Profile(
                        id = uid,
                        fullName = cleanName,
                        email = cleanEmail,
                    ),
                )
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> = runCatching {
        supabase.auth.resetPasswordForEmail(email.trim())
    }

    suspend fun getProfile(): Result<Profile> = runCatching {
        val uid = currentUserId() ?: error("Not signed in.")
        val existing = supabase.from("profiles")
            .select {
                filter { eq("id", uid) }
            }
            .decodeSingleOrNull<Profile>()

        if (existing != null) {
            existing
        } else {
            val fallbackName = supabase.auth.currentUserOrNull()
                ?.userMetadata
                ?.get("full_name")
                ?.toString()
                ?.trim('"')
                ?.ifBlank { null }
                ?: currentUserEmail()?.substringBefore("@")
                ?: "User"
            val email = currentUserEmail().orEmpty()
            val created = Profile(id = uid, fullName = fallbackName, email = email)
            supabase.from("profiles").upsert(created)
            created
        }
    }

    suspend fun updateProfile(fullName: String): Result<Profile> = runCatching {
        val uid = currentUserId() ?: error("Not signed in.")
        val cleanName = fullName.trim()
        supabase.from("profiles")
            .update({
                set("full_name", cleanName)
            }) {
                filter { eq("id", uid) }
                select()
            }
            .decodeSingle<Profile>()
    }

    suspend fun logout(): Result<Unit> = runCatching {
        preferences.clearUserSessionPreferences()
        supabase.auth.signOut()
    }
}
