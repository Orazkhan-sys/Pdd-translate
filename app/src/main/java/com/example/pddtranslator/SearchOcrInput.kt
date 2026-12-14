package com.example.pddtranslator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.roundToInt

/** One on-device recognition request, with isolated lines on supported result grids. */
internal class SearchOcrInput private constructor(
    val image: Bitmap,
    private val tiles: List<Tile>,
    private val obstruction: Rect? = null
) {
    private class Tile(val input: Rect, val screen: Rect, val sales: Boolean)
    val counterRows get() = tiles.count { it.sales }

    /** An identifier is valid only on this sheet. Never match cards by screen position. */
    fun tileIndex(box: Rect): Int = tiles.indexOfFirst { it.input.contains(box.centerX(), box.centerY()) }

    /** Broader translation is restricted to a single identified metadata strip. */
    fun bandFor(box: Rect): SearchCaption.Band {
        val tile = tiles.getOrNull(tileIndex(box)) ?: return SearchCaption.Band.UNVERIFIED
        if (box.top < tile.input.top - 8 || box.bottom > tile.input.bottom + 8 ||
            box.left < tile.input.left - 8 || box.right > tile.input.right + 8) {
            return SearchCaption.Band.UNVERIFIED
        }
        return if (tile.sales) SearchCaption.Band.SALES else SearchCaption.Band.PROMO
    }

    /** Restore exact screen coordinates, without extrapolating into a neighbouring price. */
    fun screenRect(box: Rect, sales: Boolean? = null): Rect? {
        fun blocked(r: Rect) = obstruction != null && Rect.intersects(obstruction, r)
        if (tiles.isEmpty()) return Rect(box).takeUnless { blocked(it) }
        val tile = tiles.getOrNull(tileIndex(box)) ?: return null
        if (sales != null && tile.sales != sales) return null
        val src = tile.input
        val dst = tile.screen
        fun x(value: Int) = dst.left + ((value - src.left) * dst.width().toFloat() / src.width()).roundToInt()
        fun y(value: Int) = dst.top + ((value - src.top) * dst.height().toFloat() / src.height()).roundToInt()
        val result = Rect(x(box.left), y(box.top), x(box.right), y(box.bottom))
        if (!result.intersect(dst)) return null
        // Even if OCR returned only the visible prefix, check the entire number area.
        val row = if (tile.sales) Rect(dst.left, result.top, dst.right, result.bottom) else result
        return result.takeUnless { blocked(row) }
    }

    companion object {
        private const val STRIDE = 116
        private const val PAD = 22

        fun prepare(source: Bitmap): SearchOcrInput {
            val w = SearchCardRows.WIDTH
            val h = (source.height.toFloat() * w / source.width).roundToInt()
            if (h !in w..3 * w) return SearchOcrInput(source, emptyList())
            val preview = Bitmap.createScaledBitmap(source, w, h, true)
            val pixels = IntArray(w * h)
            try {
                preview.getPixels(pixels, 0, w, 0, 0, w, h)
            } finally {
                if (preview !== source) preview.recycle()
            }
            val obstruction = SearchCardRows.topButton(pixels, h)?.let {
                Rect((it.x - 30) * source.width / w, (it.y - 30) * source.height / h,
                    (it.x + 30) * source.width / w, (it.y + 30) * source.height / h)
            }
            val bands = SearchCardRows.find(pixels, h)
            // A single ambiguous match need not be a product grid. Retain the
            // original full-frame reader on other layouts and sparse pages.
            if (bands.count { it.sales } < 2) return SearchOcrInput(source, emptyList(), obstruction)

            val tiles = bands.mapIndexed { index, b ->
                val top = index * STRIDE + PAD
                val area = Rect(PAD, top, PAD + 2 * (b.right - b.left), top + 2 * (b.bottom - b.top))
                val screen = Rect(b.left * source.width / w, b.top * source.height / h,
                    b.right * source.width / w, b.bottom * source.height / h)
                Tile(area, screen, b.sales)
            }
            val sheet = Bitmap.createBitmap(w + PAD * 2, STRIDE * tiles.size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)
            // Green improves red lettering. Include blue on promo rows for
            // the green pay-later badge. Keep the grey counter filter unchanged.
            fun ink(gain: Float, blueShare: Float = 0f): Paint {
                val bias = 255f - 238f * gain
                val blue = gain * blueShare
                val green = gain - blue
                return Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(floatArrayOf(
                        0f, green, blue, 0f, bias,
                        0f, green, blue, 0f, bias,
                        0f, green, blue, 0f, bias,
                        0f, 0f, 0f, 1f, 0f
                    ))
                }
            }
            val grey = ink(2.65f)
            val promo = ink(1.35f, 0.65f)
            val erase = Paint().apply { color = Color.WHITE }
            for ((index, tile) in tiles.withIndex()) {
                canvas.drawBitmap(source, tile.screen, tile.input, if (tile.sales) grey else promo)
                val band = bands[index]
                val icon = SearchCardRows.iconCenter(pixels, band)
                if (icon >= 0) {
                    val x = tile.input.left + 2 * (icon - band.left)
                    canvas.drawRect((x - 20).toFloat(), tile.input.top.toFloat(),
                        (x + 20).toFloat(), tile.input.bottom.toFloat(), erase)
                }
            }
            return SearchOcrInput(sheet, tiles, obstruction)
        }
    }
}
