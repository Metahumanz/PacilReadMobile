package com.metahumanz.pacilread.ui

import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/** Distance and blur are in dp. The centre protects the controls, the lip stays clear. */
internal enum class GlassPanelStyle(
    val blur: Float, val bevel: Float, val haze: Float, val cover: Float,
) {
    CHROME(8f, 15f, .93f, .43f),
    EDIT(12f, 12f, .94f, .62f),
    MENU(12f, 8f, .99f, .75f),
    DROPDOWN(15f, 9f, .99f, .72f),
    READER(14f, 11f, .97f, .66f);

    val isMenu: Boolean get() = this == MENU || this == DROPDOWN
    val softBevel: Boolean get() = isMenu || this == READER
    val rimStrength: Float
        get() = when {
            isMenu -> .34f
            this == READER -> .62f
            else -> 1f
        }

    fun tintOpacity(dark: Boolean, ultra: Boolean, opacityPercent: Int): Float =
        (cover + (if (dark) .09f else 0f) - (if (ultra) .05f else 0f) +
            (opacityPercent - 82) * .004f).coerceIn(.23f, .92f)

    fun radius(card: Int): Float = when (this) {
        CHROME -> (card + 6).coerceIn(22, 32).toFloat()
        EDIT -> 28f
        MENU -> 24f
        DROPDOWN -> DROPDOWN_RADIUS_DP
        READER -> (card + 4).coerceIn(20, 28).toFloat()
    }

    companion object {
        const val DROPDOWN_RADIUS_DP = 18f
    }
}

/** One capture, with room for the slide animation. Bound memory even on tablets. */
internal class GlassPanelCapture(width: Int, height: Int, density: Float, ultra: Boolean, live: Boolean = false) {
    val inset = ceil(22 * density).toInt()
    val widthPx = width + 2 * inset
    val heightPx = height + 2 * inset
    private val budget = if (ultra) 1_200_000f else 680_000f
    // A moving toolbar samples every scroll frame. It keeps a sharp edge layer at dock resolution.
    private val detailScale = when {
        live -> if (ultra) .5f else 1f / 3f
        ultra -> .8f
        else -> .58f
    }
    private val scale = min(detailScale, sqrt(budget / (widthPx.toFloat() * heightPx)))
    val detailWidth = ceil(widthPx * scale).toInt()
    val detailHeight = ceil(heightPx * scale).toInt()
    private val reduction = if (live) GlassDockLayout.hazeStep(density, ultra) else if (ultra) 5 else 7
    val hazeWidth = (widthPx / reduction).coerceIn(1, detailWidth)
    val hazeHeight = (heightPx / reduction).coerceIn(1, detailHeight)
}
