package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassPanelStyleTest {
    @Test
    fun liveBatchBarUsesSmallerBuffersButKeepsTheSameSampleRegion() {
        for (ultra in listOf(false, true)) {
            val menu = GlassPanelCapture(1024, 156, 2.625f, ultra)
            val live = GlassPanelCapture(1024, 156, 2.625f, ultra, live = true)
            assertEquals(menu.widthPx, live.widthPx)
            assertEquals(menu.heightPx, live.heightPx)
            assertTrue(live.detailWidth * live.detailHeight * 2 < menu.detailWidth * menu.detailHeight)
            assertTrue(live.hazeWidth < menu.hazeWidth)
            assertTrue(live.detailWidth > 2 * live.hazeWidth)
        }
    }

    @Test
    fun pageSamplingHasRoomForMotionAndIndependentDetailEvenOnLargeScreens() {
        for (ultra in listOf(false, true)) {
            for ((w, h) in listOf(760 to 157, 1080 to 2400, 3840 to 2160, 160 to 58)) {
                val capture = GlassPanelCapture(w, h, 2.625f, ultra)
                assertTrue(capture.inset >= 20 * 2.625f)
                assertEquals(w + 2 * capture.inset, capture.widthPx)
                assertEquals(h + 2 * capture.inset, capture.heightPx)
                assertTrue(capture.detailWidth > capture.hazeWidth)
                assertTrue(capture.detailHeight > capture.hazeHeight)
                val pixels = capture.detailWidth * capture.detailHeight
                assertTrue(pixels < if (ultra) 1_210_000 else 690_000)
            }
        }
    }

    @Test
    fun opacityRespondsToThemeAndModeWithoutErasingRefraction() {
        for (style in GlassPanelStyle.entries) {
            val regular = style.tintOpacity(false, false, 82)
            assertTrue(style.tintOpacity(false, true, 82) < regular)
            assertTrue(style.tintOpacity(true, false, 82) > regular)
            assertTrue(style.tintOpacity(false, false, 20) < regular)
            assertTrue(style.tintOpacity(false, false, 100) > regular)
            assertTrue(style.tintOpacity(true, false, 100) < 1f)
        }
        assertTrue(GlassPanelStyle.EDIT.haze < GlassPanelStyle.DROPDOWN.haze)
        assertTrue(GlassPanelStyle.MENU.blur < GlassPanelStyle.DROPDOWN.blur)
        assertTrue(GlassPanelStyle.MENU.isMenu && GlassPanelStyle.DROPDOWN.isMenu)
        assertTrue(!GlassPanelStyle.EDIT.isMenu && !GlassPanelStyle.CHROME.isMenu)
    }

    @Test
    fun readerStyleUsesSoftTranslucentFrostedGlass() {
        val reader = GlassPanelStyle.READER
        assertTrue(!reader.isMenu)
        assertTrue(reader.softBevel)
        assertTrue(reader.blur >= 12f)
        assertTrue(reader.haze >= 0.95f)
        assertTrue(reader.rimStrength > GlassPanelStyle.MENU.rimStrength)
        assertTrue(reader.rimStrength < GlassPanelStyle.CHROME.rimStrength)
        assertTrue(reader.radius(20) in 20f..28f)
        assertTrue(reader.tintOpacity(false, false, 82) < 0.75f)
        assertTrue(reader.tintOpacity(true, false, 82) < 0.85f)
    }
}
