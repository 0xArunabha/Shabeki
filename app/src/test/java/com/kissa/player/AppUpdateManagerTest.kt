package com.kissa.player

import com.kissa.player.data.source.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
