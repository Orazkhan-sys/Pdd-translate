package com.example.pddtranslator

/**
 * A cautious script-aware source selector. No Language ID network/model needed.
 * The Chinese route takes precedence for mixed Chinese/English UI phrases.
 * English-only UI labels are handled, while brands, model IDs and sizes stay intact.
 */
object TranslationRouter {
    enum class Source { CHINESE, ENGLISH, NONE }

    private val cyrillic = Regex("[\\u0400-\\u04FF]")
    private val words = Regex("[A-Za-z]+(?:'[A-Za-z]+)?")
    private val sizing = Regex("""(?i)^(?:XXXL|XXL|XL|XS|XXS|S|M|L|XXS/XS|ONE SIZE|US ?[0-9]+|EU ?[0-9]+)$""")
    private val units = Regex("""(?i)^(?:[0-9]+(?:[.,][0-9]+)?(?:GB|TB|MB|W|KW|V|A|CM|MM|KG|ML|L|IN|PCS)|[0-9]+[xX][0-9]+)$""")
    private val codes = Regex("""(?i)^(?:[A-Z]+[-_][A-Z0-9-]+|[A-Z]{1,5}[0-9]{2,}[A-Z0-9-]*)$""")
    private val brands = Regex("""(?i)^(?:nike|adidas|apple|iphone|ipad|samsung|xiaomi|huawei|honor|poco|lenovo|dell|pinduoduo|temu|shein|alipay|paypal|wechat)\b""")
    private val urls = Regex("""(?i)(?:https?://|www\.|\S+@\S+|#[A-Za-z0-9_-]+)""")

    fun source(raw: String): Source {
        val s = raw.trim()
        if (s.isEmpty()) return Source.NONE
        // Preserve the existing full-Chinese flow, including mixed Chinese/English.
        if (Glossary.hasCjk(s)) return Source.CHINESE
        // Never translate existing Russian labels, personal text and code/URL text.
        // Long English reviews (including full-screen comments) are ordinary prose,
        // not UI identifiers. The previous 220-character cutoff and 32-word limit
        // silently dropped reviews while their short previews still translated.
        // Keep an upper bound for unexpectedly huge Accessibility nodes.
        if (cyrillic.containsMatchIn(s) || s.length > 3000 ||
            urls.containsMatchIn(s) || sizing.matches(s) || units.matches(s) ||
            codes.matches(s) ||
            (s.length <= 80 && brands.containsMatchIn(s))) return Source.NONE

        // The full-label glossary is deliberately allowed to translate short controls.
        if (EnglishGlossary.translate(s) != null) return Source.ENGLISH

        val matches = words.findAll(s).toList()
        if (matches.size < 2 || matches.size > 300) return Source.NONE
        val wordCount = matches.sumOf { it.value.length }
        if (wordCount < 9) return Source.NONE
        val latinLength = s.count { it in 'A'..'Z' || it in 'a'..'z' }
        // IDs such as a product barcode plus two tiny English fragments are not prose.
        if (latinLength.toFloat() / s.length < 0.55f) return Source.NONE
        val significant = matches.count { it.value.length >= 3 }
        if (significant < 2) return Source.NONE
        return Source.ENGLISH
    }

    fun isTranslatable(raw: String): Boolean = source(raw) != Source.NONE
}
