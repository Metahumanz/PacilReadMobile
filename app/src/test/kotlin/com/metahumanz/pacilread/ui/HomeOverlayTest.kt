package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeOverlayTest {
    @Test fun menuSpringsLightlyButSheetRestsWithoutOvershoot() {
        for (menu in listOf(true, false)) {
            val frames = (0..120).map { OverlayMotion.opening(it / 120f, menu) }
            assertEquals(0f, frames.first(), 0f)
            assertEquals(1f, frames.last(), 0f)
            assertTrue(frames.all { it in 0f..1.04f })
            if (menu) assertTrue(frames.max() > 1.01f)
            else assertTrue(frames.zipWithNext().all { (a, b) -> a <= b })
        }
    }

    @Test fun predictivePullLeavesEnoughContentVisibleToCancel() {
        for (menu in listOf(true, false)) {
            val drag = (0..100).map { OverlayMotion.predict(it / 100f, menu) }
            assertEquals(1f, drag.first(), 0f)
            assertTrue(drag.last() in 0.68f..0.80f)
            assertTrue(drag.zipWithNext().all { (a, b) -> a >= b })
        }
        assertFalse(OverlayMotion.shouldDismiss(.94f, 40f))
        assertTrue(OverlayMotion.shouldDismiss(.94f, 1200f))
        assertTrue(OverlayMotion.shouldDismiss(.55f, 0f))
        assertFalse(OverlayMotion.shouldDismiss(.55f, -800f))
    }

    @Test fun managementBarClearsDockAndCountsParentPaddingOnlyOnce() {
        fun insets(visible: Boolean, glass: Boolean, padding: Int = 10) =
            ShelfActionInsets.resolve(visible, glass, 60, 24, padding, 48, 8, 98)
        assertEquals(ShelfActionInsets(0, 0, 98), insets(false, true))
        assertEquals(ShelfActionInsets(82, 0, 138), insets(true, true))
        assertEquals(ShelfActionInsets(82, 138, 0), insets(true, false))
        assertEquals(ShelfActionInsets(0, 56, 0), insets(true, false, 95))
    }
}
