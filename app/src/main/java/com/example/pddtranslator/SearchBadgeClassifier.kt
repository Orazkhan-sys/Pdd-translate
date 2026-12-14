package com.example.pddtranslator

/**
 * Recognises only the compact commerce badges observed in Pinduoduo search results.
 * No image OCR is involved: a match must come from an Accessibility node.
 */
object SearchBadgeClassifier {
    private val spacing = Regex("[\\s\\u00a0\\u200b\\u200c\\u200d]+")
    private val ranking = Regex("""^好评(?:率)?超[0-9]{1,3}%同款(?:(?:鲜)?立减[0-9]+元|即将恢复原价)?$""")
    private val purchases = Regex("""^本店已拼[0-9]+(?:[.,][0-9]+)?万\\+?$""")

    fun isWholeBadge(raw: String): Boolean {
        val compact = raw.replace(spacing, "").replace('％', '%').trim()
        return (ranking.matches(compact) || purchases.matches(compact)) &&
            Glossary.translate(compact) != null
    }
}
