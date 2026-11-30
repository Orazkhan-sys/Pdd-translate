package com.example.pddtranslator

/** Pure geometry (JVM-testable): how far a long translated label may grow downward. */
object GrowLimit {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        fun width(): Int = right - left
        fun height(): Int = bottom - top
    }

    /**
     * Returns the largest bottom edge the label may use. Only long labels (at least [minCjk]
     * ideographs) may grow. They never cover an obstacle that starts below them and overlaps
     * them horizontally, never leave the screen, and grow by at most [maxExtra] times their height.
     */
    fun compute(
        label: Box,
        cjkCount: Int,
        obstacles: List<Box>,
        screenBottom: Int,
        minCjk: Int = 16,
        maxExtra: Float = 2f
    ): Int {
        if (cjkCount < minCjk) return label.bottom
        var limit = minOf(screenBottom, label.bottom + (label.height() * maxExtra).toInt())
        for (o in obstacles) {
            if (o.top < label.bottom - 2) continue
            val overlap = minOf(o.right, label.right) - maxOf(o.left, label.left)
            if (overlap < label.width() * 0.3f) continue
            if (o.top - 4 < limit) limit = o.top - 4
        }
        return maxOf(limit, label.bottom)
    }
}
