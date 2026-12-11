package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishTranslationTest {
    private val en = TranslationRouter.Source.ENGLISH
    private val zh = TranslationRouter.Source.CHINESE
    private val none = TranslationRouter.Source.NONE

    @Test fun englishShoppingControlsTranslateWithoutModelDownload() {
        val labels = mapOf(
            "Buy Now" to "Купить сейчас",
            "ADD TO CART" to "Добавить в корзину",
            "Free shipping" to "Бесплатная доставка",
            "Shipping Address" to "Адрес доставки",
            "Order Details" to "Детали заказа",
            "Track order" to "Отследить заказ",
            "Size Chart" to "Таблица размеров",
            "Refund only" to "Только возврат денег",
            "Customer service" to "Поддержка покупателей",
            "In stock" to "В наличии",
            "Sold out" to "Распродано",
            "Color" to "Цвет",
            "XL" to null,
            "Payment" to "Оплата",
            "Delivery" to "Доставка",
            "Reviews" to "Отзывы",
            "Black" to "Чёрный",
            "Recommended" to "Рекомендуем"
        )
        for ((label, translation) in labels) {
            assertEquals("Failed shopping label: " + label, translation, EnglishGlossary.translate(label))
            if (translation != null) assertEquals("Wrong routing: " + label, en, TranslationRouter.source(label))
        }
    }

    @Test fun numericLabelsKeepNumbersAndUnits() {
        assertEquals("Осталось всего 3 шт.", EnglishGlossary.translate("Only 3 left"))
        assertEquals("Продано: 4609 шт.", EnglishGlossary.translate("4609 Sold"))
        assertEquals("Продано: 4.8k шт.", EnglishGlossary.translate("4.8K Sold"))
        assertEquals("Отзывы: 200", EnglishGlossary.translate("200 reviews"))
        assertEquals(en, TranslationRouter.source("Only 3 left"))
        assertEquals(en, TranslationRouter.source("4609 Sold"))
    }

    @Test fun unknownEnglishSentencesUseMlKitWithoutWordByWordSubstitution() {
        val sentences = listOf(
            "Lightweight breathable cotton jacket",
            "2026 Winter New Women's Jacket",
            "This product is suitable for everyday use",
            "Please select the color before checkout",
            "The material feels comfortable and soft"
        )
        for (sentence in sentences) {
            assertNull("Full sentence should go to ML Kit: " + sentence, EnglishGlossary.translate(sentence))
            assertEquals("English text should be routed to ML Kit: " + sentence,
                en, TranslationRouter.source(sentence))
        }
    }

    @Test fun chineseAndMixedChineseEnglishKeepExistingChineseLane() {
        assertEquals(zh, TranslationRouter.source("请选择规格"))
        assertEquals(zh, TranslationRouter.source("商品详情 Winter New"))
        assertEquals(zh, TranslationRouter.source("已售 4609 Sold"))
        assertEquals("Выберите вариант товара", Glossary.translate("请选择规格"))
    }

    @Test fun brandsRussianWordsSizesAndModelNumbersAreUntouched() {
        val protected = listOf(
            "Nike", "Nike Air Max 270", "iPhone 16 Pro Max",
            "Samsung Galaxy", "Pinduoduo", "WeChat Pay",
            "XL", "XXL", "M", "ONE SIZE", "128GB", "15W", "12CM",
            "USB-C", "MX1234", "ABC-1234", "40x60",
            "Анна", "Оплата заказа", "https://shop.example.com",
            "hello@example.com", "#AB1234"
        )
        for (item in protected) {
            assertEquals("Protected label should be left unchanged: " + item,
                none, TranslationRouter.source(item))
            assertNull("Don't interpret protected label as shop glossary: " + item,
                EnglishGlossary.translate(item))
        }
    }

    @Test fun unknownShortSingleEnglishBrandWordDoesNotProduceOverlay() {
        assertEquals(none, TranslationRouter.source("Acme"))
        assertEquals(none, TranslationRouter.source("Zara"))
        assertEquals(none, TranslationRouter.source("Gizmo"))
        assertEquals(en, TranslationRouter.source("Reviews"))
        assertTrue(TranslationRouter.isTranslatable("Free shipping"))
        assertFalse(TranslationRouter.isTranslatable("XXL"))
    }

    @Test fun ignoresUnrelatedLanguageAndNumericCodes() {
        assertEquals(none, TranslationRouter.source("100"))
        assertEquals(none, TranslationRouter.source("25%"))
        assertEquals(none, TranslationRouter.source("2026"))
        assertEquals(none, TranslationRouter.source("¥129"))
        assertEquals(none, TranslationRouter.source("2026/12/11"))
    }
}
