package ru.yasnayakniga.reader.data.repository

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import ru.yasnayakniga.reader.data.db.BookDao
import ru.yasnayakniga.reader.data.db.BookmarkDao
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.model.BookmarkEntity
import ru.yasnayakniga.reader.data.model.ParsedBook
import ru.yasnayakniga.reader.data.parser.BookParserFacade
import java.io.File
import java.util.UUID

class LibraryRepository(
    private val context: Context,
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao
) {
    private val booksDir: File
        get() = File(context.filesDir, "books").apply { mkdirs() }

    private val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    fun observeLibrary(): Flow<List<BookEntity>> = bookDao.observeAllBooks()

    fun observeBook(bookId: Long): Flow<BookEntity?> = bookDao.observeBookById(bookId)

    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeBookmarksForBook(bookId)

    suspend fun getBook(bookId: Long): BookEntity? = bookDao.getBookById(bookId)

    suspend fun ensureSampleBooksInstalled() = withContext(Dispatchers.IO) {
        if (bookDao.getBooksCount() > 0) return@withContext

        val samples = listOf(
            "books/welcome_guide.fb2" to "welcome_guide.fb2",
            "books/pushkin_lyrika.fb2" to "pushkin_lyrika.fb2",
            "books/krylov_basni.txt" to "krylov_basni.txt"
        )

        samples.forEachIndexed { index, (assetPath, fileName) ->
            runCatching {
                val destFile = File(booksDir, "sample_$fileName")
                context.assets.open(assetPath).use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                }
                val format = BookFormat.fromFileName(fileName) ?: BookFormat.TXT
                val parsed = BookParserFacade.parseTextBook(destFile, format, destFile.nameWithoutExtension)
                val coverPath = saveCoverBytes(parsed.coverBytes)

                bookDao.insertBook(
                    BookEntity(
                        title = parsed.title,
                        author = parsed.author,
                        format = format.name,
                        filePath = destFile.absolutePath,
                        coverPath = coverPath,
                        annotation = parsed.annotation,
                        totalChapters = parsed.chapters.size.coerceAtLeast(1),
                        totalPages = parsed.chapters.size.coerceAtLeast(1),
                        addedAt = System.currentTimeMillis() - (samples.size - index) * 1000L,
                        isSample = true
                    )
                )
            }
        }
    }

    suspend fun importBookFromUri(uri: Uri): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "book_${System.currentTimeMillis()}.txt"
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val format = detectFormat(originalName, mimeType)
                ?: throw IllegalArgumentException(
                    "Этот формат файла пока не поддерживается. Пожалуйста, выберите FB2, EPUB, TXT или PDF."
                )

            val safeExt = if (originalName.lowercase().endsWith(".fb2.zip")) {
                "fb2.zip"
            } else {
                format.extension
            }
            val localFile = File(booksDir, "${UUID.randomUUID()}.$safeExt")
            context.contentResolver.openInputStream(uri)?.use { input ->
                localFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Не удалось открыть выбранный файл.")

            val fallbackTitle = originalName
                .removeSuffix(".zip")
                .substringBeforeLast('.')
                .ifBlank { "Новая книга" }

            val entity = if (format == BookFormat.PDF) {
                val pageCount = countPdfPages(localFile)
                BookEntity(
                    title = fallbackTitle,
                    author = "Документ PDF",
                    format = BookFormat.PDF.name,
                    filePath = localFile.absolutePath,
                    totalChapters = pageCount,
                    totalPages = pageCount,
                    addedAt = System.currentTimeMillis()
                )
            } else {
                val parsed = BookParserFacade.parseTextBook(localFile, format, fallbackTitle)
                val coverPath = saveCoverBytes(parsed.coverBytes)
                BookEntity(
                    title = parsed.title,
                    author = parsed.author,
                    format = format.name,
                    filePath = localFile.absolutePath,
                    coverPath = coverPath,
                    annotation = parsed.annotation,
                    totalChapters = parsed.chapters.size.coerceAtLeast(1),
                    totalPages = parsed.chapters.size.coerceAtLeast(1),
                    addedAt = System.currentTimeMillis()
                )
            }

            val id = bookDao.insertBook(entity)
            entity.copy(id = id)
        }
    }

    suspend fun importDownloadedBook(
        bytes: ByteArray,
        format: BookFormat,
        fallbackTitle: String,
        fallbackAuthor: String,
        coverBytesOverride: ByteArray? = null
    ): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val localFile = File(booksDir, "${UUID.randomUUID()}.${format.extension}")
            localFile.writeBytes(bytes)

            val entity = if (format == BookFormat.PDF) {
                val pageCount = countPdfPages(localFile)
                BookEntity(
                    title = fallbackTitle,
                    author = fallbackAuthor.ifBlank { "Документ PDF" },
                    format = BookFormat.PDF.name,
                    filePath = localFile.absolutePath,
                    totalChapters = pageCount,
                    totalPages = pageCount,
                    addedAt = System.currentTimeMillis()
                )
            } else {
                val parsed = BookParserFacade.parseTextBook(localFile, format, fallbackTitle)
                val coverPath = saveCoverBytes(parsed.coverBytes ?: coverBytesOverride)
                BookEntity(
                    title = parsed.title.ifBlank { fallbackTitle },
                    author = if (parsed.author.isBlank() || parsed.author == "Автор не указан") {
                        fallbackAuthor.ifBlank { "Автор не указан" }
                    } else {
                        parsed.author
                    },
                    format = format.name,
                    filePath = localFile.absolutePath,
                    coverPath = coverPath,
                    annotation = parsed.annotation,
                    totalChapters = parsed.chapters.size.coerceAtLeast(1),
                    totalPages = parsed.chapters.size.coerceAtLeast(1),
                    addedAt = System.currentTimeMillis()
                )
            }

            val id = bookDao.insertBook(entity)
            entity.copy(id = id)
        }
    }

    suspend fun importBooksFromFolder(treeUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val existingTitles = mutableSetOf<String>()
            // Collect current book titles via lightweight scan
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val discoveredUris = mutableListOf<Pair<Uri, String>>()
            collectBookFilesInTree(treeUri, rootDocId, depth = 0, out = discoveredUris)

            var importedCount = 0
            for ((fileUri, fileName) in discoveredUris) {
                if (importedCount >= 30) break
                val normalized = fileName.lowercase()
                if (!existingTitles.add(normalized)) continue
                val res = importBookFromUri(fileUri)
                if (res.isSuccess) {
                    importedCount++
                }
            }
            importedCount
        }
    }

    private fun collectBookFilesInTree(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        out: MutableList<Pair<Uri, String>>
    ) {
        if (depth > 2 || out.size >= 40) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext() && out.size < 40) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    collectBookFilesInTree(treeUri, docId, depth + 1, out)
                } else if (detectFormat(name, mime) != null) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    out.add(docUri to name)
                }
            }
        }
    }

    suspend fun loadParsedTextBook(book: BookEntity): Result<ParsedBook> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(book.filePath)
            if (!file.exists()) {
                throw IllegalStateException("Файл книги не найден на устройстве.")
            }
            BookParserFacade.parseTextBook(file, book.bookFormat, book.title)
        }
    }

    suspend fun updateReadingProgress(
        bookId: Long,
        chapterIndex: Int,
        paragraphIndex: Int,
        pageIndex: Int,
        totalChapters: Int,
        totalPages: Int,
        progressPercent: Int
    ) = withContext(Dispatchers.IO) {
        bookDao.updateProgress(
            bookId = bookId,
            chapterIndex = chapterIndex.coerceAtLeast(0),
            paragraphIndex = paragraphIndex.coerceAtLeast(0),
            pageIndex = pageIndex.coerceAtLeast(0),
            totalChapters = totalChapters.coerceAtLeast(1),
            totalPages = totalPages.coerceAtLeast(1),
            progressPercent = progressPercent.coerceIn(0, 100),
            lastReadAt = System.currentTimeMillis()
        )
    }

    suspend fun addBookmark(
        bookId: Long,
        chapterIndex: Int,
        paragraphIndex: Int,
        pageIndex: Int,
        chapterTitle: String,
        excerpt: String
    ) = withContext(Dispatchers.IO) {
        bookmarkDao.insertBookmark(
            BookmarkEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                paragraphIndex = paragraphIndex,
                pageIndex = pageIndex,
                chapterTitle = chapterTitle,
                excerpt = excerpt.take(160).trim()
            )
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
        bookmarkDao.deleteBookmark(bookmarkId)
    }

    suspend fun deleteBook(book: BookEntity) = withContext(Dispatchers.IO) {
        bookDao.deleteBookById(book.id)
        runCatching { File(book.filePath).delete() }
        book.coverPath?.let { path -> runCatching { File(path).delete() } }
    }

    private fun countPdfPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount.coerceAtLeast(1)
                }
            }
        }.getOrDefault(1)
    }

    private fun saveCoverBytes(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty()) return null
        val file = File(coversDir, "${UUID.randomUUID()}.img")
        return runCatching {
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun detectFormat(fileName: String, mimeType: String): BookFormat? {
        BookFormat.fromFileName(fileName)?.let { return it }
        return when {
            mimeType.contains("epub", ignoreCase = true) -> BookFormat.EPUB
            mimeType.contains("pdf", ignoreCase = true) -> BookFormat.PDF
            mimeType.contains("fictionbook", ignoreCase = true) ||
                mimeType.contains("xml", ignoreCase = true) -> BookFormat.FB2
            mimeType.startsWith("text/", ignoreCase = true) -> BookFormat.TXT
            else -> null
        }
    }
}
