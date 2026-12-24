package com.saudilive.autopilot.ai

import com.google.gson.Gson
import com.saudilive.autopilot.data.AppPreferences

data class HostAction(
    val type: String = "none",
    val targetText: String? = null
)

data class HostTurn(
    val commentaryAr: String,
    val action: HostAction = HostAction()
)

private data class RawHostTurn(
    val commentary_ar: String? = null,
    val action_type: String? = null,
    val target_text: String? = null
)

class VlmHostAgent(private val prefs: AppPreferences) {
    private val gson = Gson()

    private val fallbackLines = listOf(
        "شوفوا معي هالميزة الرهيبة في التطبيق، اضغطوا لايك وشاركوا البث مع أصحابكم!",
        "اللي يجرب التطبيق يكتب لنا رأيه بالتعليقات، وشكراً لكل من يدعم البث بالهدايا والمتابعة!",
        "خلونا نستعرض الخطوة الجاية خطوة بخطوة عشان الكل يستفيد، كبسوا الشاشة يا حلوين!",
        "أي تطبيق ودكم نشرحه بعد هذا؟ اكتبوا اسمه بالتعليقات ولا تنسون المتابعة!"
    )

    suspend fun nextTurn(uiSummary: String, screenshotBase64: String?): HostTurn {
        val llm = LlmClient(prefs.llmBaseUrl, prefs.llmApiKey, prefs.llmModel)
        val systemPrompt = """
            You are a lively Saudi Arabic TikTok Live host demonstrating an Android app on screen.
            Explain what is currently visible in natural Saudi Arabic (1-2 short sentences), include a warm engagement prompt (likes, follows, or gifts), and optionally suggest ONE simple UI action.
            Respond ONLY with valid JSON:
            {"commentary_ar":"...","action_type":"tap|scroll|back|none","target_text":"visible button text if tap"}
        """.trimIndent()

        val userPrompt = "Current screen UI elements:\n$uiSummary"
        val raw = llm.chatCompletion(systemPrompt, userPrompt, screenshotBase64)
        val parsed = raw?.let { extractJson(it) }?.let {
            runCatching { gson.fromJson(it, RawHostTurn::class.java) }.getOrNull()
        }

        val commentary = parsed?.commentary_ar?.takeIf { it.isNotBlank() } ?: fallbackLines.random()
        val actionType = parsed?.action_type?.lowercase()?.takeIf { it in setOf("tap", "scroll", "back", "none") } ?: "none"

        return HostTurn(
            commentaryAr = commentary,
            action = HostAction(type = actionType, targetText = parsed?.target_text)
        )
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
