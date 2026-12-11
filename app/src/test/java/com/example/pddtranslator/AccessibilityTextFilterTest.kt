package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class AccessibilityTextFilterTest {
    private fun pick(
        text: String = "",
        desc: String = "",
        cls: String = "View",
        id: String = "",
        count: Int = 0,
        width: Int = 180,
        height: Int = 48
    ) = AccessibilityTextFilter.candidate(text, desc, cls, id, count, width, height, 3f)

    @Test fun skipImageAndGalleryDescriptions() {
        assertNull(pick(desc = "商品风格图"))
        assertNull(pick(desc = "商品风格图1"))
        assertNull(pick(desc = "图"))
        assertNull(pick(desc = "播放"))
        assertNull(pick(desc = "视频3"))
        assertNull(pick(desc = "款式"))
        assertNull(pick(desc = "随便什么中国文字", cls = "ImageView"))
        assertNull(pick(desc = "随便什么中国文字", id = "com.xunmeng.pinduoduo:id/product_thumbnail"))
        assertNull(pick(desc = "这是照片描述", width = 980, height = 670))
        assertNull(pick(text = "商品风格图"))
    }

    @Test fun keepRealProductUiText() {
        assertEquals("券后", pick(text = "券后"))
        assertEquals("20元无门槛券", pick(text = "20元无门槛券"))
        assertEquals("官方旗舰", pick(text = "官方旗舰", cls = "TextView"))
        assertEquals("立即购买", pick(text = "立即购买", cls = "Button"))
        assertEquals("7天无理由退货", pick(desc = "7天无理由退货", cls = "View"))
        assertEquals("款式", pick(text = "款式", cls = "TextView"))
    }

    @Test fun ignoreForeignAndNonLeafAlt() {
        assertEquals("2026 Winter New Women's Jacket", pick(text = "2026 Winter New Women's Jacket"))
        assertNull(pick(desc = "立即购买", count = 2))
        assertNull(pick(text = ""))
    }

    @Test fun translatesEnglishLabelsButNotMediaAlt() {
        assertEquals("Free shipping", pick(text = "Free shipping", cls = "TextView"))
        assertEquals("Size", pick(text = "Size", cls = "TextView"))
        assertEquals("Only 3 left", pick(text = "Only 3 left", cls = "TextView"))
        assertEquals("Lightweight breathable cotton jacket", pick(text = "Lightweight breathable cotton jacket", cls = "TextView"))
        assertNull(pick(desc = "Product image", cls = "View"))
        assertNull(pick(desc = "Product style image", cls = "View"))
        assertNull(pick(desc = "Image 2", cls = "View"))
        assertNull(pick(desc = "Play video", cls = "ImageView"))
        assertNull(pick(desc = "Women's casual jacket", cls = "ImageView"))
        assertNull(pick(desc = "Winter cotton jacket", width = 980, height = 670))
    }

    @Test fun skipEnglishBrandAndModels() {
        assertNull(pick(text = "Nike"))
        assertNull(pick(text = "Nike Air Max 270"))
        assertNull(pick(text = "iPhone 16 Pro Max"))
        assertNull(pick(text = "XL"))
        assertNull(pick(text = "128GB"))
        assertNull(pick(text = "USB-C"))
        assertNull(pick(text = "MX1234"))
        assertNull(pick(text = "https://shop.example.com/item"))
        assertNull(pick(text = "Анна Иванова"))
    }

    @Test fun doNotTranslateShortMixedNames() {
        assertNull(pick(text = "Анна 安娜", cls = "TextView"))
        assertNotNull(pick(text = "质量很好，物流很快，面料很舒服，推荐购买，下次还会回购 размер L", cls = "TextView"))
    }
}
