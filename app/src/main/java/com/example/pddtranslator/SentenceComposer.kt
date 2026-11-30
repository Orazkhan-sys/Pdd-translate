package com.example.pddtranslator

/**
 * Join only physically adjacent pieces of the SAME non-clickable paragraph.
 * Do not combine unrelated product buttons/labels. No OCR and no network API.
 */
object SentenceComposer {
    data class Part(
        val source: String, val group: Int, val isText: Boolean,
        val clickable: Boolean, val left: Int, val top: Int, val right: Int, val bottom: Int
    )
    data class Piece(
        val source: String, val left: Int, val top: Int, val right: Int, val bottom: Int
    )
    private val ideographs = Regex("[\u4e00-\u9fff]")
    private val punctuation = Regex("[，。！？、；：]")
    private fun countCjk(s: String): Int = ideographs.findAll(s).count()

    fun compose(parts: List<Part>, density: Float, screenWidth: Int): List<Piece> {
        if (parts.isEmpty()) return emptyList()
        val result = ArrayList<Piece>()
        val used = BooleanArray(parts.size)
        val order = parts.indices.sortedWith(
            compareBy<Int> { parts[it].top }.thenBy { parts[it].left }
        )
        val dp = density.coerceAtLeast(0.5f)
        for (i in order) {
            if (used[i]) continue
            val seed = parts[i]
            val members = mutableListOf(i)
            if (seed.isText && !seed.clickable && seed.group > 0 &&
                countCjk(seed.source) >= 4 && Glossary.translate(seed.source) == null) {
                var prior = seed
                for (j in order) {
                    if (j == i || used[j] || members.size >= 3) continue
                    val p = parts[j]
                    if (p.group != seed.group || !p.isText || p.clickable) continue
                    if (countCjk(p.source) < 4 || Glossary.translate(p.source) != null) continue
                    val sameLeft = kotlin.math.abs(p.left - prior.left) <= 24 * dp
                    val verticalGap = (p.top - prior.bottom).toFloat()
                    val contiguous = verticalGap in 0f..(22f * dp)
                    if (!sameLeft || !contiguous) continue
                    if (maxOf(seed.right, p.right) - minOf(seed.left, p.left) > screenWidth * 0.95) continue
                    members.add(j)
                    prior = p
                }
            }
            val combined = members.map { parts[it].source }.joinToString("")
            val meaningful = members.size >= 2 &&
                countCjk(combined) >= 16 &&
                (punctuation.containsMatchIn(combined) || countCjk(combined) >= 24)
            if (meaningful) {
                for (m in members) used[m] = true
                result.add(Piece(combined,
                    members.minOf { parts[it].left }, members.minOf { parts[it].top },
                    members.maxOf { parts[it].right }, members.maxOf { parts[it].bottom }))
            } else {
                used[i] = true
                result.add(Piece(seed.source, seed.left, seed.top, seed.right, seed.bottom))
            }
        }
        return result
    }
}
