package com.example.pddtranslator

/** Pure geometry for the expanded plate and its touch zone (JVM-testable). */
object PlateGeometry {
    fun expandedWidth(rectWidth: Int, wide: Int, screenW: Int, margin: Int): Int =
        if (rectWidth >= wide) rectWidth else minOf(wide, screenW - 2 * margin)

    /** Where a plate sits when it shows the whole text: stays on screen, never above [topInset]. */
    fun expandedBox(
        rect: GrowLimit.Box, contentHeight: Int, wide: Int,
        screenW: Int, screenH: Int, topInset: Int, margin: Int
    ): GrowLimit.Box {
        val w = expandedWidth(rect.width(), wide, screenW, margin)
        val left = rect.left.coerceIn(margin, maxOf(margin, screenW - margin - w))
        val h = minOf(contentHeight, screenH - topInset - margin)
        var top = rect.top
        if (top + h > screenH - margin) top = maxOf(topInset, screenH - margin - h)
        return GrowLimit.Box(left, top, left + w, top + h)
    }

    /** The touchable area: the whole plate, or only its right part where the "…" is. */
    fun zoneBox(rect: GrowLimit.Box, wholePlate: Boolean, minTouch: Int): GrowLimit.Box {
        val h = maxOf(rect.height(), minTouch)
        val top = rect.top - (h - rect.height()) / 2
        if (wholePlate) {
            val w = maxOf(rect.width(), minTouch)
            val left = rect.left - (w - rect.width()) / 2
            return GrowLimit.Box(left, top, left + w, top + h)
        }
        // Only the minimum-size ellipsis target captures taps. A previous 40%
        // capture zone swallowed swipes over large product cards and reviews.
        // The visual overlay itself remains non-touchable.
        val w = minOf(rect.width(), minTouch)
        return GrowLimit.Box(rect.right - w, top, rect.right, top + h)
    }
}
