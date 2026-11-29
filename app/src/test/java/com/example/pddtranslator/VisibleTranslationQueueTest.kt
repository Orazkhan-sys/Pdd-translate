package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class VisibleTranslationQueueTest {
    @Test fun onlyCurrentViewportIsQueued() {
        val q = VisibleTranslationQueue()
        q.replace(listOf("旧页面", "返回", "旧页面")) { false }
        assertEquals(2, q.size())
        q.replace(listOf("新页面", "购买")) { false }
        assertFalse(q.isVisible("旧页面"))
        assertEquals("新页面", q.poll())
        assertEquals("购买", q.poll())
        assertNull(q.poll())
    }

    @Test fun cachedOrInFlightItemsAreSkipped() {
        val q = VisibleTranslationQueue()
        q.replace(listOf("缓存", "正在翻译", "需要翻译")) { it != "需要翻译" }
        assertEquals("需要翻译", q.poll())
        assertNull(q.poll())
    }

    @Test fun rapidScrollKeepsOnlyNewestAndHasCap() {
        val q = VisibleTranslationQueue(3)
        q.replace((1..100).map { "项目" + it }) { false }
        assertEquals(3, q.size())
        q.clear()
        assertEquals(0, q.size())
        assertFalse(q.isVisible("项目1"))
        q.replace(listOf("最终页面")) { false }
        assertEquals("最终页面", q.poll())
        assertNull(q.poll())
    }

    @Test fun positionOrderingIsPreserved() {
        val q = VisibleTranslationQueue()
        q.replace(listOf("顶部", "中间", "底部", "中间")) { false }
        assertEquals("顶部", q.poll())
        assertEquals("中间", q.poll())
        assertEquals("底部", q.poll())
    }
}
