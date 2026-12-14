package com.example.pddtranslator

/**
 * Deliberately narrow screen-OCR scope: commerce badges underneath search
 * result cards, NOT generic text on product photographs, order pages or chat.
 * All character recognition runs on-device and is opt-in.
 */
object SearchBadgeOcrPolicy {
    private val space = Regex("[\\s\\u00A0\\u200B]+")
    private val strongBadge = Regex("""^(?:[0-9]+(?:[.,][0-9]+)?万\\+?人好评|[0-9]+(?:[.,][0-9]+)?万\\+?人拼单)$""")
    private val otherBadges = setOf(
        "未发货可秒退", "正品发票", "先用后付",
        "即将恢复原价", "厂家直销", "极速发货"
    )

    fun normalize(raw: String): String = raw.trim()
        .replace(space, "")
        .replace('％', '%').replace('＋', '+')
        .replace('（', '(').replace('）', ')')

    fun translationFor(raw: String): String? {
        val s = normalize(raw)
        if (!SearchBadgeClassifier.isWholeBadge(s) &&
            !strongBadge.matches(s) && s !in otherBadges) return null
        return Glossary.translate(s)
    }

    /**
     * Only a search page with a visible search category/filter cue is eligible.
     * Text and full images are not stored; this is a strict trigger to avoid
     * reading purchase/checkout/address screens.
     */
    fun isSearchPage(labels: Collection<String>): Boolean {
        val compact = labels.map(::normalize)
        val category = compact.any {
            it == "商品" || it == "货品" || it == "Товар" ||
                it == "商品搜索" || it == "搜索商品" || it == "Поиск"
        }
        val sorting = compact.any {
            it == "综合" || it == "销量" || it == "价格" || it == "筛选" ||
                it == "品牌" || it == "Актуальность" || it == "Продажи" ||
                it == "Цена" || it == "Бренд"
        }
        return category && sorting
    }

    /** Avoid the status/search bar and tiny or huge bounding boxes. */
    fun isMetadataSized(left: Int, top: Int, right: Int, bottom: Int,
                        screenW: Int, screenH: Int, density: Float): Boolean {
        if (screenW <= 0 || screenH <= 0) return false
        val d = density.coerceAtLeast(0.5f)
        val w = right - left
        val h = bottom - top
        return left >= 0 && top > screenH * 0.17f && right <= screenW &&
            bottom <= screenH * 0.95f && w in (18f * d).toInt()..(screenW / 2) &&
            h in (7f * d).toInt()..(35f * d)
    }
}
