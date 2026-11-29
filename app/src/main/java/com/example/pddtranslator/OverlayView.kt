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
    class Item(val rect: Rect, val text: String?) { var layout: StaticLayout? = null }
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
        for (item in list) item.text?.let { item.layout = fit(it, item.rect) }
        items = list
        invalidate()
    }
    fun clear() {
        if (items.isNotEmpty()) { items = emptyList(); invalidate() }
    }
    private fun fit(text: String, r: Rect): StaticLayout {
        val w = max(1, r.width() - (2f * pad).toInt())
        val h = r.height()
        var size = min(h * 0.75f, 18f * density)
        val minSize = 9f * density
        var result: StaticLayout
        while (true) {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(30, 30, 30)
            p.textSize = size
            val last = size <= minSize
            val b = StaticLayout.Builder.obtain(text, 0, text.length, p, w)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
            if (last) {
                val fm = p.fontMetrics
                val lines = max(1, (h / (fm.descent - fm.ascent)).toInt())
                b.setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
            }
            result = b.build()
            if (last || result.height <= h) break
            size -= density
        }
        return result
    }
    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        val ox = loc[0].toFloat()
        val oy = loc[1].toFloat()
        for (item in items) {
            val r = RectF(item.rect.left - ox, item.rect.top - oy, item.rect.right - ox, item.rect.bottom - oy)
            val layout = item.layout
            if (layout != null) {
                canvas.drawRoundRect(r, 4f * density, 4f * density, bgPaint)
                canvas.drawRoundRect(r, 4f * density, 4f * density, borderPaint)
                canvas.save()
                canvas.translate(r.left + pad, r.top + (r.height() - layout.height) / 2f)
                layout.draw(canvas)
                canvas.restore()
            } else if (debug) canvas.drawRect(r, outlinePaint)
        }
    }
}
