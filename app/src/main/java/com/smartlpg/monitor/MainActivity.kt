package com.smartlpg.monitor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.smartlpg.monitor.notifications.NotificationHelper
import com.smartlpg.monitor.notifications.SmartLpgMessagingService
import com.smartlpg.monitor.ui.navigation.SmartLpgRoot
import com.smartlpg.monitor.ui.theme.SmartLPGMonitorTheme

class MainActivity : ComponentActivity() {

    private var navDestination by mutableStateOf<String?>(null)

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        val app = application as? SmartLpgApplication ?: return@registerForActivityResult
        SmartLpgMessagingService.syncCurrentFcmToken(app)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navDestination = intent?.getStringExtra(NotificationHelper.EXTRA_NAV_DESTINATION)
        ensureNotificationPermission()

        val app = application as SmartLpgApplication
        setContent {
            SmartLPGMonitorTheme {
                SmartLpgRoot(
                    container = app.container,
                    initialDestination = navDestination,
                    onAuthenticated = {
                        SmartLpgMessagingService.syncCurrentFcmToken(app)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        navDestination = intent.getStringExtra(NotificationHelper.EXTRA_NAV_DESTINATION)
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
