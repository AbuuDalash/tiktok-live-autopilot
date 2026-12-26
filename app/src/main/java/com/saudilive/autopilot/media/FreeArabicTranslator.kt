package com.saudilive.autopilot.media

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SubtitleCue(
    val startFraction: Float,
    val endFraction: Float,
    val textAr: String
)

data class TranslatedClipContent(
    val titleAr: String,
    val subtitles: List<SubtitleCue>,
    val narrationAr: String
)

class FreeArabicTranslator {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val giftHooks = listOf(
        "وش رايكم في هاللقطة؟ كبّسوا الشاشة وادعموا البث بالوردة والهدايا!",
        "توقعتوا يصير كذا؟ اكتبوا رأيكم بالتعليقات واللي يدعم البث نثبّت اسمه!",
        "مقطع عالمي ترند اليوم! لا تنسون اللايك والمتابعة والدعم عشان نكمل أقوى!",
        "عطونا تقييمكم من ١٠ بالتعليقات وكبّسوا الشاشة عشان نفتح التحدي الجاي!"
    )

    suspend fun translateToArabic(englishText: String): String = withContext(Dispatchers.IO) {
        val cleaned = englishText.trim().replace(Regex("\\s+"), " ").take(450)
        if (cleaned.isBlank()) return@withContext ""
        if (containsMostlyArabic(cleaned)) return@withContext cleaned

        translateViaGooglePublic(cleaned)?.takeIf { it.isNotBlank() }
            ?: translateViaMyMemory(cleaned)?.takeIf { it.isNotBlank() }
            ?: cleaned
    }

    suspend fun buildTranslatedClip(
        englishTitle: String,
        englishComments: List<String>
    ): TranslatedClipContent {
        val titleAr = translateToArabic(englishTitle).ifBlank { "مقطع عالمي ترند اليوم" }

        val translatedComments = englishComments
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.length in 12..220 && !it.startsWith("http", ignoreCase = true) }
            .take(2)
            .mapNotNull { comment ->
                val ar = translateToArabic(comment)
                ar.takeIf { it.isNotBlank() && it != comment }
            }

        val hook = giftHooks.random()
        val cues = mutableListOf<SubtitleCue>()

        if (translatedComments.size >= 2) {
            cues.add(SubtitleCue(0.00f, 0.28f, titleAr))
            cues.add(SubtitleCue(0.28f, 0.56f, "تعليق الجمهور: ${translatedComments[0]}"))
            cues.add(SubtitleCue(0.56f, 0.82f, "وأيضاً: ${translatedComments[1]}"))
            cues.add(SubtitleCue(0.82f, 1.00f, hook))
        } else if (translatedComments.size == 1) {
            cues.add(SubtitleCue(0.00f, 0.36f, titleAr))
            cues.add(SubtitleCue(0.36f, 0.74f, "تعليق الجمهور: ${translatedComments[0]}"))
            cues.add(SubtitleCue(0.74f, 1.00f, hook))
        } else {
            val splitParts = splitIntoReadableChunks(titleAr)
            if (splitParts.size >= 2) {
                cues.add(SubtitleCue(0.00f, 0.38f, splitParts[0]))
                cues.add(SubtitleCue(0.38f, 0.74f, splitParts[1]))
                cues.add(SubtitleCue(0.74f, 1.00f, hook))
            } else {
                cues.add(SubtitleCue(0.00f, 0.65f, titleAr))
                cues.add(SubtitleCue(0.65f, 1.00f, hook))
            }
        }

        val narrationBuilder = StringBuilder()
        narrationBuilder.append("شوفوا معي هالمقطع الترند: ").append(titleAr).append(". ")
        if (translatedComments.isNotEmpty()) {
            narrationBuilder.append("الناس في التعليقات يقولون: ").append(translatedComments.first()).append(". ")
        }
        narrationBuilder.append(hook)

        return TranslatedClipContent(
            titleAr = titleAr,
            subtitles = cues,
            narrationAr = narrationBuilder.toString()
        )
    }

    private fun translateViaGooglePublic(text: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ar&dt=t&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = JsonParser.parseString(body).asJsonArray
                val sentences = root.get(0).asJsonArray
                val sb = StringBuilder()
                for (i in 0 until sentences.size()) {
                    val seg = sentences.get(i).asJsonArray
                    if (seg.size() > 0 && !seg.get(0).isJsonNull) {
                        sb.append(seg.get(0).asString)
                    }
                }
                sb.toString().trim()
            }
        }.getOrNull()
    }

    private fun translateViaMyMemory(text: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(text.take(300), "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=en|ar"
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val obj = JsonParser.parseString(body).asJsonObject
                obj.getAsJsonObject("responseData")?.get("translatedText")?.asString?.trim()
            }
        }.getOrNull()
    }

    private fun splitIntoReadableChunks(text: String): List<String> {
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.size < 8) return listOf(text)
        val mid = words.size / 2
        return listOf(
            words.subList(0, mid).joinToString(" "),
            words.subList(mid, words.size).joinToString(" ")
        )
    }

    private fun containsMostlyArabic(text: String): Boolean {
        val arabicCount = text.count { it in '\u0600'..'\u06FF' }
        val letters = text.count { it.isLetter() }
        return letters > 0 && arabicCount.toFloat() / letters > 0.5f
    }
}
