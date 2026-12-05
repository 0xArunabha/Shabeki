package com.shabeki.player

import com.shabeki.player.data.lyrics.LyricsParsers
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.AppUpdateManager
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.PlaylistShareCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AuditFixesRegressionTest {

    @Test
    fun playlistShareCodecYtmTracksRoundTripToPlayableYtmUri() {
        val original = ShabekiPlaylist(
            id = "pl_1",
            name = "Shared Mix",
            note = "Test",
            tracks = listOf(
                Track(
                    id = "ytm_dQw4w9WgXcQ",
                    title = "Never Gonna Give You Up",
                    artist = "Rick Astley",
                    album = "Whenever You Need Somebody",
                    catalogNumber = "YTM-01",
                    sideCode = "Y1",
                    durationMs = 213_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = "ytm://dQw4w9WgXcQ",
                    ytmVideoId = "dQw4w9WgXcQ"
                )
            )
        )

        val encoded = PlaylistShareCodec.encodePlaylist(original, nowMs = 1_700_000_000_000L)
        val decoded = PlaylistShareCodec.decodePlaylist(
            rawJson = encoded,
            localLibrary = emptyList(),
            nowMs = 1_700_000_001_000L
        ).getOrThrow()

        assertEquals(1, decoded.playlist.tracks.size)
        val track = decoded.playlist.tracks.single()
        assertEquals("ytm://dQw4w9WgXcQ", track.mediaUri)
        assertEquals("dQw4w9WgXcQ", track.ytmVideoId)
    }

    @Test
    fun navidromeGenerateSaltProvidesAtLeast16HexChars() {
        val salt = NavidromeProvider.generateSalt()
        assertEquals(16, salt.length)
        assertTrue(salt.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun parseMixedLrcOrPlainPreservesTimedAndUntimedLinesTogether() {
        val raw = """
            [00:05.00]Opening line
            Untimed second line
            [00:15.20]Third timed line
        """.trimIndent()

        val parsed = LyricsParsers.parseMixedLrcOrPlain(raw)
        assertEquals(3, parsed.size)
        assertEquals(5_000L, parsed[0].timeMs)
        assertEquals(-1L, parsed[1].timeMs)
        assertEquals("Untimed second line", parsed[1].text)
        assertEquals(15_200L, parsed[2].timeMs)
    }

    @Test
    fun appUpdateManagerRejectsCleartextHttpApkUrls() {
        val jsonWithHttpAsset = """
            {
              "tag_name": "v9.9.9",
              "name": "Shabeki 9.9.9",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "shabeki-v9.9.9-release.apk",
                  "browser_download_url": "http://example.com/shabeki.apk",
                  "size": 123456
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateManager.parseLatestReleaseJson(jsonWithHttpAsset, currentVersion = "1.4.0")
        assertNull(release)
    }

    @Test
    fun roomSchemaV9IncludesTrackLyricsTable() {
        val schemaFile = File("schemas/com.shabeki.player.data.db.ShabekiDatabase/9.json").takeIf { it.exists() }
            ?: File("app/schemas/com.shabeki.player.data.db.ShabekiDatabase/9.json")
        assertTrue("Expected Room 9.json schema file", schemaFile.exists())
        val content = schemaFile.readText()
        assertTrue(content.contains("\"tableName\": \"track_lyrics\""))
        assertTrue(content.contains("\"columnName\": \"offsetMs\""))
        assertTrue(content.contains("\"columnName\": \"isUserEdited\""))
        assertFalse(content.contains("DELETE FROM track_lyrics"))
    }

    @Test
    fun recommendationEnginePrioritizesSameGenreAndArtistOverUnrelatedTracks() {
        val seed = com.shabeki.player.data.model.Track(
            id = "seed_jazz",
            title = "Blue in Green",
            artist = "Miles Davis",
            album = "Kind of Blue",
            catalogNumber = "COL-1355",
            sideCode = "A1",
            durationMs = 327_000L,
            sourceType = com.shabeki.player.data.model.SourceType.YTM,
            linerNote = "Modal Jazz",
            mediaUri = "ytm://seed_jazz"
        )
        val unrelated = com.shabeki.player.data.model.Track(
            id = "t_edm",
            title = "Bass Drop",
            artist = "DJ Test",
            album = "Club",
            catalogNumber = "EDM-01",
            sideCode = "A1",
            durationMs = 210_000L,
            sourceType = com.shabeki.player.data.model.SourceType.YTM,
            linerNote = "Dubstep",
            mediaUri = "ytm://t_edm"
        )
        val sameGenre = com.shabeki.player.data.model.Track(
            id = "t_jazz",
            title = "Autumn Leaves",
            artist = "Bill Evans",
            album = "Portrait in Jazz",
            catalogNumber = "RLP-315",
            sideCode = "A1",
            durationMs = 360_000L,
            sourceType = com.shabeki.player.data.model.SourceType.YTM,
            linerNote = "Jazz",
            mediaUri = "ytm://t_jazz"
        )
        val sameArtist = com.shabeki.player.data.model.Track(
            id = "t_miles",
            title = "So What",
            artist = "Miles Davis",
            album = "Live 1964",
            catalogNumber = "COL-02",
            sideCode = "A1",
            durationMs = 540_000L,
            sourceType = com.shabeki.player.data.model.SourceType.YTM,
            mediaUri = "ytm://t_miles"
        )

        val ranked = com.shabeki.player.data.source.RecommendationEngine.rankSameGenreOrArtistTracks(
            seed = seed,
            candidates = listOf(unrelated, sameArtist, sameGenre),
            searchQuery = "jazz classics"
        )
        assertEquals(listOf("t_jazz", "t_miles", "t_edm"), ranked.map { it.id })
    }

    @Test
    fun genreContinuationQueryUsesSearchHintOrArtistCleanly() {
        val track = com.shabeki.player.data.model.Track(
            id = "g2",
            title = "Midnight Pretenders",
            artist = "Tomoko Aran",
            album = "Fuyu Kukan",
            catalogNumber = "WMP-01",
            sideCode = "A1",
            durationMs = 340_000L,
            sourceType = com.shabeki.player.data.model.SourceType.YTM,
            mediaUri = "ytm://g2"
        )
        assertEquals(
            "Tomoko Aran similar artists songs",
            com.shabeki.player.data.source.RecommendationEngine.buildGenreContinuationQuery(track, "Midnight Pretenders")
        )
        assertEquals(
            "japanese city pop similar songs",
            com.shabeki.player.data.source.RecommendationEngine.buildGenreContinuationQuery(track, "japanese city pop")
        )
    }

    @Test
    fun resolveArtworkDisplayUrlUpgradesGoogleAndAppleCdnSizes() {
        val ytmLegacy = "https://lh3.googleusercontent.com/abc=w360-h360-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj",
            com.shabeki.player.data.source.resolveArtworkDisplayUrl(ytmLegacy, 1024)
        )
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w480-h480-l90-rj",
            com.shabeki.player.data.source.resolveArtworkDisplayUrl(ytmLegacy, 240)
        )

        val appleLegacy = "https://is1-ssl.mzstatic.com/image/thumb/360x360bb.jpg"
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/1000x1000bb.jpg",
            com.shabeki.player.data.source.resolveArtworkDisplayUrl(appleLegacy, 1024)
        )
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/500x500bb.jpg",
            com.shabeki.player.data.source.resolveArtworkDisplayUrl(appleLegacy, 240)
        )
    }
}
