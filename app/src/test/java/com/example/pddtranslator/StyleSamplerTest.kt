package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class StyleSamplerTest {
    private class Canvas(val w: Int, val h: Int, bg: Int) {
        val px = IntArray(w * h) { bg }
        fun rect(x1: Int, y1: Int, x2: Int, y2: Int, c: Int) {
            for (y in y1 until y2) for (x in x1 until x2) px[y * w + x] = c
        }
        /** Glyph-like text: [n] boxes of em x em with a thin gap, strokes of [stroke] px. */
        fun text(x: Int, y: Int, em: Int, n: Int, c: Int, stroke: Int) {
            for (i in 0 until n) {
                val gx = x + i * (em + em / 6)
                rect(gx, y, gx + em, y + stroke, c)                       // top bar
                rect(gx, y + em - stroke, gx + em, y + em, c)             // bottom bar
                rect(gx + em / 2 - stroke / 2, y, gx + em / 2 + (stroke + 1) / 2, y + em, c) // stem
            }
        }
    }

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF202020.toInt()
    private val brown = 0xFF5A3A1E.toInt()

    private fun rgb(c: Int) = intArrayOf((c shr 16) and 255, (c shr 8) and 255, c and 255)
    private fun near(a: Int, b: Int, tol: Int = 12) = rgb(a).zip(rgb(b)).all { (x, y) -> Math.abs(x - y) <= tol }

    @Test fun darkTextOnWhiteStartAligned() {
        val c = Canvas(300, 60, white)
        c.text(8, 18, 24, 4, black, 3)
        val s = StyleSampler.sample(c.px, c.w, c.h)!!
        assertTrue(s.flat)
        assertTrue(near(s.bg, white))
        assertTrue(near(s.fg, black))
        assertEquals(StyleSampler.ALIGN_START, s.align)
        assertEquals(24f, s.fontPx, 3f)
    }

    @Test fun whiteTextOnABrownBadgeCentered() {
        val c = Canvas(200, 50, brown)
        c.text(60, 13, 24, 3, white, 3)   // 3 glyphs = 80 px wide, centred in a 200 px badge
        val s = StyleSampler.sample(c.px, c.w, c.h)!!
        assertTrue(s.flat)
        assertTrue(near(s.bg, brown))
        assertTrue(near(s.fg, white))
        assertEquals(StyleSampler.ALIGN_CENTER, s.align)
    }

    @Test fun rightAlignedText() {
        val c = Canvas(300, 60, white)
        c.text(160, 18, 24, 4, black, 3)  // ends at the right edge
        assertEquals(StyleSampler.ALIGN_END, StyleSampler.sample(c.px, c.w, c.h)!!.align)
    }

    @Test fun twoLinesAreStartAlignedAndMeasuredPerLine() {
        val c = Canvas(300, 100, white)
        c.text(8, 10, 24, 5, black, 3)
        c.text(8, 56, 24, 5, black, 3)
        val s = StyleSampler.sample(c.px, c.w, c.h)!!
        assertEquals(StyleSampler.ALIGN_START, s.align)
        assertEquals(24f, s.fontPx, 3f)
    }

    @Test fun thickStrokesAreBoldThinAreNot() {
        val thin = Canvas(300, 60, white).also { it.text(8, 18, 24, 4, black, 2) }
        val thick = Canvas(300, 60, white).also { it.text(8, 18, 24, 4, black, 5) }
        assertFalse(StyleSampler.sample(thin.px, thin.w, thin.h)!!.bold)
        assertTrue(StyleSampler.sample(thick.px, thick.w, thick.h)!!.bold)
    }

    @Test fun aPhotoBackgroundIsNotFlat() {
        val rnd = java.util.Random(7)
        val px = IntArray(200 * 50) { 0xFF000000.toInt() or rnd.nextInt(0xFFFFFF) }
        assertFalse(StyleSampler.sample(px, 200, 50)!!.flat)
    }

    @Test fun noTextGivesAContrastingColour() {
        val dark = Canvas(120, 40, brown)
        val s = StyleSampler.sample(dark.px, dark.w, dark.h)!!
        assertEquals(0f, s.fontPx, 0f)
        assertTrue(near(s.fg, white))
        val light = Canvas(120, 40, white)
        assertTrue(near(StyleSampler.sample(light.px, light.w, light.h)!!.fg, black, 40))
    }

    @Test fun tooSmallRegionsAreRejected() {
        assertNull(StyleSampler.sample(IntArray(9), 3, 3))
    }
}
