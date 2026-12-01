package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SceneGuardTest {
    @Test fun firstScreenRequiresTwoStableSnapshots() {
        val g = SceneGuard(200)
        assertEquals(SceneGuard.Decision(false, true, 200), g.observe(setOf("商品:A"), 1000))
        assertFalse(g.observe(setOf("商品:A"), 1100).accept)
        assertTrue(g.observe(setOf("商品:A"), 1200).accept)
    }
    @Test fun oneDynamicLabelDoesNotFlashAllTranslations() {
        val g = SceneGuard(200)
        val base = setOf("商品", "按钮", "地址", "店铺", "价格")
        g.observe(base, 0)
        g.observe(base, 200)
        val change = setOf("商品", "按钮", "地址", "店铺", "库存")
        val d = g.observe(change, 300)
        assertTrue(d.accept)
        assertFalse(d.hideOld)
    }
    @Test fun fastTabsCannotReuseOldSnapshot() {
        val g = SceneGuard(200)
        val old = setOf("旧商品", "旧店铺", "旧价格")
        val next = setOf("新商品", "新店铺", "新价格")
        g.observe(old, 0)
        g.observe(old, 200)
        assertFalse(g.observe(next, 250).accept)
        assertTrue(g.observe(next, 250).hideOld)
        assertFalse(g.observe(next, 350).accept)
        assertTrue(g.observe(next, 460).accept)
    }
    @Test fun transientMixedHierarchyIsNeverPainted() {
        val g = SceneGuard(200)
        g.observe(setOf("旧A", "旧B"), 0)
        g.observe(setOf("旧A", "旧B"), 200)
        assertFalse(g.observe(setOf("旧A", "新X", "新Y"), 220).accept)
        assertFalse(g.observe(setOf("新A", "新B"), 330).accept)
        assertTrue(g.observe(setOf("新A", "新B"), 540).accept)
    }
    @Test fun navigationResetForcesNewConfirmation() {
        val g = SceneGuard(200)
        g.observe(setOf("same"), 0)
        g.observe(setOf("same"), 200)
        g.reset()
        assertFalse(g.observe(setOf("same"), 300).accept)
    }
    @Test fun trustedScanAcceptsImmediately() {
        val g = SceneGuard(200)
        val d = g.trust(setOf("a", "b", "c"))
        assertTrue(d.accept)
        assertFalse(d.hideOld)
        assertTrue(g.hasAcceptedScene())
        assertTrue(g.observe(setOf("a", "b", "c", "d"), 10).accept)
    }
}
