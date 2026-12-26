package com.saudilive.autopilot.media

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class TrendingClip(
    val id: String,
    val sourceName: String,
    val englishTitle: String,
    val videoUrl: String,
    val fallbackMp4Url: String?,
    val durationSec: Int,
    val score: Int,
    val permalink: String?,
    val titleAr: String = "",
    val subtitles: List<SubtitleCue> = emptyList(),
    val narrationAr: String = ""
)

class TrendingClipRepository(
    private val translator: FreeArabicTranslator = FreeArabicTranslator()
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val subreddits = listOf(
        "nextfuckinglevel",
        "BeAmazed",
        "Unexpected",
        "damnthatsinteresting",
        "interestingasfuck",
        "MadeMeSmile",
        "SweatyPalms"
    )

    private val seenIds = LinkedHashSet<String>()
    private val queue = ArrayDeque<TrendingClip>()
    private var subredditCursor = 0

    suspend fun nextTranslatedClip(): TrendingClip = withContext(Dispatchers.IO) {
        if (queue.isEmpty()) {
            refillQueue()
        }
        val raw = queue.removeFirstOrNull() ?: pickFallbackClip()
        seenIds.add(raw.id)
        if (seenIds.size > 150) {
            seenIds.iterator().let { it.next(); it.remove() }
        }

        val comments = raw.permalink?.let { fetchTopComments(it) }.orEmpty()
        val translated = translator.buildTranslatedClip(raw.englishTitle, comments)
        raw.copy(
            titleAr = translated.titleAr,
            subtitles = translated.subtitles,
            narrationAr = translated.narrationAr
        )
    }

    private fun refillQueue() {
        val shuffledSubs = subreddits.shuffled()
        for (i in 0 until 3) {
            val sub = shuffledSubs[(subredditCursor + i) % shuffledSubs.size]
            val fetched = fetchFromSubreddit(sub)
            if (fetched.isNotEmpty()) {
                fetched.shuffled().forEach { clip ->
                    if (clip.id !in seenIds) {
                        queue.addLast(clip)
                    }
                }
                if (queue.size >= 8) break
            }
        }
        subredditCursor = (subredditCursor + 1) % subreddits.size
    }

    private fun fetchFromSubreddit(subreddit: String): List<TrendingClip> {
        val hosts = listOf("https://www.reddit.com", "https://api.reddit.com")
        for (host in hosts) {
            val result = runCatching {
                val url = "$host/r/$subreddit/hot.json?limit=25&raw_json=1"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "android:com.saudilive.autopilot:v1.1 (trending-viewer)")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string() ?: return@use emptyList()
                    parseRedditListing(body, subreddit)
                }
            }.getOrDefault(emptyList())
            if (result.isNotEmpty()) return result
        }
        return emptyList()
    }

    private fun parseRedditListing(json: String, subreddit: String): List<TrendingClip> {
        val out = mutableListOf<TrendingClip>()
        val root = JsonParser.parseString(json).asJsonObject
        val children = root.getAsJsonObject("data")?.getAsJsonArray("children") ?: return out

        for (elem in children) {
            val data = elem.asJsonObject.getAsJsonObject("data") ?: continue
            if (data.get("over_18")?.asBoolean == true) continue
            if (data.get("stickied")?.asBoolean == true) continue

            val id = data.get("id")?.asString ?: continue
            val title = data.get("title")?.asString?.trim().orEmpty()
            if (title.isBlank()) continue

            val secureMedia = data.get("secure_media")
                ?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("reddit_video")
                ?.takeIf { it.isJsonObject }?.asJsonObject
                ?: continue

            val hlsUrl = secureMedia.get("hls_url")?.asString?.takeIf { it.isNotBlank() }
            val fallbackUrl = secureMedia.get("fallback_url")?.asString?.takeIf { it.isNotBlank() }
            val primaryUrl = hlsUrl ?: fallbackUrl ?: continue
            val duration = secureMedia.get("duration")?.asInt ?: 30
            if (duration < 6 || duration > 120) continue

            val score = data.get("score")?.asInt ?: 0
            val permalink = data.get("permalink")?.asString

            out.add(
                TrendingClip(
                    id = "rd_$id",
                    sourceName = "r/$subreddit",
                    englishTitle = title,
                    videoUrl = primaryUrl,
                    fallbackMp4Url = fallbackUrl,
                    durationSec = duration,
                    score = score,
                    permalink = permalink
                )
            )
        }
        return out.sortedByDescending { it.score }
    }

    private fun fetchTopComments(permalink: String): List<String> {
        return runCatching {
            val url = "https://www.reddit.com$permalink.json?limit=6&sort=top&raw_json=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "android:com.saudilive.autopilot:v1.1 (trending-viewer)")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val arr = JsonParser.parseString(body).asJsonArray
                if (arr.size() < 2) return@use emptyList()
                val children = arr.get(1).asJsonObject
                    .getAsJsonObject("data")
                    ?.getAsJsonArray("children")
                    ?: return@use emptyList()

                val comments = mutableListOf<String>()
                for (child in children) {
                    val cData = child.asJsonObject.getAsJsonObject("data") ?: continue
                    val author = cData.get("author")?.asString.orEmpty()
                    if (author.equals("AutoModerator", ignoreCase = true)) continue
                    val text = cData.get("body")?.asString?.trim().orEmpty()
                    if (text.length in 14..200 && !text.contains("[removed]") && !text.contains("[deleted]")) {
                        comments.add(text)
                    }
                    if (comments.size >= 3) break
                }
                comments
            }
        }.getOrDefault(emptyList())
    }

    private fun pickFallbackClip(): TrendingClip {
        val samples = listOf(
            TrendingClip(
                id = "fallback_joyrides",
                sourceName = "HD Trending",
                englishTitle = "High-speed desert drift stunt that left everyone speechless",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
                fallbackMp4Url = null,
                durationSec = 15,
                score = 15000,
                permalink = null
            ),
            TrendingClip(
                id = "fallback_escapes",
                sourceName = "HD Trending",
                englishTitle = "Unbelievable action escape scene in ultra-crisp HD",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                fallbackMp4Url = null,
                durationSec = 15,
                score = 12000,
                permalink = null
            ),
            TrendingClip(
                id = "fallback_blazes",
                sourceName = "HD Trending",
                englishTitle = "Epic fire and adventure moment trending worldwide",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                fallbackMp4Url = null,
                durationSec = 15,
                score = 11000,
                permalink = null
            ),
            TrendingClip(
                id = "fallback_fun",
                sourceName = "HD Trending",
                englishTitle = "Funniest viral moment of the day everyone is talking about",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
                fallbackMp4Url = null,
                durationSec = 60,
                score = 10000,
                permalink = null
            )
        )
        return samples.firstOrNull { it.id !in seenIds } ?: samples.random()
    }
}
