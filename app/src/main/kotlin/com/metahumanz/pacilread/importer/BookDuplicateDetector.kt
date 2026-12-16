package com.metahumanz.pacilread.importer

import java.util.Locale

object BookDuplicateDetector {
    enum class MatchType { EXACT_CONTENT, SAME_TITLE_AUTHOR }

    class Candidate(key: String?, title: String?, author: String?, sha256: String?) {
        @JvmField val key: String = key ?: ""
        @JvmField val title: String = title ?: ""
        @JvmField val author: String = author ?: ""
        @JvmField val sha256: String = sha256?.trim()?.lowercase(Locale.ROOT) ?: ""
    }

    @JvmStatic
    fun detect(existing: List<Candidate?>?, incoming: List<Candidate?>?): Map<String, MatchType> {
        if (incoming.isNullOrEmpty()) return emptyMap()
        val result = HashMap<String, MatchType>()
        val seenHashes = HashSet<String>()
        val seenIdentities = HashSet<String>()
        for (candidate in existing.orEmpty()) {
            if (candidate == null) continue
            if (candidate.sha256.isNotEmpty()) seenHashes.add(candidate.sha256)
            val identity = identity(candidate.title, candidate.author)
            if (identity.isNotEmpty()) seenIdentities.add(identity)
        }
        for (candidate in incoming) {
            if (candidate == null) continue
            val identity = identity(candidate.title, candidate.author)
            val sameHash = candidate.sha256.isNotEmpty() && !seenHashes.add(candidate.sha256)
            val sameIdentity = identity.isNotEmpty() && !seenIdentities.add(identity)
            if (sameHash) {
                result[candidate.key] = MatchType.EXACT_CONTENT
            } else if (sameIdentity) {
                result[candidate.key] = MatchType.SAME_TITLE_AUTHOR
            }
        }
        return result
    }

    @JvmStatic
    fun identity(title: String?, author: String?): String {
        val safeTitle = normalize(title)
        val safeAuthor = normalize(author)
        if (safeTitle.isEmpty() && safeAuthor.isEmpty()) return ""
        return "$safeTitle\u0000$safeAuthor"
    }

    private fun normalize(value: String?): String =
        value?.trim()?.replace(Regex("\\s+"), " ")?.lowercase(Locale.ROOT) ?: ""
}
