package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SearchCardRowsTest {
    private val w = SearchCardRows.WIDTH
    private val h = 1280
    private val pixels = IntArray(w * h) { -1 }

    private fun ink(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
        for (y in top until bottom) for (x in left until right step 2) pixels[y * w + x] = color
    }

    private fun card(x: Int, y: Int, priceWidth: Int) {
        ink(x + 14, y - 46, x + 246, y - 30, 0xe33421)
        ink(x + 14, y - 10, x + priceWidth, y + 11, 0xc12521)
        ink(x + priceWidth + 6, y - 9, x + 258, y + 10, 0xa0a0a0)
    }

    @Test fun separatesCountersFromDifferentPriceWidthsAfterScroll() {
        for (y in listOf(348, 758, 1168)) {
            card(0, y, 116)
            card(w / 2, y, 96)
        }
        val bands = SearchCardRows.find(pixels, h)
        assertEquals(12, bands.size)
        for (x in listOf(0, w / 2)) for (y in listOf(348, 758, 1168)) {
            val base = x + if (x == 0) 116 else 96
            val tile = bands.filter { it.left >= x && it.right <= x + w / 2 }
            val promo = tile.single { !it.sales && it.top <= y - 46 && it.bottom >= y - 30 }
            val sales = tile.single { it.sales && it.top <= y - 9 && it.bottom >= y + 10 }
            assertTrue(sales.left in base..base + 6)
            assertTrue(promo.bottom <= sales.top)
        }
    }

    @Test fun skipsHeaderAndRedBannersWithoutGreyText() {
        card(0, 120, 115)
        ink(0, 501, w, 520, 0xba2800)
        ink(20, 801, 99, 820, 0xba2800)
        assertTrue(SearchCardRows.find(pixels, h).isEmpty())
        assertTrue(SearchCardRows.find(IntArray(1), h).isEmpty())
    }
}
