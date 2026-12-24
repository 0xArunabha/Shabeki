package com.shabeki.player

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.shabeki.player.data.ProfileAndAcousticsStore
import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.db.ForgottenFavoriteRow
import com.shabeki.player.data.db.ListeningLogDao
import com.shabeki.player.data.db.ListeningLogEntity
import com.shabeki.player.data.model.AcousticsBackupSnapshot
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.EqFilterType
import com.shabeki.player.data.model.ListenerPassTheme
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.ParametricEqBand
import com.shabeki.player.data.model.ParametricEqConfig
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.WarmthMode
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.CrashReporter
import com.shabeki.player.data.source.FlacHeaderProber
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class CoreProfileAndHiResTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        FlacHeaderProber.clearCache()
    }

    @After
    fun tearDown() {
        FlacHeaderProber.clearCache()
    }

    @Test
    fun flacHeaderProberParsesBytesInitDataAndSafeHttpRange() = runBlocking {
        val header24_96 = buildFlacHeader(
            sampleRateHz = 96_000,
            channels = 2,
            bitsPerSample = 24,
            totalSamples = 12_345_678L
        )
        val parsed = FlacHeaderProber.parseFlacHeader(header24_96)
        assertNotNull(parsed)
        assertEquals(96_000, parsed!!.sampleRateHz)
        assertEquals(2, parsed.channels)
        assertEquals(24, parsed.bitDepth)
        assertEquals(12_345_678L, parsed.totalSamples)
        assertTrue(parsed.isHiRes)

        val rawStreamInfo = header24_96.copyOfRange(8, 42)
        val fromInitData = FlacHeaderProber.parseInitializationData(listOf(rawStreamInfo))
        assertEquals(parsed, fromInitData)

        val header16_44 = buildFlacHeader(
            sampleRateHz = 44_100,
            channels = 2,
            bitsPerSample = 16,
            totalSamples = 4_410_000L
        )
        val parsed16 = FlacHeaderProber.parseFlacHeader(header16_44)
        assertNotNull(parsed16)
        assertEquals(44_100, parsed16!!.sampleRateHz)
        assertEquals(16, parsed16.bitDepth)
        assertFalse(parsed16.isHiRes)

        assertNull(FlacHeaderProber.parseFlacHeader(ByteArray(16)))
        assertNull(FlacHeaderProber.parseFlacHeader("RIFF0000WAVE".toByteArray()))

        // Embedded HTTP server verifying Range: bytes=0-41, cache hit, and 42-byte cap on 200 OK
        val rangeCalls = AtomicInteger(0)
        val oversizeCalls = AtomicInteger(0)
        var capturedRangeHeader: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/hi.flac") { ex ->
            rangeCalls.incrementAndGet()
            capturedRangeHeader = ex.requestHeaders.getFirst("Range")
            ex.sendResponseHeaders(206, header24_96.size.toLong())
            ex.responseBody.use { it.write(header24_96) }
        }
        server.createContext("/ignore-range.flac") { ex ->
            oversizeCalls.incrementAndGet()
            val header192 = buildFlacHeader(192_000, 2, 24, 9_000_000L)
            val hugeBody = ByteArray(128 * 1024)
            System.arraycopy(header192, 0, hugeBody, 0, header192.size)
            ex.sendResponseHeaders(200, hugeBody.size.toLong())
            runCatching {
                ex.responseBody.use { it.write(hugeBody) }
            }
        }
        server.createContext("/not-flac.bin") { ex ->
            val bad = ByteArray(42) { 0x55 }
            ex.sendResponseHeaders(206, bad.size.toLong())
            ex.responseBody.use { it.write(bad) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val hiSpec = FlacHeaderProber.probeUrl("$baseUrl/hi.flac")
            assertNotNull(hiSpec)
            assertEquals("bytes=0-41", capturedRangeHeader)
            assertEquals(96_000, hiSpec!!.sampleRateHz)
            assertEquals(24, hiSpec.bitDepth)
            assertEquals(1, rangeCalls.get())

            // Second probe hits ConcurrentHashMap cache without HTTP
            val cached = FlacHeaderProber.probeUrl("$baseUrl/hi.flac")
            assertEquals(hiSpec, cached)
            assertEquals(1, rangeCalls.get())
            assertEquals(hiSpec, FlacHeaderProber.getCached("$baseUrl/hi.flac"))

            // Server returning 200 OK with 128 KB body still caps read cleanly and parses header
            val oversizeSpec = FlacHeaderProber.probeUrl("$baseUrl/ignore-range.flac")
            assertNotNull(oversizeSpec)
            assertEquals(192_000, oversizeSpec!!.sampleRateHz)
            assertEquals(24, oversizeSpec.bitDepth)
            assertEquals(1, oversizeCalls.get())

            assertNull(FlacHeaderProber.probeUrl("$baseUrl/not-flac.bin"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun archiveOrgProviderAvoidsNaive24FilenameGuessworkAndAttachesCachedSpecLazily() = runBlocking {
        val doc = ArchiveOrgProvider.ArchiveSearchDoc(
            identifier = "concert_2024_live",
            title = "Live Concert 2024",
            creator = "Quartet",
            yearLabel = "2024"
        )
        // Filenames contain "24" (year 2024, track 24, date 05-24) with format "Flac" (NOT "24bit Flac")
        val metadataJson = JSONObject(
            """
            {
              "server": "ia800200.us.archive.org",
              "dir": "/1/items/concert_2024_live",
              "metadata": {
                "title": "Live 2024",
                "creator": "Quartet",
                "collection": ["etree"],
                "subject": ["jazz"]
              },
              "files": [
                {
                  "name": "01_Opening_1977-05-24.flac",
                  "format": "Flac",
                  "length": "180",
                  "title": "Opening"
                },
                {
                  "name": "02_2024_Jam.flac",
                  "format": "Flac",
                  "length": "240",
                  "title": "Midset Jam"
                },
                {
                  "name": "24_Encore.flac",
                  "format": "Flac",
                  "length": "210",
                  "title": "Encore"
                }
              ]
            }
            """.trimIndent()
        )
        val tracks = ArchiveOrgProvider.parseArchiveMetadataJson(doc, metadataJson)
        assertEquals(3, tracks.size)
        tracks.forEach { t ->
            assertEquals("FLAC", t.codecLabel)
            assertNull(t.bitDepth)
            assertNull(t.sampleRateHz)
        }

        // Lazy probe + cache attachment
        val flac192 = buildFlacHeader(192_000, 2, 24, 5_000_000L)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/track192.flac") { ex ->
            ex.sendResponseHeaders(206, flac192.size.toLong())
            ex.responseBody.use { it.write(flac192) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/track192.flac"
            val unprobed = tracks.first().copy(mediaUri = url)
            val provider = ArchiveOrgProvider()
            val enriched = provider.probeAndAttachFlacSpec(unprobed)
            assertEquals(192_000, enriched.sampleRateHz)
            assertEquals(24, enriched.bitDepth)
            assertEquals("24-BIT · 192 KHZ FLAC", enriched.codecLabel)
            assertEquals("24-BIT / 192 KHZ", enriched.formatShort)

            // Separate track with same mediaUri receives cached spec lazily with zero HTTP
            val lazyAttached = provider.attachCachedSpec(unprobed)
            assertEquals(192_000, lazyAttached.sampleRateHz)
            assertEquals(24, lazyAttached.bitDepth)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun crashReporterScrubsSensitiveTokensAndHeadersBeforeSaving() {
        val secretUrlMsg = buildString {
            append("GET https://alice:hunter2@nas.example.org/rest/stream.view")
            append("?u=alice&t=md5hash999&s=salt888&p=plainpw777&id=42 failed; ")
            append("scrobble=https://ws.audioscrobbler.com/2.0/?api_key=lfm_key_111&sk=lfm_sk_222&sig=lfm_sig_333; ")
            append("token=lb_tok_444 password=db_pass_555 ")
            append("Authorization: Bearer eyJsecret.jwt.token999 ")
            append("""{"Authorization": "Token header_tok_666", "password": "json_pw_777"}""")
        }
        val boom = RuntimeException(secretUrlMsg)
        val formatted = CrashReporter.formatCrashReport(
            threadName = "worker-1",
            throwable = boom,
            versionName = "1.2.3",
            versionCode = 6,
            sdkInt = 35,
            deviceLabel = "Pixel 9",
            timestampMs = 1_750_000_000_000L
        )

        val forbiddenSecrets = listOf(
            "hunter2",
            "md5hash999",
            "salt888",
            "plainpw777",
            "lfm_key_111",
            "lfm_sk_222",
            "lfm_sig_333",
            "lb_tok_444",
            "db_pass_555",
            "eyJsecret.jwt.token999",
            "header_tok_666",
            "json_pw_777"
        )
        forbiddenSecrets.forEach { secret ->
            assertFalse("Expected secret '$secret' to be scrubbed from formatted report", formatted.contains(secret))
        }
        assertTrue(formatted.contains("[REDACTED]"))
        assertTrue(formatted.contains("u=alice"))
        assertTrue(formatted.contains("Shabeki Crash Report"))

        // Also verify saveCrashReportToFile and readSummary scrub raw unredacted strings
        val crashFile = File(tempFolder.root, "crash_reports/last_crash_report.txt")
        CrashReporter.saveCrashReportToFile(
            crashFile,
            "Timestamp: 2026-12-05\nException: IOException: https://x.org?t=leak_t&s=leak_s&Authorization: Bearer leak_auth"
        )
        val diskText = crashFile.readText(Charsets.UTF_8)
        assertFalse(diskText.contains("leak_t"))
        assertFalse(diskText.contains("leak_s"))
        assertFalse(diskText.contains("leak_auth"))

        val unredactedLegacyFile = File(tempFolder.root, "crash_reports/legacy.txt")
        unredactedLegacyFile.writeText(
            "Timestamp: 2026-12-05\nException: Fail password=legacy_pw api_key=legacy_key",
            Charsets.UTF_8
        )
        val summary = CrashReporter.readSummary(unredactedLegacyFile)
        assertNotNull(summary)
        assertFalse(summary!!.fullText.contains("legacy_pw"))
        assertFalse(summary.fullText.contains("legacy_key"))
    }

    @Test
    fun backupCodecV3RoundTripsProfilesAndAcousticsWhileDecodingLegacyV2() {
        assertEquals(4, ShabekiBackupCodec.FORMAT_VERSION)

        val profile = ListenerProfile(
            displayName = "Arunabha",
            handle = "@kissa_desk",
            tagline = "Late night jazz & 24-bit pressings",
            signatureGear = "HD 650 · Schiit Modi",
            avatarUri = "file:///data/avatars/pass.jpg",
            passSerial = "SHB-108",
            passTheme = ListenerPassTheme.OXBLOOD,
            guestModePauseHistory = true,
            memberSinceMs = 1_700_000_000_000L,
            updatedAtMs = 1_750_000_000_000L
        )
        val gear = AudioGearProfile(
            id = "gear_hd650",
            name = "Sennheiser HD 650",
            outputDeviceType = "WIRED",
            autoApplyOnConnect = true,
            eqEnabled = true,
            presetName = "AutoEQ · HD 650",
            bandLevelsMb = listOf(180, 90, 0, 120, 150),
            bassBoostStrength = 160,
            parametricEq = ParametricEqConfig(
                preampDb = -4.2f,
                bands = listOf(
                    ParametricEqBand(105f, 3.8f, 0.71f, EqFilterType.LS, true),
                    ParametricEqBand(3200f, -2.4f, 2.1f, EqFilterType.PK, true)
                )
            ),
            autoEqName = "Sennheiser HD 650 (Harman)",
            crossfeed = CrossfeedConfig(enabled = true, strength = 0.55f, cutoffHz = 650f),
            voiceClarity = VoiceClarityConfig(enabled = false, autoForAudiobooks = true, amount = 0.70f),
            stage3D = Stage3DConfig(
                enabled = true,
                preset = Stage3DPreset.CONCERT_HALL,
                azimuthDeg = 12f,
                elevationDeg = 8f,
                width = 0.88f,
                depth = 0.80f,
                roomSize = 0.85f,
                roomAmount = 0.45f,
                wallMaterial = Stage3DWallMaterial.CONCRETE,
                speakerSafe = false
            ),
            monoBass = MonoBassConfig(enabled = true, cutoffHz = 95f),
            tapeWarmth = TapeWarmthConfig(enabled = true, amount = 0.40f, mode = WarmthMode.TUBE, oversample2x = true),
            eightD = EightDRotationConfig(enabled = false, rateHz = 0.15f, depth = 0.65f),
            loudnessBoostDb = 1.5f,
            replayGainMode = ReplayGainMode.ALBUM,
            vinylCrackleEnabled = true,
            vinylCrackleVolume = 0.18f,
            updatedAtMs = 1_750_000_000_000L
        )
        val snapshot = AcousticsState(activeGearProfileId = gear.id)
            .let { gear.applyToState(it) }
            .copy(
                speedMultiplier = 1.05f,
                pitchMultiplier = 0.98f,
                usbBitPerfectRequested = false,
                stage3D = gear.stage3D.copy(elevationDeg = 78f, width = 1.75f, roomSize = 1.85f)
            )
            .toSnapshot()

        val payload = ShabekiBackupPayload(
            playlists = emptyList(),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList(),
            listenerProfile = profile,
            audioGearProfiles = listOf(gear),
            acousticsSnapshot = snapshot
        )

        val encoded = ShabekiBackupCodec.encode(payload, nowMs = 1_750_000_000_000L)
        assertEquals(4, JSONObject(encoded).getInt("version"))

        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(profile, decoded.listenerProfile)
        assertEquals(1, decoded.audioGearProfiles.size)
        val restoredGear = decoded.audioGearProfiles.single()
        assertEquals(gear.id, restoredGear.id)
        assertEquals(gear.name, restoredGear.name)
        assertEquals("WIRED", restoredGear.outputDeviceType)
        assertTrue(restoredGear.autoApplyOnConnect)
        assertEquals(-4.2f, restoredGear.parametricEq.preampDb, 0.01f)
        assertEquals(2, restoredGear.parametricEq.bands.size)
        assertEquals(EqFilterType.LS, restoredGear.parametricEq.bands[0].filterType)
        assertEquals(Stage3DPreset.CONCERT_HALL, restoredGear.stage3D.preset)
        assertEquals(Stage3DWallMaterial.CONCRETE, restoredGear.stage3D.wallMaterial)
        assertEquals(WarmthMode.TUBE, restoredGear.tapeWarmth.mode)
        assertTrue(restoredGear.tapeWarmth.oversample2x)
        assertEquals(1.5f, restoredGear.loudnessBoostDb, 0.01f)
        assertEquals(ReplayGainMode.ALBUM, restoredGear.replayGainMode)

        assertNotNull(decoded.acousticsSnapshot)
        assertEquals(gear.id, decoded.acousticsSnapshot!!.activeGearProfileId)
        assertEquals(1.05f, decoded.acousticsSnapshot!!.speedMultiplier, 0.01f)
        assertEquals(0.98f, decoded.acousticsSnapshot!!.pitchMultiplier, 0.01f)
        assertEquals(78f, decoded.acousticsSnapshot!!.stage3D.elevationDeg, 0.01f)
        assertEquals(1.75f, decoded.acousticsSnapshot!!.stage3D.width, 0.01f)
        assertEquals(1.85f, decoded.acousticsSnapshot!!.stage3D.roomSize, 0.01f)

        // Legacy v2 backup decodes cleanly with null/empty v3 extensions
        val legacyV2Json = """
            {
              "app": "Shabeki",
              "version": 2,
              "exportedAtMs": 1700000000000,
              "playlists": [],
              "favorites": [{"trackId": "loc_1", "favoritedAtMs": 1000}],
              "savedYtmTracks": [],
              "listeningLogs": [],
              "tastePreferences": ["m_jazz"]
            }
        """.trimIndent()
        val decodedV2 = ShabekiBackupCodec.decode(legacyV2Json)
        assertEquals(1, decodedV2.favorites.size)
        assertEquals(setOf("m_jazz"), decodedV2.tastePreferences)
        assertNull(decodedV2.listenerProfile)
        assertTrue(decodedV2.audioGearProfiles.isEmpty())
        assertNull(decodedV2.acousticsSnapshot)
    }

    @Test
    fun storePersistsProfilesAndEnforcesGuestModeHistoryPause() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val prefsFile = File(tempFolder.root, "kissa_test_prefs.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { prefsFile }
            val fakeDao = FakeListeningLogDao()
            val store = ProfileAndAcousticsStore(dataStore, fakeDao)

            // Default listener profile has guest mode off
            assertFalse(store.isGuestModeActive())

            val customProfile = ListenerProfile(
                displayName = "Risho",
                handle = "@shabeki",
                passSerial = "SHB-777",
                passTheme = ListenerPassTheme.SLATE,
                guestModePauseHistory = false,
                memberSinceMs = 1_000L,
                updatedAtMs = 2_000L
            )
            store.setListenerProfile(customProfile)
            assertEquals("Risho", store.listenerProfileFlow.first().displayName)
            assertEquals(ListenerPassTheme.SLATE, store.listenerProfileFlow.first().passTheme)

            // Persist gear profile & acoustics snapshot
            val gear = AudioGearProfile(
                id = "gear_usb_1",
                name = "USB DAC",
                outputDeviceType = "USB DAC",
                autoApplyOnConnect = true,
                loudnessBoostDb = 2.0f
            )
            store.upsertAudioGearProfile(gear)
            assertEquals(1, store.audioGearProfilesFlow.first().size)

            val snap = AcousticsBackupSnapshot(
                activeGearProfileId = gear.id,
                loudnessBoostDb = 2.0f,
                stage3D = Stage3DConfig().withPreset(Stage3DPreset.STUDIO)
            )
            store.saveAcousticsSnapshot(snap)
            val loadedSnap = store.acousticsSnapshotFlow.first()
            assertEquals("gear_usb_1", loadedSnap.activeGearProfileId)
            assertEquals(Stage3DPreset.STUDIO, loadedSnap.stage3D.preset)

            val track = Track(
                id = "tr_1",
                title = "Blue Train",
                artist = "John Coltrane",
                album = "Blue Train",
                catalogNumber = "BLP-1577",
                sideCode = "A1",
                durationMs = 640_000L,
                sourceType = SourceType.LOCAL,
                mediaUri = "content://media/audio/1"
            )

            // Guest mode OFF: listening logs and skip signals record normally
            val firstLogId = store.logListeningSession(track, 0L, playedAtMs = 5_000L)
            assertTrue(firstLogId > 0L)
            store.updateListeningSessionDuration(firstLogId, 120_000L)
            assertEquals(1, fakeDao.getAllLogsOnce().size)
            assertEquals(120_000L, fakeDao.getAllLogsOnce().single().durationPlayedMs)
            assertTrue(store.recordSkipSignal(track, nowMs = 6_000L))
            assertEquals(1, store.skipSignalsFlow.first().size)

            // Enable guest mode: logs & skips MUST NOT mutate history
            store.setGuestModePauseHistory(true)
            assertTrue(store.isGuestModeActive())
            assertTrue(store.guestModePauseHistoryFlow.first())

            val guestLogId = store.logListeningSession(track.copy(id = "tr_2"), 45_000L, playedAtMs = 7_000L)
            assertEquals(0L, guestLogId)
            store.updateListeningSessionDuration(firstLogId, 999_999L)
            assertEquals(1, fakeDao.getAllLogsOnce().size)
            assertEquals(120_000L, fakeDao.getAllLogsOnce().single().durationPlayedMs)
            assertFalse(store.recordSkipSignal(track.copy(id = "tr_2"), nowMs = 8_000L))
            assertEquals(1, store.skipSignalsFlow.first().size)

            // Disable guest mode: recording resumes
            store.setGuestModePauseHistory(false)
            val resumedLogId = store.logListeningSession(track.copy(id = "tr_3"), 30_000L, playedAtMs = 9_000L)
            assertTrue(resumedLogId > 0L)
            assertEquals(2, fakeDao.getAllLogsOnce().size)
            assertTrue(store.recordSkipSignal(track.copy(id = "tr_3"), nowMs = 10_000L))
            assertEquals(2, store.skipSignalsFlow.first().size)

            // Deleting active gear profile clears activeGearProfileId
            store.deleteAudioGearProfile("gear_usb_1")
            assertTrue(store.audioGearProfilesFlow.first().isEmpty())
            assertNull(store.acousticsSnapshotFlow.first().activeGearProfileId)
        } finally {
            scope.cancel()
        }
    }

    private fun buildFlacHeader(
        sampleRateHz: Int,
        channels: Int,
        bitsPerSample: Int,
        totalSamples: Long
    ): ByteArray {
        val bytes = ByteArray(42)
        bytes[0] = 'f'.code.toByte()
        bytes[1] = 'L'.code.toByte()
        bytes[2] = 'a'.code.toByte()
        bytes[3] = 'C'.code.toByte()
        bytes[4] = 0x80.toByte()
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 34

        val base = 8
        // Min/max block size = 4096
        bytes[base] = 0x10
        bytes[base + 1] = 0x00
        bytes[base + 2] = 0x10
        bytes[base + 3] = 0x00

        val chMinus1 = channels - 1
        val bpsMinus1 = bitsPerSample - 1
        bytes[base + 10] = ((sampleRateHz ushr 12) and 0xFF).toByte()
        bytes[base + 11] = ((sampleRateHz ushr 4) and 0xFF).toByte()
        bytes[base + 12] = (
            ((sampleRateHz and 0x0F) shl 4) or
                ((chMinus1 and 0x07) shl 1) or
                ((bpsMinus1 ushr 4) and 0x01)
            ).toByte()
        bytes[base + 13] = (
            ((bpsMinus1 and 0x0F) shl 4) or
                ((totalSamples ushr 32) and 0x0FL).toInt()
            ).toByte()
        bytes[base + 14] = ((totalSamples ushr 24) and 0xFFL).toByte()
        bytes[base + 15] = ((totalSamples ushr 16) and 0xFFL).toByte()
        bytes[base + 16] = ((totalSamples ushr 8) and 0xFFL).toByte()
        bytes[base + 17] = (totalSamples and 0xFFL).toByte()
        return bytes
    }

    private class FakeListeningLogDao : ListeningLogDao {
        private val rows = mutableListOf<ListeningLogEntity>()
        private val flow = MutableStateFlow<List<ListeningLogEntity>>(emptyList())
        private var nextId = 1L

        override fun observeRecentLogs(): Flow<List<ListeningLogEntity>> = flow

        override fun observeLogsBetween(startMs: Long, endMs: Long): Flow<List<ListeningLogEntity>> =
            flow.map { all -> all.filter { it.playedAtMs in startMs until endMs }.sortedBy { it.playedAtMs } }

        override suspend fun listeningMsBetween(startMs: Long, endMs: Long): Long =
            rows.filter { it.playedAtMs in startMs until endMs }.sumOf { it.durationPlayedMs }

        override suspend fun getAllLogsOnce(): List<ListeningLogEntity> = rows.toList()

        override suspend fun insertLog(entry: ListeningLogEntity) {
            insertLogReturningId(entry)
        }

        override suspend fun insertLogReturningId(entry: ListeningLogEntity): Long {
            val id = if (entry.id > 0L) entry.id else nextId++
            val saved = entry.copy(id = id)
            rows.removeAll { it.id == id }
            rows.add(saved)
            flow.value = rows.sortedByDescending { it.playedAtMs }
            return id
        }

        override suspend fun insertAllLogs(entries: List<ListeningLogEntity>) {
            entries.forEach { insertLogReturningId(it) }
        }

        override suspend fun updateNote(id: Long, note: String) {
            val idx = rows.indexOfFirst { it.id == id }
            if (idx >= 0) {
                rows[idx] = rows[idx].copy(note = note)
                flow.value = rows.sortedByDescending { it.playedAtMs }
            }
        }

        override suspend fun updateDurationPlayed(id: Long, durationPlayedMs: Long) {
            val idx = rows.indexOfFirst { it.id == id }
            if (idx >= 0) {
                rows[idx] = rows[idx].copy(durationPlayedMs = durationPlayedMs)
                flow.value = rows.sortedByDescending { it.playedAtMs }
            }
        }

        override suspend fun queryForgottenFavorites(
            cutoffMs: Long,
            minOldPlayMs: Long,
            limit: Int
        ): List<ForgottenFavoriteRow> = emptyList()

        override suspend fun clearAll() {
            rows.clear()
            flow.value = emptyList()
        }
    }
}
