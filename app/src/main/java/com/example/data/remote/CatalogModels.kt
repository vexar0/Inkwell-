package com.example.data.remote

/**
 * Unified catalog book model combining Z-Library EAPI book records with
 * optional free Open Library enrichment (high-res covers, descriptions, subjects).
 */
data class CatalogBook(
    val id: String,
    val hash: String,
    val title: String,
    val author: String,
    val extension: String,
    val filesizeString: String? = null,
    val filesizeBytes: Long = 0L,
    val year: String? = null,
    val language: String? = null,
    val publisher: String? = null,
    val pages: String? = null,
    val isbn: String? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val isPreviewOnly: Boolean = false // True when browsed via Open Library prior to Z-Library sign-in
) {
    /** Deterministic identifier stored in local Room `books.md5` column for deduplication. */
    val sourceKey: String
        get() = if (isPreviewOnly) "ol:$id" else "zlib:$id:$hash"

    val normalizedFormat: String
        get() = extension.lowercase().trim().removePrefix(".").ifBlank { "epub" }

    val isSupportedReaderFormat: Boolean
        get() = normalizedFormat in setOf("epub", "pdf", "txt")
}

data class OpenLibraryEnrichment(
    val workKey: String? = null,
    val coverMediumUrl: String? = null,
    val coverLargeUrl: String? = null,
    val description: String? = null,
    val subjects: List<String> = emptyList(),
    val firstPublishYear: String? = null,
    val matchedIsbn: String? = null,
    val pageCount: Int? = null
)

data class ZLibraryProfile(
    val userId: String,
    val userKey: String,
    val name: String,
    val email: String,
    val downloadsToday: Int,
    val downloadsLimit: Int
) {
    val downloadsLeft: Int
        get() = (downloadsLimit - downloadsToday).coerceAtLeast(0)
}

data class ZLibrarySearchPage(
    val books: List<CatalogBook>,
    val currentPage: Int,
    val hasMore: Boolean
)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val httpCode: Int? = null) : ApiResult<Nothing>()
}

data class DownloadedBookArtifact(
    val file: java.io.File,
    val coverFile: java.io.File?
)
