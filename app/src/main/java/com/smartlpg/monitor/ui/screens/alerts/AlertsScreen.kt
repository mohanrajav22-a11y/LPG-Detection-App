package com.smartlpg.monitor.ui.screens.alerts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.core.util.DateTimeUtils
import com.smartlpg.monitor.data.model.AlertItem
import com.smartlpg.monitor.data.model.AlertSeverity
import com.smartlpg.monitor.data.model.AlertType
import com.smartlpg.monitor.ui.components.EmptyStateView
import com.smartlpg.monitor.ui.components.ErrorStateView
import com.smartlpg.monitor.ui.components.LeakageWarningBanner
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.components.SmartLpgCard
import com.smartlpg.monitor.ui.theme.BackgroundLight
import com.smartlpg.monitor.ui.theme.BorderLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusOfflineBg
import com.smartlpg.monitor.ui.theme.StatusOfflineGray
import com.smartlpg.monitor.ui.theme.StatusWarningBg
import com.smartlpg.monitor.ui.theme.StatusWarningOrange
import com.smartlpg.monitor.ui.theme.SurfaceWhite
import com.smartlpg.monitor.ui.theme.TealAccent
import com.smartlpg.monitor.ui.theme.TealLight

@Composable
fun AlertsScreen(
    viewModel: AlertsViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
    ) {
        if (state.isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = TealAccent,
                trackColor = TealLight,
            )
        }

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
                    text = "Safety & Alerts",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NavyPrimary,
                )
                Text(
                    text = "Leakage alarms have highest priority",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.alerts.any { !it.isRead && it.type != AlertType.LEAKAGE }) {
                    TextButton(onClick = viewModel::markAllNonLeakageRead) {
                        Icon(
                            imageVector = Icons.Outlined.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = TealAccent,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Read Non-Leak", color = TealAccent)
                    }
                }
                IconButton(onClick = viewModel::refresh) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh alerts",
                        tint = NavyPrimary,
                    )
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.selectedTypeFilter == null,
                onClick = { viewModel.setFilter(null) },
                label = { Text("All") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = TealLight,
                    selectedLabelColor = NavyPrimary,
                ),
            )
            AlertType.entries.forEach { type ->
                FilterChip(
                    selected = state.selectedTypeFilter == type,
                    onClick = { viewModel.setFilter(type) },
                    label = { Text(type.displayTitle) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealLight,
                        selectedLabelColor = NavyPrimary,
                    ),
                )
            }
        }

        state.actionMessage?.let { msg ->
            Surface(
                color = StatusWarningBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = msg,
                    color = NavyPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        when {
            state.isLoading -> LoadingStateView("Loading alerts...")
            state.errorMessage != null && state.alerts.isEmpty() -> {
                ErrorStateView(
                    message = state.errorMessage!!,
                    onRetry = viewModel::refresh,
                )
            }
            state.filteredAlerts.isEmpty() && state.activeLeakageDeviceName == null -> {
                EmptyStateView(
                    title = "No Alerts Found",
                    message = "You have no safety or gas level alerts matching the current filter.",
                    icon = Icons.Outlined.NotificationsNone,
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.activeLeakageDeviceName != null) {
                        item(key = "active_leak_banner") {
                            LeakageWarningBanner(
                                deviceName = state.activeLeakageDeviceName!!,
                                mq6Adc = state.activeLeakageMq6Adc,
                            )
                        }
                    }

                    items(state.filteredAlerts, key = { it.id }) { alert ->
                        val isActiveLeak = alert.type == AlertType.LEAKAGE &&
                            state.activeLeakageDeviceIds.contains(alert.deviceId)
                        AlertCard(
                            alert = alert,
                            isActiveLeakage = isActiveLeak,
                            onMarkAsRead = { viewModel.markAsRead(alert) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(
    alert: AlertItem,
    isActiveLeakage: Boolean,
    onMarkAsRead: () -> Unit,
) {
    val (accentColor, badgeBg, icon) = alertVisuals(alert.type, alert.severity)
    val isLeakage = alert.type == AlertType.LEAKAGE

    SmartLpgCard(
        containerColor = if (!alert.isRead && isLeakage) StatusCriticalBg else SurfaceWhite,
        borderColor = if (isLeakage) StatusCriticalRed else BorderLight,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = alert.type.displayTitle,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = alert.type.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isLeakage) StatusCriticalRed else NavyPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${alert.deviceName} • ${DateTimeUtils.formatDateTime(alert.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
                ) {
                    Text(
                        text = alert.severity.dbValue,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (alert.isRead) "Reviewed" else "Unread",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (alert.isRead) SlateMuted else accentColor,
                    fontWeight = if (alert.isRead) FontWeight.Normal else FontWeight.SemiBold,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = alert.message,
            style = MaterialTheme.typography.bodyMedium,
            color = NavyPrimary,
        )

        if (isActiveLeakage) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Active danger: cannot be dismissed or silenced while leakage is detected.",
                style = MaterialTheme.typography.bodySmall,
                color = StatusCriticalRed,
                fontWeight = FontWeight.SemiBold,
            )
        } else if (!alert.isRead) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onMarkAsRead) {
                    Text(
                        text = if (isLeakage) "Acknowledge Past Log" else "Mark as Read",
                        color = TealAccent,
                    )
                }
            }
        }
    }
}

private fun alertVisuals(
    type: AlertType,
    severity: AlertSeverity,
): Triple<Color, Color, ImageVector> {
    return when (type) {
        AlertType.LEAKAGE -> Triple(
            StatusCriticalRed,
            StatusCriticalBg,
            Icons.Outlined.ReportProblem,
        )
        AlertType.CRITICAL_GAS -> Triple(
            StatusCriticalRed,
            StatusCriticalBg,
            Icons.Outlined.Error,
        )
        AlertType.LOW_GAS -> Triple(
            StatusWarningOrange,
            StatusWarningBg,
            Icons.Outlined.WarningAmber,
        )
        AlertType.SENSOR_ERROR -> Triple(
            StatusWarningOrange,
            StatusWarningBg,
            Icons.Outlined.WarningAmber,
        )
        AlertType.DEVICE_OFFLINE -> Triple(
            if (severity == AlertSeverity.HIGH) StatusWarningOrange else StatusOfflineGray,
            StatusOfflineBg,
            Icons.Outlined.CloudOff,
        )
    }
}
