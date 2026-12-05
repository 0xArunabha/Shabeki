package com.shabeki.player

import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.db.FavoriteTrackEntity
import com.shabeki.player.data.db.ListeningLogEntity
import com.shabeki.player.data.db.PlaylistEntity
import com.shabeki.player.data.db.PlaylistTrackEntity
import com.shabeki.player.data.db.SavedYtmTrackEntity
import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupAndSidecarLyricsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun loadsSidecarLrcBesideLocalAudioFile() = runBlocking {
        val dir = tempFolder.newFolder("album")
        val audioFile = dir.resolve("01_track.flac").apply { writeText("stub") }
        dir.resolve("01_track.lrc").writeText(
            """
            [00:05.20] First synced line
            [00:18.00] Second synced line
            """.trimIndent()
        )
        val track = Track(
            id = "local_1",
            title = "Track One",
            artist = "Local Artist",
            album = "Test Album",
            catalogNumber = "LOC-001",
            sideCode = "A1",
            durationMs = 180_000L,
            sourceType = SourceType.LOCAL,
            mediaUri = "content://media/external/audio/media/1",
            localFilePath = audioFile.absolutePath
        )

        val repo = LyricsRepository()
        val lines = repo.getLyricsForTrack(track)

        assertEquals(2, lines.size)
        assertEquals(5_200L, lines[0].timeMs)
        assertEquals("First synced line", lines[0].text)
        assertEquals(18_000L, lines[1].timeMs)
        assertEquals("Second synced line", lines[1].text)
    }

    @Test
    fun backupCodecRoundTripsPlaylistsFavoritesSavedTracksAndLogs() {
        val original = ShabekiBackupPayload(
            playlists = listOf(
                PlaylistEntity(
                    id = "pl_1234",
                    name = "Late Night Crates",
                    note = "Flight essentials",
                    createdAtMs = 1_000L,
                    updatedAtMs = 2_000L
                )
            ),
            playlistTracks = listOf(
                PlaylistTrackEntity(
                    playlistId = "pl_1234",
                    trackId = "ytm_abc123",
                    title = "Midnight Sketch",
                    artist = "Studio Trio",
                    album = "Sessions",
                    catalogNumber = "YTM-01",
                    sideCode = "Y1",
                    durationMs = 245_000L,
                    sourceType = "YTM",
                    mediaUri = "ytm://abc123",
                    artworkUri = "https://example.com/art.jpg",
                    localCoverRes = null,
                    albumId = null,
                    folderName = "",
                    codecLabel = "OPUS 160",
                    ytmVideoId = "abc123",
                    positionIndex = 0,
                    addedAtMs = 1_500L
                )
            ),
            favorites = listOf(
                FavoriteTrackEntity(trackId = "ytm_abc123", favoritedAtMs = 1_800L)
            ),
            savedYtmTracks = listOf(
                SavedYtmTrackEntity(
                    id = "ytm_abc123",
                    title = "Midnight Sketch",
                    artist = "Studio Trio",
                    album = "Sessions",
                    catalogNumber = "YTM-01",
                    sideCode = "Y1",
                    durationMs = 245_000L,
                    artworkUri = "https://example.com/art.jpg",
                    videoId = "abc123",
                    addedAtMs = 1_400L
                )
            ),
            listeningLogs = listOf(
                ListeningLogEntity(
                    id = 42L,
                    trackId = "ytm_abc123",
                    title = "Midnight Sketch",
                    artist = "Studio Trio",
                    album = "Sessions",
                    catalogNumber = "YTM-01",
                    sourceType = "YTM",
                    codecLabel = "OPUS 160",
                    playedAtMs = 2_500L,
                    durationPlayedMs = 245_000L,
                    note = "Clean dynamic range"
                )
            ),
            bookHighlights = listOf(
                BookHighlightEntity(
                    id = 7L,
                    bookId = "ia_karamazov",
                    chapterIndex = 2,
                    itemIndex = 4,
                    startChar = 10,
                    endChar = 28,
                    endItemIndex = 4,
                    colorId = "SAGE",
                    selectedText = "Man is a mystery.",
                    note = "Key theme",
                    chapterTitle = "Part One",
                    createdAtMs = 3_000L,
                    updatedAtMs = 3_100L
                )
            )
        )

        val encoded = ShabekiBackupCodec.encode(original, nowMs = 9_999L)
        val decoded = ShabekiBackupCodec.decode(encoded)

        assertEquals(1, decoded.playlists.size)
        assertEquals("Late Night Crates", decoded.playlists.first().name)
        assertEquals(1, decoded.playlistTracks.size)
        assertEquals("abc123", decoded.playlistTracks.first().ytmVideoId)
        assertEquals(1, decoded.favorites.size)
        assertEquals("ytm_abc123", decoded.favorites.first().trackId)
        assertEquals(1, decoded.savedYtmTracks.size)
        assertEquals(1, decoded.listeningLogs.size)
        assertEquals("Clean dynamic range", decoded.listeningLogs.first().note)
        assertEquals(1, decoded.bookHighlights.size)
        assertEquals("Key theme", decoded.bookHighlights.first().note)
        assertEquals("SAGE", decoded.bookHighlights.first().colorId)
        assertTrue(encoded.contains("\"Shabeki\""))
    }
}
