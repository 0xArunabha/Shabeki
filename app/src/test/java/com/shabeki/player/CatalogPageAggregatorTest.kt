package com.shabeki.player

import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.screens.formatArtistStatLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogPageAggregatorTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Miles Davis",
        album: String = "Kind of Blue",
        year: String = "1959",
        sourceType: SourceType = SourceType.LOCAL,
        artworkUri: String? = null,
        ytmVideoId: String? = null,
        albumId: Long? = null
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        catalogNumber = "",
        sideCode = "",
        durationMs = 240_000L,
        sourceType = sourceType,
        mediaUri = if (sourceType == SourceType.LOCAL) "content://media/$id" else "https://example.com/$id",
        artworkUri = artworkUri,
        yearLabel = year,
        ytmVideoId = ytmVideoId,
        albumId = albumId
    )

    private fun crate(
        id: String,
        title: String,
        artist: String,
        year: String = "1959",
        artworkUri: String? = null,
        tracks: List<Track>
    ) = AlbumCrate(
        id = id,
        catalogNumber = "CAT-1",
        title = title,
        artist = artist,
        year = year,
        label = "Columbia",
        filedIn = "Jazz",
        obiPrice = "",
        description = "",
        artworkUri = artworkUri,
        tracks = tracks
    )

    private fun log(
        id: Long,
        trackId: String,
        title: String,
        artist: String,
        album: String = "Kind of Blue"
    ) = ListeningLogEntry(
        id = id,
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
        catalogNumber = "",
        sourceType = SourceType.LOCAL,
        codecLabel = "FLAC",
        playedAtMs = 1_000_000L + id,
        durationPlayedMs = 180_000L
    )

    @Test
    fun normalizeCatalogTextStripsLatinDiacriticsPunctuationAndPreservesBengali() {
        assertEquals("cafe tacvba re", CatalogPageAggregator.normalizeCatalogText("  Café Tacvba — Re!  "))
        assertEquals("blue in green", CatalogPageAggregator.normalizeCatalogText("Blue   in: Green?"))
        assertEquals("রবীন্দ্রসংগীত", CatalogPageAggregator.normalizeCatalogText("রবীন্দ্রসংগীত"))
        assertEquals("", CatalogPageAggregator.normalizeCatalogText("   ---   "))
    }

    @Test
    fun findLocalAlbumTracksPrefersCrateOrderAndDeduplicatesAcrossSources() {
        val t1 = track(id = "t1", title = "So What", albumId = 10L)
        val t2 = track(id = "t2", title = "Freddie Freeloader", albumId = 10L)
        val t3 = track(id = "t3", title = "Blue in Green", albumId = 10L)
        val otherArtistSameTitle = track(
            id = "other",
            title = "Track X",
            artist = "Another Artist",
            album = "Kind of Blue"
        )
        val albumCrate = crate(
            id = "crate_kob",
            title = "Kind of Blue",
            artist = "Miles Davis",
            tracks = listOf(t1, t2)
        )

        val result = CatalogPageAggregator.findLocalAlbumTracks(
            allTracks = listOf(t3, t2, otherArtistSameTitle),
            crates = listOf(albumCrate),
            albumTitle = "kind of blue!",
            artistName = "Miles Davis"
        )

        assertEquals(listOf("t1", "t2", "t3"), result.map { it.id })
    }

    @Test
    fun findLocalAlbumTracksRejectsWrongArtistWhenArtistIsProvided() {
        val otherCrate = crate(
            id = "c_other",
            title = "Greatest Hits",
            artist = "Bill Evans",
            tracks = listOf(track(id = "e1", title = "Waltz for Debby", artist = "Bill Evans", album = "Greatest Hits"))
        )
        val result = CatalogPageAggregator.findLocalAlbumTracks(
            allTracks = otherCrate.tracks,
            crates = listOf(otherCrate),
            albumTitle = "Greatest Hits",
            artistName = "Miles Davis"
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun findLocalAlbumTracksMatchesEditionNoiseWhenExactMissing() {
        val t1 = track(id = "k1", title = "So What", album = "Kind of Blue (Legacy Edition)")
        val result = CatalogPageAggregator.findLocalAlbumTracks(
            allTracks = listOf(t1),
            crates = emptyList(),
            albumTitle = "Kind of Blue",
            artistName = "Miles Davis"
        )
        assertEquals(listOf("k1"), result.map { it.id })
    }

    @Test
    fun filterTracksForAlbumFiltersYtmFallbackCandidatesAccurately() {
        val good1 = track(id = "y1", title = "Take Five", artist = "Dave Brubeck", album = "Time Out", sourceType = SourceType.YTM, ytmVideoId = "v1")
        val goodDup = track(id = "y1_dup", title = "Take Five", artist = "Dave Brubeck", album = "Time Out", sourceType = SourceType.YTM, ytmVideoId = "v1")
        val good2 = track(id = "y2", title = "Blue Rondo", artist = "The Dave Brubeck Quartet", album = "Time Out (Legacy Edition)", sourceType = SourceType.YTM, ytmVideoId = "v2")
        val wrongAlbum = track(id = "y3", title = "Unrelated", artist = "Dave Brubeck", album = "Jazz Impressions", sourceType = SourceType.YTM, ytmVideoId = "v3")
        val blankAlbum = track(id = "y4", title = "Loose Single", artist = "Dave Brubeck", album = "", sourceType = SourceType.YTM, ytmVideoId = "v4")
        val wrongArtist = track(id = "y5", title = "Take Five Cover", artist = "Someone Else", album = "Time Out", sourceType = SourceType.YTM, ytmVideoId = "v5")

        val exactOnly = CatalogPageAggregator.filterTracksForAlbum(
            candidates = listOf(good1, goodDup, wrongAlbum, blankAlbum, wrongArtist),
            albumTitle = "Time Out",
            artistName = "Dave Brubeck"
        )
        assertEquals(listOf("y1"), exactOnly.map { it.id })

        val relaxed = CatalogPageAggregator.filterTracksForAlbum(
            candidates = listOf(good2, wrongAlbum, blankAlbum, wrongArtist),
            albumTitle = "Time Out",
            artistName = "Dave Brubeck"
        )
        assertEquals(listOf("y2"), relaxed.map { it.id })
    }

    @Test
    fun buildArtistSnapshotDeduplicatesGroupsAlbumsAndCountsHistoryPlays() {
        val local1 = track(id = "l1", title = "So What", album = "Kind of Blue", year = "1959", albumId = 1L)
        val local2 = track(id = "l2", title = "Blue in Green", album = "Kind of Blue", year = "1959", albumId = 1L)
        val local3 = track(id = "l3", title = "Nardis", album = "   ", year = "1960")
        val local4 = track(id = "l4", title = "Milestone", album = "Milestones", year = "1958", albumId = 2L)
        val featTrack = track(id = "l5", title = "Round Midnight", artist = "Miles Davis feat. John Coltrane", album = "Round About Midnight", year = "1957")
        val unrelatedShortName = track(id = "other", title = "Blue Train", artist = "John Coltrane", album = "Blue Train", year = "1957")

        val online1 = track(
            id = "o1",
            title = "So What",
            album = "Kind of Blue",
            year = "1959",
            sourceType = SourceType.YTM,
            artworkUri = "https://img/kob.jpg",
            ytmVideoId = "vid_sowhat"
        )
        val onlineDup = track(
            id = "o1_dup",
            title = "so what!",
            album = "Kind of Blue",
            year = "1959",
            sourceType = SourceType.YTM,
            ytmVideoId = "vid_sowhat"
        )
        val online2 = track(
            id = "o2",
            title = "Autumn Leaves",
            album = "Somethin' Else",
            year = "1958",
            sourceType = SourceType.YTM,
            ytmVideoId = "vid_autumn"
        )
        val recent = track(
            id = "r1",
            title = "Live in Tokyo",
            album = "Tokyo Sessions",
            year = "2024",
            sourceType = SourceType.YTM,
            artworkUri = "https://img/tokyo.jpg",
            ytmVideoId = "vid_tokyo"
        )

        val kobCrate = crate(
            id = "crate_kob",
            title = "Kind of Blue",
            artist = "Miles Davis",
            year = "1959",
            artworkUri = "content://art/kob",
            tracks = listOf(local1, local2)
        )

        val logs = listOf(
            log(1, "l1", "So What", "Miles Davis"),
            log(2, "l2", "Blue in Green", "miles davis"),
            log(3, "l5", "Round Midnight", "Miles Davis, John Coltrane"),
            log(4, "other", "Blue Train", "John Coltrane")
        )

        val snapshot = CatalogPageAggregator.buildArtistSnapshot(
            artistName = "Miles Davis",
            artistBrowseId = "UC_MILES",
            allTracks = listOf(local1, local2, local3, local4, featTrack, unrelatedShortName),
            crates = listOf(kobCrate),
            logs = logs,
            onlineTracks = listOf(online1, onlineDup, online2),
            recentOnline = listOf(recent, recent.copy(id = "r1_dup"))
        )

        assertEquals("artist_id:UC_MILES", snapshot.key)
        assertEquals(3, snapshot.historyPlayCount)
        assertEquals(listOf("o1", "o2"), snapshot.topSongs.map { it.id })
        assertEquals(listOf("r1"), snapshot.recentReleases.map { it.id })
        assertEquals(5, snapshot.libraryTracks.size)
        assertEquals("https://img/kob.jpg", snapshot.artworkUri)

        // Blank album ("   ") must be omitted; years sorted descending.
        assertEquals(
            listOf("Tokyo Sessions", "Kind of Blue", "Milestones", "Somethin' Else", "Round About Midnight"),
            snapshot.albums.map { it.title }
        )
        val kobSummary = snapshot.albums.first { it.title == "Kind of Blue" }
        assertEquals("crate_kob", kobSummary.id)
        assertEquals(2, kobSummary.trackCount)
    }

    @Test
    fun buildArtistSnapshotGuardsAgainstShortSingleWordArtistCollisions() {
        val johnColtrane = track(id = "jc", title = "Giant Steps", artist = "John Coltrane", album = "Giant Steps")
        val johnOnly = track(id = "j", title = "Solo", artist = "John", album = "Solo")
        val snapshot = CatalogPageAggregator.buildArtistSnapshot(
            artistName = "John",
            artistBrowseId = null,
            allTracks = listOf(johnColtrane, johnOnly),
            crates = emptyList(),
            logs = listOf(
                log(1, "jc", "Giant Steps", "John Coltrane"),
                log(2, "j", "Solo", "John")
            )
        )
        assertEquals(listOf("j"), snapshot.libraryTracks.map { it.id })
        assertEquals(1, snapshot.historyPlayCount)
        assertEquals("artist:john", snapshot.key)
    }

    @Test
    fun formatArtistStatLineOmitsZeroCountsAndUsesSingularPlural() {
        assertEquals("8 songs in your library, 24 plays", formatArtistStatLine(8, 24))
        assertEquals("1 song in your library, 1 play", formatArtistStatLine(1, 1))
        assertEquals("5 songs in your library", formatArtistStatLine(5, 0))
        assertEquals("12 plays", formatArtistStatLine(0, 12))
        assertEquals("", formatArtistStatLine(0, 0))
    }
}
