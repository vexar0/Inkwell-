package com.example.data.remote

import android.content.Context
import com.example.data.local.ZLibrarySettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Direct native Kotlin client for Z-Library's JSON Mobile EAPI
 * (modeled after github.com/baroxyton/zlibrary-eapi-documentation).
 *
 * Endpoints:
 *   POST /eapi/user/login
 *   GET  /eapi/user/profile
 *   POST /eapi/book/search
 *   GET  /eapi/book/most-popular
 *   GET  /eapi/book/recently
 *   GET  /eapi/book/{id}/{hash}
 *   GET  /eapi/book/{id}/{hash}/file
 */
class ZLibraryRepository(private val context: Context) {

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun normalizeDomain(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" && parsed.scheme != "http") return null
        return "${parsed.scheme}://${parsed.host}" + if (parsed.port != 80 && parsed.port != 443) ":${parsed.port}" else ""
    }

    private fun buildRequestBuilder(
        url: String,
        userId: String = "",
        userKey: String = ""
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("source", "android")
            .header("User-Agent", "InkwellPalma/1.0 (Android; E-Ink Reader)")
            .header("Accept", "application/json")

        val uid = userId.trim()
        val ukey = userKey.trim()
        if (uid.isNotEmpty() && ukey.isNotEmpty()) {
            builder.header("remix-userid", uid)
            builder.header("remix-userkey", ukey)
            builder.header("Cookie", "remix_userid=$uid; remix_userkey=$ukey")
        }
        return builder
    }

    suspend fun loginWithEmail(
        domain: String,
        email: String,
        password: String
    ): ApiResult<ZLibraryProfile> = withContext(Dispatchers.IO) {
        val base = normalizeDomain(domain)
            ?: return@withContext ApiResult.Error("Enter a valid Z-Library domain (e.g., https://z-library.sk).")
        if (email.isBlank() || password.isBlank()) {
            return@withContext ApiResult.Error("Enter both your Z-Library email and password.")
        }

        try {
            val form = FormBody.Builder()
                .add("email", email.trim())
                .add("password", password)
                .build()

            val req = buildRequestBuilder("$base/eapi/user/login")
                .post(form)
                .build()

            apiClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Sign-in failed (HTTP ${resp.code}). Check your domain and credentials."),
                        resp.code
                    )
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext ApiResult.Error("Unexpected non-JSON response from domain. Verify this domain supports Z-Library EAPI.")

                if (!isEapiSuccess(json)) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Invalid email or password.")
                    )
                }

                val userObj = json.optJSONObject("user") ?: json
                val uid = userObj.optString("id").ifBlank { userObj.optString("remix_userid") }
                val ukey = userObj.optString("remix_userkey").ifBlank { json.optString("remix_userkey") }
                if (uid.isBlank() || ukey.isBlank()) {
                    return@withContext ApiResult.Error("Login succeeded but session tokens were missing. Try Manual Token sign-in.")
                }

                val profile = ZLibraryProfile(
                    userId = uid,
                    userKey = ukey,
                    name = userObj.optString("name").ifBlank { email.substringBefore('@') },
                    email = userObj.optString("email").ifBlank { email.trim() },
                    downloadsToday = userObj.optInt("downloads_today", 0),
                    downloadsLimit = userObj.optInt("downloads_limit", 10).coerceAtLeast(1)
                )
                ApiResult.Success(profile)
            }
        } catch (e: Exception) {
            ApiResult.Error("Connection failed: ${e.localizedMessage ?: "Domain unreachable"}")
        }
    }

    suspend fun fetchProfile(settings: ZLibrarySettings): ApiResult<ZLibraryProfile> =
        withContext(Dispatchers.IO) {
            val base = normalizeDomain(settings.domainUrl)
                ?: return@withContext ApiResult.Error("Configure a valid Z-Library domain first.")
            if (settings.remixUserId.isBlank() || settings.remixUserKey.isBlank()) {
                return@withContext ApiResult.Error("Sign in or enter your remix_userid and remix_userkey tokens.")
            }

            try {
                val req = buildRequestBuilder(
                    url = "$base/eapi/user/profile",
                    userId = settings.remixUserId,
                    userKey = settings.remixUserKey
                ).get().build()

                apiClient.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext ApiResult.Error(
                            parseErrorMessage(rawBody, "Session verification failed (HTTP ${resp.code})."),
                            resp.code
                        )
                    }
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                        ?: return@withContext ApiResult.Error("Invalid JSON from /eapi/user/profile.")
                    if (!isEapiSuccess(json)) {
                        return@withContext ApiResult.Error(
                            parseErrorMessage(rawBody, "Session expired or invalid tokens.")
                        )
                    }
                    val user = json.optJSONObject("user") ?: json
                    val profile = ZLibraryProfile(
                        userId = user.optString("id").ifBlank { settings.remixUserId },
                        userKey = user.optString("remix_userkey").ifBlank { settings.remixUserKey },
                        name = user.optString("name").ifBlank { settings.accountName.ifBlank { "Reader" } },
                        email = user.optString("email").ifBlank { settings.accountEmail },
                        downloadsToday = user.optInt("downloads_today", 0),
                        downloadsLimit = user.optInt("downloads_limit", 10).coerceAtLeast(1)
                    )
                    ApiResult.Success(profile)
                }
            } catch (e: Exception) {
                ApiResult.Error("Could not reach Z-Library: ${e.localizedMessage ?: "Network error"}")
            }
        }

    suspend fun searchBooks(
        query: String,
        settings: ZLibrarySettings,
        extensionFilter: String? = null,
        languageFilter: String? = null,
        yearFrom: Int? = null,
        yearTo: Int? = null,
        page: Int = 1,
        limit: Int = 20
    ): ApiResult<ZLibrarySearchPage> = withContext(Dispatchers.IO) {
        val base = normalizeDomain(settings.domainUrl)
            ?: return@withContext ApiResult.Error("Configure a valid Z-Library domain first.")
        if (!settings.isSignedIn) {
            return@withContext ApiResult.Error("Sign in to Z-Library to search downloadable editions.")
        }

        try {
            val formBuilder = FormBody.Builder()
                .add("message", query.trim().take(256))
                .add("page", page.coerceAtLeast(1).toString())
                .add("limit", limit.coerceIn(5, 50).toString())

            if (!extensionFilter.isNullOrBlank()) {
                formBuilder.add("extensions[]", extensionFilter.lowercase())
            }
            if (!languageFilter.isNullOrBlank()) {
                formBuilder.add("languages[]", languageFilter.lowercase())
            }
            if (yearFrom != null) {
                formBuilder.add("yearFrom", yearFrom.toString())
            }
            if (yearTo != null) {
                formBuilder.add("yearTo", yearTo.toString())
            }

            val req = buildRequestBuilder(
                url = "$base/eapi/book/search",
                userId = settings.remixUserId,
                userKey = settings.remixUserKey
            ).post(formBuilder.build()).build()

            apiClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Search failed (HTTP ${resp.code})."),
                        resp.code
                    )
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext ApiResult.Error("Invalid response from Z-Library search.")
                if (!isEapiSuccess(json)) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Search rejected by Z-Library. Check your account session.")
                    )
                }

                val books = parseBooksArray(json.optJSONArray("books"), base)
                val pagination = json.optJSONObject("pagination")
                val totalPages = pagination?.optInt("total_pages", page) ?: if (books.size >= limit) page + 1 else page
                ApiResult.Success(
                    ZLibrarySearchPage(
                        books = books,
                        currentPage = page,
                        hasMore = page < totalPages && books.isNotEmpty()
                    )
                )
            }
        } catch (e: Exception) {
            ApiResult.Error("Search connection error: ${e.localizedMessage ?: "Unreachable"}")
        }
    }

    suspend fun getMostPopular(settings: ZLibrarySettings): ApiResult<List<CatalogBook>> =
        fetchBookListEndpoint("eapi/book/most-popular", settings)

    suspend fun getRecentlyAdded(settings: ZLibrarySettings): ApiResult<List<CatalogBook>> =
        fetchBookListEndpoint("eapi/book/recently", settings)

    private suspend fun fetchBookListEndpoint(
        path: String,
        settings: ZLibrarySettings
    ): ApiResult<List<CatalogBook>> = withContext(Dispatchers.IO) {
        val base = normalizeDomain(settings.domainUrl)
            ?: return@withContext ApiResult.Error("Configure a valid Z-Library domain.")
        if (!settings.isSignedIn) {
            return@withContext ApiResult.Error("Sign in required.")
        }

        try {
            val req = buildRequestBuilder(
                url = "$base/$path",
                userId = settings.remixUserId,
                userKey = settings.remixUserKey
            ).get().build()

            apiClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error("Feed unavailable (HTTP ${resp.code}).", resp.code)
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext ApiResult.Error("Invalid feed JSON.")
                if (!isEapiSuccess(json)) {
                    return@withContext ApiResult.Error(parseErrorMessage(rawBody, "Feed request failed."))
                }
                val books = parseBooksArray(json.optJSONArray("books"), base)
                ApiResult.Success(books)
            }
        } catch (e: Exception) {
            ApiResult.Error("Could not load feed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun getBookDetails(
        bookId: String,
        bookHash: String,
        settings: ZLibrarySettings
    ): ApiResult<CatalogBook> = withContext(Dispatchers.IO) {
        val base = normalizeDomain(settings.domainUrl)
            ?: return@withContext ApiResult.Error("Invalid Z-Library domain.")
        if (!settings.isSignedIn) return@withContext ApiResult.Error("Sign in required.")

        try {
            val safeId = bookId.replace(Regex("[^a-zA-Z0-9_-]"), "")
            val safeHash = bookHash.replace(Regex("[^a-zA-Z0-9_-]"), "")
            val req = buildRequestBuilder(
                url = "$base/eapi/book/$safeId/$safeHash",
                userId = settings.remixUserId,
                userKey = settings.remixUserKey
            ).get().build()

            apiClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error("Details unavailable (HTTP ${resp.code}).", resp.code)
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext ApiResult.Error("Invalid details payload.")
                val bookObj = json.optJSONObject("book") ?: return@withContext ApiResult.Error("Missing book payload.")
                val parsed = parseBookObject(bookObj, base)
                    ?: return@withContext ApiResult.Error("Could not parse book details.")
                ApiResult.Success(parsed)
            }
        } catch (e: Exception) {
            ApiResult.Error("Failed to fetch details: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun downloadBook(
        book: CatalogBook,
        preferredCoverUrl: String?,
        settings: ZLibrarySettings,
        profileId: Long = 1L,
        onProgress: (Float) -> Unit
    ): ApiResult<DownloadedBookArtifact> = withContext(Dispatchers.IO) {
        val base = normalizeDomain(settings.domainUrl)
            ?: return@withContext ApiResult.Error("Configure your Z-Library domain first.")
        if (!settings.isSignedIn) {
            return@withContext ApiResult.Error("Sign in to Z-Library before downloading books.")
        }
        if (book.isPreviewOnly) {
            return@withContext ApiResult.Error("Sign in to Z-Library and search this title to download an EPUB or PDF.")
        }

        try {
            onProgress(0.06f)
            val safeId = book.id.replace(Regex("[^a-zA-Z0-9_-]"), "")
            val safeHash = book.hash.replace(Regex("[^a-zA-Z0-9_-]"), "")
            val linkReq = buildRequestBuilder(
                url = "$base/eapi/book/$safeId/$safeHash/file",
                userId = settings.remixUserId,
                userKey = settings.remixUserKey
            ).get().build()

            var resolvedDownloadUrl: String? = null
            var resolvedExtension = book.normalizedFormat

            apiClient.newCall(linkReq).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Download link request failed (HTTP ${resp.code})."),
                        resp.code
                    )
                }
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext ApiResult.Error("Invalid response from /file endpoint.")
                if (!isEapiSuccess(json)) {
                    return@withContext ApiResult.Error(
                        parseErrorMessage(rawBody, "Daily download limit reached or file unavailable.")
                    )
                }
                val fileObj = json.optJSONObject("file") ?: json
                resolvedDownloadUrl = fileObj.optString("downloadLink").ifBlank {
                    fileObj.optString("download_link")
                }
                val extFromResp = fileObj.optString("extension").trim().lowercase()
                if (extFromResp.isNotBlank()) resolvedExtension = extFromResp
            }

            val dlUrl = resolvedDownloadUrl?.trim().orEmpty()
            val parsedDlUrl = dlUrl.toHttpUrlOrNull()
            if (parsedDlUrl == null || (parsedDlUrl.scheme != "https" && parsedDlUrl.scheme != "http")) {
                return@withContext ApiResult.Error("Z-Library did not return a valid HTTP/HTTPS download link.")
            }

            onProgress(0.14f)

            val booksDir = File(context.filesDir, "books/profile_${profileId.coerceAtLeast(1L)}").apply { mkdirs() }
            val safeExt = resolvedExtension.replace(Regex("[^a-z0-9]"), "").ifBlank { "epub" }
            val fileSlug = "zlib_${safeId}_${safeHash.take(8)}"
            val targetFile = File(booksDir, "$fileSlug.$safeExt")
            val tempFile = File(booksDir, "$fileSlug.$safeExt.part")

            // Strict path confinement verification inside app-private books/ directory
            val baseCanonical = booksDir.canonicalPath + File.separator
            if (!targetFile.canonicalPath.startsWith(baseCanonical) ||
                !tempFile.canonicalPath.startsWith(baseCanonical)
            ) {
                return@withContext ApiResult.Error("Blocked invalid download file path.")
            }

            val baseHost = base.toHttpUrlOrNull()?.host.orEmpty()
            val isSameDomain = baseHost.isNotEmpty() &&
                (parsedDlUrl.host.equals(baseHost, ignoreCase = true) ||
                    parsedDlUrl.host.endsWith(".$baseHost", ignoreCase = true))

            val fileReq = buildRequestBuilder(
                url = dlUrl,
                userId = if (isSameDomain) settings.remixUserId else "",
                userKey = if (isSameDomain) settings.remixUserKey else ""
            ).get().build()

            downloadClient.newCall(fileReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error("File download returned HTTP ${resp.code}.", resp.code)
                }
                val body = resp.body ?: return@withContext ApiResult.Error("Empty file stream.")
                val totalBytes = body.contentLength()
                var copied = 0L
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (totalBytes > 0) {
                                val pct = 0.14f + 0.80f * (copied.toFloat() / totalBytes.toFloat())
                                onProgress(pct.coerceIn(0.14f, 0.94f))
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)

            val coverToFetch = preferredCoverUrl?.takeIf { isValidHttpUrl(it) }
                ?: book.coverUrl?.takeIf { isValidHttpUrl(it) }
            val coverFile = coverToFetch?.let { downloadCoverQuietly(it, fileSlug, profileId) }

            onProgress(1f)
            ApiResult.Success(DownloadedBookArtifact(file = targetFile, coverFile = coverFile))
        } catch (e: Exception) {
            ApiResult.Error("Download failed: ${e.localizedMessage ?: "Connection interrupted"}")
        }
    }

    private fun downloadCoverQuietly(url: String, slug: String, profileId: Long): File? {
        return runCatching {
            val coversDir = File(context.filesDir, "covers/profile_${profileId.coerceAtLeast(1L)}").apply { mkdirs() }
            val outFile = File(coversDir, "${slug}_cover.jpg")
            if (!outFile.canonicalPath.startsWith(coversDir.canonicalPath + File.separator)) return null
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "InkwellPalma/1.0 (Android; E-Ink Reader)")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.size < 256) return null
                outFile.writeBytes(bytes)
                outFile
            }
        }.getOrNull()
    }

    private fun isEapiSuccess(json: JSONObject): Boolean {
        val raw = json.opt("success") ?: return false
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() == 1
            is String -> raw == "1" || raw.equals("true", ignoreCase = true)
            else -> false
        }
    }

    private fun parseErrorMessage(rawBody: String, fallback: String): String {
        val json = runCatching { JSONObject(rawBody) }.getOrNull()
        val msg = json?.optString("error")?.ifBlank { json.optString("message") }
        return if (!msg.isNullOrBlank()) stripHtml(msg).take(220) else fallback
    }

    private fun parseBooksArray(array: JSONArray?, baseUrl: String): List<CatalogBook> {
        if (array == null) return emptyList()
        val list = mutableListOf<CatalogBook>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseBookObject(obj, baseUrl)?.let { list.add(it) }
        }
        return list
    }

    private fun parseBookObject(obj: JSONObject, baseUrl: String): CatalogBook? {
        val id = obj.opt("id")?.toString()?.trim().orEmpty()
        val hash = obj.optString("hash").trim()
        if (id.isBlank()) return null

        val rawCover = obj.optString("cover").trim()
        val resolvedCover = when {
            rawCover.isBlank() || rawCover.contains("cover-not-exists", true) -> null
            rawCover.startsWith("http://") || rawCover.startsWith("https://") -> rawCover
            rawCover.startsWith("/") -> "$baseUrl$rawCover"
            else -> null
        }

        val rawDesc = obj.optString("description").trim()
        val cleanDesc = if (rawDesc.isNotBlank()) stripHtml(rawDesc) else null
        val yearStr = obj.opt("year")?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
        val pagesStr = obj.opt("pages")?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
        val isbnStr = obj.optString("identifier").ifBlank { obj.optString("isbn") }
            .split(',', ';', ' ')
            .firstOrNull { it.replace("-", "").length in listOf(10, 13) }

        return CatalogBook(
            id = id,
            hash = hash,
            title = stripHtml(obj.optString("title").ifBlank { "Untitled" }),
            author = stripHtml(obj.optString("author").ifBlank { "Unknown Author" }),
            extension = obj.optString("extension").ifBlank { "epub" }.lowercase(),
            filesizeString = obj.optString("filesizeString").ifBlank { null },
            filesizeBytes = obj.optLong("filesize", 0L),
            year = yearStr,
            language = obj.optString("language").ifBlank { null },
            publisher = obj.optString("publisher").ifBlank { null },
            pages = pagesStr,
            isbn = isbnStr,
            coverUrl = resolvedCover,
            description = cleanDesc,
            isPreviewOnly = false
        )
    }

    private fun isValidHttpUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.scheme == "https" || parsed.scheme == "http"
    }

    companion object {
        fun stripHtml(raw: String): String {
            return raw
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }
    }
}
