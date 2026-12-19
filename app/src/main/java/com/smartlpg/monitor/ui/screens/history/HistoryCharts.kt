package com.smartlpg.monitor.ui.screens.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartlpg.monitor.core.util.DateTimeUtils
import com.smartlpg.monitor.ui.theme.BorderLight
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.SurfaceSoft
import java.util.Locale
import kotlin.math.roundToInt

data class ChartDataPoint(
    val value: Double,
    val timestampIso: String,
)

@Composable
fun InteractiveLineChart(
    title: String,
    unit: String,
    points: List<ChartDataPoint>,
    lineColor: Color,
    minYOverride: Double? = null,
    maxYOverride: Double? = null,
    modifier: Modifier = Modifier,
) {
    var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
            )
            val activePoint = points.getOrNull(selectedIndex)
            if (activePoint != null) {
                Text(
                    text = String.format(Locale.getDefault(), "%.2f %s", activePoint.value, unit),
                    style = MaterialTheme.typography.titleMedium,
                    color = lineColor,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (points.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = SurfaceSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No readings available in this time window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    modifier = Modifier.padding(14.dp),
                )
            }
            return@Column
        }

        val activePoint = points.getOrNull(selectedIndex)
        if (activePoint != null) {
            Text(
                text = "Selected: ${DateTimeUtils.formatDateTime(activePoint.timestampIso)} (tap or drag chart)",
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val minY = minYOverride ?: (points.minOf { it.value } * 0.95)
        val rawMaxY = maxYOverride ?: (points.maxOf { it.value } * 1.05)
        val maxY = if (rawMaxY <= minY) minY + 1.0 else rawMaxY

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.size > 1 && size.width > 0) {
                            val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIndex = (ratio * (points.size - 1)).roundToInt()
                        } else {
                            selectedIndex = 0
                        }
                    }
                }
                .pointerInput(points) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        if (points.size > 1 && size.width > 0) {
                            val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIndex = (ratio * (points.size - 1)).roundToInt()
                        }
                    }
                },
        ) {
            val paddingVertical = 14.dp.toPx()
            val chartHeight = size.height - paddingVertical * 2
            val chartWidth = size.width

            // Horizontal reference grid lines
            for (step in 0..3) {
                val y = paddingVertical + (chartHeight / 3f) * step
                drawLine(
                    color = BorderLight,
                    start = Offset(0f, y),
                    end = Offset(chartWidth, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val coords = points.mapIndexed { index, point ->
                val x = if (points.size == 1) {
                    chartWidth / 2f
                } else {
                    (index.toFloat() / (points.size - 1).toFloat()) * chartWidth
                }
                val normalizedY = ((point.value - minY) / (maxY - minY)).toFloat().coerceIn(0f, 1f)
                val y = paddingVertical + chartHeight * (1f - normalizedY)
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, size.height - paddingVertical)
                    lineTo(coords.first().x, size.height - paddingVertical)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent),
                    ),
                )

                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Highlight selected point
            coords.getOrNull(selectedIndex)?.let { selectedCoord ->
                drawLine(
                    color = lineColor.copy(alpha = 0.45f),
                    start = Offset(selectedCoord.x, paddingVertical),
                    end = Offset(selectedCoord.x, size.height - paddingVertical),
                    strokeWidth = 1.5.dp.toPx(),
                )
                drawCircle(
                    color = Color.White,
                    radius = 6.dp.toPx(),
                    center = selectedCoord,
                )
                drawCircle(
                    color = lineColor,
                    radius = 4.dp.toPx(),
                    center = selectedCoord,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = DateTimeUtils.formatShortDate(points.first().timestampIso),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
            Text(
                text = String.format(Locale.getDefault(), "Range: %.1f – %.1f %s", minY, maxY, unit),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
            Text(
                text = DateTimeUtils.formatShortDate(points.last().timestampIso),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
        }
    }
}

@Composable
fun InteractiveConsumptionBarChart(
    title: String,
    intervals: List<ConsumptionPoint>,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    var selectedIndex by remember(intervals) { mutableIntStateOf(intervals.lastIndex) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
            )
            val active = intervals.getOrNull(selectedIndex)
            if (active != null) {
                Text(
                    text = String.format(Locale.getDefault(), "%.3f kg", active.consumedKg),
                    style = MaterialTheme.typography.titleMedium,
                    color = barColor,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (intervals.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = SurfaceSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Not enough consumption deltas recorded in this period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    modifier = Modifier.padding(14.dp),
                )
            }
            return@Column
        }

        intervals.getOrNull(selectedIndex)?.let { active ->
            Text(
                text = "Interval ended: ${DateTimeUtils.formatDateTime(active.timestampIso)}",
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val maxVal = intervals.maxOf { it.consumedKg }.coerceAtLeast(0.01)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(intervals) {
                    detectTapGestures { offset ->
                        if (intervals.isNotEmpty() && size.width > 0) {
                            val idx = ((offset.x / size.width.toFloat()) * intervals.size)
                                .toInt()
                                .coerceIn(0, intervals.lastIndex)
                            selectedIndex = idx
                        }
                    }
                },
        ) {
            val slotWidth = size.width / intervals.size.toFloat()
            val barWidth = (slotWidth * 0.65f).coerceIn(4.dp.toPx(), 24.dp.toPx())

            intervals.forEachIndexed { idx, item ->
                val heightRatio = (item.consumedKg / maxVal).toFloat().coerceIn(0.05f, 1f)
                val barHeight = size.height * heightRatio
                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                val y = size.height - barHeight
                drawRoundRect(
                    color = if (idx == selectedIndex) barColor else barColor.copy(alpha = 0.55f),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
    }
}
