package com.shabeki.player

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.source.ModernBooksProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class ModernBooksProviderTest {

    @Test
    fun parseOpenLibraryWorksFiltersNoiseAndMapsAvailabilityNotes() {
        val payload = JSONObject(
            """
            {
              "docs": [
                {
                  "key": "/works/OL21640039W",
                  "title": "The Psychology of Money",
                  "author_name": ["Morgan Housel"],
                  "first_publish_year": 2020,
                  "cover_i": 10389354,
                  "ebook_access": "printdisabled"
                },
                {
                  "key": "/works/OL2010879W",
                  "title": "Rich Dad, Poor Dad",
                  "author_name": ["Robert T. Kiyosaki"],
                  "first_publish_year": 1997,
                  "cover_i": 8315603,
                  "ebook_access": "borrowable"
                },
                {
                  "key": "/works/OL10601956W",
                  "title": "Geometrical and technical drawing for secondary schools",
                  "author_name": ["Hubert Allen Freebury"],
                  "first_publish_year": 1961,
                  "cover_i": 10395855,
                  "ebook_access": "borrowable"
                },
                {
                  "key": "/works/OL19744000W",
                  "title": "嫌われる勇気",
                  "author_name": ["Ichirō Kishimi"],
                  "first_publish_year": 2013,
                  "cover_i": 10873626,
                  "ebook_access": "borrowable"
                }
              ]
            }
            """.trimIndent()
        )

        val parsed = ModernBooksProvider.parseOpenLibraryWorksArray(
            root = payload,
            arrayKey = "docs",
            minPublishYear = 1990
        )

        assertEquals(2, parsed.size)
        val money = parsed[0]
        assertEquals("The Psychology of Money", money.title)
        assertEquals("Morgan Housel", money.author)
        assertEquals("2020", money.yearLabel)
        assertEquals("PREVIEW", money.sourceFormat)
        assertTrue(money.isPreviewOnly)
        assertFalse(money.hasInAppContent)
        assertTrue(money.coverUri?.contains("10389354-L.jpg") == true)
        assertTrue(money.availabilityNote.contains("copyright", ignoreCase = true))

        val richDad = parsed[1]
        assertTrue(richDad.availabilityNote.contains("borrow this book", ignoreCase = true))
        assertEquals("https://openlibrary.org/works/OL2010879W", richDad.externalUrl)
    }

    @Test
    fun parseWorkDescriptionSupportsStringAndTypedValueObjects() {
        val stringRoot = JSONObject("""{"description": "<p>Timeless lessons on &amp; wealth.</p>"}""")
        val typedRoot = JSONObject("""{"description": {"type": "/type/text", "value": "A practical guide to monastic habits."}}""")

        assertEquals(
            "Timeless lessons on & wealth.",
            ModernBooksProvider.parseWorkDescriptionJson(stringRoot)
        )
        assertEquals(
            "A practical guide to monastic habits.",
            ModernBooksProvider.parseWorkDescriptionJson(typedRoot)
        )
    }

    @Test
    fun openModernSearchFindsOfficialNavalmanackFreeEpub() = runBlocking {
        val provider = ModernBooksProvider()
        val hits = provider.searchOpenModernBooks("naval ravikant")
        val naval = hits.firstOrNull { it.title.contains("Naval Ravikant", ignoreCase = true) }
        assertNotNull(naval)
        naval!!
        assertTrue(naval.hasInAppContent)
        assertFalse(naval.isPreviewOnly)
        assertEquals("EPUB", naval.sourceFormat)
        assertTrue(naval.downloadUrl?.endsWith(".epub") == true)
    }

    @Test
    fun attachingLocalPathUpgradesPreviewBookToInAppReadable() {
        val preview = BookItem(
            id = "ol_OL21237606W",
            title = "Think Like a Monk",
            author = "Jay Shetty",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "PREVIEW",
            externalUrl = "https://openlibrary.org/works/OL21237606W",
            availabilityNote = ModernBooksProvider.buildAvailabilityNote("printdisabled")
        )
        assertTrue(preview.isPreviewOnly)

        val attached = preview.copy(
            sourceFormat = "EPUB",
            localFilePath = "/data/user/0/com.sabeki.player/files/sabeki_books_cache/ol_OL21237606W.epub",
            availabilityNote = ""
        )
        assertTrue(attached.hasInAppContent)
        assertFalse(attached.isPreviewOnly)
    }

    @Test
    fun mockedOpenLibrarySearchTrendingAndDetailsWorkOffline() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/trending/now.json") { ex ->
            val payload = """
                {
                  "works": [
                    {
                      "key": "/works/OL24680W",
                      "title": "Clean Architecture",
                      "author_name": ["Robert C. Martin"],
                      "first_publish_year": 2017,
                      "cover_i": 823456,
                      "ebook_access": "borrowable"
                    }
                  ]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/search.json") { ex ->
            val payload = """
                {
                  "docs": [
                    {
                      "key": "/works/OL13579W",
                      "title": "The Pragmatic Programmer",
                      "author_name": ["Andrew Hunt"],
                      "first_publish_year": 1999,
                      "cover_i": 815432,
                      "ebook_access": "borrowable",
                      "first_sentence": "From journeyman to master."
                    }
                  ]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/works/OL13579W.json") { ex ->
            val payload = """
                {"description": {"type": "/type/text", "value": "Timeless software engineering craft and orthogonality principles."}}
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()

        try {
            val provider = ModernBooksProvider(baseUrl = "http://127.0.0.1:${server.address.port}")
            val essentials = provider.loadModernEssentials()
            assertTrue(essentials.any { it.title == "Clean Architecture" && it.author == "Robert C. Martin" })

            val hits = provider.searchModernBooks("pragmatic programmer")
            val pragmatic = hits.firstOrNull { it.title == "The Pragmatic Programmer" }
            assertNotNull(pragmatic)
            val detailed = provider.loadModernBookDetails(pragmatic!!)
            assertTrue(detailed.description.contains("orthogonality principles"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun searchInstantMatchesReturnsCuratedBooksWithoutNetwork() {
        val provider = ModernBooksProvider(baseUrl = "http://127.0.0.1:1")
        val hits = provider.searchInstantMatches(
            com.shabeki.player.data.source.BookSearchRequest(
                query = "atomic",
                filter = com.shabeki.player.data.model.DostoyCatalogFilter.ALL
            )
        )
        assertTrue(hits.any { it.title == "Atomic Habits" })

        val audioHits = provider.searchInstantMatches(
            com.shabeki.player.data.source.BookSearchRequest(
                query = "atomic",
                filter = com.shabeki.player.data.model.DostoyCatalogFilter.AUDIOBOOK
            )
        )
        assertTrue(audioHits.isEmpty())
    }
}
