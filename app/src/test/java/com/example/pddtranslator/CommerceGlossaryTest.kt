package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Stable, deterministic translations for Pinduoduo commerce UI only.
 * These examples are NOT an accuracy benchmark for ML Kit's free-form prose.
 * Unknown complete phrases must fall through to ML Kit, not be partially replaced.
 */
class CommerceGlossaryTest {
    @Test fun productLabels() {
        val cases = mapOf(
            "规格" to "Вариант товара",
            "请选择规格" to "Выберите вариант товара",
            "选择规格" to "Выбрать вариант товара",
            "颜色分类" to "Варианты цвета",
            "材质" to "Материал",
            "面料" to "Ткань",
            "尺寸" to "Размеры",
            "重量" to "Вес",
            "容量" to "Объём",
            "净含量" to "Масса нетто",
            "数量" to "Количество",
            "单价" to "Цена за единицу",
            "总价" to "Общая стоимость",
            "品牌" to "Бренд",
            "型号" to "Модель",
            "商品属性" to "Свойства товара",
            "规格参数" to "Характеристики",
            "有货" to "В наличии",
            "无货" to "Нет в наличии",
            "现货" to "В наличии",
            "预售" to "Предзаказ",
            "库存不足" to "Недостаточно товара на складе",
            "尺码选择" to "Выбор размера"
        )
        for ((input, expected) in cases) {
            assertEquals("Unexpected meaning for: $input", expected, Glossary.translate(input))
        }
    }

    @Test fun deliveryLabels() {
        val cases = mapOf(
            "免运费" to "Бесплатная доставка",
            "运费" to "Стоимость доставки",
            "配送方式" to "Способ доставки",
            "送货上门" to "Доставка до двери",
            "预计送达" to "Ожидаемая доставка",
            "发货时间" to "Срок отправки",
            "物流公司" to "Служба доставки",
            "运单号" to "Номер отслеживания",
            "订单详情" to "Детали заказа",
            "订单编号" to "Номер заказа",
            "待付款" to "Ожидает оплаты",
            "待收货" to "Ожидает получения",
            "待评价" to "Ожидает отзыва",
            "已签收" to "Получено",
            "确认收货" to "Подтвердить получение"
        )
        for ((input, expected) in cases) {
            assertEquals("Unexpected meaning for: $input", expected, Glossary.translate(input))
        }
    }

    @Test fun checkoutLabels() {
        val cases = mapOf(
            "提交订单" to "Оформить заказ",
            "立即支付" to "Оплатить сейчас",
            "确认支付" to "Подтвердить оплату",
            "支付成功" to "Оплата прошла",
            "支付失败" to "Ошибка оплаты",
            "实付款" to "Фактически оплачено",
            "应付款" to "К оплате",
            "优惠金额" to "Сумма скидки",
            "领券" to "Получить купон",
            "券后价" to "Цена с купоном",
            "到手价" to "Итоговая цена",
            "原价" to "Первоначальная цена",
            "拼单价" to "Цена при совместной покупке",
            "单独购买" to "Купить отдельно",
            "参与拼单" to "Присоединиться к совместной покупке",
            "拼单成功" to "Совместная покупка оформлена",
            "仅退款" to "Только возврат денег",
            "退款金额" to "Сумма возврата",
            "退款成功" to "Деньги возвращены",
            "退款中" to "Возврат денег обрабатывается",
            "收货地址" to "Адрес доставки",
            "收货人" to "Получатель",
            "联系电话" to "Контактный телефон",
            "修改地址" to "Изменить адрес",
            "默认地址" to "Адрес по умолчанию"
        )
        for ((input, expected) in cases) {
            assertEquals("Unexpected meaning for: $input", expected, Glossary.translate(input))
        }
    }

    @Test fun pricesAndCountsKeepTheirNumbers() {
        val cases = mapOf(
            "券后29元" to "Цена с купоном: 29 ¥",
            "券后价29.9元" to "Цена с купоном: 29.9 ¥",
            "到手价199.50元" to "Итоговая цена: 199.50 ¥",
            "原价399元" to "Первоначальная цена: 399 ¥",
            "19.9元起" to "От 19.9 ¥",
            "7元" to "7 ¥",
            "仅剩3件" to "Осталось всего 3 шт.",
            "剩余18件" to "Осталось 18 шт.",
            "已售200件" to "Продано 200 шт.",
            "2件起购" to "Минимальный заказ: 2 шт.",
            "6件装" to "В упаковке 6 шт.",
            "3天内发货" to "Отправка в течение 3 дн.",
            "预计5天送达" to "Ожидаемая доставка: 5 дн."
        )
        for ((input, expected) in cases) {
            assertEquals("Bad number or money units: $input", expected, Glossary.translate(input))
        }
    }

    @Test fun convertsMainlandJinSizeAdviceOnlyWhenExplicit() {
        val cases = mapOf(
            "建议体重80-100斤" to "Рекомендуемый вес: 40–50 кг",
            "体重90～111斤" to "Вес: 45–55,5 кг",
            "建议体重81至119斤" to "Рекомендуемый вес: 40,5–59,5 кг"
        )
        for ((input, expected) in cases) {
            assertEquals("Wrong size/weight interpretation: $input", expected, Glossary.translate(input))
        }
    }

    @Test fun neverSubstitutesAnUnmatchedFragmentInAFullSentence() {
        val unknown = listOf(
            "价格却这么便宜！",
            "这款商品非常适合日常使用",
            "请确认收货地址是否正确",
            "售后服务非常满意",
            "20元优惠券",
            "50元包邮",
            "退款中请耐心等待",
            "颜色真的很好看"
        )
        for (input in unknown) {
            assertNull("Unknown context should use the ML Kit fallback: $input",
                Glossary.translate(input))
        }
    }

    @Test fun composedBadgesOnlyWhenEveryPartIsKnown() {
        assertEquals("Цвет · Материал", Glossary.translate("颜色 · 材质"))
        assertEquals("Вариант товара · Осталось 2 шт.",
            Glossary.translate("规格 • 剩余2件"))
        assertNull(Glossary.translate("颜色 · 这款很好看"))
        assertEquals("Выберите вариант товара", Glossary.translate(" 请 选择 规格 "))
    }
}
