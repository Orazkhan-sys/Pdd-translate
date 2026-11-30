package com.example.pddtranslator

import kotlin.math.abs

object SentenceComposer {
    data class Part(
        val source: String, val group: Int, val isText: Boolean, val clickable: Boolean,
        val left: Int, val top: Int, val right: Int, val bottom: Int,
        val identity: String = "", val scrollGroup: String? = null
    )
    data class Piece(val source: String, val left: Int, val top: Int, val right: Int, val bottom: Int,
                     val members: List<Part>)

    private val field = Regex("""(?:价格|尺码|长度|宽度|高度|容量|内存|净重|重量)[:：]?""")
    private val numericUnit = Regex("""[0-9０-９]+(?:[.．][0-9０-９]+)?(?:千克|公斤|克|厘米|毫米|米|毫升|升|元|件|kg|cm|mm|ml|GB|g|m|L|l)""")

    private fun inlineField(parts: List<Part>): Boolean {
        if (parts.none { AccessibilityTextFilter.isOperand(it.source) }) return false
        val text = parts.joinToString("") { it.source }
        return Glossary.translate(text) != null ||
            (field.matches(parts.first().source) && numericUnit.matches(parts.drop(1).joinToString("") { it.source }))
    }

    private fun nextOnLine(a: Part, b: Part, dp: Float): Boolean {
        val overlap = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return overlap >= minOf(a.bottom - a.top, b.bottom - b.top) * 0.65f &&
            (b.left - a.right).toFloat() in (-2f * dp)..(12f * dp)
    }

    /** Only an unfinished line ending in a continuation mark may absorb the next line. */
    private fun continuation(a: Part, b: Part, dp: Float, width: Int): Boolean {
        return a.source.lastOrNull() in setOf('，', ',', '、') &&
            a.source.count { it in '\u4e00'..'\u9fff' } >= 4 &&
            b.source.count { it in '\u4e00'..'\u9fff' } >= 4 &&
            Glossary.translate(a.source) == null && Glossary.translate(b.source) == null &&
            abs(a.left - b.left) <= 12f * dp &&
            (b.top - a.bottom).toFloat() in (-1f * dp)..(12f * dp) &&
            maxOf(a.right, b.right) - minOf(a.left, b.left) <= width * 0.98f
    }

    fun compose(parts: List<Part>, density: Float, screenWidth: Int): List<Piece> {
        val dp = density.coerceAtLeast(0.5f)
        val result = mutableListOf<Piece>()
        fun emit(members: List<Part>) {
            val source = members.joinToString("") { it.source }
            if (Glossary.hasCjk(source)) result.add(Piece(source, members.minOf { it.left },
                members.minOf { it.top }, members.maxOf { it.right }, members.maxOf { it.bottom }, members))
        }
        val order = compareBy<Part> { it.top }.thenBy { it.left }
        for (group in parts.groupBy { it.group to it.scrollGroup }.values) {
            // Sibling text spans with different font sizes may have different top edges.
            val ordered = group.sortedWith(order)
            val lines = mutableListOf<MutableList<Part>>()
            for (part in ordered) {
                val line = lines.lastOrNull()
                val first = line?.firstOrNull()
                if (first != null && minOf(first.bottom, part.bottom) - maxOf(first.top, part.top) >=
                    minOf(first.bottom - first.top, part.bottom - part.top) * 0.65f) line.add(part)
                else lines.add(mutableListOf(part))
            }
            val siblings = lines.flatMap { it.sortedBy { p -> p.left } }
            var i = 0
            while (i < siblings.size) {
                val first = siblings[i]
                var end = i + 1
                if (first.isText && !first.clickable && first.group > 0) {
                    var j = i + 1
                    while (j < siblings.size && j < i + 12) {
                        val part = siblings[j]
                        if (!part.isText || part.clickable || !nextOnLine(siblings[j - 1], part, dp)) break
                        if (inlineField(siblings.subList(i, j + 1))) end = j + 1
                        j++
                    }
                    if (end == i + 1) {
                        while (end < siblings.size && end < i + 4 && siblings[end].isText &&
                            !siblings[end].clickable && continuation(siblings[end - 1], siblings[end], dp, screenWidth)) end++
                    }
                }
                emit(siblings.subList(i, end).toList())
                i = end
            }
        }
        return result.sortedWith(compareBy<Piece> { it.top }.thenBy { it.left })
    }
}
