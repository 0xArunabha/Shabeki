package com.shabeki.player

import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.db.BookShelfEntity
import com.shabeki.player.data.db.BookShelfItemEntity
import com.shabeki.player.data.db.FavoriteTrackEntity
import com.shabeki.player.data.db.PlaylistEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookShelfBackupTest {

    @Test
    fun formatVersionIs4() {
        assertEquals(4, ShabekiBackupCodec.FORMAT_VERSION)
    }

    @Test
    fun backupCodecV4RoundTripsBookShelvesAndOrderedItems() {
        val original = ShabekiBackupPayload(
            playlists = emptyList(),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList(),
            bookShelves = listOf(
                BookShelfEntity(
                    id = "shelf_winter",
                    name = "Winter reading",
                    note = "Long novels for cold evenings",
                    createdAtMs = 1_000L,
                    updatedAtMs = 2_500L
                ),
                BookShelfEntity(
                    id = "shelf_audio",
                    name = "Night listens",
                    note = "",
                    createdAtMs = 3_000L,
                    updatedAtMs = 3_000L
                )
            ),
            bookShelfItems = listOf(
                BookShelfItemEntity(
                    shelfId = "shelf_winter",
                    bookId = "ia_karamazov",
                    title = "The Brothers Karamazov",
                    author = "Fyodor Dostoevsky",
                    mediaType = "EBOOK",
                    coverUri = "https://example.com/karamazov.jpg",
                    yearLabel = "1880",
                    language = "English",
                    sourceFormat = "EPUB",
                    archiveId = "brotherskaramazov",
                    downloadUrl = "https://example.com/karamazov.epub",
                    positionIndex = 1,
                    addedAtMs = 1_200L
                ),
                BookShelfItemEntity(
                    shelfId = "shelf_winter",
                    bookId = "local_notes",
                    title = "Notes from Underground",
                    author = "Fyodor Dostoevsky",
                    mediaType = "EBOOK",
                    coverUri = null,
                    yearLabel = "1864",
                    language = "English",
                    sourceFormat = "TXT",
                    archiveId = null,
                    downloadUrl = null,
                    positionIndex = 0,
                    addedAtMs = 1_100L
                ),
                BookShelfItemEntity(
                    shelfId = "shelf_audio",
                    bookId = "lv_idiot",
                    title = "The Idiot",
                    author = "Fyodor Dostoevsky",
                    mediaType = "AUDIOBOOK",
                    coverUri = "https://example.com/idiot.jpg",
                    yearLabel = "1869",
                    language = "English",
                    sourceFormat = "MP3",
                    archiveId = "idiot_librivox",
                    downloadUrl = "https://example.com/idiot.zip",
                    positionIndex = 0,
                    addedAtMs = 3_100L
                )
            )
        )

        val encoded = ShabekiBackupCodec.encode(original, nowMs = 9_999L)
        val root = JSONObject(encoded)
        assertEquals(4, root.getInt("version"))
        assertTrue(root.has("bookShelves"))
        val winterJson = root.getJSONArray("bookShelves").getJSONObject(0)
        assertEquals("shelf_winter", winterJson.getString("id"))
        // Items are sorted by positionIndex when encoded.
        assertEquals("local_notes", winterJson.getJSONArray("items").getJSONObject(0).getString("bookId"))
        assertEquals("ia_karamazov", winterJson.getJSONArray("items").getJSONObject(1).getString("bookId"))

        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(2, decoded.bookShelves.size)
        assertEquals(original.bookShelves[0], decoded.bookShelves[0])
        assertEquals(original.bookShelves[1], decoded.bookShelves[1])

        assertEquals(3, decoded.bookShelfItems.size)
        assertEquals("local_notes", decoded.bookShelfItems[0].bookId)
        assertNull(decoded.bookShelfItems[0].coverUri)
        assertNull(decoded.bookShelfItems[0].archiveId)
        assertNull(decoded.bookShelfItems[0].downloadUrl)
        assertEquals(0, decoded.bookShelfItems[0].positionIndex)

        assertEquals("ia_karamazov", decoded.bookShelfItems[1].bookId)
        assertEquals("https://example.com/karamazov.jpg", decoded.bookShelfItems[1].coverUri)
        assertEquals("brotherskaramazov", decoded.bookShelfItems[1].archiveId)
        assertEquals("https://example.com/karamazov.epub", decoded.bookShelfItems[1].downloadUrl)
        assertEquals(1, decoded.bookShelfItems[1].positionIndex)

        assertEquals("shelf_audio", decoded.bookShelfItems[2].shelfId)
        assertEquals("AUDIOBOOK", decoded.bookShelfItems[2].mediaType)
        assertEquals("lv_idiot", decoded.bookShelfItems[2].bookId)
    }

    @Test
    fun backupCodecDecodesLegacyV3WithoutBookShelves() {
        val legacyV3Json = """
            {
              "app": "Shabeki",
              "version": 3,
              "exportedAtMs": 1750000000000,
              "playlists": [
                {
                  "id": "pl_old",
                  "name": "Morning mix",
                  "note": "Calm start",
                  "createdAtMs": 1000,
                  "updatedAtMs": 2000,
                  "tracks": []
                }
              ],
              "favorites": [
                { "trackId": "t_1", "favoritedAtMs": 1500 }
              ],
              "savedYtmTracks": [],
              "savedHiResTracks": [],
              "listeningLogs": [],
              "bookHighlights": [
                {
                  "bookId": "b_1",
                  "chapterIndex": 0,
                  "itemIndex": 1,
                  "startChar": 0,
                  "endChar": 10,
                  "endItemIndex": 1,
                  "colorId": "YELLOW",
                  "selectedText": "First line",
                  "note": "Remember",
                  "chapterTitle": "One",
                  "createdAtMs": 2000,
                  "updatedAtMs": 2100
                }
              ]
            }
        """.trimIndent()

        val decoded = ShabekiBackupCodec.decode(legacyV3Json)
        assertTrue(decoded.bookShelves.isEmpty())
        assertTrue(decoded.bookShelfItems.isEmpty())
        assertEquals(listOf(PlaylistEntity("pl_old", "Morning mix", "Calm start", 1000L, 2000L)), decoded.playlists)
        assertEquals(listOf(FavoriteTrackEntity("t_1", 1500L)), decoded.favorites)
        assertEquals(
            listOf(
                BookHighlightEntity(
                    id = 0L,
                    bookId = "b_1",
                    chapterIndex = 0,
                    itemIndex = 1,
                    startChar = 0,
                    endChar = 10,
                    endItemIndex = 1,
                    colorId = "YELLOW",
                    selectedText = "First line",
                    note = "Remember",
                    chapterTitle = "One",
                    createdAtMs = 2000L,
                    updatedAtMs = 2100L
                )
            ),
            decoded.bookHighlights
        )
    }

    @Test
    fun backupCodecSkipsMalformedBookShelvesAndItems() {
        val rawJson = """
            {
              "app": "Shabeki",
              "version": 4,
              "bookShelves": [
                { "id": "", "name": "Missing id", "items": [] },
                {
                  "id": "shelf_ok",
                  "name": "",
                  "items": [
                    { "bookId": "", "title": "Skip me" },
                    { "bookId": "book_1", "title": "Keep me" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = ShabekiBackupCodec.decode(rawJson)
        assertEquals(1, decoded.bookShelves.size)
        assertEquals("shelf_ok", decoded.bookShelves.first().id)
        assertEquals("Untitled", decoded.bookShelves.first().name)
        assertEquals(1, decoded.bookShelfItems.size)
        assertEquals("book_1", decoded.bookShelfItems.first().bookId)
        assertEquals("Keep me", decoded.bookShelfItems.first().title)
        assertEquals("Unknown author", decoded.bookShelfItems.first().author)
        assertEquals("EBOOK", decoded.bookShelfItems.first().mediaType)
        assertEquals(0, decoded.bookShelfItems.first().positionIndex)
    }
}
