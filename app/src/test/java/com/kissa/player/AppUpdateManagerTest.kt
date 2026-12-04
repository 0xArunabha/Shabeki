package com.kissa.player

import com.kissa.player.data.source.AppUpdateCheckOutcome
import com.kissa.player.data.source.AppUpdateManager
import com.kissa.player.data.source.AppUpdateRelease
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
}
