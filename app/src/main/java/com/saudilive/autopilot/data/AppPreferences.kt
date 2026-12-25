package com.saudilive.autopilot.data

import android.content.Context
import android.content.SharedPreferences

enum class ContentMode(val labelEn: String, val labelAr: String) {
    AUTO("Auto (AI Decides)", "تلقائي (يقرر الذكاء الاصطناعي)"),
    APP_TUTORIALS("App Tutorials", "شرح التطبيقات"),
    LIVE_STAGE("Live Stage (Trivia/Polls)", "مسرح البث (أسئلة وتحديات)")
}

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("saudi_live_autopilot_prefs", Context.MODE_PRIVATE)

    var llmApiKey: String
        get() = prefs.getString("llm_api_key", "") ?: ""
        set(value) = prefs.edit().putString("llm_api_key", value.trim()).apply()

    var llmBaseUrl: String
        get() = prefs.getString("llm_base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1"
        set(value) = prefs.edit().putString("llm_base_url", value.trim().trimEnd('/')).apply()

    var llmModel: String
        get() = prefs.getString("llm_model", "gpt-4o-mini") ?: "gpt-4o-mini"
        set(value) = prefs.edit().putString("llm_model", value.trim()).apply()

    var ttsSpeechRate: Float
        get() = prefs.getFloat("tts_speech_rate", 1.0f)
        set(value) = prefs.edit().putFloat("tts_speech_rate", value.coerceIn(0.6f, 1.5f)).apply()

    var ttsVoiceName: String
        get() = prefs.getString("tts_voice_name", "") ?: ""
        set(value) = prefs.edit().putString("tts_voice_name", value).apply()

    var allowAutonomousAppInstall: Boolean
        get() = prefs.getBoolean("allow_autonomous_app_install", true)
        set(value) = prefs.edit().putBoolean("allow_autonomous_app_install", value).apply()

    var freePlayStoreOnly: Boolean
        get() = prefs.getBoolean("free_play_store_only", true)
        set(value) = prefs.edit().putBoolean("free_play_store_only", value).apply()

    var contentMode: ContentMode
        get() {
            val raw = prefs.getString("content_mode", ContentMode.AUTO.name) ?: ContentMode.AUTO.name
            return runCatching { ContentMode.valueOf(raw) }.getOrDefault(ContentMode.AUTO)
        }
        set(value) = prefs.edit().putString("content_mode", value.name).apply()

    var streamDurationMinutes: Int
        get() = prefs.getInt("stream_duration_minutes", 180)
        set(value) = prefs.edit().putInt("stream_duration_minutes", value.coerceIn(15, 480)).apply()

    var endVarianceMinutes: Int
        get() = prefs.getInt("end_variance_minutes", 20)
        set(value) = prefs.edit().putInt("end_variance_minutes", value.coerceIn(0, 60)).apply()

    var scheduleStartHour: Int
        get() = prefs.getInt("schedule_start_hour", 21)
        set(value) = prefs.edit().putInt("schedule_start_hour", value.coerceIn(0, 23)).apply()

    var scheduleEndHour: Int
        get() = prefs.getInt("schedule_end_hour", 2)
        set(value) = prefs.edit().putInt("schedule_end_hour", value.coerceIn(0, 23)).apply()

    var dailyAutoScheduleEnabled: Boolean
        get() = prefs.getBoolean("daily_auto_schedule_enabled", false)
        set(value) = prefs.edit().putBoolean("daily_auto_schedule_enabled", value).apply()

    var permissionSetupCompleted: Boolean
        get() = prefs.getBoolean("permission_setup_completed", false)
        set(value) = prefs.edit().putBoolean("permission_setup_completed", value).apply()

    var notificationPermissionRequested: Boolean
        get() = prefs.getBoolean("notification_permission_requested", false)
        set(value) = prefs.edit().putBoolean("notification_permission_requested", value).apply()

    var autoApproveScreenCapture: Boolean
        get() = prefs.getBoolean("auto_approve_screen_capture", false)
        set(value) = prefs.edit().putBoolean("auto_approve_screen_capture", value).apply()

    var telegramBotToken: String
        get() = prefs.getString("telegram_bot_token", "") ?: ""
        set(value) = prefs.edit().putString("telegram_bot_token", value.trim()).apply()

    var telegramChatId: String
        get() = prefs.getString("telegram_chat_id", "") ?: ""
        set(value) = prefs.edit().putString("telegram_chat_id", value.trim()).apply()

    var nextScheduledEpochMs: Long
        get() = prefs.getLong("next_scheduled_epoch_ms", 0L)
        set(value) = prefs.edit().putLong("next_scheduled_epoch_ms", value).apply()
}
