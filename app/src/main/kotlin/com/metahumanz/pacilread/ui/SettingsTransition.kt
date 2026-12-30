package com.metahumanz.pacilread.ui

/** One coordinate for push, predictive drag, cancel and pop. 0 = detail, 1 = parent. */
internal enum class SettingsTransition(
    private val distance: Float,
    private val parallax: Float,
    private val enterMs: Int,
    private val exitMs: Int,
) {
    SLIDE(1f, .24f, 320, 265),
    BASIC(1f, .08f, 225, 185),
    COLUMN(0f, 0f, 150, 150);

    fun detailOffset(reveal: Float) = distance * reveal
    fun parentOffset(reveal: Float) = -parallax * (1f - reveal)
    fun detailAlpha(reveal: Float) = if (this == COLUMN) 1f - reveal else 1f

    fun duration(remaining: Float, returning: Boolean): Long {
        val full = if (returning) exitMs else enterMs
        return (full * (0.3f + 0.7f * remaining.coerceIn(0f, 1f))).toLong()
    }
}

/** Leave a little travel for the commit, including when the initial transition is unfinished. */
internal fun backReveal(start: Float, progress: Float) =
    start + (1f - start) * .82f * progress.coerceIn(0f, 1f)
