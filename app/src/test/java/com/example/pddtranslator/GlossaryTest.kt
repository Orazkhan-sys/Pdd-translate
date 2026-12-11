package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class GlossaryTest {
    @Test fun translatesStringsSeenInRealScreens() {
        assertEquals("Офиц.", Glossary.translate("官方旗舰"))
        assertEquals("Купон 20¥ без порога", Glossary.translate("20元无门槛券"))
        assertEquals("Продано: 1,45 млн+ шт.", Glossary.translate("全店总售145万+件"))
        assertEquals(
            "Возврат 7 дн. · Возврат до отправки · Отправка за 48 ч",
            Glossary.translate("7天无理由退货 · 未发货可秒退 · 48小时发货等4项")
        )
        assertNull(Glossary.translate("价格却这么便宜！"))
    }

    @Test fun translatesTagsFromTheLatestScreens() {
        assertEquals("28K хороших отзывов", Glossary.translate("28K人好评"))
        assertEquals("4,1K постоянных", Glossary.translate("4,1K回头客"))
        assertEquals("100+ чел. за 24 ч", Glossary.translate("24小时内100+人拼单"))
        assertEquals("3,1K+ чел. за 24 ч", Glossary.translate("24小时内3,1K+人拼单"))
        assertEquals("и др. (6)", Glossary.translate("等6项"))
        assertEquals("Лимит: 1 шт.", Glossary.translate("限购1件"))
        assertEquals("Первый товар −10¥", Glossary.translate("首件立减10元"))
        assertEquals("Дата производства", Glossary.translate("生产日期"))
        assertEquals("365 дн.", Glossary.translate("365天"))
        assertEquals("Вес (цзинь = 0,5 кг)", Glossary.translate("体重 (斤)"))
        assertEquals("Размеры (см)", Glossary.translate("尺寸表 (厘米)"))
        assertEquals("Обхват груди", Glossary.translate("胸围"))
    }

    @Test fun countsIdeographs() {
        assertEquals(4, Glossary.cjkCount("官方旗舰 ABC"))
        assertEquals(0, Glossary.cjkCount("Анна"))
    }
}
