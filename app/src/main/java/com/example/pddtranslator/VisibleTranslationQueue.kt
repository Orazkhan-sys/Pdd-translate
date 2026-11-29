package com.example.pddtranslator

import java.util.ArrayDeque
import java.util.LinkedHashSet

/** Only pending strings visible in the CURRENT Pinduoduo viewport are kept. */
class VisibleTranslationQueue(private val capacity: Int = 100) {
    private val pending = ArrayDeque<String>()
    private var visible: Set<String> = emptySet()

    fun replace(texts: Collection<String>, shouldSkip: (String) -> Boolean) {
        val ordered = LinkedHashSet(texts)
        visible = ordered
        pending.clear()
        for (source in ordered) {
            if (pending.size >= capacity) break
            if (source.isNotBlank() && !shouldSkip(source)) pending.addLast(source)
        }
    }

    fun poll(): String? = if (pending.isEmpty()) null else pending.removeFirst()
    fun isVisible(source: String): Boolean = visible.contains(source)
    fun clear() {
        pending.clear()
        visible = emptySet()
    }
    fun size(): Int = pending.size
}
