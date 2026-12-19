package com.smartlpg.monitor.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.core.util.DateTimeUtils
import com.smartlpg.monitor.data.model.AlertType
import com.smartlpg.monitor.data.repository.HistoryTimeFilter
import com.smartlpg.monitor.ui.components.EmptyStateView
import com.smartlpg.monitor.ui.components.ErrorStateView
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.components.SmartLpgCard
import com.smartlpg.monitor.ui.theme.BackgroundLight
import com.smartlpg.monitor.ui.theme.BlueAccent
import com.smartlpg.monitor.ui.theme.BorderLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusOfflineGray
import com.smartlpg.monitor.ui.theme.StatusWarningOrange
import com.smartlpg.monitor.ui.theme.SurfaceSoft
import com.smartlpg.monitor.ui.theme.TealAccent
import com.smartlpg.monitor.ui.theme.TealLight
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "History & Analytics",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NavyPrimary,
                )
                Text(
                    text = state.selectedDevice?.let {
                        "${it.deviceName} • ${state.selectedFilter.fullTitle}"
                    } ?: "Select or register a device",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
            }
            IconButton(onClick = viewModel::refresh) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh history",
                    tint = NavyPrimary,
                )
            }
        }

        // Time Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryTimeFilter.entries.forEach { filter ->
                FilterChip(
                    selected = state.selectedFilter == filter,
                    onClick = { viewModel.selectTimeFilter(filter) },
                    label = { Text(filter.fullTitle) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealLight,
                        selectedLabelColor = NavyPrimary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            state.isLoading -> LoadingStateView("Fetching historical readings...")
            state.errorMessage != null && state.readingsDescending.isEmpty() -> {
                ErrorStateView(
                    message = state.errorMessage!!,
                    onRetry = viewModel::refresh,
                )
            }
            state.selectedDevice == null -> {
                EmptyStateView(
                    title = "No Device Available",
                    message = "Register an ESP32 monitoring device to view historical sensor charts.",
                    icon = Icons.Outlined.History,
                )
            }
            else -> {
                val chrono = state.chronologicalReadings
                val weightPoints = chrono.map { ChartDataPoint(it.gasRemainingKg, it.createdAt) }
                val pctPoints = chrono.map { ChartDataPoint(it.gasPercentage, it.createdAt) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 1. LPG Remaining Weight Over Time
                    SmartLpgCard {
                        InteractiveLineChart(
                            title = "LPG Remaining Weight",
                            unit = "kg",
                            points = weightPoints,
                            lineColor = TealAccent,
                            minYOverride = 0.0,
                        )
                    }

                    // 2. Gas Percentage History
                    SmartLpgCard {
                        InteractiveLineChart(
                            title = "Gas Percentage History",
                            unit = "%",
                            points = pctPoints,
                            lineColor = BlueAccent,
                            minYOverride = 0.0,
                            maxYOverride = 100.0,
                        )
                    }

                    // 3. Gas Consumption History
                    SmartLpgCard {
                        InteractiveConsumptionBarChart(
                            title = "Gas Consumption Intervals",
                            intervals = state.consumptionIntervals,
                            barColor = StatusWarningOrange,
                        )
                    }

                    // 4. Leakage Event History
                    SmartLpgCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ReportProblem,
                                contentDescription = null,
                                tint = StatusCriticalRed,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Leakage Event History",
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        if (state.leakageEvents.isEmpty()) {
                            Text(
                                text = "No LPG leakage events recorded in this period.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                            )
                        } else {
                            state.leakageEvents.take(15).forEach { event ->
                                Surface(
                                    color = StatusCriticalBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = DateTimeUtils.formatDateTime(event.createdAt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "MQ-6 ADC: ${event.mq6Adc}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StatusCriticalRed,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Device Connectivity History
                    SmartLpgCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = StatusOfflineGray,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Device Connectivity History",
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        val offlineEvents = state.connectivityAlerts.filter {
                            it.type == AlertType.DEVICE_OFFLINE
                        }

                        Text(
                            text = "Current state: ${state.selectedDevice!!.connectionStatus.uppercase(Locale.getDefault())} • Last seen: ${DateTimeUtils.formatDateTime(state.selectedDevice!!.lastSeen)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (offlineEvents.isEmpty()) {
                            Text(
                                text = "No disconnection events recorded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                            )
                        } else {
                            offlineEvents.take(15).forEach { evt ->
                                HorizontalDivider(color = BorderLight)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Disconnected",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusWarningOrange,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = DateTimeUtils.formatDateTime(evt.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted,
                                    )
                                }
                            }
                        }
                    }

                    // Pagination Controls
                    if (state.hasMorePages) {
                        OutlinedButton(
                            onClick = viewModel::loadNextPage,
                            enabled = !state.isLoadingMore,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (state.isLoadingMore) {
                                CircularProgressIndicator(
                                    color = TealAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading older readings...")
                            } else {
                                Text("Load Older Readings (${state.readingsDescending.size} loaded)")
                            }
                        }
                    } else if (state.readingsDescending.isNotEmpty()) {
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Showing all ${state.readingsDescending.size} readings in ${state.selectedFilter.fullTitle.lowercase(Locale.getDefault())}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
