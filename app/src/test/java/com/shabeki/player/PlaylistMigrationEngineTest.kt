package com.shabeki.player

import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.db.PlaylistEntity
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.MigrationSource
import com.shabeki.player.data.model.MigratedTrackCandidate
import com.shabeki.player.data.model.ParsedExternalPlaylist
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.PlaylistMigrationEngine
import com.shabeki.player.data.source.PlaylistShareCodec
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistMigrationEngineTest {

    private fun stubClient(handler: (url: String, body: String) -> Pair<Int, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val reqBody = req.body?.let { body ->
                Buffer().apply { body.writeTo(this) }.readUtf8()
            }.orEmpty()
            val (code, text) = handler(req.url.toString(), reqBody)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(text.toResponseBody("text/plain; charset=utf-8".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun parsesSpotifyEmbedNextDataHtmlCleanly() {
        val embedHtml = """
            <html><head></head><body>
            <script id="__NEXT_DATA__" type="application/json">{
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "title": "Late Night Vinyl",
                        "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/cover.jpg" }] },
                        "trackList": [
                          { "title": "Blue in Green", "subtitle": "Miles Davis", "duration": 327000 },
                          { "title": "Aja", "subtitle": "Steely Dan", "duration": 479000 }
                        ]
                      }
                    }
                  }
                }
              }
            }</script>
            </body></html>
        """.trimIndent()

        val client = stubClient { url, _ ->
            assertEquals("https://open.spotify.com/embed/playlist/37i9dQZF1DX4", url)
            200 to embedHtml
        }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val result = runBlocking {
            engine.readPlaylistFromLink("https://open.spotify.com/playlist/37i9dQZF1DX4?si=abc")
        }.getOrThrow()

        assertEquals(1, result.size)
        val pl = result.first()
        assertEquals("Late Night Vinyl", pl.name)
        assertEquals(MigrationSource.SPOTIFY, pl.source)
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DX4", pl.sourceUrl)
        assertEquals(2, pl.candidates.size)
        assertEquals("Blue in Green", pl.candidates[0].title)
        assertEquals("Miles Davis", pl.candidates[0].artist)
        assertEquals(327_000L, pl.candidates[0].durationMs)
    }

    @Test
    fun parsesAppleMusicSerializedServerDataAndJsonLdFallback() {
        val serializedHtml = """
            <html><head>
            <script type="application/json" id="serialized-server-data">{
              "data": {
                "pageTitle": "Monsoon Jazz - Apple Music",
                "sections": [{
                  "items": [
                    {
                      "title": "Nardis",
                      "artistName": "Bill Evans",
                      "duration": 350000,
                      "tertiaryLinks": [{ "title": "Explorations" }],
                      "artwork": { "dictionary": { "url": "https://is1-ssl.mzstatic.com/{w}x{h}bb.{f}" } },
                      "impressionMetrics": { "fields": { "kind": "song", "name": "Nardis" } }
                    }
                  ]
                }]
              }
            }</script>
            </head></html>
        """.trimIndent()

        val rich = PlaylistMigrationEngine.parseAppleMusicHtml(
            serializedHtml,
            "https://music.apple.com/us/playlist/monsoon-jazz/pl.123"
        )
        assertEquals("Monsoon Jazz", rich.name)
        assertEquals(MigrationSource.APPLE_MUSIC, rich.source)
        assertEquals(1, rich.candidates.size)
        assertEquals("Nardis", rich.candidates[0].title)
        assertEquals("Bill Evans", rich.candidates[0].artist)
        assertEquals("Explorations", rich.candidates[0].album)
        assertEquals("https://is1-ssl.mzstatic.com/1000x1000bb.jpg", rich.candidates[0].artworkUri)

        val ldHtml = """
            <html><head>
            <script id="schema:music-playlist" type="application/ld+json">{
              "name": "Morning Tea",
              "track": [
                { "name": "Autumn Leaves", "byArtist": { "name": "Chet Baker" }, "duration": "PT4M15S" }
              ]
            }</script>
            </head></html>
        """.trimIndent()
        val ld = PlaylistMigrationEngine.parseAppleMusicHtml(
            ldHtml,
            "https://music.apple.com/us/playlist/morning-tea/pl.456"
        )
        assertEquals("Morning Tea", ld.name)
        assertEquals(1, ld.candidates.size)
        assertEquals("Autumn Leaves", ld.candidates[0].title)
        assertEquals("Chet Baker", ld.candidates[0].artist)
        assertEquals(255_000L, ld.candidates[0].durationMs)
    }

    @Test
    fun parsesDeezerPlaylistWithPagination() {
        val page1 = JSONObject().apply {
            put("title", "Paris Cafe")
            put("tracks", JSONObject().apply {
                put("data", JSONArray().apply {
                    put(JSONObject().apply {
                        put("title", "La Vie En Rose")
                        put("duration", 200)
                        put("artist", JSONObject().put("name", "Edith Piaf"))
                        put("album", JSONObject().put("title", "Chansons").put("cover_medium", "https://cdn.deezer.com/p1.jpg"))
                    })
                })
                put("next", "https://api.deezer.com/playlist/99/tracks?index=1")
            })
        }
        val page2 = JSONObject().apply {
            put("data", JSONArray().apply {
                put(JSONObject().apply {
                    put("title", "Ne Me Quitte Pas")
                    put("duration", 230)
                    put("artist", JSONObject().put("name", "Jacques Brel"))
                    put("album", JSONObject().put("title", "Olympia"))
                })
            })
        }

        val client = stubClient { url, _ ->
            when {
                url == "https://api.deezer.com/playlist/99" -> 200 to page1.toString()
                url == "https://api.deezer.com/playlist/99/tracks?index=1" -> 200 to page2.toString()
                else -> 404 to "{}"
            }
        }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val pl = runBlocking {
            engine.readPlaylistFromLink("https://www.deezer.com/en/playlist/99")
        }.getOrThrow().first()

        assertEquals("Paris Cafe", pl.name)
        assertEquals(MigrationSource.DEEZER, pl.source)
        assertEquals(2, pl.candidates.size)
        assertEquals("La Vie En Rose", pl.candidates[0].title)
        assertEquals(200_000L, pl.candidates[0].durationMs)
        assertEquals("Jacques Brel", pl.candidates[1].artist)
    }

    @Test
    fun parsesSoundCloudHydrationAndHydratesMissingTrackIds() {
        val html = """
            <html><script>window.__sc_hydration = [
              {"hydratable":"apiClient","data":{"id":"sc_client_42"}},
              {"hydratable":"playlist","data":{
                "title":"Lo-Fi Tape Deck",
                "user":{"username":"Curator"},
                "tracks":[
                  {"id":1,"title":"Rainy Window","duration":125000,"user":{"username":"Jinsang"},"artwork_url":"https://i1.sndcdn.com/art-large.jpg"},
                  {"id":202}
                ]
              }}
            ];</script></html>
        """.trimIndent()
        val apiTracks = JSONArray().apply {
            put(JSONObject().apply {
                put("id", 202)
                put("title", "Midnight Ramen")
                put("duration", 140000)
                put("user", JSONObject().put("username", "Nujabes"))
            })
        }

        val client = stubClient { url, _ ->
            when {
                url == "https://soundcloud.com/curator/sets/lofi-tape" -> 200 to html
                url == "https://api-v2.soundcloud.com/tracks?ids=202&client_id=sc_client_42" -> 200 to apiTracks.toString()
                else -> 404 to ""
            }
        }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val pl = runBlocking {
            engine.readPlaylistFromLink("https://soundcloud.com/curator/sets/lofi-tape")
        }.getOrThrow().first()

        assertEquals("Lo-Fi Tape Deck", pl.name)
        assertEquals(MigrationSource.SOUNDCLOUD, pl.source)
        assertEquals(2, pl.candidates.size)
        assertEquals("Rainy Window", pl.candidates[0].title)
        assertEquals("https://i1.sndcdn.com/art-t500x500.jpg", pl.candidates[0].artworkUri)
        assertEquals("Midnight Ramen", pl.candidates[1].title)
        assertEquals("Nujabes", pl.candidates[1].artist)
    }

    @Test
    fun readsTuneMyMusicMultiPlaylistCsvAndExportifyCsv() {
        val tuneMyMusicCsv = """
            Track name,Artist name,Album,Playlist name,Type,ISRC,Track ID
            "Song, With Comma",Artist One,Album A,Liked Songs,Track,ISRC1,sp1
            In a Sentimental Mood,Duke Ellington & John Coltrane,Impulse!,Late Jazz,Track,ISRC2,sp2
            So What,Miles Davis,Kind of Blue,Late Jazz,Track,ISRC3,sp3
        """.trimIndent()

        val client = stubClient { _, _ -> 404 to "" }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val groups = engine.readPlaylistsFromFile(tuneMyMusicCsv, "tunemymusic-export.csv").getOrThrow()

        assertEquals(2, groups.size)
        assertEquals("Liked Songs", groups[0].name)
        assertEquals("Song, With Comma", groups[0].candidates[0].title)
        assertEquals("Late Jazz", groups[1].name)
        assertEquals(2, groups[1].candidates.size)
        assertEquals(MigrationSource.CSV, groups[0].source)

        val exportifyCsv = """
            Track Name,Artist Name(s),Album Name,Duration (ms)
            "Clair de Lune","Claude Debussy","Suite bergamasque",312000
        """.trimIndent()
        val exportify = engine.readPlaylistsFromFile(exportifyCsv, "my_classics.csv").getOrThrow()
        assertEquals(1, exportify.size)
        assertEquals("my classics", exportify[0].name)
        assertEquals("Clair de Lune", exportify[0].candidates[0].title)
        assertEquals(312_000L, exportify[0].candidates[0].durationMs)
    }

    @Test
    fun readsM3uPlsAndPlainTextLists() {
        val client = stubClient { _, _ -> 404 to "" }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))

        val m3u = """
            #EXTM3U
            #EXTINF:245,Ryuichi Sakamoto - Merry Christmas Mr. Lawrence
            /Music/sakamoto.flac
            #EXTINF:198,Joe Hisaishi - Summer
            /Music/summer.mp3
        """.trimIndent()
        val m3uParsed = engine.readPlaylistsFromFile(m3u, "soundtracks.m3u8").getOrThrow().single()
        assertEquals("soundtracks", m3uParsed.name)
        assertEquals(MigrationSource.M3U, m3uParsed.source)
        assertEquals(2, m3uParsed.candidates.size)
        assertEquals("Merry Christmas Mr. Lawrence", m3uParsed.candidates[0].title)
        assertEquals("Ryuichi Sakamoto", m3uParsed.candidates[0].artist)
        assertEquals(245_000L, m3uParsed.candidates[0].durationMs)

        val pls = """
            [playlist]
            File1=/Music/river.mp3
            Title1=Nujabes - Luv(sic) Part 3
            Length1=310
            NumberOfEntries=1
        """.trimIndent()
        val plsParsed = engine.readPlaylistsFromFile(pls, "chill.pls").getOrThrow().single()
        assertEquals(MigrationSource.M3U, plsParsed.source)
        assertEquals(1, plsParsed.candidates.size)
        assertEquals("Luv(sic) Part 3", plsParsed.candidates[0].title)
        assertEquals("Nujabes", plsParsed.candidates[0].artist)

        val textParsed = engine.readPlaylistFromPlainText(
            """
            1. Bill Evans - Waltz for Debby
            Chet Baker — Almost Blue
            Take Five by Dave Brubeck
            """.trimIndent(),
            playlistName = "Night Walk"
        ).getOrThrow().single()
        assertEquals("Night Walk", textParsed.name)
        assertEquals(MigrationSource.TEXT, textParsed.source)
        assertEquals(3, textParsed.candidates.size)
        assertEquals("Waltz for Debby", textParsed.candidates[0].title)
        assertEquals("Bill Evans", textParsed.candidates[0].artist)
        assertEquals("Almost Blue", textParsed.candidates[1].title)
        assertEquals("Chet Baker", textParsed.candidates[1].artist)
        assertEquals("Take Five", textParsed.candidates[2].title)
        assertEquals("Dave Brubeck", textParsed.candidates[2].artist)
    }

    @Test
    fun matchesLocalLibraryFirstThenYtmSearchAndCollectsUnmatched() {
        val localTrack = Track(
            id = "loc_1",
            title = "So What",
            artist = "Miles Davis",
            album = "Kind of Blue",
            catalogNumber = "CAT-1",
            sideCode = "A1",
            durationMs = 545_000L,
            sourceType = SourceType.LOCAL,
            mediaUri = "/music/so_what.flac"
        )

        val client = stubClient { url, body ->
            if (url.contains("/youtubei/v1/search")) {
                val query = JSONObject(body).optString("query")
                if (query.contains("Nardis", ignoreCase = true)) {
                    val searchJson = JSONObject().apply {
                        put("contents", JSONObject().apply {
                            put("musicResponsiveListItemRenderer", JSONObject().apply {
                                put("playlistItemData", JSONObject().put("videoId", "vid_nardis_1"))
                                put("flexColumns", JSONArray().apply {
                                    put(JSONObject().put("musicResponsiveListItemFlexColumnRenderer",
                                        JSONObject().put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Nardis"))))
                                    ))
                                    put(JSONObject().put("musicResponsiveListItemFlexColumnRenderer",
                                        JSONObject().put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Bill Evans • Explorations • 5:50"))))
                                    ))
                                })
                            })
                        })
                    }
                    200 to searchJson.toString()
                } else {
                    200 to "{}"
                }
            } else {
                404 to "{}"
            }
        }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val parsed = ParsedExternalPlaylist(
            name = "Imported Mix",
            source = MigrationSource.SPOTIFY,
            sourceUrl = "https://open.spotify.com/playlist/xyz",
            candidates = listOf(
                MigratedTrackCandidate(title = "So What", artist = "Miles Davis"),
                MigratedTrackCandidate(title = "Nardis", artist = "Bill Evans"),
                MigratedTrackCandidate(title = "Completely Missing Track 999", artist = "Ghost Artist")
            )
        )

        val summary = runBlocking {
            engine.matchAndResolvePlaylist(
                parsed = parsed,
                localLibrary = listOf(localTrack),
                overrideName = "Custom Jazz Mix"
            )
        }

        assertEquals("Custom Jazz Mix", summary.playlistName)
        assertEquals(1, summary.matchedLocalCount)
        assertEquals(1, summary.matchedOnlineCount)
        assertEquals(2, summary.resolvedTracks.size)
        assertEquals("loc_1", summary.resolvedTracks[0].id)
        assertEquals("vid_nardis_1", summary.resolvedTracks[1].ytmVideoId)
        assertEquals(listOf("Completely Missing Track 999 - Ghost Artist"), summary.notFoundLines)
    }

    @Test
    fun playlistShareCodecCsvAndBackupProvenanceRoundTripCleanly() {
        val ytmTrack = Track(
            id = "ytm_abc123",
            title = "Blue Train",
            artist = "John Coltrane",
            album = "Blue Train",
            catalogNumber = "YTM",
            sideCode = "A1",
            durationMs = 240_000L,
            sourceType = SourceType.YTM,
            mediaUri = "ytm://abc123",
            ytmVideoId = "abc123"
        )
        val pl = ShabekiPlaylist(
            id = "pl_1",
            name = "My Favorites, Too",
            note = "",
            tracks = listOf(ytmTrack),
            sourcePlatform = "spotify",
            sourceUrl = "https://open.spotify.com/playlist/123",
            importBatchId = "batch_1",
            lastSyncedAtMs = 1_750_000_000_000L
        )
        assertTrue(pl.isImported)
        assertTrue(pl.canResync)
        assertEquals(240_000L, pl.totalDurationMs)

        val csv = PlaylistShareCodec.encodePlaylistCsv(pl)
        val client = stubClient { _, _ -> 404 to "" }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val parsedCsv = engine.readPlaylistsFromFile(csv, "my-favorites.csv").getOrThrow().single()
        assertEquals("My Favorites, Too", parsedCsv.name)
        assertEquals("abc123", parsedCsv.candidates.single().ytmVideoId)

        val resolvedFromCsv = runBlocking {
            engine.matchAndResolvePlaylist(parsedCsv, localLibrary = emptyList())
        }
        assertEquals(0, resolvedFromCsv.matchedLocalCount)
        assertEquals(1, resolvedFromCsv.matchedOnlineCount)
        assertEquals("abc123", resolvedFromCsv.resolvedTracks.single().ytmVideoId)

        val payload = ShabekiBackupPayload(
            playlists = listOf(
                PlaylistEntity(
                    id = "pl_1",
                    name = "Imported Jazz",
                    note = "",
                    createdAtMs = 100L,
                    updatedAtMs = 200L,
                    sourcePlatform = "spotify",
                    sourceUrl = "https://open.spotify.com/playlist/123",
                    importBatchId = "batch_1",
                    lastSyncedAtMs = 500L
                )
            ),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList()
        )
        val encoded = ShabekiBackupCodec.encode(payload, nowMs = 1_750_000_000_000L)
        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(1, decoded.playlists.size)
        val restoredPl = decoded.playlists.single()
        assertEquals("spotify", restoredPl.sourcePlatform)
        assertEquals("https://open.spotify.com/playlist/123", restoredPl.sourceUrl)
        assertEquals("batch_1", restoredPl.importBatchId)
        assertEquals(500L, restoredPl.lastSyncedAtMs)

        val jsonRoundTrip = PlaylistShareCodec.decodePlaylist(
            PlaylistShareCodec.encodePlaylist(pl, nowMs = 1_750_000_000_000L)
        ).getOrThrow().playlist
        assertEquals("spotify", jsonRoundTrip.sourcePlatform)
        assertEquals("https://open.spotify.com/playlist/123", jsonRoundTrip.sourceUrl)
        assertFalse(ShabekiPlaylist(id = "custom", name = "Custom").isImported)
        assertFalse(ShabekiPlaylist(id = "csv", name = "CSV", sourcePlatform = "csv").canResync)
    }

    @Test
    fun rejectsBinaryAndImageFilesWhenReadingPlaylistFile() {
        val client = stubClient { _, _ -> 404 to "" }
        val engine = PlaylistMigrationEngine(client, YouTubeMusicProvider(client))
        val byExtension = engine.readPlaylistsFromFile("some bytes", "cover.png")
        assertTrue(byExtension.isFailure)
        val byBinaryChars = engine.readPlaylistsFromFile("\uFFFDPNG\r\n\u001A\nIHDR\u0000\u0000", "unknown")
        assertTrue(byBinaryChars.isFailure)
    }
}
