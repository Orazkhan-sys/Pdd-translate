package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Test

class StyleFallbackPolicyTest {
    @Test fun waitsOnlyUntilDeadline() {
        assertEquals(800L, StyleFallbackPolicy.remainingMs(1000L, 1000L, 800L))
        assertEquals(300L, StyleFallbackPolicy.remainingMs(1000L, 1500L, 800L))
        assertEquals(0L, StyleFallbackPolicy.remainingMs(1000L, 1800L, 800L))
        assertEquals(0L, StyleFallbackPolicy.remainingMs(1000L, 2900L, 800L))
    }

    @Test fun handlesClockEdgeCases() {
        assertEquals(800L, StyleFallbackPolicy.remainingMs(1000L, 500L, 800L))
        assertEquals(0L, StyleFallbackPolicy.remainingMs(1000L, 1000L, -1L))
    }
}
