package com.smartlpg.monitor.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.core.util.ConsumptionEstimate
import com.smartlpg.monitor.core.util.DateTimeUtils
import com.smartlpg.monitor.core.util.GasStatus
import com.smartlpg.monitor.data.model.Device
import com.smartlpg.monitor.data.model.DeviceSettings
import com.smartlpg.monitor.data.model.SensorReading
import com.smartlpg.monitor.ui.components.EmptyStateView
import com.smartlpg.monitor.ui.components.ErrorStateView
import com.smartlpg.monitor.ui.components.GasCircularGauge
import com.smartlpg.monitor.ui.components.GasStatusBadge
import com.smartlpg.monitor.ui.components.LeakageWarningBanner
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.components.NetworkOfflineBanner
import com.smartlpg.monitor.ui.components.SmartLpgCard
import com.smartlpg.monitor.ui.components.gasStatusVisuals
import com.smartlpg.monitor.ui.theme.BackgroundLight
import com.smartlpg.monitor.ui.theme.BlueAccent
import com.smartlpg.monitor.ui.theme.BorderLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusNormalBg
import com.smartlpg.monitor.ui.theme.StatusNormalGreen
import com.smartlpg.monitor.ui.theme.StatusOfflineBg
import com.smartlpg.monitor.ui.theme.StatusOfflineGray
import com.smartlpg.monitor.ui.theme.StatusWarningOrange
import com.smartlpg.monitor.ui.theme.SurfaceSoft
import com.smartlpg.monitor.ui.theme.TealAccent
import com.smartlpg.monitor.ui.theme.TealLight
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToAlerts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCylinderSettings: () -> Unit,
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

        when {
            state.isLoading -> LoadingStateView("Loading Smart LPG dashboard...")
            state.errorMessage != null && state.devices.isEmpty() -> {
                ErrorStateView(
                    message = state.errorMessage!!,
                    onRetry = viewModel::refresh,
                )
            }
            else -> {
                HomeDashboardContent(
                    state = state,
                    onRefresh = viewModel::refresh,
                    onSelectDevice = viewModel::selectDevice,
                    onNavigateToAlerts = onNavigateToAlerts,
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToCylinderSettings = onNavigateToCylinderSettings,
                )
            }
        }
    }
}

@Composable
private fun HomeDashboardContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onSelectDevice: (String) -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCylinderSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Header
        DashboardHeader(
            userName = state.profile?.fullName ?: "Home User",
            selectedDevice = state.selectedDevice,
            devices = state.devices,
            isDeviceOnline = state.isDeviceOnline,
            unreadAlertCount = state.unreadAlertCount,
            onSelectDevice = onSelectDevice,
            onRefresh = onRefresh,
            onNavigateToAlerts = onNavigateToAlerts,
            onNavigateToSettings = onNavigateToSettings,
        )

        if (!state.isNetworkConnected) {
            NetworkOfflineBanner()
        }

        state.errorMessage?.let { err ->
            Surface(
                color = com.smartlpg.monitor.ui.theme.StatusCriticalBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = err,
                    color = StatusCriticalRed,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Empty state when no ESP32 device is linked yet
        if (state.selectedDevice == null) {
            EmptyStateView(
                title = "No ESP32 Monitor Paired",
                message = "Power on your ESP32 and enter the Device ID shown on its 16×2 LCD to view live cylinder weight, gas percentage, and leakage alerts.",
                actionLabel = "Pair ESP32 Device",
                onAction = onNavigateToCylinderSettings,
            )
            return@Column
        }

        // Non-dismissible Leakage Emergency Banner
        if (state.latestReading?.leakageDetected == true) {
            LeakageWarningBanner(
                deviceName = state.selectedDevice.deviceName,
                mq6Adc = state.latestReading.mq6Adc,
            )
        }

        // 2. Main Gas Monitoring Card
        MainGasMonitoringCard(
            gasPercentage = state.gasPercentage,
            remainingLpgKg = state.remainingLpgKg,
            latestReading = state.latestReading,
            settings = state.settings,
            gasStatus = state.gasStatus,
            onConfigureCylinder = onNavigateToCylinderSettings,
        )

        // 3. Estimated Remaining Time Card
        EstimatedTimeCard(
            estimate = state.consumptionEstimate,
            lastUpdatedIso = state.latestReading?.createdAt,
        )

        // 4. Device Status Card
        DeviceHealthCard(
            device = state.selectedDevice,
            isDeviceOnline = state.isDeviceOnline,
            latestReading = state.latestReading,
            onManageDevice = onNavigateToCylinderSettings,
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun DashboardHeader(
    userName: String,
    selectedDevice: Device?,
    devices: List<Device>,
    isDeviceOnline: Boolean,
    unreadAlertCount: Int,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    var deviceMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Hello, $userName",
                style = MaterialTheme.typography.headlineSmall,
                color = NavyPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (selectedDevice != null) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isDeviceOnline) StatusNormalBg else StatusOfflineBg)
                            .clickable(enabled = devices.size > 1) {
                                deviceMenuExpanded = true
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDeviceOnline) StatusNormalGreen else StatusOfflineGray,
                                ),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${selectedDevice.deviceName} • ${if (isDeviceOnline) "Online" else "Offline"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDeviceOnline) StatusNormalGreen else StatusOfflineGray,
                        )
                        if (devices.size > 1) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "Switch device",
                                tint = if (isDeviceOnline) StatusNormalGreen else StatusOfflineGray,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = deviceMenuExpanded,
                        onDismissRequest = { deviceMenuExpanded = false },
                    ) {
                        devices.forEach { device ->
                            DropdownMenuItem(
                                text = { Text("${device.deviceName} (${device.deviceIdentifier})") },
                                onClick = {
                                    deviceMenuExpanded = false
                                    onSelectDevice(device.id)
                                },
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "No device connected",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh dashboard",
                    tint = NavyPrimary,
                )
            }
            IconButton(onClick = onNavigateToAlerts) {
                BadgedBox(
                    badge = {
                        if (unreadAlertCount > 0) {
                            Badge(containerColor = StatusCriticalRed) {
                                Text(
                                    text = if (unreadAlertCount > 9) "9+" else unreadAlertCount.toString(),
                                    color = Color.White,
                                )
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Alerts",
                        tint = NavyPrimary,
                    )
                }
            }
            IconButton(onClick = onNavigateToSettings) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = "Profile & Settings",
                    tint = NavyPrimary,
                )
            }
        }
    }
}

@Composable
private fun MainGasMonitoringCard(
    gasPercentage: Double?,
    remainingLpgKg: Double?,
    latestReading: SensorReading?,
    settings: DeviceSettings?,
    gasStatus: GasStatus,
    onConfigureCylinder: () -> Unit,
) {
    val visuals = gasStatusVisuals(gasStatus)

    SmartLpgCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Cylinder Gas Level",
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
            )
            GasStatusBadge(status = gasStatus)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            GasCircularGauge(
                percentage = gasPercentage,
                remainingKg = remainingLpgKg,
                accentColor = visuals.color,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = BorderLight)
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MetricTile(
                label = "Remaining LPG",
                value = remainingLpgKg?.let { String.format(Locale.getDefault(), "%.2f kg", it) } ?: "--",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Total Weight",
                value = latestReading?.totalWeightKg?.let {
                    String.format(Locale.getDefault(), "%.2f kg", it)
                } ?: "--",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Capacity",
                value = settings?.cylinderCapacityKg?.let {
                    String.format(Locale.getDefault(), "%.1f kg", it)
                } ?: "--",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onConfigureCylinder,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = TealAccent,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cylinder & Tare Settings", color = TealAccent)
        }
    }
}

@Composable
private fun EstimatedTimeCard(
    estimate: ConsumptionEstimate,
    lastUpdatedIso: String?,
) {
    SmartLpgCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AccessTime,
                    contentDescription = null,
                    tint = BlueAccent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Estimated Remaining Time",
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                )
            }
            Text(
                text = if (lastUpdatedIso != null) {
                    "Updated ${DateTimeUtils.formatRelativeTime(lastUpdatedIso)}"
                } else {
                    "No updates"
                },
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (estimate) {
            is ConsumptionEstimate.Available -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricTile(
                        label = "Remaining Days",
                        value = String.format(Locale.getDefault(), "%.1f days", estimate.estimatedRemainingDays),
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Remaining Hours",
                        value = String.format(Locale.getDefault(), "%.0f hrs", estimate.estimatedRemainingHours),
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = "Avg Daily Usage",
                        value = String.format(Locale.getDefault(), "%.2f kg/d", estimate.averageDailyConsumptionKg),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "Calculated from %d valid readings over %.1f hours.",
                        estimate.sampleCount,
                        estimate.observationSpanHours,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
            }

            is ConsumptionEstimate.InsufficientData -> {
                Surface(
                    color = SurfaceSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = estimate.headline,
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = estimate.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceHealthCard(
    device: Device,
    isDeviceOnline: Boolean,
    latestReading: SensorReading?,
    onManageDevice: () -> Unit,
) {
    val sensorHealthText = when {
        latestReading == null -> "Awaiting first reading"
        latestReading.sensorFault -> "Sensor Error (Check wiring)"
        else -> "Healthy"
    }
    val sensorHealthColor = when {
        latestReading == null -> SlateMuted
        latestReading.sensorFault -> StatusWarningOrange
        else -> StatusNormalGreen
    }

    SmartLpgCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Router,
                    contentDescription = null,
                    tint = TealAccent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Device Status",
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                )
            }
            Text(
                text = if (isDeviceOnline) "ESP32 Online" else "ESP32 Offline",
                style = MaterialTheme.typography.labelMedium,
                color = if (isDeviceOnline) StatusNormalGreen else StatusOfflineGray,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        StatusInfoRow("Device ID", device.deviceIdentifier)
        if (!device.firmwareVersion.isNullOrBlank()) {
            StatusInfoRow("Firmware", "v${device.firmwareVersion}")
        }
        StatusInfoRow(
            "Last Communication",
            if (device.lastSeen != null) {
                "${DateTimeUtils.formatRelativeTime(device.lastSeen)} (${DateTimeUtils.formatShortTime(device.lastSeen)})"
            } else {
                "Never connected"
            },
        )
        StatusInfoRow(
            "Latest Sensor Reading",
            if (latestReading != null) {
                String.format(
                    Locale.getDefault(),
                    "%.2f kg • MQ-6 ADC %d",
                    latestReading.totalWeightKg,
                    latestReading.mq6Adc,
                )
            } else {
                "No readings received yet"
            },
        )
        StatusInfoRow("Sensor Health", sensorHealthText, valueColor = sensorHealthColor)

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onManageDevice,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft, contentColor = NavyPrimary),
        ) {
            Icon(
                imageVector = Icons.Outlined.Scale,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add or Configure Device")
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted,
        )
    }
}

@Composable
private fun StatusInfoRow(
    label: String,
    value: String,
    valueColor: Color = NavyPrimary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SlateMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.Medium,
        )
    }
}
