package com.metahumanz.pacilread.ui

/** The opaque bar takes up space. The glass bar floats over a scrollable shelf. */
internal data class ShelfActionInsets(val barBottom: Int, val itemsBottom: Int, val scrollBottom: Int) {
    companion object {
        fun resolve(
            visible: Boolean, glass: Boolean, dockHeight: Int, dockBottom: Int,
            parentPadding: Int, barHeight: Int, gap: Int, normalScroll: Int,
        ): ShelfActionInsets {
            if (!visible) return ShelfActionInsets(0, 0, normalScroll)
            val bottom = (dockHeight + dockBottom + gap - parentPadding).coerceAtLeast(0)
            val space = bottom + barHeight + gap
            return if (glass) ShelfActionInsets(bottom, 0, space)
                else ShelfActionInsets(bottom, space, 0)
        }
    }
}
