package com.metahumanz.pacilread.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class BookFolderTagExtractorTest {
    @Test
    fun extractsCleanUniqueTagsAndSkipsHiddenSegments() {
        val tags = BookImportService.extractFolderTags(
            listOf("  科幻  ", ".Trash", "", "太空   歌剧", "科幻", "经典阅读"),
        )
        assertEquals(listOf("科幻", "太空 歌剧", "经典阅读"), tags)
    }

    @Test
    fun clipsOverlyLongFolderNamesSafely() {
        val longName = "这是一个非常非常非常非常非常非常非常非常长的一级文件夹名称"
        val tags = BookImportService.extractFolderTags(listOf(longName))
        assertEquals(1, tags.size)
        assertEquals(24, tags[0].length)
    }
}
