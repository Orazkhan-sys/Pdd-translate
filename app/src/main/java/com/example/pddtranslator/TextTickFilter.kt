package com.example.pddtranslator

/**
 * Pinduoduo updates timers and counters many times per second. A change of ONLY the text of a
 * node that contains no ideographs cannot alter what we translate, so it must not trigger a scan.
 */
object TextTickFilter {
    fun ignorable(onlyTextChanged: Boolean, text: String, desc: String): Boolean =
        onlyTextChanged && !Glossary.hasCjk(text) && !Glossary.hasCjk(desc)
}
