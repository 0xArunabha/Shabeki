package com.shabeki.player

import com.shabeki.player.data.source.AppUpdateCheckOutcome
import com.shabeki.player.data.source.AppUpdateManager
import com.shabeki.player.data.source.AppUpdatePhase
import com.shabeki.player.data.source.AppUpdateRelease
import com.shabeki.player.data.source.NonRetryableUpdateDownloadException
import com.shabeki.player.ui.ShabekiSettingsCoordinator
import com.shabeki.player.ui.ShabekiSettingsCoordinator.RetryUpdateAction
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class AppUpdateManagerTest {

    @Test
    fun versionComparisonHandlesMultiDigitAndPreReleaseTags() {
        assertTrue(AppUpdateManager.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.10.0", "1.2.0"))
        assertTrue(AppUpdateManager.isNewerVersion("shabeki-v1.1.1", "1.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.2.0", "1.2.0-rc1"))

        assertFalse(AppUpdateManager.isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.9", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.2.0-rc1", "1.2.0"))
    }

    @Test
    fun parseLatestReleasePrefersSignedReleaseApkOverDebugApk() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "name": "Winter Pressing",
              "draft": false,
              "prerelease": false,
              "body": "### What's New\n- Smoother page turns\n- **Faster** library scan\n- Read more in [Notes](https://example.com)",
              "assets": [
                {
                  "name": "shabeki-v1.2.0-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/0xArunabha/Shabeki/releases/download/v1.2.0/shabeki-v1.2.0-debug.apk"
                },
                {
                  "name": "shabeki-v1.2.0-release.apk",
                  "size": 14680064,
                  "browser_download_url": "https://github.com/0xArunabha/Shabeki/releases/download/v1.2.0/shabeki-v1.2.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateManager.parseLatestReleaseJson(json, currentVersion = "1.1.0")
        assertNotNull(release)
        release!!
        assertEquals("1.2.0", release.versionName)
        assertEquals("Winter Pressing", release.title)
        assertEquals("shabeki-v1.2.0-release.apk", release.assetName)
        assertEquals(14680064L, release.sizeBytes)
        assertTrue(release.notes.contains("• Smoother page turns"))
        assertTrue(release.notes.contains("• Faster library scan"))
        assertTrue(release.notes.contains("• Read more in Notes"))
        assertFalse(release.notes.contains("###"))
        assertFalse(release.notes.contains("**"))
    }

    @Test
    fun parseLatestReleaseIgnoresDraftsSameVersionAndMissingApk() {
        val draftJson = """
            {
              "tag_name": "v2.0.0",
              "draft": true,
              "prerelease": false,
              "assets": [
                {
                  "name": "shabeki-v2.0.0-release.apk",
                  "size": 1000,
                  "browser_download_url": "https://example.com/app.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateManager.parseLatestReleaseJson(draftJson, currentVersion = "1.1.0"))

        val sameVersionJson = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "shabeki-v1.1.0-release.apk",
                  "size": 1000,
                  "browser_download_url": "https://example.com/app.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateManager.parseLatestReleaseJson(sameVersionJson, currentVersion = "1.1.0"))

        val noApkJson = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "source.zip",
                  "size": 1000,
                  "browser_download_url": "https://example.com/source.zip"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateManager.parseLatestReleaseJson(noApkJson, currentVersion = "1.1.0"))
    }

    @Test
    fun parseReleasesArraySkipsDraftsAndFindsValidRelease() {
        val arrayJson = """
            [
              {
                "tag_name": "v1.3.0-rc1",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "shabeki-v1.3.0-rc1-release.apk",
                    "size": 1000,
                    "browser_download_url": "https://example.com/rc.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.2.1",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "shabeki-v1.2.1-release.apk",
                    "size": 2048,
                    "browser_download_url": "https://example.com/121.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val release = AppUpdateManager.parseReleasesArrayJson(arrayJson, currentVersion = "1.2.0")
        assertNotNull(release)
        assertEquals("1.2.1", release!!.versionName)
    }

    @Test
    fun emptyRepo404OnLatestReturnsUpToDateWhenReleasesEndpointIsReachable() = runBlocking {
        var sawNoCacheHeader = false
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/releases/latest") { exchange ->
            val cc = exchange.requestHeaders.getFirst("Cache-Control").orEmpty()
            if (cc.contains("no-cache", ignoreCase = true)) sawNoCacheHeader = true
            val body = """{"message":"Not Found"}""".toByteArray()
            exchange.sendResponseHeaders(404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/releases") { exchange ->
            val body = "[]".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val outcome = AppUpdateManager.checkReleaseEndpoints(
                httpClient = OkHttpClient(),
                currentVersion = "1.2.0",
                latestReleaseUrl = "$baseUrl/releases/latest",
                releasesListUrl = "$baseUrl/releases"
            )
            assertEquals(AppUpdateCheckOutcome.UpToDate, outcome)
            assertTrue(sawNoCacheHeader)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun unreachableOrRateLimitedRepoReturnsFailedOutcome() = runBlocking {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/releases/latest") { exchange ->
            val body = """{"message":"Not Found"}""".toByteArray()
            exchange.sendResponseHeaders(404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/releases") { exchange ->
            val body = """{"message":"Not Found"}""".toByteArray()
            exchange.sendResponseHeaders(404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/rate-limited") { exchange ->
            val body = """{"message":"API rate limit exceeded"}""".toByteArray()
            exchange.sendResponseHeaders(403, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val missingRepoOutcome = AppUpdateManager.checkReleaseEndpoints(
                httpClient = OkHttpClient(),
                currentVersion = "1.2.0",
                latestReleaseUrl = "$baseUrl/releases/latest",
                releasesListUrl = "$baseUrl/releases"
            )
            assertTrue(missingRepoOutcome is AppUpdateCheckOutcome.Failed)

            val rateLimitedOutcome = AppUpdateManager.checkReleaseEndpoints(
                httpClient = OkHttpClient(),
                currentVersion = "1.2.0",
                latestReleaseUrl = "$baseUrl/rate-limited",
                releasesListUrl = "$baseUrl/releases"
            )
            assertTrue(rateLimitedOutcome is AppUpdateCheckOutcome.Failed)
            assertTrue((rateLimitedOutcome as AppUpdateCheckOutcome.Failed).message.contains("rate limit", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadApkToDirValidatesZipHeaderAndCachesValidPackage() = runBlocking {
        val tempDir = Files.createTempDirectory("shabeki_update_test").toFile()
        val hits = AtomicInteger(0)
        val validApkBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        val htmlErrorBytes = "<html><body>Not an APK</body></html>".toByteArray()

        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/good.apk") { exchange ->
            hits.incrementAndGet()
            exchange.sendResponseHeaders(200, validApkBytes.size.toLong())
            exchange.responseBody.use { it.write(validApkBytes) }
        }
        server.createContext("/bad.apk") { exchange ->
            exchange.sendResponseHeaders(200, htmlErrorBytes.size.toLong())
            exchange.responseBody.use { it.write(htmlErrorBytes) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val goodRelease = AppUpdateRelease(
                versionName = "1.2.1",
                title = "Shabeki 1.2.1",
                notes = "Notes",
                downloadUrl = "$baseUrl/good.apk",
                assetName = "shabeki-v1.2.1-release.apk",
                sizeBytes = validApkBytes.size.toLong()
            )
            val first = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = goodRelease,
                userAgentVersion = "1.2.0"
            ) { _, _ -> }
            assertTrue(first.isSuccess)
            val downloadedFile = first.getOrThrow()
            assertTrue(downloadedFile.exists())
            assertEquals(1, hits.get())

            val second = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = goodRelease,
                userAgentVersion = "1.2.0"
            ) { _, _ -> }
            assertTrue(second.isSuccess)
            assertEquals(1, hits.get())

            val badRelease = goodRelease.copy(
                versionName = "1.2.2",
                downloadUrl = "$baseUrl/bad.apk",
                sizeBytes = htmlErrorBytes.size.toLong()
            )
            val invalid = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = badRelease,
                userAgentVersion = "1.2.0"
            ) { _, _ -> }
            assertTrue(invalid.isFailure)
            assertFalse(java.io.File(tempDir, "shabeki-1.2.2.apk").exists())
            assertFalse(java.io.File(tempDir, "shabeki-1.2.2.apk.part").exists())
        } finally {
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun updateNotesStripGithubBoilerplateAndSnoozeExpiresAfter24Hours() {
        val raw = """
            ## What's Changed
            * Diagonal corner page curl by @0xArunabha in https://github.com/0xArunabha/Shabeki/pull/12
            * Refined rough paper cards
            **Full Changelog**: https://github.com/0xArunabha/Shabeki/compare/v1.2.1...v1.2.2
        """.trimIndent()
        val formatted = AppUpdateManager.formatReleaseNotes(raw)
        assertFalse(formatted.contains("What's Changed"))
        assertFalse(formatted.contains("Full Changelog"))
        assertFalse(formatted.contains("https://github.com"))
        assertTrue(formatted.contains("• Diagonal corner page curl"))
        assertTrue(formatted.contains("• Refined rough paper cards"))

        val t0 = 1_750_000_000_000L
        assertFalse(
            ShabekiSettingsCoordinator.shouldAutoPromptRelease(
                userInitiated = false,
                candidateVersion = "1.2.2",
                dismissedVersion = "",
                snoozedAtMs = 0L,
                nowMs = t0,
                isBusyInDeckOrReader = true
            )
        )
        assertTrue(
            ShabekiSettingsCoordinator.shouldAutoPromptRelease(
                userInitiated = false,
                candidateVersion = "1.2.2",
                dismissedVersion = "",
                snoozedAtMs = 0L,
                nowMs = t0,
                isBusyInDeckOrReader = false
            )
        )
        // Snoozed < 24h stays quiet
        assertFalse(
            ShabekiSettingsCoordinator.shouldAutoPromptRelease(
                userInitiated = false,
                candidateVersion = "1.2.2",
                dismissedVersion = "1.2.2",
                snoozedAtMs = t0,
                nowMs = t0 + 3_600_000L,
                isBusyInDeckOrReader = false
            )
        )
        // After 24h snooze expires and auto-prompts again
        assertTrue(
            ShabekiSettingsCoordinator.shouldAutoPromptRelease(
                userInitiated = false,
                candidateVersion = "1.2.2",
                dismissedVersion = "1.2.2",
                snoozedAtMs = t0,
                nowMs = t0 + ShabekiSettingsCoordinator.AUTO_UPDATE_SNOOZE_MS + 1_000L,
                isBusyInDeckOrReader = false
            )
        )
    }

    @Test
    fun downloadApkRetriesWithRangeResumeAndSurfacesNonRetryableFailuresCleanly() = runBlocking {
        val tempDir = Files.createTempDirectory("shabeki_update_retry_test").toFile()
        val fullApk = ByteArray(1024) { idx -> (idx and 0xFF).toByte() }.apply {
            this[0] = 0x50
            this[1] = 0x4B
            this[2] = 0x03
            this[3] = 0x04
        }
        val hits = AtomicInteger(0)
        val notFoundHits = AtomicInteger(0)
        var sawRangeHeader: String? = null

        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/flaky.apk") { exchange ->
            val callIndex = hits.incrementAndGet()
            when (callIndex) {
                1 -> {
                    exchange.sendResponseHeaders(503, 0L)
                    exchange.responseBody.close()
                }
                2 -> {
                    // Send a truncated 256-byte prefix while release metadata expects 1024 bytes,
                    // verifying both short-read detection and Range: bytes=256- resume on retry.
                    exchange.sendResponseHeaders(200, 256L)
                    exchange.responseBody.use { out ->
                        out.write(fullApk, 0, 256)
                    }
                }
                else -> {
                    sawRangeHeader = exchange.requestHeaders.getFirst("Range")
                    val offset = sawRangeHeader
                        ?.removePrefix("bytes=")
                        ?.substringBefore('-')
                        ?.toIntOrNull()
                        ?: 0
                    val slice = fullApk.copyOfRange(offset, fullApk.size)
                    exchange.responseHeaders.add(
                        "Content-Range",
                        "bytes $offset-${fullApk.size - 1}/${fullApk.size}"
                    )
                    exchange.sendResponseHeaders(206, slice.size.toLong())
                    exchange.responseBody.use { out -> out.write(slice) }
                }
            }
        }
        server.createContext("/missing.apk") { exchange ->
            notFoundHits.incrementAndGet()
            exchange.sendResponseHeaders(404, 0L)
            exchange.responseBody.close()
        }
        server.createContext("/portal.apk") { exchange ->
            val html = "<html><title>Wi-Fi Sign-in</title></html>".toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { out -> out.write(html) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val release = AppUpdateRelease(
                versionName = "1.2.3",
                title = "Shabeki 1.2.3",
                notes = "Notes",
                downloadUrl = "$baseUrl/flaky.apk",
                assetName = "shabeki-v1.2.3-release.apk",
                sizeBytes = fullApk.size.toLong(),
                htmlUrl = "https://github.com/0xArunabha/Shabeki/releases/tag/v1.2.3"
            )
            val resumed = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = release,
                userAgentVersion = "1.2.2"
            ) { _, _ -> }
            assertTrue(resumed.isSuccess)
            assertEquals(3, hits.get())
            assertEquals("bytes=256-", sawRangeHeader)
            val file = resumed.getOrThrow()
            assertEquals(fullApk.size.toLong(), file.length())
            assertTrue(fullApk.contentEquals(file.readBytes()))

            val missingRes = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = release.copy(versionName = "1.2.4", downloadUrl = "$baseUrl/missing.apk"),
                userAgentVersion = "1.2.2"
            ) { _, _ -> }
            assertTrue(missingRes.isFailure)
            assertEquals(1, notFoundHits.get())
            val missingErr = missingRes.exceptionOrNull()
            assertTrue(missingErr is NonRetryableUpdateDownloadException && missingErr.isMissingReleaseAsset)
            assertTrue(missingErr?.message.orEmpty().contains("404"))

            val portalRes = AppUpdateManager.downloadApkToDir(
                httpClient = OkHttpClient(),
                updatesDir = tempDir,
                release = release.copy(versionName = "1.2.5", downloadUrl = "$baseUrl/portal.apk", sizeBytes = 0L),
                userAgentVersion = "1.2.2"
            ) { _, _ -> }
            assertTrue(portalRes.isFailure)
            assertTrue(portalRes.exceptionOrNull()?.message.orEmpty().contains("web page", ignoreCase = true))
        } finally {
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun retryAndReopenRecoveryDoNotTrapUsersInErrorPhase() {
        assertEquals(
            RetryUpdateAction.INSTALL_CACHED,
            ShabekiSettingsCoordinator.decideRetryAction(
                hasValidCachedApk = true,
                hasRelease = true,
                releaseAssetMissing = true
            )
        )
        assertEquals(
            RetryUpdateAction.RECHECK_UPDATES,
            ShabekiSettingsCoordinator.decideRetryAction(
                hasValidCachedApk = false,
                hasRelease = true,
                releaseAssetMissing = true
            )
        )
        assertEquals(
            RetryUpdateAction.REDOWNLOAD_RELEASE,
            ShabekiSettingsCoordinator.decideRetryAction(
                hasValidCachedApk = false,
                hasRelease = true,
                releaseAssetMissing = false
            )
        )
        assertEquals(
            AppUpdatePhase.READY_TO_INSTALL,
            ShabekiSettingsCoordinator.phaseOnReopenSheet(
                currentPhase = AppUpdatePhase.ERROR,
                hasValidCachedApk = true,
                hasRelease = true,
                canInstall = true
            )
        )
        assertEquals(
            AppUpdatePhase.PERMISSION_REQUIRED,
            ShabekiSettingsCoordinator.phaseOnReopenSheet(
                currentPhase = AppUpdatePhase.ERROR,
                hasValidCachedApk = true,
                hasRelease = true,
                canInstall = false
            )
        )
        assertEquals(
            AppUpdatePhase.AVAILABLE,
            ShabekiSettingsCoordinator.phaseOnReopenSheet(
                currentPhase = AppUpdatePhase.ERROR,
                hasValidCachedApk = false,
                hasRelease = true,
                canInstall = true
            )
        )
    }

    @Test
    fun autoCheckRunsOncePerColdStartAndThrottlesOnlyWithinSession() {
        val t0 = 1_750_000_000_000L
        // Fresh cold start must always check GitHub even if previous session checked seconds earlier.
        assertFalse(
            ShabekiSettingsCoordinator.shouldSkipAutoCheck(
                forceImmediate = false,
                hasCompletedCheckThisSession = false,
                lastCheckMs = t0 - 30_000L,
                nowMs = t0
            )
        )
        // Once this session completed a check, hot ON_RESUME waits out the 4h interval.
        assertTrue(
            ShabekiSettingsCoordinator.shouldSkipAutoCheck(
                forceImmediate = false,
                hasCompletedCheckThisSession = true,
                lastCheckMs = t0 - 30_000L,
                nowMs = t0
            )
        )
        // After 4h inside a long-lived session, ON_RESUME checks again.
        assertFalse(
            ShabekiSettingsCoordinator.shouldSkipAutoCheck(
                forceImmediate = false,
                hasCompletedCheckThisSession = true,
                lastCheckMs = t0 - ShabekiSettingsCoordinator.AUTO_UPDATE_CHECK_INTERVAL_MS - 1_000L,
                nowMs = t0
            )
        )
        // Explicit forceImmediate always bypasses throttling.
        assertFalse(
            ShabekiSettingsCoordinator.shouldSkipAutoCheck(
                forceImmediate = true,
                hasCompletedCheckThisSession = true,
                lastCheckMs = t0 - 1_000L,
                nowMs = t0
            )
        )
    }
}
