package com.smartlpg.monitor.core.config

import com.smartlpg.monitor.BuildConfig

object AppConfig {
    val supabaseUrl: String = BuildConfig.SUPABASE_URL
    val supabaseAnonKey: String = BuildConfig.SUPABASE_ANON_KEY
    val supportEmail: String = BuildConfig.SUPPORT_EMAIL
    val supportCompanyName: String = BuildConfig.SUPPORT_COMPANY_NAME
    val appVersion: String = BuildConfig.VERSION_NAME
    val appVersionCode: Int = BuildConfig.VERSION_CODE

    const val DEVICE_OFFLINE_TIMEOUT_SECONDS: Long = 120L
    const val DASHBOARD_AUTO_REFRESH_MS: Long = 30_000L
    const val HISTORY_PAGE_SIZE: Int = 50

    fun isSupabaseConfigured(): Boolean {
        return supabaseUrl.startsWith("https://") &&
            !supabaseUrl.contains("YOUR_PROJECT_REF") &&
            supabaseAnonKey.isNotBlank() &&
            !supabaseAnonKey.contains("YOUR_SUPABASE_ANON_KEY")
    }

    fun isSupportEmailConfigured(): Boolean {
        return supportEmail.isNotBlank() &&
            !supportEmail.contains("INSERT STARTUP SUPPORT EMAIL") &&
            supportEmail.contains("@")
    }
}
