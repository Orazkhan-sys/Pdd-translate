package com.example.pddtranslator

import java.math.BigDecimal
import java.text.Normalizer

object Glossary {
    private class Rule(val re: Regex, val build: (MatchResult) -> String)
    private val cjk = Regex("[\u4E00-\u9FFF]")
    private val spaces = Regex("\\s+")
    fun hasCjk(s: String): Boolean = cjk.containsMatchIn(s)

    private val exact: Map<String, String> = mapOf(
        "首页" to "Главная",
        "聊天" to "Чаты",
        "个人中心" to "Профиль",
        "购物车" to "Корзина",
        "订单" to "Заказы",
        "搜索" to "Поиск",
        "播放" to "Воспроизвести",
        "视频" to "Видео",
        "不支持退货" to "Возврат не принимается",
        "不支持退款" to "Возврат денег не предусмотрен",
        "不支持无理由退货" to "Возврат без указания причины не предусмотрен",
        "不包邮" to "Доставка платная",
        "运费自理" to "Доставку оплачивает покупатель",
        "不含运费" to "Стоимость доставки не включена",
        "预售商品" to "Предзаказ",
        "立即购买" to "Купить сейчас",
        "加入购物车" to "Добавить в корзину",
        "确认订单" to "Подтвердить заказ",
        "优惠券" to "Купоны",
        "退款" to "Возврат денег",
        "申请退款" to "Оформить возврат денег",
        "退货退款" to "Вернуть товар и деньги",
        "退货包运费" to "Доставка при возврате включена",
        "极速退款" to "Быстрый возврат денег",
        "正品保障" to "Гарантия подлинности",
        "全场包邮" to "Бесплатная доставка",
        "包邮" to "Бесплатная доставка",
        "商品详情" to "Описание товара",
        "商品参数" to "Характеристики товара",
        "尺码表" to "Таблица размеров",
        "推荐尺码" to "Рекомендуемый размер",
        "身高体重对照表" to "Таблица размеров по росту и весу",
        "买家尺码参考" to "Рекомендации по размерам от покупателей",
        "合身" to "Подошло по размеру",
        "店铺保障" to "Гарантии магазина",
        "已发货" to "Отправлено",
        "待发货" to "Ожидает отправки",
        "物流信息" to "Доставка и отслеживание",
        "商品已售罄" to "Товар распродан",
        "查看更多" to "Показать ещё",
        "查看全部" to "Посмотреть всё",
        "收起" to "Свернуть",
        "展开" to "Развернуть",
        "收藏" to "В избранное",
        "分享" to "Поделиться",
        "售后保障" to "Поддержка после покупки",
        "联系客服" to "Связаться с продавцом",
        "查看订单" to "Посмотреть заказ",
        "查看物流" to "Отследить посылку",
        "下单" to "Оформить заказ",
        "退货" to "Вернуть товар",
        "官方旗舰" to "Офиц.",
        "爆款" to "Хит",
        "未发货可秒退" to "Возврат до отправки",
        "先用后付" to "Оплата потом",
        "百亿补贴" to "Субсидии 10 млрд",
        "大牌正品" to "Бренды, оригинал",
        "同款热销" to "Хит продаж",
        "券后" to "С купоном",
        "进店" to "В магазин",
        "已精选亮点片段" to "Выбранный фрагмент",
        "手动添加收货地址" to "Добавить адрес доставки вручную",
        "店铺优惠" to "Скидки магазина",
        "微信支付" to "WeChat Pay",
        "多多支付" to "Duoduo Pay",
        "找好友支付" to "Попросить друга оплатить",
        "更多支付方式" to "Другие способы оплаты",
        "支付宝" to "Alipay",
        "拼多多" to "Pinduoduo",
        "可绑定" to "можно привязать",
        "银行卡" to "банк. карты",
        "商品评价" to "Отзывы о товаре",
        "平台用户信息安全由中国人寿财险承保" to "Данные пользователей застрахованы (China Life)"
    )

    private val rules: List<Rule> = listOf(
        Rule(Regex("(\\d+)回头客")) { m -> m.groupValues[1] + " постоянных" },
        Rule(Regex("一周内(\\d+\\+?)人拼单")) { m -> m.groupValues[1] + " чел. за неделю" },
        Rule(Regex("好评率超(\\d+)%同款")) { m -> m.groupValues[1] + "%+ хороших отзывов" },
        Rule(Regex("""全店总售(\d+(?:\.\d+)?)万(\+?)件""")) { m ->
            val count = BigDecimal(m.groupValues[1]).movePointRight(4).stripTrailingZeros().toPlainString()
            "Продано: " + count + m.groupValues[2] + " шт."
        },
        Rule(Regex("([\\d.]+K?)人收藏")) { m -> m.groupValues[1] + " в избранном" },
        Rule(Regex("""商品评价\(([0-9.万千+Kk]+)\)""")) { m -> "Отзывы (" + m.groupValues[1] + ")" },
        Rule(Regex("(\\d+)人正在拼单")) { m -> "Сейчас покупают: " + m.groupValues[1] + " чел." },
        Rule(Regex("已有(\\d+)人拼单")) { m -> "Уже заказали: " + m.groupValues[1] + " чел." },
        Rule(Regex("""满(?:¥)?(\d+(?:\.\d+)?)(?:元)?减(?:¥)?(\d+(?:\.\d+)?)(?:元)?""")) { m ->
            "Скидка " + m.groupValues[2] + " ¥ при заказе от " + m.groupValues[1] + " ¥"
        },
        Rule(Regex("""(\d+(?:\.\d+)?)元无门槛券""")) { m -> "Купон " + m.groupValues[1] + " ¥ без минимальной суммы заказа" },
        Rule(Regex("""立减(\d+(?:\.\d+)?)元""")) { m -> "Скидка " + m.groupValues[1] + " ¥" },
        Rule(Regex("""已自动领取最佳优惠-(\d+(?:\.\d+)?)元""")) { m -> "Применена лучшая скидка: −" + m.groupValues[1] + " ¥" },
        Rule(Regex("""(不支持)?(\d+)天无理由退货""")) { m ->
            val days = m.groupValues[2]
            if (m.groupValues[1].isEmpty()) "Возврат без указания причины в течение $days дн."
            else "Возврат без указания причины в течение $days дн. не предусмотрен"
        },
        Rule(Regex("""(\d+)小时(?:内)?发货""")) { m -> "Отправка в течение " + m.groupValues[1] + " ч" },
        Rule(Regex("""(?:净重|重量)[:：]?(\d+(?:\.\d+)?)(千克|公斤|克|kg|g)""")) { m ->
            val unit = if (m.groupValues[2] in setOf("克", "g")) "г" else "кг"
            "Вес: " + m.groupValues[1] + " " + unit
        },
        Rule(Regex("(.+)官方旗舰店")) { m -> m.groupValues[1] + " · официальный магазин" }
    )

    data class Clause(val source: String, val known: String?, val separator: String = "")

    private val clauseBreak = Regex("""[，。；;！!？?·・•\n]+|,(?!\d)""")
    private val shippingPrefix = Regex("""^\s*[0-9０-９]+\s*小时(?:内)?发货""")
    private val number = Regex("""\d+(?:[.,]\d+)*""")

    private fun single(raw: String): String? {
        val s = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace('−', '-').replace('–', '-').replace('—', '-')
            .replace(spaces, "")
        exact[s]?.let { return it }
        for (rule in rules) rule.re.matchEntire(s)?.let { return rule.build(it) }
        return null
    }

    private fun separator(value: String): String = when {
        value.any { it in "。！!？?\n" } -> when {
            value.contains('？') || value.contains('?') -> "? "
            value.contains('！') || value.contains('!') -> "! "
            else -> ". "
        }
        value.any { it in "·・•" } -> " · "
        value.any { it in ";；" } -> "; "
        else -> ", "
    }

    /** Unknown clauses remain intact, including qualifiers after a known shipping prefix. */
    fun plan(raw: String): List<Clause> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        single(text)?.let { return listOf(Clause(text, it)) }
        val clauses = mutableListOf<Clause>()
        fun append(fragment: String, ending: String) {
            val source = fragment.trim()
            if (source.isEmpty()) {
                if (clauses.isNotEmpty()) {
                    val last = clauses.last()
                    clauses[clauses.lastIndex] = last.copy(separator = last.separator + ending)
                }
                return
            }
            val known = single(source)
            val prefix = if (known == null) shippingPrefix.find(source)?.value else null
            if (prefix != null && prefix.length < source.length) {
                clauses.add(Clause(prefix, single(prefix), ", "))
                val rest = source.substring(prefix.length).trim()
                clauses.add(Clause(rest, single(rest), ending))
            } else clauses.add(Clause(source, known, ending))
        }
        var start = 0
        for (boundary in clauseBreak.findAll(text)) {
            append(text.substring(start, boundary.range.first), separator(boundary.value))
            start = boundary.range.last + 1
        }
        append(text.substring(start), "")
        // Preserve full context for prose with no dictionary phrases.
        if (clauses.none { it.known != null }) return listOf(Clause(text, null))
        return clauses.map { if (!hasCjk(it.source)) it.copy(known = it.source) else it }
    }

    fun translate(raw: String): String? {
        val clauses = plan(raw)
        if (clauses.isEmpty() || clauses.any { it.known == null }) return null
        return clauses.joinToString("") { it.known.orEmpty() + it.separator }.trimEnd()
    }

    /** An incomplete machine translation must never cover the original numbers. */
    fun preservesNumbers(source: String, result: String): Boolean {
        fun numbers(s: String) = number.findAll(Normalizer.normalize(s, Normalizer.Form.NFKC))
            .map { it.value.replace(',', '.') }.groupingBy { it }.eachCount()
        val actual = numbers(result)
        return numbers(source).all { (n, count) -> (actual[n] ?: 0) >= count }
    }
}
