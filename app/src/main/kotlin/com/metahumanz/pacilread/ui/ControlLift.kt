package com.metahumanz.pacilread.ui

import kotlin.math.min

/** Even a short tap reaches the top of the press spring before falling back. */
internal class ControlLift {
    private val spring = DampedSpring()
    private var releasing = false
    val idle get() = !releasing && spring.target == 0f && spring.isSettled()

    fun press(pressed: Boolean) {
        if (pressed) spring.springTo(1f, SpringSpec.PRESS)
        releasing = !pressed && spring.target == 1f
    }

    fun step(seconds: Float): Float {
        var remaining = seconds.coerceIn(0f, 1f)
        while (remaining > 0f) {
            if (releasing && spring.value >= .975f) {
                releasing = false
                spring.springTo(0f, SpringSpec.PRESS)
            }
            val dt = min(.016f, remaining)
            spring.step(dt)
            remaining -= dt
        }
        return spring.value
    }

    fun finish(pressed: Boolean) {
        releasing = false
        spring.jumpTo(if (pressed) 1f else 0f)
    }

    companion object {
        // Leave room in a segmented track. Full-width actions gain only a few dp.
        fun scale(lift: Float, widthDp: Float, heightDp: Float): Float {
            val extent = maxOf(widthDp, heightDp, 1f)
            val gain = if (heightDp < 39) 4f else 9f
            return 1 + lift * min(.21f, gain / extent)
        }
    }
}
