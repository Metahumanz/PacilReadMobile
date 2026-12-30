package com.metahumanz.pacilread.storage

import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.model.ChapterRecord
import java.io.File
import java.io.IOException
import java.util.UUID

/** Only files explicitly reserved by this importer are eligible for crash cleanup. */
internal class ImportStaging(private val session: String = UUID.randomUUID().toString()) {
    private fun marker(copy: File): File = File(copy.parentFile?.parentFile, "$DIRECTORY/$session/${copy.name}")

    fun begin(copy: File) {
        val record = marker(copy)
        val parent = requireNotNull(record.parentFile)
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) throw IOException("无法创建导入记录")
        if (copy.exists() || !record.createNewFile()) throw IOException("导入文件名冲突")
    }

    fun recordChapters(path: String?, id: Long, cover: String?) {
        if (path == null) return
        val record = marker(File(path))
        if (record.isFile) record.writeText("$id\n" + (cover?.let { File(it).name } ?: ""))
    }

    fun finish(copy: File) {
        marker(copy).delete()
    }

    fun recover(files: File, books: List<BookRecord>, chapters: List<ChapterRecord>) {
        val sessions = File(files, DIRECTORY).listFiles()?.filter { it.isDirectory && it.name != session }.orEmpty()
        if (sessions.isEmpty()) return
        val sources = books.mapNotNullTo(HashSet()) { it.localPath?.let(::File)?.name }
        val covers = books.mapNotNullTo(HashSet()) { it.coverPath?.let(::File)?.name }
        val ids = books.mapTo(HashSet()) { it.id }
        for (chapter in chapters) {
            ids.add(chapter.bookId)
            chapter.bodyTextPath?.substringAfter("chapter_text/book_")?.substringBefore('/')?.toLongOrNull()?.let(ids::add)
        }
        for (dir in sessions) {
            for (record in dir.listFiles().orEmpty()) {
                if (!record.isFile || !SOURCE.matches(record.name)) continue
                if (record.name in sources) {
                    // Process died after committing the indexes but before retiring the receipt.
                    record.delete()
                    continue
                }
                val fields = try {
                    record.readLines()
                } catch (_: IOException) {
                    continue
                }
                val id = fields.firstOrNull()?.toLongOrNull()
                val cover = fields.getOrNull(1)
                if (id != null && id > 0 && id !in ids) {
                    val folder = File(files, "chapter_text/book_$id")
                    for (file in folder.listFiles().orEmpty()) {
                        if (file.isFile && CHAPTER.matches(file.name)) file.delete()
                    }
                    folder.delete()
                }
                if (cover != null && COVER.matches(cover) && cover !in covers) File(files, "covers/$cover").delete()
                val copy = File(files, "books/${record.name}")
                if (!copy.exists() || copy.delete()) record.delete()
            }
            dir.delete() // Only succeeds for empty directories.
        }
    }

    companion object {
        val current = ImportStaging()
        private const val DIRECTORY = ".pending_imports"
        private const val GUID = "[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
        private val SOURCE = Regex("$GUID[.](txt|epub|pdf)")
        private val COVER = Regex("epub_cover_$GUID[.]jpg")
        private val CHAPTER = Regex("chapter_[0-9]+[.]txt[.]gz")
    }
}
