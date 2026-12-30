package com.metahumanz.pacilread.storage

import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.model.ChapterRecord
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The two indexes are one catalog. All operations run under JsonDatabase's write lock.
 * Both new files must be synced before touching either live file. While the marker
 * exists, recovery must restore the *old* pair, including on the first import.
 */
internal class BookCatalogFiles(private val directory: File) {
    private val names = listOf(BOOKS, CHAPTERS)
    private val marker = File(directory, "catalog.pending")

    fun recoverAtStartup() {
        recover()
        // An interrupted staging write never owns either live index. Keep .bak for the ordinary reader.
        for (name in names + marker.name) {
            val tmp = File(directory, "$name.tmp")
            if (tmp.isFile) tmp.delete()
        }
        if (names.all { File(directory, it).isFile }) rotateBackups()
    }

    fun recover() {
        if (!marker.exists()) return
        val state = marker.inputStream().use { it.read() }
        if (state !in MAGIC..(MAGIC + 3)) throw IOException("无法识别书库保存记录")
        for ((index, name) in names.withIndex()) {
            val live = File(directory, name)
            val previous = File(directory, "$name.previous")
            if (state and (1 shl index) == 0) {
                live.removeIfPresent()
            } else if (previous.isFile) {
                live.removeIfPresent()
                previous.moveTo(live)
            } else if (!live.isFile) {
                throw IOException("无法恢复 $name")
            }
        }
        marker.removeIfPresent()
    }

    fun commit(books: Sequence<JSONObject>, chapters: Sequence<JSONObject>) {
        recover()
        val pending = File(directory, "catalog.pending.tmp")
        val staged = names.map { File(directory, "$it.tmp") }
        try {
            writeRows(staged[0], books)
            writeRows(staged[1], chapters)
            var state = MAGIC
            for ((index, name) in names.withIndex()) {
                File(directory, "$name.previous").removeIfPresent()
                val live = File(directory, name)
                if (live.isFile) state = state or (1 shl index)
                else if (live.exists()) throw IOException("书库路径异常 $name")
            }
            FileOutputStream(pending).use {
                it.write(state)
                it.fd.sync()
            }
            pending.moveTo(marker)
            for ((index, name) in names.withIndex()) {
                val live = File(directory, name)
                if (live.isFile) live.moveTo(File(directory, "$name.previous"))
                staged[index].moveTo(live)
            }
            marker.removeIfPresent()
        } catch (failure: Exception) {
            try {
                recover()
            } catch (recovery: Exception) {
                failure.addSuppressed(recovery)
            }
            throw failure
        } finally {
            for (file in staged) if (file.isFile) file.delete()
            if (pending.isFile) pending.delete()
        }

        rotateBackups()
    }

    // Backup rotation is best effort and never changes a committed result.
    private fun rotateBackups() {
        for (name in names) {
            val previous = File(directory, "$name.previous")
            val backup = File(directory, "$name.bak")
            if (previous.isFile && (!backup.exists() || (backup.isFile && backup.delete()))) {
                previous.renameTo(backup)
            }
        }
    }

    private fun File.removeIfPresent() {
        if (exists() && (!isFile || !delete())) throw IOException("无法更新 $name")
    }

    private fun File.moveTo(target: File) {
        if (!renameTo(target)) throw IOException("无法保存 ${target.name}")
    }

    companion object {
        const val BOOKS = "books.json"
        const val CHAPTERS = "chapters.json"
        private const val MAGIC = 0xC0

        // A readable .bak can be one import batch older than the other live index.
        fun recoveryMatches(books: List<BookRecord>, chapters: List<ChapterRecord>): Boolean {
            val remaining = HashMap<Long, Int>(books.size)
            for (book in books) {
                if (remaining.put(book.id, book.chapterCount) != null) return false
            }
            for (chapter in chapters) {
                val count = remaining[chapter.bookId] ?: return false
                if (count <= 0) return false
                remaining[chapter.bookId] = count - 1
            }
            return remaining.values.all { it == 0 }
        }

        // Stream records so a large import never materializes a second copy of the entire catalog.
        private fun writeRows(file: File, rows: Sequence<JSONObject>) {
            FileOutputStream(file).use { stream ->
                stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write("[")
                    var first = true
                    for (row in rows) {
                        if (!first) writer.write(",")
                        writer.write(row.toString())
                        first = false
                    }
                    writer.write("]")
                    writer.flush()
                    stream.fd.sync()
                }
            }
        }
    }
}
