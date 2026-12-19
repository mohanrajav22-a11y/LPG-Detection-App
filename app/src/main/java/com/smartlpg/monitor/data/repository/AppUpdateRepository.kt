package com.smartlpg.monitor.data.repository

import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.data.model.AppRelease
import com.smartlpg.monitor.data.model.AppUpdateEvaluator
import com.smartlpg.monitor.data.model.UpdateCheckResult
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order

class AppUpdateRepository(
    private val supabase: SupabaseClient,
) {
    suspend fun checkForAndroidUpdate(
        currentVersionCode: Int = AppConfig.appVersionCode,
    ): Result<UpdateCheckResult> = runCatching {
        if (!AppConfig.isSupabaseConfigured()) {
            return@runCatching UpdateCheckResult.UpToDate
        }
        val latest = supabase.from("app_releases")
            .select {
                filter {
                    eq("platform", "android")
                    eq("is_active", true)
                }
                order("latest_version_code", Order.DESCENDING)
                limit(1)
            }
            .decodeSingleOrNull<AppRelease>()

        AppUpdateEvaluator.evaluate(
            currentVersionCode = currentVersionCode,
            latestRelease = latest,
        )
    }
}
