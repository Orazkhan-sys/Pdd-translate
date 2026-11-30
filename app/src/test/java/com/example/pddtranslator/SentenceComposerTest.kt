package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SentenceComposerTest {
    @Test fun combinesOnlySentenceFragmentsInsideSameContainer() {
        val a = SentenceComposer.Part("这件衣服质量很好，", 2, true, false, 0, 10, 250, 40)
        val b = SentenceComposer.Part("穿着很舒服，推荐购买。", 2, true, false, 0, 42, 250, 70)
        val pieces = SentenceComposer.compose(listOf(a,b), 1f, 400)
        assertEquals(1, pieces.size)
        assertEquals(a.source + b.source, pieces[0].source)
        assertEquals(70, pieces[0].bottom)
    }
    @Test fun neverCombinesIndependentButtons() {
        val a = SentenceComposer.Part("立即购买", 1, true, true, 0, 10, 100, 45)
        val b = SentenceComposer.Part("加入购物车", 1, true, true, 0, 46, 100, 80)
        assertEquals(2, SentenceComposer.compose(listOf(a,b), 1f, 400).size)
    }
    @Test fun neverCombinesDifferentContainers() {
        val a = SentenceComposer.Part("这件衣服质量很好，", 1, true, false, 0, 10, 250, 40)
        val b = SentenceComposer.Part("穿着很舒服，推荐购买。", 2, true, false, 0, 42, 250, 70)
        assertEquals(2, SentenceComposer.compose(listOf(a,b), 1f, 400).size)
    }
}
