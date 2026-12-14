package com.example.pddtranslator

/**
 * Conservative validation of ML Kit output. The requested output is Russian;
 * fluent English-only output from Chinese input must never be shown as a
 * finished Russian overlay. No additional text is logged or transmitted.
 */
object TranslationOutputGuard {
    enum class Decision { ACCEPT, RETRY_FROM_ENGLISH, REJECT }
    private val cyrillic = Regex("[\\u0400-\\u04FF]")
    private val cjk = Regex("[\\u4E00-\\u9FFF]")
    private val englishWord = Regex("[A-Za-z]{2,}")

    fun decide(input: String, output: String): Decision {
        val trimmed = output.trim()
        if (trimmed.isEmpty() || trimmed == input.trim()) return Decision.REJECT
        if (cyrillic.containsMatchIn(trimmed)) return Decision.ACCEPT
        if (cjk.containsMatchIn(trimmed)) return Decision.REJECT
        val words = englishWord.findAll(trimmed).toList()
        if (words.isNotEmpty()) {
            // The secondary translator accepts English prose; a lone word
            // is accepted only if a known commerce label has a Russian equivalent.
            if (EnglishGlossary.translate(trimmed) != null ||
                TranslationRouter.source(trimmed) == TranslationRouter.Source.ENGLISH
            ) return Decision.RETRY_FROM_ENGLISH
            return Decision.REJECT
        }
        // A numeral, punctuation or currency amount is allowed without Cyrillic.
        return Decision.ACCEPT
    }

    fun isRussianOutput(input: String, output: String): Boolean =
        decide(input, output) == Decision.ACCEPT
}
