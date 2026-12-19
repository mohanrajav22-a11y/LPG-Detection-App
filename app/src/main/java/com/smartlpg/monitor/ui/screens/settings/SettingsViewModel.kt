package com.smartlpg.monitor.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.core.util.ValidationUtils
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.NotificationPreferences
import com.smartlpg.monitor.data.model.Profile
import com.smartlpg.monitor.data.model.UpdateCheckResult
import com.smartlpg.monitor.data.repository.AlertRepository
import com.smartlpg.monitor.data.repository.AppUpdateRepository
import com.smartlpg.monitor.data.repository.AuthenticationRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isLoading: Boolean = true,
    val isSavingProfile: Boolean = false,
    val profile: Profile? = null,
    val fullNameInput: String = "",
    val devices: List<Device> = emptyList(),
    val notificationPreferences: NotificationPreferences? = null,
    val autoRefreshEnabled: Boolean = true,
    val isCheckingUpdates: Boolean = false,
    val updateCheckResult: UpdateCheckResult? = null,
    val updateStatusMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

class SettingsViewModel(
    private val authRepository: AuthenticationRepository,
    private val deviceRepository: DeviceRepository,
    private val alertRepository: AlertRepository,
    private val appUpdateRepository: AppUpdateRepository,
    private val preferences: UserPreferencesDataStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
    }

    fun loadSettings() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val profileResult = authRepository.getProfile()
            val devicesResult = deviceRepository.getDevices()
            val notifResult = alertRepository.getNotificationPreferences()
            val autoRefresh = preferences.autoRefreshEnabled.firstOrNull() ?: true

            val profile = profileResult.getOrNull()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    profile = profile,
                    fullNameInput = profile?.fullName.orEmpty(),
                    devices = devicesResult.getOrDefault(emptyList()),
                    notificationPreferences = notifResult.getOrNull(),
                    autoRefreshEnabled = autoRefresh,
                    errorMessage = profileResult.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun onFullNameChange(value: String) {
        _uiState.update { it.copy(fullNameInput = value, errorMessage = null, successMessage = null) }
    }

    fun saveProfile() {
        val nameErr = ValidationUtils.validateFullName(_uiState.value.fullNameInput)
        if (nameErr != null) {
            _uiState.update { it.copy(errorMessage = nameErr) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProfile = true, errorMessage = null, successMessage = null) }
            authRepository.updateProfile(_uiState.value.fullNameInput)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            profile = updated,
                            fullNameInput = updated.fullName,
                            successMessage = "Profile updated successfully.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            errorMessage = err.message ?: "Failed to update profile.",
                        )
                    }
                }
        }
    }

    fun updateNotificationPrefs(transform: (NotificationPreferences) -> NotificationPreferences) {
        val current = _uiState.value.notificationPreferences ?: return
        val updated = transform(current).copy(leakageAlertsEnabled = true)
        _uiState.update { it.copy(notificationPreferences = updated) }

        viewModelScope.launch {
            alertRepository.updateNotificationPreferences(updated)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            notificationPreferences = current,
                            errorMessage = err.message ?: "Failed to update notification preferences.",
                        )
                    }
                }
        }
    }

    fun setAutoRefresh(enabled: Boolean) {
        _uiState.update { it.copy(autoRefreshEnabled = enabled) }
        viewModelScope.launch {
            preferences.setAutoRefreshEnabled(enabled)
        }
    }

    fun selectActiveDevice(deviceId: String) {
        viewModelScope.launch {
            preferences.setSelectedDeviceId(deviceId)
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdates = true,
                    updateStatusMessage = null,
                )
            }
            appUpdateRepository.checkForAndroidUpdate()
                .onSuccess { result ->
                    val statusMsg = when (result) {
                        is UpdateCheckResult.UpToDate -> "You are on the latest version."
                        is UpdateCheckResult.OptionalUpdate ->
                            "Update v${result.release.latestVersionName} is available."
                        is UpdateCheckResult.MandatoryUpdate ->
                            "Mandatory update v${result.release.latestVersionName} is required."
                    }
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateCheckResult = result,
                            updateStatusMessage = statusMsg,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateStatusMessage = err.message ?: "Unable to check for updates right now.",
                        )
                    }
                }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(updateCheckResult = null) }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    class Factory(
        private val authRepository: AuthenticationRepository,
        private val deviceRepository: DeviceRepository,
        private val alertRepository: AlertRepository,
        private val appUpdateRepository: AppUpdateRepository,
        private val preferences: UserPreferencesDataStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                authRepository,
                deviceRepository,
                alertRepository,
                appUpdateRepository,
                preferences,
            ) as T
        }
    }
}
