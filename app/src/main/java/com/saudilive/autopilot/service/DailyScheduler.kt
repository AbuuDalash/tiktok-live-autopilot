package com.saudilive.autopilot.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.saudilive.autopilot.data.AppPreferences
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

object DailyScheduler {
    private const val REQUEST_CODE = 4401
    private val RIYADH_ZONE: ZoneId = ZoneId.of("Asia/Riyadh")

    fun scheduleNext(context: Context): Long {
        val prefs = AppPreferences(context)
        val now = ZonedDateTime.now(RIYADH_ZONE)
        val offsetMinutes = Random.nextInt(-25, 26)
        var target = now.withHour(prefs.scheduleStartHour).withMinute(0).withSecond(0).withNano(0)
            .plusMinutes(offsetMinutes.toLong())

        if (!target.isAfter(now.plusMinutes(1))) {
            target = target.plusDays(1)
        }

        val triggerAtMs = target.toInstant().toEpochMilli()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduleReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        prefs.nextScheduledEpochMs = triggerAtMs
        return triggerAtMs
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduleReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
        AppPreferences(context).nextScheduledEpochMs = 0L
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = AppPreferences(context)
        if (!prefs.dailyAutoScheduleEnabled) return
        val serviceIntent = Intent(context, LiveSessionForegroundService::class.java).apply {
            action = LiveSessionForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, serviceIntent)
        DailyScheduler.scheduleNext(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = AppPreferences(context)
            if (prefs.dailyAutoScheduleEnabled) {
                DailyScheduler.scheduleNext(context)
            }
        }
    }
}
