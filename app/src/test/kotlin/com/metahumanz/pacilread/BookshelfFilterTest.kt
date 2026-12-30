package com.metahumanz.pacilread

import com.metahumanz.pacilread.BookshelfFilter.TagMatchMode
import com.metahumanz.pacilread.model.BookRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfFilterTest {
    @Test
    fun togglingFolderTagsKeepsTheSecondTapOnTheSameTag() {
        val counts = listOf("精选" to 52, "上卷" to 26, "下卷" to 26)
        for (selected in listOf(emptySet(), setOf("上卷"), setOf("下卷", "上卷"))) {
            assertEquals(listOf("精选", "上卷", "下卷"), BookshelfFilter.quickTags(counts, selected))
        }
    }

    @Test
    fun selectionsOutsideTheStripKeepPopularTagsInPlace() {
        val tags = (1..25).map { "分组$it" to 26 - it }
        val visible = BookshelfFilter.quickTags(tags, setOf("分组20", "分组24", "暂时无书"))
        assertEquals(20, visible.distinct().size)
        assertEquals(tags.take(17).map { it.first }, visible.take(17))
        assertEquals("分组20", visible.last())
        assertTrue(visible.containsAll(listOf("分组24", "暂时无书")))
    }

    @Test
    fun trimmedSeriesOptionMatchesImportedBooksAndPreview() {
        val book = BookRecord().apply {
            series = "  基地  "
            readingStatus = BookRecord.STATUS_READING
            tags = mutableListOf("经典")
        }
        assertEquals(1, BookshelfFilter.countMatches(listOf(book), "", setOf("经典"), "基地", BookRecord.STATUS_READING))
        assertEquals(0, BookshelfFilter.countMatches(listOf(book), "", setOf("经典"), "基地", BookRecord.STATUS_FINISHED))
    }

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
