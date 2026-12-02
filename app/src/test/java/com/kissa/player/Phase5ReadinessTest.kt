package com.kissa.player

import com.kissa.player.data.ShabekiBackupCodec
import com.kissa.player.data.ShabekiBackupPayload
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.NavidromeConfig
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.CacheCategory
import com.kissa.player.data.source.CacheEntryRecord
import com.kissa.player.data.source.CrashReporter
import com.kissa.player.data.source.CredentialVault
import com.kissa.player.data.source.DownloadNetworkPolicy
import com.kissa.player.data.source.NavidromeProvider
import com.kissa.player.data.source.PlaylistShareCodec
import com.kissa.player.data.source.SecretCredentials
import com.kissa.player.data.source.UnifiedCacheManager
import com.kissa.player.ui.KissaUiState
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress

class Phase5ReadinessTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun crashReporterFormatsSavesAndSummarizesLocally() {
        val boom = IllegalStateException("Audio sink underrun in decode")
        val text = CrashReporter.formatCrashReport(
            threadName = "main",
            throwable = boom,
            versionName = "1.0.0",
            versionCode = 1,
            sdkInt = 34,
            deviceLabel = "Pixel 8",
            timestampMs = 1_730_000_000_000L
        )
        assertTrue(text.contains("Shabeki Crash Report"))
        assertTrue(text.contains("App: 1.0.0 (1)"))
        assertTrue(text.contains("IllegalStateException: Audio sink underrun in decode"))

        val file = File(tempFolder.root, "crash_reports/last_crash_report.txt")
        assertNull(CrashReporter.readSummary(file))

        CrashReporter.saveCrashReportToFile(file, text)
        val summary = CrashReporter.readSummary(file)
        assertNotNull(summary)
        assertTrue(summary!!.previewLine.contains("Audio sink underrun"))
        assertEquals(file.length(), summary.sizeBytes)
        assertTrue(summary.fullText.contains("main"))
    }

    @Test
    fun wifiOnlyPolicyDefaultsOnAndBlocksMeteredDownloads() {
        // Wi-Fi-only switch starts ON by default
        assertTrue(KissaUiState().wifiOnlyDownloads)

        val offlineBlocked = DownloadNetworkPolicy.evaluate(
            wifiOnly = true,
            isConnected = false,
            isUnmetered = false
        )
        assertFalse(offlineBlocked.allowed)
        assertNotNull(offlineBlocked.blockReason)

        val cellularBlocked = DownloadNetworkPolicy.evaluate(
            wifiOnly = true,
            isConnected = true,
            isUnmetered = false
        )
        assertFalse(cellularBlocked.allowed)
        assertEquals(DownloadNetworkPolicy.WIFI_ONLY_BLOCK_MESSAGE, cellularBlocked.blockReason)

        val wifiAllowed = DownloadNetworkPolicy.evaluate(
            wifiOnly = true,
            isConnected = true,
            isUnmetered = true
        )
        assertTrue(wifiAllowed.allowed)
        assertNull(wifiAllowed.blockReason)

        val cellularOptedIn = DownloadNetworkPolicy.evaluate(
            wifiOnly = false,
            isConnected = true,
            isUnmetered = false
        )
        assertTrue(cellularOptedIn.allowed)
    }

    @Test
    fun unifiedCacheEvictsOldestFilesFirstAcrossStreamsTracksAndBooks() {
        val entries = listOf(
            CacheEntryRecord("stream_old", CacheCategory.STREAM, sizeBytes = 40L, lastUsedMs = 100L),
            CacheEntryRecord("track_mid", CacheCategory.TRACK, sizeBytes = 50L, lastUsedMs = 200L),
            CacheEntryRecord("book_oldest_protected", CacheCategory.BOOK, sizeBytes = 60L, lastUsedMs = 50L),
            CacheEntryRecord("track_newest", CacheCategory.TRACK, sizeBytes = 50L, lastUsedMs = 400L),
            CacheEntryRecord("book_old", CacheCategory.BOOK, sizeBytes = 40L, lastUsedMs = 150L)
        )
        // Total = 240 bytes, cap = 110 bytes, book_oldest_protected = 60 bytes is protected.
        // Eviction order should be: stream_old (100ms, 40B) -> book_old (150ms, 40B) -> track_mid (200ms, 50B), leaving track_newest (50B) + protected (60B) = 110B.
        val plan = UnifiedCacheManager.planOldestFirstEviction(
            entries = entries,
            maxTotalBytes = 110L,
            protectedKeys = setOf("book_oldest_protected")
        )
        assertEquals(listOf("stream_old", "book_old", "track_mid"), plan.evictEntries.map { it.key })
        assertEquals(130L, plan.freedBytes)
        assertEquals(110L, plan.totalAfterBytes)
    }

    @Test
    fun collectBookCacheRecordsGroupsEpubAndImagesByBookId() {
        val booksDir = tempFolder.newFolder("sabeki_books_cache")
        val book1 = File(booksDir, "gut_123.epub").apply {
            writeBytes(ByteArray(2048))
            setLastModified(10_000L)
        }
        val book1Imgs = File(booksDir, "gut_123_imgs").apply { mkdirs() }
        File(book1Imgs, "cover.jpg").apply {
            writeBytes(ByteArray(1024))
            setLastModified(15_000L)
        }
        val audioDir = File(booksDir, "lv_99").apply { mkdirs() }
        File(audioDir, "ch_000.mp3").apply {
            writeBytes(ByteArray(4096))
            setLastModified(25_000L)
        }

        val records = UnifiedCacheManager.collectBookCacheRecords(booksDir)
        assertEquals(2, records.size)
        val epubRec = records.first { it.key == "gut_123" }
        assertEquals(3072L, epubRec.sizeBytes)
        assertEquals(15_000L, epubRec.lastUsedMs)
        val audioRec = records.first { it.key == "lv_99" }
        assertEquals(4096L, audioRec.sizeBytes)
        assertEquals(25_000L, audioRec.lastUsedMs)
        assertTrue(book1.exists())
    }

    @Test
    fun playlistShareCodecSharesTrackSourcesOnlyNeverPrivatePathsOrAudioFiles() {
        val ytmTrack = Track(
            id = "ytm_abc123",
            title = "আগুনের পরশমণি",
            artist = "Debabrata Biswas",
            album = "Tagore Classics",
            catalogNumber = "YTM-1",
            sideCode = "A1",
            durationMs = 215_000L,
            sourceType = SourceType.YTM,
            mediaUri = "https://music.youtube.com/watch?v=abc123",
            ytmVideoId = "abc123",
            localFilePath = "/data/user/0/com.sabeki.player/files/sabeki_ytm_cache/abc123.m4a"
        )
        val privateLocalTrack = Track(
            id = "loc_99",
            title = "Blue in Green",
            artist = "Bill Evans",
            album = "Kind of Blue",
            catalogNumber = "LOC-9",
            sideCode = "A2",
            durationMs = 327_000L,
            sourceType = SourceType.LOCAL,
            mediaUri = "content://media/external/audio/media/99123",
            localFilePath = "/storage/emulated/0/Music/Jazz/BlueInGreen.flac"
        )
        val playlist = KissaPlaylist(
            id = "pl_1",
            name = "Late Rain Session",
            note = "Bengal & Jazz",
            tracks = listOf(ytmTrack, privateLocalTrack)
        )

        val exportedJson = PlaylistShareCodec.encodePlaylist(playlist, nowMs = 5_000L)
        assertFalse(exportedJson.contains("/storage/emulated/0"))
        assertFalse(exportedJson.contains("content://media/"))
        assertFalse(exportedJson.contains("sabeki_ytm_cache"))
        assertTrue(exportedJson.contains("abc123"))

        // Friend device has "Blue in Green" by "Bill Evans" locally under a different URI
        val friendLocalMatch = privateLocalTrack.copy(
            id = "friend_loc_7",
            mediaUri = "content://media/external/audio/media/7",
            localFilePath = "/storage/emulated/0/Downloads/BlueInGreen.flac"
        )
        val decoded = PlaylistShareCodec.decodePlaylist(
            rawJson = exportedJson,
            localLibrary = listOf(friendLocalMatch),
            newPlaylistId = "pl_imported_1"
        ).getOrThrow()

        assertEquals("Late Rain Session", decoded.playlist.name)
        assertEquals(2, decoded.playlist.tracks.size)
        assertEquals("https://music.youtube.com/watch?v=abc123", decoded.playlist.tracks[0].mediaUri)
        assertEquals("friend_loc_7", decoded.playlist.tracks[1].id)
        assertEquals(1, decoded.resolvedLocalMatches)
        assertEquals(0, decoded.metadataOnlyLocalTracks)

        // Importing on a phone without that local file keeps metadata safely
        val noMatchDecoded = PlaylistShareCodec.decodePlaylist(
            rawJson = exportedJson,
            localLibrary = emptyList()
        ).getOrThrow()
        assertEquals(0, noMatchDecoded.resolvedLocalMatches)
        assertEquals(1, noMatchDecoded.metadataOnlyLocalTracks)
        assertEquals("", noMatchDecoded.playlist.tracks[1].mediaUri)

        // Reject wrong schema cleanly
        val invalid = PlaylistShareCodec.decodePlaylist("""{"schema":"other-app","tracks":[]}""")
        assertTrue(invalid.isFailure)
    }

    @Test
    fun credentialVaultIsolatesSecretsOutOfBackupAndMigratesCleanly() {
        val noBackupDir = tempFolder.newFolder("no_backup")
        val vault = CredentialVault(noBackupDir)
        assertEquals("", vault.current().navidromePassword)

        vault.saveNavidromePassword("nd-secret-pass")
        vault.saveScrobbleSecrets(
            listenBrainzToken = "lb-tok-123",
            lastFmApiKey = "lfm-key",
            lastFmSecret = "lfm-sec",
            lastFmSessionKey = "lfm-sk"
        )

        // Reloading from disk preserves credentials in noBackupFilesDir
        val reloaded = CredentialVault(noBackupDir)
        assertEquals("nd-secret-pass", reloaded.current().navidromePassword)
        assertEquals("lb-tok-123", reloaded.current().listenBrainzToken)
        assertEquals("lfm-sec", reloaded.current().lastFmSecret)
        assertEquals("lfm-sk", reloaded.current().lastFmSessionKey)

        // Legacy migration must not overwrite newer saved values
        reloaded.migrateLegacyIfMissing(
            SecretCredentials(
                navidromePassword = "stale-password",
                listenBrainzToken = "stale-lb"
            )
        )
        assertEquals("nd-secret-pass", reloaded.current().navidromePassword)
        assertEquals("lb-tok-123", reloaded.current().listenBrainzToken)

        // Manual JSON backup never includes passwords or API tokens
        val jsonBackup = ShabekiBackupCodec.encode(
            ShabekiBackupPayload(
                playlists = emptyList(),
                playlistTracks = emptyList(),
                favorites = emptyList(),
                savedYtmTracks = emptyList(),
                listeningLogs = emptyList()
            )
        )
        assertFalse(jsonBackup.contains("nd-secret-pass"))
        assertFalse(jsonBackup.contains("lb-tok-123"))
        assertFalse(jsonBackup.contains("lfm-sec"))
    }

    @Test
    fun navidromeNormalizesLanHostsAndConnectsOverPlainHttpServer() = runBlocking {
        assertEquals("http://192.168.1.50:4533", NavidromeProvider.normalizeServerBaseUrl("192.168.1.50:4533"))
        assertEquals("http://nas.local:4533", NavidromeProvider.normalizeServerBaseUrl("nas.local:4533"))
        assertEquals("http://localhost:4533", NavidromeProvider.normalizeServerBaseUrl("localhost:4533/"))
        assertEquals("https://music.example.org", NavidromeProvider.normalizeServerBaseUrl("music.example.org"))
        assertEquals("http://music.example.org:4533", NavidromeProvider.normalizeServerBaseUrl("http://music.example.org:4533/"))

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/rest/ping.view") { ex ->
            val body = """{"subsonic-response":{"status":"ok","version":"1.16.1","serverVersion":"0.53.3"}}"""
            val bytes = body.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()

        try {
            val cfg = NavidromeConfig(
                serverUrl = "http://127.0.0.1:${server.address.port}",
                username = "risho",
                password = "secret",
                enabled = true
            )
            val provider = NavidromeProvider(configProvider = { cfg })
            val ping = provider.pingServer(cfg)
            assertTrue(ping.isSuccess)
            assertTrue(ping.getOrThrow().contains("0.53.3"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun navidromeAuthSanitizationStripsCredentialsAcrossPlaylistSharesBackupsAndPublicHttp() {
        val legacyTrack = Track(
            id = "nd_song-77",
            title = "Dolphin Dance",
            artist = "Herbie Hancock",
            album = "Maiden Voyage",
            catalogNumber = "ND-ALB77",
            sideCode = "T01",
            durationMs = 310_000L,
            sourceType = SourceType.NAVIDROME,
            mediaUri = "https://home.example.org:4533/rest/stream.view?u=risho&s=salt99&t=deadbeefhash&v=1.16.1&c=Shabeki&f=json&id=song-77",
            artworkUri = "https://home.example.org:4533/rest/getCoverArt.view?u=risho&s=salt99&t=deadbeefhash&id=cov-77"
        )
        val sharedJson = PlaylistShareCodec.encodePlaylist(
            KissaPlaylist(id = "pl_nd", name = "Vault Mix", tracks = listOf(legacyTrack)),
            nowMs = 1000L
        )
        assertFalse(sharedJson.contains("risho"))
        assertFalse(sharedJson.contains("salt99"))
        assertFalse(sharedJson.contains("deadbeefhash"))
        assertFalse(sharedJson.contains("home.example.org"))

        assertEquals("nd://song/song-77", NavidromeProvider.sanitizeSubsonicMediaUri(legacyTrack.mediaUri))
        assertEquals("nd-art://cov-77", NavidromeProvider.sanitizeSubsonicArtUri(legacyTrack.artworkUri))

        val backupJson = ShabekiBackupCodec.encode(
            ShabekiBackupPayload(
                playlists = listOf(
                    com.kissa.player.data.db.PlaylistEntity("pl_nd", "Vault Mix", "", 1000L, 1000L)
                ),
                playlistTracks = listOf(
                    com.kissa.player.data.db.PlaylistTrackEntity(
                        playlistId = "pl_nd",
                        trackId = legacyTrack.id,
                        title = legacyTrack.title,
                        artist = legacyTrack.artist,
                        album = legacyTrack.album,
                        catalogNumber = legacyTrack.catalogNumber,
                        sideCode = legacyTrack.sideCode,
                        durationMs = legacyTrack.durationMs,
                        sourceType = SourceType.NAVIDROME.name,
                        mediaUri = legacyTrack.mediaUri,
                        artworkUri = legacyTrack.artworkUri,
                        localCoverRes = null,
                        albumId = null,
                        folderName = "",
                        codecLabel = "FLAC",
                        ytmVideoId = null,
                        positionIndex = 0,
                        addedAtMs = 1000L
                    )
                ),
                favorites = emptyList(),
                savedYtmTracks = emptyList(),
                listeningLogs = emptyList()
            ),
            nowMs = 2000L
        )
        assertFalse(backupJson.contains("deadbeefhash"))
        assertFalse(backupJson.contains("home.example.org"))
        assertTrue(backupJson.contains("nd://song/song-77"))
        assertTrue(backupJson.contains("nd-art://cov-77"))

        assertTrue(NavidromeProvider.isSafeAuthBaseUrl("https://music.example.org"))
        assertTrue(NavidromeProvider.isSafeAuthBaseUrl("http://192.168.1.50:4533"))
        assertTrue(NavidromeProvider.isSafeAuthBaseUrl("http://nas.local:4533"))
        assertFalse(NavidromeProvider.isSafeAuthBaseUrl("http://music.example.org:4533"))
    }
}
