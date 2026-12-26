package com.saudilive.autopilot.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.saudilive.autopilot.config.NodeSelector
import com.saudilive.autopilot.config.SelectorConfig
import com.saudilive.autopilot.config.SelectorRepository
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

        if (isOnTikTokLiveSetupScreen(config)) {
            onLog("Already on TikTok LIVE setup screen; skipping '+' and LIVE tab.")
        } else {
            onLog("Tapping '+' create button...")
            if (!clickSelectorWithRetry(config.tiktok.createButton)) {
                if (!isOnTikTokLiveSetupScreen(config)) {
                    return Result.failure(IllegalStateException("Could not find TikTok '+' button"))
                }
            }
            humanDelay(1600, 2800)

            detectSafetyStopReason(config)?.let { return Result.failure(IllegalStateException(it)) }

            if (isOnTikTokLiveSetupScreen(config)) {
                onLog("TikTok opened directly on LIVE tab.")
            } else {
                onLog("Switching to LIVE tab...")
                var onLive = clickSelectorWithRetry(config.tiktok.liveTab)
                if (!onLive) {
                    onLive = isOnTikTokLiveSetupScreen(config)
                }
                if (!onLive) {
                    onLog("LIVE tab not directly clickable; attempting horizontal tab swipe...")
                    swipeBottomTabBar(leftToRight = false)
                    humanDelay(1000, 1500)
                    onLive = isOnTikTokLiveSetupScreen(config) ||
                        clickSelectorWithRetry(config.tiktok.liveTab, attempts = 2)
                }
                if (!onLive) {
                    swipeBottomTabBar(leftToRight = true)
                    humanDelay(1000, 1500)
                    onLive = isOnTikTokLiveSetupScreen(config) ||
                        clickSelectorWithRetry(config.tiktok.liveTab, attempts = 2)
                }
                if (!onLive) {
                    return Result.failure(IllegalStateException("Could not find LIVE tab"))
                }
            }
            humanDelay(1400, 2200)
        }

        onLog("Selecting Mobile Gaming / Screen Share mode...")
        clickSelectorWithRetry(config.tiktok.mobileGamingMode, attempts = 3)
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

        onLog("TikTok Go LIVE triggered. If Android shows a MediaProjection prompt, approve it on screen.")
        return Result.success(Unit)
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

    private fun isOnTikTokLiveSetupScreen(config: SelectorConfig): Boolean {
        val root = rootInActiveWindow ?: return false
        return findNode(root, config.tiktok.goLiveButton) != null ||
            findNode(root, config.tiktok.mobileGamingMode) != null
    }

    private fun swipeBottomTabBar(leftToRight: Boolean) {
        val dm = resources.displayMetrics
        val y = dm.heightPixels * 0.90f
        val startX = if (leftToRight) dm.widthPixels * 0.25f else dm.widthPixels * 0.75f
        val endX = if (leftToRight) dm.widthPixels * 0.75f else dm.widthPixels * 0.25f
        val path = Path().apply {
            moveTo(startX, y)
            lineTo(endX, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return tapNodeBounds(node)
    }

    private fun tapNodeBounds(node: AccessibilityNodeInfo): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty || rect.centerX() <= 0 || rect.centerY() <= 0) return false
        val path = Path().apply {
            moveTo(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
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
