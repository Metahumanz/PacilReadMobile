package com.metahumanz.pacilread

import com.metahumanz.pacilread.BookshelfFilter.TagMatchMode
import com.metahumanz.pacilread.model.BookRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfFilterTest {
    @Test
    fun searchesPartialTagsAlongsideTitleAndAuthor() {
        val book = BookRecord().apply {
            title = "银河帝国"
            author = "Isaac Asimov"
            tags = mutableListOf("科幻小说", "Space Opera")
        }

        assertTrue(BookshelfFilter.matches(book, "科幻", emptySet(), null, null))
        assertTrue(BookshelfFilter.matches(book, "  SPACE  ", setOf("科幻小说"), null, null))
        assertFalse(BookshelfFilter.matches(book, "space", setOf("历史"), null, null))
        assertFalse(BookshelfFilter.matches(book, "历史", emptySet(), null, null))
        book.tags = null
        assertTrue(BookshelfFilter.matches(book, "银河", emptySet(), null, null))
        assertFalse(BookshelfFilter.matches(book, "space", emptySet(), null, null))
    }

    @Test
    fun matchesAllOrAnyOfTheSelectedTags() {
        val book = BookRecord().apply { tags = mutableListOf("科幻", "经典") }
        val both = setOf("科幻", "经典")
        val one = setOf("科幻", "历史")

        assertTrue(BookshelfFilter.matches(book, null, both, null, null, TagMatchMode.ALL))
        assertFalse(BookshelfFilter.matches(book, null, one, null, null, TagMatchMode.ALL))
        assertTrue(BookshelfFilter.matches(book, null, one, null, null, TagMatchMode.ANY))
        assertFalse(BookshelfFilter.matches(book, null, setOf("历史", "科"), null, null, TagMatchMode.ANY))
    }

    @Test
    fun emptySelectionIncludesUntaggedBooksInEitherMode() {
        val book = BookRecord().apply { tags = null }
        for (mode in TagMatchMode.entries) {
            assertTrue(BookshelfFilter.matches(book, null, emptySet(), null, null, mode))
            assertFalse(BookshelfFilter.matches(book, null, setOf("科幻", "经典"), null, null, mode))
        }
    }

    @Test
    fun combinesTagModesWithQuerySeriesAndStatus() {
        val book = BookRecord().apply {
            title = "银河帝国"
            author = "Isaac Asimov"
            tags = mutableListOf("科幻", "经典")
            series = "基地系列"
            readingStatus = BookRecord.STATUS_READING
        }

        val tags = setOf("科幻", "经典")
        for (mode in TagMatchMode.entries) {
            assertTrue(BookshelfFilter.matches(book, "asimov", tags, "基地系列", BookRecord.STATUS_READING, mode))
            assertFalse(BookshelfFilter.matches(book, "历史", tags, "基地系列", BookRecord.STATUS_READING, mode))
            assertFalse(BookshelfFilter.matches(book, "银河", tags, "其他系列", BookRecord.STATUS_READING, mode))
            assertFalse(BookshelfFilter.matches(book, "银河", tags, "基地系列", BookRecord.STATUS_FINISHED, mode))
        }
    }

    @Test
    fun collectsTagCountsSortedByFrequencyThenName() {
        val b1 = BookRecord().apply { tags = mutableListOf("科幻", "经典", "科幻") }
        val b2 = BookRecord().apply { tags = mutableListOf("科幻", "历史") }
        val b3 = BookRecord().apply { tags = mutableListOf("悬疑", " ") }
        val counts = BookshelfFilter.collectTagCounts(listOf(b1, b2, b3))
        assertEquals(listOf("科幻" to 2, "历史" to 1, "悬疑" to 1, "经典" to 1), counts)
    }

    @Test
    fun countsMatchesForLivePreview() {
        val b1 = BookRecord().apply { tags = mutableListOf("科幻", "经典") }
        val b2 = BookRecord().apply { tags = mutableListOf("科幻") }
        val b3 = BookRecord().apply { tags = mutableListOf("历史") }
        val books = listOf(b1, b2, b3)

        assertEquals(1, BookshelfFilter.countMatches(books, null, setOf("科幻", "经典"), null, null, TagMatchMode.ALL))
        assertEquals(2, BookshelfFilter.countMatches(books, null, setOf("科幻", "经典"), null, null, TagMatchMode.ANY))
        assertEquals(3, BookshelfFilter.countMatches(books, null, emptySet(), null, null, TagMatchMode.ALL))
    }
}
