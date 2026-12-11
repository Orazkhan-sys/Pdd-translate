package com.example.pddtranslator

/**
 * Pure geometry: intersect the store viewport with the on-screen keyboard.
 * We read only the OS window TYPE and bounds, never keyboard contents.
 */
object InputMethodOcclusion {
    fun visibleBottom(screen: GrowLimit.Box, imeWindows: Collection<GrowLimit.Box>): Int {
        if (screen.width() <= 0 || screen.height() <= 0) return screen.bottom
        val allowed = imeWindows.filter { window ->
            val horizontalOverlap =
                minOf(window.right, screen.right) - maxOf(window.left, screen.left)
            val verticalOverlap =
                minOf(window.bottom, screen.bottom) - maxOf(window.top, screen.top)
            horizontalOverlap > screen.width() * 0.45 &&
                verticalOverlap > 0 &&
                window.top > screen.top + screen.height() * 0.18 &&
                window.top < screen.bottom
        }
        return minOf(screen.bottom, allowed.minOfOrNull { it.top } ?: screen.bottom)
    }

    /** A partially keyboard-obscured label should never cover the keyboard. */
    fun visibleBox(box: GrowLimit.Box, bottom: Int): GrowLimit.Box? {
        val b = minOf(box.bottom, bottom)
        return if (box.top < b && box.left < box.right)
            GrowLimit.Box(box.left, box.top, box.right, b)
        else null
    }
}
