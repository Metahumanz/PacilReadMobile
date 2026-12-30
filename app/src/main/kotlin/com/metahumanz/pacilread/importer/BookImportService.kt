package com.metahumanz.pacilread.importer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import com.metahumanz.pacilread.model.ImportedBook
import com.metahumanz.pacilread.storage.ImportStaging
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

internal class EmptyBookException : IOException("文件没有可读取的正文")

internal fun requireBookText(chapters: List<ImportedBook.ChapterSeed>) {
    if (chapters.none { !it.bodyText.isNullOrBlank() }) throw EmptyBookException()
}

open class BookImportService(context: Context) {
    private val context = context.applicationContext

    init {
        PDFBoxResourceLoader.init(this.context)
    }

    data class DiscoveredBookFile(
        val uri: Uri,
        val displayName: String,
        val extension: String,
        val relativeDir: String,
        val folderTags: List<String>,
        val sizeBytes: Long,
    )

    data class DirectoryScanResult(
        val files: List<DiscoveredBookFile>,
        val scannedDirectories: Int,
        val skippedDirectories: Int,
    )

    @Throws(Exception::class)
    fun importFromUri(uri: Uri, pdfSplitByPage: Boolean): ImportedBook {
        val prepared = prepareFromUri(uri)
        try {
            return parsePrepared(prepared, pdfSplitByPage)
        } catch (error: Exception) {
            prepared.deleteLocalCopy()
            throw error
        }
    }

    @Throws(Exception::class)
    fun prepareFromUri(
        uri: Uri,
        knownDisplayName: String? = null,
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted },
    ): PreparedImport {
        val displayName = if (!knownDisplayName.isNullOrBlank()) knownDisplayName else resolveDisplayName(uri)
        val extension = extensionOf(displayName)
        if (extension !in supportedExtensions) {
            throw IOException("当前仅支持导入 TXT、EPUB 与 PDF 文件")
        }
        val booksDir = File(context.filesDir, "books")
        if (!booksDir.exists() && !booksDir.mkdirs()) throw IOException("无法创建书籍缓存目录")

        val localCopy = File(booksDir, "${UUID.randomUUID()}$extension")
        val digest = MessageDigest.getInstance("SHA-256")
        ImportStaging.current.begin(localCopy)
        try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                FileOutputStream(localCopy).use { outputStream ->
                    if (inputStream == null) throw IOException("无法读取导入文件")
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        if (isCancelled() || Thread.currentThread().isInterrupted) throw InterruptedIOException()
                        outputStream.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                    }
                    outputStream.fd.sync()
                }
            }
        } catch (error: Exception) {
            if (!localCopy.exists() || localCopy.delete()) ImportStaging.current.finish(localCopy)
            throw error
        }
        val parsedName = BookFileNameParser.parse(displayName)
        return PreparedImport(uri, displayName, extension, parsedName.title, parsedName.author, localCopy, toHex(digest.digest()))
    }

    fun findBooksInDirectory(treeUri: Uri): List<Uri> =
        scanBooksInDirectory(treeUri).files.map { it.uri }

    /**
     * 递归扫描目录树，记录相对路径、子文件夹自动标签与文件大小。
     * 单个子目录无权限时自动跳过并计数，只有根目录完全不可读时抛出异常。
     */
    fun scanBooksInDirectory(
        treeUri: Uri,
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted },
        onProgress: ((foundCount: Int, currentDir: String) -> Unit)? = null,
    ): DirectoryScanResult {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val pendingDirectories = ArrayDeque<Pair<String, List<String>>>().apply { add(rootId to emptyList()) }
        val visitedIds = HashSet<String>().apply { add(rootId) }
        val books = ArrayList<DiscoveredBookFile>()
        var scannedDirs = 0
        var skippedDirs = 0
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SIZE,
        )

        while (pendingDirectories.isNotEmpty()) {
            if (isCancelled() || Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val (dirId, segments) = pendingDirectories.removeFirst()
            val isRoot = segments.isEmpty()
            val relativeDir = segments.joinToString("/")
            onProgress?.invoke(books.size, relativeDir)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
            val children = try {
                context.contentResolver.query(childrenUri, projection, null, null, null)
            } catch (error: Exception) {
                if (isRoot) throw IOException("无法读取所选文件夹：${error.message}", error)
                skippedDirs++
                continue
            }
            if (children == null) {
                if (isRoot) throw IOException("无法读取所选文件夹或其子文件夹")
                skippedDirs++
                continue
            }
            scannedDirs++
            children.use { cursor ->
                val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
                val typeColumn = cursor.getColumnIndex(Document.COLUMN_MIME_TYPE)
                val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                val sizeColumn = cursor.getColumnIndex(Document.COLUMN_SIZE)
                if (idColumn < 0 || typeColumn < 0 || nameColumn < 0) {
                    if (isRoot) throw IOException("所选文件夹返回了不完整的文档列表")
                    skippedDirs++
                    return@use
                }
                while (cursor.moveToNext()) {
                    if (isCancelled() || Thread.currentThread().isInterrupted) throw InterruptedIOException()
                    val id = cursor.getString(idColumn) ?: continue
                    if (!visitedIds.add(id)) continue
                    val name = cursor.getString(nameColumn) ?: continue
                    if (cursor.getString(typeColumn) == Document.MIME_TYPE_DIR) {
                        // 自动跳过隐藏目录（如 .Trash / .nomedia）
                        if (name.startsWith(".")) continue
                        pendingDirectories.addLast(id to (segments + name))
                    } else {
                        val ext = extensionOf(name)
                        if (ext in supportedExtensions) {
                            val size = if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                                cursor.getLong(sizeColumn).coerceAtLeast(0L)
                            } else {
                                0L
                            }
                            books.add(
                                DiscoveredBookFile(
                                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                                    displayName = name,
                                    extension = ext,
                                    relativeDir = relativeDir,
                                    folderTags = extractFolderTags(segments),
                                    sizeBytes = size,
                                ),
                            )
                        }
                    }
                }
            }
            onProgress?.invoke(books.size, relativeDir)
        }
        books.sortWith(compareBy({ it.relativeDir.lowercase(Locale.ROOT) }, { it.displayName.lowercase(Locale.ROOT) }))
        return DirectoryScanResult(
            files = books,
            scannedDirectories = scannedDirs,
            skippedDirectories = skippedDirs,
        )
    }

    @Throws(Exception::class)
    fun parsePrepared(prepared: PreparedImport?, pdfSplitByPage: Boolean): ImportedBook {
        if (prepared?.localCopy?.isFile != true) throw IOException("导入暂存文件不存在")
        val importedBook = ImportedBook().apply {
            title = prepared.title
            author = prepared.author
            sourceDisplayName = prepared.displayName
            contentSha256 = prepared.contentSha256
            storedPath = prepared.localCopy.absolutePath
        }
        val parsedChapters: List<ImportedBook.ChapterSeed>
        when (prepared.extension) {
            ".txt" -> {
                FileInputStream(prepared.localCopy).use { parsedChapters = TxtChapterParser.parse(it) }
                importedBook.bookType = "text"
            }
            ".pdf" -> {
                parsedChapters = PdfChapterParser.parse(prepared.localCopy, pdfSplitByPage)
                importedBook.bookType = "pdf"
            }
            else -> {
                parsedChapters = EpubChapterParser.parse(prepared.localCopy)
                importedBook.bookType = "epub"
            }
        }
        requireBookText(parsedChapters)
        if (importedBook.bookType == "epub") {
            importedBook.coverPath = EpubChapterParser.extractCover(context, prepared.localCopy, "epub_cover")?.absolutePath
        }
        importedBook.chapters.addAll(parsedChapters)
        return importedBook
    }

    @Throws(Exception::class)
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) digest.update(buffer, 0, read)
        }
        return toHex(digest.digest())
    }

    class PreparedImport internal constructor(
        @JvmField val sourceUri: Uri,
        @JvmField val displayName: String,
        @JvmField val extension: String,
        @JvmField val title: String,
        @JvmField val author: String?,
        @JvmField val localCopy: File,
        @JvmField val contentSha256: String,
    ) {
        fun deleteLocalCopy() {
            if (!localCopy.exists() || localCopy.delete()) ImportStaging.current.finish(localCopy)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index)?.let { return it }
            }
        }
        return uri.lastPathSegment ?: "Unknown.txt"
    }

    private fun extensionOf(fileName: String): String {
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex < 0) "" else fileName.substring(dotIndex).lowercase(Locale.ROOT)
    }

    companion object {
        private val supportedExtensions = setOf(".txt", ".epub", ".pdf")
        private const val MAX_FOLDER_TAG_LENGTH = 24

        /**
         * 将相对子目录路径段清洗为可用于书架筛选的标签列表。
         */
        @JvmStatic
        fun extractFolderTags(segments: List<String>): List<String> {
            val result = ArrayList<String>()
            val seen = HashSet<String>()
            for (raw in segments) {
                val cleaned = raw.trim().replace(Regex("\\s+"), " ")
                if (cleaned.isEmpty() || cleaned.startsWith(".")) continue
                val clipped = if (cleaned.length > MAX_FOLDER_TAG_LENGTH) cleaned.substring(0, MAX_FOLDER_TAG_LENGTH).trim() else cleaned
                if (clipped.isNotEmpty() && seen.add(clipped)) {
                    result.add(clipped)
                }
            }
            return result
        }

        private fun toHex(bytes: ByteArray): String {
            val result = StringBuilder(bytes.size * 2)
            for (value in bytes) result.append(String.format(Locale.ROOT, "%02x", value.toInt() and 0xff))
            return result.toString()
        }
    }
}
