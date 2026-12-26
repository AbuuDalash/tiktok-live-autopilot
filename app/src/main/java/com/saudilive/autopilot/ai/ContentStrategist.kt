package com.saudilive.autopilot.ai

import com.google.gson.Gson
import com.saudilive.autopilot.data.AppPreferences
import com.saudilive.autopilot.data.ContentMode
import com.saudilive.autopilot.data.TitleHistoryDao
import com.saudilive.autopilot.data.TitleHistoryEntity

data class StreamPlan(
    val title: String,
    val chosenMode: ContentMode,
    val playStoreSearchQuery: String? = null,
    val hostOpeningLine: String
)

private data class AiStrategyResponse(
    val title: String? = null,
    val mode: String? = null,
    val app_query: String? = null,
    val opening_line: String? = null
)

class ContentStrategist(
    private val prefs: AppPreferences,
    private val titleHistoryDao: TitleHistoryDao
) {
    private val gson = Gson()

    private val offlineSaudiTitles = listOf(
        "أقوى مقاطع الترند العالمي مترجمة للعربي HD — حياكم",
        "مقاطع أجنبية ترند اليوم مع ترجمة وتعليق سعودي مباشر",
        "تقييم مقاطع الترند العالمي — اكتب رأيك بالتعليقات!",
        "سهرة مقاطع عالمية مترجمة — كبّس الشاشة والهدايا مفتوحة",
        "أغرب لقطات الترند العالمي اليوم مترجمة بالعربي",
        "مقاطع ترند بدون توقف بجودة عالية — مين يقيّم ١٠/١٠؟",
        "تحدي الثقافة السعودية السريع — شاركنا بالتعليقات",
        "بث تفاعلي مباشر: تصويت الجمهور وتحدي النقاط"
    )

    suspend fun createPlan(): StreamPlan {
        val recentTitles = titleHistoryDao.getRecentTitles(15)
        val requestedMode = prefs.contentMode
        val canInstall = prefs.allowAutonomousAppInstall

        val llm = LlmClient(prefs.llmBaseUrl, prefs.llmApiKey, prefs.llmModel)
        val systemPrompt = """
            You are a Saudi Arabic TikTok Live content strategist focused on maximizing viewer engagement, watch time, follows, likes, and gifts.
            Respond ONLY with valid JSON:
            {"title":"...","mode":"TRENDING_CLIPS or APP_TUTORIALS or LIVE_STAGE","app_query":"optional free Play Store app name","opening_line":"short Saudi Arabic greeting"}
            Rules:
            - Title must be natural Saudi Arabic, engaging, <= 32 characters, and NOT in the recent titles list.
            - If mode is APP_TUTORIALS, pick a popular free utility/AI/productivity app on Google Play.
        """.trimIndent()

        val userPrompt = """
            Requested mode: ${requestedMode.name}
            Autonomous app install allowed: $canInstall
            Recent titles to avoid: ${recentTitles.joinToString(" | ")}
        """.trimIndent()

        val raw = llm.chatCompletion(systemPrompt, userPrompt)
        val parsed = raw?.let { extractJson(it) }?.let {
            runCatching { gson.fromJson(it, AiStrategyResponse::class.java) }.getOrNull()
        }

        val resolvedMode = when (requestedMode) {
            ContentMode.TRENDING_CLIPS -> ContentMode.TRENDING_CLIPS
            ContentMode.LIVE_STAGE -> ContentMode.LIVE_STAGE
            ContentMode.APP_TUTORIALS -> if (canInstall) ContentMode.APP_TUTORIALS else ContentMode.TRENDING_CLIPS
            ContentMode.AUTO -> {
                when {
                    canInstall && parsed?.mode?.equals("APP_TUTORIALS", ignoreCase = true) == true -> ContentMode.APP_TUTORIALS
                    parsed?.mode?.equals("LIVE_STAGE", ignoreCase = true) == true -> ContentMode.LIVE_STAGE
                    else -> ContentMode.TRENDING_CLIPS
                }
            }
        }

        val candidateTitle = parsed?.title?.trim()?.take(40).orEmpty()
        val finalTitle = if (candidateTitle.isNotBlank() && candidateTitle !in recentTitles) {
            candidateTitle
        } else {
            pickOfflineTitle(recentTitles)
        }

        titleHistoryDao.insert(TitleHistoryEntity(title = finalTitle))

        return StreamPlan(
            title = finalTitle,
            chosenMode = resolvedMode,
            playStoreSearchQuery = if (resolvedMode == ContentMode.APP_TUTORIALS) {
                parsed?.app_query?.takeIf { it.isNotBlank() } ?: "CapCut"
            } else null,
            hostOpeningLine = parsed?.opening_line?.takeIf { it.isNotBlank() }
                ?: "يا هلا والله بحبايبنا في البث، لا تنسون اللايك والمتابعة وخلونا نبدأ!"
        )
    }

    private fun pickOfflineTitle(recentTitles: List<String>): String {
        val last = recentTitles.firstOrNull()
        val fresh = offlineSaudiTitles.filter { it !in recentTitles }
        if (fresh.isNotEmpty()) return fresh.random()
        return offlineSaudiTitles.filter { it != last }.randomOrNull() ?: offlineSaudiTitles.first()
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
