package com.example.pddtranslator

/** All keys include a source element and its screen position in a single app window. */
class SceneGuard(private val settleMs: Long = 140L) {
    data class Decision(val accept: Boolean, val hideOld: Boolean, val retryAfterMs: Long = 0L)
    private var accepted: Set<String>? = null
    private var staging: Set<String>? = null
    private var stagedAt = 0L
    private var departing: Set<String> = emptySet()

    fun reset() {
        accepted = null
        staging = null
        departing = emptySet()
    }

    fun switchPage() {
        val old = accepted ?: staging ?: departing
        reset()
        departing = old
    }

    /** During a tab animation keep the incoming content even if the old pane is still attached. */
    fun visibleKeys(keys: Set<String>): Set<String> {
        if (departing.isEmpty()) return keys
        if (keys.isEmpty()) return emptySet()
        val incoming = keys - departing
        if (incoming.isEmpty()) return emptySet()
        // Once outgoing-only elements detach, shared toolbar elements can be used again.
        if (!keys.containsAll(departing)) {
            departing = emptySet()
            return keys
        }
        return incoming
    }

    fun observe(keys: Set<String>, at: Long): Decision {
        val prev = accepted
        if (prev == keys) {
            staging = null
            return Decision(true, false)
        }
        val common = prev?.count { it in keys } ?: 0
        // One replacement on an otherwise stable screen is a normal label update.
        if (prev != null && common >= 3 && prev.size - common == 1 && keys.size - common == 1) {
            accepted = keys
            staging = null
            return Decision(true, false)
        }
        val hide = common == 0 || prev == null || common * 2 <= prev.size
        if (staging != keys) {
            staging = keys
            stagedAt = at
        }
        val left = settleMs - (at - stagedAt)
        if (left > 0) return Decision(false, hide, left)
        accepted = keys
        staging = null
        return Decision(true, false)
    }
}
