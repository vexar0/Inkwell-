package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.BookEntity
import com.example.data.local.BookFormat
import com.example.data.local.BookmarkEntity
import com.example.data.local.HighlightEntity
import com.example.data.local.LibraryDao
import com.example.data.local.SampleGuideGenerator
import com.example.data.remote.CatalogBook
import com.example.data.remote.DownloadedBookArtifact
import com.example.reader.EpubEngine
import com.example.reader.PdfDocumentSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LibraryRepository(
    private val context: Context,
    private val dao: LibraryDao
) {
    fun observeBooksForProfile(profileId: Long): Flow<List<BookEntity>> =
        dao.observeBooksForProfile(profileId)

    fun observeDownloadedMd5s(profileId: Long): Flow<List<String>> =
        dao.observeDownloadedMd5s(profileId)

    fun observeBook(bookId: Long): Flow<BookEntity?> = dao.observeBookById(bookId)
    suspend fun getBook(bookId: Long): BookEntity? = dao.getBookById(bookId)
    suspend fun getBookByMd5(profileId: Long, md5: String): BookEntity? =
        dao.getBookByMd5(profileId, md5)

    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> = dao.observeBookmarks(bookId)
    fun observeHighlights(bookId: Long): Flow<List<HighlightEntity>> = dao.observeHighlights(bookId)

    suspend fun updateProgress(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        totalPages: Int,
        progressPercent: Float
    ) {
        dao.updateReadingProgress(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            totalPages = totalPages.coerceAtLeast(1),
            progressPercent = progressPercent.coerceIn(0f, 1f)
        )
    }

    suspend fun toggleFavorite(book: BookEntity) {
        dao.updateFavorite(book.id, !book.isFavorite)
    }

    suspend fun updatePrintEdition(
        bookId: Long,
        printPageCount: Int?,
        printEditionLabel: String?,
        printEditionIsbn: String?
    ) {
        dao.updatePrintEdition(
            bookId = bookId,
            printPageCount = printPageCount?.takeIf { it > 0 },
            printEditionLabel = printEditionLabel?.trim()?.takeIf { it.isNotBlank() },
            printEditionIsbn = printEditionIsbn?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun updateEstimatedWordCount(bookId: Long, wordCount: Int) {
        if (wordCount > 0) {
            dao.updateEstimatedWordCount(bookId, wordCount)
        }
    }

    suspend fun updateChapterMetrics(
        bookId: Long,
        wordCount: Int,
        chapterWordCounts: List<Int>
    ) {
        val totalWords = wordCount.coerceAtLeast(chapterWordCounts.sum())
        if (totalWords > 0 || chapterWordCounts.isNotEmpty()) {
            val csv = chapterWordCounts.takeIf { it.isNotEmpty() }?.joinToString(",")
            dao.updateChapterMetrics(
                bookId = bookId,
                wordCount = totalWords,
                chapterWordCountsCsv = csv,
                totalChapters = chapterWordCounts.size
            )
        }
    }

    suspend fun addBookmark(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        label: String,
        excerpt: String
    ) {
        dao.insertBookmark(
            BookmarkEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                pageIndex = pageIndex,
                label = label,
                excerpt = excerpt.take(180)
            )
        )
    }

    suspend fun removeBookmarkAt(bookId: Long, chapterIndex: Int, pageIndex: Int) {
        dao.deleteBookmarkAt(bookId, chapterIndex, pageIndex)
    }

    suspend fun deleteBookmark(bookmarkId: Long) {
        dao.deleteBookmarkById(bookmarkId)
    }

    suspend fun addHighlight(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        quote: String,
        note: String
    ) {
        dao.insertHighlight(
            HighlightEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                pageIndex = pageIndex,
                quote = quote.take(500),
                note = note.trim()
            )
        )
    }

    suspend fun deleteHighlight(highlightId: Long) {
        dao.deleteHighlightById(highlightId)
    }

    suspend fun deleteBook(book: BookEntity) = withContext(Dispatchers.IO) {
        dao.deleteBookById(book.id)
        if (dao.countBooksWithFilePath(book.filePath) == 0) {
            runCatching { File(book.filePath).delete() }
        }
        book.coverPath?.let { path ->
            if (dao.countBooksWithCoverPath(path) == 0) {
                runCatching { File(path).delete() }
            }
        }
    }

    suspend fun deleteAllBooksForProfile(profileId: Long) = withContext(Dispatchers.IO) {
        val books = dao.getBooksForProfile(profileId)
        dao.deleteBooksForProfile(profileId)
        books.forEach { book ->
            if (dao.countBooksWithFilePath(book.filePath) == 0) {
                runCatching { File(book.filePath).delete() }
            }
            book.coverPath?.let { path ->
                if (dao.countBooksWithCoverPath(path) == 0) {
                    runCatching { File(path).delete() }
                }
            }
        }
        runCatching { File(context.filesDir, "books/profile_$profileId").deleteRecursively() }
        runCatching { File(context.filesDir, "covers/profile_$profileId").deleteRecursively() }
    }

    /**
     * Imports a user-selected local EPUB, PDF, or TXT document via Storage Access Framework
     * into the active profile's private storage directory.
     */
    suspend fun importLocalDocument(profileId: Long, uri: Uri): Result<BookEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(uri) ?: "Imported_Book_${System.currentTimeMillis()}.epub"
                val ext = displayName.substringAfterLast('.', "").lowercase()
                val mime = context.contentResolver.getType(uri).orEmpty()
                val format = when {
                    ext == "pdf" || mime.contains("pdf", true) -> BookFormat.PDF
                    ext == "txt" || ext == "md" || mime.startsWith("text/") -> BookFormat.TXT
                    else -> BookFormat.EPUB
                }

                val booksDir = File(context.filesDir, "books/profile_${profileId.coerceAtLeast(1L)}").apply { mkdirs() }
                val safeName = "local_${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                val finalFile = if (safeName.endsWith(".${format.extension}", true)) {
                    File(booksDir, safeName)
                } else {
                    File(booksDir, "$safeName.${format.extension}")
                }

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(finalFile).use { output -> input.copyTo(output) }
                } ?: error("Unable to open selected document.")

                val entity = buildEntityFromLocalFile(
                    profileId = profileId,
                    file = finalFile,
                    format = format,
                    fallbackTitle = displayName.substringBeforeLast('.').replace('_', ' ')
                )
                val id = dao.insertBook(entity)
                entity.copy(id = id)
            }
        }

    /**
     * Indexes a freshly downloaded book from Z-Library EAPI into the active profile's local Room library.
     */
    suspend fun saveDownloadedZLibraryBook(
        profileId: Long,
        remote: CatalogBook,
        artifact: DownloadedBookArtifact
    ): BookEntity = withContext(Dispatchers.IO) {
        val format = BookFormat.fromString(artifact.file.extension.ifBlank { remote.normalizedFormat })
        var coverPath = artifact.coverFile?.absolutePath
        var totalPages = 1

        if (format == BookFormat.PDF) {
            val (pdfCover, count) = PdfDocumentSession.extractCoverAndPageCount(context, artifact.file)
            if (coverPath == null) coverPath = pdfCover
            totalPages = count
        } else if (format == BookFormat.EPUB && coverPath == null) {
            val epubMeta = EpubEngine.extractMetadataAndCover(context, artifact.file)
            coverPath = epubMeta.coverFilePath
        }

        val sourceKey = remote.sourceKey
        val existing = dao.getBookByMd5(profileId, sourceKey)
        val entity = BookEntity(
            id = existing?.id ?: 0L,
            profileId = profileId,
            title = remote.title.ifBlank { artifact.file.nameWithoutExtension },
            author = remote.author.ifBlank { "Unknown Author" },
            format = format.extension,
            filePath = artifact.file.absolutePath,
            coverPath = coverPath,
            md5 = sourceKey,
            publisher = remote.publisher,
            year = remote.year,
            language = remote.language,
            fileSizeBytes = artifact.file.length(),
            totalPages = totalPages,
            addedAt = System.currentTimeMillis()
        )
        val id = dao.insertBook(entity)
        entity.copy(id = id)
    }

    suspend fun installPalmaCalibrationGuide(profileId: Long): BookEntity = withContext(Dispatchers.IO) {
        val guideFile = SampleGuideGenerator.createPalmaCalibrationEpub(context)
        val existing = dao.getBookByMd5(profileId, "inkwell_palma_guide_v1")
        if (existing != null && File(existing.filePath).exists()) {
            return@withContext existing
        }
        val meta = EpubEngine.extractMetadataAndCover(context, guideFile)
        val entity = BookEntity(
            id = existing?.id ?: 0L,
            profileId = profileId,
            title = meta.title,
            author = meta.author,
            format = BookFormat.EPUB.extension,
            filePath = guideFile.absolutePath,
            coverPath = meta.coverFilePath,
            md5 = "inkwell_palma_guide_v1",
            publisher = meta.publisher,
            year = meta.year,
            language = "English [en]",
            fileSizeBytes = guideFile.length(),
            totalPages = 3
        )
        val id = dao.insertBook(entity)
        entity.copy(id = id)
    }

    private suspend fun buildEntityFromLocalFile(
        profileId: Long,
        file: File,
        format: BookFormat,
        fallbackTitle: String
    ): BookEntity {
        return when (format) {
            BookFormat.PDF -> {
                val (cover, pageCount) = PdfDocumentSession.extractCoverAndPageCount(context, file)
                BookEntity(
                    profileId = profileId,
                    title = fallbackTitle,
                    author = "PDF Document",
                    format = BookFormat.PDF.extension,
                    filePath = file.absolutePath,
                    coverPath = cover,
                    fileSizeBytes = file.length(),
                    totalPages = pageCount
                )
            }
            BookFormat.EPUB, BookFormat.TXT -> {
                val meta = EpubEngine.extractMetadataAndCover(context, file)
                BookEntity(
                    profileId = profileId,
                    title = meta.title.ifBlank { fallbackTitle },
                    author = meta.author,
                    format = format.extension,
                    filePath = file.absolutePath,
                    coverPath = meta.coverFilePath,
                    publisher = meta.publisher,
                    year = meta.year,
                    language = meta.language,
                    fileSizeBytes = file.length(),
                    totalPages = 1
                )
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
