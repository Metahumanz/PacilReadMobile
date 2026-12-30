package com.metahumanz.pacilread.storage

import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.model.ChapterRecord
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class ImportStagingTest {
    @get:Rule val temp = TemporaryFolder()
    private val previous = ImportStaging()
    private val current = ImportStaging()

    private fun prepare(session: ImportStaging = previous): File {
        val file = File(temp.root, "books/${UUID.randomUUID()}.txt")
        file.parentFile!!.mkdirs()
        session.begin(file)
        file.writeText("source")
        return file
    }

    private fun chapter(id: Long): File = File(temp.root, "chapter_text/book_$id/chapter_12.txt.gz").apply {
        parentFile!!.mkdirs()
        writeText("chapter")
    }

    @Test fun restartRetiresOnlyUncommittedCopiesAndTheirChapters() {
        val partial = prepare()
        val staged = prepare()
        val cover = File(temp.root, "covers/epub_cover_${UUID.randomUUID()}.jpg")
        cover.parentFile!!.mkdirs()
        cover.writeText("cover")
        previous.recordChapters(staged.path, 91L, cover.path)
        val abandoned = chapter(91)
        val committed = prepare()
        val committedChapter = chapter(92)
        previous.recordChapters(committed.path, 92L, null)
        val books = listOf(BookRecord().apply { id = 92; localPath = committed.path })
        val inProgress = prepare(current)
        val unrelated = File(temp.root, "books/${UUID.randomUUID()}.txt").apply { writeText("old") }
        repeat(2) { current.recover(temp.root, books, emptyList()) }
        for (file in listOf(partial, staged, cover, abandoned)) assertFalse(file.exists())
        for (file in listOf(committed, committedChapter, inProgress, unrelated)) assertTrue(file.exists())
    }

    @Test fun liveReferencesAndFilesWithoutAnImportRecordSurviveRecovery() {
        val retired = prepare()
        previous.finish(retired)
        val orphan = prepare()
        val cover = File(temp.root, "covers/epub_cover_${UUID.randomUUID()}.jpg")
        cover.parentFile!!.mkdirs()
        cover.writeText("cover")
        previous.recordChapters(orphan.path, 11, cover.path)
        val referenced = chapter(11)
        val chapter = ChapterRecord().apply { bookId = 17; bodyTextPath = "chapter_text/book_11/chapter_12.txt.gz" }
        current.recover(temp.root, listOf(BookRecord().apply { id = 17; coverPath = cover.path }), listOf(chapter))
        assertFalse(orphan.exists())
        for (file in listOf(retired, cover, referenced)) assertTrue(file.exists())
    }
}
