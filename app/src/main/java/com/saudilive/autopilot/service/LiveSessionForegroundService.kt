package com.saudilive.autopilot.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.saudilive.autopilot.accessibility.AutopilotAccessibilityService
import com.saudilive.autopilot.ai.ContentStrategist
import com.saudilive.autopilot.ai.VlmHostAgent
import com.saudilive.autopilot.audio.ArabicTtsManager
import com.saudilive.autopilot.data.ActivityLogEntity
import com.saudilive.autopilot.data.AppDatabase
import com.saudilive.autopilot.data.AppPreferences
import com.saudilive.autopilot.data.ContentMode
import com.saudilive.autopilot.ui.LiveStageActivity
import com.saudilive.autopilot.ui.TrendingClipsActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

data class SessionRuntimeState(
    val isRunning: Boolean = false,
    val statusText: String = "Idle",
    val activeTitle: String = "",
    val activeMode: String = ""
)

class LiveSessionForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.saudilive.autopilot.ACTION_START"
        const val ACTION_STOP = "com.saudilive.autopilot.ACTION_STOP"
        private const val NOTIFICATION_ID = 9001

        private val _state = MutableStateFlow(SessionRuntimeState())
        val state: StateFlow<SessionRuntimeState> = _state

        fun start(context: Context) {
            val intent = Intent(context, LiveSessionForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LiveSessionForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sessionJob: Job? = null
    @Volatile
    private var liveFlowStarted = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var ttsManager: ArabicTtsManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AlertNotifier.ensureChannels(this)
        when (intent?.action) {
            ACTION_STOP -> {
                scope.launch { stopSession("Stopped by user") }
            }
            else -> {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildNotification("Starting Live session..."),
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else {
                        0
                    }
                )
                if (sessionJob?.isActive != true) {
                    sessionJob = scope.launch { runSessionSafely() }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runSessionSafely() {
        try {
            runSession()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message ?: e.javaClass.simpleName
            log(AppDatabase.getInstance(this), "ERROR", "Session failed: $reason")
            AlertNotifier.sendAlert(this, "Autopilot Stopped", reason)
            if (liveFlowStarted) stopSession("Error: $reason") else finishService("Error: $reason")
        }
    }

    private suspend fun runSession() {
        liveFlowStarted = false
        val prefs = AppPreferences(this)
        val db = AppDatabase.getInstance(this)
        val a11y = AutopilotAccessibilityService.instance

        if (a11y == null) {
            log(db, "ERROR", "AccessibilityService is not enabled. Aborting.")
            AlertNotifier.sendAlert(this, "Autopilot Stopped", "Enable AccessibilityService before starting.")
            finishService("AccessibilityService not enabled")
            return
        }

        acquireWakeLock()
        ttsManager = ArabicTtsManager(this).apply {
            configure(prefs.ttsSpeechRate, prefs.ttsVoiceName)
        }

        _state.value = SessionRuntimeState(isRunning = true, statusText = "Planning content...")
        log(db, "INFO", "Generating Saudi Arabic Live strategy & title...")

        val strategist = ContentStrategist(prefs, db.titleHistoryDao())
        val plan = strategist.createPlan()
        var effectiveMode = plan.chosenMode

        _state.value = SessionRuntimeState(
            isRunning = true,
            statusText = "Preparing ${effectiveMode.labelEn}",
            activeTitle = plan.title,
            activeMode = effectiveMode.labelEn
        )
        log(db, "INFO", "Title: ${plan.title} | Mode: ${effectiveMode.name}")

        if (effectiveMode == ContentMode.APP_TUTORIALS && !plan.playStoreSearchQuery.isNullOrBlank()) {
            val installResult = a11y.installAppFromPlayStore(
                query = plan.playStoreSearchQuery,
                freeOnly = prefs.freePlayStoreOnly,
                onLog = { msg -> scope.launch { log(db, "INFO", msg) } }
            )
            if (installResult.isFailure) {
                val reason = installResult.exceptionOrNull()?.message ?: "Install failed"
                log(db, "WARN", "App install fallback to Live Stage: $reason")
                AlertNotifier.sendAlert(this, "App Install Fallback", reason)
                effectiveMode = ContentMode.LIVE_STAGE
            }
        }

        liveFlowStarted = true
        val tiktokResult = a11y.startTikTokLiveFlow(
            title = plan.title,
            onLog = { msg -> scope.launch { log(db, "INFO", msg) } }
        )

        if (tiktokResult.isFailure) {
            val reason = tiktokResult.exceptionOrNull()?.message ?: "TikTok flow failed"
            log(db, "ERROR", "Aborted TikTok Live flow: $reason")
            AlertNotifier.sendAlert(this, "TikTok Live Aborted", reason)
            finishService("Aborted: $reason")
            return
        }

        val variance = prefs.endVarianceMinutes
        val delta = if (variance > 0) Random.nextInt(-variance, variance + 1) else 0
        val totalMinutes = (prefs.streamDurationMinutes + delta).coerceAtLeast(10)
        val endTimeMs = System.currentTimeMillis() + totalMinutes * 60_000L

        _state.value = SessionRuntimeState(
            isRunning = true,
            statusText = "LIVE ($totalMinutes min target)",
            activeTitle = plan.title,
            activeMode = effectiveMode.labelEn
        )
        log(db, "INFO", "Broadcast active. Target duration: $totalMinutes min.")

        when (effectiveMode) {
            ContentMode.TRENDING_CLIPS -> launchTrendingClips(plan.title)
            ContentMode.LIVE_STAGE -> {
                ttsManager?.speak(plan.hostOpeningLine)
                launchLiveStage(plan.title)
            }
            else -> ttsManager?.speak(plan.hostOpeningLine)
        }

        val hostAgent = VlmHostAgent(prefs)
        while (scope.isActive && System.currentTimeMillis() < endTimeMs) {
            val health = DeviceHealthMonitor.read(this)
            val healthAlert = health.safetyAlertReason()
            if (healthAlert != null) {
                log(db, "ERROR", "Stopping stream for safety: $healthAlert")
                AlertNotifier.sendAlert(this, "Thermal/Battery Safety Stop", healthAlert)
                break
            }

            val safetyReason = a11y.detectSafetyStopReason(a11y.loadConfig())
            if (safetyReason != null) {
                log(db, "ERROR", safetyReason)
                AlertNotifier.sendAlert(this, "Safety Boundary Triggered", safetyReason)
                break
            }

            if (effectiveMode == ContentMode.APP_TUTORIALS) {
                val uiSummary = a11y.summarizeCurrentUi()
                val turn = hostAgent.nextTurn(uiSummary, screenshotBase64 = null)
                log(db, "INFO", "Host: ${turn.commentaryAr}")
                ttsManager?.speak(turn.commentaryAr)
                if (turn.action.type != "none") {
                    a11y.humanDelay(1200, 2400)
                    a11y.performDemoAction(turn.action.type, turn.action.targetText)
                }
            }

            delay(Random.nextLong(18_000L, 28_000L))
        }

        stopSession("Scheduled duration or safety stop reached")
    }

    private suspend fun stopSession(reason: String) {
        val db = AppDatabase.getInstance(this)
        log(db, "INFO", "Stopping Live session: $reason")
        val job = sessionJob
        if (job != null && job != currentCoroutineContext()[Job]) job.cancel()
        ttsManager?.stop()
        AutopilotAccessibilityService.instance?.stopTikTokLiveFlow { msg ->
            scope.launch { log(db, "INFO", msg) }
        }
        finishService("Idle ($reason)")
    }

    private fun finishService(status: String) {
        releaseWakeLock()
        ttsManager?.shutdown()
        ttsManager = null
        _state.value = SessionRuntimeState(isRunning = false, statusText = status)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun launchLiveStage(title: String) {
        val intent = Intent(this, LiveStageActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(LiveStageActivity.EXTRA_TITLE, title)
        }
        startActivity(intent)
    }

    private fun launchTrendingClips(title: String) {
        val intent = Intent(this, TrendingClipsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(TrendingClipsActivity.EXTRA_TITLE, title)
        }
        startActivity(intent)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SaudiLiveAutopilot::LiveSession").apply {
            acquire(8 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, AlertNotifier.CHANNEL_SESSION)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Saudi Live Autopilot")
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    private suspend fun log(db: AppDatabase, level: String, message: String) {
        db.activityLogDao().insert(ActivityLogEntity(level = level, message = message))
        db.activityLogDao().trimOldLogs()
    }

    override fun onDestroy() {
        releaseWakeLock()
        ttsManager?.shutdown()
        scope.cancel()
        super.onDestroy()
    }
}
