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
        "平台用户信息安全由中国人寿财险承保" to "Данные пользователей застрахованы (China Life)",
        // badges and tags
        "秒杀" to "Флеш-акция",
        "专卖店" to "Спецмагазин",
        "旗舰店" to "Флагман",
        "近期热销" to "Недавний хит",
        "低价好物" to "Выгодный товар",
        "即将恢复原价" to "Скоро прежняя цена",
        "假一赔十" to "Подделка: компенсация ×10",
        "所有商品包邮" to "Бесплатная доставка всех товаров",
        // product characteristics
        "生产日期" to "Дата производства",
        "保质期" to "Срок годности",
        "产地" to "Происхождение",
        "生产厂家名称" to "Производитель",
        "见包装" to "См. упаковку",
        "中国大陆" to "Материковый Китай",
        // size table (斤 = jin = 0.5 kg)
        "尺码建议" to "Подбор размера",
        "尺码参考" to "Ориентир по размеру",
        "尺码推荐" to "Рекомендуемый размер",
        "尺码" to "Размер",
        "肩宽" to "Плечи",
        "胸围" to "Обхват груди",
        "衣长" to "Длина",
        "袖长" to "Рукав",
        "体重(斤)" to "Вес (цзинь = 0,5 кг)",
        "体重对照表(斤)" to "Вес по таблице (цзинь = 0,5 кг)",
        "尺寸表(厘米)" to "Размеры (см)",
        "完善尺码信息" to "Уточнить размеры",
        "查看完整尺码" to "Все размеры",
        "添加尺码信息，为你提供更精确的尺码建议" to "Добавьте размеры для точного подбора",
        "添加" to "Добавить",
        // navigation and categories
        "顶部" to "Наверх",
        "全部" to "Все",
        "时尚套装" to "Модные комплекты",
        "休闲套装" to "Повседневные комплекты",
        "外套" to "Верхняя одежда",
        "套装" to "Комплекты",
        "裙装" to "Юбки и платья",
        "连衣裙" to "Платья",
        "上衣" to "Верх",
        "针织毛衣" to "Вязаные свитеры",
        "卫衣" to "Толстовки",
        "裤装" to "Брюки",
        "牛仔裤" to "Джинсы",
        "排行榜" to "Рейтинг",
        "品质优选" to "Отборное качество"
    )

    private val rules: List<Rule> = listOf(
        Rule(Regex("([\\d.,]+K?)回头客")) { m -> m.groupValues[1] + " постоянных" },
        Rule(Regex("([\\d.,]+K?\\+?)人好评")) { m -> m.groupValues[1] + " хороших отзывов" },
        Rule(Regex("(\\d+)小时内([\\d.,]+K?\\+?)人拼单")) { m -> m.groupValues[2] + " чел. за " + m.groupValues[1] + " ч" },
        Rule(Regex("等(\\d+)项")) { m -> "и др. (" + m.groupValues[1] + ")" },
        Rule(Regex("限购(\\d+)件")) { m -> "Лимит: " + m.groupValues[1] + " шт." },
        Rule(Regex("首件立减(\\d+)元")) { m -> "Первый товар −" + m.groupValues[1] + "¥" },
        Rule(Regex("大促直降(\\d+)元")) { m -> "Распродажа −" + m.groupValues[1] + "¥" },
        Rule(Regex("热销(\\d+)个月的经典款")) { m -> "Хит " + m.groupValues[1] + " мес." },
        Rule(Regex("热搜度超(\\d+)%同款")) { m -> "Популярнее " + m.groupValues[1] + "% аналогов" },
        Rule(Regex("(\\d+)天")) { m -> m.groupValues[1] + " дн." },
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
