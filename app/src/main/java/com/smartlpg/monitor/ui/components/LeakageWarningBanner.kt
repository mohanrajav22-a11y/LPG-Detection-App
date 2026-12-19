package com.smartlpg.monitor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed

/**
 * Non-dismissible emergency safety warning shown whenever active LPG leakage is detected.
 * Cannot be silenced or dismissed by the user while the sensor continues detecting gas.
 */
@Composable
fun LeakageWarningBanner(
    deviceName: String,
    mq6Adc: Int?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StatusCriticalBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(2.dp, StatusCriticalRed),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ReportProblem,
                    contentDescription = "Emergency LPG Leakage",
                    tint = StatusCriticalRed,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "LPG LEAKAGE DETECTED!",
                        style = MaterialTheme.typography.titleMedium,
                        color = StatusCriticalRed,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = buildString {
                            append("Device: $deviceName")
                            if (mq6Adc != null) append(" • MQ-6 ADC: $mq6Adc")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Emergency Safety Procedure:\n" +
                    "1. Evacuate the room immediately.\n" +
                    "2. Turn off the cylinder regulator valve.\n" +
                    "3. Open all doors and windows for ventilation.\n" +
                    "4. Do NOT operate electrical switches or open flames.\n\n" +
                    "This alarm cannot be silenced from the app and clears only when the sensor detects normal air.",
                style = MaterialTheme.typography.bodySmall,
                color = NavyPrimary,
            )
        }
    }
}
