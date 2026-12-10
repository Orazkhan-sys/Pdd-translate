package com.example.pddtranslator

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reads the look of the ORIGINAL text from a few pixels of the screen (pure, JVM-testable):
 * background colour, text colour, size, weight and alignment. Accessibility does not expose
 * any of these. The pixels are used only for this measurement; nothing is stored or sent.
 *
 * Calibrated on Noto Sans CJK: the ink height of a line is about 1.0 x the font size, and the
 * horizontal stroke width / font size is about 0.08-0.115 for Regular and 0.125-0.18 for Bold.
 */
object StyleSampler {
    const val ALIGN_START = 0
    const val ALIGN_CENTER = 1
    const val ALIGN_END = 2

    class Style(
        val bg: Int,          // opaque ARGB
        val fg: Int,          // opaque ARGB
        val fontPx: Float,    // size of the original text in px, 0 if it could not be measured
        val bold: Boolean,
        val align: Int,
        val flat: Boolean     // the background is one flat colour: a plate of that colour is invisible
    )

    private const val MAX_SAMPLES = 60_000
    private const val INK_DISTANCE = 150      // |dR| + |dG| + |dB| from the background colour
    private const val FLAT_TOLERANCE = 28     // per-channel difference still counted as background
    private const val BOLD_RATIO = 0.12f

    private const val OPAQUE = -0x1000000

    fun contrast(bg: Int): Int {
        val r = (bg shr 16) and 255
        val g = (bg shr 8) and 255
        val b = bg and 255
        val luma = (299 * r + 587 * g + 114 * b) / 1000
        return if (luma > 140) OPAQUE or 0x1A1A1A else OPAQUE or 0xFFFFFF
    }

    fun sample(pixels: IntArray, w: Int, h: Int): Style? {
        if (w < 4 || h < 4 || pixels.size < w * h) return null
        val step = max(1, ceil(sqrt(w.toDouble() * h / MAX_SAMPLES)).toInt())
        val sw = (w + step - 1) / step
        val sh = (h + step - 1) / step
        val n = sw * sh

        // 1. Background: the most frequent colour (16 levels per channel).
        val cnt = IntArray(4096)
        val sr = LongArray(4096)
        val sg = LongArray(4096)
        val sb = LongArray(4096)
        for (y in 0 until sh) for (x in 0 until sw) {
            val c = pixels[y * step * w + x * step]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            val k = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            cnt[k]++
            sr[k] += r.toLong()
            sg[k] += g.toLong()
            sb[k] += b.toLong()
        }
        var best = 0
        for (k in 1 until 4096) if (cnt[k] > cnt[best]) best = k
        val bgR = (sr[best] / cnt[best]).toInt()
        val bgG = (sg[best] / cnt[best]).toInt()
        val bgB = (sb[best] / cnt[best]).toInt()
        val bg = OPAQUE or (bgR shl 16) or (bgG shl 8) or bgB

        // 2. Ink = pixels far from the background.
        val dist = IntArray(n)
        val ink = BooleanArray(n)
        var flatCount = 0
        var inkCount = 0
        var maxDist = 0
        for (y in 0 until sh) for (x in 0 until sw) {
            val c = pixels[y * step * w + x * step]
            val dr = abs(((c shr 16) and 255) - bgR)
            val dg = abs(((c shr 8) and 255) - bgG)
            val db = abs((c and 255) - bgB)
            if (max(dr, max(dg, db)) <= FLAT_TOLERANCE) flatCount++
            val d = dr + dg + db
            val i = y * sw + x
            dist[i] = d
            if (d > INK_DISTANCE) {
                ink[i] = true
                inkCount++
                if (d > maxDist) maxDist = d
            }
        }
        val flat = flatCount.toDouble() / n >= 0.45
        if (inkCount < max(3, n / 100)) {
            return Style(bg, contrast(bg), 0f, false, ALIGN_START, flat)
        }

        // 3. Text colour = the core of the strokes (the pixels furthest from the background).
        var fr = 0L
        var fg = 0L
        var fb = 0L
        var fc = 0
        for (y in 0 until sh) for (x in 0 until sw) {
            val i = y * sw + x
            if (ink[i] && dist[i] >= 0.8 * maxDist) {
                val c = pixels[y * step * w + x * step]
                fr += ((c shr 16) and 255).toLong()
                fg += ((c shr 8) and 255).toLong()
                fb += (c and 255).toLong()
                fc++
            }
        }
        val fgColor = if (fc == 0) contrast(bg)
        else OPAQUE or ((fr / fc).toInt() shl 16) or ((fg / fc).toInt() shl 8) or (fb / fc).toInt()

        // 4. Ink bounding box and text lines (runs of rows that contain ink).
        var minX = sw
        var maxX = -1
        val rowInk = IntArray(sh)
        for (y in 0 until sh) for (x in 0 until sw) if (ink[y * sw + x]) {
            rowInk[y]++
            if (x < minX) minX = x
            if (x > maxX) maxX = x
        }
        val raw = ArrayList<IntArray>()
        var y = 0
        while (y < sh) {
            if (rowInk[y] > 0) {
                val start = y
                while (y < sh && rowInk[y] > 0) y++
                raw.add(intArrayOf(start, y - 1))
            } else y++
        }
        val rawHeights = raw.map { it[1] - it[0] + 1 }.sorted()
        val gapTolerance = max(1, (0.10f * rawHeights[rawHeights.size / 2]).toInt())
        val lines = ArrayList<IntArray>()
        for (r in raw) {
            val last = lines.lastOrNull()
            if (last != null && r[0] - last[1] - 1 <= gapTolerance) last[1] = r[1] else lines.add(r.copyOf())
        }
        val lineHeights = lines.map { (it[1] - it[0] + 1) * step }.sorted()
        val fontPx = lineHeights[lineHeights.size / 2].toFloat().coerceIn(8f, 160f)

        // 5. Alignment (only meaningful for a single line).
        val left = minX * step
        val right = (w - 1) - maxX * step
        val align = when {
            lines.size > 1 -> ALIGN_START
            left < 0.04 * w && right < 0.04 * w -> ALIGN_START
            abs(left - right) <= 0.08 * w -> ALIGN_CENTER
            left < right -> ALIGN_START
            else -> ALIGN_END
        }

        // 6. Weight from the stroke width (needs full resolution).
        var bold = false
        if (step == 1) {
            val lengths = ArrayList<Int>()
            val limit = (0.45f * fontPx).toInt()
            for (yy in 0 until sh) {
                var x = minX
                while (x <= maxX) {
                    if (ink[yy * sw + x]) {
                        val s = x
                        while (x <= maxX && ink[yy * sw + x]) x++
                        if (x - s <= limit) lengths.add(x - s)
                    } else x++
                }
            }
            if (lengths.size >= 8) {
                lengths.sort()
                bold = lengths[lengths.size / 2] / fontPx >= BOLD_RATIO
            }
        }
        return Style(bg, fgColor, fontPx, bold, align, flat)
    }
}
