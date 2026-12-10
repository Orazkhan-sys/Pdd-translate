package com.example.pddtranslator

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.abs

/**
 * Small invisible touch windows placed over plates that can be expanded.
 *
 * The big overlay never takes touches, so Pinduoduo keeps working everywhere else. Only these
 * windows catch a tap; a swipe that starts on one is swallowed, which is why the zone can be
 * limited to the right part of the plate (where the "…" is) in the settings.
 */
class TapZones(
    private val context: Context,
    private val onTap: (String) -> Unit,
    private val onMutate: () -> Unit
) {
    private class Zone(val view: View) {
        var key = ""
        var attached = false
        var downX = 0f
        var downY = 0f
        var placed: Rect? = null
        val lp = WindowManager.LayoutParams()
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val live = HashMap<String, Zone>()
    private val spare = ArrayList<Zone>()

    private fun obtain(): Zone {
        if (spare.isNotEmpty()) return spare.removeAt(spare.size - 1)
        val zone = Zone(View(context))
        zone.view.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    zone.downX = ev.rawX
                    zone.downY = ev.rawY
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(ev.rawX - zone.downX) <= slop && abs(ev.rawY - zone.downY) <= slop) {
                        onTap(zone.key)
                    }
                }
            }
            true
        }
        return zone
    }

    private fun place(zone: Zone, r: Rect) {
        if (zone.attached && zone.placed == r) return
        zone.placed = Rect(r)
        val lp = zone.lp
        lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        lp.format = PixelFormat.TRANSPARENT
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = r.left
        lp.y = r.top
        lp.width = r.width()
        lp.height = r.height()
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        onMutate()
        try {
            if (zone.attached) wm.updateViewLayout(zone.view, lp) else wm.addView(zone.view, lp)
            zone.attached = true
        } catch (e: Exception) {
            zone.attached = false
        }
    }

    private fun detach(zone: Zone) {
        if (zone.attached) {
            onMutate()
            try {
                wm.removeView(zone.view)
            } catch (e: Exception) {
                // already gone
            }
            zone.attached = false
        }
        spare.add(zone)
    }

    /** Make the set of touch windows equal to [rects] (key -> screen rectangle). */
    fun sync(rects: Map<String, Rect>) {
        val it = live.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (!rects.containsKey(e.key)) {
                detach(e.value)
                it.remove()
            }
        }
        for ((key, rect) in rects) {
            if (live.size >= MAX_ZONES && !live.containsKey(key)) continue
            val zone = live[key] ?: obtain().also { live[key] = it }
            zone.key = key
            place(zone, rect)
        }
    }

    /** Remove every touch window at once: they must never stay over a page that changed. */
    fun clear() {
        if (live.isEmpty()) return
        for (zone in live.values) detach(zone)
        live.clear()
    }

    fun destroy() {
        clear()
        spare.clear()
    }

    companion object {
        private const val MAX_ZONES = 24
    }
}
