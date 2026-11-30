package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class TranslationRegressionTest {
    @Test fun qualifiedShippingPreservesTheEntireCondition() {
        for (hours in listOf(1, 2, 6, 12, 24, 36, 48, 72, 96, 120)) {
            for (separator in listOf("", "，", ", ", "；", "。")) {
                for ((suffix, russian) in mapOf("不支持退货" to "Возврат не принимается",
                    "不支持退款" to "Возврат денег не предусмотрен")) {
                    val text = Glossary.translate("${hours}小时发货" + separator + suffix)!!
                    assertTrue(text.contains(hours.toString()))
                    assertTrue(text.contains(russian))
                }
            }
        }
        val source = "48小时发货，特殊地区另行约定"
        assertNull(Glossary.translate(source))
        assertEquals("特殊地区另行约定", Glossary.plan(source).last().source)
        assertNull(Glossary.plan(source).last().known)
        assertEquals("Продано: 12800 шт.", Glossary.translate("全店总售1.28万件"))
        assertEquals("Продано: 12800+ шт.", Glossary.translate("全店总售1.28万+件"))
        assertFalse(Glossary.preservesNumbers("满100减20", "Скидка 20"))
        assertTrue(Glossary.preservesNumbers("满100减20", "Скидка 20 от 100"))
        assertTrue(Glossary.preservesNumbers("12.5元", "12,5 юаня"))
    }

    private fun part(s: String, x: Int, top: Int = 10, id: Int = 1) =
        SentenceComposer.Part(s, id, true, false, x, top, x + 28, top + 22)

    @Test fun siblingOperandsKeepOrderValueAndUnits() {
        for (threshold in listOf("50", "99", "100", "200", "300", "500", "999", "1500", "20.5", "66.66")) {
            for (discount in 1..10) {
                val source = listOf("满", threshold, "减", discount.toString())
                val nodes = source.mapIndexed { i, s -> part(s, i * 31, if (i % 2 == 0) 10 else 9) }
                val combined = SentenceComposer.compose(nodes, 1f, 400).single().source
                assertEquals(source.joinToString(""), combined)
                assertEquals("Скидка $discount ¥ при заказе от $threshold ¥", Glossary.translate(combined))
            }
        }
        val weight = listOf("重量", "1.25", "kg").mapIndexed { i, s -> part(s, 31 * i) }
        assertEquals("Вес: 1.25 кг", Glossary.translate(SentenceComposer.compose(weight, 1f, 400).single().source))
        assertTrue(SentenceComposer.compose(listOf(part("100", 0)), 1f, 400).isEmpty())
        assertEquals(2, SentenceComposer.compose(listOf(part("尺码说明请参考下方表格。", 10),
            part("运费以结算页面显示为准。", 10, 35)), 1f, 400).size)
    }

    @Test fun growingTransitionIsNotAcceptedAsAStableScreen() {
        val g = SceneGuard(100)
        val old = (1..10).map { "old$it" }.toSet()
        val new = (1..5).map { "new$it" }.toSet()
        g.observe(old, 0); g.observe(old, 100)
        assertFalse(g.observe(old + new, 110).accept)
        g.switchPage()
        assertTrue(g.visibleKeys(old).isEmpty())
        assertEquals(new, g.visibleKeys(old + new))
        assertEquals(new, g.visibleKeys(new))
    }

    @Test fun diagnosticsAcceptOnlyCountsAndForgetOnDisable() {
        LogStore.enabled = true
        LogStore.scanned(); LogStore.frame(4, 2)
        assertEquals(2, LogStore.translated)
        LogStore.enabled = false
        LogStore.scanned(); LogStore.frame(3, 1)
        assertEquals(0, LogStore.scans); assertEquals(0, LogStore.visible)
    }
}
