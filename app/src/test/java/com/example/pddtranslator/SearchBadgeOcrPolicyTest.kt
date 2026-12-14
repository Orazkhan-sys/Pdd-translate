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
        assertEquals("Возврат до отправки",
            SearchBadgeOcrPolicy.compactRussian("未发货可秒退"))
    }

    @Test fun recognizesSplitAndStandaloneSearchBadges() {
        assertEquals(
            listOf(SearchBadgeOcrPolicy.Run(0, 5, "好评超87%同款立减15元")),
            SearchBadgeOcrPolicy.findRuns(
                listOf("好评超", "87%", "同款", "¥", "立减", "15元")
            )
        )
        assertEquals(
            listOf(
                SearchBadgeOcrPolicy.Run(1, 2, "好评超96%同款"),
                SearchBadgeOcrPolicy.Run(3, 4, "立减8元")
            ),
            SearchBadgeOcrPolicy.findRuns(
                listOf("广告", "好评超", "96%同款", "立减", "8元")
            )
        )
        assertEquals("Скидка 15¥",
            SearchBadgeOcrPolicy.compactRussian("¥ 立减15元"))
        assertEquals("Купили: 2752",
            SearchBadgeOcrPolicy.compactRussian("本店已拼2752"))
    }

    @Test fun searchPageHeaderVariantsDoNotTriggerCheckoutOrProductDetails() {
        assertTrue(SearchBadgeOcrPolicy.isSearchPage(
            listOf("Товар ▼", "Актуальность ▼", "Продажи", "Цена")
        ))
        assertTrue(SearchBadgeOcrPolicy.isSearchPage(
            listOf("商品▾", "综合", "销量", "价格")
        ))
        assertFalse(SearchBadgeOcrPolicy.isSearchPage(
            listOf("商品详情", "价格", "品牌", "支付方式")
        ))
        assertFalse(SearchBadgeOcrPolicy.isSearchPage(
            listOf("Товар", "Цена с купоном", "Покупка", "Возврат")
        ))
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
