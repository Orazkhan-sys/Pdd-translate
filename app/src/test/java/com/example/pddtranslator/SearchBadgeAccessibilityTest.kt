package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBadgeAccessibilityTest {
    private fun candidate(text: String = "", desc: String = "", children: Int = 0,
                          width: Int = 300, height: Int = 36, cls: String = "ViewGroup"): String? =
        AccessibilityTextFilter.candidate(text, desc, cls, "", children, width, height, 2f)

    @Test fun chineseBadgesFromSearchScreenshotAreKnown() {
        assertTrue(SearchBadgeClassifier.isWholeBadge("好评超99%同款 即将恢复原价"))
        assertTrue(SearchBadgeClassifier.isWholeBadge("好评超91%同款 立减4元"))
        assertTrue(SearchBadgeClassifier.isWholeBadge("好评超99%同款 鲜立减24元"))
        assertTrue(SearchBadgeClassifier.isWholeBadge("本店已拼3.7万"))
        assertTrue(SearchBadgeClassifier.isWholeBadge("本店已拼12.8万+"))
        assertEquals("Оценки лучше, чем у 99% аналогов · Скоро прежняя цена",
            Glossary.translate("好评超99%同款 即将恢复原价"))
    }

    @Test fun smallBadgeParentDescriptionIsAccepted() {
        val badge = "好评超99%同款 即将恢复原价"
        assertEquals(badge, candidate(desc = badge, children = 2))
        assertEquals(badge, candidate(text = badge, children = 0))
        assertEquals(badge, candidate(desc = badge, children = 0))
    }

    @Test fun cardImagesAndGenericParentDescriptionsAreNeverTurnedIntoFloatingText() {
        val badge = "好评超99%同款 即将恢复原价"
        assertNull(candidate(desc = badge, children = 4, width = 700, height = 450))
        assertNull(candidate(desc = "商品风格图1", children = 2))
        assertNull(candidate(desc = "This is a product card", children = 3))
        assertNull(candidate(desc = badge, children = 0, cls = "ImageView"))
        assertFalse(SearchBadgeClassifier.isWholeBadge("商品风格图1"))
        assertFalse(SearchBadgeClassifier.isWholeBadge("好评超99%同款 立即购买购物车"))
    }
}
