package com.smartlpg.monitor.core.di

import android.content.Context
import com.smartlpg.monitor.core.network.NetworkMonitor
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.core.supabase.SupabaseClientProvider
import com.smartlpg.monitor.data.repository.AlertRepository
import com.smartlpg.monitor.data.repository.AppUpdateRepository
import com.smartlpg.monitor.data.repository.AuthenticationRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.SensorRepository
import com.smartlpg.monitor.data.repository.SupportRepository
import io.github.jan.supabase.SupabaseClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val supabaseClient: SupabaseClient by lazy {
        SupabaseClientProvider.create()
    }

    val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(appContext)
    }

    val userPreferences: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext)
    }

    val authRepository: AuthenticationRepository by lazy {
        AuthenticationRepository(supabaseClient, userPreferences)
    }

    val deviceRepository: DeviceRepository by lazy {
        DeviceRepository(supabaseClient)
    }

    val sensorRepository: SensorRepository by lazy {
        SensorRepository(supabaseClient)
    }

    val alertRepository: AlertRepository by lazy {
        AlertRepository(supabaseClient)
    }

    val supportRepository: SupportRepository by lazy {
        SupportRepository(supabaseClient)
    }

    val appUpdateRepository: AppUpdateRepository by lazy {
        AppUpdateRepository(supabaseClient)
    }
}
