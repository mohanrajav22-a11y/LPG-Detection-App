package com.smartlpg.monitor.ui.screens.cylinder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.core.util.GasCalculations
import com.smartlpg.monitor.core.util.ValidationUtils
import com.smartlpg.monitor.data.model.CylinderPreset
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.SensorReading
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.SensorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CylinderSettingsUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val devices: List<Device> = emptyList(),
    val selectedDevice: Device? = null,
    val latestReading: SensorReading? = null,
    val selectedPreset: CylinderPreset = CylinderPreset.KG_14_2,
    val capacityInput: String = "14.2",
    val tareWeightInput: String = "15.3",
    val deviceNameInput: String = "",
    val deviceIdentifierInput: String = "",
    val lowThresholdInput: String = "20.0",
    val criticalThresholdInput: String = "10.0",
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val issuedDeviceToken: String? = null,
    val showRegisterDialog: Boolean = false,
) {
    val previewRemainingKg: Double?
        get() {
            val weight = latestReading?.totalWeightKg ?: return null
            val tare = tareWeightInput.toDoubleOrNull() ?: return null
            return GasCalculations.calculateRemainingLpgKg(weight, tare)
        }

    val previewPercentage: Double?
        get() {
            val rem = previewRemainingKg ?: return null
            val cap = capacityInput.toDoubleOrNull() ?: return null
            if (cap <= 0.0) return null
            return GasCalculations.calculateGasPercentage(rem, cap)
        }
}

class CylinderSettingsViewModel(
    private val deviceRepository: DeviceRepository,
    private val sensorRepository: SensorRepository,
    private val preferences: UserPreferencesDataStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CylinderSettingsUiState())
    val uiState: StateFlow<CylinderSettingsUiState> = _uiState.asStateFlow()

    init {
        loadDevices()
    }

    fun loadDevices(targetDeviceId: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val devicesResult = deviceRepository.getDevices()
            if (devicesResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = devicesResult.exceptionOrNull()?.message
                            ?: "Unable to load devices.",
                    )
                }
                return@launch
            }

            val devices = devicesResult.getOrDefault(emptyList())
            val preferredId = targetDeviceId ?: preferences.selectedDeviceId.firstOrNull()
            val selected = devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()

            if (selected == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devices = emptyList(),
                        selectedDevice = null,
                        latestReading = null,
                        showRegisterDialog = true,
                    )
                }
                return@launch
            }

            preferences.setSelectedDeviceId(selected.id)
            val settings = deviceRepository.getDeviceSettings(selected.id).getOrNull()
            val latestReading = sensorRepository.getLatestReading(selected.id).getOrNull()

            val cap = settings?.cylinderCapacityKg ?: 14.2
            val tare = settings?.tareWeightKg ?: 15.3
            val low = settings?.lowGasThreshold ?: 20.0
            val crit = settings?.criticalGasThreshold ?: 10.0

            _uiState.update {
                it.copy(
                    isLoading = false,
                    devices = devices,
                    selectedDevice = selected,
                    latestReading = latestReading,
                    selectedPreset = CylinderPreset.fromCapacity(cap),
                    capacityInput = cap.toString(),
                    tareWeightInput = tare.toString(),
                    deviceNameInput = selected.deviceName,
                    deviceIdentifierInput = selected.deviceIdentifier,
                    lowThresholdInput = low.toString(),
                    criticalThresholdInput = crit.toString(),
                )
            }
        }
    }

    fun selectDevice(deviceId: String) {
        loadDevices(targetDeviceId = deviceId)
    }

    fun onPresetSelected(preset: CylinderPreset) {
        _uiState.update { state ->
            state.copy(
                selectedPreset = preset,
                capacityInput = preset.capacityKg?.toString() ?: state.capacityInput,
                errorMessage = null,
                successMessage = null,
            )
        }
    }

    fun onCapacityChange(value: String) {
        val parsed = value.toDoubleOrNull()
        _uiState.update {
            it.copy(
                capacityInput = value,
                selectedPreset = if (parsed != null) {
                    CylinderPreset.fromCapacity(parsed)
                } else {
                    CylinderPreset.CUSTOM
                },
                errorMessage = null,
                successMessage = null,
            )
        }
    }

    fun onTareWeightChange(value: String) {
        _uiState.update { it.copy(tareWeightInput = value, errorMessage = null, successMessage = null) }
    }

    fun onDeviceNameChange(value: String) {
        _uiState.update { it.copy(deviceNameInput = value, errorMessage = null, successMessage = null) }
    }

    fun onDeviceIdentifierChange(value: String) {
        _uiState.update {
            it.copy(deviceIdentifierInput = value, errorMessage = null, successMessage = null)
        }
    }

    fun onLowThresholdChange(value: String) {
        _uiState.update { it.copy(lowThresholdInput = value, errorMessage = null, successMessage = null) }
    }

    fun onCriticalThresholdChange(value: String) {
        _uiState.update {
            it.copy(criticalThresholdInput = value, errorMessage = null, successMessage = null)
        }
    }

    fun setShowRegisterDialog(show: Boolean) {
        _uiState.update { it.copy(showRegisterDialog = show, errorMessage = null) }
    }

    fun dismissIssuedTokenDialog() {
        _uiState.update { it.copy(issuedDeviceToken = null) }
    }

    fun saveSettings() {
        val state = _uiState.value
        val device = state.selectedDevice ?: return

        val validationError = ValidationUtils.validateCylinderConfig(
            deviceName = state.deviceNameInput,
            deviceIdentifier = state.deviceIdentifierInput,
            capacityText = state.capacityInput,
            tareWeightText = state.tareWeightInput,
            lowThresholdText = state.lowThresholdInput,
            criticalThresholdText = state.criticalThresholdInput,
        )
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError, successMessage = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            deviceRepository.updateDeviceConfig(
                deviceId = device.id,
                deviceName = state.deviceNameInput,
                deviceIdentifier = state.deviceIdentifierInput,
                cylinderCapacityKg = state.capacityInput.toDouble(),
                tareWeightKg = state.tareWeightInput.toDouble(),
                lowGasThreshold = state.lowThresholdInput.toDouble(),
                criticalGasThreshold = state.criticalThresholdInput.toDouble(),
            ).onSuccess { response ->
                _uiState.update { current ->
                    current.copy(
                        isSaving = false,
                        selectedDevice = response.device,
                        latestReading = response.recalculatedReading ?: current.latestReading,
                        successMessage = "Cylinder configuration saved and gas percentage recalculated. ESP32 will sync on next config fetch.",
                    )
                }
                loadDevices(targetDeviceId = response.device.id)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "Failed to save cylinder settings.",
                    )
                }
            }
        }
    }

    fun pairDeviceById(
        deviceName: String,
        deviceIdentifier: String,
        capacityText: String,
        tareWeightText: String,
    ) {
        val normalizedId = deviceIdentifier.trim().uppercase()
        val validationError = ValidationUtils.validateCylinderConfig(
            deviceName = deviceName,
            deviceIdentifier = normalizedId,
            capacityText = capacityText,
            tareWeightText = tareWeightText,
            lowThresholdText = "20.0",
            criticalThresholdText = "10.0",
        )
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            deviceRepository.pairDevice(
                deviceIdentifier = normalizedId,
                deviceName = deviceName,
                cylinderCapacityKg = capacityText.toDouble(),
                tareWeightKg = tareWeightText.toDouble(),
            ).onSuccess { response ->
                preferences.setSelectedDeviceId(response.device.id)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        showRegisterDialog = false,
                        successMessage = "Paired with ${response.device.deviceIdentifier}! Your ESP32 will sync automatically within a few seconds.",
                    )
                }
                loadDevices(targetDeviceId = response.device.id)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "Failed to pair device.",
                    )
                }
            }
        }
    }

    fun rotateDeviceToken() {
        val deviceId = _uiState.value.selectedDevice?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            deviceRepository.rotateDeviceToken(deviceId)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            issuedDeviceToken = res.deviceToken,
                            successMessage = "New device token generated. Previous token has been revoked.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Failed to rotate token.",
                        )
                    }
                }
        }
    }

    class Factory(
        private val deviceRepository: DeviceRepository,
        private val sensorRepository: SensorRepository,
        private val preferences: UserPreferencesDataStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CylinderSettingsViewModel(
                deviceRepository,
                sensorRepository,
                preferences,
            ) as T
        }
    }
}
