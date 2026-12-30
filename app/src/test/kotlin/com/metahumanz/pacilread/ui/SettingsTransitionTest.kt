package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTransitionTest {
    @Test fun detailLeavesByTheSameEdgeItEnteredInBothMotionModes() {
        for (style in listOf(SettingsTransition.SLIDE, SettingsTransition.BASIC)) {
            val pop = (0..100).map { it / 100f }
            val push = pop.reversed()
            assertTrue(push.zipWithNext().all { (a, b) ->
                style.detailOffset(a) > style.detailOffset(b) && style.parentOffset(a) > style.parentOffset(b)
            })
            assertTrue(pop.zipWithNext().all { (a, b) ->
                style.detailOffset(a) < style.detailOffset(b) && style.parentOffset(a) < style.parentOffset(b)
            })
            assertEquals(0f, style.detailOffset(0f), 0f)
            assertEquals(0f, style.parentOffset(1f), 0f)
            assertEquals(1f, style.detailOffset(1f), 0f)
            assertTrue(pop.all { style.detailAlpha(it) == 1f })
            assertTrue(style.duration(1f, true) < style.duration(1f, false))
        }
    }

    @Test fun predictivePullCanInterruptEntryAndRetraceItWithoutJumping() {
        for (start in listOf(0f, .25f, .77f, .96f)) {
            val drag = (-1..101).map { backReveal(start, it / 100f) }
            assertEquals(start, drag.first(), 0f)
            assertTrue(drag.last() in start..<1f)
            assertTrue(drag.zipWithNext().all { (a, b) -> b >= a })
            assertEquals(start, drag.reversed().last(), 0f)
            val style = SettingsTransition.SLIDE
            assertTrue(style.duration(1f - drag.last(), true) < style.duration(1f, true))
        }
    }

    @Test fun switchingSiblingColumnsDoesNotImplyAnotherLevel() {
        val style = SettingsTransition.COLUMN
        assertEquals(0f, style.detailOffset(.4f), 0f)
        assertEquals(0f, style.parentOffset(.4f), 0f)
        assertEquals(.6f, style.detailAlpha(.4f), .001f)
    }
}
