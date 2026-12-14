package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBadgeOcrPolicyTest {
    @Test fun recognizesOnlySearchResultsAndNotCheckout() {
        assertTrue(SearchBadgeOcrPolicy.isSearchPage(
            listOf("商品", "销量", "价格", "筛选")
        ))
        assertTrue(SearchBadgeOcrPolicy.isSearchPage(
            listOf("Товар", "Актуальность", "Продажи", "Цена")
        ))
        assertFalse(SearchBadgeOcrPolicy.isSearchPage(
            listOf("订单详情", "付款方式", "收货地址", "¥218")
        ))
        assertFalse(SearchBadgeOcrPolicy.isSearchPage(
            listOf("商品详情", "商品评价", "立即购买")
        ))
    }

    @Test fun chineseBadgesFromThreeSearchScreensHaveCompactTranslations() {
        assertEquals("Лучше 99% аналогов",
            SearchBadgeOcrPolicy.compactRussian("好评超99%同款"))
        assertEquals("Лучше 91% аналогов · −1 ¥",
            SearchBadgeOcrPolicy.compactRussian("好评超91%同款 立减1元"))
        assertEquals("Лучше 91% аналогов · −1 ¥",
            SearchBadgeOcrPolicy.compactRussian("好评超91%同款 ¥ 立减1元"))
        assertEquals("Лучше 99% аналогов · Цена скоро вырастет",
            SearchBadgeOcrPolicy.compactRussian("好评超99%同款 即将恢复原价"))
        assertEquals("Хороших отзывов: 30 тыс.+",
            SearchBadgeOcrPolicy.compactRussian("3万+人好评"))
        assertEquals("Купили: 677 тыс.+",
            SearchBadgeOcrPolicy.compactRussian("本店已拼67.7万+"))
        assertEquals("До отправки — быстрый возврат",
            SearchBadgeOcrPolicy.compactRussian("未发货可秒退"))
    }

    @Test fun ignoresPhotoAndUnrelatedTextEvenIfChinese() {
        for (s in listOf(
            "潜水装备", "漫画", "全干式潜水套装", "收货地址", "付款方式",
            "立即购买", "优惠商品详情", "JUNHAIINS"
        )) assertNull("not a known metadata caption: " + s,
            SearchBadgeOcrPolicy.compactRussian(s))
    }

    @Test fun metadataGeometryExcludesHeaderPhotosAndTinyNoise() {
        assertTrue(SearchBadgeOcrPolicy.isMetadataSized(
            25, 900, 228, 925, 832, 1800, 2f
        ))
        assertFalse(SearchBadgeOcrPolicy.isMetadataSized(
            25, 100, 228, 125, 832, 1800, 2f
        ))
        assertFalse(SearchBadgeOcrPolicy.isMetadataSized(
            0, 900, 800, 1350, 832, 1800, 2f
        ))
        assertFalse(SearchBadgeOcrPolicy.isMetadataSized(
            1, 900, 3, 925, 832, 1800, 2f
        ))
    }
}
