package com.example.pddtranslator

import com.example.pddtranslator.SearchCaption.Band
import org.junit.Assert.*
import org.junit.Test

/** Exercise the OCR → dictionary/queue → validated cache → repaint path without Android. */
class SearchCaptionTest {
    private fun read(text: String, band: Band = Band.PROMO) =
        requireNotNull(SearchCaption.read(text, band)) { text }

    @Test fun knownVideoLabelsDoNotNeedTheModel() {
        val promos = mapOf(
            "¥ 立减15元" to "Скидка 15¥",
            "仅剩16件" to "Осталось всего 16 шт.",
            "好评超95%同款 ⏰ 仅剩16件" to "Лучше 95% аналогов · Осталось всего 16 шт.",
            "24小时发货 未发货可秒退" to "Отправка за 24 ч · Возврат до отправки",
            "好评超98%同款 即将恢复原价" to "Лучше 98% аналогов · Цена скоро вырастет"
        )
        for ((source, expected) in promos) {
            val label = read(source)
            assertTrue(source, label.modelInputs.isEmpty())
            assertEquals(expected, label.render { error("Unnecessary model query") })
        }
        for ((text, expected) in mapOf(
            "本店已拼4589" to "Купили: 4589",
            "本店己拼３．９万" to "Купили: 39 тыс.",
            "本店已拼12.8万+" to "Купили: 128 тыс.+",
            "全店总售647万+" to "Продано: 6,47 млн+"
        )) assertEquals(expected, read(text, Band.SALES).render { error("Unexpected lookup") })
    }

    @Test fun sameBadgeAfterScrollUsesOneWordingDespiteIconsAndDifferentSplits() {
        val cases = listOf(
            "−10 ¥ · Скоро дороже" to listOf("¥ 立减10元 即将恢复原价", "8立减10元即将恢复原价",
                "Ｓ立减１０元 · 即將恢復原價", "立减10元即将恢复原价"),
            "Лучше 95% · Осталось 15 шт." to listOf("好评超95%同款 ⏰ 仅剩15件",
                "好评率超９５％同款 0仅剩１５件", "好评超95%同款仅剩15件"),
            "Лучше 94% · −5 ¥" to listOf("好评超94%同款 ¥ 立减5元", "好評超94%同款8立减5元"),
            "Лучше 99% · Скоро дороже" to listOf("好评超99%同款 即将恢复原价",
                "好评超99%同款·即将恢复原价"),
            "Оплата потом" to listOf("先用后付", "先用 后付")
        )
        for ((expected, variants) in cases) {
            val canonical = read(variants.first()).source
            for (input in variants) {
                val label = read(input)
                assertEquals(input, canonical, label.source)
                assertTrue(input, label.modelInputs.isEmpty())
                assertEquals(input, expected, label.display { error("Unexpected model lookup") })
            }
            val split = SearchCaption.joinRow(canonical.map { it.toString() }, Band.PROMO)
            assertEquals(expected, split?.display { error("Unexpected model lookup") })
            val accessible = requireNotNull(SearchBadgeOcrPolicy.compactRussian(canonical))
            assertEquals(expected, SearchBadgeOcrPolicy.narrowRussian(accessible))
        }
    }

    @Test fun salesFragmentsKeepTheDecimalUnitAndPlusWithoutGuessingLostDigits() {
        val split = SearchCaption.joinRow(listOf("本店己拚13", ".", "2", "万", "＋"), Band.SALES)
        assertEquals("Купили: 132 тыс.+", split?.display { error("Unexpected model lookup") })
        assertEquals("Купили: 85 тыс.", read("本店已拼8.5万", Band.SALES).display { null })
        assertEquals("Купили: 15+", read("本店已拼15+", Band.SALES).display { null })
        for (s in listOf("本店8.5万", "本店已拼13.2", "本店已拼13.", "本店已拼", "全店总售")) {
            assertNull(s, SearchCaption.read(s, Band.SALES))
        }
        assertNull(SearchCaption.joinRow(listOf("本店已拼13", ".2"), Band.SALES))
        assertNull(SearchCaption.joinRow(listOf("本店已拼13", ".2万+"), Band.UNVERIFIED))
        assertNull(SearchCaption.joinRow(listOf("本店已拼13", "本店已拼15"), Band.SALES))
    }

    @Test fun iconCleanupDoesNotRemoveAConditionOrOpenFullFrameTranslation() {
        assertEquals("满8立减2元", read("满8立减2元").source)
        assertEquals("首件立减5元", read("首件立减5元").source)
        assertEquals("−8 ¥", read("立减8元").display { null })
        assertNull(SearchCaption.read("8立减10元", Band.UNVERIFIED))
        assertNull(SearchCaption.joinRow(listOf("新品", "抢购"), Band.PROMO))
        assertEquals("−7 ¥ · Скоро дороже",
            SearchCaption.joinRow(listOf("立减7元", "即将恢复原价"), Band.PROMO)?.display { null })
    }

    @Test fun previouslyUnlistedPromoRepaintsFromCacheAfterTheModelCompletes() {
        val label = read("新品限时抢购")
        assertEquals(listOf("新品限时抢购"), label.modelInputs)
        assertEquals(TranslationRouter.Source.CHINESE, TranslationRouter.source(label.modelInputs.single()))
        val memory = TranslationMemory()
        val queue = VisibleTranslationQueue()
        fun refresh() = queue.replace(SearchCaption.visibleTexts(
            listOf("其他文字", "其他文字"), label.modelInputs.toSet()
        )) { memory.containsKey(it) }
        refresh()
        assertNull(label.render(memory::get))
        assertEquals("新品限时抢购", queue.poll())
        assertTrue(memory.remember("新品限时抢购", "Новинка по акции", true))
        assertEquals("Новинка по акции", label.render(memory::get))
        refresh()
        assertTrue(queue.isVisible("新品限时抢购"))
        assertEquals("其他文字", queue.poll())
        assertNull(queue.poll())
        queue.replace(SearchCaption.visibleTexts(listOf("新的页面"), emptySet())) { false }
        assertFalse(queue.isVisible("新品限时抢购"))
        assertEquals("Новинка по акции", read("新品 限时抢购").render(memory::get))
    }

    @Test fun keepKnownRankingAndTranslateOnlyTheUnfamiliarTail() {
        val label = read("好评超95%同款 今日限量抢购")
        assertEquals(listOf("今日限量抢购"), label.modelInputs)
        assertNull(label.render { null })
        assertEquals("Лучше 95% аналогов · Предложение дня", label.render { "Предложение дня" })
        val soldOutSoon = read("即将售罄 即将恢复原价")
        assertEquals(listOf("即将售罄"), soldOutSoon.modelInputs)
        assertEquals("Почти распродано · Скоро прежняя цена",
            soldOutSoon.render { "Почти распродано" })
    }

    @Test fun unknownCountersSharePhrasingButNeverTheirNumbers() {
        val first = read("近期成交3.9万+", Band.SALES)
        val second = read("近期成交7544", Band.SALES)
        assertEquals(listOf("近期成交"), first.modelInputs)
        assertEquals(first.modelInputs, second.modelInputs)
        val cache = TranslationMemory()
        assertTrue(cache.remember(first.modelInputs.single(), "Недавно купили", true))
        assertEquals("Недавно купили 39000+", first.render(cache::get))
        assertEquals("Недавно купили 7544", second.render(cache::get))
        assertEquals(1, cache.size)
        val leadingNumber = read("286人购买", Band.SALES)
        assertEquals(listOf("286人购买"), leadingNumber.modelInputs)
        assertEquals("Купили 286 человек", leadingNumber.render { "Купили 286 человек" })
    }

    @Test fun rejectsUnverifiedOcrPricesAndPrivateText() {
        assertNull(SearchCaption.read("新品限时抢购", Band.UNVERIFIED))
        assertNull(SearchCaption.read("厂家专业定制鸟笼", Band.UNVERIFIED))
        assertNotNull(SearchCaption.read("好评超95%同款", Band.UNVERIFIED))
        assertNull(SearchCaption.read("本店已拼7544", Band.PROMO))
        assertNull(SearchCaption.read("立减15元", Band.SALES))
        for (s in listOf("≈ 2 420 ₸ 本店已拼3.9万", "手机号13812345678", "收货地址",
            "付款方式", "立即购买", "保存订单", "品牌 https://example.org", "新品 123456789",
            "24.99元", "售价199元", "¥１５", "中文".repeat(25))) assertNull(s, SearchCaption.read(s, Band.PROMO))
        assertNull(SearchCaption.read("本店已拼3.9", Band.SALES))
    }

    @Test fun rejectChangedAmountsPercentagesOrUntranslatedModelOutput() {
        val cache = TranslationMemory()
        val label = read("限时特惠超20%")
        val key = label.modelInputs.single()
        for (bad in listOf("Discount 20%", "Скидка 20% 优惠", "Скидка 20", "Скидка 30%",
            "Скидка 20% + 99", "Скидка 20% ₽")) {
            assertFalse(bad, cache.remember(key, bad, true))
            assertNull(cache[key])
            assertNull(label.render { bad })
        }
        assertTrue(cache.remember(key, "Скидка более 20%", true))
        assertEquals("Скидка более 20%", label.render(cache::get))
    }

    @Test fun cacheIsBoundedAndCanBeClearedOnShutdown() {
        val memory = TranslationMemory(2)
        memory.remember("促销", "Акция", true)
        memory.remember("优惠", "Выгода", true)
        assertEquals("Акция", memory["促销"])
        memory.remember("特价", "Спеццена", true)
        assertNull(memory["优惠"])
        assertEquals(2, memory.size)
        memory.clear()
        assertEquals(0, memory.size)
    }

    @Test fun lastSearchCountsDistinguishModelAndCacheWithoutText() {
        val s = SearchOcrSession()
        s.recognized(s.begin(), SearchOcrSession.Counts("11:12:13", 3, 7, 6, 6, 1))
        s.displayed(5, 2, 3, 1, 1)
        s.invalidate()
        assertTrue(s.summary().contains("Только словарь — 2, с ML Kit — 3 (из кэша — 1)"))
        assertTrue(s.summary().contains("Без готового перевода — 1"))
    }
}
