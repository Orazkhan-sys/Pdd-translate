package com.example.pddtranslator

/** All state belongs to the service main thread. No product text, images or coordinates. */
internal class SearchOcrSession {
    private var epoch = 0L
    private var attempted = false
    private var retried = false
    private var current: Counts? = null
    private var last: Counts? = null

    data class Counts(
        val at: String, val rows: Int, val chinese: Int, val matches: Int, val eligible: Int,
        val unmatched: Int, val drawn: Int = 0, val counters: Int = 0,
        val model: Int = 0, val cached: Int = 0, val waiting: Int = 0
    )

    fun invalidate() {
        epoch++
        attempted = false
        retried = false
        current = null
    }

    fun clear() {
        invalidate()
        last = null
    }

    fun ready() = !attempted
    fun begin(): Long {
        check(!attempted)
        attempted = true
        return epoch
    }

    fun accepts(token: Long) = token == epoch && attempted

    fun retryIntervalError(token: Long): Boolean {
        if (!accepts(token) || retried) return false
        retried = true
        attempted = false
        epoch++
        return true
    }

    fun recognized(token: Long, counts: Counts) {
        if (!accepts(token)) return
        current = counts
        last = counts
    }

    fun displayed(drawn: Int, counters: Int, model: Int = 0, cached: Int = 0, waiting: Int = 0) {
        val counts = current ?: return
        current = counts.copy(drawn = drawn, counters = counters, model = model,
            cached = cached, waiting = waiting)
        last = current
    }

    fun summary(): String {
        val s = last ?: return "Завершённых проверок поиска пока нет."
        return "Последний поиск (" + s.at + ")\n" +
            "Областей счётчиков — " + s.rows + ", строк с иероглифами — " + s.chinese +
            ", принято — " + s.matches + ", на светлом фоне — " + s.eligible +
            ", без совпадения — " + s.unmatched + ".\n" +
            "Показано переводов OCR — " + s.drawn + ", из них счётчиков — " + s.counters + ".\n" +
            "Только словарь — " + (s.drawn - s.model) + ", с ML Kit — " + s.model +
            " (из кэша — " + s.cached + "). Без готового перевода — " + s.waiting + "."
    }
}
