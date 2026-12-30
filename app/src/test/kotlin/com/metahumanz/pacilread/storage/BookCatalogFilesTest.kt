package com.metahumanz.pacilread.storage

import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.model.ChapterRecord
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class BookCatalogFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun backupFromAnotherBatchCannotSilentlyReplaceTheCatalog() {
        fun book(key: Long) = BookRecord().apply { id = key; chapterCount = 1 }
        fun chapter(key: Long) = ChapterRecord().apply { bookId = key; id = key }
        val books = listOf(book(1), book(2))
        val chapters = listOf(chapter(1), chapter(2))
        assertTrue(BookCatalogFiles.recoveryMatches(books, chapters.reversed()))
        assertTrue(BookCatalogFiles.recoveryMatches(emptyList(), emptyList()))
        assertFalse(BookCatalogFiles.recoveryMatches(books, chapters.take(1)))
        assertFalse(BookCatalogFiles.recoveryMatches(books.take(1), chapters))
        assertFalse(BookCatalogFiles.recoveryMatches(books, listOf(chapter(1), chapter(1))))
        assertFalse(BookCatalogFiles.recoveryMatches(books, listOf(chapter(1), chapter(3))))
        assertFalse(BookCatalogFiles.recoveryMatches(books + book(1), chapters))
    }
    private val books = BookCatalogFiles.BOOKS
    private val chapters = BookCatalogFiles.CHAPTERS

    private fun write(dir: File, count: Int) {
        BookCatalogFiles(dir).commit(
            (1..count).asSequence().map { JSONObject().put("id", it).put("title", "第 \"$it\" 本\n📚") },
            (1..count).asSequence().map { JSONObject().put("bookId", it) },
        )
    }

    private fun checkCatalog(dir: File, count: Int) {
        BookCatalogFiles(dir).recover()
        val a = JSONArray(File(dir, books).readText())
        val b = JSONArray(File(dir, chapters).readText())
        assertEquals(count, a.length())
        assertEquals(count, b.length())
        repeat(count) { i ->
            assertEquals(i + 1, a.getJSONObject(i).getInt("id"))
            assertEquals(i + 1, b.getJSONObject(i).getInt("bookId"))
            assertEquals("第 \"${i + 1}\" 本\n📚", a.getJSONObject(i).getString("title"))
        }
    }

    @Test fun failedFinalBatchKeepsBothIndexesAndCanBeRetried() {
        for (blocked in listOf("$books.tmp", "$chapters.tmp", "catalog.pending.tmp")) {
            val dir = temp.newFolder()
            write(dir, 25)
            val fault = File(dir, blocked)
            assertTrue(fault.mkdir())
            assertThrows(IOException::class.java) { write(dir, 27) }
            checkCatalog(dir, 25)
            assertTrue(fault.delete())
            write(dir, 27)
            checkCatalog(dir, 27)
        }
    }

    @Test fun interruptedSwapAndRepeatedRecoveryRestoreTheLastCompletePair() {
        for (step in 0..4) {
            val dir = temp.newFolder()
            write(dir, 25)
            File(dir, "catalog.pending").writeBytes(byteArrayOf(0xC3.toByte()))
            for ((i, name) in listOf(books, chapters).withIndex()) {
                val live = File(dir, name)
                if (step > i * 2) assertTrue(live.renameTo(File(dir, "$name.previous")))
                if (step > i * 2 + 1) live.writeText("[]")
            }
            checkCatalog(dir, 25)
            checkCatalog(dir, 25)
            assertFalse(File(dir, "catalog.pending").exists())
        }
    }

    @Test fun interruptedFirstImportDoesNotPublishHalfACatalog() {
        val dir = temp.newFolder()
        File(dir, "catalog.pending").writeBytes(byteArrayOf(0xC0.toByte()))
        File(dir, books).writeText("[{}]")
        BookCatalogFiles(dir).recover()
        assertFalse(File(dir, books).exists())
        assertFalse(File(dir, chapters).exists())
        write(dir, 2)
        checkCatalog(dir, 2)
    }

    @Test fun coldStartDiscardsOnlyStagingFilesAndFinishesBackupRotation() {
        val dir = temp.newFolder()
        write(dir, 2)
        val active = listOf(books, chapters)
        for (name in active) {
            File(dir, "$name.previous").writeText("[]")
            File(dir, "$name.tmp").writeText("[")
        }
        File(dir, "catalog.pending.tmp").writeText("")
        File(dir, "unrelated.tmp").writeText("keep")
        BookCatalogFiles(dir).recoverAtStartup()
        checkCatalog(dir, 2)
        for (name in active) {
            assertFalse(File(dir, "$name.tmp").exists())
            assertEquals("[]", File(dir, "$name.bak").readText())
        }
        assertFalse(File(dir, "catalog.pending.tmp").exists())
        assertEquals("keep", File(dir, "unrelated.tmp").readText())
    }

    @Test fun interruptedRestoreWithOnlyOnePreviousFileIsIdempotent() {
        val dir = temp.newFolder()
        write(dir, 2)
        File(dir, "catalog.pending").writeBytes(byteArrayOf(0xC3.toByte()))
        assertTrue(File(dir, chapters).renameTo(File(dir, "$chapters.previous")))
        File(dir, chapters).writeText("[]")
        checkCatalog(dir, 2)
        checkCatalog(dir, 2)
    }

    @Test fun failureWhileSerializingLeavesLiveDataAndLastBackupIntact() {
        val dir = temp.newFolder()
        write(dir, 1)
        write(dir, 2)
        assertThrows(IOException::class.java) {
            BookCatalogFiles(dir).commit(emptySequence(), sequence {
                yield(JSONObject())
                throw IOException("interrupted")
            })
        }
        checkCatalog(dir, 2)
        for (name in listOf(books, chapters)) {
            assertEquals(1, JSONArray(File(dir, "$name.bak").readText()).length())
            assertFalse(File(dir, "$name.tmp").exists())
        }
    }
}
