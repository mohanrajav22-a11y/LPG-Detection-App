package com.smartlpg.monitor.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartlpg.monitor.data.model.AppRelease
import com.smartlpg.monitor.ui.theme.NavyPrimary
import com.smartlpg.monitor.ui.theme.SlateMuted
import com.smartlpg.monitor.ui.theme.StatusCriticalRed
import com.smartlpg.monitor.ui.theme.TealAccent

@Composable
fun AppUpdateDialog(
    release: AppRelease,
    isMandatory: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = {
            if (!isMandatory) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = if (isMandatory) StatusCriticalRed else TealAccent,
            )
        },
        title = {
            Text(
                text = if (isMandatory) {
                    "Update Required (v${release.latestVersionName})"
                } else {
                    "Update Available (v${release.latestVersionName})"
                },
                color = NavyPrimary,
            )
        },
        text = {
            Column {
                Text(
                    text = if (isMandatory) {
                        "A mandatory update is required to continue using Smart LPG Monitor safely."
                    } else {
                        "A newer version of Smart LPG Monitor is ready to download."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NavyPrimary,
                )
                if (release.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "What's new:",
                        style = MaterialTheme.typography.labelLarge,
                        color = NavyPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl))
                    runCatching { context.startActivity(intent) }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMandatory) StatusCriticalRed else TealAccent,
                ),
            ) {
                Text("Download Update")
            }
        },
        dismissButton = {
            if (!isMandatory) {
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        },
    )
}
