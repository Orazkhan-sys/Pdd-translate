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

    @Test fun countsIdeographs() {
        assertEquals(4, Glossary.cjkCount("官方旗舰 ABC"))
        assertEquals(0, Glossary.cjkCount("Анна"))
    }
}
