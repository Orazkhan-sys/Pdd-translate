package com.example.pddtranslator

import java.util.Locale

object Glossary {
    private class Rule(val re: Regex, val build: (MatchResult) -> String)
    private val cjk = Regex("[\u4E00-\u9FFF]")
    private val spaces = Regex("\\s+")
    fun hasCjk(s: String): Boolean = cjk.containsMatchIn(s)
    fun cjkCount(s: String): Int = cjk.findAll(s).count()

    private val exact: Map<String, String> = mapOf(
        "立即购买" to "Купить сейчас",
        "加入购物车" to "Добавить в корзину",
        "确认订单" to "Подтвердить заказ",
        "优惠券" to "Купоны",
        "退款" to "Возврат денег",
        "申请退款" to "Оформить возврат денег",
        "退货退款" to "Вернуть товар и деньги",
        "退货包运费" to "Возврат с оплатой доставки продавцом",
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
        Rule(Regex("全店总售([\\d.]+)万\\+?件")) { m -> "Продано: " + big(m.groupValues[1]) + "+ шт." },
        Rule(Regex("([\\d.]+K?)人收藏")) { m -> m.groupValues[1] + " в избранном" },
        Rule(Regex("商品评价\\((.+)\\)")) { m -> "Отзывы (" + m.groupValues[1] + ")" },
        Rule(Regex("(\\d+)人正在拼单")) { m -> "Сейчас покупают: " + m.groupValues[1] + " чел." },
        Rule(Regex("已有(\\d+)人拼单")) { m -> "Уже заказали: " + m.groupValues[1] + " чел." },
        Rule(Regex("满(\\d+)减(\\d+)")) { m -> "Скидка " + m.groupValues[2] + "¥ при заказе от " + m.groupValues[1] + "¥" },
        Rule(Regex("(\\d+)元无门槛券")) { m -> "Купон " + m.groupValues[1] + "¥ без порога" },
        Rule(Regex("立减(\\d+)元")) { m -> "Скидка " + m.groupValues[1] + "¥" },
        Rule(Regex("已自动领取最佳优惠-(\\d+)元")) { m -> "Лучшая скидка: −" + m.groupValues[1] + "¥" },
        Rule(Regex("(\\d+)天无理由退货")) { m -> "Возврат " + m.groupValues[1] + " дн." },
        Rule(Regex("(\\d+)小时发货.*")) { m -> "Отправка за " + m.groupValues[1] + " ч" },
        Rule(Regex("(.+)官方旗舰店")) { m -> m.groupValues[1] + " · офиц. магазин" }
    )

    private fun big(num: String): String {
        val total = (num.toDoubleOrNull() ?: 0.0) * 10000.0
        return if (total >= 1_000_000.0) {
            String.format(Locale.US, "%.2f", total / 1_000_000.0).replace('.', ',') + " млн"
        } else (total / 1000.0).toInt().toString() + " тыс."
    }

    private fun norm(s: String): String =
        s.replace('（', '(').replace('）', ')').replace('：', ':')
            .replace('－', '-').replace('–', '-').replace('—', '-')
            .replace(spaces, "")

    private fun single(s: String): String? {
        exact[s]?.let { return it }
        for (rule in rules) rule.re.matchEntire(s)?.let { return rule.build(it) }
        return null
    }

    fun translate(raw: String): String? {
        val s = norm(raw)
        if (s.isEmpty()) return null
        single(s)?.let { return it }
        val parts = s.split('·', '・', '•').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val out = ArrayList<String>()
        for (p in parts) out.add(single(p) ?: return null)
        return out.joinToString(" · ")
    }
}
