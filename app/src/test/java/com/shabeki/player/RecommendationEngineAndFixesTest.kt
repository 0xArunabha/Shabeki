package com.shabeki.player

import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SkipSignal
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.GutendexProvider
import com.shabeki.player.data.source.HotChartsProvider
import com.shabeki.player.data.source.ModernBooksProvider
import com.shabeki.player.data.source.RadioBrowserProvider
import com.shabeki.player.data.source.RecommendationEngine
import com.shabeki.player.data.source.YouTubeMusicProvider
import com.shabeki.player.data.source.YtmGenreButton
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.exp
import kotlin.random.Random

class RecommendationEngineAndFixesTest {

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

    private fun sampleTrack(
        id: String,
        title: String = "Track $id",
        artist: String = "Artist $id",
        sourceType: SourceType = SourceType.YTM,
        ytmVideoId: String? = id.removePrefix("ytm_"),
        durationMs: Long = 200_000L
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album $id",
        catalogNumber = "C-$id",
        sideCode = "A1",
        durationMs = durationMs,
        sourceType = sourceType,
        mediaUri = if (sourceType == SourceType.YTM) "ytm://${ytmVideoId ?: id}" else "https://example.com/$id.flac",
        ytmVideoId = if (sourceType == SourceType.YTM) ytmVideoId else null
    )

    @Test
    fun defaultTastePreferencesExcludeRegionalBengaliBias() {
        val defaults = TastePreferences()
        assertFalse(TasteInterest.MUSIC_BENGALI.id in defaults.selectedIds)
        assertFalse(TasteInterest.BOOKS_BENGALI.id in defaults.selectedIds)
        assertFalse(defaults.hasBengaliPreference)
        assertFalse(defaults.prefersIndiaCharts)

        val ytmCalls = AtomicInteger(0)
        val appleCalls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                when {
                    url.contains("music.youtube.com") -> {
                        ytmCalls.incrementAndGet()
                        jsonResponse(chain.request(), 200, "{}")
                    }
                    url.contains("marketingtools.apple.com") -> {
                        appleCalls.incrementAndGet()
                        jsonResponse(chain.request(), 200, "{}")
                    }
                    url.contains("listenbrainz.org") -> jsonResponse(
                        chain.request(),
                        200,
                        """{"payload":{"recordings":[{"recording_mbid":"lb1","track_name":"So What","artist_name":"Miles Davis","release_name":"Kind of Blue","listen_count":1500}]}}"""
                    )
                    else -> jsonResponse(chain.request(), 200, "{}")
                }
            })
            .build()

        val provider = HotChartsProvider(
            cacheFile = File(tempFolder.newFolder(), "hot_v2.json"),
            httpClient = client,
            ytmProvider = YouTubeMusicProvider(client),
            radioBrowserProvider = RadioBrowserProvider(client),
            archiveOrgProvider = ArchiveOrgProvider(client),
            archiveBooksProvider = ArchiveBooksProvider(client),
            modernBooksProvider = ModernBooksProvider(client),
            gutendexProvider = GutendexProvider(client)
        )

        val noMusicTastes = TastePreferences(selectedIds = setOf("b_classics", "r_chill"))
        val globalShelf = runBlocking {
            provider.loadHotMainstream(chipInterest = null, tastes = noMusicTastes, forceRefresh = true)
        }
        assertEquals(0, ytmCalls.get())
        assertEquals(0, appleCalls.get())
        assertEquals(1, globalShelf.items.size)
        assertEquals("So What", globalShelf.items.first().item.title)

        val shelf = runBlocking {
            provider.loadHotMainstream(chipInterest = null, tastes = defaults, forceRefresh = true)
        }
        assertTrue(ytmCalls.get() > 0)
        assertEquals(0, appleCalls.get())
        assertEquals(1, shelf.items.size)
        assertEquals("So What", shelf.items.first().item.title)
    }

    @Test
    fun archiveOrgProviderRejectsBookReadingsAndTalksFromHiResMusic() {
        val searchJson = JSONObject(
            """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "spoken_book_reading_01",
                    "title": "The Brothers Karamazov - Book Reading",
                    "creator": "John Doe",
                    "collection": ["librivoxaudio", "audio_music"],
                    "subject": ["audiobook", "reading"],
                    "year": "2024"
                  },
                  {
                    "identifier": "dharma_talk_2025",
                    "title": "Evening Dharma Talk and Q&A",
                    "creator": "Speaker Name",
                    "collection": ["netlabels"],
                    "subject": ["lecture", "spoken word"],
                    "year": "2025"
                  },
                  {
                    "identifier": "jazz_trio_reading_fest_flac",
                    "title": "Midnight Quartet Live at Reading Festival",
                    "creator": "Midnight Quartet",
                    "collection": ["etree"],
                    "subject": ["jazz", "live concert"],
                    "year": "2024"
                  }
                ]
              }
            }
            """.trimIndent()
        )
        val docs = ArchiveOrgProvider.parseSearchDocs(searchJson)
        assertEquals(1, docs.size)
        assertEquals("jazz_trio_reading_fest_flac", docs.first().identifier)

        val doc = ArchiveOrgProvider.ArchiveSearchDoc(
            identifier = "concert_with_banter",
            title = "Live Trio",
            creator = "Trio",
            yearLabel = "2024"
        )
        val metaJson = JSONObject(
            """
            {
              "server": "ia800.us.archive.org",
              "dir": "/items/concert_with_banter",
              "metadata": {
                "title": "Live Trio Concert",
                "creator": "Trio",
                "collection": ["etree"],
                "subject": ["jazz"]
              },
              "files": [
                {"name": "01_tuning_stage_banter.flac", "format": "24bit Flac", "title": "Stage Banter", "length": "45"},
                {"name": "02_chapter_1_reading.flac", "format": "24bit Flac", "title": "Chapter 1", "length": "300"},
                {"name": "03_autumn_leaves.flac", "format": "24bit Flac", "title": "Autumn Leaves", "length": "420"}
              ]
            }
            """.trimIndent()
        )
        val tracks = ArchiveOrgProvider.parseArchiveMetadataJson(doc, metaJson)
        assertEquals(1, tracks.size)
        assertEquals("Autumn Leaves", tracks.first().title)
    }

    @Test
    fun skipThresholdAndMutedArtistLogicFollowMochyRules() {
        // Too brief (< 300ms): ignored
        assertFalse(RecommendationEngine.shouldRecordSkip(playedMs = 200L, trackDurationMs = 180_000L))
        // Short track (< 40s): ignored
        assertFalse(RecommendationEngine.shouldRecordSkip(playedMs = 5_000L, trackDurationMs = 30_000L))
        // Left early (< 30s AND < duration/2) on >= 40s track: recorded
        assertTrue(RecommendationEngine.shouldRecordSkip(playedMs = 8_000L, trackDurationMs = 200_000L))
        // Left early on unknown duration (<= 0): recorded
        assertTrue(RecommendationEngine.shouldRecordSkip(playedMs = 4_000L, trackDurationMs = 0L))
        // Listened >= 30s: not an early skip
        assertFalse(RecommendationEngine.shouldRecordSkip(playedMs = 35_000L, trackDurationMs = 200_000L))

        val now = 1_760_000_000_000L
        val skips = listOf(
            SkipSignal(now - 1_000L, "s1", "Skipped Band"),
            SkipSignal(now - 2_000L, "s2", "Skipped Band"),
            SkipSignal(now - 3_000L, "s3", "Skipped Band"),
            // Older than 14 days should NOT mute
            SkipSignal(now - 20L * 86_400_000L, "s4", "Old Band"),
            SkipSignal(now - 21L * 86_400_000L, "s5", "Old Band"),
            SkipSignal(now - 22L * 86_400_000L, "s6", "Old Band")
        )
        val logs = listOf(
            ListeningLogEntry(1L, "t_old", "Song A", "Old Band", "Alb", "C1", SourceType.YTM, "YTM", now - 2 * 86_400_000L, 180_000L),
            ListeningLogEntry(2L, "t_skip", "Song B", "Skipped Band", "Alb", "C2", SourceType.YTM, "YTM", now - 86_400_000L, 180_000L),
            ListeningLogEntry(3L, "t_stale", "Song C", "Stale Artist", "Alb", "C3", SourceType.YTM, "YTM", now - 100L * 86_400_000L, 180_000L)
        )
        val fav = sampleTrack("fav1", title = "Fav Tune", artist = "Liked Artist")
        val profile = RecommendationEngine.buildTasteProfile(
            logs = logs,
            favoriteTracks = listOf(fav),
            knownLibraryTracks = listOf(fav),
            tastePreferences = TastePreferences(),
            skipSignals = skips,
            notRecommendedIds = setOf("blocked_1"),
            nowMs = now,
            random = Random(42)
        )

        assertTrue("skipped band" in profile.mutedArtists)
        assertFalse("old band" in profile.mutedArtists)
        assertTrue("blocked_1" in profile.excludedTrackIds)
        assertTrue("s1" in profile.excludedTrackIds)

        val sampledNames = profile.sampledArtists.map { it.normalizedName }
        assertTrue("liked artist" in sampledNames)
        assertTrue("old band" in sampledNames)
        assertFalse("skipped band" in sampledNames)
        assertFalse("stale artist" in sampledNames) // > 90 days dropped

        // Verify exponential decay score math (14-day tau) + +1.5 favorite boost
        val liked = profile.sampledArtists.first { it.normalizedName == "liked artist" }
        assertEquals(1.5, liked.score, 1e-4)
        val oldBand = profile.sampledArtists.first { it.normalizedName == "old band" }
        assertEquals(exp(-2.0 / 14.0), oldBand.score, 1e-4)
    }

    @Test
    fun mixAndFilterQueueAndGenresEnforceDedupeBlocksAndNoUnwantedBengali() {
        val now = 1_760_000_000_000L
        val known = listOf(
            sampleTrack("ytm_k1", title = "Known 1", artist = "Known Artist"),
            sampleTrack("ytm_k2", title = "Known 2", artist = "Known Artist 2")
        )
        val profile = RecommendationEngine.buildTasteProfile(
            logs = emptyList(),
            favoriteTracks = known,
            knownLibraryTracks = known,
            tastePreferences = TastePreferences(),
            skipSignals = listOf(SkipSignal(now - 1_000L, "ytm_skip1", "Muted Guy")) +
                listOf(
                    SkipSignal(now - 2_000L, "ytm_skip2", "Muted Guy"),
                    SkipSignal(now - 3_000L, "ytm_skip3", "Muted Guy")
                ),
            notRecommendedIds = setOf("ytm_blocked"),
            nowMs = now,
            random = Random(7)
        )

        val candidates = listOf(
            sampleTrack("ytm_d1", title = "Fresh 1", artist = "New Artist"),
            sampleTrack("ytm_d2", title = "Fresh 2", artist = "New Artist"),
            sampleTrack("ytm_d3", title = "Fresh 3", artist = "New Artist"), // hits per-artist cap 2
            sampleTrack("ytm_blocked", title = "Blocked", artist = "Good Artist"),
            sampleTrack("ytm_m1", title = "Bad", artist = "Muted Guy"),
            sampleTrack("ytm_k1", title = "Known 1", artist = "Known Artist")
        )
        val mixed = RecommendationEngine.mixAndFilterCandidates(
            discoveryCandidates = candidates,
            profile = profile,
            limit = 8,
            maxPerArtist = 2,
            random = Random(7)
        )
        val mixedIds = mixed.map { it.id }
        assertFalse("ytm_blocked" in mixedIds)
        assertFalse("ytm_m1" in mixedIds)
        assertTrue(mixed.count { it.artist == "New Artist" } <= 2)
        assertTrue("ytm_k1" in mixedIds || "ytm_k2" in mixedIds)

        val queueFiltered = RecommendationEngine.filterQueueCandidates(
            candidates = candidates + sampleTrack("ytm_q_fresh", title = "Next Fresh", artist = "Clean"),
            existingQueue = listOf(known.first()),
            notRecommendedIds = setOf("ytm_blocked"),
            mutedArtists = setOf("muted guy"),
            recentSkippedIds = setOf("ytm_skip1")
        )
        assertFalse(queueFiltered.any { it.id == "ytm_k1" || it.id == "ytm_blocked" || it.artist == "Muted Guy" })
        assertTrue(queueFiltered.any { it.id == "ytm_q_fresh" })

        val genres = listOf(
            YtmGenreButton("Bengali Romance", "FEmusic_bn", "p1"),
            YtmGenreButton("Lo-Fi & Chill", "FEmusic_lofi", "p2"),
            YtmGenreButton("Jazz", "FEmusic_jazz", "p3"),
            YtmGenreButton("Indie", "FEmusic_indie", "p4")
        )
        val pickedDefault = RecommendationEngine.selectGenreButtonsForUser(
            availableGenres = genres,
            tastePreferences = TastePreferences(),
            maxMatched = 2,
            maxDiscovery = 2,
            random = Random(1)
        )
        assertFalse(pickedDefault.any { it.label.contains("Bengali", ignoreCase = true) })
        assertTrue(pickedDefault.any { it.label == "Jazz" || it.label.contains("Lo-Fi") })
    }

    @Test
    fun innerTubeNextRadioAndBrowseParsersAndBackupNotRecommendedRoundTrip() {
        val nextJson = JSONObject(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [
                        {
                          "tabRenderer": {
                            "title": "Up next",
                            "content": {
                              "musicQueueRenderer": {
                                "content": {
                                  "playlistPanelRenderer": {
                                    "contents": [
                                      {
                                        "playlistPanelVideoRenderer": {
                                          "videoId": "vid_123",
                                          "title": {"runs": [{"text": "Waltz for Debby"}]},
                                          "longBylineText": {
                                            "runs": [
                                              {"text": "Bill Evans", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCevans"}}},
                                              {"text": " • "},
                                              {"text": "Village Vanguard", "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREvv"}}},
                                              {"text": " • "},
                                              {"text": "1961"}
                                            ]
                                          },
                                          "lengthText": {"runs": [{"text": "6:58"}]},
                                          "thumbnail": {"thumbnails": [{"url": "https://lh3.googleusercontent.com/abc=w120-h120"}]}
                                        }
                                      }
                                    ],
                                    "continuations": [
                                      {"nextContinuationData": {"continuation": "cont_token_xyz"}}
                                    ]
                                  }
                                }
                              }
                            }
                          }
                        },
                        {
                          "tabRenderer": {
                            "title": "Related",
                            "endpoint": {
                              "browseEndpoint": {
                                "browseId": "MPTR_related_123"
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val radioPage = YouTubeMusicProvider.parseNextRadioResponse(nextJson, "seed_1")
        assertEquals(1, radioPage.tracks.size)
        val track = radioPage.tracks.first()
        assertEquals("ytm_vid_123", track.id)
        assertEquals("Bill Evans", track.artist)
        assertEquals("UCevans", track.artistBrowseId)
        assertEquals("Village Vanguard", track.album)
        assertEquals(418_000L, track.durationMs)
        assertEquals("cont_token_xyz", radioPage.continuationToken)
        assertEquals("MPTR_related_123", radioPage.relatedBrowseId)

        val homeJson = JSONObject(
            """
            {
              "contents": {
                "musicCarouselShelfRenderer": {
                  "header": {
                    "musicCarouselShelfBasicHeaderRenderer": {
                      "title": {"runs": [{"text": "Quick Jazz Picks"}]}
                    }
                  },
                  "contents": [
                    {
                      "musicTwoRowItemRenderer": {
                        "title": {"runs": [{"text": "Blue in Green"}]},
                        "subtitle": {"runs": [{"text": "Miles Davis", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCmiles"}}}]},
                        "navigationEndpoint": {"watchEndpoint": {"videoId": "vid_miles"}},
                        "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://example.com/art=w120-h120"}]}}}
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        val homeShelves = YouTubeMusicProvider.parseHomeShelves(homeJson)
        assertEquals(1, homeShelves.size)
        assertEquals("Quick Jazz Picks", homeShelves.first().title)
        assertEquals("ytm_vid_miles", homeShelves.first().tracks.first().id)

        val catalogState = HotCatalogState(
            musicRecommendationShelves = listOf(
                RecommendationEngine.run { homeShelves.first().tracks.toRankedShelf("rec_dyn_1", "Because you like Test", "Related") }
            )
        )
        assertNotNull(catalogState.findTrackShelf("rec_dyn_1"))
        assertNotNull(catalogState.findTrackShelf("rec_quick_picks"))

        // Backup codec preserves notRecommendedIds cleanly
        val encoded = ShabekiBackupCodec.encode(
            ShabekiBackupPayload(
                playlists = emptyList(),
                playlistTracks = emptyList(),
                favorites = emptyList(),
                savedYtmTracks = emptyList(),
                listeningLogs = emptyList(),
                notRecommendedIds = setOf("ytm_blocked_1", "loc_blocked_2")
            )
        )
        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(setOf("ytm_blocked_1", "loc_blocked_2"), decoded.notRecommendedIds)
    }
}
