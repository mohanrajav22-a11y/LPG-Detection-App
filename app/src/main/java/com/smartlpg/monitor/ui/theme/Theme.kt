package com.smartlpg.monitor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SmartLpgLightColorScheme = lightColorScheme(
    primary = TealAccent,
    onPrimary = Color.White,
    primaryContainer = TealLight,
    onPrimaryContainer = NavyPrimary,
    secondary = BlueAccent,
    onSecondary = Color.White,
    secondaryContainer = BlueLight,
    onSecondaryContainer = NavyPrimary,
    background = BackgroundLight,
    onBackground = NavyPrimary,
    surface = SurfaceWhite,
    onSurface = NavyPrimary,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = NavySecondary,
    outline = BorderLight,
    error = StatusCriticalRed,
    onError = Color.White,
    errorContainer = StatusCriticalBg,
    onErrorContainer = StatusCriticalRed,
)

@Composable
fun SmartLPGMonitorTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SmartLpgLightColorScheme,
        typography = SmartLpgTypography,
        content = content,
    )
}
