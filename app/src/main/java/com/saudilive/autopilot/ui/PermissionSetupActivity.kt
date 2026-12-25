package com.saudilive.autopilot.ui

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.saudilive.autopilot.R
import com.saudilive.autopilot.accessibility.AutopilotAccessibilityService
import com.saudilive.autopilot.data.AppPreferences

class PermissionSetupActivity : ComponentActivity() {

    private val refreshTick = mutableIntStateOf(0)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshTick.intValue++
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PermissionSetupScreen(
                    refreshTick = refreshTick.intValue,
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onFinish = {
                        AppPreferences(this).permissionSetupCompleted = true
                        finish()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick.intValue++
    }
}

private data class PermissionStates(
    val accessibilityGranted: Boolean,
    val overlayGranted: Boolean,
    val overlayAvailable: Boolean,
    val batteryGranted: Boolean,
    val notificationGranted: Boolean,
    val installGranted: Boolean
) {
    val overlayRequirementMet: Boolean
        get() = !overlayAvailable || overlayGranted

    val requiredGranted: Boolean
        get() = accessibilityGranted && overlayRequirementMet && batteryGranted && notificationGranted
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionSetupScreen(
    refreshTick: Int,
    onRequestNotifications: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }
    var autoApproveScreenCapture by remember { mutableStateOf(prefs.autoApproveScreenCapture) }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    val states = remember(refreshTick) {
        PermissionStates(
            accessibilityGranted = AutopilotAccessibilityService.isRunning(),
            overlayGranted = Settings.canDrawOverlays(context),
            overlayAvailable = isSystemAlertWindowAvailable(context),
            batteryGranted = powerManager.isIgnoringBatteryOptimizations(context.packageName),
            notificationGranted = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            installGranted = context.packageManager.canRequestPackageInstalls()
        )
    }

    val requestNotificationsOnce = {
        if (!prefs.notificationPermissionRequested) {
            prefs.notificationPermissionRequested = true
            onRequestNotifications()
        } else {
            openNotificationSettings(context)
        }
    }

    val openNextPermission = {
        when {
            !states.accessibilityGranted -> openAccessibilitySettings(context)
            !states.overlayRequirementMet -> openOverlaySettings(context)
            !states.batteryGranted -> openBatterySettings(context)
            !states.notificationGranted -> requestNotificationsOnce()
            else -> onFinish()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.permission_setup_title)) })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.permission_setup_intro),
                style = MaterialTheme.typography.bodyMedium
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.auto_screen_capture_title),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.auto_screen_capture_body),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = autoApproveScreenCapture,
                        onCheckedChange = { enabled ->
                            autoApproveScreenCapture = enabled
                            prefs.autoApproveScreenCapture = enabled
                        }
                    )
                }
            }

            if (!states.accessibilityGranted) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.restricted_settings_title),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            stringResource(R.string.restricted_settings_body),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(onClick = { openAppDetailsSettings(context) }) {
                            Text(stringResource(R.string.open_app_info))
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionStatusRow(
                        title = stringResource(R.string.permission_accessibility),
                        description = stringResource(R.string.permission_accessibility_description),
                        granted = states.accessibilityGranted,
                        optional = false,
                        actionText = stringResource(R.string.open_settings),
                        onAction = { openAccessibilitySettings(context) }
                    )
                    PermissionStatusRow(
                        title = stringResource(R.string.permission_overlay),
                        description = stringResource(
                            if (states.overlayAvailable) {
                                R.string.permission_overlay_description
                            } else {
                                R.string.permission_overlay_unavailable_description
                            }
                        ),
                        granted = states.overlayGranted,
                        optional = !states.overlayAvailable,
                        actionText = stringResource(R.string.open_settings),
                        showAction = states.overlayAvailable,
                        onAction = { openOverlaySettings(context) }
                    )
                    PermissionStatusRow(
                        title = stringResource(R.string.permission_battery),
                        description = stringResource(R.string.permission_battery_description),
                        granted = states.batteryGranted,
                        optional = false,
                        actionText = stringResource(R.string.open_settings),
                        onAction = { openBatterySettings(context) }
                    )
                    PermissionStatusRow(
                        title = stringResource(R.string.permission_notifications),
                        description = stringResource(R.string.permission_notifications_description),
                        granted = states.notificationGranted,
                        optional = false,
                        actionText = stringResource(R.string.grant),
                        onAction = { requestNotificationsOnce() }
                    )
                    PermissionStatusRow(
                        title = stringResource(R.string.permission_install_unknown_apps),
                        description = stringResource(R.string.permission_install_unknown_apps_description),
                        granted = states.installGranted,
                        optional = true,
                        actionText = stringResource(R.string.open_settings),
                        onAction = { openUnknownAppSourcesSettings(context) }
                    )
                }
            }

            Button(
                onClick = { openNextPermission() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (states.requiredGranted) R.string.finish_permission_setup else R.string.grant_next_permission
                    )
                )
            }

            if (!states.requiredGranted) {
                Text(
                    stringResource(R.string.permissions_incomplete),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            TextButton(
                onClick = onFinish,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(stringResource(R.string.hide_permission_setup))
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    description: String,
    granted: Boolean,
    optional: Boolean,
    actionText: String,
    showAction: Boolean = true,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall)
            Text(
                stringResource(
                    when {
                        granted -> R.string.permission_granted
                        optional -> R.string.permission_optional
                        else -> R.string.permission_required
                    }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) Color(0xFF1B5E20) else MaterialTheme.colorScheme.error
            )
        }
        if (!granted && showAction) {
            OutlinedButton(onClick = onAction) {
                Text(actionText)
            }
        }
    }
}

internal fun isSystemAlertWindowAvailable(context: Context): Boolean {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !activityManager.isLowRamDevice
}

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

private fun openOverlaySettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
    )
}

private fun openBatterySettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    )
}

private fun openNotificationSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    })
}

private fun openUnknownAppSourcesSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
    )
}

private fun openAppDetailsSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
}
