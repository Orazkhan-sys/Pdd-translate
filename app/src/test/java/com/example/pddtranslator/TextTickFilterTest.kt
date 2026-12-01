package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class TextTickFilterTest {
    @Test fun timerAndCounterTicksAreIgnored() {
        assertTrue(TextTickFilter.ignorable(true, "00:04:16.6", ""))
        assertTrue(TextTickFilter.ignorable(true, "95 человек сейчас покупают", ""))
    }

    @Test fun chineseTextChangesAreNeverIgnored() {
        assertFalse(TextTickFilter.ignorable(true, "352回头客", ""))
        assertFalse(TextTickFilter.ignorable(true, "", "商品评价"))
    }

    @Test fun structuralChangesAreNeverIgnored() {
        assertFalse(TextTickFilter.ignorable(false, "00:04:16.6", ""))
    }
}
