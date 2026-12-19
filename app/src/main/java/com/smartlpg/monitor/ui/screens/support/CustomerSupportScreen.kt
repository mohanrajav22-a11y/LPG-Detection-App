package com.smartlpg.monitor.ui.screens.support

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartlpg.monitor.core.config.AppConfig
import com.smartlpg.monitor.core.util.DateTimeUtils
import com.smartlpg.monitor.ui.components.ConfigurationWarningBanner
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

private data class FaqEntry(val question: String, val answer: String)

private val FAQ_ITEMS = listOf(
    FaqEntry(
        question = "How is my remaining LPG percentage calculated?",
        answer = "The app subtracts your cylinder's empty tare weight from the measured total weight, then divides by your configured cylinder capacity and clamps the result between 0% and 100%.",
    ),
    FaqEntry(
        question = "Why should I enter my cylinder's exact tare weight?",
        answer = "Empty cylinder tare weight varies across manufacturers (for example 14.2 kg cylinders typically range from 14.8 kg to 16.5 kg). Always enter the tare weight stamped on your cylinder collar.",
    ),
    FaqEntry(
        question = "Why does the dashboard say 'Calculating consumption'?",
        answer = "Estimated remaining hours and days require real historical readings over time (at least 2 hours with measurable usage) and never use fabricated numbers.",
    ),
    FaqEntry(
        question = "Why can't I dismiss an active LPG leakage alert?",
        answer = "For your physical safety, active leakage warnings remain locked until the MQ-6 sensor confirms gas levels have returned to normal. The ESP32 buzzer and LCD also operate independently of the cloud.",
    ),
    FaqEntry(
        question = "What does 'Device Offline' mean?",
        answer = "Your ESP32 monitoring unit has not sent a valid sensor reading or heartbeat within the configured timeout (2 minutes). Check Wi-Fi connectivity and USB/5V power to the ESP32.",
    ),
)

@Composable
fun CustomerSupportScreen(
    viewModel: CustomerSupportViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var emailLaunchError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = NavyPrimary,
                )
            }
            Text(
                text = "Customer Support",
                style = MaterialTheme.typography.headlineSmall,
                color = NavyPrimary,
            )
        }

        if (state.isLoading) {
            LoadingStateView("Loading support details...")
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Support Contact Card
                SmartLpgCard {
                    Text(
                        text = AppConfig.supportCompanyName,
                        style = MaterialTheme.typography.titleLarge,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Support Email: ${AppConfig.supportEmail}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted,
                    )
                    Text(
                        text = "App Version: ${AppConfig.appVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )

                    if (!AppConfig.isSupportEmailConfigured()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ConfigurationWarningBanner(
                            message = "Set SUPPORT_EMAIL in local.properties before releasing to production.",
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            emailLaunchError = null
                            val recipient = if (AppConfig.isSupportEmailConfigured()) {
                                AppConfig.supportEmail
                            } else {
                                ""
                            }
                            val mailtoUri = Uri.parse(
                                "mailto:${Uri.encode(recipient)}" +
                                    "?subject=${Uri.encode(state.buildEmailSubject())}" +
                                    "&body=${Uri.encode(state.buildEmailBody())}",
                            )
                            val intent = Intent(Intent.ACTION_SENDTO, mailtoUri)
                            runCatching {
                                context.startActivity(intent)
                            }.onFailure {
                                emailLaunchError =
                                    "No email application found on this device. You can still submit a ticket below."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Email,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Contact Support")
                    }

                    emailLaunchError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = err,
                            color = StatusCriticalRed,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                // Report a Problem Card (Supabase support_requests)
                SmartLpgCard {
                    Text(
                        text = "Report a Problem",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Submit an issue report directly to our support queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.problemSubject,
                        onValueChange = viewModel::onSubjectChange,
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = state.problemDescription,
                        onValueChange = viewModel::onDescriptionChange,
                        label = { Text("Describe the issue") },
                        minLines = 3,
                        maxLines = 6,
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
                        onClick = viewModel::submitProblemReport,
                        enabled = !state.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    ) {
                        if (state.isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submit Support Ticket")
                        }
                    }
                }

                // Recent Support Tickets
                if (state.tickets.isNotEmpty()) {
                    SmartLpgCard {
                        Text(
                            text = "Recent Support Tickets",
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        state.tickets.forEach { ticket ->
                            Surface(
                                color = SurfaceSoft,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = ticket.subject,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = NavyPrimary,
                                        )
                                        Text(
                                            text = ticket.status.uppercase(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TealAccent,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = ticket.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted,
                                    )
                                    if (ticket.createdAt.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = DateTimeUtils.formatDateTime(ticket.createdAt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // FAQ Section
                SmartLpgCard {
                    Text(
                        text = "Frequently Asked Questions",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FAQ_ITEMS.forEachIndexed { idx, faq ->
                        FaqAccordionItem(faq)
                        if (idx < FAQ_ITEMS.lastIndex) {
                            HorizontalDivider(color = BorderLight)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun FaqAccordionItem(faq: FaqEntry) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = faq.question,
                style = MaterialTheme.typography.bodyMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = SlateMuted,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = faq.answer,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
