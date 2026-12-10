package com.example.pddtranslator

/**
 * Pure geometry (JVM-testable). Android reports a node as visible even when a view drawn LATER
 * covers it: Pinduoduo keeps the previous page under the reviews panel, and list rows scroll
 * under the header and the bottom bar. This computes what is really left uncovered.
 */
object Occlusion {
    /** The part of [v] not covered by [occluders], or null when less than half of it is left. */
    fun visiblePart(v: GrowLimit.Box, occluders: List<GrowLimit.Box>): GrowLimit.Box? {
        var cur = v
        for (o in occluders) {
            if (o.right <= cur.left || o.left >= cur.right ||
                o.bottom <= cur.top || o.top >= cur.bottom
            ) continue
            val coversWidth = o.left <= cur.left + 2 && o.right >= cur.right - 2
            val coversHeight = o.top <= cur.top + 2 && o.bottom >= cur.bottom - 2
            if (coversWidth && coversHeight) return null
            cur = when {
                coversWidth -> cutVertical(cur, o) ?: return null
                coversHeight -> cutHorizontal(cur, o) ?: return null
                else -> {
                    val ow = minOf(o.right, cur.right) - maxOf(o.left, cur.left)
                    val oh = minOf(o.bottom, cur.bottom) - maxOf(o.top, cur.top)
                    if (ow.toLong() * oh * 2 > cur.width().toLong() * cur.height()) return null
                    cur
                }
            }
        }
        return cur
    }

    private fun cutVertical(cur: GrowLimit.Box, o: GrowLimit.Box): GrowLimit.Box? {
        val above = GrowLimit.Box(cur.left, cur.top, cur.right, minOf(cur.bottom, maxOf(cur.top, o.top)))
        val below = GrowLimit.Box(cur.left, minOf(cur.bottom, maxOf(cur.top, o.bottom)), cur.right, cur.bottom)
        val best = if (above.height() >= below.height()) above else below
        return if (best.height() >= 8 && best.height() * 2 >= cur.height()) best else null
    }

    private fun cutHorizontal(cur: GrowLimit.Box, o: GrowLimit.Box): GrowLimit.Box? {
        val left = GrowLimit.Box(cur.left, cur.top, minOf(cur.right, maxOf(cur.left, o.left)), cur.bottom)
        val right = GrowLimit.Box(minOf(cur.right, maxOf(cur.left, o.right)), cur.top, cur.right, cur.bottom)
        val best = if (left.width() >= right.width()) left else right
        return if (best.width() >= 8 && best.width() * 2 >= cur.width()) best else null
    }
}
