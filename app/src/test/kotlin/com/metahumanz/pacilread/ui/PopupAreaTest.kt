package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PopupAreaTest {
    private val area = PopupArea(left = 40, top = 192, right = 1180, bottom = 2330)

    @Test
    fun bookMenuNearTheBottomStaysAboveTheDock() {
        assertEquals(1390, area.clampTop(2120, 940))
        assertEquals(40, area.clampLeft(-60, 880))
        assertEquals(300, area.clampLeft(700, 880))
        assertEquals(610, area.clampTop(610, 940))
    }

    @Test
    fun selectionPopupAvoidsHandlesAtBothEndsOfTheScreen() {
        assertEquals(540, area.besideSelection(230, 500, 380, 40))
        assertEquals(1620, area.besideSelection(2040, 2320, 380, 40))
        assertEquals(192, area.besideSelection(420, 2260, 380, 40))
        assertEquals(1950, area.besideSelection(193, 2100, 380, 40))
    }

    @Test
    fun constrainedWindowStillHasValidMeasurementAndClampingRanges() {
        val tiny = PopupArea(60, 80, 50, 42)
        assertEquals(1, tiny.width)
        assertEquals(1, tiny.height)
        assertEquals(60, tiny.clampLeft(0, 110))
        assertEquals(80, tiny.clampTop(0, 180))
    }
}
