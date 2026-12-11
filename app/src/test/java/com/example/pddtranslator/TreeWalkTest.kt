package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class TreeWalkTest {
    private class N(
        override val left: Int, override val top: Int, override val right: Int, override val bottom: Int,
        override val text: String = "",
        override val scrollable: Boolean = false,
        override val clickable: Boolean = false,
        override val drawingOrder: Int = 0,
        val kids: List<N> = emptyList()
    ) : TreeWalk.Node {
        override val desc: String = ""
        override val cls: String = "View"
        override val id: String = ""
        override val visibleToUser: Boolean = true
        override val childCount: Int get() = kids.size
        override fun child(i: Int): TreeWalk.Node? = kids.getOrNull(i)
    }

    private val screen = GrowLimit.Box(0, 0, 1160, 2576)
    private fun texts(node: N, occlusion: Boolean = true, clip: GrowLimit.Box = screen): List<String> {
        val out = ArrayList<TreeWalk.Out>()
        TreeWalk.walk(node, 0, clip, out, TreeWalk.State(occlusion), 0, emptyList())
        return out.map { it.text }
    }

    // Product page (list) with a header and a bottom bar, then the reviews panel opened over it.
    private fun page(withPanel: Boolean): N {
        val list = N(0, 0, 1160, 2576, scrollable = true, kids = listOf(
            N(48, 26, 408, 80, "99%+ хороших отзывов"),          // scrolled up behind the status bar
            N(40, 820, 330, 880, "7天无理由退货"),               // return tags
            N(40, 960, 400, 1020, "商品评价(3,299)"),
            N(40, 1175, 1100, 1375, "价格却这么便宜！")
        ))
        val header = N(0, 100, 1160, 265, "4609 Sold")
        val bottom = N(0, 2336, 1160, 2576, "Купить сейчас")
        val panel = N(0, 270, 1160, 2336, scrollable = true, kids = listOf(
            N(40, 300, 400, 400, "全部(3299)"),
            N(40, 760, 1100, 1150, "很暖和，毛很漂亮")
        ))
        return N(0, 0, 1160, 2576, kids = if (withPanel) listOf(list, header, bottom, panel) else listOf(list, header, bottom))
    }

    @Test fun withoutAPanelTheListIsReadFromTop() {
        val t = texts(page(false), clip = GrowLimit.Box(0, 100, 1160, 2576))
        assertTrue("7天无理由退货" in t && "商品评价(3,299)" in t && "价格却这么便宜！" in t)
        assertFalse("rows behind the status bar must be dropped", "99%+ хороших отзывов" in t)
    }

    @Test fun oldPageUnderTheReviewsPanelIsNotReported() {
        val t = texts(page(true), clip = GrowLimit.Box(0, 100, 1160, 2576))
        assertTrue("panel content stays", "全部(3299)" in t && "很暖和，毛很漂亮" in t)
        assertFalse("old tags under the panel", "7天无理由退货" in t)
        assertFalse("old review header under the panel", "商品评价(3,299)" in t)
        assertFalse("old review under the panel", "价格却这么便宜！" in t)
    }

    @Test fun switchingOcclusionOffRestoresTheOldBehaviour() {
        val t = texts(page(true), occlusion = false, clip = GrowLimit.Box(0, 100, 1160, 2576))
        assertTrue("7天无理由退货" in t && "全部(3299)" in t)
    }

    @Test fun laterDrawingOrderCoversEvenWhenListedFirst() {
        // the header is the FIRST child but drawn last (higher elevation)
        val under = N(0, 0, 1160, 2576, scrollable = true, drawingOrder = 0, kids = listOf(N(40, 150, 400, 200, "被遮住的文字")))
        val cover = N(0, 100, 1160, 265, "Шапка", drawingOrder = 1)
        val root = N(0, 0, 1160, 2576, kids = listOf(cover, under))
        val t = texts(root)
        assertTrue("Шапка" in t)
        assertFalse("被遮住的文字" in t)
    }

    @Test fun emptyTransparentOverlayDoesNotHideThePage() {
        val list = N(0, 0, 1160, 2576, scrollable = true, kids = listOf(N(40, 500, 400, 560, "官方旗舰")))
        val overlay = N(0, 0, 1160, 2576)   // no text, not clickable: cannot cover anything
        assertEquals(listOf("官方旗舰"), texts(N(0, 0, 1160, 2576, kids = listOf(list, overlay))))
    }

    @Test fun dimmingScrimWithoutTextDoesNotHideThePage() {
        // a full-screen clickable layer (closes the dialog on tap) is only a dimmer
        val list = N(0, 0, 1160, 2576, scrollable = true, kids = listOf(N(40, 500, 400, 560, "近期热销")))
        val scrim = N(0, 0, 1160, 2576, clickable = true)
        assertEquals(listOf("近期热销"), texts(N(0, 0, 1160, 2576, kids = listOf(list, scrim))))
    }

    @Test fun rowPartlyUnderTheHeaderIsCutNotDropped() {
        val list = N(0, 0, 1160, 2576, scrollable = true, kids = listOf(N(40, 200, 700, 330, "很长的一行文字")))
        val header = N(0, 100, 1160, 265, "Заголовок")
        val out = ArrayList<TreeWalk.Out>()
        TreeWalk.walk(N(0, 0, 1160, 2576, kids = listOf(list, header)), 0, screen, out, TreeWalk.State(true), 0, emptyList())
        val row = out.first { it.text == "很长的一行文字" }
        assertEquals(265, row.vis.top)
        assertEquals(200, row.box.top)
    }

    @Test fun documentOrderIsPreserved() {
        val root = N(0, 0, 1160, 2576, kids = listOf(N(0, 10, 100, 60, "a"), N(0, 100, 100, 160, "b"), N(0, 200, 100, 260, "c")))
        assertEquals(listOf("a", "b", "c"), texts(root))
    }
}
