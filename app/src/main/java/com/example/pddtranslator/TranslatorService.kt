package com.example.pddtranslator

import android.accessibilityservice.AccessibilityService
import android.annotation.TargetApi
import android.graphics.Bitmap
import android.view.Display
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Translates Pinduoduo's visible Accessibility text. An overlay is tied to the
 * CURRENT window and viewport: it is invalidated immediately on navigation
 * and scroll rather than moving old translated labels onto a different page.
 *
 * The accessibility tree is walked on a background thread (every node access is a call into
 * the Pinduoduo process); results are applied on the main thread only if nothing was
 * invalidated while the walk was running.
 */
class TranslatorService : AccessibilityService() {
    companion object {
        const val DEFAULT_TARGET = "com.xunmeng.pinduoduo"
        private const val CONTENT_SETTLE_MS = 150L
        private const val NAVIGATION_SETTLE_MS = 190L
        private const val SCROLL_SETTLE_MS = 140L
        private const val MAX_DEBOUNCE_MS = 520L
        private const val MODEL_REPAINT_MS = 40L
        private const val WATCHDOG_MS = 6000L
        private const val LOG_MIN_GAP_MS = 1500L
        private const val SHOT_MIN_GAP_MS = 600L
        // Translation must never disappear indefinitely while style sampling waits.
        private const val STYLE_FALLBACK_MS = 800L
        private const val SHOT_TIMEOUT_MS = 2500L
        private const val SHOT_PAUSE_MS = 15000L
        private const val OCR_MIN_GAP_MS = 1250L

        @Volatile var instance: TranslatorService? = null
    }

    private class Row(
        val depth: Int,
        val rect: Rect,
        val vis: Rect,
        val cls: String,
        val id: String,
        val text: String,
        val desc: String,
        val children: Int,
        val groupId: Int,
        val clickable: Boolean
    )
    private class Placement(
        val rect: Rect,
        val source: String,
        val groupId: Int,
        val isTextNode: Boolean,
        val clickable: Boolean,
        val growTo: Int,
        val ocrStyle: StyleSampler.Style? = null,
        val caption: SearchCaption? = null,
        val fromCache: Boolean = false
    ) {
        val key: String get() = (if (groupId == -2) "ocr:" else "") +
            source + "@" + rect.left + "," + rect.top
        /** Same text and height means the same kind of element, so one sample serves all of them. */
        val styleKey: String get() = source + "|" + rect.height() / 6
    }
    private class ScanResult(
        val windowId: Int,
        val rows: List<Row>,
        val composed: List<Placement>,
        val anchors: Set<String>,
        val occluded: Int,
        val cjkVisibleNodes: Int,
        val searchBadgeNodes: Int,
        val searchBadgeCandidates: Int,
        val filteredRects: List<Rect>
    )

    private val handler = Handler(Looper.getMainLooper())
    private val digits = Regex("[0-9]")
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var overlay: OverlayView? = null
    private var translator: SmartTranslator? = null
    private var worker: ExecutorService? = null

    private var pendingScan = false
    private var firstQueuedAt = 0L
    private var scanDueAt = 0L
    private var lastMovementAt = 0L
    private var touchActive = false
    private var touchStartedAt = 0L
    private var watcherActive = false
    private var targetWindowId = -1
    private var lastImeVisibleBottom = -1
    private var placements: List<Placement> = emptyList()
    private var filteredDebugRects: List<Rect> = emptyList()
    private var ocrPlacements: List<Placement> = emptyList()
    private var ocrUnmatchedRects: List<Rect> = emptyList()
    private var ocrSearchPage = false
    private var ocrInFlight = false
    private var lastOcrAt = 0L
    private val searchSession = SearchOcrSession()
    private var lastOcrSceneFingerprint = 0
    private val ocrTick = Runnable { maybeOcr() }
    private var ocrEngine: SearchBadgeOcr? = null
    private var ocrState = "выключено"
    private var lastFrameHash = 0
    private var lastFrameCount = -1
    private var lastLogHash = 0
    private var lastLogTime = 0L
    private val frameGuard = SceneGuard()
    // Counts only. Never persist product names, prices, review text or screenshots.
    private var lastCoverageSummary = "Экран ещё не просканирован"
    private val overlayLatency = OverlayLatencyTracker()
    private val sceneDigits = Regex("[0-9]+")
    private var lastScrollEventAt = 0L

    // Background scanning state. scanGeneration changes whenever the viewport is invalidated,
    // which makes any scan that is still running stale.
    private var scanGeneration = 0
    private var scanRunning = false
    // Scroll keeps the last confirmed scene identity but never bypasses scene validation.

    // The look of the original text (colours, size, weight) is read from the screen, locally.
    private val styleCache = LinkedHashMap<String, StyleSampler.Style>()
    private val noStyle = HashSet<String>()
    private val styleWaitStartedAt = HashMap<String, Long>()
    private var shotInFlight = false
    private var lastShotAt = 0L
    private var shotFailures = 0
    private var stylesPausedUntil = 0L
    private var styleState = "ещё не использовалось"
    private val styleTick = Runnable { ensureStyles() }
    private val shotTimeout = Runnable { onShotFailed("timeout", false) }

    // Plates cut with "…" can be tapped to show the whole text.
    private val expanded = HashSet<String>()
    private var zones: TapZones? = null
    private var ignoreOwnEventsUntil = 0L

    private val scanTick = Runnable {
        pendingScan = false
        scanCurrentScreen()
    }
    private val paintTick = Runnable { paintCachedTranslations() }
    private val watcherTick = Runnable {
        watcherActive = false
        if (isTargetActive()) {
            if (!touchActive) scheduleScan(0L)
            ensureWatchdog()
        } else {
            invalidateViewport()
            targetWindowId = -1
        }
    }

    private fun prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)
    private fun target() = DEFAULT_TARGET
    private fun now() = SystemClock.uptimeMillis()

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Never inspect accessibility content without an explicit in-app agreement.
        if (!prefs().getBoolean("access_consent", false)) {
            disableSelf()
            return
        }
        instance = this
        lastImeVisibleBottom = inputMethodVisibleBottom()
        worker = Executors.newSingleThreadExecutor()
        translator = SmartTranslator { scheduleCachedPaint() }.also { it.start() }
        val view = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(view, lp)
        overlay = view
        zones = TapZones(this, { key -> onPlateTap(key) }, { ignoreOwnEventsUntil = now() + 500L })
        overlayLatency.begin("первый запуск", now())
        scheduleScan(NAVIGATION_SETTLE_MS)
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        } catch (_: Exception) {}
        overlay = null
    }

    private fun stop() {
        handler.removeCallbacks(scanTick)
        handler.removeCallbacks(paintTick)
        handler.removeCallbacks(watcherTick)
        pendingScan = false
        watcherActive = false
        overlayLatency.cancel()
        invalidateViewport()
        worker?.shutdownNow()
        worker = null
        scanRunning = false
        handler.removeCallbacks(styleTick)
        handler.removeCallbacks(ocrTick)
        handler.removeCallbacks(shotTimeout)
        shotInFlight = false
        ocrInFlight = false
        ocrEngine?.close()
        ocrEngine = null
        searchSession.clear()
        zones?.destroy()
        zones = null
        removeOverlay()
        translator?.close()
        translator = null
        // Diagnostics may contain information about the current shopping UI.
        // Never retain them after Accessibility is disabled or destroyed.
        LogStore.clear()
        instance = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        stop()
        super.onDestroy()
    }
    override fun onInterrupt() {
        invalidateViewport()
        handler.removeCallbacks(scanTick)
        pendingScan = false
    }

    fun translationStatus(): String = translator?.state() ?: "Сервис выключен"
    fun overlayLatencyStatus(): String = overlayLatency.summary()
    fun searchCoverageStatus(): String = lastCoverageSummary
    fun searchOcrStatus(): String = "OCR поисковой выдачи — " + ocrState +
        "\n\n" + searchSession.summary()

    fun clearSearchDiagnostics() = searchSession.clear()

    fun retryTranslationModel() { translator?.retry() }

    private fun isTargetActive(): Boolean =
        rootInActiveWindow?.packageName?.toString() == target()

    /**
     * Inspect only the OS window TYPE and screen bounds, never the keyboard
     * text or its accessibility nodes. Interactive windows need the XML flag
     * flagRetrieveInteractiveWindows to be enumerated on Android 8+.
     */
    private fun inputMethodVisibleBottom(): Int {
        val dm = resources.displayMetrics
        val screen = GrowLimit.Box(0, 0, dm.widthPixels, dm.heightPixels)
        val ime = try {
            windows.orEmpty()
                .filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                .map {
                    val r = Rect()
                    it.getBoundsInScreen(r)
                    GrowLimit.Box(r.left, r.top, r.right, r.bottom)
                }
        } catch (_: Exception) {
            emptyList()
        }
        return InputMethodOcclusion.visibleBottom(screen, ime)
    }

    /**
     * Hide stale plates immediately when IME appears, rescan only the visible
     * store area above it. Window change events also fire for overlay windows;
     * compare actual keyboard geometry before invalidating to avoid flicker.
     */
    private fun refreshInputMethodVisibility(): Boolean {
        val visibleBottom = inputMethodVisibleBottom()
        if (visibleBottom == lastImeVisibleBottom) return false
        lastImeVisibleBottom = visibleBottom
        LogStore.countEvent("imeGeometry")
        invalidateViewport()
        if (isTargetActive()) scheduleScan(80L, true) else leaveTarget()
        return true
    }

    /** Remove plates AND their touch windows: a touch window must never outlive its page. */
    private fun clearOverlay() {
        overlay?.clear()
        zones?.clear()
    }

    /**
     * Stop rendering as soon as anything moves or a new page is requested.
     * Clear translator's pending queue so stale ML Kit completions cannot
     * repaint text from the previous page. Also makes a running scan stale.
     */
    private fun invalidateViewport(resetScene: Boolean = true) {
        scanGeneration++
        expanded.clear()
        handler.removeCallbacks(paintTick)
        handler.removeCallbacks(ocrTick)
        placements = emptyList()
        filteredDebugRects = emptyList()
        ocrPlacements = emptyList()
        ocrUnmatchedRects = emptyList()
        ocrSearchPage = false
        searchSession.invalidate()
        styleWaitStartedAt.clear()
        lastFrameCount = -1
        lastFrameHash = 0
        clearOverlay()
        translator?.clearViewport()
        if (resetScene) {
            // A new window or page may use the same text with different colors.
            frameGuard.reset()
            styleCache.clear()
            noStyle.clear()
        } else {
            // A scroll is still a candidate for a different WebView scene. Keep
            // the previous confirmed identity for comparison, never trust blindly.
            frameGuard.onScroll()
        }
    }

    /** Hide old translations without resetting the pending scene confirmation. */
    private fun hideOldFrame() {
        handler.removeCallbacks(paintTick)
        placements = emptyList()
        filteredDebugRects = emptyList()
        ocrPlacements = emptyList()
        ocrUnmatchedRects = emptyList()
        ocrSearchPage = false
        searchSession.invalidate()
        lastFrameCount = -1
        lastFrameHash = 0
        clearOverlay()
        translator?.clearViewport()
    }

    private fun leaveTarget() {
        overlayLatency.cancel()
        invalidateViewport()
        touchActive = false
        targetWindowId = -1
        handler.removeCallbacks(scanTick)
        handler.removeCallbacks(watcherTick)
        pendingScan = false
        watcherActive = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!prefs().getBoolean("access_consent", false)) {
            disableSelf()
            return
        }
        if (event == null) return
        val type = event.eventType
        val pkg = event.packageName?.toString()
        val isTarget = pkg == target()

        // Keyboard is a separate Android window; it need not generate an event
        // with Pinduoduo's package name. Never place an overlay above the IME.
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            refreshInputMethodVisibility()
            return
        }

        // Some devices report touch end with no application package.
        if (type == AccessibilityEvent.TYPE_TOUCH_INTERACTION_END) {
            LogStore.countEvent("touchEnd")
            if (touchActive) {
                touchActive = false
                if (now() - lastScrollEventAt < 900L || ocrSearchPage) {
                    scheduleScan(SCROLL_SETTLE_MS, true)
                }
            }
            return
        }

        if (type == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START &&
            pkg.isNullOrBlank() && ocrSearchPage && isTargetActive()) {
            touchActive = true
            touchStartedAt = now()
            scheduleScan(180L, true)
            return
        }
        if (!isTarget) {
            if (pkg == packageName && now() < ignoreOwnEventsUntil) return
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                // A new app/dialog may become active. Do not leave its screen covered
                // by Pinduoduo labels.
                invalidateViewport()
                if (isTargetActive()) scheduleScan(NAVIGATION_SETTLE_MS, true)
                else leaveTarget()
            }
            return
        }

        when (type) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> {
                LogStore.countEvent("touchStart")
                touchActive = true
                touchStartedAt = now()
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                LogStore.countEvent("scroll")
                lastMovementAt = now()
                lastScrollEventAt = lastMovementAt
                overlayLatency.begin("прокрутка", lastMovementAt)
                invalidateViewport(resetScene = false)
                scheduleScan(SCROLL_SETTLE_MS, true)
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Tapping must not erase translations: only rescan. If the tap changed the
                // page, the scene guard hides the old frame.
                LogStore.countEvent("click")
                if (!touchActive) scheduleScan(CONTENT_SETTLE_MS, true)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                LogStore.countEvent("window")
                overlayLatency.begin("открытие страницы", now())
                invalidateViewport()
                scheduleScan(NAVIGATION_SETTLE_MS, true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> onContentChanged(event)
        }
    }

    private fun onContentChanged(event: AccessibilityEvent) {
        // A changed subtree can replace the entire page within the same window,
        // so unknown or structural changes always lead to a rescan.
        val changes = event.contentChangeTypes
        val affectsText = changes == 0 ||
            (changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) != 0 ||
            (changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT) != 0 ||
            (changes and AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION) != 0
        if (!affectsText) return

        // Timers and counters tick several times per second. If only the text of a node
        // without ideographs changed, nothing we translate can have changed.
        if (changes == AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT) {
            val source = event.source
            if (source != null) {
                val text = source.text?.toString() ?: ""
                val desc = source.contentDescription?.toString() ?: ""
                if (TextTickFilter.ignorable(true, text, desc)) {
                    LogStore.countEvent("tickIgnored")
                    return
                }
            }
        }
        LogStore.countEvent("content")
        if (!touchActive) scheduleScan(CONTENT_SETTLE_MS, true)
    }

    private fun ensureWatchdog() {
        if (watcherActive) return
        watcherActive = true
        handler.postDelayed(watcherTick, WATCHDOG_MS)
    }

    /**
     * Debounce dynamic content and scrolling, but don't starve rendering if
     * timers or animations keep firing content-change events indefinitely.
     */
    private fun scheduleScan(delayMs: Long, extend: Boolean = false) {
        if (translator == null) return
        val timestamp = now()
        val desired = timestamp + delayMs.coerceAtLeast(0L)
        if (!pendingScan) {
            pendingScan = true
            firstQueuedAt = timestamp
            scanDueAt = desired
        } else {
            val capped = minOf(desired, firstQueuedAt + MAX_DEBOUNCE_MS)
            val next = if (extend) maxOf(scanDueAt, capped) else minOf(scanDueAt, capped)
            if (next == scanDueAt) return
            scanDueAt = next
            handler.removeCallbacks(scanTick)
        }
        handler.postDelayed(scanTick, (scanDueAt - timestamp).coerceAtLeast(0L))
    }

    private fun scanCurrentScreen() {
        // Some OEMs drop TOUCH_INTERACTION_END. Never stay frozen forever.
        if (touchActive && now() - touchStartedAt > 1500L) touchActive = false
        if (touchActive) {
            scheduleScan(180L, true)
            return
        }
        val timeSinceMotion = now() - lastMovementAt
        if (timeSinceMotion < SCROLL_SETTLE_MS) {
            scheduleScan(SCROLL_SETTLE_MS - timeSinceMotion, true)
            return
        }
        // Only one tree walk at a time; look again right after it finishes.
        if (scanRunning) {
            scheduleScan(120L, true)
            return
        }

        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != target()) {
            leaveTarget()
            return
        }
        if (root.windowId != targetWindowId && targetWindowId != -1) invalidateViewport()
        targetWindowId = root.windowId

        val executor = worker ?: return
        val density = resources.displayMetrics.density
        val topInset = statusBarHeight()
        val useOcclusion = prefs().getBoolean("occlusion", true)
        // A vendor can omit TYPE_WINDOWS_CHANGED. The scan itself is another
        // chance to notice keyboard visibility and invalidate stale positions.
        val keyboardBottom = inputMethodVisibleBottom()
        if (keyboardBottom != lastImeVisibleBottom) {
            lastImeVisibleBottom = keyboardBottom
            invalidateViewport()
        }
        // Take the snapshot AFTER possible IME invalidation. Otherwise this scan is
        // rejected as stale and the results page may stay untranslated until watchdog.
        val generation = scanGeneration
        scanRunning = true
        try {
            executor.execute {
                val result = try {
                    computeScan(root, density, topInset, useOcclusion, keyboardBottom)
                } catch (e: Exception) {
                    null
                }
                handler.post { applyScan(result, generation) }
            }
        } catch (e: RejectedExecutionException) {
            scanRunning = false
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    /** Runs on the worker thread: only reads the tree and does pure computation. */
    private fun computeScan(
        root: AccessibilityNodeInfo, density: Float, topInset: Int, useOcclusion: Boolean,
        keyboardBottom: Int
    ): ScanResult {
        val screenClip = Rect()
        root.getBoundsInScreen(screenClip)
        screenClip.bottom = minOf(screenClip.bottom, keyboardBottom)
        val state = TreeWalk.State(useOcclusion)
        // Nothing under the status bar is readable: list rows scrolled up behind it stay hidden.
        val walkClip = GrowLimit.Box(
            screenClip.left, maxOf(screenClip.top, topInset), screenClip.right, screenClip.bottom
        )
        val found = ArrayList<TreeWalk.Out>()
        TreeWalk.walk(NodeAdapter(root), 0, walkClip, found, state, 0, emptyList())
        val rows = found.map {
            Row(
                it.depth,
                Rect(it.box.left, it.box.top, it.box.right, it.box.bottom),
                Rect(it.vis.left, it.vis.top, it.vis.right, it.vis.bottom),
                it.cls, it.id, it.text, it.desc, it.children, it.groupId, it.clickable
            )
        }

        val candidates = ArrayList<Pair<Row, String>>()
        for (row in rows) {
            if (row.vis.isEmpty() || row.vis.width() < 8 || row.vis.height() < 8)
                continue
            val source = AccessibilityTextFilter.candidate(
                row.text, row.desc, row.cls, row.id, row.children,
                row.vis.width(), row.vis.height(), density
            ) ?: continue
            candidates.add(Pair(row, source))
        }

        // A label may exist in Accessibility yet fail the candidate filter.
        // Track only its screen rectangle for optional debug painting. We never
        // store words from the shopping screen in the diagnostics markers.
        val acceptedRows = candidates.map { it.first }.toHashSet()
        val filteredDebugRects = rows.asSequence().filter { row ->
            row !in acceptedRows &&
                (Glossary.hasCjk(row.text) || Glossary.hasCjk(row.desc)) &&
                row.vis.width() in (12 * density).toInt()..(400 * density).toInt() &&
                row.vis.height() in (8 * density).toInt()..(72 * density).toInt()
        }.map { Rect(it.vis) }.distinctBy { it.flattenToString() }.take(120).toList()

        // Deduplicate parent/child labels by matching only candidates with the same text.
        val groups = candidates.groupBy { it.second }
        val nextPlacements = ArrayList<Placement>()
        val exactSeen = HashSet<String>()
        for ((row, source) in candidates) {
            if (row.children > 0 && groups[source]?.any { (other, _) ->
                other !== row && other.depth > row.depth &&
                    !other.vis.isEmpty() && row.vis.contains(other.vis)
            } == true) continue
            val rect = row.vis
            val key = source + ":" + rect.left + "," + rect.top + "," +
                rect.right + "," + rect.bottom
            if (!exactSeen.add(key)) continue
            nextPlacements.add(Placement(
                Rect(rect), source, row.groupId,
                row.cls.contains("TextView", ignoreCase = true),
                row.clickable, rect.bottom
            ))
        }

        // Everything with text is an obstacle for labels that need to grow downward.
        val obstacles = rows.filter { !it.vis.isEmpty() }.map {
            GrowLimit.Box(it.vis.left, it.vis.top, it.vis.right, it.vis.bottom)
        }

        // Group only long, adjacent fragments that share a layout container.
        // Small independent buttons (price/size/buy) must remain separate.
        val composed = SentenceComposer.compose(
            nextPlacements.map {
                SentenceComposer.Part(
                    it.source, it.groupId, it.isTextNode, it.clickable,
                    it.rect.left, it.rect.top, it.rect.right, it.rect.bottom
                )
            }, density, screenClip.width()
        ).map {
            val grow = GrowLimit.compute(
                GrowLimit.Box(it.left, it.top, it.right, it.bottom),
                Glossary.cjkCount(it.source), obstacles, screenClip.bottom
            )
            Placement(Rect(it.left, it.top, it.right, it.bottom), it.source, -1, true, false, grow)
        }

        val cjkVisibleNodes = rows.count { Glossary.hasCjk(it.text) || Glossary.hasCjk(it.desc) }
        val searchBadgeNodes = rows.count {
            SearchBadgeClassifier.isWholeBadge(it.text) ||
                SearchBadgeClassifier.isWholeBadge(it.desc)
        }
        val searchBadgeCandidates = candidates.count {
            SearchBadgeClassifier.isWholeBadge(it.second)
        }

        // A new tab can reuse the SAME Activity/window ID; Android often briefly exposes both
        // old and new views during animated transitions.
        val anchors = rows.asSequence()
            .filter { it.text.length >= 3 && !it.vis.isEmpty() }
            .sortedWith(compareBy<Row> { it.vis.top }.thenBy { it.vis.left })
            .take(90)
            .map {
                "${it.vis.left / 12}:${it.vis.top / 16}:" +
                    it.text.replace(sceneDigits, "#").trim().take(56)
            }.toSet()
        return ScanResult(
            root.windowId, rows, composed, anchors, state.occluded,
            cjkVisibleNodes, searchBadgeNodes, searchBadgeCandidates,
            filteredDebugRects
        )
    }

    /** Main thread: accept or reject a finished scan and paint. */
    private fun applyScan(result: ScanResult?, generation: Int) {
        scanRunning = false
        if (translator == null) return
        // Failed scan: the watchdog will try again. Stale scan: whatever invalidated the
        // viewport has already scheduled a fresh scan.
        if (result == null) {
            ensureWatchdog()
            return
        }
        if (generation != scanGeneration) return

        // A scroll may also happen while a WebView navigates within the SAME window.
        // Compare with the confirmed scene first; do not unconditionally trust a
        // first post-scroll snapshot (which can contain old + new page content).
        val decision = frameGuard.observe(result.anchors, now())
        if (!decision.accept) {
            if (decision.hideOld) hideOldFrame()
            scheduleScan(decision.retryAfterMs)
            ensureWatchdog()
            return
        }
        if (result.occluded > 0) LogStore.countEvent("occludedScans")
        lastCoverageSummary = "Последний экран: китайский текст (узлов): " +
            result.cjkVisibleNodes + "; поисковые метки (узлов): " +
            result.searchBadgeNodes + "; метки, допущенные к переводу: " +
            result.searchBadgeCandidates + "; всего фраз: " + result.composed.size
        placements = result.composed
        filteredDebugRects = result.filteredRects
        val header = result.rows.filter {
            it.vis.top < resources.displayMetrics.heightPixels / 3
        }.flatMap { listOf(it.text, it.desc) }
        val search = SearchBadgeOcrPolicy.isSearchPage(header)
        // The Activity may stay the same when the sort order or query changes.
        // Also use descriptions and positions of rows inside the results grid.
        var fingerprint = result.anchors.hashCode()
        if (search) for (row in result.rows) {
            if (row.vis.top < resources.displayMetrics.heightPixels / 6) continue
            fingerprint = 31 * fingerprint + row.vis.top / 8
            fingerprint = 31 * fingerprint + row.vis.left / 8
            fingerprint = 31 * fingerprint + row.desc.hashCode()
        }
        if (fingerprint != lastOcrSceneFingerprint || ocrSearchPage != search ||
            !prefs().getBoolean("ocr_badges", false)) {
            lastOcrSceneFingerprint = fingerprint
            searchSession.invalidate()
            handler.removeCallbacks(ocrTick)
            ocrPlacements = emptyList()
            ocrUnmatchedRects = emptyList()
        }
        ocrSearchPage = search
        syncVisibleTexts()
        paintCachedTranslations()
        // OCR should not be starved by optional appearance sampling.
        maybeOcr()
        ensureStyles()
        maybeLog(result.rows)
        ensureWatchdog()
    }

    /** Both sources share the existing on-device translator and its memory-only LRU. */
    private fun syncVisibleTexts() {
        val ordinary = placements.map { it.source }
        val inputs = linkedSetOf<String>()
        for (item in ocrPlacements) item.caption?.let { inputs.addAll(it.modelInputs) }
        translator?.updateVisibleTexts(SearchCaption.visibleTexts(ordinary, inputs), inputs)
    }

    /** A ML Kit completion repaints cached text positions, never rescans the UI. */
    private fun scheduleCachedPaint() {
        handler.removeCallbacks(paintTick)
        handler.postDelayed(paintTick, MODEL_REPAINT_MS)
    }

    private fun paintCachedTranslations(force: Boolean = false) {
        if ((touchActive && !force) || !frameGuard.hasAcceptedScene()) return
        if (placements.isEmpty() && ocrPlacements.isEmpty()) {
            // Debug markers can still explain a page with filtered Chinese
            // nodes even when there are no candidates to translate.
            val debug = prefs().getBoolean("debug", false)
            if (debug && (filteredDebugRects.isNotEmpty() ||
                    ocrUnmatchedRects.isNotEmpty())) {
                overlay?.debug = true
                overlay?.show(emptyList(), filteredDebugRects + ocrUnmatchedRects)
            } else clearOverlay()
            lastFrameCount = 0
            lastFrameHash = 0
            return
        }
        if (now() - lastMovementAt < SCROLL_SETTLE_MS) return
        if (refreshInputMethodVisibility()) return
        val keyboardBottom = lastImeVisibleBottom
        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != target() ||
            (targetWindowId != -1 && root.windowId != targetWindowId)) {
            invalidateViewport()
            return
        }

        val items = ArrayList<OverlayView.Item>()
        val debug = prefs().getBoolean("debug", false)
        val allowGrow = prefs().getBoolean("grow", false)
        val styles = stylesActive()
        val currentTime = now()
        var fallbackRetryMs: Long? = null
        var drawnOcr = 0
        var drawnCounters = 0
        var modelDrawn = 0
        var cacheDrawn = 0
        var waiting = 0
        for (placement in placements + ocrPlacements) {
            if (keyboardBottom > 0 && placement.rect.bottom > keyboardBottom) continue
            val caption = placement.caption
            val isOcr = caption != null
            // A pending translation or a diagnostic outline does not cover the source.
            if (isOcr && items.any { it.text != null && Rect.intersects(it.rect, placement.rect) }) continue
            val translation = if (caption != null) {
                caption.display { translator?.lookup(it) }
            } else if (ocrSearchPage && SearchBadgeClassifier.isWholeBadge(placement.source)) {
                SearchBadgeOcrPolicy.compactRussian(placement.source)?.let(SearchBadgeOcrPolicy::narrowRussian)
            } else {
                translator?.lookup(placement.source) ?: Glossary.translate(placement.source)
            }
            if (translation == null) {
                if (isOcr) waiting++
                // A pending/unsupported translation was invisible to the old
                // red-outline mode. Show it in debug even before ML Kit fails.
                if (debug) items.add(OverlayView.Item(
                    placement.rect, null, key = placement.key
                ))
                continue
            }
            val style = when {
                !styles -> null
                isOcr -> placement.ocrStyle
                else -> styleCache[placement.styleKey]
            }
            // Wait briefly for sampled colours, but never keep an otherwise ready
            // translation invisible indefinitely (e.g. on dense search-result pages).
            if (!isOcr && styles && style == null && placement.styleKey !in noStyle) {
                val firstSeen = styleWaitStartedAt.getOrPut(placement.styleKey) { currentTime }
                val remain = StyleFallbackPolicy.remainingMs(firstSeen, currentTime, STYLE_FALLBACK_MS)
                if (remain > 0L) {
                    fallbackRetryMs = minOf(fallbackRetryMs ?: Long.MAX_VALUE, remain)
                    if (debug) items.add(OverlayView.Item(
                        placement.rect, null, key = placement.key
                    ))
                    continue
                }
            }
            if (caption != null) {
                drawnOcr++
                if (caption.sales) drawnCounters++
                if (caption.modelInputs.isNotEmpty()) modelDrawn++
                if (placement.fromCache) cacheDrawn++
            }
            items.add(OverlayView.Item(
                placement.rect, translation,
                if (allowGrow) placement.growTo else placement.rect.bottom,
                placement.key, style, placement.key in expanded
            ))
        }

        if (ocrSearchPage) searchSession.displayed(drawnOcr, drawnCounters, modelDrawn, cacheDrawn, waiting)
        var hash = if (debug) 991 else 31
        for (item in items) {
            hash = hash * 31 + item.rect.hashCode()
            hash = hash * 31 + (item.text?.hashCode() ?: 0)
            hash = hash * 31 + item.growTo
            hash = hash * 31 + item.key.hashCode()
            hash = hash * 31 + (item.style?.hashCode() ?: 0)
            hash = hash * 31 + (if (item.expanded) 1 else 0)
        }
        // A style capture can fail or be throttled by Android. Trigger a repaint
        // at the fallback deadline even without new Accessibility/ML Kit events.
        if (fallbackRetryMs != null) {
            handler.removeCallbacks(paintTick)
            handler.postDelayed(paintTick, fallbackRetryMs!!)
        }
        if (debug) for (rect in filteredDebugRects + ocrUnmatchedRects)
            hash = hash * 31 + rect.hashCode()
        if (hash == lastFrameHash && items.size == lastFrameCount) return
        lastFrameHash = hash
        lastFrameCount = items.size
        overlay?.debug = debug
        overlay?.show(items,
            if (debug) filteredDebugRects + ocrUnmatchedRects else emptyList())
        if (items.any { it.text != null }) overlayLatency.onOverlayPaint(now())
        syncZones()
    }

    /** Adapts an AccessibilityNodeInfo snapshot to the pure tree walker. */
    private class NodeAdapter(private val n: AccessibilityNodeInfo) : TreeWalk.Node {
        private val r = Rect().also { n.getBoundsInScreen(it) }
        override val left: Int get() = r.left
        override val top: Int get() = r.top
        override val right: Int get() = r.right
        override val bottom: Int get() = r.bottom
        override val visibleToUser: Boolean get() = n.isVisibleToUser
        override val scrollable: Boolean get() = n.isScrollable
        override val clickable: Boolean get() = n.isClickable
        override val text: String get() = n.text?.toString()?.trim() ?: ""
        override val desc: String get() = n.contentDescription?.toString()?.trim() ?: ""
        override val cls: String get() = n.className?.toString()?.substringAfterLast('.') ?: ""
        override val id: String get() = n.viewIdResourceName ?: ""
        override val drawingOrder: Int get() = n.drawingOrder
        override val childCount: Int get() = n.childCount
        override fun child(i: Int): TreeWalk.Node? = n.getChild(i)?.let { NodeAdapter(it) }
    }

    private fun maybeLog(rows: List<Row>) {
        var hash = 17
        for (row in rows) {
            val text = row.text + "|" + row.desc
            if (Glossary.hasCjk(text)) {
                hash = hash * 31 + text.replace(digits, "").hashCode()
            }
        }
        if (hash == lastLogHash) return
        val timestamp = now()
        if (timestamp - lastLogTime < LOG_MIN_GAP_MS) return
        lastLogHash = hash
        lastLogTime = timestamp
        LogStore.add(snapshot(rows))
    }

    private fun snapshot(rows: List<Row>): String {
        val sb = StringBuilder()
        sb.append("== ").append(timeFmt.format(Date()))
            .append(" nodes with text: ").append(rows.size).append('\n')
        for (row in rows) {
            val cjk = Glossary.hasCjk(row.text + row.desc)
            sb.append("  ".repeat(minOf(row.depth, 14)))
            sb.append(if (cjk) "* " else "  ")
            sb.append('[').append(row.rect.left).append(',').append(row.rect.top)
                .append(',').append(row.rect.right).append(',').append(row.rect.bottom)
                .append("] ").append(row.cls)
            if (row.id.isNotEmpty()) sb.append(" #").append(row.id.substringAfterLast('/'))
            if (row.children > 0) sb.append(" c=").append(row.children)
            if (row.vis != row.rect) sb.append(" clipped")
            // Keep structural diagnostics without copying names, addresses or order details.
            if (row.text.isNotEmpty()) {
                sb.append(" textLength=").append(row.text.length)
                if (Glossary.hasCjk(row.text)) sb.append(" CJK")
            }
            if (row.desc.isNotEmpty() && row.desc != row.text) {
                sb.append(" descriptionLength=").append(row.desc.length)
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    // ---------- look of the original text, read from the screen (on this phone only)

    private fun stylesEnabled(): Boolean =
        Build.VERSION.SDK_INT >= 30 && prefs().getBoolean("styles", true)

    private fun stylesActive(): Boolean = stylesEnabled() && now() >= stylesPausedUntil

    /** Screenshot access is limited to the current, explicitly consented store window. */
    private fun isConsentedTargetWindow(expectedId: Int): Boolean {
        if (!prefs().getBoolean("access_consent", false)) return false
        val current = rootInActiveWindow ?: return false
        return current.packageName?.toString() == target() &&
            current.windowId == expectedId
    }

    fun styleStatus(): String = when {
        Build.VERSION.SDK_INT < 30 -> "нужен Android 11 или новее"
        !prefs().getBoolean("styles", true) -> "выключено"
        else -> styleState + " (в памяти: " + styleCache.size + ")"
    }

    private fun ensureStyles() {
        if (!stylesActive() || shotInFlight || ocrInFlight) return
        val need = placements.filter { it.styleKey !in noStyle && styleCache[it.styleKey] == null }
        if (need.isEmpty()) return
        // Reserve the next capture slot for the badges immediately after scrolling.
        if (ocrSearchPage && searchSession.ready() && prefs().getBoolean("ocr_badges", false) &&
            lastImeVisibleBottom == resources.displayMetrics.heightPixels &&
            !touchActive && lastOcrAt + OCR_MIN_GAP_MS - now() < SHOT_MIN_GAP_MS) return
        val wait = lastShotAt + SHOT_MIN_GAP_MS - now()
        if (wait > 0) {
            handler.removeCallbacks(styleTick)
            handler.postDelayed(styleTick, wait)
            return
        }
        if (Build.VERSION.SDK_INT >= 30) {
            captureStyles(need.distinctBy { it.styleKey }.take(80), scanGeneration)
        }
    }

    /** A grid of pixels that are all black: a protected window (payment) or a failed capture. */
    private fun looksBlack(bitmap: Bitmap): Boolean {
        for (gy in 1..12) for (gx in 1..8) {
            val c = bitmap.getPixel(gx * bitmap.width / 9, gy * bitmap.height / 13)
            if (((c shr 16) and 255) > 8 || ((c shr 8) and 255) > 8 || (c and 255) > 8) return false
        }
        return true
    }

    @TargetApi(30)
    private fun captureStyles(need: List<Placement>, generation: Int) {
        val expectedWindow = targetWindowId
        if (expectedWindow == -1 || generation != scanGeneration ||
            !isConsentedTargetWindow(expectedWindow)) return
        shotInFlight = true
        lastShotAt = now()
        val keys = need.map { it.styleKey }
        val rects = need.map { Rect(it.rect) }
        val screenWidth = resources.displayMetrics.widthPixels
        handler.removeCallbacks(shotTimeout)
        handler.postDelayed(shotTimeout, SHOT_TIMEOUT_MS)
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        // A new application or window can appear while Android is
                        // capturing the display. Discard the hardware buffer BEFORE
                        // reading any pixels if the user left Pinduoduo.
                        if (generation != scanGeneration ||
                            !isConsentedTargetWindow(expectedWindow)) {
                            try {
                                screenshot.hardwareBuffer.close()
                            } catch (_: Exception) {
                                // Buffer may already have been closed by the platform.
                            }
                            shotInFlight = false
                            handler.removeCallbacks(shotTimeout)
                            return
                        }
                        var shot: Bitmap? = null
                        try {
                            val hardware = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer, screenshot.colorSpace
                            )
                            shot = hardware?.copy(Bitmap.Config.ARGB_8888, false)
                            hardware?.recycle()
                        } catch (e: Exception) {
                            shot = null
                        }
                        try {
                            screenshot.hardwareBuffer.close()
                        } catch (e: Exception) {
                            // already closed
                        }
                        if (shot == null) {
                            onShotFailed("bitmap", false)
                            return
                        }
                        if (looksBlack(shot)) {
                            shot.recycle()
                            onShotFailed("black-screen", false)
                            return
                        }
                        val bitmap = shot
                        val executor = worker
                        if (executor == null) {
                            bitmap.recycle()
                            onShotFailed("stopped", false)
                            return
                        }
                        try {
                            executor.execute {
                                val scale = bitmap.width.toFloat() / screenWidth
                                val found = HashMap<String, StyleSampler.Style?>()
                                for (i in rects.indices) {
                                    val r = rects[i]
                                    val l = (r.left * scale).toInt().coerceIn(0, bitmap.width - 1)
                                    val t = (r.top * scale).toInt().coerceIn(0, bitmap.height - 1)
                                    val rr = (r.right * scale).toInt().coerceIn(l, bitmap.width)
                                    val bb = (r.bottom * scale).toInt().coerceIn(t, bitmap.height)
                                    val w = rr - l
                                    val h = bb - t
                                    if (w < 6 || h < 6 || w.toLong() * h > 700_000L) {
                                        found[keys[i]] = null
                                        continue
                                    }
                                    val pixels = IntArray(w * h)
                                    bitmap.getPixels(pixels, 0, w, l, t, w, h)
                                    found[keys[i]] = StyleSampler.sample(pixels, w, h)
                                }
                                bitmap.recycle()
                                handler.post { onStyles(found, generation) }
                            }
                        } catch (e: RejectedExecutionException) {
                            bitmap.recycle()
                            onShotFailed("stopped", false)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        onShotFailed(
                            "error-$errorCode",
                            errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT
                        )
                    }
                })
        } catch (e: Exception) {
            onShotFailed("exception", false)
        }
    }

    private fun onStyles(found: Map<String, StyleSampler.Style?>, generation: Int) {
        shotInFlight = false
        handler.removeCallbacks(shotTimeout)
        shotFailures = 0
        styleState = "работает"
        LogStore.countEvent("shotOk")
        // A page that changed while the picture was taken would get wrong colours.
        if (generation == scanGeneration) {
            for ((key, style) in found) {
                if (style != null) styleCache[key] = style else noStyle.add(key)
            }
            while (styleCache.size > 500) styleCache.remove(styleCache.keys.first())
            lastFrameHash = 0
            paintCachedTranslations()
        }
        maybeOcr()
        ensureStyles()
    }

    /**
     * Optional Chinese OCR runs ONLY on a confirmed Pinduoduo search result.
     * This separate flow does not require style sampling to be enabled and
     * never takes screenshots on checkout, keyboard or other app screens.
     */
    private fun maybeOcr() {
        if (!prefs().getBoolean("ocr_badges", false)) {
            ocrState = "отключено в настройках"
            return
        }
        if (Build.VERSION.SDK_INT < 30) {
            ocrState = "требуется Android 11+"
            return
        }
        if (!ocrSearchPage) {
            ocrState = "экран не определён как поисковая выдача"
            return
        }
        if (ocrInFlight || touchActive || translator == null || !searchSession.ready()) return
        if (!frameGuard.hasAcceptedScene()) return
        val screen = resources.displayMetrics
        if (inputMethodVisibleBottom() < screen.heightPixels) {
            ocrState = "пауза при открытой клавиатуре"
            return
        }
        val timestamp = now()
        // Android throttles both kinds of capture together. Let the newest
        // settled viewport run once, without taking another screenshot on every scan.
        val delay = maxOf(
            lastMovementAt + 260L - timestamp,
            lastShotAt + SHOT_MIN_GAP_MS - timestamp,
            lastOcrAt + OCR_MIN_GAP_MS - timestamp,
            if (shotInFlight) SHOT_MIN_GAP_MS else 0L
        )
        handler.removeCallbacks(ocrTick)
        if (delay > 0L) {
            ocrState = "ожидание остановки списка или разрешённого интервала снимков"
            handler.postDelayed(ocrTick, delay)
            return
        }
        val generation = scanGeneration
        val expectedWindow = targetWindowId
        if (expectedWindow < 0 || !isConsentedTargetWindow(expectedWindow)) return
        val token = searchSession.begin()
        fun isCurrent(): Boolean = generation == scanGeneration &&
            searchSession.accepts(token) && ocrSearchPage && !touchActive &&
            translator != null && prefs().getBoolean("ocr_badges", false) &&
            isConsentedTargetWindow(expectedWindow) &&
            inputMethodVisibleBottom() == screen.heightPixels

        fun discard() {
            ocrInFlight = false
            if (searchSession.accepts(token)) searchSession.invalidate()
            if (translator != null && ocrSearchPage) scheduleScan(SCROLL_SETTLE_MS)
        }
        lastShotAt = timestamp
        lastOcrAt = timestamp
        ocrInFlight = true
        ocrState = "распознавание на устройстве"
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        if (!isCurrent()) {
                            screenshot.hardwareBuffer.close()
                            discard()
                            return
                        }
                        val bitmap = try {
                            val wrapped = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer, screenshot.colorSpace
                            )
                            val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                            copy
                        } catch (_: Exception) {
                            null
                        } finally {
                            screenshot.hardwareBuffer.close()
                        }
                        if (bitmap == null) {
                            ocrInFlight = false
                            ocrState = "снимок недоступен"
                            ensureStyles()
                            return
                        }
                        if (looksBlack(bitmap)) {
                            bitmap.recycle()
                            ocrInFlight = false
                            ocrState = "защищённый экран: распознавание запрещено"
                            return
                        }
                        val width = bitmap.width
                        val height = bitmap.height
                        val engine = ocrEngine ?: SearchBadgeOcr().also { ocrEngine = it }
                        engine.scan(bitmap, resources.displayMetrics.density, stylesActive()) { result ->
                            ocrInFlight = false
                            if (!isCurrent()) {
                                discard()
                                return@scan
                            }
                            if (result == null) {
                                ocrState = "ошибка распознавания текста"
                                ensureStyles()
                                return@scan
                            }
                            val scaleX = screen.widthPixels.toFloat() / width
                            val scaleY = screen.heightPixels.toFloat() / height
                            ocrUnmatchedRects = result.unmatchedRects.map { r ->
                                Rect((r.left * scaleX).toInt(), (r.top * scaleY).toInt(),
                                    (r.right * scaleX).toInt(), (r.bottom * scaleY).toInt())
                            }
                            ocrPlacements = result.found.mapNotNull { item ->
                                val rect = Rect(
                                    (item.rect.left * scaleX).toInt(),
                                    (item.rect.top * scaleY).toInt(),
                                    (item.rect.right * scaleX).toInt(),
                                    (item.rect.bottom * scaleY).toInt()
                                )
                                if (rect.isEmpty()) return@mapNotNull null
                                val caption = item.caption
                                val fromCache = caption.modelInputs.isNotEmpty() &&
                                    caption.render { translator?.lookup(it) } != null
                                Placement(rect, caption.source, -2, true, false, rect.bottom,
                                    item.style, caption, fromCache)
                            }
                            searchSession.recognized(token, SearchOcrSession.Counts(
                                timeFmt.format(Date()), result.counterRows, result.chineseLines,
                                result.patternMatches, result.brightMatches, ocrUnmatchedRects.size
                            ))
                            ocrState = "распознавание завершено"
                            syncVisibleTexts()
                            lastFrameHash = 0
                            paintCachedTranslations()
                            // Resume optional style sampling after OCR's temporary screenshot.
                            ensureStyles()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        ocrInFlight = false
                        if (!isCurrent()) {
                            discard()
                            return
                        }
                        if (errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT &&
                            searchSession.retryIntervalError(token)) {
                            ocrState = "повтор после ограничения частоты снимков"
                            maybeOcr()
                            return
                        }
                        ocrState = "Android отклонил снимок (код $errorCode)"
                        ensureStyles()
                    }
                })
        } catch (_: Exception) {
            ocrInFlight = false
            ocrState = "снимок недоступен"
            ensureStyles()
        }
    }

    private fun onShotFailed(reason: String, retry: Boolean) {
        shotInFlight = false
        handler.removeCallbacks(shotTimeout)
        shotFailures++
        styleState = "нет доступа к экрану: $reason"
        LogStore.countEvent("shotFail:$reason")
        if (retry && shotFailures < 4) {
            handler.removeCallbacks(styleTick)
            handler.postDelayed(styleTick, SHOT_MIN_GAP_MS)
            return
        }
        // Give up for a while: plates are drawn in the neutral look rather than not at all.
        stylesPausedUntil = now() + SHOT_PAUSE_MS
        shotFailures = 0
        lastFrameHash = 0
        paintCachedTranslations()
    }

    // ---------- tap to show the whole text

    private fun onPlateTap(key: String) {
        if (!expanded.add(key)) expanded.remove(key)
        lastFrameHash = 0
        paintCachedTranslations(force = true)
    }

    private fun syncZones() {
        val z = zones ?: return
        val view = overlay ?: return
        if (!prefs().getBoolean("expand", true)) {
            z.clear()
            return
        }
        // Only the ellipsis area should capture taps by default so scrolling remains fluid.
        val whole = prefs().getBoolean("tapWhole", false)
        val minTouch = (44f * resources.displayMetrics.density).toInt()
        val map = LinkedHashMap<String, Rect>()
        for (item in view.interactive()) {
            // OCR is a read-only enhancement. Never intercept touches on
            // product-card badges, even when the compact overlay is ellipsized.
            if (item.key.startsWith("ocr:")) continue
            val d = item.drawRect
            val box = PlateGeometry.zoneBox(
                GrowLimit.Box(d.left, d.top, d.right, d.bottom), whole || item.expanded, minTouch
            )
            map[item.key] = Rect(box.left, box.top, box.right, box.bottom)
        }
        z.sync(map)
    }
}
