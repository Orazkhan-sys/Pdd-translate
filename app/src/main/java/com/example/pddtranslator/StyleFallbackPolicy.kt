package com.example.pddtranslator

/** Time-bounded wait for style sampling. A translation must not disappear indefinitely. */
object StyleFallbackPolicy {
    fun remainingMs(firstSeenAt: Long, currentTime: Long, maxWaitMs: Long): Long =
        (maxWaitMs.coerceAtLeast(0L) - (currentTime - firstSeenAt).coerceAtLeast(0L))
            .coerceAtLeast(0L)
}
