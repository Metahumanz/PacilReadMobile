package com.metahumanz.pacilread.ui

import kotlin.math.roundToInt

/** The page can draw behind the gesture handle. Buttons need their own opaque strip. */
internal data class GlassDockLayout(val extension: Int, val bottomMargin: Int) {
    companion object {
        // Haze carries the low frequencies only. Keep the optical detail layer independent.
        fun hazeStep(density: Float, ultra: Boolean): Int =
            maxOf(6, (density * if (ultra) 2.5f else 3.75f).roundToInt())

        fun resolve(enabled: Boolean, density: Float, inset: Int, hasButtons: Boolean): GlassDockLayout {
            if (!enabled) return GlassDockLayout(0, 0)
            if (hasButtons) return GlassDockLayout(0, (12 * density).roundToInt())
            return GlassDockLayout(inset, maxOf(inset, (21 * density).roundToInt()))
        }

        // Short Chinese labels share a shoulder on either side of each cell.
        // The bar, pointer mapping and lens must all use the same spacing.
        fun sidePaddingDp(barWidthDp: Float, count: Int): Float {
            if (count != 4) return 8f
            val span = barWidthDp - 8f
            val overlap = if (span < 4 * 54 + 82) 20f else maxOf(40f / 3f, (94f * 4f - span) / 3f)
            return 4f + overlap / 2f
        }
    }
}
