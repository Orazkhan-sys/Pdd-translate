package com.example.pddtranslator

/**
 * Tracks elapsed time between the last reported scroll / page switch and
 * the first actual overlay painting. Stores timings only: no text, pictures,
 * package identifiers, customer or shopping information.
 */
class OverlayLatencyTracker {
    private var startedAt: Long? = null
    private var pendingReason = ""
    private var lastElapsedMs: Long? = null
    private var lastReason = ""

    fun begin(reason: String, atMs: Long) {
        pendingReason = reason
        startedAt = atMs
    }

    fun onOverlayPaint(atMs: Long) {
        val started = startedAt ?: return
        lastElapsedMs = (atMs - started).coerceAtLeast(0L)
        lastReason = pendingReason
        startedAt = null
        pendingReason = ""
    }

    fun cancel() {
        startedAt = null
        pendingReason = ""
    }

    fun summary(): String {
        val ms = lastElapsedMs ?: return "Пока нет замеров — откройте или прокрутите Pinduoduo"
        return "Первая плашка после «$lastReason»: $ms мс (последний замер)"
    }
}
