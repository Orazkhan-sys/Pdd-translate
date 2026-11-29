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
        // Reuse StaticLayout for labels unchanged by asynchronous ML Kit results.
        val previous = items.associateBy { Pair(it.rect, it.text) }
        for (item in list) {
            item.layout = previous[Pair(item.rect, item.text)]?.layout
                ?: item.text?.let { fit(it, item.rect) }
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

    private fun fit(text: String, rect: Rect): StaticLayout {
        val width = max(1, rect.width() - (2f * pad).toInt())
        val height = rect.height()
        var size = min(height * 0.75f, 18f * density)
        val minSize = 9f * density
        var result: StaticLayout
        while (true) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.rgb(30, 30, 30)
            paint.textSize = size
            val last = size <= minSize
            val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
            if (last) {
                val fm = paint.fontMetrics
                val lines = max(1, (height / (fm.descent - fm.ascent)).toInt())
                builder.setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
            }
            result = builder.build()
            if (last || result.height <= height) break
            size -= density
        }
        return result
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        val dx = loc[0].toFloat()
        val dy = loc[1].toFloat()
        for (item in items) {
            val rect = RectF(
                item.rect.left - dx, item.rect.top - dy,
                item.rect.right - dx, item.rect.bottom - dy
            )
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
