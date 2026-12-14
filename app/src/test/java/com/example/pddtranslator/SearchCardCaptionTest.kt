package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SearchCardCaptionTest {
    @Test fun translatedCaptionsKeepAmountUnitAndPlus() {
        val cases = mapOf(
            "本店已拼2752" to "Купили: 2752",
            "本店已拼7033" to "Купили: 7033",
            "本店已拼4589+" to "Купили: 4589+",
            "本店已拼3.9万" to "Купили: 39 тыс.",
            "本店已拼3.8万" to "Купили: 38 тыс.",
            "本店已拼12.8万＋" to "Купили: 128 тыс.+",
            "全店总售50.9万+" to "Продано: 509 тыс.+",
            "全店总售647万+" to "Продано: 6,47 млн+",
            "全店总售8.7万" to "Продано: 87 тыс.",
            "¥ 立减15元" to "Скидка 15¥",
            "鲜立减8元" to "Скидка 8¥",
            "好评超87%同款" to "Лучше 87% аналогов",
            "好评超96％同款 ￥立减8元" to "Лучше 96% аналогов · −8 ¥",
            "即将恢复原价" to "Скоро прежняя цена",
            "3万+人好评 ↘大促直降17元" to "Хороших отзывов: 30 тыс.+ · −17 ¥",
            "1万+人好评 ¥ 立减13元" to "Хороших отзывов: 10 тыс.+ · −13 ¥"
        )
        for ((label, expected) in cases) {
            assertEquals(label, expected, SearchBadgeOcrPolicy.compactRussian(label))
            assertTrue(label, SearchBadgeClassifier.isWholeBadge(label))
            assertNotNull(label, AccessibilityTextFilter.candidate(
                "", label, "ViewGroup", "", 2, 240, 36, 2f
            ))
        }
    }

    @Test fun keepsFullCountIfOcrOutputsOneElementPerCharacter() {
        val parts = "本店已拼12.8万+".map { it.toString() }
        val runs = SearchBadgeOcrPolicy.findRuns(listOf("≈", "2191", "₸") + parts)
        assertEquals(listOf(SearchBadgeOcrPolicy.Run(3, parts.size + 2, "本店已拼12.8万+")), runs)
        assertTrue(SearchBadgeOcrPolicy.findRuns(listOf("本店已拼12", ".", "8")).isEmpty())
        assertNull(SearchBadgeOcrPolicy.compactRussian("≈ 2191 ₸ 本店已拼12.8万+"))
        assertNull(SearchBadgeOcrPolicy.compactRussian("订单详情"))
        assertNull(SearchBadgeOcrPolicy.compactRussian("立即支付15元"))
    }

    @Test fun shortVersionStillIncludesBothNumbers() {
        assertEquals("Лучше 99% · −11 ¥",
            SearchBadgeOcrPolicy.narrowRussian("Лучше 99% аналогов · −11 ¥"))
    }
}
