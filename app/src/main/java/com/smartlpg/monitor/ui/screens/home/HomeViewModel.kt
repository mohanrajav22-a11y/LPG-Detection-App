package com.smartlpg.monitor.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.core.network.NetworkMonitor
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.core.util.ConsumptionEstimate
import com.smartlpg.monitor.core.util.ConsumptionEstimator
import com.smartlpg.monitor.core.util.GasCalculations
import com.smartlpg.monitor.core.util.GasStatus
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.DeviceSettings
import com.smartlpg.monitor.data.model.Profile
import com.smartlpg.monitor.data.model.SensorReading
import com.smartlpg.monitor.data.repository.AlertRepository
import com.smartlpg.monitor.data.repository.AuthenticationRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.SensorRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val isNetworkConnected: Boolean = true,
    val profile: Profile? = null,
    val devices: List<Device> = emptyList(),
    val selectedDevice: Device? = null,
    val settings: DeviceSettings? = null,
    val latestReading: SensorReading? = null,
    val remainingLpgKg: Double? = null,
    val gasPercentage: Double? = null,
    val gasStatus: GasStatus = GasStatus.DEVICE_OFFLINE,
    val isDeviceOnline: Boolean = false,
    val consumptionEstimate: ConsumptionEstimate = ConsumptionEstimate.InsufficientData(
        explanation = "Waiting for valid sensor readings to calculate consumption.",
    ),
    val unreadAlertCount: Int = 0,
)

class HomeViewModel(
    private val authRepository: AuthenticationRepository,
    private val deviceRepository: DeviceRepository,
    private val sensorRepository: SensorRepository,
    private val alertRepository: AlertRepository,
    private val preferences: UserPreferencesDataStore,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var sensorRealtimeJob: Job? = null
    private var observedDeviceId: String? = null

    init {
        observeNetwork()
        observeDevicesAndAlertsRealtime()
        startAutoRefreshLoop()
        loadDashboard(initial = true)
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            networkMonitor.isConnected.collectLatest { connected ->
                _uiState.update { it.copy(isNetworkConnected = connected) }
                if (connected) {
                    loadDashboard(initial = false)
                }
            }
        }
    }

    private fun observeDevicesAndAlertsRealtime() {
        viewModelScope.launch {
            deviceRepository.observeDeviceUpdates().collectLatest {
                loadDashboard(initial = false)
            }
        }
        viewModelScope.launch {
            alertRepository.observeAlerts().collectLatest {
                loadDashboard(initial = false)
            }
        }
    }

    private fun observeSelectedDeviceSensors(deviceId: String) {
        if (observedDeviceId == deviceId && sensorRealtimeJob?.isActive == true) return
        observedDeviceId = deviceId
        sensorRealtimeJob?.cancel()
        sensorRealtimeJob = viewModelScope.launch {
            sensorRepository.observeSensorReadings(deviceId).collectLatest {
                loadDashboard(initial = false)
            }
        }
    }

    private fun startAutoRefreshLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(AppConfig.DASHBOARD_AUTO_REFRESH_MS)
                val autoRefresh = preferences.autoRefreshEnabled.firstOrNull() ?: true
                if (autoRefresh && _uiState.value.isNetworkConnected) {
                    loadDashboard(initial = false)
                } else {
                    recomputeStatusClockOnly()
                }
            }
        }
    }

    private fun recomputeStatusClockOnly() {
        val state = _uiState.value
        val device = state.selectedDevice ?: return
        val online = GasCalculations.isDeviceOnline(device)
        val status = GasCalculations.determineGasStatus(device, state.latestReading, state.settings)
        _uiState.update {
            it.copy(
                isDeviceOnline = online,
                gasStatus = status,
            )
        }
    }

    fun selectDevice(deviceId: String) {
        viewModelScope.launch {
            preferences.setSelectedDeviceId(deviceId)
            loadDashboard(initial = false)
        }
    }

    fun refresh() {
        loadDashboard(initial = false)
    }

    fun loadDashboard(initial: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial && it.devices.isEmpty(),
                    isRefreshing = !initial,
                    errorMessage = null,
                )
            }

            val profileResult = authRepository.getProfile()
            val devicesResult = deviceRepository.getDevices()
            val unreadResult = alertRepository.getUnreadAlertCount()

            if (devicesResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        profile = profileResult.getOrNull() ?: it.profile,
                        errorMessage = devicesResult.exceptionOrNull()?.message
                            ?: "Unable to load devices from Supabase.",
                    )
                }
                return@launch
            }

            val devices = devicesResult.getOrDefault(emptyList())
            val savedDeviceId = preferences.selectedDeviceId.firstOrNull()
            val selectedDevice = devices.firstOrNull { it.id == savedDeviceId } ?: devices.firstOrNull()

            if (selectedDevice != null && selectedDevice.id != savedDeviceId) {
                preferences.setSelectedDeviceId(selectedDevice.id)
            }

            if (selectedDevice == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        profile = profileResult.getOrNull() ?: it.profile,
                        devices = emptyList(),
                        selectedDevice = null,
                        settings = null,
                        latestReading = null,
                        remainingLpgKg = null,
                        gasPercentage = null,
                        isDeviceOnline = false,
                        gasStatus = GasStatus.DEVICE_OFFLINE,
                        unreadAlertCount = unreadResult.getOrDefault(0),
                    )
                }
                return@launch
            }

            observeSelectedDeviceSensors(selectedDevice.id)

            val settingsResult = deviceRepository.getDeviceSettings(selectedDevice.id)
            val latestReadingResult = sensorRepository.getLatestReading(selectedDevice.id)
            val baselineResult = sensorRepository.getConsumptionBaselineReadings(selectedDevice.id)

            val settings = settingsResult.getOrNull()
            val latestReading = latestReadingResult.getOrNull()
            val baselineReadings = baselineResult.getOrDefault(emptyList())

            val capacity = settings?.cylinderCapacityKg ?: 14.2
            val tare = settings?.tareWeightKg ?: 0.0

            val remainingKg = latestReading?.let {
                GasCalculations.calculateRemainingLpgKg(it.totalWeightKg, tare)
            }
            val gasPct = remainingKg?.let {
                GasCalculations.calculateGasPercentage(it, capacity)
            }

            val online = GasCalculations.isDeviceOnline(selectedDevice)
            val status = GasCalculations.determineGasStatus(selectedDevice, latestReading, settings)

            val estimate = if (remainingKg != null) {
                ConsumptionEstimator.estimate(
                    readings = baselineReadings,
                    currentRemainingKg = remainingKg,
                    tareWeightKg = tare,
                )
            } else {
                ConsumptionEstimate.InsufficientData(
                    explanation = "Estimate is not yet available. Waiting for the first sensor reading.",
                )
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                    profile = profileResult.getOrNull() ?: it.profile,
                    devices = devices,
                    selectedDevice = selectedDevice,
                    settings = settings,
                    latestReading = latestReading,
                    remainingLpgKg = remainingKg,
                    gasPercentage = gasPct,
                    gasStatus = status,
                    isDeviceOnline = online,
                    consumptionEstimate = estimate,
                    unreadAlertCount = unreadResult.getOrDefault(0),
                )
            }
        }
    }

    class Factory(
        private val authRepository: AuthenticationRepository,
        private val deviceRepository: DeviceRepository,
        private val sensorRepository: SensorRepository,
        private val alertRepository: AlertRepository,
        private val preferences: UserPreferencesDataStore,
        private val networkMonitor: NetworkMonitor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                authRepository,
                deviceRepository,
                sensorRepository,
                alertRepository,
                preferences,
                networkMonitor,
            ) as T
        }
    }
}
