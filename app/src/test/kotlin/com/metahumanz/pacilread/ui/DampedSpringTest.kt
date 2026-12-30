package com.metahumanz.pacilread.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DampedSpringTest {

    @Test
    fun underdampedSpringOvershootsAndSettlesAtTarget() {
        val spring = DampedSpring(initialValue = 0f)
        spring.springTo(1f, SpringSpec.TRAVEL)

        var maxSeen = 0f
        var stillRunning = true
        var steps = 0
        while (stillRunning && steps < 300) {
            stillRunning = spring.step(1f / 60f)
            if (spring.value > maxSeen) maxSeen = spring.value
            steps++
        }

        assertFalse("弹簧应在有限步内收敛", stillRunning)
        assertTrue("欠阻尼 TRAVEL 弹簧应产生轻微回弹过冲，实际最大值=$maxSeen", maxSeen > 1.005f)
        assertEquals(1f, spring.value, 0.002f)
        assertEquals(0f, spring.velocity, 0.02f)
    }

    @Test
    fun criticallyDampedSpringConvergesWithoutOvershoot() {
        val spring = DampedSpring(initialValue = 0f)
        spring.springTo(1f, SpringSpec.LIFT)

        var maxSeen = 0f
        var steps = 0
        while (spring.step(1f / 60f) && steps < 300) {
            if (spring.value > maxSeen) maxSeen = spring.value
            steps++
        }

        assertTrue("临界阻尼 LIFT 弹簧不应明显过冲，实际最大值=$maxSeen", maxSeen <= 1.002f)
        assertEquals(1f, spring.value, 0.002f)
    }

    @Test
    fun hugeFrameDeltaIsClampedAndStaysStable() {
        val spring = DampedSpring(initialValue = 0f)
        spring.springTo(2f, SpringSpec.JELLY)

        repeat(200) {
            spring.step(5f)
            assertTrue("值不应发散为 NaN/Infinite", spring.value.isFinite())
        }
        assertEquals(2f, spring.value, 0.01f)
    }

    @Test
    fun jumpToResetsVelocityAndRunningState() {
        val spring = DampedSpring(initialValue = 0f)
        spring.springTo(3f, SpringSpec.FOLLOW)
        spring.step(1f / 60f)
        assertTrue(spring.velocity > 0f)

        spring.jumpTo(1.5f)
        assertEquals(1.5f, spring.value, 0.0001f)
        assertEquals(1.5f, spring.target, 0.0001f)
        assertEquals(0f, spring.velocity, 0.0001f)
        assertTrue(spring.isSettled())
    }
}
