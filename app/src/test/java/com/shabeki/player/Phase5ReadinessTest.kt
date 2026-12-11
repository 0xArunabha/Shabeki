package com.shabeki.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.shabeki.player.ui.theme.withAlbumInk
import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.CacheCategory
import com.shabeki.player.data.source.CacheEntryRecord
import com.shabeki.player.data.source.CrashReporter
import com.shabeki.player.data.source.CredentialVault
import com.shabeki.player.data.source.DownloadNetworkPolicy
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.PlaylistShareCodec
import com.shabeki.player.data.source.SecretCredentials
import com.shabeki.player.data.source.UnifiedCacheManager
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.source.CredentialCipher
import com.shabeki.player.data.source.EpubTextParser
import com.shabeki.player.data.source.LibriVoxProvider
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.ui.ShabekiMusicCoordinator
import com.shabeki.player.ui.ShabekiUiState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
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
        assertTrue(ShabekiUiState().wifiOnlyDownloads)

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
        val playlist = ShabekiPlaylist(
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
            ShabekiPlaylist(id = "pl_nd", name = "Vault Mix", tracks = listOf(legacyTrack)),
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
                    com.shabeki.player.data.db.PlaylistEntity("pl_nd", "Vault Mix", "", 1000L, 1000L)
                ),
                playlistTracks = listOf(
                    com.shabeki.player.data.db.PlaylistTrackEntity(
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

    @Test
    fun credentialVaultEncryptsAtRestAndMigratesLegacyPlaintext() {
        val keyBytes = ByteArray(32) { (it + 11).toByte() }
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val testCipher = object : CredentialCipher {
            private val rng = SecureRandom()
            override fun encrypt(plainText: String): ByteArray {
                val iv = ByteArray(12).also { rng.nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                return ByteArray(1 + iv.size + encrypted.size).apply {
                    this[0] = iv.size.toByte()
                    System.arraycopy(iv, 0, this, 1, iv.size)
                    System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
                }
            }

            override fun decrypt(cipherBytes: ByteArray): String {
                val ivLen = cipherBytes[0].toInt() and 0xFF
                val iv = cipherBytes.copyOfRange(1, 1 + ivLen)
                val payload = cipherBytes.copyOfRange(1 + ivLen, cipherBytes.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                return String(cipher.doFinal(payload), Charsets.UTF_8)
            }
        }

        val dir = tempFolder.newFolder("encrypted_creds")
        val legacyFile = File(dir, CredentialVault.FILE_NAME)
        legacyFile.writeText(
            """{"navidromePassword":"legacy-nd-pw","listenBrainzToken":"legacy-lb-tok"}""",
            Charsets.UTF_8
        )

        // Opening with AES cipher decodes legacy JSON AND upgrades the file on disk to ciphertext
        val vault = CredentialVault(dir, cipher = testCipher)
        assertEquals("legacy-nd-pw", vault.current().navidromePassword)
        assertEquals("legacy-lb-tok", vault.current().listenBrainzToken)

        val upgradedDisk = legacyFile.readText(Charsets.UTF_8)
        assertTrue(upgradedDisk.startsWith("SHBK_ENC_V1:"))
        assertFalse(upgradedDisk.contains("legacy-nd-pw"))
        assertFalse(upgradedDisk.contains("legacy-lb-tok"))

        // Reloading decrypts identically
        val reloaded = CredentialVault(dir, cipher = testCipher)
        assertEquals("legacy-nd-pw", reloaded.current().navidromePassword)
        assertEquals("legacy-lb-tok", reloaded.current().listenBrainzToken)
    }

    @Test
    fun xmlParsersRejectDoctypeAndExternalEntities() {
        val maliciousOpds = """
            <?xml version="1.0"?>
            <!DOCTYPE feed [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>&secret;</title>
            </feed>
        """.trimIndent()
        assertNull(OpdsBooksProvider.parseFeedResponse(maliciousOpds, "https://example.org/opds", "Test"))

        val maliciousRss = """
            <?xml version="1.0"?>
            <!DOCTYPE rss [<!ENTITY pwn SYSTEM "file:///etc/passwd">]>
            <rss version="2.0"><channel><item><title>&pwn;</title><enclosure url="https://example.org/a.mp3" /></item></channel></rss>
        """.trimIndent()
        var librivoxThrew = false
        try {
            LibriVoxProvider.parseRssFeedXml(
                maliciousRss,
                com.shabeki.player.data.model.BookItem(
                    id = "lv_1",
                    title = "Book",
                    author = "Author",
                    mediaType = com.shabeki.player.data.model.BookMediaType.AUDIOBOOK
                )
            )
        } catch (_: Exception) {
            librivoxThrew = true
        }
        assertTrue(librivoxThrew)

        // EPUB with DTD/ENTITY inside OPF must not expand external entities
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write("""<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("content.opf"))
            zos.write("""<?xml version="1.0"?><!DOCTYPE package [<!ENTITY ext "INJECTED">]><package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Safe Title</dc:title></metadata><manifest><item id="c1" href="ch1.html" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/></spine></package>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("ch1.html"))
            zos.write("<html><body><p>Hello world reader text.</p></body></html>".toByteArray())
            zos.closeEntry()
        }
        val parsedEpub = EpubTextParser.parseEpub(ByteArrayInputStream(baos.toByteArray()), "Fallback")
        assertTrue(parsedEpub.chapters.isNotEmpty())
        assertFalse(parsedEpub.chapters.first().bodyParagraphs.joinToString().contains("INJECTED"))
        assertFalse((parsedEpub.title ?: "").contains("INJECTED"))
    }

    @Test
    fun roomExportedSchemaMatchesVersion6Tables() {
        val candidates = listOf(
            File("schemas/com.shabeki.player.data.db.ShabekiDatabase/6.json"),
            File("app/schemas/com.shabeki.player.data.db.ShabekiDatabase/6.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected Room exported schema 6.json", schemaFile)
        val root = org.json.JSONObject(schemaFile!!.readText(Charsets.UTF_8))
        val db = root.getJSONObject("database")
        assertEquals(6, db.getInt("version"))
        val entities = db.getJSONArray("entities")
        val tableNames = (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }.toSet()
        assertTrue(tableNames.containsAll(listOf(
            "listening_log", "playlists", "playlist_tracks", "favorite_tracks",
            "saved_books", "book_progress", "book_bookmarks", "book_highlights", "daily_reading_stats"
        )))
    }

    @Test
    fun discoverShortQueryResetPreservesRadioAndNavidromeLists() {
        val radioTrack = Track(
            id = "rad_1",
            title = "FIP",
            artist = "Radio France",
            album = "Live",
            catalogNumber = "R1",
            sideCode = "LIVE",
            durationMs = 0L,
            sourceType = SourceType.RADIO,
            mediaUri = "https://stream.example.org/fip.flac"
        )
        val ndTrack = radioTrack.copy(id = "nd_1", title = "Maiden Voyage", sourceType = SourceType.NAVIDROME)

        val radioState = ShabekiUiState(
            searchSourceTab = SearchCatalogSource.RADIO,
            ytmResults = listOf(radioTrack),
            radioBrowserResults = listOf(radioTrack),
            navidromeResults = listOf(ndTrack)
        )
        val clearedRadio = ShabekiMusicCoordinator.reduceShortDiscoverQuery(radioState)
        assertTrue(clearedRadio.ytmResults.isEmpty())
        assertEquals(1, clearedRadio.radioBrowserResults.size)
        assertTrue(clearedRadio.navidromeResults.isEmpty())

        val ndState = radioState.copy(searchSourceTab = SearchCatalogSource.NAVIDROME)
        val clearedNd = ShabekiMusicCoordinator.reduceShortDiscoverQuery(ndState)
        assertTrue(clearedNd.radioBrowserResults.isEmpty())
        assertEquals(1, clearedNd.navidromeResults.size)
    }

    @Test
    fun cacheLimitPolicySupportsUnlimitedAndLargerCaps() {
        val policy = com.shabeki.player.data.source.CacheLimitPolicy
        assertEquals(2048, policy.DEFAULT_LIMIT_MB)
        assertEquals(2048, ShabekiUiState().streamCacheLimitMb)
        assertEquals(0, policy.normalizeLimitMb(0))
        assertEquals(0, policy.normalizeLimitMb(-100))
        assertEquals(16384, policy.normalizeLimitMb(16384))
        assertEquals(policy.MAX_CAP_MB, policy.normalizeLimitMb(999_999))
        assertTrue(policy.isUnlimited(0))
        assertFalse(policy.isUnlimited(4096))
        assertEquals(policy.UNLIMITED_SENTINEL_BYTES, policy.toLimitBytes(0))
        assertEquals(2048L * 1024L * 1024L, policy.toLimitBytes(2048))
        assertEquals("Unlimited", policy.formatCapLabel(0))
        assertEquals("8 GB", policy.formatCapLabel(8192))
        assertTrue(policy.PRESETS_MB.contains(policy.UNLIMITED_MB))
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun listeningAndReadingPalettesMeetWcagContrastForTextAndHotBadges() {
        val palettes = listOf(
            "StudioDay" to com.shabeki.player.ui.theme.StudioDayColors,
            "KissaNight" to com.shabeki.player.ui.theme.KissaNightColors,
            "DaylightDostoy" to com.shabeki.player.ui.theme.DaylightDostoyColors,
            "MidnightDostoy" to com.shabeki.player.ui.theme.MidnightDostoyColors
        )
        palettes.forEach { (name, p) ->
            assertTrue("$name primary on surface", contrastRatio(p.primary, p.surface) >= 4.5)
            assertTrue("$name onPrimary on primary", contrastRatio(p.onPrimary, p.primary) >= 4.5)
            assertTrue("$name onSurface on surface", contrastRatio(p.onSurface, p.surface) >= 7.0)
            assertTrue("$name onSurfaceVariant on surface", contrastRatio(p.onSurfaceVariant, p.surface) >= 4.5)
            assertTrue("$name onHotBadge on hotBadgeBg", contrastRatio(p.onHotBadge, p.hotBadgeBg) >= 4.5)
            assertTrue("$name heroInk on heroGradientStart", contrastRatio(p.heroInk, p.heroGradientStart) >= 4.5)
            assertTrue("$name heroInk on heroGradientEnd", contrastRatio(p.heroInk, p.heroGradientEnd) >= 4.5)
            assertTrue("$name heroBtnFg on heroBtnBg", contrastRatio(p.heroBtnFg, p.heroBtnBg) >= 4.5)
            val whiteInked = p.withAlbumInk(Color.White)
            assertTrue(
                "$name heroInk on white-artwork heroGradientEnd",
                contrastRatio(whiteInked.heroInk, whiteInked.heroGradientEnd) >= 4.5
            )
        }
    }

    @Test
    fun obiInkKeepsPaperTextReadableAndLeavesTheRoomUntinted() {
        val seeds = listOf(
            Color.White, Color.Black, Color.Gray, Color.Red, Color.Green, Color.Blue,
            Color.Yellow, Color.Cyan, Color.Magenta, Color(0xFFFFB761), Color(0xFFF3C644),
            Color(0xFF7FFFD4), Color(0xFFFFC0CB), Color(0xFF1D6B66), Color(0xFF3A0B0B)
        )
        listOf(
            "StudioDay" to com.shabeki.player.ui.theme.StudioDayColors,
            "KissaNight" to com.shabeki.player.ui.theme.KissaNightColors
        ).forEach { (name, p) ->
            seeds.forEach { seed ->
                val inked = p.withAlbumInk(seed)
                val label = "$name seed ${seed.value.toString(16)}"
                assertTrue("$label onObi", contrastRatio(inked.onObi, inked.obiInk) >= 4.5)
                assertTrue("$label onObiMuted", contrastRatio(inked.onObiMuted, inked.obiInk) >= 4.5)
                assertTrue("$label heroMuted", contrastRatio(inked.heroMuted, inked.heroGradientStart) >= 4.5)
                assertTrue("$label heroInk", contrastRatio(inked.heroInk, inked.heroGradientEnd) >= 4.5)
                assertEquals("$label surface untouched", p.surface, inked.surface)
                assertEquals("$label containers untouched", p.surfaceContainerHigh, inked.surfaceContainerHigh)
            }
        }
    }

    @Test
    fun backupCodecRoundTripsTastePreferencesCleanly() {
        val payload = ShabekiBackupPayload(
            playlists = emptyList(),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList(),
            tastePreferences = setOf("m_bn", "b_classics", "r_chill")
        )
        val encoded = ShabekiBackupCodec.encode(payload, nowMs = 1_750_000_000_000L)
        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(setOf("m_bn", "b_classics", "r_chill"), decoded.tastePreferences)

        val legacyDecoded = ShabekiBackupCodec.decode("""{"version": 2, "playlists": []}""")
        assertTrue(legacyDecoded.tastePreferences.isEmpty())
    }

    @Test
    fun tastePreferencesFilterByGroupAndDetectBengaliIndiaPreferences() {
        val prefs = com.shabeki.player.data.model.TastePreferences(
            selectedIds = setOf("m_bn", "b_classics", "r_chill")
        )
        assertTrue(prefs.hasBengaliPreference)
        assertTrue(prefs.prefersIndiaCharts)
        assertEquals(listOf(com.shabeki.player.data.model.TasteInterest.MUSIC_BENGALI), prefs.interestsFor(com.shabeki.player.data.model.TasteGroup.MUSIC))
        assertEquals(listOf(com.shabeki.player.data.model.TasteInterest.BOOKS_CLASSICS), prefs.interestsFor(com.shabeki.player.data.model.TasteGroup.BOOKS))
        assertEquals(listOf(com.shabeki.player.data.model.TasteInterest.RADIO_CHILL), prefs.interestsFor(com.shabeki.player.data.model.TasteGroup.RADIO))
    }
}
