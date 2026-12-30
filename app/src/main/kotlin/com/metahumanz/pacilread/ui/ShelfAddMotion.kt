package com.metahumanz.pacilread.ui

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Two connected surfaces in dp, relative to the resting menu. Only paint moves. */
internal data class ShelfAddFrame(
    val x: Float, val y: Float, val width: Float, val height: Float, val radius: Float,
    val buttonX: Float, val buttonY: Float, val buttonRadius: Float, val join: Float,
    val material: Float, val glyph: Float, val content: Float, val blur: Float,
) {
    fun toward(to: ShelfAddFrame, t: Float): ShelfAddFrame {
        if (t <= 0f) return this
        if (t >= 1f) return to
        fun mix(a: Float, b: Float) = a + (b - a) * t
        return ShelfAddFrame(
            mix(x, to.x), mix(y, to.y), mix(width, to.width), mix(height, to.height),
            mix(radius, to.radius), mix(buttonX, to.buttonX), mix(buttonY, to.buttonY),
            mix(buttonRadius, to.buttonRadius), mix(join, to.join),
            mix(material, to.material), mix(glyph, to.glyph), mix(content, to.content), mix(blur, to.blur),
        )
    }
}

/** The add menu opens on touch down. Closing has its own spring, even if interrupted. */
internal class ShelfAddMotion(
    private val width: Float, private val height: Float,
    private val anchorX: Float, private val anchorY: Float, private val diameter: Float,
) {
    private val restRadius = min(24f, min(width, height) / 2)
    private val offset = height / 2 - anchorY
    private val small = diameter * .41f

    fun open(fraction: Float): ShelfAddFrame {
        val time = fraction.coerceIn(0f, 1f) * OverlayMotion.MENU_MS * .001f
        val u = OverlayMotion.opening(fraction, true)
        val p = u.coerceIn(0f, 1f)
        val w = small + (width - small) * u
        val h = w * (1 + (height / width - 1) * u)
        val dip = (min(1f, kotlin.math.abs(offset) / 30) * 23 + kotlin.math.abs(offset) * .124f) *
            peak(time, .098f, 3.3f) * kotlin.math.sign(offset)
        // Rounding relaxes a beat after the glass starts travelling.
        val round = if (fraction >= 1f) 0f else 1 - spring((time - .07f).coerceAtLeast(0f), 324f, .75f)
        val r = min(min(w, h) / 2, (restRadius + width * .48f * round) * w / width)
        fun sink(origin: Float, length: Float): Float {
            val inset = min(length / 2, 36 + diameter / 8)
            val target = (origin * .75f + length / 8).coerceIn(inset, length - inset)
            return origin + (target - origin) * u
        }
        return ShelfAddFrame(
            anchorX + (width / 2 - anchorX) * u, anchorY + offset * u + dip,
            w, h, r, sink(anchorX, width), sink(anchorY, height),
            diameter * .5f * (1 - .75f * p + .12f * peak(time, .036f, 2.4f)),
            28f * min(1f, time / .045f), p, (1 - 4 * p).coerceAtLeast(0f), p,
            (1 - p) * 4 + 1.9f * peak(time, .069f, 2.1f),
        )
    }

    fun close(from: ShelfAddFrame, fraction: Float): ShelfAddFrame {
        if (fraction <= 0f) return from
        if (fraction >= 1f) return open(0f)
        val time = fraction * CLOSE_MS * .001f
        val ring = 1 - smooth((fraction - .8f) / .2f)
        val u = 1 + (spring(time, 165f, .8f) - 1) * ring
        fun mix(a: Float, b: Float) = a + (b - a) * u
        val dy = from.y - anchorY
        val dip = dy.coerceIn(-105f, 105f) * .21f * peak(time, .072f, 2.4f)
        val lift = dy.coerceIn(-76f, 76f) * .25f * peak(time, .176f, 4.9f)
        val scale = mix(1f, small / max(from.width, from.height))
        val reveal = (1 - time / .10f).coerceAtLeast(0f).pow(1.7f)
        val glyphTime = min(1f, time / .47f)
        return ShelfAddFrame(
            mix(from.x, anchorX), mix(from.y, anchorY) + dip * ring,
            from.width * scale, mix(from.height, from.width) * scale,
            mix(from.radius, from.width / 2) * scale,
            mix(from.buttonX, anchorX), mix(from.buttonY, anchorY) - lift * ring,
            mix(from.buttonRadius, diameter / 2),
            from.join * (1 - smooth((fraction - .6f) / .3f)),
            from.material * (1 - u).coerceIn(0f, 1f),
            1 - (1 - from.glyph) * (1 - glyphTime).pow(3f),
            from.content * reveal, from.blur * reveal + 8 * (1 - reveal),
        )
    }

    companion object {
        const val CLOSE_MS = 500L

        /** Include layout in the press timeline. A long stall must never skip the morph. */
        fun openingFraction(animation: Float, sincePressMs: Long, durationScale: Float): Float {
            if (sincePressMs <= 0 || durationScale <= 0f) return animation
            val sincePress = sincePressMs / (durationScale * OverlayMotion.MENU_MS)
            return sincePress.coerceIn(animation, min(1f, animation + 54f / OverlayMotion.MENU_MS))
        }

        private fun smooth(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return x * x * (3 - 2 * x)
        }

        private fun peak(time: Float, at: Float, sharpness: Float): Float {
            val x = time / at
            return x.pow(sharpness) * exp(sharpness * (1 - x))
        }

        private fun spring(time: Float, k: Float, ratio: Float): Float {
            val decay = sqrt(k) * ratio
            val speed = sqrt(k - decay * decay)
            return 1 - exp(-decay * time) * (cos(speed * time) + decay / speed * sin(speed * time))
        }
    }
}
