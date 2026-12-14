package com.example.pddtranslator

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.TextRecognition

/**
 * Opt-in, on-device OCR for a small whitelist of search-result commerce badges.
 * The image is processed in memory and recycled after the ML Kit task finishes.
 * This class never writes screenshots or recognized strings to disk or logs.
 */
class SearchBadgeOcr {
    data class Found(val rect: Rect, val source: String)
    data class Result(
        val found: List<Found>,
        val chineseLines: Int,
        val patternMatches: Int,
        val brightMatches: Int
    )
    private val client = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    /**
     * Look for light metadata rows under product photos. This avoids placing
     * text over arbitrary artwork and excludes a large proportion of images.
     */
    private fun brightBackground(bitmap: Bitmap, r: Rect, density: Float): Boolean {
        val gap = (4f * density).toInt().coerceAtLeast(2)
        if (r.top - gap < 0 || r.bottom + gap >= bitmap.height) return false
        var bright = 0
        var checked = 0
        for (i in 0 until 10) {
            val x = (r.left + (i + 1) * r.width() / 11).coerceIn(0, bitmap.width - 1)
            for (y in listOf(r.top - gap, r.bottom + gap)) {
                val c = bitmap.getPixel(x, y)
                val rr = (c shr 16) and 255
                val gg = (c shr 8) and 255
                val bb = c and 255
                if (rr >= 223 && gg >= 223 && bb >= 223 &&
                    maxOf(rr, gg, bb) - minOf(rr, gg, bb) < 35) bright++
                checked++
            }
        }
        return bright >= checked * 7 / 10
    }

    fun scan(bitmap: Bitmap, density: Float, callback: (Result) -> Unit) {
        try {
            val task = client.process(InputImage.fromBitmap(bitmap, 0))
            task.addOnSuccessListener { result ->
                val found = ArrayList<Found>()
                val seen = HashSet<String>()
                var chineseLines = 0
                var matched = 0
                var bright = 0
                for (block in result.textBlocks) for (line in block.lines) {
                    if (Glossary.hasCjk(line.text)) chineseLines++
                    val box = line.boundingBox ?: continue
                    val translation = SearchBadgeOcrPolicy.translationFor(line.text) ?: continue
                    if (translation.isBlank()) continue
                    matched++
                    if (!SearchBadgeOcrPolicy.isMetadataSized(box.left, box.top, box.right,
                            box.bottom, bitmap.width, bitmap.height, density)) continue
                    if (!brightBackground(bitmap, box, density)) continue
                    bright++
                    val source = SearchBadgeOcrPolicy.normalize(line.text)
                    val key = box.left / 4 to box.top / 4
                    if (!seen.add("$key:$source")) continue
                    found.add(Found(Rect(box), source))
                    if (found.size >= 30) break
                }
                callback(Result(found, chineseLines, matched, bright))
            }.addOnFailureListener {
                callback(Result(emptyList(), 0, 0, 0))
            }.addOnCompleteListener {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            bitmap.recycle()
            callback(Result(emptyList(), 0, 0, 0))
        }
    }

    fun close() {
        client.close()
    }
}
