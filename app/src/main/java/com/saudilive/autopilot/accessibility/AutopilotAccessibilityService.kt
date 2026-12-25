package com.saudilive.autopilot.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.saudilive.autopilot.config.NodeSelector
import com.saudilive.autopilot.config.SelectorConfig
import com.saudilive.autopilot.config.SelectorRepository
import com.saudilive.autopilot.data.AppPreferences
import kotlinx.coroutines.delay
import kotlin.random.Random

class AutopilotAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutopilotAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Driven actively by LiveSessionForegroundService when a session is running.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun loadConfig(): SelectorConfig = SelectorRepository.load(this)

    suspend fun humanDelay(minMs: Long = 900L, maxMs: Long = 2200L) {
        delay(Random.nextLong(minMs, maxMs))
    }

    fun detectSafetyStopReason(config: SelectorConfig): String? {
        val root = rootInActiveWindow ?: return null
        val dump = collectVisibleText(root).lowercase()
        for (kw in config.tiktok.safetyStopKeywords) {
            if (dump.contains(kw.lowercase())) {
                return "Safety boundary triggered: detected '$kw'"
            }
        }
        return null
    }

    fun launchPackage(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(intent)
        return true
    }

    fun resolveInstalledTikTokPackage(config: SelectorConfig): String? {
        return config.tiktokPackages.firstOrNull { pkg ->
            packageManager.getLaunchIntentForPackage(pkg) != null
        }
    }

    suspend fun startTikTokLiveFlow(title: String, onLog: (String) -> Unit): Result<Unit> {
        val config = loadConfig()
        val tiktokPkg = resolveInstalledTikTokPackage(config)
            ?: return Result.failure(IllegalStateException("TikTok app is not installed"))

        onLog("Launching TikTok ($tiktokPkg)...")
        if (!launchPackage(tiktokPkg)) {
            return Result.failure(IllegalStateException("Failed to launch TikTok"))
        }
        humanDelay(2500, 4000)

        detectSafetyStopReason(config)?.let { return Result.failure(IllegalStateException(it)) }

        onLog("Tapping '+' create button...")
        if (!clickSelectorWithRetry(config.tiktok.createButton)) {
            return Result.failure(IllegalStateException("Could not find TikTok '+' button"))
        }
        humanDelay(1600, 2800)

        detectSafetyStopReason(config)?.let { return Result.failure(IllegalStateException(it)) }

        onLog("Switching to LIVE tab...")
        if (!clickSelectorWithRetry(config.tiktok.liveTab)) {
            return Result.failure(IllegalStateException("Could not find LIVE tab"))
        }
        humanDelay(1600, 2600)

        onLog("Selecting Mobile Gaming / Screen Share mode...")
        clickSelectorWithRetry(config.tiktok.mobileGamingMode, attempts = 2)
        humanDelay(1000, 1800)

        onLog("Entering Live title: $title")
        setTextOnSelector(config.tiktok.titleInput, title)
        humanDelay(1000, 1800)

        detectSafetyStopReason(config)?.let { return Result.failure(IllegalStateException(it)) }

        onLog("Tapping 'Go LIVE'...")
        if (!clickSelectorWithRetry(config.tiktok.goLiveButton)) {
            return Result.failure(IllegalStateException("Could not find 'Go LIVE' button"))
        }
        humanDelay(2000, 3200)

        val autoApproveCapture = AppPreferences(this).autoApproveScreenCapture
        if (autoApproveCapture) {
            val projectionAccepted = acceptScreenCaptureConsentIfPresent(onLog)
            if (projectionAccepted) {
                onLog("Screen capture consent accepted automatically.")
            } else {
                onLog("No screen capture prompt was auto-accepted; Android may block this prompt on some versions.")
            }
        } else {
            onLog("Automatic screen capture approval is disabled; approve the Android prompt if it appears.")
        }
        return Result.success(Unit)
    }

    suspend fun acceptScreenCaptureConsentIfPresent(onLog: (String) -> Unit): Boolean {
        val config = loadConfig()
        repeat(8) {
            val root = rootInActiveWindow
            if (root != null) {
                val visibleText = collectVisibleText(root).lowercase()
                val promptVisible = config.mediaProjection.promptKeywords.any { keyword ->
                    visibleText.contains(keyword.lowercase())
                }
                if (promptVisible) {
                    onLog("Android screen capture consent detected; attempting guided acceptance...")
                    if (clickSelectorWithRetry(config.mediaProjection.startNowButton, attempts = 1)) {
                        return true
                    }
                    if (clickSelectorWithRetry(config.mediaProjection.singleAppDropdown, attempts = 1)) {
                        humanDelay(450, 800)
                        clickSelectorWithRetry(config.mediaProjection.entireScreenOption, attempts = 2)
                        humanDelay(450, 800)
                    } else {
                        clickSelectorWithRetry(config.mediaProjection.entireScreenOption, attempts = 1)
                        humanDelay(450, 800)
                    }
                    if (clickSelectorWithRetry(config.mediaProjection.startNowButton, attempts = 3)) {
                        return true
                    }
                }
            }
            delay(700)
        }
        return false
    }

    suspend fun stopTikTokLiveFlow(onLog: (String) -> Unit) {
        val config = loadConfig()
        val tiktokPkg = resolveInstalledTikTokPackage(config) ?: return
        onLog("Returning to TikTok to end Live...")
        launchPackage(tiktokPkg)
        humanDelay(1500, 2200)
        if (clickSelectorWithRetry(config.tiktok.endLiveButton, attempts = 2)) {
            humanDelay(900, 1400)
            clickSelectorWithRetry(config.tiktok.endLiveButton, attempts = 2)
            onLog("End Live sequence completed.")
        } else {
            onLog("End Live button not found; please verify TikTok state.")
        }
    }

    suspend fun installAppFromPlayStore(
        query: String,
        freeOnly: Boolean,
        onLog: (String) -> Unit
    ): Result<String> {
        val config = loadConfig()
        onLog("Opening Google Play Store to search: $query")
        if (!launchPackage(config.playStorePackage)) {
            return Result.failure(IllegalStateException("Google Play Store not available"))
        }
        humanDelay(2200, 3400)

        if (!clickSelectorWithRetry(config.playStore.searchBar, attempts = 3)) {
            return Result.failure(IllegalStateException("Play Store search bar not found"))
        }
        humanDelay(900, 1500)

        val focused = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
            }
            focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        humanDelay(2500, 3800)

        val screenText = rootInActiveWindow?.let { collectVisibleText(it) }.orEmpty()
        for (manualKw in config.playStore.manualApprovalKeywords) {
            if (screenText.contains(manualKw, ignoreCase = true)) {
                return Result.failure(IllegalStateException("Manual approval required: $manualKw"))
            }
        }
        if (freeOnly && config.playStore.paidPriceIndicators.any { screenText.contains(it, ignoreCase = true) }) {
            return Result.failure(IllegalStateException("Skipped paid app (Free Play Store Apps Only is enabled)"))
        }

        if (clickSelectorWithRetry(config.playStore.openButton, attempts = 1)) {
            onLog("App already installed; launched '$query'.")
            return Result.success(query)
        }

        if (!clickSelectorWithRetry(config.playStore.installButton, attempts = 3)) {
            return Result.failure(IllegalStateException("Install button not found for '$query'"))
        }
        onLog("Installing '$query' from Google Play...")

        repeat(24) {
            delay(5000)
            val currentText = rootInActiveWindow?.let { collectVisibleText(it) }.orEmpty()
            for (manualKw in config.playStore.manualApprovalKeywords) {
                if (currentText.contains(manualKw, ignoreCase = true)) {
                    return Result.failure(IllegalStateException("Manual approval required: $manualKw"))
                }
            }
            if (clickSelectorWithRetry(config.playStore.openButton, attempts = 1)) {
                onLog("Installed and launched '$query'.")
                return Result.success(query)
            }
        }

        return Result.failure(IllegalStateException("Timed out waiting for '$query' installation"))
    }

    fun summarizeCurrentUi(maxItems: Int = 25): String {
        val root = rootInActiveWindow ?: return "(no active window)"
        val items = mutableListOf<String>()
        traverse(root) { node ->
            if (items.size >= maxItems) return@traverse
            val label = node.text?.toString()?.trim().orEmpty()
                .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
            if (label.isNotBlank()) {
                val clickTag = if (node.isClickable) "[clickable]" else ""
                items.add("$label $clickTag".trim())
            }
        }
        return items.distinct().joinToString("\n").ifBlank { "(empty UI tree)" }
    }

    fun performDemoAction(actionType: String, targetText: String?) {
        val root = rootInActiveWindow ?: return
        when (actionType) {
            "tap" -> if (!targetText.isNullOrBlank()) {
                val node = findNodeByText(root, targetText)
                clickNodeOrParent(node)
            }
            "scroll" -> {
                val scrollable = findFirstScrollable(root)
                scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            }
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private suspend fun clickSelectorWithRetry(selector: NodeSelector, attempts: Int = 3): Boolean {
        repeat(attempts) {
            val root = rootInActiveWindow
            if (root != null) {
                val match = findNode(root, selector)
                if (match != null && clickNodeOrParent(match)) return true
            }
            delay(1000)
        }
        return false
    }

    private fun setTextOnSelector(selector: NodeSelector, text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNode(root, selector) ?: return false
        clickNodeOrParent(node)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findNode(root: AccessibilityNodeInfo, selector: NodeSelector): AccessibilityNodeInfo? {
        for (id in selector.viewIds) {
            root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull()?.let { return it }
        }
        for (text in selector.texts) {
            findNodeByText(root, text)?.let { return it }
        }
        for (desc in selector.contentDescriptions) {
            findNodeByDesc(root, desc)?.let { return it }
        }
        return null
    }

    private fun findNodeByText(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        traverse(root) { node ->
            if (found != null) return@traverse
            val t = node.text?.toString()?.trim()
            if (t != null && t.equals(query, ignoreCase = true)) {
                found = node
            }
        }
        if (found != null) return found
        traverse(root) { node ->
            if (found != null) return@traverse
            val t = node.text?.toString()?.trim()
            if (t != null && t.contains(query, ignoreCase = true)) {
                found = node
            }
        }
        return found
    }

    private fun findNodeByDesc(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        traverse(root) { node ->
            if (found != null) return@traverse
            val d = node.contentDescription?.toString()?.trim()
            if (d != null && d.contains(query, ignoreCase = true)) {
                found = node
            }
        }
        return found
    }

    private fun findFirstScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        traverse(root) { node ->
            if (found == null && node.isScrollable) found = node
        }
        return found
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return false
    }

    private fun collectVisibleText(root: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        traverse(root) { node ->
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
        }
        return sb.toString()
    }

    private fun traverse(node: AccessibilityNodeInfo?, visitor: (AccessibilityNodeInfo) -> Unit) {
        if (node == null) return
        visitor(node)
        for (i in 0 until node.childCount) {
            traverse(node.getChild(i), visitor)
        }
    }
}
