package com.metahumanz.pacilread.ui

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** A menu settles with a small overshoot. The heavier sheet stops at its resting edge. */
internal object OverlayMotion {
    const val MENU_MS = 450L
    const val SHEET_MS = 460L

    fun opening(elapsed: Float, menu: Boolean): Float {
        if (elapsed <= 0f) return 0f
        if (elapsed >= 1f) return 1f
        val seconds = elapsed * (if (menu) MENU_MS else SHEET_MS) * .001f
        if (!menu) {
            val x = seconds * 19f
            return 1f - (1f + x) * exp(-x)
        }
        // prism_ui popup.dart uses a unit mass, k=400 and damping ratio .754.
        val damping = 20f * .754f
        val speed = sqrt(400f - damping * damping)
        return 1f - exp(-damping * seconds) *
            (cos(speed * seconds) + damping / speed * sin(speed * seconds))
    }

    fun predict(progress: Float, menu: Boolean): Float {
        val remaining = 1f - progress.coerceIn(0f, 1f)
        return 1f - (if (menu) .30f else .26f) * (1f - remaining * remaining)
    }

    fun shouldDismiss(fraction: Float, velocityDp: Float) =
        velocityDp > 900f || (velocityDp > -600f && fraction < .72f)
}
