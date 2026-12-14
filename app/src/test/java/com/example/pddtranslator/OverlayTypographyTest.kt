package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTypographyTest {
    @Test fun reviewSentencesUseSameReadableFont() {
        val first = "Этот ролл бумаги из Либанга абсолютно"
        val second = "Фантастический! Это сделано из густой высококачественной древесины"
        assertTrue(OverlayTypography.isParagraph(first, 550, 85, 2f))
        assertTrue(OverlayTypography.isParagraph(second, 550, 85, 2f))
        assertEquals(28f, OverlayTypography.paragraphFontPx(2f), 0.01f)
    }

    @Test fun badgesAndSmallLabelsKeepCompactSizing() {
        assertFalse(OverlayTypography.isParagraph("26K+ Sold", 250, 45, 2f))
        assertFalse(OverlayTypography.isParagraph("Очень длинная торговая плашка с большим текстом", 110, 45, 2f))
        assertFalse(OverlayTypography.isParagraph("Очень длинная торговая плашка с большим текстом", 550, 10, 2f))
    }
}
