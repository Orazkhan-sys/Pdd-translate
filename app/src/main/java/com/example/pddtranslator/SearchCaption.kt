package com.example.pddtranslator

import java.math.BigDecimal
import java.text.Normalizer

/**
 * A single OCR label. The two anchored bands may use the on-device model.
 * The legacy full-frame path is limited to complete, known commerce phrases.
 */
internal class SearchCaption private constructor(
    val source: String,
    val sales: Boolean,
    private val parts: List<Part>,
    private val suffix: String = ""
) {
    enum class Band { PROMO, SALES, UNVERIFIED }
    private data class Part(val text: String, val russian: String?)

    val modelInputs = parts.filter { it.russian == null }.map { it.text }.distinct()

    /** Lookups only. Never cover a combined label with a partial or unsafe result. */
    fun render(lookup: (String) -> String?): String? {
        val translated = ArrayList<String>(parts.size)
        for (part in parts) {
            val value = part.russian ?: lookup(part.text)?.takeIf {
                validModelOutput(part.text, it)
            } ?: return null
            translated.add(value)
        }
        return translated.joinToString(" · ") + suffix
    }

    fun display(lookup: (String) -> String?): String? =
        render(lookup)?.let(SearchBadgeOcrPolicy::narrowRussian)

    companion object {
        private val allowed = Regex("""[\u4E00-\u9FFF0-9%+.,!()·•:~\-]+""")
        private val privateOrAction = Regex("""收货|地址|联系电话|手机号|验证码|订单|付款|支付|银行卡|客服|私信|立即购买|加入购物车|商品详情|[0-9]{9,}""")
        private val price = Regex("""^(?:原价|到手价|券后价|拼单价|单价|总价|售价|[0-9]+(?:[.,][0-9]+)?元)""")
        private val amount = Regex("""[0-9]+(?:[.,][0-9]+)?""")
        private val russian = Regex("[А-Яа-яЁё]")
        private val badgeStart = Regex("""^(?:好评(?:率)?超[0-9]{1,3}%同款|[0-9]+(?:[.,][0-9]+)?万\+?人好评|[0-9]+小时内?发货|即将售罄|即将恢复原价|鲜?立减[0-9]+元|先用后付)""")
        private val salesNumber = Regex("""^(.+?)([0-9]+(?:[.,][0-9]+)?)(万?)(\+?)(件?)$""")
        private val confusedStore = Regex("""^本店[已己巳][拼拚併](?=[0-9])""")
        private val confusedTotal = Regex("""^全店[总總]售(?=[0-9])""")
        private val incompleteCounter = Regex("""^(?:本店(?:[已己巳拼拚])?|全店[总總]?)$""")
        private val decorative = Regex("""[⏰⏱⌚🕒⏳](?:\uFE0F)?(?=仅剩|还剩|限时)""")

        // A filled ¥ square can resemble "8" or "S". Only strip an
        // isolated glyph in the icon slot of a verified promotion. In particular,
        // do not change the threshold in 满8立减, or a price or counter.
        private val discountIcon = Regex("""(^|同款|人好评)[8Ss￥¥↘↓⚡](?=(?:立减|大促直降)[0-9]{1,5}元)""")
        private val clockIcon = Regex("""(^|同款)[Oo0](?=仅剩[0-9]+件$)""")
        private val rating = Regex("""^好[评評平](?:率)?超([0-9]{1,3})%[同问][款欵]""")
        private val separator = Regex("""[·•]+(?=立减|仅剩|即将恢复原价|未发货可秒退|大促直降)""")
        private val restorePrice = Regex("""[即卽][将將]恢[复復複]原[价價]$""")

        private fun promo(raw: String): String =
            raw.replace(decorative, "").replace(restorePrice, "即将恢复原价")
                .replace(separator, "")
                .replace(rating) { "好评超" + it.groupValues[1] + "%同款" }
                .replace(discountIcon) { it.groupValues[1] }
                .replace(clockIcon) { it.groupValues[1] }

        /** Only join neighbouring fragments of one verified strip. In
         * particular, include numeric-only lines (decimal, 万 and +).
         * Never invent a new model request by joining unrelated promotions. */
        fun joinRow(fragments: List<String>, band: Band): SearchCaption? {
            if (band == Band.UNVERIFIED || fragments.size !in 2..24) return null
            val caption = read(fragments.joinToString(""), band) ?: return null
            return caption.takeIf { it.modelInputs.isEmpty() || (it.sales && it.source.any(Char::isDigit)) }
        }

        fun read(raw: String, band: Band): SearchCaption? {
            if (raw.length !in 2..70) return null
            var s = SearchBadgeOcrPolicy.normalize(Normalizer.normalize(raw, Normalizer.Form.NFKC))
            if (band == Band.SALES) {
                s = s.replace(confusedStore, "本店已拼").replace(confusedTotal, "全店总售")
                if (incompleteCounter.matches(s)) return null
            }
            if (band == Band.PROMO) s = promo(s)
            val known = SearchBadgeOcrPolicy.compactRussian(s)
            if (known != null) {
                val sales = SearchBadgeOcrPolicy.isStoreSales(s)
                if (band != Band.UNVERIFIED && sales != (band == Band.SALES)) return null
                return SearchCaption(s, sales, listOf(Part(s, known)))
            }
            // Never send arbitrary full-frame OCR, product photos, prices, links
            // or private fields to the translation queue.
            if (band == Band.UNVERIFIED || s.length !in 2..38 ||
                !allowed.matches(s) || Glossary.cjkCount(s) < 2 ||
                privateOrAction.containsMatchIn(s) || price.containsMatchIn(s)) return null

            if (band == Band.SALES) {
                // A valid counter with either of these prefixes was already
                // matched above. Never salvage a truncated or duplicated one.
                if (s.startsWith("本店已拼") || s.startsWith("全店总售")) return null
                val exact = Glossary.translate(s)
                if (exact != null && !Glossary.hasCjk(exact) && s.startsWith("已售")) {
                    return SearchCaption(s, true, listOf(Part(s, exact)))
                }
                if (s.none { it.isDigit() }) {
                    return SearchCaption(s, true, listOf(part(s)))
                }
                // Translate an unfamiliar counter's wording once. Keep the exact
                // number from each card outside the model, including 万 and +.
                val m = salesNumber.matchEntire(s)
                if (m == null) {
                    // Some counters start with a number ("286人购买"). Keep
                    // the complete phrase and validate the result before display.
                    if (!s.contains('万') && s.last() in '\u4E00'..'\u9FFF') {
                        return SearchCaption(s, true, listOf(part(s)))
                    }
                    return null
                }
                val (prefix, digits, unit, plus, pieces) = m.destructured
                if (incompleteCounter.matches(prefix) || Glossary.cjkCount(prefix) < 2 ||
                    prefix.last() !in '\u4E00'..'\u9FFF') return null
                if (unit.isEmpty() && digits.any { !it.isDigit() }) return null
                val number = if (unit == "万") {
                    BigDecimal(digits.replace(',', '.')).movePointRight(4).stripTrailingZeros().toPlainString()
                } else digits
                val suffix = " " + number + plus + if (pieces.isEmpty()) "" else " шт."
                return SearchCaption(s, true, listOf(part(prefix)), suffix)
            }

            // A row often contains a rating and a second distinct promotion.
            // Keep both even when just one of them needs machine translation.
            val head = badgeStart.find(s)?.value
            val tail = if (head == null) "" else s.drop(head.length).trimStart('·', '•')
            val parts = if (head != null && Glossary.cjkCount(tail) >= 2) {
                listOf(part(head), part(tail))
            } else listOf(part(s))
            return SearchCaption(s, false, parts)
        }

        private fun part(source: String): Part {
            val local = SearchBadgeOcrPolicy.compactRussian(source) ?: Glossary.translate(source)
            return Part(source, local?.takeIf { !Glossary.hasCjk(it) })
        }

        fun validModelOutput(source: String, result: String): Boolean {
            if (!russian.containsMatchIn(result) || Glossary.hasCjk(result) ||
                result.any { it in "₽₸€$" }) return false
            fun numbers(text: String) = amount.findAll(text).map { it.value.replace(',', '.') }.toList()
            return numbers(source) == numbers(result) &&
                source.count { it == '%' } == result.count { it == '%' } &&
                source.count { it == '+' } == result.count { it == '+' }
        }

        /** Rebuild the union on both accessibility rescans and OCR completion. */
        fun visibleTexts(ordinary: List<String>, modelInputs: Set<String>): Collection<String> {
            if (modelInputs.isEmpty()) return ordinary
            return LinkedHashSet(modelInputs).apply { addAll(ordinary) }
        }
    }
}
