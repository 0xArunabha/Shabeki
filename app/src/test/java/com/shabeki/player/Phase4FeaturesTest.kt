package com.shabeki.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.shabeki.player.audio.MediaBrowseTree
import com.shabeki.player.audio.VinylCrackleAudioProcessor
import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LastSessionMode
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.TrackResumeState
import com.shabeki.player.data.source.ExternalIntentKind
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.QueueManipulator
import com.shabeki.player.data.source.ScrobbleClient
import com.shabeki.player.data.source.SessionResumeEngine
import com.shabeki.player.data.source.SideSplitEngine
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset

class Phase4FeaturesTest {

    private fun sampleTrack(
        id: String,
        title: String = "Track $id",
        artist: String = "Artist $id",
        album: String = "Album 1",
        durationMs: Long = 200_000L,
        sourceType: SourceType = SourceType.LOCAL,
        isLive: Boolean = false
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        catalogNumber = "SH-01",
        sideCode = "A1",
        durationMs = durationMs,
        sourceType = sourceType,
        mediaUri = "https://example.invalid/$id.flac",
        isLiveStream = isLive,
        replayGain = ReplayGainInfo(trackGainDb = -4.5f, trackPeak = 0.85f)
    )

    private fun mockHttp(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    @Test
    fun sessionResumeEncodesDecodesExactSecondAndChoosesStartupTarget() {
        val t1 = sampleTrack("t1", "সোনার তরী", "রবীন্দ্রনাথ")
        val t2 = sampleTrack("t2", "Nocturne", "Bill Evans")
        val original = TrackResumeState(
            currentTrack = t1,
            queue = listOf(t1, t2),
            positionMs = 127_450L,
            updatedAtMs = 9_999L
        )

        val encoded = SessionResumeEngine.encodeTrackResume(original)
        val decoded = SessionResumeEngine.decodeTrackResume(encoded)
        assertNotNull(decoded)
        assertEquals("t1", decoded!!.currentTrack.id)
        assertEquals("সোনার তরী", decoded.currentTrack.title)
        assertEquals(127_450L, decoded.positionMs)
        assertEquals(2, decoded.queue.size)
        assertEquals(-4.5f, decoded.currentTrack.replayGain!!.trackGainDb!!, 0.01f)

        assertEquals(
            LastSessionMode.BOOK,
            SessionResumeEngine.chooseStartupTarget(LastSessionMode.BOOK, original, "book_1")
        )
        assertEquals(
            LastSessionMode.TRACK,
            SessionResumeEngine.chooseStartupTarget(LastSessionMode.BOOK, original, null)
        )
        assertEquals(
            LastSessionMode.TRACK,
            SessionResumeEngine.chooseStartupTarget(LastSessionMode.TRACK, original, "book_1")
        )
        assertEquals(
            LastSessionMode.NONE,
            SessionResumeEngine.chooseStartupTarget(LastSessionMode.NONE, null, null)
        )
    }

    @Test
    fun classifyExternalMediaSeparatesAudioAndBooks() {
        assertEquals(
            ExternalIntentKind.AUDIO,
            SessionResumeEngine.classifyExternalMedia("audio/mpeg", "content://media/song.mp3")
        )
        assertEquals(
            ExternalIntentKind.AUDIO,
            SessionResumeEngine.classifyExternalMedia("application/octet-stream", "WhatsApp Audio 2026.opus")
        )
        assertEquals(
            ExternalIntentKind.AUDIO,
            SessionResumeEngine.classifyExternalMedia("application/ogg", "track.ogg")
        )
        assertEquals(
            ExternalIntentKind.BOOK,
            SessionResumeEngine.classifyExternalMedia("application/epub+zip", "novel.epub")
        )
        assertEquals(
            ExternalIntentKind.BOOK,
            SessionResumeEngine.classifyExternalMedia("text/plain", "notes.txt")
        )
        assertEquals(
            ExternalIntentKind.UNKNOWN,
            SessionResumeEngine.classifyExternalMedia("image/png", "cover.png")
        )
    }

    @Test
    fun queueManipulatorHandlesPlayNextAddMoveAndRemove() {
        val t1 = sampleTrack("1")
        val t2 = sampleTrack("2")
        val t3 = sampleTrack("3")
        val t4 = sampleTrack("4")

        val addedNext = QueueManipulator.playNext(listOf(t1, t2, t3), currentIndex = 0, track = t4)
        assertEquals(listOf("1", "4", "2", "3"), addedNext.queue.map { it.id })
        assertEquals(0, addedNext.currentIndex)

        // Move existing track from before currentIndex to right after currentIndex
        val promoted = QueueManipulator.playNext(listOf(t1, t2, t3), currentIndex = 1, track = t1)
        assertEquals(listOf("2", "1", "3"), promoted.queue.map { it.id })
        assertEquals(0, promoted.currentIndex)

        // Add to end without duplicating existing IDs
        val appended = QueueManipulator.addToQueue(listOf(t1, t2), currentIndex = 0, track = t3)
        assertEquals(listOf("1", "2", "3"), appended.queue.map { it.id })
        val deduped = QueueManipulator.addToQueue(appended.queue, currentIndex = 0, track = t2)
        assertEquals(3, deduped.queue.size)

        // Move active item from 0 to 2 and verify active index follows
        val moved = QueueManipulator.moveItem(appended.queue, currentIndex = 0, fromIndex = 0, toIndex = 2)
        assertEquals(listOf("2", "3", "1"), moved.queue.map { it.id })
        assertEquals(2, moved.currentIndex)

        // Remove preceding item shifts currentIndex down
        val removed = QueueManipulator.removeAt(moved.queue, currentIndex = 2, removeIndex = 0)
        assertEquals(listOf("3", "1"), removed.queue.map { it.id })
        assertEquals(1, removed.currentIndex)
    }

    @Test
    fun sideSplitEngineBalancesDurationAcrossSideAAndSideB() {
        val tracks = listOf(
            sampleTrack("1", durationMs = 240_000L), // 4m
            sampleTrack("2", durationMs = 300_000L), // 5m
            sampleTrack("3", durationMs = 240_000L), // 4m (13m prefix)
            sampleTrack("4", durationMs = 360_000L), // 6m
            sampleTrack("5", durationMs = 360_000L)  // 6m (12m suffix)
        )

        assertTrue(SideSplitEngine.shouldOfferSplit(tracks))
        val split = SideSplitEngine.splitIntoSides(tracks)
        assertNotNull(split)
        assertEquals(listOf("A1", "A2", "A3"), split!!.sideATracks.map { it.sideCode })
        assertEquals(listOf("B1", "B2"), split.sideBTracks.map { it.sideCode })
        assertEquals(780_000L, split.sideADurationMs)
        assertEquals(720_000L, split.sideBDurationMs)
        assertEquals(tracks.map { it.id }, split.allTracks.map { it.id })
    }

    @Test
    fun monthlyLedgerEngineAggregatesMonthAndComputesReadingStreaks() {
        val zone = ZoneOffset.UTC
        val oct10Ms = LocalDate.of(2026, 10, 10).atTime(12, 0).toInstant(zone).toEpochMilli()
        val oct12Ms = LocalDate.of(2026, 10, 12).atTime(18, 0).toInstant(zone).toEpochMilli()
        val nov01Ms = LocalDate.of(2026, 11, 1).atTime(10, 0).toInstant(zone).toEpochMilli()

        val logs = listOf(
            ListeningLogEntry(1L, "t1", "Track 1", "Miles Davis", "Kind of Blue", "SH1", SourceType.LOCAL, "FLAC", oct10Ms, 600_000L),
            ListeningLogEntry(2L, "t2", "Track 2", "Miles Davis", "Kind of Blue", "SH2", SourceType.LOCAL, "FLAC", oct12Ms, 300_000L),
            ListeningLogEntry(3L, "t3", "Track 3", "রবীন্দ্রনাথ", "গীতবিতান", "SH3", SourceType.LOCAL, "FLAC", oct12Ms, 180_000L),
            ListeningLogEntry(4L, "t4", "Other Month", "Coltrane", "A Love Supreme", "SH4", SourceType.LOCAL, "FLAC", nov01Ms, 900_000L)
        )
        val books = listOf(
            BookItem(id = "b1", title = "পুতুলনাচের ইতিকথা", author = "মাণিক বন্দ্যোপাধ্যায়", mediaType = BookMediaType.EBOOK),
            BookItem(id = "b2", title = "The Metamorphosis", author = "Franz Kafka", mediaType = BookMediaType.EBOOK)
        )
        val progressMap = mapOf(
            "b1" to BookProgress("b1", isFinished = true, progressFraction = 1f, updatedAtMs = oct12Ms),
            "b2" to BookProgress("b2", isFinished = true, progressFraction = 1f, updatedAtMs = nov01Ms)
        )
        val dailyStats = listOf(
            DailyReadingStat("2026-10-08", 300L),
            DailyReadingStat("2026-10-09", 600L),
            DailyReadingStat("2026-10-10", 900L),
            DailyReadingStat("2026-10-11", 30L),   // under 60s threshold -> breaks Oct 8-10 run
            DailyReadingStat("2026-10-12", 1_200L) // active on Oct 12 ("today" in test)
        )

        val summary = MonthlyLedgerEngine.computeMonthlyLedger(
            yearMonth = "2026-10",
            logs = logs,
            savedBooks = books,
            bookProgressMap = progressMap,
            dailyReadingStats = dailyStats,
            nowMs = oct12Ms,
            zoneId = zone
        )

        assertEquals("October 2026", summary.monthTitle)
        assertEquals(18, summary.listeningMinutes)
        assertEquals(3, summary.listeningSessions)
        assertEquals("Miles Davis", summary.topArtists.first().artist)
        assertEquals(900_000L, summary.topArtists.first().totalMs)
        assertEquals("Kind of Blue", summary.topAlbum)
        assertEquals(1, summary.booksFinishedCount)
        assertEquals(listOf("পুতুলনাচের ইতিকথা"), summary.finishedBookTitles)
        assertEquals(51, summary.readingMinutes) // 3030s -> 51m
        assertEquals(5, summary.readingDaysInMonth)
        assertEquals(1, summary.currentStreakDays)
        assertEquals(3, summary.bestStreakDays)
    }

    @Test
    fun scrobbleClientRespectsOptInBuildsPayloadsAndHandlesMockNetwork() = runBlocking {
        assertFalse(
            ScrobbleClient.isScrobbleEligible(
                sampleTrack("r1", sourceType = SourceType.RADIO, isLive = true),
                playedMs = 120_000L
            )
        )
        assertFalse(
            ScrobbleClient.isScrobbleEligible(sampleTrack("t1", durationMs = 200_000L), playedMs = 15_000L)
        )
        assertTrue(
            ScrobbleClient.isScrobbleEligible(sampleTrack("t1", durationMs = 200_000L), playedMs = 110_000L)
        )

        val item = PendingScrobble(
            id = "sc_1",
            title = "So What",
            artist = "Miles Davis",
            album = "Kind of Blue",
            durationSec = 540L,
            timestampEpochSec = 1_700_000_000L
        )
        val lbPayload = ScrobbleClient.buildListenBrainzPayload(listOf(item))
        assertEquals("import", lbPayload.getString("listen_type"))
        assertEquals("So What", lbPayload.getJSONArray("payload").getJSONObject(0).getJSONObject("track_metadata").getString("track_name"))

        // Known MD5 signature check for sorted params
        val params = mapOf("method" to "track.scrobble", "artist" to "Miles Davis", "track" to "So What", "format" to "json")
        val expectedConcat = "artistMiles Davismethodtrack.scrobbletrackSo Whatmysecret"
        val expectedMd5 = MessageDigest.getInstance("MD5")
            .digest(expectedConcat.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expectedMd5, ScrobbleClient.buildLastFmApiSig(params, "mysecret"))

        // Roundtrip JSON queue
        val decoded = ScrobbleClient.decodePendingScrobbles(ScrobbleClient.encodePendingScrobbles(listOf(item)))
        assertEquals(listOf(item), decoded)

        var networkCalled = false
        val disabledClient = ScrobbleClient(mockHttp {
            networkCalled = true
            error("Should never call network when scrobbling is disabled")
        })
        val noop = disabledClient.submitScrobbles(ScrobbleConfig(enabled = false, listenBrainzToken = "tok"), listOf(item))
        assertFalse(networkCalled)
        assertEquals(0, noop.submittedCount)

        // Successful ListenBrainz submit with mock HTTP
        val okClient = ScrobbleClient(mockHttp { req ->
            assertTrue(req.url.encodedPath.endsWith("/1/submit-listens"))
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"status":"ok"}""".toResponseBody("application/json".toMediaType()))
                .build()
        })
        val resOk = okClient.submitScrobbles(
            ScrobbleConfig(enabled = true, listenBrainzToken = "lb_tok"),
            listOf(item)
        )
        assertEquals(1, resOk.submittedCount)
        assertTrue(resOk.remainingPending.isEmpty())

        // Retain pending item on server 500
        val failClient = ScrobbleClient(mockHttp { req ->
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(500)
                .message("Server Error")
                .body("error".toResponseBody("text/plain".toMediaType()))
                .build()
        })
        val resFail = failClient.submitScrobbles(
            ScrobbleConfig(enabled = true, listenBrainzToken = "lb_tok"),
            listOf(item)
        )
        assertEquals(0, resFail.submittedCount)
        assertEquals(1, resFail.remainingPending.size)
        assertNotNull(resFail.lastError)
    }

    @Test
    fun mediaBrowseTreeExposesRootFoldersAndResolvesAudiobookChapters() {
        val book = BookItem(
            id = "bk_42",
            title = "Meditations",
            author = "Marcus Aurelius",
            mediaType = BookMediaType.AUDIOBOOK,
            chapters = listOf(
                AudiobookChapter(index = 0, title = "Book I", durationMs = 300_000L, streamUrl = "https://example.invalid/b1.mp3")
            )
        )
        val root = MediaBrowseTree.getRootChildren(
            recentTracks = listOf(sampleTrack("t1")),
            playlists = listOf(ShabekiPlaylist("pl1", "Night", tracks = listOf(sampleTrack("t2")))),
            radioCount = 4,
            audiobooks = listOf(book)
        )
        assertEquals(
            listOf(
                MediaBrowseTree.CATEGORY_RECENT,
                MediaBrowseTree.CATEGORY_PLAYLISTS,
                MediaBrowseTree.CATEGORY_RADIO,
                MediaBrowseTree.CATEGORY_AUDIOBOOKS
            ),
            root.map { it.mediaId }
        )

        val resolved = MediaBrowseTree.resolveTrackByMediaId(
            mediaId = "${MediaBrowseTree.PREFIX_TRACK}ab_bk_42_ch_0",
            libraryTracks = emptyList(),
            playlists = emptyList(),
            radioStations = emptyList(),
            audiobooks = listOf(book)
        )
        assertNotNull(resolved)
        assertEquals("Book I", resolved!!.title)
        assertEquals(SourceType.AUDIOBOOK, resolved.sourceType)
        assertNull(
            MediaBrowseTree.resolveTrackByMediaId(
                mediaId = "missing_id",
                libraryTracks = emptyList(),
                playlists = emptyList(),
                radioStations = emptyList(),
                audiobooks = listOf(book)
            )
        )
    }

    @Test
    fun vinylCrackleProcessorBypassesOffAndBitPerfectAndAddsNoiseWhenEnabled() {
        val processor = VinylCrackleAudioProcessor()
        val format = AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val rawSamples = ShortArray(2048) { idx -> if (idx % 2 == 0) 4000 else -4000 }
        val inputBytes = ByteBuffer.allocateDirect(rawSamples.size * 2).order(ByteOrder.nativeOrder())
        rawSamples.forEach { inputBytes.putShort(it) }
        val expectedPassthrough = ByteArray(rawSamples.size * 2)
        inputBytes.rewind()
        inputBytes.get(expectedPassthrough)

        // Default off -> exact passthrough
        inputBytes.rewind()
        processor.queueInput(inputBytes)
        val outOff = ByteArray(expectedPassthrough.size)
        processor.output.get(outOff)
        assertArrayEquals(expectedPassthrough, outOff)

        // Enabled + bitPerfectBypass -> still exact passthrough
        processor.enabled = true
        processor.crackleVolume = 0.8f
        processor.bitPerfectBypass = true
        inputBytes.rewind()
        processor.queueInput(inputBytes)
        val outBypass = ByteArray(expectedPassthrough.size)
        processor.output.get(outBypass)
        assertArrayEquals(expectedPassthrough, outBypass)

        // Enabled + bitPerfectBypass off -> crackle added, stays bounded
        processor.bitPerfectBypass = false
        inputBytes.rewind()
        processor.queueInput(inputBytes)
        val outActive = ByteArray(expectedPassthrough.size)
        processor.output.get(outActive)
        assertFalse(expectedPassthrough.contentEquals(outActive))
    }
}
