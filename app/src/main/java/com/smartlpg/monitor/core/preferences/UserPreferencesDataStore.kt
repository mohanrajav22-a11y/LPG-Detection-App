package com.smartlpg.monitor.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smart_lpg_preferences",
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val SELECTED_DEVICE_ID = stringPreferencesKey("selected_device_id")
        val AUTO_REFRESH_ENABLED = booleanPreferencesKey("auto_refresh_enabled")
    }

    val selectedDeviceId: Flow<String?> = context.userPrefsDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_DEVICE_ID]
    }

    val autoRefreshEnabled: Flow<Boolean> = context.userPrefsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_REFRESH_ENABLED] ?: true
    }

    suspend fun setSelectedDeviceId(deviceId: String?) {
        context.userPrefsDataStore.edit { prefs ->
            if (deviceId.isNullOrBlank()) {
                prefs.remove(Keys.SELECTED_DEVICE_ID)
            } else {
                prefs[Keys.SELECTED_DEVICE_ID] = deviceId
            }
        }
    }

    suspend fun setAutoRefreshEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.AUTO_REFRESH_ENABLED] = enabled
        }
    }

    suspend fun clearUserSessionPreferences() {
        context.userPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.SELECTED_DEVICE_ID)
        }
    }
}
