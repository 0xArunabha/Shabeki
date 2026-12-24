package com.shabeki.player

import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.source.YouTubeMusicProvider
import com.shabeki.player.data.source.YtmArtistPage
import com.shabeki.player.data.source.YtmArtistRelease
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parses responses saved from YouTube Music on 2026-12-24 (`src/test/resources/ytm`), trimmed to
 * a few rows each and with artist biographies removed.
 */
class YtmRealResponseTest {

    private fun response(name: String): JSONObject {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("ytm/$name.json")) {
            "Missing test file ytm/$name.json"
        }
        return JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    private fun milesDavisPage(): YtmArtistPage = YouTubeMusicProvider.parseArtistPage(
        root = response("artist_miles_davis"),
        artistNameFallback = "Miles Davis",
        artistBrowseId = MILES_DAVIS_ID
    )

    @Test
    fun albumSongsTakeArtistCoverAndYearFromTheHeader() {
        val tracks = YouTubeMusicProvider.parseBrowseTracks(response("album_copenhagen_live_1969"))

        assertEquals(3, tracks.size)
        assertEquals("Directions (Live In Copenhagen, 1969)", tracks.first().title)
        assertEquals(listOf(434_000L, 583_000L, 951_000L), tracks.map { it.durationMs })
        tracks.forEach { track ->
            assertEquals("Miles Davis", track.artist)
            assertEquals(MILES_DAVIS_ID, track.artistBrowseId)
            assertEquals("Copenhagen Live 1969", track.album)
            assertEquals("2026", track.yearLabel)
            assertFalse(track.artworkUri.isNullOrBlank())
        }
    }

    @Test
    fun albumSongsUseTheMainArtistOfAJointCredit() {
        val tracks = YouTubeMusicProvider.parseBrowseTracks(response("album_with_joint_credits"))

        assertEquals(listOf("Fossils"), tracks.map { it.artist }.distinct())
        assertEquals(listOf("Fossils 7"), tracks.map { it.album }.distinct())
        assertEquals(660_000L, tracks.first().durationMs)
    }

    @Test
    fun albumSongsKeepTheirOwnCreditWhenTheRowHasOne() {
        val first = YouTubeMusicProvider.parseBrowseTracks(response("album_with_row_credits")).first()

        assertEquals("BODY COUNT", first.title)
        assertEquals("kaan", first.artist)
        assertEquals("THE MODERN ODYSSEY", first.album)
        assertEquals(193_000L, first.durationMs)
    }

    @Test
    fun playlistSongsAreNotTreatedAsOneAlbum() {
        val tracks = YouTubeMusicProvider.parseBrowseTracks(response("playlist_presenting_miles_davis"))

        assertEquals(3, tracks.size)
        assertTrue(tracks.none { it.album == "Presenting Miles Davis" })
        assertEquals("Miles Davis", tracks.first().artist)
        assertEquals(339_000L, tracks.first().durationMs)
    }

    @Test
    fun topSongsKeepTheirRealAlbumsSoNoAlbumIsNamedAfterTheArtist() {
        val page = milesDavisPage()
        assertEquals("Kind of Blue", page.topSongs.first().album)
        assertTrue(page.topSongs.none { it.album == "Miles Davis" })

        val snapshot = CatalogPageAggregator.buildArtistSnapshot(
            artistName = "Miles Davis",
            artistBrowseId = MILES_DAVIS_ID,
            allTracks = emptyList(),
            crates = emptyList(),
            logs = emptyList(),
            onlineTracks = page.topSongs
        )
        assertTrue(snapshot.albums.any { it.title == "Kind of Blue" })
        assertTrue(snapshot.albums.none { it.title == "Miles Davis" })
        assertTrue(snapshot.albums.none { it.yearLabel == it.title })
    }

    @Test
    fun artistLookupUsesArtistSearchWhenNoSongMatchesTheName() {
        val songs = YouTubeMusicProvider.parseBrowseTracks(response("search_songs_nirvana"))
        val artists = YouTubeMusicProvider.parseArtistSearchResults(response("search_artists_nirvana"))

        assertTrue(songs.isNotEmpty())
        assertNull(YouTubeMusicProvider.pickArtistBrowseId("Nirvana", songs, emptyList()))
        assertEquals("UCrPe3hLA51968GwxHSZ1llw", YouTubeMusicProvider.pickArtistBrowseId("Nirvana", songs, artists))
    }

    @Test
    fun artistLookupPicksTheArtistMostSongsAgreeOn() {
        val songs = YouTubeMusicProvider.parseBrowseTracks(response("search_songs_bill_evans"))
        val artists = YouTubeMusicProvider.parseArtistSearchResults(response("search_artists_bill_evans"))

        // The pianist. Artist search alone would open the saxophonist of the same name.
        assertEquals("UCriB97bZopXsBHVYOQEIIZg", YouTubeMusicProvider.pickArtistBrowseId("Bill Evans", songs, artists))
        assertEquals("UCkLmYF5xU2yz2e3BQv0GwZg", YouTubeMusicProvider.pickArtistBrowseId("Bill Evans", emptyList(), artists))
    }

    @Test
    fun artistLookupTriesEachCreditedArtistAndNeverGuesses() {
        val artists = YouTubeMusicProvider.parseArtistSearchResults(response("search_artists_nirvana"))

        assertEquals(
            "UCrPe3hLA51968GwxHSZ1llw",
            YouTubeMusicProvider.pickArtistBrowseId("Nirvana & Somebody Else", emptyList(), artists)
        )
        assertNull(YouTubeMusicProvider.pickArtistBrowseId("Somebody Else", emptyList(), artists))
    }

    @Test
    fun searchSongsWithoutAnAlbumDoNotInventOne() {
        val song = YouTubeMusicProvider.parseBrowseTracks(response("search_songs_bill_evans")).first()
        val noAlbum = song.copy(album = song.artist, yearLabel = song.artist)
        val selfTitled = YtmArtistRelease(
            browseId = "MPREb_self",
            title = song.artist,
            artist = song.artist,
            yearLabel = "1960",
            artworkUri = null
        )

        assertEquals("", YouTubeMusicProvider.clearStandInAlbums(listOf(noAlbum), emptyList()).single().album)
        assertEquals(song.artist, YouTubeMusicProvider.clearStandInAlbums(listOf(noAlbum), listOf(selfTitled)).single().album)
        assertEquals(song, YouTubeMusicProvider.clearStandInAlbums(listOf(song), emptyList()).single())
    }

    @Test
    fun recentReleasesComeFromReleasesDatedThisYear() {
        val page = milesDavisPage()

        val picked = YouTubeMusicProvider.pickReleasesFromYear(page, "2026")
        assertEquals(listOf("Blue In Green", "Copenhagen Live 1969"), picked.map { it.title })
        assertTrue(YouTubeMusicProvider.pickReleasesFromYear(page, "1901").isEmpty())
    }

    private companion object {
        const val MILES_DAVIS_ID = "UCIev2PktTH5mI-QlGmbUkiw"
    }
}
