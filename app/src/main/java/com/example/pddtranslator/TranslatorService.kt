package com.example.pddtranslator

import android.accessibilityservice.AccessibilityService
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TranslatorService : AccessibilityService() {
    companion object {
        const val DEFAULT_TARGET = "com.xunmeng.pinduoduo"
        private const val THROTTLE_MS = 300L
        private const val SCROLL_QUIET_MS = 250L
        private const val LOG_MIN_GAP_MS = 1500L

        @Volatile
        var instance: TranslatorService? = null
    }

    private class Row(
        val depth: Int,
        val rect: Rect,
        val vis: Rect,
        val cls: String,
        val id: String,
        val text: String,
        val desc: String,
        val children: Int
    )

    private val handler = Handler(Looper.getMainLooper())
    private val digits = Regex("[0-9]")
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var overlay: OverlayView? = null
    private var smartTranslator: SmartTranslator? = null
    private var pending = false
    private var lastScroll = 0L
    private var lastLogHash = 0
    private var lastLogTime = 0L
    private var visited = 0

    private val tick = Runnable {
        pending = false
        refresh()
    }

    private fun prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)
    private fun target(): String = prefs().getString("target", DEFAULT_TARGET) ?: DEFAULT_TARGET

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        smartTranslator = SmartTranslator { schedule(100L) }.also { it.start() }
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
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm.addView(view, lp)
        overlay = view
    }

    private fun removeOverlay() {
        val v = overlay ?: return
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {}
        overlay = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(tick)
        removeOverlay()
        smartTranslator?.close()
        smartTranslator = null
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        removeOverlay()
        smartTranslator?.close()
        smartTranslator = null
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}
    fun translationStatus(): String = smartTranslator?.state() ?: "Сервис выключен"
    fun retryTranslationModel() { smartTranslator?.retry() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg != target()) {
            if (pkg != packageName && pkg != "com.android.systemui") LogStore.seen(pkg)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) overlay?.clear()
            return
        }
        LogStore.seen(pkg)

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                lastScroll = SystemClock.uptimeMillis()
                overlay?.clear()
                handler.removeCallbacks(tick)
                pending = true
                handler.postDelayed(tick, SCROLL_QUIET_MS)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                overlay?.clear()
                schedule(THROTTLE_MS)
            }
            else -> schedule(THROTTLE_MS)
        }
    }

    private fun schedule(delay: Long) {
        if (!pending) {
            pending = true
            handler.postDelayed(tick, delay)
        }
    }

    private fun refresh() {
        val now = SystemClock.uptimeMillis()
        if (now - lastScroll < SCROLL_QUIET_MS) {
            schedule(SCROLL_QUIET_MS)
            return
        }
        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != target()) {
            overlay?.clear()
            return
        }

        val rows = ArrayList<Row>()
        visited = 0
        val clip = Rect()
        root.getBoundsInScreen(clip)
        walk(root, 0, clip, rows)

        val items = ArrayList<OverlayView.Item>()
        for (r in rows) {
            if (r.vis.isEmpty() || r.vis.width() < 8 || r.vis.height() < 8) continue
            // Accessibility contentDescription is often an ALT label for an image or
            // gallery thumbnail, not text visually displayed on the screen.
            val src = AccessibilityTextFilter.candidate(
                r.text, r.desc, r.cls, r.id, r.children,
                r.vis.width(), r.vis.height(), resources.displayMetrics.density
            ) ?: continue
            val translation = smartTranslator?.translate(src) ?: Glossary.translate(src)
            if (r.children > 0 && rows.any { other ->
                    val childText = if (other.text.isNotEmpty()) other.text else other.desc
                    other !== r && other.depth > r.depth &&
                        !other.vis.isEmpty() && r.vis.contains(other.vis) &&
                        childText.isNotEmpty() && src.trim() == childText.trim()
                }) continue
            if (translation != null) {
                items.add(OverlayView.Item(Rect(r.vis), translation))
            } else if (smartTranslator?.isFailed(src) == true) {
                items.add(OverlayView.Item(Rect(r.vis), null))
            }
        }
        overlay?.debug = prefs().getBoolean("debug", false)
        overlay?.show(items)
        maybeLog(rows)
    }

    private fun walk(n: AccessibilityNodeInfo, depth: Int, clip: Rect, out: MutableList<Row>) {
        if (depth > 60 || visited > 5000) return
        visited++
        val r = Rect()
        n.getBoundsInScreen(r)

        var childClip = clip
        if (n.isScrollable) {
            val c = Rect(clip)
            if (!c.intersect(r)) return
            childClip = c
        }

        if (n.isVisibleToUser) {
            val t = n.text?.toString()?.trim() ?: ""
            val d = n.contentDescription?.toString()?.trim() ?: ""
            if (t.isNotEmpty() || d.isNotEmpty()) {
                val vis = Rect(r)
                val shown = vis.intersect(clip)
                out.add(Row(
                    depth, r, if (shown) vis else Rect(),
                    n.className?.toString()?.substringAfterLast('.') ?: "",
                    n.viewIdResourceName ?: "", t, d, n.childCount
                ))
            }
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            walk(c, depth + 1, childClip, out)
        }
    }

    private fun maybeLog(rows: List<Row>) {
        var h = 17
        for (r in rows) {
            val s = r.text + "|" + r.desc
            if (Glossary.hasCjk(s)) h = h * 31 + s.replace(digits, "").hashCode()
        }
        if (h == lastLogHash) return
        val now = SystemClock.uptimeMillis()
        if (now - lastLogTime < LOG_MIN_GAP_MS) {
            schedule(LOG_MIN_GAP_MS - (now - lastLogTime) + 50)
            return
        }
        lastLogHash = h
        lastLogTime = now
        LogStore.add(snapshot(rows))
    }

    private fun snapshot(rows: List<Row>): String {
        val sb = StringBuilder()
        sb.append("== ").append(timeFmt.format(Date()))
            .append("  nodes with text: ").append(rows.size).append('\n')
        for (r in rows) {
            val cjk = Glossary.hasCjk(r.text + r.desc)
            sb.append("  ".repeat(minOf(r.depth, 14)))
            sb.append(if (cjk) "* " else "  ")
            sb.append('[').append(r.rect.left).append(',').append(r.rect.top).append(',')
                .append(r.rect.right).append(',').append(r.rect.bottom).append("] ")
            sb.append(r.cls)
            if (r.id.isNotEmpty()) sb.append(" #").append(r.id.substringAfterLast('/'))
            if (r.children > 0) sb.append(" c=").append(r.children)
            if (r.vis != r.rect) sb.append(" clipped")
            if (r.text.isNotEmpty()) sb.append(" \"").append(r.text.replace("\n", "\\n")).append('"')
            if (r.desc.isNotEmpty() && r.desc != r.text) {
                sb.append(" desc=\"").append(r.desc.replace("\n", "\\n")).append('"')
            }
            sb.append('\n')
        }
        return sb.toString()
    }
}
