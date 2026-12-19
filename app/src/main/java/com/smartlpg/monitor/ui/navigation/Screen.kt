package com.smartlpg.monitor.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    data object Login : Screen("login")
    data object Register : Screen("register")
    data object Home : Screen("home")
    data object History : Screen("history")
    data object Alerts : Screen("alerts")
    data object Settings : Screen("settings")
    data object CylinderSettings : Screen("cylinder_settings")
    data object CustomerSupport : Screen("customer_support")
}

data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val icon: ImageVector,
)

val BOTTOM_NAV_ITEMS = listOf(
    BottomNavItem(Screen.Home, "Home", Icons.Outlined.Home),
    BottomNavItem(Screen.History, "History", Icons.Outlined.History),
    BottomNavItem(Screen.Alerts, "Alerts", Icons.Outlined.Notifications),
    BottomNavItem(Screen.Settings, "Settings", Icons.Outlined.Settings),
)
