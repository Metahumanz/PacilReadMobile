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
        val seriesMatch = series.isNullOrEmpty() || safe(book.series) == series
        val statusMatch = status.isNullOrEmpty() || safe(book.readingStatus) == status
        return queryMatch && tagMatch && seriesMatch && statusMatch
    }

    private fun normalize(value: String?): String = safe(value).trim().lowercase(Locale.ROOT)

    private fun safe(value: String?): String = value ?: ""
}
