package com.example.pddtranslator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Draws translated text over the original. With a sampled [StyleSampler.Style] the plate has the
 * background colour, text colour, size, weight and alignment of the original, so it blends in.
 * Without one (or on a photo background) it falls back to a neutral plate with a thin border.
 */
class OverlayView(context: Context) : View(context) {
    /**
     * [growTo] is the lowest screen Y a long label may reach when the translation does not fit
     * the original box at a readable size. It equals rect.bottom for compact plates.
     */
    class Item(
        val rect: Rect,
        val text: String?,
        val growTo: Int = rect.bottom,
        val key: String = "",
        val style: StyleSampler.Style? = null,
        val expanded: Boolean = false
    ) {
        var layout: StaticLayout? = null
        var drawRect: Rect = rect
        var truncated = false
    }

    private class Look(val color: Int, val bold: Boolean, val align: Layout.Alignment)
    private class Fitted(val layout: StaticLayout, val rect: Rect, val truncated: Boolean)

    var debug = false
    private var items: List<Item> = emptyList()
    // Geometry only. Filtered rectangles never carry the source text.
    private var filteredRects: List<Rect> = emptyList()
    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val pad = 2f * density
    private val loc = IntArray(2)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.RED
        strokeWidth = 2f * density
    }
    private val filteredOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.YELLOW
        strokeWidth = 2f * density
    }
    private val translatedOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.GREEN
        strokeWidth = 2f * density
    }

    private fun lookOf(style: StyleSampler.Style?): Look {
        if (style == null || !style.flat) return Look(Color.rgb(30, 30, 30), false, Layout.Alignment.ALIGN_CENTER)
        val align = when (style.align) {
            StyleSampler.ALIGN_END -> Layout.Alignment.ALIGN_OPPOSITE
            StyleSampler.ALIGN_CENTER -> Layout.Alignment.ALIGN_CENTER
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        return Look(style.fg, style.bold, align)
    }

    private fun reuseKey(i: Item): String =
        i.key.startsWith("ocr:").toString() + "|" + i.rect.flattenToString() + "|" + i.text + "|" + i.growTo + "|" + (i.style?.hashCode() ?: 0) + "|" + i.expanded

    fun show(list: List<Item>, filtered: List<Rect> = emptyList()) {
        // Reuse layouts for labels that did not change (ML Kit results arrive one by one).
        val previous = items.associateBy { reuseKey(it) }
        for (item in list) {
            val old = previous[reuseKey(item)]
            val text = item.text
            if (old != null && old.layout != null) {
                item.layout = old.layout
                item.drawRect = old.drawRect
                item.truncated = old.truncated
            } else if (text != null) {
                var normal = fit(item, text)
                if (normal.truncated && item.key.startsWith("ocr:")) {
                    val narrow = SearchBadgeOcrPolicy.narrowRussian(text)
                    if (narrow != text) normal = fit(item, narrow)
                }
                if (item.expanded) {
                    val full = fitExpanded(item, text, normal.layout.paint.textSize)
                    item.layout = full.layout
                    item.drawRect = full.rect
                    item.truncated = false
                } else {
                    item.layout = normal.layout
                    item.drawRect = normal.rect
                    item.truncated = normal.truncated
                }
            }
        }
        items = list
        filteredRects = if (debug) filtered.map { Rect(it) } else emptyList()
        invalidate()
    }

    fun clear() {
        if (items.isNotEmpty() || filteredRects.isNotEmpty()) {
            items = emptyList()
            filteredRects = emptyList()
            invalidate()
        }
    }

    /** Plates that can be tapped: cut with "…", or currently expanded. */
    fun interactive(): List<Item> = items.filter { it.layout != null && (it.truncated || it.expanded) }

    private fun build(text: String, size: Float, width: Int, maxLines: Int, look: Look): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.color = look.color
        paint.textSize = size
        paint.typeface = if (look.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(look.align)
        if (maxLines > 0) builder.setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
        return builder.build()
    }

    private fun longestWord(text: String, size: Float, look: Look): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.textSize = size
        paint.typeface = if (look.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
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

    private fun ellipsized(layout: StaticLayout): Boolean =
        (0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 }

    /**
     * Largest font in [floor, start] whose layout fits [limit] px of height. At the floor size
     * the text is either cut with an ellipsis (ellipsize = true) or rejected (returns null).
     */
    private fun shrink(
        text: String, width: Int, start: Float, floor: Float, limit: Int,
        ellipsize: Boolean, look: Look
    ): StaticLayout? {
        var size = start
        while (true) {
            val atFloor = size - density < floor
            // Prefer a smaller font over breaking a word in the middle ("Самы-й").
            if (!atFloor && longestWord(text, size, look) > width) {
                size -= density
                continue
            }
            val lines = if (atFloor && ellipsize) linesThatFit(size, limit) else 0
            val layout = build(text, size, width, lines, look)
            if (layout.height <= limit) return layout
            if (atFloor) return if (ellipsize) layout else null
            size -= density
        }
    }

    private fun fit(item: Item, text: String): Fitted {
        val rect = item.rect
        val baseH = rect.height()
        val paragraph = !item.key.startsWith("ocr:") &&
            OverlayTypography.isParagraph(text, rect.width(), baseH, density)
        val sampledLook = lookOf(item.style)
        val look = if (paragraph) Look(sampledLook.color, sampledLook.bold, Layout.Alignment.ALIGN_NORMAL)
            else sampledLook
        val width = max(1, rect.width() - (2f * pad).toInt())
        val availH = max(baseH, item.growTo - rect.top)
        val original = item.style?.fontPx ?: 0f
        // Adjacent review sentences must not jump from large to tiny fonts just
        // because one translated sentence is longer. Ellipsize and allow tap-to-expand.
        val maxSize = if (paragraph) OverlayTypography.paragraphFontPx(metrics.scaledDensity)
            else if (original > 0f) min(original, 40f * density)
            else min(baseH * 0.75f, 18f * density)
        val readable = if (paragraph) maxSize else 12f * density
        val minSize = if (paragraph) maxSize else 8f * density

        if (availH > baseH) {
            // Long paragraph: keep the original box if a readable size fits there,
            // otherwise grow downward into the free space below, and only then shrink further.
            val inside = shrink(text, width, maxSize, readable, baseH, false, look)
            if (inside != null) return Fitted(inside, rect, false)
            val grown = shrink(text, width, min(maxSize, readable), minSize, availH, true, look)
                ?: build(text, minSize, width, 1, look)
            val h = max(baseH, min(availH, grown.height + (2f * pad).toInt()))
            return Fitted(grown, Rect(rect.left, rect.top, rect.right, rect.top + h), ellipsized(grown))
        }
        val layout = shrink(text, width, maxSize, minSize, baseH, true, look)
            ?: build(text, minSize, width, 1, look)
        return Fitted(layout, rect, ellipsized(layout))
    }

    /** The whole text: a wider/taller plate near the original, kept on screen. */
    private fun fitExpanded(item: Item, text: String, normalSize: Float): Fitted {
        val sampledLook = lookOf(item.style)
        val paragraph = OverlayTypography.isParagraph(text, item.rect.width(), item.rect.height(), density)
        val look = if (paragraph) Look(sampledLook.color, sampledLook.bold, Layout.Alignment.ALIGN_NORMAL)
            else sampledLook
        val margin = (8f * density).toInt()
        val wide = (metrics.widthPixels * 0.6f).toInt()
        val boxW = PlateGeometry.expandedWidth(item.rect.width(), wide, metrics.widthPixels, margin)
        val width = max(1, boxW - (2f * pad).toInt())
        val original = item.style?.fontPx ?: 0f
        val cap = max(12f * density, if (original > 0f) min(original, 40f * density) else 18f * density)
        val size = if (paragraph) OverlayTypography.paragraphFontPx(metrics.scaledDensity)
            else min(max(normalSize, 12f * density), cap)
        val layout = build(text, size, width, 0, look)
        val r = item.rect
        val box = PlateGeometry.expandedBox(
            GrowLimit.Box(r.left, r.top, r.right, r.bottom),
            layout.height + (2f * pad).toInt(), wide, metrics.widthPixels, metrics.heightPixels, 0, margin
        )
        return Fitted(layout, Rect(box.left, box.top, box.right, box.bottom), false)
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        val dx = loc[0].toFloat()
        val dy = loc[1].toFloat()
        // Yellow = accessible Chinese text filtered before translation.
        // Red = accepted but no Russian result yet. Green = translated.
        // A label absent from the Accessibility tree cannot be outlined.
        if (debug) for (filtered in filteredRects) {
            canvas.drawRect(
                RectF(filtered.left - dx, filtered.top - dy,
                    filtered.right - dx, filtered.bottom - dy), filteredOutline
            )
        }
        // Expanded plates cover their neighbours, so they are drawn last.
        for (pass in 0..1) for (item in items) {
            if ((pass == 1) != item.expanded) continue
            val box = item.drawRect
            val rect = RectF(box.left - dx, box.top - dy, box.right - dx, box.bottom - dy)
            val layout = item.layout
            if (layout == null) {
                if (debug) canvas.drawRect(rect, outline)
                continue
            }
            val style = item.style
            val look = lookOf(style)
            if (style != null && style.flat) {
                fill.color = style.bg
                canvas.drawRect(rect, fill)
            } else {
                fill.color = Color.rgb(248, 248, 248)
                border.color = Color.rgb(190, 190, 190)
                canvas.drawRoundRect(rect, 4f * density, 4f * density, fill)
                canvas.drawRoundRect(rect, 4f * density, 4f * density, border)
            }
            if (item.expanded) {
                border.color = (look.color and 0x00FFFFFF) or (0x90 shl 24)
                canvas.drawRect(rect, border)
            }
            canvas.save()
            // Never let a long label spill outside its own rectangle or cover a neighbour.
            canvas.clipRect(rect)
            canvas.translate(rect.left + pad, rect.top + (rect.height() - layout.height) / 2f)
            layout.draw(canvas)
            canvas.restore()
            if (debug) canvas.drawRect(rect, translatedOutline)
        }
    }
}
