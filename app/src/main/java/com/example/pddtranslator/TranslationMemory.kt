package com.example.pddtranslator

import java.util.LinkedHashMap

/** Shared only by the two on-device lanes of the running service. No disk persistence. */
internal class TranslationMemory(private val capacity: Int = 600) {
    private val entries = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
            size > capacity
    }

    val size get() = entries.size
    operator fun get(source: String): String? = entries[source]
    fun containsKey(source: String): Boolean = entries.containsKey(source)
    fun clear() = entries.clear()

    fun remember(source: String, result: String, caption: Boolean): Boolean {
        if (caption && !SearchCaption.validModelOutput(source, result)) return false
        entries[source] = result
        return true
    }
}
