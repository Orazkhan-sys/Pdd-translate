package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class GrowLimitTest {
    private val label = GrowLimit.Box(0, 100, 400, 160)

    @Test fun shortLabelsNeverGrow() {
        assertEquals(160, GrowLimit.compute(label, 5, emptyList(), 2000))
    }

    @Test fun stopsBeforeNextRowBelow() {
        val below = GrowLimit.Box(0, 170, 400, 200)
        assertEquals(166, GrowLimit.compute(label, 30, listOf(below), 2000))
    }

    @Test fun ignoresRowsAboveAndBeside() {
        val above = GrowLimit.Box(0, 0, 400, 90)
        val beside = GrowLimit.Box(450, 170, 800, 200)
        assertEquals(280, GrowLimit.compute(label, 30, listOf(above, beside), 2000))
    }

    @Test fun neverPassesScreenBottom() {
        assertEquals(200, GrowLimit.compute(label, 30, emptyList(), 200))
    }

    @Test fun neverShrinksBelowOriginal() {
        val touching = GrowLimit.Box(0, 161, 400, 190)
        assertEquals(160, GrowLimit.compute(label, 30, listOf(touching), 2000))
    }
}
