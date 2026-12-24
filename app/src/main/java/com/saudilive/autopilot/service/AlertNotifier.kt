package com.saudilive.autopilot.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.saudilive.autopilot.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object AlertNotifier {
    const val CHANNEL_SESSION = "live_session_channel"
    const val CHANNEL_ALERTS = "live_alerts_channel"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SESSION, "Live Session Status", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Autopilot Alerts", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    suspend fun sendAlert(context: Context, title: String, message: String) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)

        val prefs = AppPreferences(context)
        if (prefs.telegramBotToken.isNotBlank() && prefs.telegramChatId.isNotBlank()) {
            sendTelegram(prefs.telegramBotToken, prefs.telegramChatId, "[$title]\n$message")
        }
    }

    private suspend fun sendTelegram(token: String, chatId: String, text: String) = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("chat_id", chatId)
            .add("text", text)
            .build()
        val request = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(body)
            .build()
        runCatching { http.newCall(request).execute().close() }
    }
}
