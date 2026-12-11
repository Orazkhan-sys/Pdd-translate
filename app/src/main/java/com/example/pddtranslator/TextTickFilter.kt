package com.example.pddtranslator

/**
 * Pinduoduo updates timers and counters many times per second. A change of ONLY the text of a
 * node that is not translatable in either Chinese or English does not need a rescan.
 * English sales badges are now translated, so an English-only text change matters.
 */
object TextTickFilter {
    fun ignorable(onlyTextChanged: Boolean, text: String, desc: String): Boolean =
        onlyTextChanged &&
            !TranslationRouter.isTranslatable(text) &&
            !TranslationRouter.isTranslatable(desc)
}
