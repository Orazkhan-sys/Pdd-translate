package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayLatencyTrackerTest {
    @Test fun reportsFirstActuallyPaintedFrame() {
        val tracker = OverlayLatencyTracker()
        assertTrue(tracker.summary().contains("нет замеров"))
        tracker.begin("прокрутка", 1000L)
        tracker.onOverlayPaint(1285L)
        assertTrue(tracker.summary().contains("прокрутка"))
        assertTrue(tracker.summary().contains("285 мс"))
        // Later repaint (ML Kit result/style) must not change first-paint timing.
        tracker.onOverlayPaint(1720L)
        assertTrue(tracker.summary().contains("285 мс"))
    }

    @Test fun repeatedScrollingMeasuresSinceLastMotion() {
        val tracker = OverlayLatencyTracker()
        tracker.begin("прокрутка", 1000L)
        tracker.begin("прокрутка", 1140L)
        tracker.onOverlayPaint(1340L)
        assertTrue(tracker.summary().contains("200 мс"))
    }

    @Test fun navigationReplacesOldPendingScroll() {
        val tracker = OverlayLatencyTracker()
        tracker.begin("прокрутка", 100L)
        tracker.begin("открытие страницы", 240L)
        tracker.onOverlayPaint(390L)
        assertTrue(tracker.summary().contains("открытие страницы"))
        assertTrue(tracker.summary().contains("150 мс"))
    }

    @Test fun leavingTargetCancelsPendingButRetainsLastMeasurement() {
        val tracker = OverlayLatencyTracker()
        tracker.begin("первый запуск", 10L)
        tracker.onOverlayPaint(350L)
        tracker.begin("прокрутка", 450L)
        tracker.cancel()
        tracker.onOverlayPaint(1000L)
        assertTrue(tracker.summary().contains("340 мс"))
    }

    @Test fun negativeElapsedIsClampedToZero() {
        val tracker = OverlayLatencyTracker()
        tracker.begin("прокрутка", 600L)
        tracker.onOverlayPaint(550L)
        assertTrue(tracker.summary().contains("0 мс"))
    }

    @Test fun defaultSceneSettleIsShorterButStillRequiresConfirmation() {
        val guard = SceneGuard()
        val first = setOf("商品", "购物车")
        assertEquals(SceneGuard.Decision(false, true, 160L), guard.observe(first, 0L))
        assertFalse(guard.observe(first, 159L).accept)
        assertTrue(guard.observe(first, 160L).accept)
    }
}
