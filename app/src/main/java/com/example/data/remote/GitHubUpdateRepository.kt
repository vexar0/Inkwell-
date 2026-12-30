package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String?,
    val isPrerelease: Boolean,
    val apkAssetName: String?,
    val apkAssetSizeBytes: Long,
    val apkBrowserDownloadUrl: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val release: GitHubReleaseInfo
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String?,
        val release: GitHubReleaseInfo?
    ) : UpdateCheckResult

    data class NoReleasesPublished(
        val currentVersion: String,
        val releasesUrl: String
    ) : UpdateCheckResult

    data class Error(
        val message: String
    ) : UpdateCheckResult
}

sealed interface ApkDownloadResult {
    data class Success(val apkFile: File) : ApkDownloadResult
    data class Error(val message: String) : ApkDownloadResult
}

/**
 * Checks GitHub Releases for vexar0/Inkwell-, streams release APK assets directly into
 * app-private cache/updates/, verifies APK archive headers, and hands off installation
 * to the Android Package Installer via FileProvider.
 */
class GitHubUpdateRepository(private val context: Context) {

    companion object {
        const val REPO_OWNER = "vexar0"
        const val REPO_NAME = "Inkwell-"
        const val REPO_WEB_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
        const val RELEASES_WEB_URL = "$REPO_WEB_URL/releases"
        private const val API_LATEST_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        private const val API_LIST_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=5"

        /**
         * Compares two version strings such as "1.0", "v1.0.2", "1.2.0-beta.1".
         * Returns > 0 if candidate is newer than current, 0 if equal, < 0 if older.
         */
        fun compareVersions(candidate: String, current: String): Int {
            val cParts = parseVersionCore(candidate)
            val curParts = parseVersionCore(current)
            val maxLen = maxOf(cParts.size, curParts.size)
            for (i in 0 until maxLen) {
                val a = cParts.getOrElse(i) { 0 }
                val b = curParts.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            val cPre = isPreReleaseTag(candidate)
            val curPre = isPreReleaseTag(current)
            return when {
                !cPre && curPre -> 1
                cPre && !curPre -> -1
                else -> 0
            }
        }

        private fun parseVersionCore(raw: String): List<Int> {
            val stripped = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return stripped.split('.')
                .mapNotNull { seg ->
                    val digits = seg.takeWhile { it.isDigit() }
                    digits.toIntOrNull()
                }
                .ifEmpty { listOf(0) }
        }

        private fun isPreReleaseTag(raw: String): Boolean {
            val lower = raw.lowercase()
            return lower.contains("-alpha") ||
                lower.contains("-beta") ||
                lower.contains("-rc") ||
                lower.contains("pre")
        }

        fun parseReleaseJson(
            json: JSONObject,
            preferredAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()
        ): GitHubReleaseInfo? {
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) return null
            val name = json.optString("name").trim().ifBlank { tag }
            val body = json.optString("body").trim()
            val htmlUrl = sanitizeGitHubUrl(json.optString("html_url")) ?: RELEASES_WEB_URL
            val publishedAt = json.optString("published_at").trim().takeIf { it.isNotEmpty() }
            val prerelease = json.optBoolean("prerelease", false)

            var bestRank = Int.MAX_VALUE
            var apkName: String? = null
            var apkSize = 0L
            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                val normalizedAbis = preferredAbis.map { it.lowercase() }
                val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name").trim()
                    if (!assetName.endsWith(".apk", ignoreCase = true)) continue
                    val candidateUrl = sanitizeGitHubUrl(asset.optString("browser_download_url")) ?: continue
                    val lower = assetName.lowercase()
                    val matchingAbiIndex = normalizedAbis.indexOfFirst { lower.contains(it) }
                    val isUniversal = lower.contains("universal")
                    val mentionsOtherAbi = knownAbis.any { lower.contains(it) } && matchingAbiIndex == -1
                    val rank = when {
                        matchingAbiIndex >= 0 -> matchingAbiIndex
                        isUniversal -> normalizedAbis.size + 1
                        !mentionsOtherAbi -> normalizedAbis.size + 2
                        else -> normalizedAbis.size + 10
                    }
                    if (rank < bestRank) {
                        bestRank = rank
                        apkName = assetName
                        apkSize = asset.optLong("size", 0L)
                        apkUrl = candidateUrl
                    }
                }
            }

            return GitHubReleaseInfo(
                tagName = tag,
                releaseName = name,
                releaseNotes = cleanReleaseNotes(body),
                htmlUrl = htmlUrl,
                publishedAt = publishedAt?.take(10),
                isPrerelease = prerelease,
                apkAssetName = apkName,
                apkAssetSizeBytes = apkSize,
                apkBrowserDownloadUrl = apkUrl
            )
        }

        fun sanitizeGitHubUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "https") return null
            val host = parsed.host.lowercase()
            val allowed = host == "github.com" ||
                host.endsWith(".github.com") ||
                host == "objects.githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
            return if (allowed) trimmed else null
        }

        fun cleanReleaseNotes(raw: String): String {
            if (raw.isBlank()) return "No release notes provided for this build."
            return raw
                .replace("\r\n", "\n")
                .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
                .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
                .replace(Regex("`([^`]+)`"), "$1")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
                .take(1800)
        }

        fun buildSafeApkFileName(release: GitHubReleaseInfo): String {
            val safeTag = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "latest" }
            return "inkwell_update_$safeTag.apk"
        }

        fun isValidApkZipHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            return runCatching {
                val header = ByteArray(4)
                file.inputStream().use { it.read(header) }
                header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }.getOrDefault(false)
        }

        fun canRequestPackageInstalls(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                context.packageManager.canRequestPackageInstalls()
        }

        fun createUnknownSourcesSettingsIntent(context: Context): Intent {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            } else {
                Intent(Settings.ACTION_SECURITY_SETTINGS)
            }
        }

        fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
            return runCatching {
                require(apkFile.exists() && isValidApkZipHeader(apkFile)) {
                    "Downloaded APK file is missing or corrupted."
                }
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            }
        }
    }

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun updatesDir(): File = File(context.cacheDir, "updates").apply { mkdirs() }

    fun getExistingDownloadedApk(release: GitHubReleaseInfo): File? {
        val dir = updatesDir()
        val candidate = File(dir, buildSafeApkFileName(release))
        val baseCanonical = dir.canonicalPath + File.separator
        if (!candidate.canonicalPath.startsWith(baseCanonical)) return null
        return if (candidate.exists() && isValidApkZipHeader(candidate)) candidate else null
    }

    suspend fun checkForUpdates(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val latestRequest = buildRequest(API_LATEST_URL)
            apiClient.newCall(latestRequest).execute().use { resp ->
                when {
                    resp.isSuccessful -> {
                        val body = resp.body?.string().orEmpty()
                        val json = runCatching { JSONObject(body) }.getOrNull()
                            ?: return@withContext UpdateCheckResult.Error("Invalid response from GitHub Releases.")
                        val release = parseReleaseJson(json)
                            ?: return@withContext UpdateCheckResult.NoReleasesPublished(currentVersion, RELEASES_WEB_URL)
                        return@withContext evaluateRelease(currentVersion, release)
                    }
                    resp.code == 404 -> {
                        return@withContext fetchFallbackReleaseList(currentVersion)
                    }
                    resp.code == 403 -> {
                        return@withContext UpdateCheckResult.Error("GitHub API rate limit reached. Try again later or open Releases in browser.")
                    }
                    else -> {
                        return@withContext UpdateCheckResult.Error("GitHub check failed (HTTP ${resp.code}).")
                    }
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Could not reach GitHub: ${e.localizedMessage ?: "Network unavailable"}")
        }
    }

    /**
     * Streams the GitHub release APK into cacheDir/updates/ with progress callbacks,
     * cancellation support, path confinement, and ZIP/APK header verification.
     */
    suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (progress: Float, bytesRead: Long, totalBytes: Long) -> Unit
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        val safeUrl = sanitizeGitHubUrl(release.apkBrowserDownloadUrl)
            ?: return@withContext ApkDownloadResult.Error("No downloadable APK asset attached to ${release.tagName}.")

        val dir = updatesDir()
        val fileName = buildSafeApkFileName(release)
        val targetFile = File(dir, fileName)
        val tempFile = File(dir, "$fileName.part")

        val baseCanonical = dir.canonicalPath + File.separator
        if (!targetFile.canonicalPath.startsWith(baseCanonical) ||
            !tempFile.canonicalPath.startsWith(baseCanonical)
        ) {
            return@withContext ApkDownloadResult.Error("Blocked invalid APK cache path.")
        }

        // Remove stale APK update files so cache stays tidy
        dir.listFiles()?.forEach { existing ->
            if (existing.name != fileName) {
                runCatching { existing.delete() }
            }
        }

        try {
            val req = Request.Builder()
                .url(safeUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "InkwellPalma/${BuildConfig.VERSION_NAME} (Android)")
                .get()
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ApkDownloadResult.Error("APK download failed (HTTP ${resp.code}).")
                }
                val body = resp.body ?: return@withContext ApkDownloadResult.Error("Empty APK download stream.")
                val expectedTotal = body.contentLength().takeIf { it > 0L } ?: release.apkAssetSizeBytes
                var bytesRead = 0L
                val buffer = ByteArray(16 * 1024)
                var lastReportedPct = -1

                onProgress(0f, 0L, expectedTotal)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            if (!isActive) {
                                throw CancellationException("APK download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            val fraction = if (expectedTotal > 0L) {
                                (bytesRead.toFloat() / expectedTotal.toFloat()).coerceIn(0f, 0.99f)
                            } else 0f
                            val pct = (fraction * 100).toInt()
                            if (pct != lastReportedPct || expectedTotal <= 0L) {
                                lastReportedPct = pct
                                onProgress(fraction, bytesRead, expectedTotal)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!isValidApkZipHeader(tempFile)) {
                runCatching { tempFile.delete() }
                return@withContext ApkDownloadResult.Error("Downloaded file is not a valid Android APK archive.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                runCatching { tempFile.delete() }
            }

            val finalSize = targetFile.length()
            onProgress(1f, finalSize, finalSize)
            ApkDownloadResult.Success(targetFile)
        } catch (ce: CancellationException) {
            runCatching { tempFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            ApkDownloadResult.Error("APK download failed: ${e.localizedMessage ?: "Connection interrupted"}")
        }
    }

    private fun fetchFallbackReleaseList(currentVersion: String): UpdateCheckResult {
        return try {
            val req = buildRequest(API_LIST_URL)
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 404) {
                        return UpdateCheckResult.NoReleasesPublished(currentVersion, RELEASES_WEB_URL)
                    }
                    return UpdateCheckResult.Error("GitHub releases lookup failed (HTTP ${resp.code}).")
                }
                val raw = resp.body?.string().orEmpty()
                val arr = runCatching { JSONArray(raw) }.getOrNull()
                    ?: return UpdateCheckResult.NoReleasesPublished(currentVersion, RELEASES_WEB_URL)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    val release = parseReleaseJson(obj) ?: continue
                    return evaluateRelease(currentVersion, release)
                }
                UpdateCheckResult.NoReleasesPublished(currentVersion, RELEASES_WEB_URL)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Could not reach GitHub: ${e.localizedMessage ?: "Network unavailable"}")
        }
    }

    private fun evaluateRelease(currentVersion: String, release: GitHubReleaseInfo): UpdateCheckResult {
        return if (compareVersions(release.tagName, currentVersion) > 0) {
            UpdateCheckResult.UpdateAvailable(currentVersion = currentVersion, release = release)
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = currentVersion,
                latestTag = release.tagName,
                release = release
            )
        }
    }

    private fun buildRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "InkwellPalma/${BuildConfig.VERSION_NAME} (Android)")
            .get()
            .build()
    }
}
