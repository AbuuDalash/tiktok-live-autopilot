package com.saudilive.autopilot.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class ArabicTtsManager(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    @Volatile
    var isReady: Boolean = false
        private set

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val saudiLocale = Locale("ar", "SA")
            val result = engine.setLanguage(saudiLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale("ar"))
            }
            isReady = true
        }
    }

    fun configure(speechRate: Float, voiceName: String) {
        val engine = tts ?: return
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        if (voiceName.isNotBlank()) {
            engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
        }
    }

    fun speak(text: String) {
        if (!isReady || text.isBlank()) return
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "saudi_host_${System.currentTimeMillis()}")
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        isReady = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
