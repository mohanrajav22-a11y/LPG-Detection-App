package com.smartlpg.monitor.ui.screens.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.data.model.AlertItem
import com.smartlpg.monitor.data.model.AlertType
import com.smartlpg.monitor.data.repository.AlertRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.SensorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlertsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val alerts: List<AlertItem> = emptyList(),
    val activeLeakageDeviceIds: Set<String> = emptySet(),
    val activeLeakageDeviceName: String? = null,
    val activeLeakageMq6Adc: Int? = null,
    val selectedTypeFilter: AlertType? = null,
    val errorMessage: String? = null,
    val actionMessage: String? = null,
) {
    val filteredAlerts: List<AlertItem>
        get() = if (selectedTypeFilter == null) {
            alerts
        } else {
            alerts.filter { it.type == selectedTypeFilter }
        }
}

class AlertsViewModel(
    private val alertRepository: AlertRepository,
    private val deviceRepository: DeviceRepository,
    private val sensorRepository: SensorRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlertsUiState())
    val uiState: StateFlow<AlertsUiState> = _uiState.asStateFlow()

    init {
        loadAlerts(initial = true)
        viewModelScope.launch {
            alertRepository.observeAlerts().collectLatest {
                loadAlerts(initial = false)
            }
        }
    }

    fun setFilter(type: AlertType?) {
        _uiState.update { it.copy(selectedTypeFilter = type) }
    }

    fun refresh() {
        loadAlerts(initial = false)
    }

    fun loadAlerts(initial: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial && it.alerts.isEmpty(),
                    isRefreshing = !initial,
                    errorMessage = null,
                )
            }

            val alertsResult = alertRepository.getAlerts()
            val devices = deviceRepository.getDevices().getOrDefault(emptyList())

            val activeLeakIds = mutableSetOf<String>()
            var activeLeakName: String? = null
            var activeLeakAdc: Int? = null

            for (device in devices) {
                val latest = sensorRepository.getLatestReading(device.id).getOrNull()
                if (latest?.leakageDetected == true) {
                    activeLeakIds.add(device.id)
                    if (activeLeakName == null) {
                        activeLeakName = device.deviceName
                        activeLeakAdc = latest.mq6Adc
                    }
                }
            }

            alertsResult.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        alerts = list,
                        activeLeakageDeviceIds = activeLeakIds,
                        activeLeakageDeviceName = activeLeakName,
                        activeLeakageMq6Adc = activeLeakAdc,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = err.message ?: "Unable to fetch alerts.",
                    )
                }
            }
        }
    }

    fun markAsRead(alert: AlertItem) {
        val isActiveLeakForDevice = _uiState.value.activeLeakageDeviceIds.contains(alert.deviceId)
        viewModelScope.launch {
            alertRepository.markAlertAsRead(alert, isActiveLeakForDevice)
                .onSuccess {
                    _uiState.update { it.copy(actionMessage = null) }
                    loadAlerts(initial = false)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            actionMessage = err.message
                                ?: "Cannot mark active leakage alert as read.",
                        )
                    }
                }
        }
    }

    fun markAllNonLeakageRead() {
        viewModelScope.launch {
            alertRepository.markAllNonLeakageRead()
                .onSuccess { loadAlerts(initial = false) }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(actionMessage = err.message ?: "Unable to update alerts.")
                    }
                }
        }
    }

    class Factory(
        private val alertRepository: AlertRepository,
        private val deviceRepository: DeviceRepository,
        private val sensorRepository: SensorRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AlertsViewModel(alertRepository, deviceRepository, sensorRepository) as T
        }
    }
}
