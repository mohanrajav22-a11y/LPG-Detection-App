package com.smartlpg.monitor.ui.screens.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.Profile
import com.smartlpg.monitor.data.model.SupportRequest
import com.smartlpg.monitor.data.repository.AuthenticationRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.SupportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerSupportUiState(
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val profile: Profile? = null,
    val selectedDevice: Device? = null,
    val devices: List<Device> = emptyList(),
    val tickets: List<SupportRequest> = emptyList(),
    val problemSubject: String = "",
    val problemDescription: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null,
) {
    fun buildEmailSubject(): String = "Smart LPG Monitor – Customer Support Request"

    fun buildEmailBody(): String {
        val userName = profile?.fullName ?: "Unknown User"
        val deviceIdentifier = selectedDevice?.deviceIdentifier ?: "No device linked"
        return buildString {
            appendLine("User Name: $userName")
            appendLine("Device ID: $deviceIdentifier")
            appendLine("Issue Description: [Describe your issue here]")
            appendLine("Application Version: ${AppConfig.appVersion}")
        }
    }
}

class CustomerSupportViewModel(
    private val authRepository: AuthenticationRepository,
    private val deviceRepository: DeviceRepository,
    private val supportRepository: SupportRepository,
    private val preferences: UserPreferencesDataStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerSupportUiState())
    val uiState: StateFlow<CustomerSupportUiState> = _uiState.asStateFlow()

    init {
        loadSupportContext()
    }

    fun loadSupportContext() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val profile = authRepository.getProfile().getOrNull()
            val devices = deviceRepository.getDevices().getOrDefault(emptyList())
            val preferredId = preferences.selectedDeviceId.firstOrNull()
            val selectedDevice = devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()
            val tickets = supportRepository.getSupportRequests().getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    profile = profile,
                    devices = devices,
                    selectedDevice = selectedDevice,
                    tickets = tickets,
                )
            }
        }
    }

    fun onSubjectChange(value: String) {
        _uiState.update { it.copy(problemSubject = value, errorMessage = null, successMessage = null) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update {
            it.copy(problemDescription = value, errorMessage = null, successMessage = null)
        }
    }

    fun submitProblemReport() {
        val state = _uiState.value
        val subject = state.problemSubject.trim()
        val description = state.problemDescription.trim()

        if (subject.length < 3) {
            _uiState.update { it.copy(errorMessage = "Subject must be at least 3 characters.") }
            return
        }
        if (description.length < 5) {
            _uiState.update {
                it.copy(errorMessage = "Please provide a short description (at least 5 characters).")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, successMessage = null) }
            supportRepository.submitSupportRequest(
                deviceId = state.selectedDevice?.id,
                subject = subject,
                description = description,
            ).onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        problemSubject = "",
                        problemDescription = "",
                        tickets = listOf(created) + it.tickets,
                        successMessage = "Support ticket submitted and saved to Supabase.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.message ?: "Failed to submit support request.",
                    )
                }
            }
        }
    }

    class Factory(
        private val authRepository: AuthenticationRepository,
        private val deviceRepository: DeviceRepository,
        private val supportRepository: SupportRepository,
        private val preferences: UserPreferencesDataStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CustomerSupportViewModel(
                authRepository,
                deviceRepository,
                supportRepository,
                preferences,
            ) as T
        }
    }
}
