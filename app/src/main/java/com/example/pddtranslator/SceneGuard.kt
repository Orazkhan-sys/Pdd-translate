package com.example.pddtranslator

/**
 * Prevents old and new Pinduoduo pages being rendered together during
 * WebView transitions and lazy-list recycling. Pure Kotlin for JVM tests.
 */
class SceneGuard(private val settleMs: Long = 160L) {
    data class Decision(val accept: Boolean, val hideOld: Boolean, val retryAfterMs: Long = 0L)

    private var accepted: Set<String>? = null
    private var staging: Set<String>? = null
    private var stagedAt = 0L

    fun hasAcceptedScene(): Boolean = accepted != null

    fun reset() {
        accepted = null
        staging = null
        stagedAt = 0L
    }

    private fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val common = a.count { it in b }
        return common.toDouble() / maxOf(1, maxOf(a.size, b.size))
    }

    /**
     * A scroll makes any pending candidate stale, but does not erase the last
     * confirmed scene. The next viewport must still pass observe(): it may
     * belong to a new WebView page even if the Android window ID did not change.
     */
    fun onScroll() {
        staging = null
        stagedAt = 0L
    }

    /** Minor changes do not blank the overlay; major changes require settling. */
    fun observe(keys: Set<String>, at: Long): Decision {
        if (accepted != null && similarity(accepted!!, keys) >= 0.56) {
            accepted = keys
            staging = null
            return Decision(true, false)
        }
        if (staging != null && similarity(staging!!, keys) >= 0.82) {
            val remain = settleMs - (at - stagedAt)
            if (remain <= 0) {
                accepted = keys
                staging = null
                return Decision(true, false)
            }
            return Decision(false, true, remain)
        }
        staging = keys
        stagedAt = at
        return Decision(false, true, settleMs)
    }
}
