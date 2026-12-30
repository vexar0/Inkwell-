package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GitHubUpdateRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubUpdateRepositoryTest {

    @Test
    fun `compareVersions handles standard semver and prerelease tags`() {
        assertTrue(GitHubUpdateRepository.compareVersions("v1.0.1", "1.0") > 0)
        assertTrue(GitHubUpdateRepository.compareVersions("v2.0", "1.9.9") > 0)
        assertEquals(0, GitHubUpdateRepository.compareVersions("v1.0.0", "1.0"))
        assertTrue(GitHubUpdateRepository.compareVersions("0.9.5", "1.0") < 0)
        assertTrue(GitHubUpdateRepository.compareVersions("1.2.0", "1.2.0-beta.1") > 0)
        assertTrue(GitHubUpdateRepository.compareVersions("1.2.0-beta.1", "1.2.0") < 0)
    }

    @Test
    fun `parseReleaseJson extracts apk asset and sanitizes URLs`() {
        val json = JSONObject().apply {
            put("tag_name", "v1.3.0")
            put("name", "Inkwell 1.3.0")
            put("body", "## What's New\n- **Multi-user profiles**\n- Faster E-Ink refresh")
            put("html_url", "https://github.com/vexar0/Inkwell-/releases/tag/v1.3.0")
            put("published_at", "2026-12-29T12:00:00Z")
            put("prerelease", false)
            put(
                "assets",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "Inkwell-v1.3.0.apk")
                        put("size", 8_500_000L)
                        put(
                            "browser_download_url",
                            "https://github.com/vexar0/Inkwell-/releases/download/v1.3.0/Inkwell-v1.3.0.apk"
                        )
                    }
                )
            )
        }

        val info = GitHubUpdateRepository.parseReleaseJson(json)!!
        assertEquals("v1.3.0", info.tagName)
        assertEquals("Inkwell 1.3.0", info.releaseName)
        assertEquals("2026-12-29", info.publishedAt)
        assertEquals("Inkwell-v1.3.0.apk", info.apkAssetName)
        assertEquals(8_500_000L, info.apkAssetSizeBytes)
        assertTrue(info.releaseNotes.contains("Multi-user profiles"))
        assertNull(GitHubUpdateRepository.sanitizeGitHubUrl("http://github.com/vexar0/Inkwell-"))
        assertNull(GitHubUpdateRepository.sanitizeGitHubUrl("https://evil.example.com/fake.apk"))
    }

    @Test
    fun `buildSafeApkFileName strips path traversal characters`() {
        val release = GitHubReleaseInfo(
            tagName = "../../v1.4.0/evil",
            releaseName = "Release",
            releaseNotes = "",
            htmlUrl = GitHubUpdateRepository.RELEASES_WEB_URL,
            publishedAt = "2026-12-29",
            isPrerelease = false,
            apkAssetName = "Inkwell.apk",
            apkAssetSizeBytes = 1024L,
            apkBrowserDownloadUrl = "https://github.com/vexar0/Inkwell-/releases/download/v1.4.0/Inkwell.apk"
        )
        val safeName = GitHubUpdateRepository.buildSafeApkFileName(release)
        assertFalse(safeName.contains("/"))
        assertFalse(safeName.contains("\\"))
        assertTrue(safeName.startsWith("inkwell_update_"))
        assertTrue(safeName.endsWith(".apk"))
    }

    @Test
    fun `isValidApkZipHeader and getExistingDownloadedApk validate cached APK files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = GitHubUpdateRepository(context)
        val release = GitHubReleaseInfo(
            tagName = "v1.5.0",
            releaseName = "Inkwell 1.5.0",
            releaseNotes = "",
            htmlUrl = GitHubUpdateRepository.RELEASES_WEB_URL,
            publishedAt = "2026-12-29",
            isPrerelease = false,
            apkAssetName = "Inkwell-v1.5.0.apk",
            apkAssetSizeBytes = 16L,
            apkBrowserDownloadUrl = "https://github.com/vexar0/Inkwell-/releases/download/v1.5.0/Inkwell-v1.5.0.apk"
        )

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val cachedApk = File(updatesDir, GitHubUpdateRepository.buildSafeApkFileName(release))
        try {
            // Invalid content (HTML error page instead of ZIP/APK)
            cachedApk.writeBytes("<html>404</html>".toByteArray())
            assertFalse(GitHubUpdateRepository.isValidApkZipHeader(cachedApk))
            assertNull(repo.getExistingDownloadedApk(release))

            // Valid ZIP/APK magic bytes PK\x03\x04
            cachedApk.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00))
            assertTrue(GitHubUpdateRepository.isValidApkZipHeader(cachedApk))
            assertNotNull(repo.getExistingDownloadedApk(release))
        } finally {
            cachedApk.delete()
        }
    }

    @Test
    fun `parseReleaseJson prefers device ABI apk and falls back to universal`() {
        val json = JSONObject().apply {
            put("tag_name", "v2.0.0")
            put("name", "Inkwell 2.0.0")
            put("body", "Split ABI release")
            put("html_url", "https://github.com/vexar0/Inkwell-/releases/tag/v2.0.0")
            put(
                "assets",
                JSONArray()
                    .put(
                        JSONObject().apply {
                            put("name", "Inkwell-v2.0.0-universal.apk")
                            put("size", 24_000_000L)
                            put(
                                "browser_download_url",
                                "https://github.com/vexar0/Inkwell-/releases/download/v2.0.0/Inkwell-v2.0.0-universal.apk"
                            )
                        }
                    )
                    .put(
                        JSONObject().apply {
                            put("name", "Inkwell-v2.0.0-arm64-v8a.apk")
                            put("size", 18_000_000L)
                            put(
                                "browser_download_url",
                                "https://github.com/vexar0/Inkwell-/releases/download/v2.0.0/Inkwell-v2.0.0-arm64-v8a.apk"
                            )
                        }
                    )
            )
        }

        val arm64Info = GitHubUpdateRepository.parseReleaseJson(json, preferredAbis = listOf("arm64-v8a"))!!
        assertEquals("Inkwell-v2.0.0-arm64-v8a.apk", arm64Info.apkAssetName)

        val x86Info = GitHubUpdateRepository.parseReleaseJson(json, preferredAbis = listOf("x86_64"))!!
        assertEquals("Inkwell-v2.0.0-universal.apk", x86Info.apkAssetName)
    }
}
