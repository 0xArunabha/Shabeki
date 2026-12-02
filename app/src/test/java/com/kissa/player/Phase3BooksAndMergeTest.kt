package com.kissa.player

import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.OpdsFeedConfig
import com.kissa.player.data.source.BookMergeEngine
import com.kissa.player.data.source.BookSearchRequest
import com.kissa.player.data.source.GutendexProvider
import com.kissa.player.data.source.LibriVoxProvider
import com.kissa.player.data.source.OpdsBooksProvider
import com.kissa.player.data.source.SHABEKI_USER_AGENT
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class Phase3BooksAndMergeTest {

    private fun mockHttpClient(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    @Test
    fun mergeAndFilterUnifiesDuplicatesPreferringEpubThenTxtAndPreservesEditions() {
        val openLibraryPreview = BookItem(
            id = "ol_OL123W",
            title = "Crime and Punishment: A Novel",
            author = "Fyodor Dostoevsky",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "PREVIEW",
            externalUrl = "https://openlibrary.org/works/OL123W",
            availabilityNote = "Open Library preview",
            language = "en",
            sourceId = "openlibrary",
            sourceName = "Open Library"
        )
        val archiveTxt = BookItem(
            id = "eb_crime_ia",
            archiveId = "crimepunishment00dost",
            title = "Crime and Punishment (Illustrated)",
            author = "Dostoevsky, Fyodor",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "TXT",
            downloadUrl = "https://archive.org/download/crimepunishment00dost/crime.txt",
            description = "Full translated text with notes.",
            language = "English",
            sourceId = "archive",
            sourceName = "Archive.org"
        )
        val gutendexEpub = BookItem(
            id = "gut_2554",
            title = "Crime and Punishment",
            author = "Fyodor Dostoevsky",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "EPUB",
            downloadUrl = "https://www.gutenberg.org/ebooks/2554.epub.images",
            language = "eng",
            sourceId = "gutendex",
            sourceName = "Gutendex"
        )
        val librivoxAudio = BookItem(
            id = "lv_901",
            title = "Crime and Punishment",
            author = "Fyodor Dostoevsky",
            mediaType = BookMediaType.AUDIOBOOK,
            sourceFormat = "MP3",
            downloadUrl = "https://archive.org/download/lv901/ch01.mp3",
            totalDurationMs = 72_000_000L,
            language = "en",
            sourceId = "librivox",
            sourceName = "LibriVox"
        )

        val mergedAll = BookMergeEngine.mergeAndFilter(
            items = listOf(openLibraryPreview, archiveTxt, gutendexEpub, librivoxAudio),
            filter = DostoyCatalogFilter.ALL,
            languageFilter = BookLanguageFilter.ENGLISH
        )

        assertEquals(1, mergedAll.size)
        val card = mergedAll.first()
        assertEquals("EPUB", card.sourceFormat)
        assertEquals("gutendex", card.sourceId)
        assertEquals(4, card.editions.size)
        assertEquals("Full translated text with notes.", card.description)

        val switchedToTxt = BookMergeEngine.selectEdition(
            card,
            card.editions.first { it.format == "TXT" }
        )
        assertEquals("TXT", switchedToTxt.sourceFormat)
        assertEquals("archive", switchedToTxt.sourceId)

        val switchedToAudio = BookMergeEngine.selectEdition(
            card,
            card.editions.first { it.mediaType == BookMediaType.AUDIOBOOK }
        )
        assertEquals(BookMediaType.AUDIOBOOK, switchedToAudio.mediaType)
        assertEquals("librivox", switchedToAudio.sourceId)
    }

    @Test
    fun languageNormalizationAndFilteringHandlesBengaliHindiAndAliases() {
        assertEquals("Bengali", BookMergeEngine.normalizeLanguage("ben"))
        assertEquals("Bengali", BookMergeEngine.normalizeLanguage("bn-IN"))
        assertEquals("Hindi", BookMergeEngine.normalizeLanguage("hi"))
        assertEquals("Russian", BookMergeEngine.normalizeLanguage("rus"))

        val bengaliBook = BookItem(
            id = "eb_gitanjali_bn",
            title = "গীতাঞ্জলি",
            author = "রবীন্দ্রনাথ ঠাকুর",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "EPUB",
            downloadUrl = "https://example.org/gitanjali.epub",
            language = "ben"
        )
        val frenchBook = BookItem(
            id = "gut_fr_1",
            title = "Les Misérables",
            author = "Victor Hugo",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "EPUB",
            downloadUrl = "https://example.org/miserables.epub",
            language = "fr"
        )

        val bnOnly = BookMergeEngine.mergeAndFilter(
            items = listOf(bengaliBook, frenchBook),
            filter = DostoyCatalogFilter.EBOOK,
            languageFilter = BookLanguageFilter.BENGALI
        )
        assertEquals(1, bnOnly.size)
        assertEquals("eb_gitanjali_bn", bnOnly.first().id)
    }

    @Test
    fun readingTimeAndSmartRewindFollowExpectedTiers() {
        val ebook = BookItem(
            id = "eb_sample",
            title = "Sample Novel",
            author = "Author",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "EPUB",
            downloadUrl = "https://example.org/book.epub",
            wordCountEstimate = 44_000
        )
        assertEquals(200, BookMergeEngine.estimateReadingMinutes(ebook, measuredWpm = 220))
        assertEquals(110, BookMergeEngine.estimateReadingMinutes(ebook, measuredWpm = 400))

        assertEquals(0L, BookMergeEngine.computeSmartRewindMs(5_000L))
        assertEquals(3_000L, BookMergeEngine.computeSmartRewindMs(45_000L))
        assertEquals(8_000L, BookMergeEngine.computeSmartRewindMs(300_000L))
        assertEquals(15_000L, BookMergeEngine.computeSmartRewindMs(1_200_000L))
        assertEquals(25_000L, BookMergeEngine.computeSmartRewindMs(7_200_000L))
    }

    @Test
    fun gutendexParsesSampleJsonAndReportsOfflineErrorCleanly() {
        val sampleJson = JSONObject(
            """
            {
              "count": 2,
              "next": "https://gutendex.com/books/?page=2&search=dostoevsky",
              "results": [
                {
                  "id": 2554,
                  "title": "Crime and Punishment",
                  "authors": [{"name": "Dostoyevsky, Fyodor", "birth_year": 1821, "death_year": 1881}],
                  "languages": ["en"],
                  "summaries": ["A gripping psychological drama in St. Petersburg."],
                  "formats": {
                    "application/epub+zip": "https://www.gutenberg.org/ebooks/2554.epub3.images",
                    "text/plain; charset=utf-8": "https://www.gutenberg.org/files/2554/2554-0.txt",
                    "image/jpeg": "https://www.gutenberg.org/cache/epub/2554/pg2554.cover.medium.jpg"
                  }
                }
              ]
            }
            """.trimIndent()
        )

        val parsed = GutendexProvider.parseSearchJson(sampleJson, currentPage = 1)
        assertTrue(parsed.hasMore)
        assertEquals(2, parsed.nextPage)
        assertEquals(1, parsed.items.size)
        val book = parsed.items.first()
        assertEquals("gut_2554", book.id)
        assertEquals("Fyodor Dostoyevsky", book.author)
        assertEquals("EPUB", book.sourceFormat)
        assertEquals("1881", book.yearLabel)
        assertEquals(2, book.editions.size)

        var seenUserAgent: String? = null
        val failingProvider = GutendexProvider(
            httpClient = mockHttpClient { req ->
                seenUserAgent = req.header("User-Agent")
                throw IOException("Network offline")
            }
        )
        val offlinePage = runBlocking {
            failingProvider.search(BookSearchRequest(query = "tolstoy", page = 1))
        }
        assertEquals(SHABEKI_USER_AGENT, seenUserAgent)
        assertTrue(offlinePage.items.isEmpty())
        assertNotNull(offlinePage.errorMessage)
    }

    @Test
    fun librivoxParsesSampleSearchJsonAndRssChaptersOffline() {
        val sampleSearch = JSONObject(
            """
            {
              "books": [
                {
                  "id": "52",
                  "title": "Notes from the Underground",
                  "description": "<p>Classic Russian novella.</p>",
                  "url_rss": "https://librivox.org/rss/52",
                  "url_iarchive": "https://archive.org/details/notes_underground_librivox",
                  "language": "English",
                  "copyright_year": "1864",
                  "num_sections": "2",
                  "totaltimesecs": "1540",
                  "authors": [{"first_name": "Fyodor", "last_name": "Dostoyevsky"}],
                  "sections": [
                    {
                      "title": "Part 1 Chapter 1",
                      "listen_url": "https://www.archive.org/download/notes/part1_01.mp3",
                      "playtime": "720",
                      "readers": [{"display_name": "Mark Smith"}]
                    },
                    {
                      "title": "Part 1 Chapter 2",
                      "listen_url": "https://www.archive.org/download/notes/part1_02.mp3",
                      "playtime": "00:13:40"
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        val books = LibriVoxProvider.parseSearchJson(sampleSearch)
        assertEquals(1, books.size)
        val book = books.first()
        assertEquals("lv_52", book.id)
        assertEquals(BookMediaType.AUDIOBOOK, book.mediaType)
        assertEquals("Mark Smith", book.narrator)
        assertEquals(2, book.chapters.size)
        assertEquals(820_000L, book.chapters[1].durationMs)

        val sampleRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <item>
                  <title>Chapter One</title>
                  <enclosure url="https://archive.org/download/sample/ch1.mp3" length="4500000" type="audio/mpeg" />
                  <itunes:duration>12:30</itunes:duration>
                </item>
                <item>
                  <title>Chapter Two</title>
                  <enclosure url="https://archive.org/download/sample/ch2.mp3" length="5100000" type="audio/mpeg" />
                  <itunes:duration>01:02:10</itunes:duration>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val hydrated = LibriVoxProvider.parseRssFeedXml(sampleRss, book.copy(chapters = emptyList()))
        assertEquals(2, hydrated.chapters.size)
        assertEquals(750_000L, hydrated.chapters[0].durationMs)
        assertEquals(3_730_000L, hydrated.chapters[1].durationMs)
        assertEquals(9_600_000L, hydrated.fileSizeBytes)
    }

    @Test
    fun opdsParsesAtomXmlOpds2JsonOpenSearchAndHandlesServerFailure() {
        val atomXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom"
                  xmlns:dcterms="http://purl.org/dc/terms/"
                  xmlns:opds="http://opds-spec.org/2010/catalog">
              <title>Standard Ebooks</title>
              <link rel="search" type="application/opensearchdescription+xml" href="/opensearch.xml" />
              <link rel="next" type="application/atom+xml" href="/feeds/opds/all?page=2" />
              <entry>
                <id>urn:uuid:se-1</id>
                <title>The Brothers Karamazov</title>
                <author><name>Fyodor Dostoevsky</name></author>
                <dcterms:language>en</dcterms:language>
                <dcterms:issued>1880-01-01</dcterms:issued>
                <summary>Philosophical novel of faith, doubt, and family.</summary>
                <link rel="http://opds-spec.org/image" type="image/jpeg" href="/images/karamazov.jpg" />
                <link rel="http://opds-spec.org/acquisition" type="text/plain" href="/ebooks/karamazov.txt" />
                <link rel="http://opds-spec.org/acquisition/open-access" type="application/epub+zip" href="/ebooks/karamazov.epub" />
              </entry>
            </feed>
        """.trimIndent()

        val parsedAtom = OpdsBooksProvider.parseAtomFeedXml(
            xml = atomXml,
            baseUrl = "https://standardebooks.org/feeds/opds",
            feedLabel = "Standard Ebooks"
        )
        assertEquals("https://standardebooks.org/feeds/opds/all?page=2", parsedAtom.nextUrl)
        assertEquals("https://standardebooks.org/opensearch.xml", parsedAtom.opdsSearchDescUrl)
        assertEquals(1, parsedAtom.entries.size)
        val entry = parsedAtom.entries.first()
        assertEquals("EPUB", entry.sourceFormat)
        assertEquals("https://standardebooks.org/ebooks/karamazov.epub", entry.downloadUrl)
        assertEquals("https://standardebooks.org/images/karamazov.jpg", entry.coverUri)
        assertEquals("1880", entry.yearLabel)

        val openSearchXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
              <Url type="application/atom+xml;profile=opds-catalog" template="/feeds/opds/search?query={searchTerms}" />
            </OpenSearchDescription>
        """.trimIndent()
        assertEquals(
            "https://standardebooks.org/feeds/opds/search?query={searchTerms}",
            OpdsBooksProvider.parseOpenSearchTemplate(openSearchXml, "https://standardebooks.org/opensearch.xml")
        )

        val opds2Json = JSONObject(
            """
            {
              "metadata": {"title": "Calibre Web"},
              "links": [{"rel": "next", "href": "/opds?page=2"}],
              "publications": [
                {
                  "metadata": {
                    "title": "গীতাঞ্জলি (Gitanjali)",
                    "identifier": "cal-77",
                    "author": {"name": "Rabindranath Tagore"},
                    "language": "bn"
                  },
                  "links": [
                    {"rel": "http://opds-spec.org/acquisition", "type": "application/epub+zip", "href": "/books/77.epub"}
                  ],
                  "images": [{"href": "/covers/77.jpg"}]
                }
              ]
            }
            """.trimIndent()
        )
        val parsedOpds2 = OpdsBooksProvider.parseOpds2Json(opds2Json, "https://books.local/opds", "Calibre")
        assertEquals(1, parsedOpds2.entries.size)
        assertEquals("Bengali", parsedOpds2.entries.first().language)
        assertEquals("https://books.local/books/77.epub", parsedOpds2.entries.first().downloadUrl)

        var seenOpdsUa: String? = null
        val provider503 = OpdsBooksProvider(
            httpClient = mockHttpClient { req ->
                seenOpdsUa = req.header("User-Agent")
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("busy".toResponseBody("text/plain".toMediaType()))
                    .build()
            },
            feedsProvider = { listOf(OpdsFeedConfig("custom", "Test Feed", "https://example.org/opds")) }
        )
        val errPage = runBlocking {
            provider503.search(BookSearchRequest(query = "tagore", page = 1))
        }
        assertEquals(SHABEKI_USER_AGENT, seenOpdsUa)
        assertTrue(errPage.items.isEmpty())
        assertTrue(errPage.errorMessage?.contains("503") == true)
        assertNull(errPage.nextPage)
    }
}
