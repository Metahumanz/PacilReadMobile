package com.metahumanz.pacilread.ui

import com.metahumanz.pacilread.R

/** One decision for the illustration, the button label and what a tap will clear. */
internal enum class ShelfEmptyState(val icon: Int, val hint: Int, val action: Int) {
    EMPTY(R.drawable.ic_glass_bookshelf, R.string.empty_bookshelf_hint, R.string.shelf_add_action),
    SEARCH(R.drawable.ic_action_search, R.string.shelf_no_search_hint, R.string.shelf_clear_search),
    FILTER(R.drawable.ic_action_filter, R.string.shelf_no_filter_hint, R.string.shelf_clear_filters),
    BOTH(R.drawable.ic_action_search, R.string.shelf_no_results_hint, R.string.shelf_clear_all);

    companion object {
        fun resolve(query: String?, filtered: Boolean): ShelfEmptyState = when {
            query.isNullOrBlank() -> if (filtered) FILTER else EMPTY
            filtered -> BOTH
            else -> SEARCH
        }
    }
}
