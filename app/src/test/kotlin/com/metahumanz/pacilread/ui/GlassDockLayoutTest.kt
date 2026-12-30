package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassDockLayoutTest {
    @Test
    fun blurBudgetTracksDensityWithoutChangingTheOpticalLayer() {
        for (density in listOf(1f, 1.5f, 2f, 2.625f, 3.5f, 4f)) {
            val normal = GlassDockLayout.hazeStep(density, false)
            val ultra = GlassDockLayout.hazeStep(density, true)
            assertTrue(normal >= ultra && ultra >= 6)
            assertTrue((360 * density / normal).toInt() <= 104)
        }
        assertEquals(10, GlassDockLayout.hazeStep(2.625f, false))
    }

    @Test
    fun raisedLensClearsGestureHandleEvenWithSmallOrHiddenInset() {
        val density = 535f / 160
        for (inset in listOf(0, 40, 66, 80, 112)) {
            val layout = GlassDockLayout.resolve(true, density, inset, hasButtons = false)
            assertEquals(inset, layout.extension)
            assertEquals(maxOf(70, inset), layout.bottomMargin)
            val liftedBottom = layout.bottomMargin - (70f * 1.05f - 62f) * density / 2
            assertTrue(liftedBottom > 12 * density)
        }
    }

    @Test
    fun systemButtonsAndNonGlassPagesKeepTheirOwnReservedSpace() {
        assertEquals(GlassDockLayout(0, 36), GlassDockLayout.resolve(true, 3f, 144, true))
        assertEquals(GlassDockLayout(0, 0), GlassDockLayout.resolve(false, 3f, 72, false))
        assertEquals(GlassDockLayout(0, 0), GlassDockLayout.resolve(false, 3f, 144, true))
    }

    @Test
    fun fourShortLabelsShareTheLensShoulders() {
        val width = 1220f / (535f / 160) - 42f
        val padding = GlassDockLayout.sidePaddingDp(width, 4)
        val cell = (width - 2 * padding) / 4
        assertEquals(94f, cell + 2 * (padding - 4f), 0.01f)
        assertEquals(14f, GlassDockLayout.sidePaddingDp(278f, 4), 0.01f)
        assertEquals(8f, GlassDockLayout.sidePaddingDp(274f, 3), 0.01f)
    }
}
