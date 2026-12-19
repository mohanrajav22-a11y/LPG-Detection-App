package com.smartlpg.monitor.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.data.model.UpdateCheckResult
import com.smartlpg.monitor.ui.components.AppUpdateDialog
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.components.SmartLpgCard
import com.smartlpg.monitor.ui.theme.BackgroundLight
import com.smartlpg.monitor.ui.theme.BorderLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusNormalBg
import com.smartlpg.monitor.ui.theme.StatusNormalGreen
import com.smartlpg.monitor.ui.theme.SurfaceSoft
import com.smartlpg.monitor.ui.theme.TealAccent

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToCylinderSettings: () -> Unit,
    onNavigateToCustomerSupport: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showLogoutConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
    ) {
        Text(
            text = "Profile & Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = NavyPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )

        if (state.isLoading) {
            LoadingStateView("Loading profile and preferences...")
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Profile Card
                SmartLpgCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = TealAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Account Profile",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.fullNameInput,
                        onValueChange = viewModel::onFullNameChange,
                        label = { Text("Full name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = state.profile?.email.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Email address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )

                    state.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = StatusCriticalBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = err,
                                color = StatusCriticalRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    state.successMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = StatusNormalBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = msg,
                                color = StatusNormalGreen,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = viewModel::saveProfile,
                        enabled = !state.isSavingProfile,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                    ) {
                        if (state.isSavingProfile) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Text("Update Profile")
                        }
                    }
                }

                // Registered Devices Card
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
                                text = "Registered Devices (${state.devices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                            )
                        }
                        TextButton(onClick = onNavigateToCylinderSettings) {
                            Text("Manage", color = TealAccent)
                        }
                    }

                    if (state.devices.isEmpty()) {
                        Text(
                            text = "No ESP32 monitors registered yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                        )
                    } else {
                        state.devices.forEach { device ->
                            Surface(
                                color = SurfaceSoft,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        viewModel.selectActiveDevice(device.id)
                                        onNavigateToCylinderSettings()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = device.deviceName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = buildString {
                                                append("${device.deviceIdentifier} • ${device.connectionStatus}")
                                                if (!device.firmwareVersion.isNullOrBlank()) {
                                                    append(" • FW ${device.firmwareVersion}")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Configure",
                                        tint = TealAccent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Notification Preferences Card
                SmartLpgCard {
                    Text(
                        text = "Notification Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val prefs = state.notificationPreferences
                    PreferenceSwitchRow(
                        title = "LPG Leakage Alerts",
                        subtitle = "Always enabled for physical safety",
                        checked = true,
                        enabled = false,
                        onCheckedChange = {},
                    )
                    HorizontalDivider(color = BorderLight)
                    PreferenceSwitchRow(
                        title = "Low Gas Warnings",
                        subtitle = "Notify when cylinder falls below low threshold",
                        checked = prefs?.lowGasAlertsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            viewModel.updateNotificationPrefs { it.copy(lowGasAlertsEnabled = enabled) }
                        },
                    )
                    HorizontalDivider(color = BorderLight)
                    PreferenceSwitchRow(
                        title = "Critical Gas Level",
                        subtitle = "Notify when cylinder is almost empty",
                        checked = prefs?.criticalGasAlertsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            viewModel.updateNotificationPrefs { it.copy(criticalGasAlertsEnabled = enabled) }
                        },
                    )
                    HorizontalDivider(color = BorderLight)
                    PreferenceSwitchRow(
                        title = "Device Disconnected",
                        subtitle = "Notify if ESP32 stops communicating",
                        checked = prefs?.deviceOfflineAlertsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            viewModel.updateNotificationPrefs {
                                it.copy(deviceOfflineAlertsEnabled = enabled)
                            }
                        },
                    )
                    HorizontalDivider(color = BorderLight)
                    PreferenceSwitchRow(
                        title = "Sensor Error Alerts",
                        subtitle = "Notify on HX711 or MQ-6 sensor fault",
                        checked = prefs?.sensorErrorAlertsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            viewModel.updateNotificationPrefs { it.copy(sensorErrorAlertsEnabled = enabled) }
                        },
                    )
                    HorizontalDivider(color = BorderLight)
                    PreferenceSwitchRow(
                        title = "Dashboard Auto-Refresh",
                        subtitle = "Periodically refresh readings & online status",
                        checked = state.autoRefreshEnabled,
                        onCheckedChange = viewModel::setAutoRefresh,
                    )
                }

                // App Updates Card
                SmartLpgCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = TealAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Current Version: v${AppConfig.appVersion} (Build ${AppConfig.appVersionCode})",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                    state.updateStatusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = TealAccent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = viewModel::checkForUpdates,
                        enabled = !state.isCheckingUpdates,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        if (state.isCheckingUpdates) {
                            CircularProgressIndicator(
                                color = TealAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking Supabase...")
                        } else {
                            Text("Check for Updates", color = TealAccent)
                        }
                    }
                }

                // Customer Support Link inside Settings
                SmartLpgCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToCustomerSupport),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = null,
                                tint = TealAccent,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Customer Support & FAQ",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary,
                                )
                                Text(
                                    text = "Contact support, view FAQs, or report a problem",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = SlateMuted,
                        )
                    }
                }

                // Logout
                OutlinedButton(
                    onClick = { showLogoutConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        tint = StatusCriticalRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Logout", color = StatusCriticalRed, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Sign Out") },
            text = {
                Text(
                    "Are you sure you want to log out of Smart LPG Monitor? You can sign back in anytime.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        viewModel.logout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCriticalRed),
                ) {
                    Text("Logout")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    when (val update = state.updateCheckResult) {
        is UpdateCheckResult.OptionalUpdate -> {
            AppUpdateDialog(
                release = update.release,
                isMandatory = false,
                onDismiss = viewModel::dismissUpdateDialog,
            )
        }
        is UpdateCheckResult.MandatoryUpdate -> {
            AppUpdateDialog(
                release = update.release,
                isMandatory = true,
                onDismiss = {},
            )
        }
        else -> Unit
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = TealAccent,
            ),
        )
    }
}
