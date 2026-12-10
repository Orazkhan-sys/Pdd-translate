package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class OcclusionTest {
    private fun box(l: Int, t: Int, r: Int, b: Int) = GrowLimit.Box(l, t, r, b)

    @Test fun uncoveredRowIsUnchanged() {
        val row = box(0, 100, 400, 160)
        assertEquals(row, Occlusion.visiblePart(row, listOf(box(0, 300, 400, 400))))
        assertEquals(row, Occlusion.visiblePart(row, emptyList()))
    }

    @Test fun rowUnderAPanelIsDropped() {
        // the reviews panel drawn over the old product page
        assertNull(Occlusion.visiblePart(box(40, 850, 330, 900), listOf(box(0, 270, 1160, 2300))))
    }

    @Test fun rowPartlyUnderTheHeaderIsCutToTheVisiblePart() {
        val cut = Occlusion.visiblePart(box(0, 50, 400, 130), listOf(box(0, 0, 400, 80)))
        assertEquals(box(0, 80, 400, 130), cut)
    }

    @Test fun rowPartlyUnderTheBottomBarKeepsTheTop() {
        val cut = Occlusion.visiblePart(box(0, 900, 400, 960), listOf(box(0, 930, 400, 1000)))
        assertEquals(box(0, 900, 400, 930), cut)
    }

    @Test fun rowWithLessThanHalfVisibleIsDropped() {
        assertNull(Occlusion.visiblePart(box(0, 0, 400, 100), listOf(box(0, 40, 400, 60))))
    }

    @Test fun sideOverlapKeepsTheWiderPart() {
        assertEquals(box(40, 0, 100, 50), Occlusion.visiblePart(box(0, 0, 100, 50), listOf(box(0, 0, 40, 50))))
    }

    @Test fun cornerOverlapDependsOnArea() {
        assertEquals(box(0, 0, 100, 100), Occlusion.visiblePart(box(0, 0, 100, 100), listOf(box(60, 60, 200, 200))))
        assertNull(Occlusion.visiblePart(box(0, 0, 100, 100), listOf(box(10, 10, 200, 200))))
    }
}
