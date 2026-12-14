package com.example.pddtranslator

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.TextRecognition

/**
 * On-device and opt-in: only commerce metadata on light product-card backgrounds.
 * A complete screenshot is read temporarily by ML Kit, but no image or source
 * text is persisted or sent to a server.
 */
class SearchBadgeOcr {
    data class Found(val rect: Rect, val source: String)
    data class Result(
        val found: List<Found>,
        val chineseLines: Int,
        val patternMatches: Int,
        val brightMatches: Int,
        val unmatchedRects: List<Rect> = emptyList()
    )

    private val client = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    private fun onLightMetadata(bitmap: Bitmap, r: Rect, density: Float): Boolean {
        val gap = (3f * density).toInt().coerceAtLeast(2)
        if (r.top - gap < 0 || r.bottom + gap >= bitmap.height) return false
        var good = 0
        var total = 0
        for (i in 0 until 12) {
            val x = (r.left + (i + 1) * r.width() / 13).coerceIn(0, bitmap.width - 1)
            for (y in listOf(r.top - gap, r.bottom + gap)) {
                val c = bitmap.getPixel(x, y)
                val red = (c shr 16) and 255
                val green = (c shr 8) and 255
                val blue = c and 255
                // Near-white, pale-grey and pale-pink card metadata rows.
                if (minOf(red, green, blue) >= 204 &&
                    maxOf(red, green, blue) - minOf(red, green, blue) < 50) good++
                total++
            }
        }
        return good * 10 >= total * 7
    }

    fun scan(bitmap: Bitmap, density: Float, callback: (Result) -> Unit) {
        try {
            client.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { recognized ->
                    val found = ArrayList<Found>()
                    val unmatched = ArrayList<Rect>()
                    val seen = HashSet<String>()
                    var chineseLines = 0
                    var matched = 0
                    var lightMatches = 0

                    for (block in recognized.textBlocks) for (line in block.lines) {
                        if (Glossary.hasCjk(line.text)) chineseLines++
                        val parts = line.elements.filter { it.boundingBox != null }
                        val candidates = ArrayList<Found>()

                        if (parts.isNotEmpty()) {
                            val runs = SearchBadgeOcrPolicy.findRuns(parts.map { it.text })
                            for (run in runs) {
                                val region = Rect(parts[run.first].boundingBox!!)
                                for (index in run.first + 1..run.last) {
                                    region.union(parts[index].boundingBox!!)
                                }
                                candidates.add(Found(region, run.source))
                            }
                        }
                        // Some Pinduoduo fonts are returned as one Text.Line but
                        // broken into no Text.Elements; keep a whole-line fallback.
                        if (candidates.isEmpty()) {
                            val rectangle = line.boundingBox
                            if (rectangle != null &&
                                SearchBadgeOcrPolicy.translationFor(line.text) != null) {
                                candidates.add(Found(Rect(rectangle),
                                    SearchBadgeOcrPolicy.normalize(line.text)))
                            }
                        }

                        if (candidates.isEmpty()) {
                            val raw = line.boundingBox
                            if (raw != null && Glossary.hasCjk(line.text) &&
                                SearchBadgeOcrPolicy.isMetadataSized(
                                    raw.left, raw.top, raw.right, raw.bottom,
                                    bitmap.width, bitmap.height, density) &&
                                onLightMetadata(bitmap, raw, density) &&
                                unmatched.size < 40) unmatched.add(Rect(raw))
                        }

                        for (candidate in candidates) {
                            matched++
                            val r = candidate.rect
                            if (!SearchBadgeOcrPolicy.isMetadataSized(
                                    r.left, r.top, r.right, r.bottom,
                                    bitmap.width, bitmap.height, density)) continue
                            // Do not let a long OCR line cross the two product columns.
                            val half = bitmap.width / 2
                            if (r.left < half && r.right > half) continue
                            if (!onLightMetadata(bitmap, r, density)) continue
                            lightMatches++
                            val key = "${r.left / 4}:${r.top / 4}:${candidate.source}"
                            if (seen.add(key)) found.add(candidate)
                            if (found.size >= 32) break
                        }
                    }
                    callback(Result(found, chineseLines, matched, lightMatches, unmatched))
                }
                .addOnFailureListener {
                    callback(Result(emptyList(), 0, 0, 0))
                }
                .addOnCompleteListener { bitmap.recycle() }
        } catch (_: Exception) {
            bitmap.recycle()
            callback(Result(emptyList(), 0, 0, 0))
        }
    }

    fun close() {
        client.close()
    }
}
