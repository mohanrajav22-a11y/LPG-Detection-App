package com.smartlpg.monitor.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.smartlpg.monitor.core.di.AppContainer
import com.smartlpg.monitor.data.model.UpdateCheckResult
import com.smartlpg.monitor.ui.components.AppUpdateDialog
import com.smartlpg.monitor.ui.components.LoadingStateView
import com.smartlpg.monitor.ui.screens.alerts.AlertsScreen
import com.smartlpg.monitor.ui.screens.alerts.AlertsViewModel
import com.smartlpg.monitor.ui.screens.auth.AuthViewModel
import com.smartlpg.monitor.ui.screens.auth.LoginScreen
import com.smartlpg.monitor.ui.screens.auth.RegisterScreen
import com.smartlpg.monitor.ui.screens.cylinder.CylinderSettingsScreen
import com.smartlpg.monitor.ui.screens.cylinder.CylinderSettingsViewModel
import com.smartlpg.monitor.ui.screens.history.HistoryScreen
import com.smartlpg.monitor.ui.screens.history.HistoryViewModel
import com.smartlpg.monitor.ui.screens.home.HomeScreen
import com.smartlpg.monitor.ui.screens.home.HomeViewModel
import com.smartlpg.monitor.ui.screens.settings.SettingsScreen
import com.smartlpg.monitor.ui.screens.settings.SettingsViewModel
import com.smartlpg.monitor.ui.screens.support.CustomerSupportScreen
import com.smartlpg.monitor.ui.screens.support.CustomerSupportViewModel
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.SurfaceWhite
import com.smartlpg.monitor.ui.theme.TealAccent
import com.smartlpg.monitor.ui.theme.TealLight
import io.github.jan.supabase.gotrue.SessionStatus

@Composable
fun SmartLpgRoot(
    container: AppContainer,
    initialDestination: String?,
    onAuthenticated: () -> Unit,
) {
    val sessionStatus by container.authRepository.sessionStatus.collectAsStateWithLifecycle()
    var updateCheckResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var dismissedOptionalUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        container.appUpdateRepository.checkForAndroidUpdate()
            .onSuccess { result ->
                updateCheckResult = result
            }
    }

    when (sessionStatus) {
        is SessionStatus.LoadingFromStorage -> {
            LoadingStateView("Restoring session...")
        }
        is SessionStatus.Authenticated -> {
            LaunchedEffect(Unit) {
                onAuthenticated()
            }
            AuthenticatedMainScaffold(
                container = container,
                initialDestination = initialDestination,
            )
        }
        else -> {
            AuthNavHost(container = container)
        }
    }

    when (val update = updateCheckResult) {
        is UpdateCheckResult.MandatoryUpdate -> {
            AppUpdateDialog(
                release = update.release,
                isMandatory = true,
                onDismiss = {},
            )
        }
        is UpdateCheckResult.OptionalUpdate -> {
            if (!dismissedOptionalUpdate) {
                AppUpdateDialog(
                    release = update.release,
                    isMandatory = false,
                    onDismiss = { dismissedOptionalUpdate = true },
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun AuthNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(container.authRepository),
    )

    NavHost(
        navController = navController,
        startDestination = Screen.Login.route,
    ) {
        composable(Screen.Login.route) {
            LoginScreen(
                viewModel = authViewModel,
                onNavigateToRegister = { navController.navigate(Screen.Register.route) },
            )
        }
        composable(Screen.Register.route) {
            RegisterScreen(
                viewModel = authViewModel,
                onNavigateBackToLogin = { navController.popBackStack() },
            )
        }
    }
}

@Composable
private fun AuthenticatedMainScaffold(
    container: AppContainer,
    initialDestination: String?,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(initialDestination) {
        if (initialDestination == "alerts") {
            navController.navigate(Screen.Alerts.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val showBottomBar = currentRoute in BOTTOM_NAV_ITEMS.map { it.screen.route }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = SurfaceWhite) {
                    BOTTOM_NAV_ITEMS.forEach { item ->
                        val selected = currentRoute == item.screen.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                )
                            },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TealAccent,
                                selectedTextColor = NavyPrimary,
                                indicatorColor = TealLight,
                                unselectedIconColor = SlateMuted,
                                unselectedTextColor = SlateMuted,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Screen.Home.route) {
                val vm: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(
                        authRepository = container.authRepository,
                        deviceRepository = container.deviceRepository,
                        sensorRepository = container.sensorRepository,
                        alertRepository = container.alertRepository,
                        preferences = container.userPreferences,
                        networkMonitor = container.networkMonitor,
                    ),
                )
                HomeScreen(
                    viewModel = vm,
                    onNavigateToAlerts = {
                        navController.navigate(Screen.Alerts.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToCylinderSettings = {
                        navController.navigate(Screen.CylinderSettings.route)
                    },
                )
            }

            composable(Screen.History.route) {
                val vm: HistoryViewModel = viewModel(
                    factory = HistoryViewModel.Factory(
                        deviceRepository = container.deviceRepository,
                        sensorRepository = container.sensorRepository,
                        alertRepository = container.alertRepository,
                        preferences = container.userPreferences,
                    ),
                )
                HistoryScreen(viewModel = vm)
            }

            composable(Screen.Alerts.route) {
                val vm: AlertsViewModel = viewModel(
                    factory = AlertsViewModel.Factory(
                        alertRepository = container.alertRepository,
                        deviceRepository = container.deviceRepository,
                        sensorRepository = container.sensorRepository,
                    ),
                )
                AlertsScreen(viewModel = vm)
            }

            composable(Screen.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        authRepository = container.authRepository,
                        deviceRepository = container.deviceRepository,
                        alertRepository = container.alertRepository,
                        appUpdateRepository = container.appUpdateRepository,
                        preferences = container.userPreferences,
                    ),
                )
                SettingsScreen(
                    viewModel = vm,
                    onNavigateToCylinderSettings = {
                        navController.navigate(Screen.CylinderSettings.route)
                    },
                    onNavigateToCustomerSupport = {
                        navController.navigate(Screen.CustomerSupport.route)
                    },
                )
            }

            composable(Screen.CylinderSettings.route) {
                val vm: CylinderSettingsViewModel = viewModel(
                    factory = CylinderSettingsViewModel.Factory(
                        deviceRepository = container.deviceRepository,
                        sensorRepository = container.sensorRepository,
                        preferences = container.userPreferences,
                    ),
                )
                CylinderSettingsScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable(Screen.CustomerSupport.route) {
                val vm: CustomerSupportViewModel = viewModel(
                    factory = CustomerSupportViewModel.Factory(
                        authRepository = container.authRepository,
                        deviceRepository = container.deviceRepository,
                        supportRepository = container.supportRepository,
                        preferences = container.userPreferences,
                    ),
                )
                CustomerSupportScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
