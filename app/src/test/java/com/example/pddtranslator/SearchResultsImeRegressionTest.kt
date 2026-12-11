package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SearchResultsImeRegressionTest {
    private val screen = GrowLimit.Box(0, 0, 576, 1280)

    @Test fun keyboardCutsOffResultAreaBeforeItsTopEdge() {
        val ime = GrowLimit.Box(0, 744, 576, 1280)
        assertEquals(744, InputMethodOcclusion.visibleBottom(screen, listOf(ime)))
        assertNull(InputMethodOcclusion.visibleBox(GrowLimit.Box(20, 810, 310, 850), 744))
        assertEquals(
            GrowLimit.Box(20, 700, 310, 744),
            InputMethodOcclusion.visibleBox(GrowLimit.Box(20, 700, 310, 780), 744)
        )
        assertEquals(
            GrowLimit.Box(20, 310, 310, 344),
            InputMethodOcclusion.visibleBox(GrowLimit.Box(20, 310, 310, 344), 744)
        )
    }

    @Test fun noKeyboardKeepsFullResultsPage() {
        assertEquals(1280, InputMethodOcclusion.visibleBottom(screen, emptyList()))
        assertEquals(
            GrowLimit.Box(20, 1090, 320, 1140),
            InputMethodOcclusion.visibleBox(GrowLimit.Box(20, 1090, 320, 1140), 1280)
        )
    }

    @Test fun unrelatedFloatingWindowCannotCutOffPage() {
        val floating = GrowLimit.Box(520, 680, 575, 930)
        assertEquals(1280, InputMethodOcclusion.visibleBottom(screen, listOf(floating)))
        val topPopup = GrowLimit.Box(0, 20, 576, 150)
        assertEquals(1280, InputMethodOcclusion.visibleBottom(screen, listOf(topPopup)))
    }

    @Test fun twoKeyboardBoundsUseEarliestCoveredRow() {
        val keyboard = GrowLimit.Box(0, 770, 576, 1280)
        val candidate = GrowLimit.Box(0, 750, 576, 1150)
        assertEquals(750, InputMethodOcclusion.visibleBottom(screen, listOf(keyboard, candidate)))
    }

    @Test fun searchResultCjkLabelsTranslateWithCorrectPercentMeaning() {
        val labels = mapOf(
            "好评超91%同款" to "Оценки лучше, чем у 91% аналогов",
            "好评超91%同款 鲜立减4元" to
                "Оценки лучше, чем у 91% аналогов · Скидка 4 ¥",
            "好评超98%同款 即将恢复原价" to
                "Оценки лучше, чем у 98% аналогов · Скоро прежняя цена",
            "好评超99%同款鲜立减24元" to
                "Оценки лучше, чем у 99% аналогов · Скидка 24 ¥",
            "本店已拼3.7万" to "Совместных покупок в магазине: 37 тыс.",
            "本店已拼10.3万+" to "Совместных покупок в магазине: 103 тыс.+"
        )
        for ((label, expected) in labels) {
            assertEquals("Untranslated search result label: " + label,
                expected, Glossary.translate(label))
        }
    }

    @Test fun englishResultCountersNoLongerRequireMlKit() {
        assertEquals("Продано: 26k+ шт.", EnglishGlossary.translate("26K+ Sold"))
        assertEquals("Продано: 14k+ шт.", EnglishGlossary.translate("14K+ Sold"))
        assertEquals(TranslationRouter.Source.ENGLISH, TranslationRouter.source("26K+ Sold"))
        assertFalse(TextTickFilter.ignorable(true, "26K+ Sold", ""))
        assertTrue(TextTickFilter.ignorable(true, "00:04:16", ""))
    }

    @Test fun treeWalkClipsSearchSuggestionBehindKeyboard() {
        val root = object : TreeWalk.Node {
            override val left = 0
            override val top = 0
            override val right = 576
            override val bottom = 1280
            override val visibleToUser = true
            override val scrollable = true
            override val clickable = false
            override val text = ""
            override val desc = ""
            override val cls = "View"
            override val id = ""
            override val drawingOrder = 0
            override val childCount = 2
            override fun child(i: Int): TreeWalk.Node? {
                val yTop = if (i == 0) 320 else 910
                return object : TreeWalk.Node {
                    override val left = 20
                    override val top = yTop
                    override val right = 430
                    override val bottom = yTop + 50
                    override val visibleToUser = true
                    override val scrollable = false
                    override val clickable = false
                    override val text = if (i == 0) "Клетка для птиц" else "Плашка под клавиатурой"
                    override val desc = ""
                    override val cls = "TextView"
                    override val id = ""
                    override val drawingOrder = 0
                    override val childCount = 0
                    override fun child(i: Int): TreeWalk.Node? = null
                }
            }
        }
        val out = ArrayList<TreeWalk.Out>()
        TreeWalk.walk(root, 0, GrowLimit.Box(0, 0, 576, 744), out,
            TreeWalk.State(true), 0, emptyList())
        assertEquals(listOf("Клетка для птиц"), out.map { it.text })
    }
}
