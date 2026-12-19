package com.example

import com.example.data.update.ApkInstallerUtils
import com.example.data.update.GitHubUpdateChecker
import com.example.data.update.ParsedReleaseAssets
import com.example.data.update.ReleaseCheckResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdateVerifierTest {

    @Test
    fun updateEndpointsPointToPublicUpdatesRepository() {
        assertEquals("https://github.com/3055ary/My-UPSC-Journey-Updates", GitHubUpdateChecker.REPO_URL)
        assertEquals(
            "https://api.github.com/repos/3055ary/My-UPSC-Journey-Updates/releases/latest",
            GitHubUpdateChecker.GITHUB_API_URL
        )
        assertEquals(
            "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/version.json",
            GitHubUpdateChecker.LATEST_VERSION_JSON_URL
        )
        assertEquals(
            "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/app-release.apk",
            GitHubUpdateChecker.LATEST_APK_URL
        )
    }

    @Test
    fun parseGitHubReleasePayloadSelectsReleaseApkAndVersionJson() {
        val raw = """
            {
              "tag_name": "v1.0.25",
              "name": "My UPSC Journey 1.0.25",
              "body": "Mains AI evaluation + Gujarati microthemes",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-14T08:00:00Z",
              "html_url": "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/tag/v1.0.25",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/download/v1.0.25/app-debug.apk",
                  "size": 50000000
                },
                {
                  "name": "app-release.apk",
                  "browser_download_url": "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/download/v1.0.25/app-release.apk",
                  "size": 45000000
                },
                {
                  "name": "version.json",
                  "browser_download_url": "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/download/v1.0.25/version.json",
                  "size": 312
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubUpdateChecker.parseGitHubReleasePayload(raw).getOrThrow()
        assertFalse(parsed.isDraft)
        assertFalse(parsed.isPrerelease)
        assertEquals("v1.0.25", parsed.tagName)
        assertTrue(parsed.apkUrl!!.endsWith("app-release.apk"))
        assertTrue(parsed.versionJsonUrl!!.endsWith("version.json"))
        assertEquals(45_000_000L, parsed.apkSizeBytes)
        assertNull(GitHubUpdateChecker.validateReleasePreconditions(parsed))
    }

    @Test
    fun validateReleasePreconditionsRejectsDraftPrereleaseAndMissingAssets() {
        val base = ParsedReleaseAssets(
            versionJsonUrl = "https://example.com/version.json",
            apkUrl = "https://example.com/app-release.apk",
            apkSizeBytes = 10_000_000L,
            tagName = "v1.0.25",
            releaseName = "1.0.25",
            releaseNotes = "",
            releaseDate = "14 Dec 2026",
            htmlUrl = "https://example.com",
            isDraft = false,
            isPrerelease = false
        )
        assertTrue(GitHubUpdateChecker.validateReleasePreconditions(base.copy(isDraft = true)) is ReleaseCheckResult.NoReleaseAvailable)
        assertTrue(GitHubUpdateChecker.validateReleasePreconditions(base.copy(isPrerelease = true)) is ReleaseCheckResult.NoReleaseAvailable)
        assertTrue(GitHubUpdateChecker.validateReleasePreconditions(base.copy(versionJsonUrl = null)) is ReleaseCheckResult.Error)
        assertTrue(GitHubUpdateChecker.validateReleasePreconditions(base.copy(apkUrl = null)) is ReleaseCheckResult.Error)
        assertTrue(GitHubUpdateChecker.validateReleasePreconditions(base.copy(apkSizeBytes = 512L)) is ReleaseCheckResult.Error)
    }

    @Test
    fun parseVersionInfoAndEvaluateMetadataFollowNumericVersionCode() {
        assertTrue(GitHubUpdateChecker.parseAndValidateVersionInfo("<html>404</html>").isFailure)
        assertTrue(
            GitHubUpdateChecker.parseAndValidateVersionInfo(
                """{"versionCode": 0, "versionName": "1.0.0", "apkUrl": "https://example.com/app.apk"}"""
            ).isFailure
        )
        assertTrue(
            GitHubUpdateChecker.parseAndValidateVersionInfo(
                """{"versionCode": 25, "versionName": "1.0.25", "apkUrl": "http://insecure.com/app.apk"}"""
            ).isFailure
        )

        val validJson = """
            {
              "versionCode": 25,
              "versionName": "1.0.25",
              "apkUrl": "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/app-release.apk",
              "releaseNotes": "Mains AI & Gujarati microthemes",
              "minimumSupportedVersion": 1
            }
        """.trimIndent()
        val versionInfo = GitHubUpdateChecker.parseAndValidateVersionInfo(validJson).getOrThrow()

        val assets = ParsedReleaseAssets(
            versionJsonUrl = GitHubUpdateChecker.LATEST_VERSION_JSON_URL,
            apkUrl = GitHubUpdateChecker.LATEST_APK_URL,
            apkSizeBytes = 20_000_000L,
            tagName = "release-25",
            releaseName = "My UPSC Journey 1.0.25",
            releaseNotes = "",
            releaseDate = "14 Dec 2026",
            htmlUrl = GitHubUpdateChecker.REPO_URL,
            isDraft = false,
            isPrerelease = false
        )

        val available = GitHubUpdateChecker.evaluateReleaseMetadata(
            assets = assets,
            versionInfo = versionInfo,
            installedCode = 24,
            installedName = "1.0.24",
            currentTimeStr = "14 Dec 2026"
        )
        assertTrue(available is ReleaseCheckResult.UpdateAvailable)
        assertEquals(25, (available as ReleaseCheckResult.UpdateAvailable).latestVersionCode)

        val upToDate = GitHubUpdateChecker.evaluateReleaseMetadata(
            assets = assets,
            versionInfo = versionInfo,
            installedCode = 25,
            installedName = "1.0.25",
            currentTimeStr = "14 Dec 2026"
        )
        assertTrue(upToDate is ReleaseCheckResult.AlreadyUpToDate)
    }

    @Test
    fun apkMagicHeaderAndVerifyDownloadedApkRejectHtmlAndCorruptFiles() {
        val context = RuntimeEnvironment.getApplication()
        val badHtml = File.createTempFile("bad_apk", ".apk", context.cacheDir)
        val zipHeaderOnly = File.createTempFile("valid_magic", ".apk", context.cacheDir)
        try {
            badHtml.writeText("<html><body>Rate Limited</body></html>".repeat(50))
            assertFalse(GitHubUpdateChecker.isValidApkMagicHeader(badHtml))
            assertTrue(ApkInstallerUtils.verifyDownloadedApk(context, badHtml, 25).isFailure)

            zipHeaderOnly.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(2048))
            assertTrue(GitHubUpdateChecker.isValidApkMagicHeader(zipHeaderOnly))
            // Invalid package archive fails package verification safely
            assertTrue(ApkInstallerUtils.verifyDownloadedApk(context, zipHeaderOnly, 25).isFailure)
        } finally {
            badHtml.delete()
            zipHeaderOnly.delete()
        }
    }

    @Test
    fun cleanupStaleCachedApksDeletesTempAndCorruptFilesSafely() {
        val context = RuntimeEnvironment.getApplication()
        val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val tmpFile = File(updateDir, "app-release.apk.tmp").apply { writeText("partial") }
        val corruptApk = File(updateDir, "old.apk").apply { writeText("not an apk") }
        try {
            val removed = ApkInstallerUtils.cleanupStaleCachedApks(context)
            val remaining = updateDir.listFiles()?.map { it.name }.orEmpty()
            assertTrue(
                "removed=$removed, tmpExists=${tmpFile.exists()}, corruptExists=${corruptApk.exists()}, remaining=$remaining",
                removed >= 2
            )
            assertFalse(tmpFile.exists())
            assertFalse(corruptApk.exists())
        } finally {
            tmpFile.delete()
            corruptApk.delete()
        }
    }
}
