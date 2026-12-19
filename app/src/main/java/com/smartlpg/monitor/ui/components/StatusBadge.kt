package com.smartlpg.monitor.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartlpg.monitor.core.util.GasStatus
import com.smartlpg.monitor.ui.theme.StatusCriticalBg
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.StatusNormalBg
import com.smartlpg.monitor.ui.theme.StatusNormalGreen
import com.smartlpg.monitor.ui.theme.StatusOfflineBg
import com.smartlpg.monitor.ui.theme.StatusOfflineGray
import com.smartlpg.monitor.ui.theme.StatusWarningBg
import com.smartlpg.monitor.ui.theme.StatusWarningOrange

data class GasStatusVisuals(
    val color: Color,
    val backgroundColor: Color,
    val icon: ImageVector,
)

fun gasStatusVisuals(status: GasStatus): GasStatusVisuals {
    return when (status) {
        GasStatus.NORMAL -> GasStatusVisuals(
            color = StatusNormalGreen,
            backgroundColor = StatusNormalBg,
            icon = Icons.Outlined.CheckCircle,
        )
        GasStatus.LOW_GAS -> GasStatusVisuals(
            color = StatusWarningOrange,
            backgroundColor = StatusWarningBg,
            icon = Icons.Outlined.WarningAmber,
        )
        GasStatus.CRITICAL_GAS -> GasStatusVisuals(
            color = StatusCriticalRed,
            backgroundColor = StatusCriticalBg,
            icon = Icons.Outlined.Error,
        )
        GasStatus.LEAKAGE_DETECTED -> GasStatusVisuals(
            color = StatusCriticalRed,
            backgroundColor = StatusCriticalBg,
            icon = Icons.Outlined.ReportProblem,
        )
        GasStatus.DEVICE_OFFLINE -> GasStatusVisuals(
            color = StatusOfflineGray,
            backgroundColor = StatusOfflineBg,
            icon = Icons.Outlined.CloudOff,
        )
        GasStatus.SENSOR_ERROR -> GasStatusVisuals(
            color = StatusWarningOrange,
            backgroundColor = StatusWarningBg,
            icon = Icons.Outlined.WarningAmber,
        )
    }
}

@Composable
fun GasStatusBadge(
    status: GasStatus,
    modifier: Modifier = Modifier,
) {
    val visuals = gasStatusVisuals(status)
    Surface(
        modifier = modifier,
        color = visuals.backgroundColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = visuals.icon,
                contentDescription = status.label,
                tint = visuals.color,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                color = visuals.color,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
