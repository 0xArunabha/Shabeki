package com.shabeki.player

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.GutendexProvider
import com.shabeki.player.data.source.HotChartsProvider
import com.shabeki.player.data.source.ModernBooksProvider
import com.shabeki.player.data.source.RadioBrowserProvider
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class HotChartsProviderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun jsonResponse(req: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private fun clientWithHandler(handler: (Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    private fun buildProvider(cacheFile: File, client: OkHttpClient): HotChartsProvider =
        HotChartsProvider(
            cacheFile = cacheFile,
            httpClient = client,
            ytmProvider = YouTubeMusicProvider(client),
            radioBrowserProvider = RadioBrowserProvider(client),
            archiveOrgProvider = ArchiveOrgProvider(client),
            archiveBooksProvider = ArchiveBooksProvider(client),
            modernBooksProvider = ModernBooksProvider(client),
            gutendexProvider = GutendexProvider(client)
        )

    @Test
    fun parseListenBrainzWeeklyAndAppleIndiaRssJsonMapsTracksCleanly() {
        val lbJson = JSONObject(
            """
            {
              "payload": {
                "recordings": [
                  {
                    "recording_mbid": "mbid-001",
                    "caa_release_mbid": "rel-caa-999",
                    "track_name": "Nights",
                    "artist_name": "Frank Ocean",
                    "release_name": "Blonde",
                    "listen_count": 4820
                  },
                  {
                    "recording_mbid": "mbid-002",
                    "release_mbid": "rel-plain-777",
                    "track_name": "Bheja",
                    "artist_name": "Anupam Roy",
                    "release_name": "Chotushkone",
                    "listen_count": 1240
                  },
                  {
                    "recording_mbid": "",
                    "track_name": "   ",
                    "artist_name": "Skip"
                  }
                ]
              }
            }
            """.trimIndent()
        )
        val lbTracks = HotChartsProvider.parseListenBrainzWeeklyJson(lbJson)
        assertEquals(2, lbTracks.size)
        assertEquals("lb_mbid-001", lbTracks[0].id)
        assertEquals("Nights", lbTracks[0].title)
        assertEquals("Frank Ocean", lbTracks[0].artist)
        assertEquals("Blonde", lbTracks[0].album)
        assertEquals("4820 plays", lbTracks[0].codecLabel)
        assertEquals("https://coverartarchive.org/release/rel-caa-999/front-250", lbTracks[0].artworkUri)
        assertEquals("lb_mbid-002", lbTracks[1].id)
        assertEquals("https://coverartarchive.org/release/rel-plain-777/front-250", lbTracks[1].artworkUri)

        val appleJson = JSONObject(
            """
            {
              "feed": {
                "results": [
                  {
                    "id": "173001",
                    "name": "Bheja",
                    "artistName": "Anupam Roy",
                    "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg"
                  }
                ]
              }
            }
            """.trimIndent()
        )
        val appleTracks = HotChartsProvider.parseAppleMusicRssJson(appleJson)
        assertEquals(1, appleTracks.size)
        assertEquals("am_in_173001", appleTracks.first().id)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/1000x1000bb.jpg", appleTracks.first().artworkUri)
    }

    @Test
    fun personalHotComputesOfflineTrackPlayCountsAndRecentBooks() {
        val now = 1_750_000_000_000L
        val known = Track(
            id = "loc_1",
            title = "Amar Bhitor Bahire",
            artist = "Sanjeeb Chowdhury",
            album = "Dolchut",
            catalogNumber = "C01",
            sideCode = "A1",
            durationMs = 240_000L,
            sourceType = SourceType.LOCAL,
            mediaUri = "content://media/1"
        )
        val logs = listOf(
            ListeningLogEntry(1L, "loc_1", "Amar Bhitor Bahire", "Sanjeeb Chowdhury", "Dolchut", "C01", SourceType.LOCAL, "FLAC", now - 2_000L, 180_000L),
            ListeningLogEntry(2L, "loc_1", "Amar Bhitor Bahire", "Sanjeeb Chowdhury", "Dolchut", "C01", SourceType.LOCAL, "FLAC", now - 1_000L, 180_000L),
            ListeningLogEntry(3L, "ytm_2", "Kotha Koiyo Na", "Erfan", "Single", "Y02", SourceType.YTM, "YTM", now - 500L, 200_000L)
        )
        val trackShelf = HotChartsProvider.computePersonalHotTracks(logs, listOf(known), nowMs = now)
        assertEquals(2, trackShelf.items.size)
        assertEquals(1, trackShelf.items[0].rank)
        assertEquals("loc_1", trackShelf.items[0].item.id)
        assertEquals(2, trackShelf.items[1].rank)
        assertEquals("ytm_2", trackShelf.items[1].item.id)

        val bOld = BookItem("b1", null, "Old Read", "Author A", BookMediaType.EBOOK)
        val bRecent = BookItem("b2", null, "Feluda Samagra", "Satyajit Ray", BookMediaType.EBOOK)
        val bUnread = BookItem("b3", null, "Never Opened", "Author C", BookMediaType.EBOOK)
        val progress = mapOf(
            "b1" to BookProgress("b1", updatedAtMs = now - 60L * 24 * 60 * 60 * 1000L),
            "b2" to BookProgress("b2", updatedAtMs = now - 3_600_000L)
        )
        val bookShelf = HotChartsProvider.computePersonalHotBooks(listOf(bOld, bUnread, bRecent), progress, nowMs = now)
        assertEquals(2, bookShelf.items.size)
        assertEquals("b2", bookShelf.items[0].item.id)
        assertEquals("b1", bookShelf.items[1].item.id)
    }

    @Test
    fun diskCachePersistsAcrossRestartsAndFailsSilentlyWhenOffline() {
        val cacheFile = File(tempFolder.newFolder(), "hot_charts_cache_v1.json")
        val remoteHits = AtomicInteger(0)

        val lbPayload = """
            {
              "payload": {
                "recordings": [
                  {
                    "recording_mbid": "cached-01",
                    "track_name": "Nights in White Satin",
                    "artist_name": "The Moody Blues",
                    "release_name": "Days of Future Passed",
                    "listen_count": 900
                  }
                ]
              }
            }
        """.trimIndent()
        val applePayload = """
            {
              "feed": {
                "results": [
                  {
                    "id": "in-01",
                    "name": "Tumi Jake Bhalobasho",
                    "artistName": "Iman Chakraborty",
                    "artworkUrl100": "https://example.com/100x100bb.jpg"
                  }
                ]
              }
            }
        """.trimIndent()

        val onlineClient = clientWithHandler { req ->
            remoteHits.incrementAndGet()
            val url = req.url.toString()
            when {
                url.contains("listenbrainz.org") -> jsonResponse(req, 200, lbPayload)
                url.contains("marketingtools.apple.com") -> jsonResponse(req, 200, applePayload)
                else -> jsonResponse(req, 200, "{}")
            }
        }

        val warmProvider = buildProvider(cacheFile, onlineClient)
        val loaded = runBlocking {
            warmProvider.loadHotMainstream(
                chipInterest = null,
                tastes = TastePreferences(selectedIds = setOf("r_news")),
                forceRefresh = false
            )
        }
        assertEquals(2, loaded.items.size)
        assertTrue(cacheFile.exists())

        // Recreate provider offline (all requests fail 500) -> warmFromDisk restores & TTL serves cached shelf without failing
        val offlineHits = AtomicInteger(0)
        val offlineClient = clientWithHandler { req ->
            offlineHits.incrementAndGet()
            jsonResponse(req, 500, "{}")
        }
        val coldProvider = buildProvider(cacheFile, offlineClient)
        runBlocking { coldProvider.warmFromDisk() }
        val warmed = coldProvider.getCachedMainstreamShelf("for_you")
        assertNotNull(warmed)
        assertEquals(2, warmed!!.items.size)

        val servedWithinTtl = runBlocking {
            coldProvider.loadHotMainstream(
                chipInterest = null,
                tastes = TastePreferences(selectedIds = setOf("r_news")),
                forceRefresh = false
            )
        }
        assertEquals(2, servedWithinTtl.items.size)
        assertEquals(0, offlineHits.get())

        // Empty uncached shelf returns empty list silently when network returns 500
        val emptyOnError = runBlocking {
            coldProvider.loadHotHiRes(chipInterest = null, forceRefresh = true)
        }
        assertTrue(emptyOnError.items.isEmpty())

        // clearCache wipes both memory and disk file
        runBlocking { coldProvider.clearCache() }
        assertNull(coldProvider.getCachedMainstreamShelf("for_you"))
        assertFalse(cacheFile.exists())
    }

    @Test
    fun personalHotSkipsOrphanNonYtmLogsAndBookCachePreservesMetadata() {
        val now = 1_750_000_000_000L
        val logs = listOf(
            ListeningLogEntry(1L, "loc_deleted", "Deleted File", "Local", "Alb", "C1", SourceType.LOCAL, "FLAC", now - 500L, 120_000L),
            ListeningLogEntry(2L, "rb_gone", "Offline Radio", "Country", "FM", "R1", SourceType.RADIO, "MP3", now - 400L, 120_000L),
            ListeningLogEntry(3L, "ytm_alive", "Resolvable Track", "Artist", "Single", "Y1", SourceType.YTM, "YTM", now - 300L, 180_000L)
        )
        val filtered = HotChartsProvider.computePersonalHotTracks(logs, knownTracks = emptyList(), nowMs = now)
        assertEquals(1, filtered.items.size)
        assertEquals("ytm_alive", filtered.items.first().item.id)

        // Verify disk round-trip preserves Archive audiobook metadata fields
        val cacheDir = tempFolder.newFolder()
        val cacheFile = File(cacheDir, "hot_charts_cache_v1.json")
        val archiveSearchPayload = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "feluda_librivox_test",
                    "title": "Sonar Kella",
                    "creator": "Satyajit Ray",
                    "language": "Bengali",
                    "year": "1971"
                  }
                ]
              }
            }
        """.trimIndent()
        val archiveMetaPayload = """
            {
              "metadata": {
                "identifier": "feluda_librivox_test",
                "title": "Sonar Kella",
                "creator": "Satyajit Ray",
                "reader": "Reader Name",
                "runtime": "2h 15m"
              },
              "files": [
                {"name": "ch01_128kb.mp3", "format": "128Kbps MP3", "title": "Ch 1", "length": "3600", "size": "1024000"}
              ]
            }
        """.trimIndent()
        val onlineClient = clientWithHandler { req ->
            val u = req.url.toString()
            when {
                u.contains("advancedsearch.php") -> jsonResponse(req, 200, archiveSearchPayload)
                u.contains("archive.org/metadata/") -> jsonResponse(req, 200, archiveMetaPayload)
                else -> jsonResponse(req, 200, "{}")
            }
        }
        val warmProvider = buildProvider(cacheFile, onlineClient)
        val fetched = runBlocking {
            warmProvider.loadHotAudiobooks(
                chipInterest = null,
                tastes = TastePreferences(selectedIds = setOf("b_classics")),
                forceRefresh = false
            )
        }
        assertEquals(1, fetched.items.size)

        val offlineProvider = buildProvider(cacheFile, clientWithHandler { jsonResponse(it, 500, "{}") })
        runBlocking { offlineProvider.warmFromDisk() }
        val cached = offlineProvider.getCachedAudiobooksShelf("for_you")
        assertNotNull(cached)
        val restored = cached!!.items.first().item
        assertEquals("archive", restored.sourceId)
        assertEquals("Archive.org", restored.sourceName)
        assertTrue(restored.totalDurationMs > 0L)
        assertEquals("Reader Name", restored.narrator)
    }

    @Test
    fun tasteInterestIncludesPopAndExpandedMusicGenres() {
        val musicTastes = TasteInterest.byGroup(TasteGroup.MUSIC)
        val ids = musicTastes.map { it.id }.toSet()
        assertTrue("m_pop" in ids)
        assertEquals("Pop", TasteInterest.MUSIC_POP.label)
        assertTrue("m_hiphop" in ids)
        assertTrue("m_electronic" in ids)
        assertTrue("m_folk" in ids)
        assertTrue("m_blues" in ids)
        assertTrue("m_metal" in ids)
        assertTrue("m_bollywood" in ids)
        assertTrue("m_kpop" in ids)
        assertTrue("m_bn" in ids)
        assertTrue("m_jazz" in ids)
    }

    @Test
    fun loadTop50PlaylistsParsesChartsAndCachesAcrossRestarts() {
        val cacheFile = tempFolder.newFile("top50_cache.json")
        val itunesEntry = { idx: Int, title: String, artist: String ->
            """
            {
              "im:name": {"label": "$title #$idx"},
              "im:artist": {"label": "$artist"},
              "im:collection": {"im:name": {"label": "Album $idx"}},
              "im:image": [{"label": "https://example.com/${title}_170x170bb.jpg"}],
              "id": {"attributes": {"im:id": "id_${title}_$idx"}}
            }
            """.trimIndent()
        }
        val itunesFeed = { prefix: String, artist: String ->
            val entries = (1..5).joinToString(",") { i -> itunesEntry(i, prefix, artist) }
            """{"feed":{"entry":[$entries]}}"""
        }
        val lbPayload = """
            {
              "payload": {
                "recordings": [
                  {"recording_name": "Global Anthem", "artist_name": "World Artist", "release_name": "Atlas"}
                ]
              }
            }
        """.trimIndent()

        val client = clientWithHandler { req ->
            val url = req.url.toString()
            when {
                "api.listenbrainz.org" in url -> jsonResponse(req, 200, lbPayload)
                "itunes.apple.com/in/" in url -> jsonResponse(req, 200, itunesFeed("IndiaSong", "Arijit Singh"))
                "itunes.apple.com/us/rss/topsongs/limit=50/genre=14/" in url -> jsonResponse(req, 200, itunesFeed("PopHit", "Dua Lipa"))
                "itunes.apple.com/us/" in url -> jsonResponse(req, 200, itunesFeed("USASong", "Taylor Swift"))
                "itunes.apple.com/gb/" in url -> jsonResponse(req, 200, itunesFeed("UKSong", "Olivia Dean"))
                "itunes.apple.com/jp/" in url -> jsonResponse(req, 200, itunesFeed("JPSong", "Kenshi Yonezu"))
                else -> jsonResponse(req, 404, "{}")
            }
        }

        val tastes = TastePreferences(selectedIds = setOf("m_pop", "m_bn"))
        val provider = buildProvider(cacheFile, client)
        val playlists = runBlocking { provider.loadTop50Playlists(tastes = tastes, forceRefresh = true) }

        assertEquals(6, playlists.size)
        assertEquals("top50_in", playlists.first().id)
        val popPlaylist = playlists.first { it.id == "top50_pop" }
        assertEquals(5, popPlaylist.tracks.size)
        assertTrue(popPlaylist.tracks.first().mediaUri.startsWith("ytmsearch://resolve?q="))
        assertTrue(popPlaylist.tracks.first().artworkUri?.contains("1000x1000bb") == true)

        val offlineProvider = buildProvider(cacheFile, clientWithHandler { jsonResponse(it, 500, "{}") })
        runBlocking { offlineProvider.warmFromDisk() }
        val restored = offlineProvider.getCachedTop50Playlists(tastes)
        assertEquals(6, restored.size)
        assertEquals("India Top 50", restored.first().title)
    }

    @Test
    fun loadHotMainstreamTailorsRecommendationsToPickedMusicTastes() {
        val cacheFile = tempFolder.newFile("taste_mainstream_cache.json")
        val ytmRenderer = { vid: String, title: String, artist: String ->
            """
            {
              "musicResponsiveListItemRenderer": {
                "playlistItemData": {"videoId": "$vid"},
                "flexColumns": [
                  {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$title"}]}}},
                  {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "$artist • Song • 3:20"}]}}}
                ],
                "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/$vid.jpg", "width": 544, "height": 544}]}}}
              }
            }
            """.trimIndent()
        }
        val wrapYtm = { itemJson: String ->
            """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[$itemJson]}}]}}}}]}}}"""
        }

        val ytmCalls = AtomicInteger(0)
        val client = clientWithHandler { req ->
            if ("youtubei/v1/search" in req.url.toString()) {
                ytmCalls.incrementAndGet()
                val buf = Buffer()
                req.body?.writeTo(buf)
                val body = buf.readUtf8().lowercase()
                when {
                    "pop" in body -> jsonResponse(req, 200, wrapYtm(ytmRenderer("vidPop1", "Midnight Neon Pop", "Pop Star")))
                    "jazz" in body -> jsonResponse(req, 200, wrapYtm(ytmRenderer("vidJazz1", "Velvet Blue Note", "Miles Trio")))
                    else -> jsonResponse(req, 200, wrapYtm(ytmRenderer("vidOther", "Other Track", "Other Artist")))
                }
            } else {
                jsonResponse(req, 404, "{}")
            }
        }

        val popAndJazz = TastePreferences(selectedIds = setOf("m_pop", "m_jazz"))
        val rockOnly = TastePreferences(selectedIds = setOf("m_rock"))
        val provider = buildProvider(cacheFile, client)

        val shelf = runBlocking {
            provider.loadHotMainstream(chipInterest = null, tastes = popAndJazz, forceRefresh = true)
        }

        assertEquals(2, ytmCalls.get())
        assertEquals("For your taste", shelf.title)
        assertEquals(listOf("Midnight Neon Pop", "Velvet Blue Note"), shelf.items.map { it.item.title })
        assertNotNull(provider.getCachedMainstreamShelf("for_you", popAndJazz))
        assertNull(provider.getCachedMainstreamShelf("for_you", rockOnly))
    }
}
