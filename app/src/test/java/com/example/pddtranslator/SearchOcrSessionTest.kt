package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class SearchOcrSessionTest {
    private val counts = SearchOcrSession.Counts("10:00:00", 4, 9, 7, 6, 2)

    @Test fun keepOnlyLastCompletedSearchAfterExitAndCountActualOverlays() {
        val session = SearchOcrSession()
        val token = session.begin()
        session.recognized(token, counts)
        session.displayed(5, 3)
        val report = session.summary()
        assertTrue(report.contains("OCR — 5, из них счётчиков — 3"))
        session.invalidate()
        session.displayed(0, 0)
        session.recognized(token, counts.copy(at = "11:00:00"))
        assertEquals(report, session.summary())
        session.clear()
        assertFalse(session.summary().contains("10:00:00"))
    }

    @Test fun staleCompletionCannotPaintAcrossSameWindowQueryChange() {
        val session = SearchOcrSession()
        val first = session.begin()
        assertFalse(session.ready())
        session.invalidate()
        val second = session.begin()
        assertFalse(session.accepts(first))
        assertTrue(session.accepts(second))
        assertFalse(session.retryIntervalError(first))
        assertTrue(session.retryIntervalError(second))
        val retry = session.begin()
        assertFalse(session.retryIntervalError(retry))
        assertFalse(session.ready())
        session.invalidate()
        assertTrue(session.ready())
    }
}
