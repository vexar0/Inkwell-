package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class BookFormat(val extension: String, val displayLabel: String) {
    EPUB("epub", "EPUB"),
    PDF("pdf", "PDF"),
    TXT("txt", "TXT");

    companion object {
        fun fromString(value: String?): BookFormat {
            return when (value?.lowercase()?.trim()?.removePrefix(".")) {
                "pdf" -> PDF
                "txt", "text", "md" -> TXT
                else -> EPUB
            }
        }
    }
}

@Entity(
    tableName = "books",
    indices = [Index("profileId")]
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 1L,
    val title: String,
    val author: String,
    val format: String, // "epub", "pdf", "txt"
    val filePath: String,
    val coverPath: String? = null,
    val md5: String? = null,
    val publisher: String? = null,
    val year: String? = null,
    val language: String? = null,
    val fileSizeBytes: Long = 0L,
    val currentChapterIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val totalPages: Int = 1,
    val progressPercent: Float = 0f,
    val addedAt: Long = System.currentTimeMillis(),
    val lastReadAt: Long = 0L,
    val isFavorite: Boolean = false,
    val printPageCount: Int? = null,
    val printEditionLabel: String? = null,
    val printEditionIsbn: String? = null,
    val estimatedWordCount: Int = 0,
    val chapterWordCountsCsv: String? = null
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val pageIndex: Int,
    val label: String,
    val excerpt: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "highlights",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val pageIndex: Int,
    val quote: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
