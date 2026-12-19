package com.smartlpg.monitor.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.core.preferences.UserPreferencesDataStore
import com.smartlpg.monitor.data.model.AlertItem
import com.smartlpg.monitor.data.model.AlertType
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.SensorReading
import com.smartlpg.monitor.data.repository.AlertRepository
import com.smartlpg.monitor.data.repository.DeviceRepository
import com.smartlpg.monitor.data.repository.HistoryTimeFilter
import com.smartlpg.monitor.data.repository.SensorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

data class ConsumptionPoint(
    val timestampIso: String,
    val consumedKg: Double,
)

data class HistoryUiState(
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val selectedDevice: Device? = null,
    val selectedFilter: HistoryTimeFilter = HistoryTimeFilter.LAST_24_HOURS,
    val readingsDescending: List<SensorReading> = emptyList(),
    val leakageEvents: List<SensorReading> = emptyList(),
    val connectivityAlerts: List<AlertItem> = emptyList(),
    val currentPage: Int = 0,
    val hasMorePages: Boolean = false,
    val errorMessage: String? = null,
) {
    /**
     * Readings sorted chronologically for plotting charts left-to-right.
     */
    val chronologicalReadings: List<SensorReading>
        get() = readingsDescending.asReversed()

    /**
     * Computes positive gas consumption deltas between consecutive valid readings
     * (ignoring cylinder refills where weight increases).
     */
    val consumptionIntervals: List<ConsumptionPoint>
        get() {
            val ordered = chronologicalReadings.filter { !it.sensorFault }
            if (ordered.size < 2) return emptyList()
            val result = mutableListOf<ConsumptionPoint>()
            for (i in 1 until ordered.size) {
                val prev = ordered[i - 1]
                val curr = ordered[i]
                val delta = prev.gasRemainingKg - curr.gasRemainingKg
                if (delta > 0.0) {
                    result.add(ConsumptionPoint(curr.createdAt, max(0.0, delta)))
                }
            }
            return result
        }
}

class HistoryViewModel(
    private val deviceRepository: DeviceRepository,
    private val sensorRepository: SensorRepository,
    private val alertRepository: AlertRepository,
    private val preferences: UserPreferencesDataStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        loadHistory(resetPage = true)
    }

    fun selectTimeFilter(filter: HistoryTimeFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.update { it.copy(selectedFilter = filter) }
        loadHistory(resetPage = true)
    }

    fun refresh() {
        loadHistory(resetPage = true)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMorePages) return
        loadHistory(resetPage = false)
    }

    private fun loadHistory(resetPage: Boolean) {
        viewModelScope.launch {
            val currentState = _uiState.value
            val targetPage = if (resetPage) 0 else currentState.currentPage + 1

            _uiState.update {
                it.copy(
                    isLoading = resetPage && it.readingsDescending.isEmpty(),
                    isLoadingMore = !resetPage,
                    errorMessage = null,
                )
            }

            val devicesResult = deviceRepository.getDevices()
            if (devicesResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = devicesResult.exceptionOrNull()?.message
                            ?: "Unable to load devices.",
                    )
                }
                return@launch
            }

            val devices = devicesResult.getOrDefault(emptyList())
            val preferredId = preferences.selectedDeviceId.firstOrNull()
            val selectedDevice = devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()

            if (selectedDevice == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        selectedDevice = null,
                        readingsDescending = emptyList(),
                        leakageEvents = emptyList(),
                        connectivityAlerts = emptyList(),
                        hasMorePages = false,
                    )
                }
                return@launch
            }

            val pageResult = sensorRepository.getHistoricalReadings(
                deviceId = selectedDevice.id,
                filter = _uiState.value.selectedFilter,
                page = targetPage,
                pageSize = AppConfig.HISTORY_PAGE_SIZE,
            )

            val alertsResult = if (resetPage) {
                alertRepository.getAlerts(deviceIdFilter = selectedDevice.id, limitCount = 100)
            } else {
                null
            }

            pageResult.onSuccess { newRows ->
                val merged = if (resetPage) {
                    newRows
                } else {
                    (currentState.readingsDescending + newRows).distinctBy { it.id }
                }
                val connectivity = alertsResult?.getOrNull()
                    ?.filter { it.type == AlertType.DEVICE_OFFLINE || it.type == AlertType.LEAKAGE }
                    ?: currentState.connectivityAlerts

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        selectedDevice = selectedDevice,
                        readingsDescending = merged,
                        leakageEvents = merged.filter { r -> r.leakageDetected },
                        connectivityAlerts = connectivity,
                        currentPage = targetPage,
                        hasMorePages = newRows.size >= AppConfig.HISTORY_PAGE_SIZE,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.message ?: "Failed to load sensor history.",
                    )
                }
            }
        }
    }

    class Factory(
        private val deviceRepository: DeviceRepository,
        private val sensorRepository: SensorRepository,
        private val alertRepository: AlertRepository,
        private val preferences: UserPreferencesDataStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(
                deviceRepository,
                sensorRepository,
                alertRepository,
                preferences,
            ) as T
        }
    }
}
