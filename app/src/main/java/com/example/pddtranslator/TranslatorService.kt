package com.example.pddtranslator

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class TranslatorService : AccessibilityService() {
    companion object {
        const val DEFAULT_TARGET = "com.xunmeng.pinduoduo"
        const val CONSENT = "pdd_text_consent_v1"
        @Volatile var instance: TranslatorService? = null
            private set
        private const val SCROLL_SETTLE = 150L
        private const val WATCHDOG = 5000L
    }

    private val prefs by lazy { getSharedPreferences("cfg", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val guard = SceneGuard()
    private var machine: SmartTranslator? = null
    private var ui: TranslationOverlay? = null
    private var window = -1
    private var pane = ""
    private var labels: List<Label> = emptyList()
    private var dirty = true
    private var scanDue = 0L
    private var scrollingUntil = 0L
    private var knownPageAction = false
    private var watchdogScheduled = false
    private val scanTask = Runnable { scanDue = 0; scan() }
    private var paintPosted = false
    private val paintTask = Runnable {
        paintPosted = false
        if (!dirty && window >= 0) withTarget { if (it.windowId == window) paint() else leave() }
    }
    private val watchdog = Runnable { watchdogScheduled = false; enqueue(0) }
    private fun now() = SystemClock.uptimeMillis()

    // The test APK uses a real, isolated fixture activity on the emulator.
    private fun targetPackage(): String {
        if (BuildConfig.DEBUG && prefs.getBoolean("instrumented_fixture", false)) return packageName
        return DEFAULT_TARGET
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        updateConsent()
    }

    fun updateConsent() {
        if (!prefs.getBoolean(CONSENT, false)) {
            stopTranslation()
            return
        }
        if (machine != null) return
        LogStore.enabled = prefs.getBoolean("diagnostics", false)
        ui = TranslationOverlay(this) { toggleReader() }
        machine = SmartTranslator {
            if (!dirty && window >= 0 && !paintPosted) {
                paintPosted = true
                handler.postDelayed(paintTask, 36)
            }
        }.also { it.start() }
        enqueue(0)
    }

    fun state() = machine?.state() ?: "Для перевода требуется согласие."
    fun modelError() = machine?.modelError == true
    fun retry() { machine?.retry(); enqueue(0) }

    private fun watch() {
        if (watchdogScheduled) return
        watchdogScheduled = true
        handler.postDelayed(watchdog, WATCHDOG)
    }

    private fun invalidateGeometry() {
        dirty = true
        handler.removeCallbacks(paintTask)
        paintPosted = false
    }

    private fun enqueue(delay: Long) {
        if (machine == null) return
        val due = now() + delay
        if (scanDue != 0L && scanDue <= due) return
        handler.removeCallbacks(scanTask)
        scanDue = due
        handler.postAtTime(scanTask, due)
    }

    private fun beginPage() {
        if (!knownPageAction) guard.switchPage()
        knownPageAction = true
        invalidateGeometry()
        labels = emptyList()
        machine?.clearViewport()
        ui?.clear()
    }

    private fun leave() {
        handler.removeCallbacks(scanTask)
        handler.removeCallbacks(paintTask)
        paintPosted = false
        handler.removeCallbacks(watchdog)
        scanDue = 0
        watchdogScheduled = false
        guard.reset()
        knownPageAction = false
        dirty = true
        labels = emptyList()
        window = -1
        pane = ""
        scrollingUntil = 0
        machine?.forgetScreen()
        ui?.clear()
        LogStore.frame(0, 0)
    }

    private fun stopTranslation() {
        leave()
        machine?.close()
        machine = null
        ui?.close()
        ui = null
        LogStore.enabled = false
    }

    override fun onInterrupt() { leave() }
    override fun onUnbind(intent: Intent?): Boolean {
        stopTranslation()
        instance = null
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        stopTranslation()
        instance = null
        super.onDestroy()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        leave()
        enqueue(0)
    }

    /** Never walk another application's tree. Respect an intervening dialog, keyboard or system shade. */
    private fun targetRoot(): AccessibilityNodeInfo? {
        val windowsNow = windows
        val active = windowsNow.firstOrNull { it.isActive }
        val root = if (active?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
            windowsNow.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused }?.root
        } else {
            if (active != null && active.type != AccessibilityWindowInfo.TYPE_APPLICATION) return null
            active?.root ?: rootInActiveWindow
        } ?: return null
        if (root.packageName?.toString() == targetPackage()) return root
        ScreenText.release(root)
        return null
    }

    private inline fun withTarget(action: (AccessibilityNodeInfo) -> Unit) {
        val root = targetRoot()
        if (root == null) { leave(); return }
        try { action(root) } finally { ScreenText.release(root) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || machine == null) return
        val type = event.eventType
        val target = event.packageName?.toString() == targetPackage()
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            withTarget { root ->
                if (root.windowId != window) {
                    leave()
                    window = root.windowId
                    enqueue(0)
                } else if (target && type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                    invalidateGeometry()
                    enqueue(0)
                }
            }
            return
        }
        if (!target) return
        if (window >= 0 && event.windowId >= 0 && event.windowId != window) {
            withTarget { root ->
                if (root.windowId != window) { leave(); window = root.windowId; enqueue(0) }
            }
            return
        }
        when (type) {
            AccessibilityEvent.TYPE_VIEW_SELECTED, AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val node = event.source
                val isTab = node?.let { try { ScreenText.isTab(it) } finally { ScreenText.release(it) } } ?: false
                if (isTab && (type == AccessibilityEvent.TYPE_VIEW_SELECTED || event.text.isNotEmpty())) {
                    beginPage()
                } else {
                    guard.noteClick()
                    invalidateGeometry()
                }
                enqueue(0)
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                invalidateGeometry()
                val node = event.source
                val region = node?.let { try { Rect().also(it::getBoundsInScreen) } finally { ScreenText.release(it) } }
                val hasScrollable = labels.any { it.scrollGroup != null }
                labels = labels.filter { label ->
                    when {
                        label.scrollGroup == null && (label.navigation || hasScrollable) -> true
                        region != null && !region.isEmpty -> !Rect.intersects(label.rect, region)
                        hasScrollable -> label.scrollGroup == null
                        else -> false
                    }
                }
                ui?.dismissReader()
                machine?.updateVisibleTexts(labels.map { it.source })
                paint()
                scrollingUntil = now() + SCROLL_SETTLE
                enqueue(SCROLL_SETTLE)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                invalidateGeometry()
                enqueue(45)
            }
        }
    }

    private fun scan() {
        if (machine == null) return
        val remaining = scrollingUntil - now()
        if (remaining > 0) { enqueue(remaining); return }
        withTarget { root ->
            if (window != root.windowId) {
                leave()
                window = root.windowId
            }
            val frame = ScreenText(resources.displayMetrics.density).read(root)
            if (pane.isNotEmpty() && pane != frame.pane && !knownPageAction) beginPage()
            pane = frame.pane
            val body = frame.labels.filterNot { it.navigation }
            val keys = body.mapTo(linkedSetOf()) { it.sceneKey }
            val visibleKeys = guard.visibleKeys(keys, now())
            val next = frame.labels.filter { it.navigation || it.sceneKey in visibleKeys }
            val decision = guard.observe(visibleKeys, now())
            if (!decision.accept) {
                val previous = labels.toHashSet()
                labels = next.filter { it in previous && (!decision.hideOld || it.navigation) }
                ui?.dismissReader()
                enqueue(decision.retryAfterMs)
            } else {
                knownPageAction = false
                labels = next
            }
            if (guard.needsConfirmation() && decision.accept) enqueue(180)
            dirty = false
            machine?.updateVisibleTexts(labels.map { it.source })
            paint()
            LogStore.scanned()
            watch()
        }
    }

    private fun paint() {
        val translator = machine ?: return
        val entries = labels.map { label ->
            TranslationOverlay.Entry(label.rect, label.source, translator.lookup(label.source),
                translator.isMachine(label.source), translator.isFailed(label.source))
        }
        ui?.show(entries)
        LogStore.frame(entries.size, entries.count { it.russian != null })
    }

    internal fun toggleReader() {
        if (ui?.readerOpen == true) { ui?.dismissReader(); return }
        withTarget { root ->
            if (root.windowId != window || dirty) { enqueue(0); return@withTarget }
            ui?.openReader()
        }
    }

    internal fun visibleForCheck() = labels.map { it.source }
    internal fun readerForCheck() = ui?.readerOpen == true
}
