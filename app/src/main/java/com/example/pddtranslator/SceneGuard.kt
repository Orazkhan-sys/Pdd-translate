package com.example.pddtranslator

/** All keys include a source element and its screen position in a single app window. */
class SceneGuard(private val settleMs: Long = 140L) {
    data class Decision(val accept: Boolean, val hideOld: Boolean, val retryAfterMs: Long = 0L)
    private var accepted: Set<String>? = null
    private var staging: Set<String>? = null
    private var stagedAt = 0L
    private var departing: Set<String> = emptySet()

    private var identicalSince = -1L
    private var settledRemainder: Set<String>? = null
    private var remainderSince = 0L
    private var interaction: Set<String>? = null

    fun noteClick() { interaction = accepted }

    fun reset() {
        accepted = null
        staging = null
        departing = emptySet()
        identicalSince = -1
        settledRemainder = null
        interaction = null
    }

    fun switchPage() {
        val old = accepted ?: staging ?: departing
        reset()
        departing = old
    }

    /** During a tab animation keep the incoming content even if the old pane is still attached. */
    fun visibleKeys(keys: Set<String>, at: Long = 0L): Set<String> {
        val clicked = interaction
        if (clicked != null && clicked != keys) {
            interaction = null
            val shared = clicked.count { it in keys }
            // Some WebViews report an ordinary click, then expose both pages under the same root.
            if (clicked.isNotEmpty() && shared == clicked.size && keys.size - shared >= 2) switchPage()
        }
        if (departing.isEmpty()) return keys
        if (keys.isEmpty()) return emptySet()
        val old = keys intersect departing
        val incoming = keys - departing
        if (old.isEmpty()) {
            departing = emptySet()
            return keys
        }
        if (incoming.isEmpty()) {
            if (identicalSince < 0) identicalSince = at
            // Reselecting a tab or navigating between visually identical pages has no stale positions.
            if (at - identicalSince >= 500 && keys == departing) {
                departing = emptySet()
                return keys
            }
            return emptySet()
        }
        identicalSince = -1
        if (old.size == departing.size) return incoming
        // Allow verified shared controls back once a partially replaced tree stays still.
        if (settledRemainder != keys) {
            settledRemainder = keys
            remainderSince = at
        } else if (at - remainderSince >= 360) {
            departing = emptySet()
            return keys
        }
        return incoming
    }

    fun needsConfirmation() = departing.isNotEmpty() && (identicalSince >= 0 || settledRemainder != null)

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
