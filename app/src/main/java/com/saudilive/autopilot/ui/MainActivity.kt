package com.saudilive.autopilot.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.core.content.ContextCompat
import com.saudilive.autopilot.R
import com.saudilive.autopilot.accessibility.AutopilotAccessibilityService
import com.saudilive.autopilot.data.AppDatabase
import com.saudilive.autopilot.data.AppPreferences
import com.saudilive.autopilot.data.ContentMode
import com.saudilive.autopilot.service.DailyScheduler
import com.saudilive.autopilot.service.DeviceHealthMonitor
import com.saudilive.autopilot.service.LiveSessionForegroundService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val permissionRefreshTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AutopilotRootScreen(permissionRefreshTick.intValue)
            }
        }
        if (!AppPreferences(this).permissionSetupCompleted) {
            startActivity(Intent(this, PermissionSetupActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshTick.intValue++
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutopilotRootScreen(permissionRefreshTick: Int) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Dashboard", "Settings", "Logs")

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Saudi Live Autopilot") })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(label.take(1), fontWeight = FontWeight.Bold) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            when (selectedTab) {
                0 -> DashboardTab(permissionRefreshTick)
                1 -> SettingsTab()
                2 -> LogsTab()
            }
        }
    }
}

@Composable
private fun DashboardTab(permissionRefreshTick: Int) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }
    val runtime by LiveSessionForegroundService.state.collectAsState()
    var autoSchedule by remember { mutableStateOf(prefs.dailyAutoScheduleEnabled) }
    val health = remember(runtime) { DeviceHealthMonitor.read(context) }

    val a11yOk = remember(permissionRefreshTick) { AutopilotAccessibilityService.isRunning() }
    val overlayOk = remember(permissionRefreshTick) { Settings.canDrawOverlays(context) }
    val batteryOk = remember(permissionRefreshTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    val notifOk = remember(permissionRefreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val installOk = remember(permissionRefreshTick) { context.packageManager.canRequestPackageInstalls() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Live Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("State: ${runtime.statusText}")
                if (runtime.activeTitle.isNotBlank()) {
                    Text("Title: ${runtime.activeTitle}")
                }
                if (runtime.activeMode.isNotBlank()) {
                    Text("Mode: ${runtime.activeMode}")
                }
                Text(
                    "Battery: ${health.batteryPercent}% | Temp: ${String.format("%.1f", health.temperatureCelsius)}°C" +
                        if (health.isCharging) " (Charging)" else ""
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { LiveSessionForegroundService.start(context) },
                enabled = !runtime.isRunning,
                modifier = Modifier.weight(1f)
            ) {
                Text("Start Now")
            }
            Button(
                onClick = { LiveSessionForegroundService.stop(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                modifier = Modifier.weight(1f)
            ) {
                Text("Stop Live Now")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Auto-Schedule (Riyadh)", fontWeight = FontWeight.Bold)
                    Text(
                        "Peak window ${prefs.scheduleStartHour}:00–${prefs.scheduleEndHour}:00 AST (±25m)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = autoSchedule,
                    onCheckedChange = { enabled ->
                        autoSchedule = enabled
                        prefs.dailyAutoScheduleEnabled = enabled
                        if (enabled) DailyScheduler.scheduleNext(context) else DailyScheduler.cancel(context)
                    }
                )
            }
        }

        OutlinedButton(
            onClick = {
                context.startActivity(Intent(context, LiveStageActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Preview Built-In Live Stage (Arabic)")
        }

        OutlinedButton(
            onClick = {
                context.startActivity(Intent(context, PermissionSetupActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.open_permission_setup))
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Setup Checklist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                PermissionRow("AccessibilityService", a11yOk) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                PermissionRow("Display Over Other Apps", overlayOk) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("Battery Optimization Exemption", batteryOk) {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("Notifications", notifOk) {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }
                PermissionRow("Install Unknown Apps (Optional)", installOk) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${if (granted) "[OK]" else "[Required]"} $label",
            color = if (granted) Color(0xFF1B5E20) else Color(0xFFB71C1C),
            modifier = Modifier.weight(1f)
        )
        if (!granted) {
            OutlinedButton(onClick = onOpen) { Text("Grant") }
        }
    }
}

@Composable
private fun SettingsTab() {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }

    var apiKey by remember { mutableStateOf(prefs.llmApiKey) }
    var baseUrl by remember { mutableStateOf(prefs.llmBaseUrl) }
    var model by remember { mutableStateOf(prefs.llmModel) }
    var ttsRate by remember { mutableFloatStateOf(prefs.ttsSpeechRate) }
    var allowInstall by remember { mutableStateOf(prefs.allowAutonomousAppInstall) }
    var freeOnly by remember { mutableStateOf(prefs.freePlayStoreOnly) }
    var contentMode by remember { mutableStateOf(prefs.contentMode) }
    var durationMin by remember { mutableStateOf(prefs.streamDurationMinutes.toString()) }
    var varianceMin by remember { mutableStateOf(prefs.endVarianceMinutes.toString()) }
    var startHour by remember { mutableStateOf(prefs.scheduleStartHour.toString()) }
    var endHour by remember { mutableStateOf(prefs.scheduleEndHour.toString()) }
    var tgToken by remember { mutableStateOf(prefs.telegramBotToken) }
    var tgChatId by remember { mutableStateOf(prefs.telegramChatId) }
    var savedMsg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("LLM / VLM Configuration", fontWeight = FontWeight.Bold)
        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model (e.g. gpt-4o-mini)") }, modifier = Modifier.fillMaxWidth())

        Text("Arabic TTS Speech Rate: ${String.format("%.2f", ttsRate)}x", fontWeight = FontWeight.Bold)
        Slider(value = ttsRate, onValueChange = { ttsRate = it }, valueRange = 0.7f..1.4f)

        Text("Content Mode", fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContentMode.entries.forEach { mode ->
                val selected = contentMode == mode
                OutlinedButton(
                    onClick = { contentMode = mode },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (selected) "* ${mode.name}" else mode.name, maxLines = 1)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Allow Autonomous App Installation")
            Switch(checked = allowInstall, onCheckedChange = { allowInstall = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Free Play Store Apps Only")
            Switch(checked = freeOnly, onCheckedChange = { freeOnly = it })
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = durationMin, onValueChange = { durationMin = it }, label = { Text("Duration (min)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = varianceMin, onValueChange = { varianceMin = it }, label = { Text("Variance (±min)") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = startHour, onValueChange = { startHour = it }, label = { Text("Start Hour (AST)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = endHour, onValueChange = { endHour = it }, label = { Text("End Hour (AST)") }, modifier = Modifier.weight(1f))
        }

        Text("Telegram Alerts (Optional)", fontWeight = FontWeight.Bold)
        OutlinedTextField(value = tgToken, onValueChange = { tgToken = it }, label = { Text("Bot Token") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tgChatId, onValueChange = { tgChatId = it }, label = { Text("Chat ID") }, modifier = Modifier.fillMaxWidth())

        Button(
            onClick = {
                prefs.llmApiKey = apiKey
                prefs.llmBaseUrl = baseUrl
                prefs.llmModel = model
                prefs.ttsSpeechRate = ttsRate
                prefs.allowAutonomousAppInstall = allowInstall
                prefs.freePlayStoreOnly = freeOnly
                prefs.contentMode = contentMode
                prefs.streamDurationMinutes = durationMin.toIntOrNull() ?: 180
                prefs.endVarianceMinutes = varianceMin.toIntOrNull() ?: 20
                prefs.scheduleStartHour = startHour.toIntOrNull() ?: 21
                prefs.scheduleEndHour = endHour.toIntOrNull() ?: 2
                prefs.telegramBotToken = tgToken
                prefs.telegramChatId = tgChatId
                savedMsg = "Settings saved."
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Settings")
        }
        if (savedMsg.isNotBlank()) {
            Text(savedMsg, color = Color(0xFF1B5E20))
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun LogsTab() {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val logs by db.activityLogDao().observeRecentLogs(60).collectAsState(initial = emptyList())
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    if (logs.isEmpty()) {
        Text("No activity logs yet.")
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(logs) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "${fmt.format(Date(item.createdAtMs))} [${item.level}]",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(item.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
