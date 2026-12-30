package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    @Query("SELECT * FROM books WHERE profileId = :profileId ORDER BY CASE WHEN lastReadAt > 0 THEN lastReadAt ELSE addedAt END DESC")
    fun observeBooksForProfile(profileId: Long): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE profileId = :profileId ORDER BY CASE WHEN lastReadAt > 0 THEN lastReadAt ELSE addedAt END DESC")
    suspend fun getBooksForProfile(profileId: Long): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    fun observeBookById(bookId: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: Long): BookEntity?

    @Query("SELECT * FROM books WHERE profileId = :profileId AND md5 = :md5 LIMIT 1")
    suspend fun getBookByMd5(profileId: Long, md5: String): BookEntity?

    @Query("SELECT md5 FROM books WHERE profileId = :profileId AND md5 IS NOT NULL")
    fun observeDownloadedMd5s(profileId: Long): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM books WHERE filePath = :filePath")
    suspend fun countBooksWithFilePath(filePath: String): Int

    @Query("SELECT COUNT(*) FROM books WHERE coverPath = :coverPath")
    suspend fun countBooksWithCoverPath(coverPath: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query(
        """
        UPDATE books 
        SET currentChapterIndex = :chapterIndex, 
            currentPageIndex = :pageIndex, 
            totalPages = :totalPages, 
            progressPercent = :progressPercent, 
            lastReadAt = :lastReadAt 
        WHERE id = :bookId
        """
    )
    suspend fun updateReadingProgress(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        totalPages: Int,
        progressPercent: Float,
        lastReadAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE books SET isFavorite = :isFavorite WHERE id = :bookId")
    suspend fun updateFavorite(bookId: Long, isFavorite: Boolean)

    @Query(
        """
        UPDATE books
        SET printPageCount = :printPageCount,
            printEditionLabel = :printEditionLabel,
            printEditionIsbn = :printEditionIsbn
        WHERE id = :bookId
        """
    )
    suspend fun updatePrintEdition(
        bookId: Long,
        printPageCount: Int?,
        printEditionLabel: String?,
        printEditionIsbn: String?
    )

    @Query("UPDATE books SET estimatedWordCount = :wordCount WHERE id = :bookId")
    suspend fun updateEstimatedWordCount(bookId: Long, wordCount: Int)

    @Query(
        """
        UPDATE books
        SET estimatedWordCount = :wordCount,
            chapterWordCountsCsv = :chapterWordCountsCsv,
            totalPages = CASE WHEN :totalChapters > 0 THEN :totalChapters ELSE totalPages END
        WHERE id = :bookId
        """
    )
    suspend fun updateChapterMetrics(
        bookId: Long,
        wordCount: Int,
        chapterWordCountsCsv: String?,
        totalChapters: Int
    )

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: Long)

    @Query("DELETE FROM books WHERE profileId = :profileId")
    suspend fun deleteBooksForProfile(profileId: Long)

    // Bookmarks
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, pageIndex ASC")
    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: Long)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND pageIndex = :pageIndex")
    suspend fun deleteBookmarkAt(bookId: Long, chapterIndex: Int, pageIndex: Int)

    // Highlights
    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeHighlights(bookId: Long): Flow<List<HighlightEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(highlight: HighlightEntity): Long

    @Query("UPDATE highlights SET note = :note WHERE id = :highlightId")
    suspend fun updateHighlightNote(highlightId: Long, note: String)

    @Query("DELETE FROM highlights WHERE id = :highlightId")
    suspend fun deleteHighlightById(highlightId: Long)
}
