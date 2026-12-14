package com.example.pddtranslator

/** Stable, readable typography for multiword translated paragraphs. */
object OverlayTypography {
    const val PARAGRAPH_SP = 14f

    /** Do not treat tiny sale badges, buttons or prices as review paragraphs. */
    fun isParagraph(text: String, widthPx: Int, heightPx: Int, density: Float): Boolean {
        val dp = density.coerceAtLeast(0.5f)
        return text.trim().length >= 36 &&
            widthPx >= 120f * dp && heightPx >= 12f * dp
    }

    fun paragraphFontPx(scaledDensity: Float): Float =
        PARAGRAPH_SP * scaledDensity.coerceAtLeast(0.5f)
}
