package com.shabeki.player

import com.shabeki.player.audio.ReplayGainTagParser
import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.RadioBrowserProvider
import com.shabeki.player.data.source.SHABEKI_USER_AGENT
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Phase3MusicAndAudioTest {

    private fun mockHttpClient(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    @Test
    fun archiveOrgSearchLoadsWholeAlbumBeyondFiveTracksOffline() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "kissa_live_album_01",
                    "title": "Midnight Concert in Kyoto",
                    "creator": "Kyoto Quartet",
                    "year": "1978"
                  }
                ]
              }
            }
        """.trimIndent()

        val filesJson = (1..8).joinToString(",") { idx ->
            """
            {
              "name": "0${idx}_track_${idx}_24bit.flac",
              "format": "24bit Flac",
              "title": "Movement $idx",
              "track": "$idx",
              "length": "${180 + idx * 15}"
            }
            """.trimIndent()
        }
        val metadataJson = """
            {
              "server": "ia800100.us.archive.org",
              "dir": "/items/kissa_live_album_01",
              "metadata": {"title": "Midnight Concert in Kyoto", "creator": "Kyoto Quartet"},
              "files": [$filesJson]
            }
        """.trimIndent()

        val provider = ArchiveOrgProvider(
            httpClient = mockHttpClient { req ->
                val url = req.url.toString()
                val body = when {
                    url.contains("advancedsearch.php") -> searchJson
                    url.contains("/metadata/kissa_live_album_01") -> metadataJson
                    else -> error("Unexpected URL in test: $url")
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        )

        val tracks = runBlocking { provider.search("kyoto quartet") }
        assertEquals(8, tracks.size)
        assertEquals("Midnight Concert in Kyoto", tracks.first().album)
        assertEquals("kissa_live_album_01", tracks.first().folderName)
        assertEquals("Movement 8", tracks.last().title)
        assertEquals(SourceType.ARCHIVE_ORG, tracks.last().sourceType)
        assertNotNull(tracks.last().offlineCacheKey)
    }

    @Test
    fun lyricsRepositoryLabelsPlainLyricsUnsyncedWithoutFakeTimestamps() {
        val plainResponse = JSONObject(
            """
            {
              "trackName": "Blue in Green",
              "artistName": "Miles Davis",
              "syncedLyrics": "",
              "plainLyrics": "First quiet verse\nSecond quiet verse\nFinal cadence"
            }
            """.trimIndent()
        )
        val plainResult = LyricsRepository.parseLrcLibJson(plainResponse)
        assertFalse(plainResult.isSynced)
        assertEquals("LRCLIB Plain", plainResult.sourceLabel)
        assertEquals(3, plainResult.lines.size)
        assertTrue(plainResult.lines.all { it.timeMs == -1L })

        val syncedResponse = JSONObject(
            """
            {
              "trackName": "Autumn Leaves",
              "syncedLyrics": "[00:12.50] The falling leaves\n[01:05.20] Drift by my window",
              "plainLyrics": "The falling leaves\nDrift by my window"
            }
            """.trimIndent()
        )
        val syncedResult = LyricsRepository.parseLrcLibJson(syncedResponse)
        assertTrue(syncedResult.isSynced)
        assertEquals("LRCLIB Synced", syncedResult.sourceLabel)
        assertEquals(12_500L, syncedResult.lines[0].timeMs)
        assertEquals(65_200L, syncedResult.lines[1].timeMs)
    }

    @Test
    fun radioBrowserParsesStationsSkipsHlsAndBrokenAndReportsFailure() {
        val sampleJson = JSONArray(
            """
            [
              {
                "stationuuid": "st-jazz-1",
                "name": "Mother Earth Jazz FLAC",
                "url_resolved": "https://stream.motherearthradio.de/jazz.flac",
                "codec": "FLAC",
                "bitrate": 1411,
                "country": "Germany",
                "tags": "jazz, audiophile, flac",
                "hls": 0,
                "lastcheckok": 1
              },
              {
                "stationuuid": "st-hls-bad",
                "name": "HLS Skip Stream",
                "url_resolved": "https://example.org/live.m3u8",
                "codec": "AAC",
                "hls": 1,
                "lastcheckok": 1
              },
              {
                "stationuuid": "st-broken",
                "name": "Offline Broken Radio",
                "url_resolved": "https://example.org/down.mp3",
                "codec": "MP3",
                "hls": 0,
                "lastcheckok": 0
              }
            ]
            """.trimIndent()
        )

        val stations = RadioBrowserProvider.parseStationsJson(sampleJson)
        assertEquals(1, stations.size)
        val s = stations.first()
        assertEquals("rb_st-jazz-1", s.id)
        assertTrue(s.isLiveStream)
        assertNull(s.offlineCacheKey)
        assertTrue(s.codecLabel.contains("FLAC"))

        var seenUa: String? = null
        val offlineProvider = RadioBrowserProvider(
            httpClient = mockHttpClient { req ->
                seenUa = req.header("User-Agent")
                throw IOException("Simulated DNS failure")
            }
        )
        val offlineRes = runBlocking { offlineProvider.searchWithResult("jazz") }
        assertEquals(SHABEKI_USER_AGENT, seenUa)
        assertTrue(offlineRes.tracks.isEmpty())
        assertNotNull(offlineRes.errorMessage)
    }

    @Test
    fun navidromeAuthTokenSearch3AndErrorHandlingWorkOffline() {
        val cfg = NavidromeConfig(
            serverUrl = "https://music.myhome.local:4533/",
            username = "rishon",
            password = "secret-password",
            enabled = true
        )
        val auth = NavidromeProvider.buildAuthParams(cfg.username, cfg.password, salt = "saltsalt")
        assertEquals("saltsalt", auth["s"])
        assertEquals(NavidromeProvider.md5Hex("secret-passwordsaltsalt"), auth["t"])
        assertEquals("json", auth["f"])

        val searchJson = JSONObject(
            """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "searchResult3": {
                  "song": [
                    {
                      "id": "song-101",
                      "title": "Nardis",
                      "artist": "Bill Evans Trio",
                      "album": "Sunday at the Village Vanguard",
                      "albumId": "alb-10",
                      "duration": 348,
                      "suffix": "flac",
                      "bitDepth": 24,
                      "samplingRate": 96000,
                      "track": 4,
                      "year": 1961,
                      "coverArt": "cov-10",
                      "replayGain": {
                        "trackGain": -5.4,
                        "albumGain": -4.8,
                        "trackPeak": 0.92,
                        "albumPeak": 0.96
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val tracks = NavidromeProvider.parseSearch3Response(searchJson, cfg)
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals("nd_song-101", track.id)
        assertEquals(SourceType.NAVIDROME, track.sourceType)
        assertEquals("24-BIT · 96 KHZ FLAC", track.codecLabel)
        assertEquals("nd://song/song-101", track.mediaUri)
        assertEquals("nd-art://cov-10", track.artworkUri)
        assertFalse(track.mediaUri.contains("secret-password"))
        assertFalse(track.mediaUri.contains("t="))
        assertEquals(-5.4f, track.replayGain?.trackGainDb ?: 0f, 0.01f)
        assertEquals(-4.8f, track.replayGain?.albumGainDb ?: 0f, 0.01f)

        val signingProvider = NavidromeProvider(configProvider = { cfg })
        val resolvedStream = runBlocking { signingProvider.resolveStreamUri(track) }.orEmpty()
        assertTrue(resolvedStream.contains("/rest/stream.view"))
        assertTrue(resolvedStream.contains("id=song-101"))
        val resolvedArt = signingProvider.resolveCoverArtUrl(track.artworkUri).orEmpty()
        assertTrue(resolvedArt.contains("/rest/getCoverArt.view"))
        assertTrue(resolvedArt.contains("id=cov-10"))

        val badAuthProvider = NavidromeProvider(
            httpClient = mockHttpClient { req ->
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"subsonic-response":{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            },
            configProvider = { cfg }
        )
        val pingRes = runBlocking { badAuthProvider.pingServer(cfg) }
        assertTrue(pingRes.isFailure)
        assertTrue(pingRes.exceptionOrNull()?.message?.contains("Wrong username or password") == true)

        val unconfigured = runBlocking { badAuthProvider.searchWithResult("evans") }
        assertTrue(unconfigured.tracks.isEmpty())
    }

    @Test
    fun replayGainParsesFlacVorbisId3TxxxOggOpusAndAppliesPeakLimiting() {
        val flacBytes = buildFlacVorbisSample(
            comments = listOf(
                "REPLAYGAIN_TRACK_GAIN=-6.50 dB",
                "REPLAYGAIN_ALBUM_GAIN=-5.20 dB",
                "REPLAYGAIN_TRACK_PEAK=0.95",
                "REPLAYGAIN_ALBUM_PEAK=0.98"
            )
        )
        val flacRg = ReplayGainTagParser.parseFromBytes(flacBytes)
        assertNotNull(flacRg)
        assertEquals(-6.50f, flacRg!!.trackGainDb ?: 0f, 0.01f)
        assertEquals(-5.20f, flacRg.albumGainDb ?: 0f, 0.01f)
        assertEquals(0.95f, flacRg.trackPeak, 0.01f)

        val id3Bytes = buildId3v23TxxxSample("REPLAYGAIN_TRACK_GAIN", "-4.25 dB")
        val id3Rg = ReplayGainTagParser.parseFromBytes(id3Bytes)
        assertNotNull(id3Rg)
        assertEquals(-4.25f, id3Rg!!.trackGainDb ?: 0f, 0.01f)

        val opusBytes = ("OggS" + "\u0000".repeat(16) + "R128_TRACK_GAIN=-1024\n")
            .toByteArray(Charsets.ISO_8859_1)
        val opusRg = ReplayGainTagParser.parseFromBytes(opusBytes)
        assertNotNull(opusRg)
        // -1024 / 256 + 5.0 = 1.0 dB
        assertEquals(1.0f, opusRg!!.trackGainDb ?: 0f, 0.01f)

        assertEquals(1.0f, ReplayGainTagParser.computeScalar(flacRg, ReplayGainMode.OFF), 0.001f)
        val trackScalar = ReplayGainTagParser.computeScalar(flacRg, ReplayGainMode.TRACK)
        assertEquals(0.473f, trackScalar, 0.01f)

        // Peak limiting must cap positive gain so linearScalar * peak <= 0.99f
        val hotInfo = ReplayGainInfo(trackGainDb = 6.0f, trackPeak = 0.90f)
        val limited = ReplayGainTagParser.computeScalar(hotInfo, ReplayGainMode.TRACK)
        assertTrue(limited * 0.90f <= 0.991f)
    }

    private fun buildFlacVorbisSample(comments: List<String>): ByteArray {
        val commentBuf = ByteArrayOutputStream()
        commentBuf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array()) // vendor length 0
        commentBuf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(comments.size).array())
        comments.forEach { c ->
            val raw = c.toByteArray(Charsets.UTF_8)
            commentBuf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(raw.size).array())
            commentBuf.write(raw)
        }
        val payload = commentBuf.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        // Last metadata block (0x80) | blockType 4 (VORBIS_COMMENT)
        out.write(0x84)
        out.write((payload.size shr 16) and 0xFF)
        out.write((payload.size shr 8) and 0xFF)
        out.write(payload.size and 0xFF)
        out.write(payload)
        return out.toByteArray()
    }

    private fun buildId3v23TxxxSample(description: String, value: String): ByteArray {
        val payload = ByteArrayOutputStream()
        payload.write(3) // UTF-8
        payload.write(description.toByteArray(Charsets.UTF_8))
        payload.write(0)
        payload.write(value.toByteArray(Charsets.UTF_8))
        val framePayload = payload.toByteArray()

        val frame = ByteArrayOutputStream()
        frame.write("TXXX".toByteArray(Charsets.US_ASCII))
        frame.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(framePayload.size).array())
        frame.write(byteArrayOf(0, 0))
        frame.write(framePayload)
        val tagBody = frame.toByteArray()

        val tagSize = tagBody.size
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 0, 0)) // v2.3, no flags
        out.write(
            byteArrayOf(
                ((tagSize shr 21) and 0x7F).toByte(),
                ((tagSize shr 14) and 0x7F).toByte(),
                ((tagSize shr 7) and 0x7F).toByte(),
                (tagSize and 0x7F).toByte()
            )
        )
        out.write(tagBody)
        return out.toByteArray()
    }

    @Test
    fun ytmCachesSearchQueriesRadioRemembersHealthyMirrorAndArchiveRespectsMaxItems() {
        val ytmHits = java.util.concurrent.atomic.AtomicInteger(0)
        val ytmJson = """
            {
              "contents": {
                "musicResponsiveListItemRenderer": {
                  "playlistItemData": {"videoId": "vid123"},
                  "flexColumns": [
                    {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Waltz for Debby"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Bill Evans • 6:52"}]}}}
                  ]
                }
              }
            }
        """.trimIndent()
        val ytmProvider = YouTubeMusicProvider(
            httpClient = mockHttpClient { req ->
                ytmHits.incrementAndGet()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ytmJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        )
        val firstYtm = runBlocking { ytmProvider.search("bill evans") }
        val secondYtm = runBlocking { ytmProvider.search("  BILL EVANS ") }
        assertEquals(1, firstYtm.size)
        assertEquals("Waltz for Debby", firstYtm.single().title)
        assertEquals(firstYtm, secondYtm)
        assertEquals(1, ytmHits.get())

        val radioHostsCalled = java.util.concurrent.CopyOnWriteArrayList<String>()
        val radioJson = """
            [
              {
                "stationuuid": "st-1",
                "name": "FIP FLAC",
                "url_resolved": "https://stream.example.org/fip.flac",
                "codec": "FLAC",
                "bitrate": 1411,
                "country": "France",
                "tags": "jazz,eclectic"
              }
            ]
        """.trimIndent()
        val radioProvider = RadioBrowserProvider(
            httpClient = mockHttpClient { req ->
                radioHostsCalled.add(req.url.host)
                if (req.url.host == "de1.api.radio-browser.info") {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(503)
                        .message("Service Unavailable")
                        .body("[]".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(radioJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
        )
        val radioFirst = runBlocking { radioProvider.searchWithResult("fip") }
        assertEquals(1, radioFirst.tracks.size)
        assertEquals(listOf("de1.api.radio-browser.info", "fr1.api.radio-browser.info"), radioHostsCalled)

        radioHostsCalled.clear()
        val radioSecond = runBlocking { radioProvider.searchWithResult("jazz") }
        assertEquals(1, radioSecond.tracks.size)
        // Must jump straight to healthy mirror without stalling on failed de1 mirror first
        assertEquals(listOf("fr1.api.radio-browser.info"), radioHostsCalled)

        val archiveSearchUrls = java.util.concurrent.CopyOnWriteArrayList<String>()
        val archiveProvider = ArchiveOrgProvider(
            httpClient = mockHttpClient { req ->
                val url = req.url.toString()
                if (url.contains("advancedsearch.php")) {
                    archiveSearchUrls.add(url)
                    val docsJson = """{"response":{"docs":[{"identifier":"ia_jazz_1","title":"Jazz Live","creator":"Quartet","year":"1961"}]}}"""
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(docsJson.toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    val metaJson = """{"server":"archive.org","dir":"/download/ia_jazz_1","metadata":{"title":"Jazz Live","creator":"Quartet"},"files":[{"name":"01_track.flac","format":"24bit Flac","title":"Opening","length":"180"}]}"""
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(metaJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
        )
        runBlocking { archiveProvider.search("miles", maxItems = 4) }
        runBlocking { archiveProvider.search("miles", maxItems = 8) }
        assertTrue(archiveSearchUrls.any { it.contains("rows=4") })
        assertTrue(archiveSearchUrls.any { it.contains("rows=8") })
    }
}
