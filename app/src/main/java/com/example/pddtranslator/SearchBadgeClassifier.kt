package com.example.pddtranslator

/**
 * Recognises only the compact commerce badges observed in Pinduoduo search results.
 * No image OCR is involved: a match must come from an Accessibility node.
 */
object SearchBadgeClassifier {
    // The same whitelist is used for small Accessibility descriptions and OCR.
    // Checking a text label alone never requests a screenshot.
    fun isWholeBadge(raw: String): Boolean =
        raw.length in 2..70 && Glossary.hasCjk(raw) &&
            SearchBadgeOcrPolicy.translationFor(raw) != null
}
