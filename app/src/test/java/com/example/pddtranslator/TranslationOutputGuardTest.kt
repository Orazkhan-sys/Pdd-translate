package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslationOutputGuardTest {
    private val accept = TranslationOutputGuard.Decision.ACCEPT
    private val retry = TranslationOutputGuard.Decision.RETRY_FROM_ENGLISH
    private val reject = TranslationOutputGuard.Decision.REJECT

    @Test fun chineseOutputEnglishMustNotShowAsFinalRussian() {
        assertEquals(retry, TranslationOutputGuard.decide("好评超99%同款", "Better reviews than similar items"))
        assertEquals(retry, TranslationOutputGuard.decide("加购物车", "Add to cart"))
        assertEquals(retry, TranslationOutputGuard.decide("正在优惠", "Sale"))
    }

    @Test fun russianOutputAndNumericPricesAreAccepted() {
        assertEquals(accept, TranslationOutputGuard.decide("你好", "Привет"))
        assertEquals(accept, TranslationOutputGuard.decide("立减 2 元", "Скидка 2 ¥"))
        assertEquals(accept, TranslationOutputGuard.decide("十元", "10 ¥"))
        assertEquals(accept, TranslationOutputGuard.decide("很好的", "Качество очень хорошее — Super"))
    }

    @Test fun modelNoOpAndUnsupportedUntranslatedEnglishAreNotMislabelledRussian() {
        assertEquals(reject, TranslationOutputGuard.decide("欢迎", "欢迎"))
        assertEquals(reject, TranslationOutputGuard.decide("你好", ""))
        assertEquals(reject, TranslationOutputGuard.decide("欢迎", "Supercalifragilistic"))
        assertEquals(reject, TranslationOutputGuard.decide("欢迎", "欢迎welcome"))
    }

    @Test fun englishToRussianGuardCanRejectBrokenSecondPass() {
        assertEquals(accept, TranslationOutputGuard.decide("Better than expected", "Лучше, чем ожидалось"))
        assertEquals(retry, TranslationOutputGuard.decide("Better than expected", "Much better than expected"))
    }
}
