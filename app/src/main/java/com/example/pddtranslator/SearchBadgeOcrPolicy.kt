package com.example.pddtranslator

/**
 * Deliberately narrow screen-OCR scope: commerce badges underneath search
 * result cards, NOT generic text on product photographs, order pages or chat.
 * All character recognition runs on-device and is opt-in.
 */
object SearchBadgeOcrPolicy {
    private val space = Regex("[\\s\\u00A0\\u200B-\\u200D]+")
    private val strongBadge = Regex("""^[0-9]+(?:[.,][0-9]+)?万\+?人(?:好评|拼单)$""")
    private val straightDiscount = Regex("""^(?:鲜?立减|大促直降)([0-9]{1,5})元$""")
    private val storeSales = Regex("""^(?:本店已拼|全店总售)[0-9]+(?:(?:[.,][0-9]+)?万)?\+?件?$""")
    private val icon = Regex("""[￥¥↘↓⚡](?=立减|大促直降)""")
    private val combined = Regex("""^([0-9]+(?:[.,][0-9]+)?万\+?人好评)(?:鲜?立减|大促直降)([0-9]{1,5})元$""")
    private val discountThenPrice = Regex("""^(?:鲜?立减|大促直降)([0-9]{1,5})元即将恢复原价$""")
    private val limitedStock = Regex("""^(?:好评(?:率)?超([0-9]{1,3})%同款)?仅剩([0-9]{1,5})件$""")
    private val otherBadges = setOf(
        "未发货可秒退", "正品发票", "先用后付",
        "即将恢复原价", "厂家直销", "极速发货"
    )

    fun normalize(raw: String): String = raw.trim()
        .replace(space, "")
        .replace('％', '%').replace('＋', '+').replace('．', '.')
        .replace('（', '(').replace('）', ')')
        .replace(icon, "")

    fun isStoreSales(raw: String): Boolean = storeSales.matches(normalize(raw))

    fun translationFor(raw: String): String? {
        val s = normalize(raw)
        if (s == "即将恢复原价未发货可秒退") return "Скоро прежняя цена · Возврат до отправки"
        discountThenPrice.matchEntire(s)?.let {
            return "−" + it.groupValues[1] + " ¥ · Скоро прежняя цена"
        }
        limitedStock.matchEntire(s)?.let {
            val ranking = it.groupValues[1]
            val stock = "Осталось всего " + it.groupValues[2] + " шт."
            return if (ranking.isEmpty()) stock else "Лучше $ranking% аналогов · $stock"
        }
        combined.matchEntire(s)?.let { m ->
            val reviews = Glossary.translate(m.groupValues[1]) ?: return null
            return reviews + " · −" + m.groupValues[2] + " ¥"
        }
        if (ranking.matches(s) || strongBadge.matches(s) || storeSales.matches(s) ||
            straightDiscount.matches(s) || s in otherBadges) return Glossary.translate(s)
        return null
    }

    private val ranking = Regex("""^好评(?:率)?超([0-9]{1,3})%同款(?:(?:鲜)?立减([0-9]+)元|即将恢复原价)?$""")

    /** Compact Russian wording that fits below a product tile. */
    fun compactRussian(raw: String): String? {
        val s = normalize(raw)
        val fallback = translationFor(s) ?: return null
        ranking.matchEntire(s)?.let { m ->
            val prefix = "Лучше " + m.groupValues[1] + "% аналогов"
            return when {
                m.groupValues[2].isNotEmpty() ->
                    prefix + " · −" + m.groupValues[2] + " ¥"
                s.endsWith("即将恢复原价") -> prefix + " · Цена скоро вырастет"
                else -> prefix
            }
        }
        if (s.startsWith("全店总售")) return fallback.removeSuffix(" шт.")
        if (s.startsWith("本店已拼")) {
            return fallback.replace("Совместных покупок в магазине:", "Купили:")
        }
        return fallback
    }

    // Pick the same wording for a known search badge before measuring its
    // layout. A few pixels of OCR jitter must never select a different phrase.
    private val discountAmount = Regex("""(?:Скидка |−)([0-9]+) *¥""")
    fun narrowRussian(text: String): String = text
        .replace("Скоро прежняя цена", "Скоро дороже")
        .replace("Цена скоро вырастет", "Скоро дороже")
        .replace("% аналогов", "%")
        .replace("Хороших отзывов: ", "Хвалят ")
        .replace("Возврат до отправки", "Возврат до отгр.")
        .replace("Осталось всего ", "Осталось ")
        .replace("Отправка за ", "За ")
        .replace(discountAmount) { "−" + it.groupValues[1] + " ¥" }
        .replace("Распродажа ", "")

    /**
     * Only a search page with a visible search category/filter cue is eligible.
     * Text and full images are not stored; this is a strict trigger to avoid
     * reading purchase/checkout/address screens.
     */
    fun isSearchPage(labels: Collection<String>): Boolean {
        val compact = labels.map(::normalize)
        // The short category control and TWO separate sorting controls are
        // required. Never trigger on "商品详情" + "价格" (a product details page).
        // Android may append ▼/▾ after a native header label.
        fun matchesControl(label: String, token: String): Boolean =
            label.startsWith(token) &&
                label.drop(token.length).all { !it.isLetterOrDigit() }

        val categoryTokens = listOf(
            "商品", "货品", "Товар", "商品搜索", "搜索商品", "Поиск"
        )
        val sortingTokens = listOf(
            "综合", "销量", "价格", "筛选", "品牌",
            "Актуальность", "Продажи", "Цена", "Бренд", "销量优先", "综合排序"
        )
        val category = compact.any { label ->
            label.length <= 24 && categoryTokens.any { matchesControl(label, it) }
        }
        val sorting = sortingTokens.count { token ->
            compact.any { label ->
                label.length <= 32 && matchesControl(label, token)
            }
        }
        return category && sorting >= 2
    }

    /**
     * ML Kit can split one short promotional caption into independent OCR
     * elements ("好评超", "87%", "同款", "立减", "15元").
     * A character can be its own element. Do not stop at the first digit.
     * Returned indices refer to the original elements and preserve geometry.
     */
    data class Run(val first: Int, val last: Int, val source: String)

    fun findRuns(elements: List<String>): List<Run> {
        val output = ArrayList<Run>()
        var cursor = 0
        while (cursor < elements.size) {
            var best: Run? = null
            var combined = ""
            for (end in cursor until minOf(elements.size, cursor + 24)) {
                combined += elements[end]
                if (combined.length > 70) break
                val next = elements.getOrNull(end + 1)?.trim()?.firstOrNull()
                val partialNumber = next != null && (next.isDigit() || next in ".,．万＋+")
                if (translationFor(combined) != null && !(partialNumber && isStoreSales(combined))) {
                    best = Run(cursor, end, normalize(combined))
                }
            }
            if (best != null) {
                output.add(best)
                cursor = best.last + 1
            } else {
                cursor++
            }
        }
        return output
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
            h in (5f * d).toInt()..(42f * d).toInt()
    }
}
