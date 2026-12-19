package com.smartlpg.monitor.ui.screens.cylinder

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.data.model.CylinderPreset
import com.smartlpg.monitor.ui.components.EmptyStateView
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.components.SmartLpgCard
import com.smartlpg.monitor.ui.theme.BackgroundLight
import com.smartlpg.monitor.ui.theme.BlueLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusNormalBg
import com.smartlpg.monitor.ui.theme.StatusNormalGreen
import com.smartlpg.monitor.ui.theme.SurfaceSoft
import com.smartlpg.monitor.ui.theme.TealAccent
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CylinderSettingsScreen(
    viewModel: CylinderSettingsViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var presetDropdownExpanded by remember { mutableStateOf(false) }
    var deviceDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = NavyPrimary,
                    )
                }
                Text(
                    text = "Cylinder Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NavyPrimary,
                )
            }
            TextButton(onClick = { viewModel.setShowRegisterDialog(true) }) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = TealAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pair Device", color = TealAccent)
            }
        }

        if (state.isLoading) {
            LoadingStateView("Loading cylinder configuration...")
        } else if (state.selectedDevice == null) {
            EmptyStateView(
                title = "No Device Paired",
                message = "Power on your ESP32 and enter the Device ID shown on its 16×2 LCD to pair.",
                actionLabel = "Pair ESP32 Device",
                onAction = { viewModel.setShowRegisterDialog(true) },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Device switcher if multiple devices exist
                if (state.devices.size > 1) {
                    SmartLpgCard {
                        Text(
                            text = "Select Device",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ExposedDropdownMenuBox(
                            expanded = deviceDropdownExpanded,
                            onExpandedChange = { deviceDropdownExpanded = !deviceDropdownExpanded },
                        ) {
                            OutlinedTextField(
                                value = "${state.selectedDevice?.deviceName} (${state.selectedDevice?.deviceIdentifier})",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = deviceDropdownExpanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(),
                                shape = RoundedCornerShape(14.dp),
                            )
                            ExposedDropdownMenu(
                                expanded = deviceDropdownExpanded,
                                onDismissRequest = { deviceDropdownExpanded = false },
                            ) {
                                state.devices.forEach { device ->
                                    DropdownMenuItem(
                                        text = { Text("${device.deviceName} (${device.deviceIdentifier})") },
                                        onClick = {
                                            deviceDropdownExpanded = false
                                            viewModel.selectDevice(device.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Device Identity & Cylinder Specifications Card
                SmartLpgCard {
                    Text(
                        text = "Device & Cylinder Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = state.deviceNameInput,
                        onValueChange = viewModel::onDeviceNameChange,
                        label = { Text("Device name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.deviceIdentifierInput,
                        onValueChange = viewModel::onDeviceIdentifierChange,
                        label = { Text("Device identifier (e.g., ESP32-LPG-001)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Capacity preset dropdown
                    ExposedDropdownMenuBox(
                        expanded = presetDropdownExpanded,
                        onExpandedChange = { presetDropdownExpanded = !presetDropdownExpanded },
                    ) {
                        OutlinedTextField(
                            value = state.selectedPreset.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Cylinder capacity preset") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = presetDropdownExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            shape = RoundedCornerShape(14.dp),
                        )
                        ExposedDropdownMenu(
                            expanded = presetDropdownExpanded,
                            onDismissRequest = { presetDropdownExpanded = false },
                        ) {
                            CylinderPreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        presetDropdownExpanded = false
                                        viewModel.onPresetSelected(preset)
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.capacityInput,
                        onValueChange = viewModel::onCapacityChange,
                        label = { Text("Cylinder capacity (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.tareWeightInput,
                        onValueChange = viewModel::onTareWeightChange,
                        label = { Text("Empty cylinder tare weight (kg)") },
                        supportingText = {
                            Text(
                                "Check the tare weight stamped on your cylinder collar — not every cylinder has the same tare weight.",
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = state.lowThresholdInput,
                            onValueChange = viewModel::onLowThresholdChange,
                            label = { Text("Low gas (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        )
                        OutlinedTextField(
                            value = state.criticalThresholdInput,
                            onValueChange = viewModel::onCriticalThresholdChange,
                            label = { Text("Critical gas (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                }

                // Live Recalculation Preview Card
                if (state.latestReading != null && state.previewRemainingKg != null && state.previewPercentage != null) {
                    SmartLpgCard(containerColor = BlueLight) {
                        Text(
                            text = "Recalculated Gas Preview",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = String.format(
                                Locale.getDefault(),
                                "Measured Total: %.2f kg → Remaining LPG: %.2f kg (%.1f%%)",
                                state.latestReading!!.totalWeightKg,
                                state.previewRemainingKg!!,
                                state.previewPercentage!!,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                state.errorMessage?.let { err ->
                    Surface(
                        color = StatusCriticalBg,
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

                state.successMessage?.let { msg ->
                    Surface(
                        color = StatusNormalBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg,
                            color = StatusNormalGreen,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Button(
                    onClick = viewModel::saveSettings,
                    enabled = !state.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save & Sync Configuration")
                    }
                }

                // Device Security Card
                SmartLpgCard {
                    Text(
                        text = "Re-Pair & Token Security",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Rotating revokes the active token and puts the ESP32 back into LCD Pairing Mode (or you can hold the ESP32 BOOT button for 3 seconds to re-pair).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = viewModel::rotateDeviceToken,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Rotate Device Token")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (state.showRegisterDialog) {
        PairDeviceDialog(
            isSaving = state.isSaving,
            errorMessage = state.errorMessage,
            onDismiss = { viewModel.setShowRegisterDialog(false) },
            onPair = viewModel::pairDeviceById,
        )
    }

    state.issuedDeviceToken?.let { token ->
        AlertDialog(
            onDismissRequest = viewModel::dismissIssuedTokenDialog,
            title = { Text("Save ESP32 Device Token") },
            text = {
                Column {
                    Text(
                        text = "Copy this token into your ESP32 firmware now. For security, it will never be shown again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = SurfaceSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = token,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = NavyPrimary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(token))
                        viewModel.dismissIssuedTokenDialog()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy & Close")
                }
            },
        )
    }
}

@Composable
private fun PairDeviceDialog(
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onPair: (name: String, identifier: String, capacity: String, tare: String) -> Unit,
) {
    var identifier by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("Kitchen Cylinder") }
    var capacity by remember { mutableStateOf("14.2") }
    var tare by remember { mutableStateOf("15.3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair ESP32 Device") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Power on your ESP32 and enter the Device ID shown on its 16×2 LCD (e.g. LPG-A1B2C3).",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it.uppercase() },
                    label = { Text("ESP32 Device ID (from LCD)") },
                    placeholder = { Text("LPG-A1B2C3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capacity,
                        onValueChange = { capacity = it },
                        label = { Text("Capacity (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = tare,
                        onValueChange = { tare = it },
                        label = { Text("Tare (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = StatusCriticalRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPair(name, identifier, capacity, tare) },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
            ) {
                Text(if (isSaving) "Pairing..." else "Pair Device")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
