package com.saudilive.autopilot.config

import android.content.Context
import com.google.gson.Gson
import java.io.File

data class NodeSelector(
    val texts: List<String> = emptyList(),
    val contentDescriptions: List<String> = emptyList(),
    val viewIds: List<String> = emptyList()
)

data class TikTokSelectors(
    val createButton: NodeSelector = NodeSelector(),
    val liveTab: NodeSelector = NodeSelector(),
    val mobileGamingMode: NodeSelector = NodeSelector(),
    val titleInput: NodeSelector = NodeSelector(),
    val goLiveButton: NodeSelector = NodeSelector(),
    val endLiveButton: NodeSelector = NodeSelector(),
    val safetyStopKeywords: List<String> = emptyList()
)

data class MediaProjectionSelectors(
    val promptKeywords: List<String> = emptyList(),
    val singleAppDropdown: NodeSelector = NodeSelector(),
    val entireScreenOption: NodeSelector = NodeSelector(),
    val startNowButton: NodeSelector = NodeSelector()
)

data class PlayStoreSelectors(
    val searchBar: NodeSelector = NodeSelector(),
    val installButton: NodeSelector = NodeSelector(),
    val openButton: NodeSelector = NodeSelector(),
    val paidPriceIndicators: List<String> = emptyList(),
    val manualApprovalKeywords: List<String> = emptyList()
)

data class SelectorConfig(
    val tiktokPackages: List<String> = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
    val playStorePackage: String = "com.android.vending",
    val tiktok: TikTokSelectors = TikTokSelectors(),
    val mediaProjection: MediaProjectionSelectors = MediaProjectionSelectors(),
    val playStore: PlayStoreSelectors = PlayStoreSelectors()
)

object SelectorRepository {
    private const val OVERRIDE_FILE = "ui_selectors_override.json"
    private val gson = Gson()

    fun load(context: Context): SelectorConfig {
        val overrideFile = File(context.filesDir, OVERRIDE_FILE)
        val json = if (overrideFile.exists()) {
            overrideFile.readText()
        } else {
            context.assets.open("ui_selectors.json").bufferedReader().use { it.readText() }
        }
        return runCatching { gson.fromJson(json, SelectorConfig::class.java) }
            .getOrElse { SelectorConfig() }
    }

    fun saveOverride(context: Context, json: String) {
        gson.fromJson(json, SelectorConfig::class.java)
        File(context.filesDir, OVERRIDE_FILE).writeText(json)
    }
}
