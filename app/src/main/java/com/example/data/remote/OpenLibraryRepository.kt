package com.example.data.remote

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Free, zero-API-key Open Library client powering:
 * 1) Hybrid cover & synopsis/subject enrichment for Z-Library search results & detail sheets
 * 2) Curated Discover preview shelves before Z-Library sign-in
 */
class OpenLibraryRepository {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private val enrichmentCache = LruCache<String, OpenLibraryEnrichment>(120)

    private fun cacheKey(isbn: String?, title: String, author: String): String {
        val cleanIsbn = isbn?.replace("-", "")?.trim().orEmpty()
        return if (cleanIsbn.length >= 10) "isbn:$cleanIsbn"
        else "q:${title.lowercase().trim().take(60)}|${author.lowercase().trim().take(30)}"
    }

    fun getCachedEnrichment(book: CatalogBook): OpenLibraryEnrichment? {
        return enrichmentCache.get(cacheKey(book.isbn, book.title, book.author))
    }

    /**
     * Enriches a book via Open Library Search API + Works API (for full descriptions & subjects).
     */
    suspend fun enrichBook(
        book: CatalogBook,
        fetchWorkDescription: Boolean = false
    ): OpenLibraryEnrichment? = withContext(Dispatchers.IO) {
        val key = cacheKey(book.isbn, book.title, book.author)
        val cached = enrichmentCache.get(key)
        if (cached != null && (!fetchWorkDescription || !cached.description.isNullOrBlank())) {
            return@withContext cached
        }

        runCatching {
            val cleanIsbn = book.isbn?.replace("-", "")?.trim()?.takeIf { it.length in listOf(10, 13) }
            val urlBuilder = "https://openlibrary.org/search.json".toHttpUrl().newBuilder()
                .addQueryParameter("limit", "1")
                .addQueryParameter(
                    "fields",
                    "key,title,author_name,first_publish_year,cover_i,isbn,subject,number_of_pages_median"
                )

            if (cleanIsbn != null) {
                urlBuilder.addQueryParameter("isbn", cleanIsbn)
            } else {
                urlBuilder.addQueryParameter("title", book.title.take(100))
                val primaryAuthor = book.author.substringBefore(',').substringBefore(';').trim()
                if (primaryAuthor.isNotBlank() && !primaryAuthor.equals("Unknown Author", true)) {
                    urlBuilder.addQueryParameter("author", primaryAuthor.take(60))
                }
            }

            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "InkwellPalma/1.0 (Android E-Ink Reader; OpenLibrary Hybrid)")
                .build()

            val searchJson = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext cached
                JSONObject(resp.body?.string().orEmpty())
            }

            val docs = searchJson.optJSONArray("docs")
            if (docs == null || docs.length() == 0) return@withContext cached

            val doc = docs.getJSONObject(0)
            val workKey = doc.optString("key").ifBlank { null }
            val coverId = doc.optInt("cover_i", 0)
            val matchedIsbn = cleanIsbn ?: doc.optJSONArray("isbn")?.optString(0)?.takeIf { it.isNotBlank() }

            val coverMed = when {
                coverId > 0 -> "https://covers.openlibrary.org/b/id/$coverId-M.jpg?default=false"
                matchedIsbn != null -> "https://covers.openlibrary.org/b/isbn/$matchedIsbn-M.jpg?default=false"
                else -> null
            }
            val coverLarge = when {
                coverId > 0 -> "https://covers.openlibrary.org/b/id/$coverId-L.jpg?default=false"
                matchedIsbn != null -> "https://covers.openlibrary.org/b/isbn/$matchedIsbn-L.jpg?default=false"
                else -> null
            }

            val subjects = mutableListOf<String>()
            doc.optJSONArray("subject")?.let { arr ->
                for (i in 0 until minOf(arr.length(), 6)) {
                    val s = arr.optString(i).trim()
                    if (s.isNotBlank() && s.length <= 32) subjects.add(s)
                }
            }

            val firstYear = doc.optInt("first_publish_year", 0).takeIf { it > 0 }?.toString()
            val medianPages = doc.optInt("number_of_pages_median", 0).takeIf { it > 0 }

            var description = cached?.description
            if (fetchWorkDescription && description.isNullOrBlank() && workKey != null && workKey.startsWith("/works/")) {
                description = fetchWorkDescriptionText(workKey)
            }

            val enriched = OpenLibraryEnrichment(
                workKey = workKey,
                coverMediumUrl = coverMed,
                coverLargeUrl = coverLarge,
                description = description,
                subjects = subjects,
                firstPublishYear = firstYear,
                matchedIsbn = matchedIsbn,
                pageCount = medianPages
            )
            enrichmentCache.put(key, enriched)
            enriched
        }.getOrElse { cached }
    }

    private fun fetchWorkDescriptionText(workKey: String): String? {
        return runCatching {
            val safeKey = workKey.replace(Regex("[^a-zA-Z0-9/_-]"), "")
            val req = Request.Builder()
                .url("https://openlibrary.org$safeKey.json")
                .header("User-Agent", "InkwellPalma/1.0 (Android E-Ink Reader; OpenLibrary Hybrid)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                // Open Library returns `description` either as a raw string or {"type": "/type/text", "value": "..."}
                val rawDesc = when (val field = json.opt("description")) {
                    is String -> field
                    is JSONObject -> field.optString("value")
                    else -> null
                }
                rawDesc?.takeIf { it.isNotBlank() }?.let { ZLibraryRepository.stripHtml(it) }
            }
        }.getOrNull()
    }

    /**
     * Fetches free, curated catalog preview items from Open Library so the Discover
     * storefront looks like a rich, living library even prior to Z-Library sign-in.
     */
    suspend fun fetchPreviewShelf(
        query: String,
        limit: Int = 10
    ): List<CatalogBook> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://openlibrary.org/search.json".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter(
                    "fields",
                    "key,title,author_name,first_publish_year,cover_i,isbn,publisher,number_of_pages_median,subject"
                )
                .build()

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "InkwellPalma/1.0 (Android E-Ink Reader; OpenLibrary Preview)")
                .build()

            val json = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                JSONObject(resp.body?.string().orEmpty())
            }

            val docs = json.optJSONArray("docs") ?: return@withContext emptyList()
            val results = mutableListOf<CatalogBook>()
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val title = doc.optString("title").trim()
                if (title.isBlank()) continue
                val key = doc.optString("key").ifBlank { "ol_$i" }
                val author = doc.optJSONArray("author_name")?.optString(0)?.trim().orEmpty().ifBlank { "Classic Edition" }
                val coverId = doc.optInt("cover_i", 0)
                val coverUrl = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-M.jpg?default=false" else null
                val largeCover = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-L.jpg?default=false" else null
                val year = doc.optInt("first_publish_year", 0).takeIf { it > 0 }?.toString()
                val pages = doc.optInt("number_of_pages_median", 0).takeIf { it > 0 }?.toString()
                val publisher = doc.optJSONArray("publisher")?.optString(0)?.takeIf { it.isNotBlank() }
                val isbn = doc.optJSONArray("isbn")?.optString(0)?.takeIf { it.isNotBlank() }

                val subjects = mutableListOf<String>()
                doc.optJSONArray("subject")?.let { arr ->
                    for (j in 0 until minOf(arr.length(), 5)) {
                        val s = arr.optString(j).trim()
                        if (s.isNotBlank() && s.length <= 32) subjects.add(s)
                    }
                }

                val book = CatalogBook(
                    id = key.removePrefix("/works/"),
                    hash = "",
                    title = title,
                    author = author,
                    extension = "epub",
                    year = year,
                    language = "English",
                    publisher = publisher,
                    pages = pages,
                    isbn = isbn,
                    coverUrl = coverUrl,
                    isPreviewOnly = true
                )

                // Seed cache so detail sheet knows the workKey & subjects immediately
                enrichmentCache.put(
                    cacheKey(isbn, title, author),
                    OpenLibraryEnrichment(
                        workKey = key,
                        coverMediumUrl = coverUrl,
                        coverLargeUrl = largeCover,
                        subjects = subjects,
                        firstPublishYear = year,
                        matchedIsbn = isbn,
                        pageCount = pages?.toIntOrNull()
                    )
                )
                results.add(book)
            }
            results
        }.getOrDefault(emptyList())
    }
}
