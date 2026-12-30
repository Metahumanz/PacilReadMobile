package com.metahumanz.pacilread.ui

import com.metahumanz.pacilread.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfEmptyStateTest {
    @Test fun onlyUnfilteredEmptyShelfOffersImport() {
        for (blank in listOf(null, "", "  ", "　")) {
            assertEquals(ShelfEmptyState.EMPTY, ShelfEmptyState.resolve(blank, false))
            assertEquals(ShelfEmptyState.FILTER, ShelfEmptyState.resolve(blank, true))
        }
        assertEquals(R.string.shelf_add_action, ShelfEmptyState.EMPTY.action)
        assertEquals(R.drawable.ic_action_filter, ShelfEmptyState.FILTER.icon)
        assertEquals(R.string.shelf_clear_filters, ShelfEmptyState.FILTER.action)
    }

    @Test fun searchAndCombinedConditionsDescribeExactlyWhatWillBeCleared() {
        val search = ShelfEmptyState.resolve(" 海 ", false)
        val both = ShelfEmptyState.resolve(" 海 ", true)
        assertEquals(R.drawable.ic_action_search, search.icon)
        assertEquals(R.string.shelf_clear_search, search.action)
        assertEquals(R.string.shelf_clear_all, both.action)
    }
}
