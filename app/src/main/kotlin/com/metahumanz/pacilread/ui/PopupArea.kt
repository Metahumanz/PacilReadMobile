package com.metahumanz.pacilread.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Coordinates are relative to the activity window, like PopupWindow.showAtLocation. */
internal data class PopupArea(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = (right - left).coerceAtLeast(1)
    val height get() = (bottom - top).coerceAtLeast(1)

    fun clampLeft(desired: Int, width: Int) = desired.coerceIn(left, maxOf(left, right - width))
    fun clampTop(desired: Int, height: Int) = desired.coerceIn(top, maxOf(top, bottom - height))

    fun besideSelection(start: Int, end: Int, popupHeight: Int, gap: Int): Int {
        val above = start - gap - popupHeight
        val below = end + gap
        return when {
            above >= top -> clampTop(above, popupHeight)
            below + popupHeight <= bottom -> clampTop(below, popupHeight)
            start - top >= bottom - end -> top
            else -> maxOf(top, bottom - popupHeight)
        }
    }
}

internal fun View.safePopupArea(margin: Int): PopupArea {
    val window = rootView
    val insets = ViewCompat.getRootWindowInsets(this)?.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime(),
    )
    return PopupArea(
        margin + (insets?.left ?: 0),
        margin + (insets?.top ?: 0),
        window.width - margin - (insets?.right ?: 0),
        window.height - margin - (insets?.bottom ?: 0),
    )
}
