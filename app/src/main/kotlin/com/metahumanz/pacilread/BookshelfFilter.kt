package com.metahumanz.pacilread

import com.metahumanz.pacilread.model.BookRecord
import java.util.Locale

object BookshelfFilter {
    enum class TagMatchMode { ALL, ANY }

    @JvmStatic
    fun matches(
        book: BookRecord?,
        query: String?,
        tags: Set<String>,
        series: String?,
        status: String?,
        tagMatchMode: TagMatchMode = TagMatchMode.ALL,
    ): Boolean {
        if (book == null) return false
        val normalizedQuery = normalize(query)
        val queryMatch = normalizedQuery.isEmpty() ||
            normalize(book.title).contains(normalizedQuery) ||
            normalize(book.author).contains(normalizedQuery) ||
            book.tags?.any { normalize(it).contains(normalizedQuery) } == true
        val bookTags = book.tags.orEmpty()
        val tagMatch = tags.isEmpty() || when (tagMatchMode) {
            TagMatchMode.ALL -> bookTags.containsAll(tags)
            TagMatchMode.ANY -> bookTags.any { it in tags }
        }
        val seriesMatch = series.isNullOrEmpty() || safe(book.series).trim() == series
        val statusMatch = status.isNullOrEmpty() || safe(book.readingStatus) == status
        return queryMatch && tagMatch && seriesMatch && statusMatch
    }

    /**
     * 统计书架中每个标签对应的书籍数量，按数量降序、名称升序排列。
     */
    @JvmStatic
    fun collectTagCounts(books: List<BookRecord>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (book in books) {
            val seenForBook = HashSet<String>()
            for (raw in book.tags.orEmpty()) {
                val tag = raw.trim()
                if (tag.isNotEmpty() && seenForBook.add(tag)) {
                    counts[tag] = (counts[tag] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase(Locale.ROOT) })
    }

    /** Keep a chip under the finger when toggled. Reserve space for selections from the full list. */
    internal fun quickTags(counts: List<Pair<String, Int>>, selected: Set<String>): List<String> {
        val limit = 20
        val visible = counts.take(limit).mapTo(ArrayList()) { it.first }
        var replace = visible.lastIndex
        for (tag in selected) {
            if (tag in visible) continue
            if (visible.size < limit) {
                visible.add(tag)
                continue
            }
            while (replace >= 0 && visible[replace] in selected) replace--
            if (replace < 0) break
            visible[replace--] = tag
        }
        return visible
    }

    /**
     * 计算指定筛选条件下匹配的书籍数量，用于多选弹窗实时预览。
     */
    @JvmStatic
    fun countMatches(
        books: List<BookRecord>,
        query: String?,
        tags: Set<String>,
        series: String?,
        status: String?,
        tagMatchMode: TagMatchMode = TagMatchMode.ALL,
    ): Int {
        var count = 0
        for (book in books) {
            if (matches(book, query, tags, series, status, tagMatchMode)) count++
        }
        return count
    }

    private fun normalize(value: String?): String = safe(value).trim().lowercase(Locale.ROOT)

    private fun safe(value: String?): String = value ?: ""
}
