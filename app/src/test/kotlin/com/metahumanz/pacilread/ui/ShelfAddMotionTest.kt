package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfAddMotionTest {
    private val motion = ShelfAddMotion(160f, 106f, 138f, 30f, 44f)

    @Test fun touchAndMenuShareOneClockWithoutSkippingTheMorph() {
        assertEquals(0f, ShelfAddMotion.openingFraction(0f, 0, 1f), 0f)
        assertEquals(.1f, ShelfAddMotion.openingFraction(0f, 45, 1f), .001f)
        assertEquals(.05f, ShelfAddMotion.openingFraction(0f, 45, 2f), .001f)
        assertEquals(.12f, ShelfAddMotion.openingFraction(0f, 560, 1f), .001f)
        assertEquals(.8f, ShelfAddMotion.openingFraction(.8f, 40, 1f), .001f)
        assertEquals(1f, ShelfAddMotion.openingFraction(1f, 2200, 0f), 0f)
    }

    @Test fun buttonAndMenuMatchAtBothHandoffs() {
        val idle = motion.open(0f)
        val open = motion.open(1f)
        assertEquals(22f, idle.buttonRadius, .001f)
        assertEquals(138f, idle.buttonX, .001f)
        assertEquals(30f, idle.buttonY, .001f)
        assertEquals(0f, idle.content, 0f)
        assertEquals(1f, idle.glyph, 0f)
        assertEquals(160f, open.width, .001f)
        assertEquals(106f, open.height, .001f)
        assertEquals(24f, open.radius, .001f)
        assertEquals(1f, open.content, 0f)
        assertEquals(0f, open.glyph, 0f)
        assertEquals(idle, motion.close(open, 1f))
    }

    @Test fun interruptedReturnsStartFromTheActualFrame() {
        for (menu in listOf(motion, ShelfAddMotion(128f, 150f, 106f, 22f, 44f))) {
            for (start in 0..30) {
                val partial = menu.open(start / 30f)
                assertEquals(partial, menu.close(partial, 0f))
                for (step in 0..60) {
                    val f = menu.close(partial, step / 60f)
                    assertTrue(f.width > 0 && f.height > 0 && f.buttonRadius > 0)
                    assertTrue(f.content in 0f..1f && f.glyph in 0f..1f && f.material in 0f..1f)
                    assertTrue(f.x.isFinite() && f.y.isFinite() && f.radius.isFinite())
                }
                assertEquals(menu.open(0f), menu.close(partial, 1f))
            }
        }
    }

    @Test fun returnRevealsTheSymbolWhileGlassIsStillMoving() {
        val start = motion.open(1f)
        val early = motion.close(start, .2f)
        assertEquals(0f, early.content, .001f)
        assertTrue(early.glyph > .25f)
        assertTrue(early.width > 70f)
        assertTrue(motion.close(start, .5f).buttonY < motion.open(0f).buttonY)
    }

    @Test fun quickPressStillLiftsAndReleasesWithoutGrowingIntoNeighbours() {
        val lift = ControlLift()
        assertTrue(lift.idle)
        lift.press(false)
        assertTrue(lift.idle)
        lift.press(true)
        lift.press(false)
        assertTrue(!lift.idle)
        val peak = (0..80).maxOf { lift.step(.01f) }
        assertTrue(peak in .97f..1.12f)
        assertEquals(0f, lift.step(.4f), .001f)
        assertTrue(lift.idle)
        for (width in listOf(44f, 72f, 152f, 340f)) {
            val s = ControlLift.scale(peak, width, 44f)
            assertTrue(s > 1f && (s - 1f) * width <= 10.1f)
        }
        assertTrue(ControlLift.scale(1f, 38f, 38f) < ControlLift.scale(1f, 44f, 44f))
    }
}
