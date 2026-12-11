package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

class PlateGeometryTest {
    private fun box(l: Int, t: Int, r: Int, b: Int) = GrowLimit.Box(l, t, r, b)

    @Test fun wideEnoughPlateKeepsItsWidthAndGrowsDown() {
        val e = PlateGeometry.expandedBox(box(40, 500, 1100, 560), 200, 696, 1160, 2576, 100, 24)
        assertEquals(box(40, 500, 1100, 700), e)
    }

    @Test fun narrowPlateGetsWiderAndStaysOnScreen() {
        val e = PlateGeometry.expandedBox(box(900, 500, 1000, 560), 150, 696, 1160, 2576, 100, 24)
        assertEquals(696, e.width())
        assertTrue(e.left >= 24 && e.right <= 1160 - 24)
    }

    @Test fun plateNearTheBottomMovesUp() {
        val e = PlateGeometry.expandedBox(box(40, 2400, 600, 2460), 300, 696, 1160, 2576, 100, 24)
        assertEquals(2576 - 24, e.bottom)
        assertEquals(300, e.height())
    }

    @Test fun neverTallerThanTheScreen() {
        val e = PlateGeometry.expandedBox(box(40, 500, 600, 560), 9000, 696, 1160, 2576, 100, 24)
        assertEquals(100, e.top)
        assertEquals(2576 - 24, e.bottom)
    }

    @Test fun zoneIsAtLeastAFingerBig() {
        val z = PlateGeometry.zoneBox(box(100, 500, 180, 530), true, 120)
        assertTrue(z.width() >= 120 && z.height() >= 120)
        assertTrue(z.left <= 100 && z.right >= 180)
    }

    @Test fun ellipsisZoneIsTheRightPart() {
        val z = PlateGeometry.zoneBox(box(100, 500, 1100, 600), false, 120)
        assertEquals(1100, z.right)
        assertEquals(120, z.width()) // exactly the minimum touch target, never 40% of a wide card
        assertEquals(980, z.left)
        val narrow = PlateGeometry.zoneBox(box(100, 500, 200, 600), false, 120)
        assertEquals(100, narrow.width())   // never wider than the plate itself
    }

    @Test fun aWideReviewOnlyBlocksItsRightmostTapTarget() {
        val plate = box(20, 500, 1100, 560)
        val z = PlateGeometry.zoneBox(plate, false, 132)
        assertEquals(132, z.width())
        assertEquals(1100, z.right)
        assertTrue(z.left > plate.left + plate.width() / 2)
    }

    @Test fun userExplicitlyChoosingWholePlateStillGetsWholeZone() {
        val plate = box(20, 500, 1100, 560)
        val z = PlateGeometry.zoneBox(plate, true, 132)
        assertEquals(plate.width(), z.width())
        assertEquals(plate.left, z.left)
    }
}
