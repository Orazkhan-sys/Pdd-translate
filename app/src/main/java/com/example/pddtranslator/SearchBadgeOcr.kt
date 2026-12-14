package com.example.pddtranslator

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.util.concurrent.Executors

/** Opt-in search OCR. Pixel work and ML Kit never block Accessibility's tree walker. */
internal class SearchBadgeOcr {
    data class Found(val rect: Rect, val caption: SearchCaption, val style: StyleSampler.Style?)
    data class Result(
        val found: List<Found>,
        val chineseLines: Int,
        val patternMatches: Int,
        val brightMatches: Int,
        val unmatchedRects: List<Rect>,
        val counterRows: Int
    )

    private val client = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun onLightMetadata(bitmap: Bitmap, r: Rect, density: Float): Boolean {
        val gap = (3f * density).toInt().coerceAtLeast(2)
        if (r.top - gap < 0 || r.bottom + gap >= bitmap.height) return false
        var good = 0
        for (i in 1..12) {
            val x = (r.left + i * r.width() / 13).coerceIn(0, bitmap.width - 1)
            for (y in listOf(r.top - gap, r.bottom + gap)) {
                val c = bitmap.getPixel(x, y)
                val red = (c shr 16) and 255
                val green = (c shr 8) and 255
                val blue = c and 255
                if (minOf(red, green, blue) >= 204 &&
                    maxOf(red, green, blue) - minOf(red, green, blue) < 50) good++
            }
        }
        return good >= 17
    }

    /** Null means recognition failed, distinct from a successful scan with no matches. */
    fun scan(bitmap: Bitmap, density: Float, useStyles: Boolean, callback: (Result?) -> Unit) {
        worker.execute {
            val result = try {
                val input = SearchOcrInput.prepare(bitmap)
                try {
                    val recognized = Tasks.await(client.process(InputImage.fromBitmap(input.image, 0)))
                    collect(bitmap, density, input, recognized, useStyles)
                } finally {
                    if (input.image !== bitmap) input.image.recycle()
                }
            } catch (_: Exception) {
                null
            } finally {
                bitmap.recycle()
            }
            main.post { callback(result) }
        }
    }

    private fun collect(bitmap: Bitmap, density: Float, input: SearchOcrInput, text: Text,
                        useStyles: Boolean): Result {
        val found = ArrayList<Found>()
        val unmatched = ArrayList<Rect>()
        val lines = text.textBlocks.flatMap { it.lines }
        val chineseLines = lines.count { Glossary.hasCjk(it.text) }
        var matched = 0
        var lightMatches = 0
        val half = bitmap.width / 2
        fun eligible(r: Rect) = !(r.left < half && r.right > half) &&
            SearchBadgeOcrPolicy.isMetadataSized(r.left, r.top, r.right, r.bottom,
                bitmap.width, bitmap.height, density) && onLightMetadata(bitmap, r, density)

        fun accept(area: Rect, parsed: SearchCaption?): Boolean {
            val caption = parsed ?: return false
            matched++
            val r = input.screenRect(area, caption.sales) ?: return false
            if (!eligible(r)) return false
            lightMatches++
            if (found.none { it.caption.source == caption.source && Rect.intersects(it.rect, r) }) {
                // Sample from the same frame. A separate style request never includes OCR boxes.
                val style = if (useStyles && r.width().toLong() * r.height() <= 180_000L) {
                    val pixels = IntArray(r.width() * r.height())
                    bitmap.getPixels(pixels, 0, r.width(), r.left, r.top, r.width(), r.height())
                    StyleSampler.sample(pixels, r.width(), r.height())
                } else null
                found.add(Found(r, caption, style))
            }
            return true
        }

        fun markUnmatched(area: Rect) {
            if (unmatched.size >= 40) return
            input.screenRect(area)?.takeIf { eligible(it) }?.let { unmatched.add(it) }
        }

        // ML Kit can split one strip across blocks. Reassemble only within
        // the same tile, in screen order, before considering individual lines.
        val groups = lines.groupBy { line -> line.boundingBox?.let(input::tileIndex) ?: -1 }
        for ((tile, group) in groups) {
            if (found.size >= 32) break
            if (tile >= 0 && group.size > 1) {
                val sorted = group.sortedBy { it.boundingBox!!.left }
                val row = Rect(sorted.first().boundingBox!!)
                for (line in sorted.drop(1)) row.union(line.boundingBox!!)
                val band = input.bandFor(row)
                val aligned = sorted.zipWithNext().all { (a, b) ->
                    val left = a.boundingBox!!
                    val right = b.boundingBox!!
                    left.right <= right.left + 4 && left.top < right.bottom && right.top < left.bottom
                }
                if (aligned && accept(row, SearchCaption.joinRow(sorted.map { it.text }, band))) continue
                if (band == SearchCaption.Band.SALES) {
                    // A prefix such as 本店已拼13 must not hide a detached ".2万+".
                    markUnmatched(row)
                    continue
                }
            }
            for (line in group) {
                if (found.size >= 32) break
                if (!Glossary.hasCjk(line.text)) continue
                val area = line.boundingBox
                val band = area?.let(input::bandFor) ?: SearchCaption.Band.UNVERIFIED
                if (area != null && accept(area, SearchCaption.read(line.text, band))) continue

                var accepted = false
                if (band != SearchCaption.Band.SALES) {
                    val parts = line.elements.filter { it.boundingBox != null }
                    for (run in SearchBadgeOcrPolicy.findRuns(parts.map { it.text })) {
                        val region = Rect(parts[run.first].boundingBox!!)
                        for (index in run.first + 1..run.last) region.union(parts[index].boundingBox!!)
                        if (accept(region, SearchCaption.read(run.source, input.bandFor(region)))) accepted = true
                        if (found.size >= 32) break
                    }
                }
                if (!accepted && area != null) markUnmatched(area)
            }
        }
        return Result(found, chineseLines, matched, lightMatches, unmatched, input.counterRows)
    }

    fun close() {
        // Let a pending recognition finish and recycle both bitmaps before closing ML Kit.
        worker.execute { client.close() }
        worker.shutdown()
    }
}
