package com.example.pddtranslator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import kotlin.math.max
import kotlin.math.min

class OverlayView(context: Context) : View(context) {
    /**
     * [growTo] is the lowest screen Y a long label may reach when the translation does not fit
     * into the original box at a readable size. For short labels it equals rect.bottom.
     */
    class Item(val rect: Rect, val text: String?, val growTo: Int = rect.bottom) {
        var layout: StaticLayout? = null
        var drawRect: Rect = rect
    }

    private class Fitted(val layout: StaticLayout, val rect: Rect)

    var debug = false
    private var items: List<Item> = emptyList()
    private val density = context.resources.displayMetrics.density
    private val pad = 2f * density
    private val loc = IntArray(2)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 248, 248) }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.rgb(190, 190, 190)
        strokeWidth = density
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.RED
        strokeWidth = 2f * density
    }

    fun show(list: List<Item>) {
        // Reuse layouts for labels unchanged by asynchronous ML Kit results.
        val previous = items.associateBy { Triple(it.rect, it.text, it.growTo) }
        for (item in list) {
            val old = previous[Triple(item.rect, item.text, item.growTo)]
            val text = item.text
            if (old != null && old.layout != null) {
                item.layout = old.layout
                item.drawRect = old.drawRect
            } else if (text != null) {
                val fitted = fit(text, item.rect, item.growTo)
                item.layout = fitted.layout
                item.drawRect = fitted.rect
            }
        }
        items = list
        invalidate()
    }

    fun clear() {
        if (items.isNotEmpty()) {
            items = emptyList()
            invalidate()
        }
    }

    private fun build(text: String, size: Float, width: Int, maxLines: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(30, 30, 30)
        paint.textSize = size
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
        if (maxLines > 0) builder.setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
        return builder.build()
    }

    private fun longestWord(text: String, size: Float): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = size
        var widest = 0f
        for (word in text.split(' ', '\n')) if (word.isNotEmpty()) widest = max(widest, paint.measureText(word))
        return widest
    }

    private fun linesThatFit(size: Float, limit: Int): Int {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = size
        val fm = paint.fontMetrics
        return max(1, (limit / (fm.descent - fm.ascent)).toInt())
    }

    /**
     * Largest font in [floor, start] whose layout fits [limit] px of height. At the floor size
     * the text is either cut with an ellipsis (ellipsize = true) or rejected (returns null).
     */
    private fun shrink(
        text: String, width: Int, start: Float, floor: Float, limit: Int, ellipsize: Boolean
    ): StaticLayout? {
        var size = start
        while (true) {
            val atFloor = size - density < floor
            // Prefer a smaller font over breaking a word in the middle ("Самы-й").
            if (!atFloor && longestWord(text, size) > width) {
                size -= density
                continue
            }
            val lines = if (atFloor && ellipsize) linesThatFit(size, limit) else 0
            val layout = build(text, size, width, lines)
            if (layout.height <= limit) return layout
            if (atFloor) return if (ellipsize) layout else null
            size -= density
        }
    }

    private fun fit(text: String, rect: Rect, growTo: Int): Fitted {
        val width = max(1, rect.width() - (2f * pad).toInt())
        val baseH = rect.height()
        val availH = max(baseH, growTo - rect.top)
        val maxSize = min(baseH * 0.75f, 18f * density)
        val readable = 12f * density
        val minSize = 8f * density

        if (availH > baseH) {
            // Long paragraph: keep the original box if a readable size fits there,
            // otherwise grow downward into the free space below, and only then shrink further.
            val inside = shrink(text, width, maxSize, readable, baseH, false)
            if (inside != null) return Fitted(inside, rect)
            val grown = shrink(text, width, min(maxSize, readable), minSize, availH, true)
                ?: build(text, minSize, width, 1)
            val h = max(baseH, min(availH, grown.height + (2f * pad).toInt()))
            return Fitted(grown, Rect(rect.left, rect.top, rect.right, rect.top + h))
        }
        val layout = shrink(text, width, maxSize, minSize, baseH, true)
            ?: build(text, minSize, width, 1)
        return Fitted(layout, rect)
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        val dx = loc[0].toFloat()
        val dy = loc[1].toFloat()
        for (item in items) {
            val box = item.drawRect
            val rect = RectF(box.left - dx, box.top - dy, box.right - dx, box.bottom - dy)
            val layout = item.layout
            if (layout != null) {
                canvas.drawRoundRect(rect, 4f * density, 4f * density, bgPaint)
                canvas.drawRoundRect(rect, 4f * density, 4f * density, borderPaint)
                canvas.save()
                canvas.translate(rect.left + pad, rect.top + (rect.height() - layout.height) / 2f)
                layout.draw(canvas)
                canvas.restore()
            } else if (debug) canvas.drawRect(rect, outlinePaint)
        }
    }
}
