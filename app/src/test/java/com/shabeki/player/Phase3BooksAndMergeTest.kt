package com.shabeki.player

import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.BookMergeEngine
import com.shabeki.player.data.source.BookSearchRequest
import com.shabeki.player.data.source.GutendexProvider
import com.shabeki.player.data.source.LibriVoxProvider
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.SHABEKI_USER_AGENT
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

    @Test
    fun draculaMergedEditionsSwitchCleanlyBetweenEbookAndDistinctAudiobooks() {
        val archiveEpub = BookItem(
            id = "eb_dracula-bram-stoker",
            archiveId = "dracula-bram-stoker",
            title = "Dracula",
            author = "Bram Stoker",
            mediaType = BookMediaType.EBOOK,
            sourceFormat = "EPUB",
            downloadUrl = "https://archive.org/download/dracula-bram-stoker/Dracula.epub",
            localFilePath = "/cache/eb_dracula-bram-stoker.epub",
            language = "English",
            sourceId = "archive",
            sourceName = "Archive.org"
        )
        val librivoxPrimary = BookItem(
            id = "lv_271",
            archiveId = "dracula_librivox",
            title = "Dracula",
            author = "Bram Stoker",
            mediaType = BookMediaType.AUDIOBOOK,
            sourceFormat = "MP3",
            downloadUrl = "https://www.archive.org/download/dracula_librivox/dracula_01_stoker_64kb.mp3",
            externalUrl = "https://librivox.org/rss/271",
            language = "English",
            chapterCount = 27,
            totalDurationMs = 59_469_000L,
            narrator = "LibriVox Volunteers",
            chapters = listOf(
                AudiobookChapter(0, "Chapter 01", "https://www.archive.org/download/dracula_librivox/dracula_01_stoker_64kb.mp3", 2_218_000L)
            ),
            sourceId = "librivox",
            sourceName = "LibriVox"
        )
        val archiveV1 = BookItem(
            id = "ab_dracula_librivox",
            archiveId = "dracula_librivox",
            title = "Dracula",
            author = "Bram Stoker",
            mediaType = BookMediaType.AUDIOBOOK,
            sourceFormat = "MP3",
            downloadUrl = "https://dn801306.us.archive.org/0/items/dracula_librivox/dracula_01_stoker.mp3",
            language = "English",
            chapterCount = 27,
            totalDurationMs = 59_460_000L,
            narrator = "Full Cast",
            chapters = listOf(
                AudiobookChapter(0, "Chapter 1", "https://dn801306.us.archive.org/0/items/dracula_librivox/dracula_01_stoker.mp3", 2_218_000L)
            ),
            sourceId = "archive",
            sourceName = "Archive.org"
        )
        val archiveV2 = BookItem(
            id = "ab_dracula_1006_librivox",
            archiveId = "dracula_1006_librivox",
            title = "Dracula (version 2)",
            author = "Bram Stoker",
            mediaType = BookMediaType.AUDIOBOOK,
            sourceFormat = "MP3",
            downloadUrl = "https://dn801306.us.archive.org/0/items/dracula_1006_librivox/dracula_01_v2.mp3",
            language = "English",
            chapterCount = 27,
            totalDurationMs = 64_200_000L,
            narrator = "Mark Nelson",
            chapters = listOf(
                AudiobookChapter(0, "Chapter 01 (v2)", "https://dn801306.us.archive.org/0/items/dracula_1006_librivox/dracula_01_v2.mp3", 2_400_000L)
            ),
            sourceId = "archive",
            sourceName = "Archive.org"
        )

        val merged = BookMergeEngine.mergeAndFilter(
            items = listOf(archiveEpub, librivoxPrimary, archiveV1, archiveV2),
            filter = DostoyCatalogFilter.ALL
        )
        assertEquals(1, merged.size)
        val card = merged.single()
        assertEquals("eb_dracula-bram-stoker", card.id)
        assertEquals(BookMediaType.EBOOK, card.mediaType)
        assertEquals(4, card.editions.size)

        val v1Ed = card.editions.first { it.bookId == "ab_dracula_librivox" }
        val v2Ed = card.editions.first { it.bookId == "ab_dracula_1006_librivox" }
        assertTrue(v1Ed.label.contains("16h 31m"))
        assertTrue(v2Ed.label.contains("17h 50m"))

        val selectedV1 = BookMergeEngine.selectEdition(card, v1Ed)
        assertEquals("ab_dracula_librivox", selectedV1.id)
        assertEquals(BookMediaType.AUDIOBOOK, selectedV1.mediaType)
        assertNull(selectedV1.localFilePath)
        assertEquals("Full Cast", selectedV1.narrator)
        assertEquals("Chapter 1", selectedV1.chapters.single().title)

        val selectedV2 = BookMergeEngine.selectEdition(selectedV1, v2Ed)
        assertEquals("ab_dracula_1006_librivox", selectedV2.id)
        assertEquals("Mark Nelson", selectedV2.narrator)
        assertEquals("Chapter 01 (v2)", selectedV2.chapters.single().title)
        assertEquals(64_200_000L, selectedV2.totalDurationMs)

        val backToEpub = BookMergeEngine.selectEdition(selectedV2, card.editions.first { it.mediaType == BookMediaType.EBOOK })
        assertEquals("eb_dracula-bram-stoker", backToEpub.id)
        assertEquals(BookMediaType.EBOOK, backToEpub.mediaType)
        assertTrue(backToEpub.chapters.isEmpty())
        assertEquals(0L, backToEpub.totalDurationMs)
    }

    @Test
    fun archiveProviderKeepsPlayableDraculaStubWhenBatchMetadataFailsAndLoadDetailsRecoversIt() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "dracula_librivox",
                    "title": "Dracula",
                    "creator": "Bram Stoker",
                    "year": "2007",
                    "language": "English"
                  }
                ]
              }
            }
        """.trimIndent()
        val metadataJson = """
            {
              "server": "dn801306.us.archive.org",
              "dir": "/0/items/dracula_librivox",
              "metadata": {
                "title": "Dracula",
                "creator": "Bram Stoker",
                "description": "Read in English by LibriVox volunteers."
              },
              "files": [
                {
                  "name": "dracula_01_stoker.mp3",
                  "format": "VBR MP3",
                  "length": "2218",
                  "track": "1/27",
                  "title": "Chapter 01",
                  "size": "18000000"
                }
              ]
            }
        """.trimIndent()

        var failMetadata = true
        val provider = ArchiveBooksProvider(
            httpClient = mockHttpClient { req ->
                val url = req.url.toString()
                when {
                    url.contains("advancedsearch.php") -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(searchJson.toResponseBody("application/json".toMediaType()))
                        .build()
                    url.contains("/metadata/dracula_librivox") && failMetadata -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(503)
                        .message("Busy")
                        .body("busy".toResponseBody("text/plain".toMediaType()))
                        .build()
                    url.contains("/metadata/dracula_librivox") -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(metadataJson.toResponseBody("application/json".toMediaType()))
                        .build()
                    else -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
        )

        val searchPage = runBlocking {
            provider.search(BookSearchRequest(query = "dracula", filter = DostoyCatalogFilter.AUDIOBOOK))
        }
        assertEquals(1, searchPage.items.size)
        val stub = searchPage.items.single()
        assertEquals("ab_dracula_librivox", stub.id)
        assertEquals("dracula_librivox", stub.archiveId)
        assertTrue(stub.hasInAppContent)
        assertTrue(stub.chapters.isEmpty())

        failMetadata = false
        val loaded = runBlocking { provider.loadDetails(stub) }
        assertNull(loaded.errorMessage)
        assertEquals(1, loaded.book.chapters.size)
        assertEquals(
            "https://archive.org/download/dracula_librivox/dracula_01_stoker.mp3",
            ArchiveBooksProvider.canonicalPermalinkUrl("dracula_librivox", loaded.book.chapters.single().streamUrl)
        )
    }

    @Test
    fun opdsPreset401SuppressedDuringSearchButVisibleOnDirectCatalogTest() {
        val presetFeed = OpdsFeedConfig(
            id = "opds_standard_ebooks",
            title = "Standard Ebooks",
            url = "https://standardebooks.org/feeds/opds",
            enabled = true,
            isPreset = true
        )
        val provider401 = OpdsBooksProvider(
            httpClient = mockHttpClient { req ->
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("Unauthorized".toResponseBody("text/plain".toMediaType()))
                    .build()
            },
            feedsProvider = { listOf(presetFeed) }
        )

        val searchPage = runBlocking {
            provider401.search(BookSearchRequest(query = "dracula", filter = DostoyCatalogFilter.ALL))
        }
        assertTrue(searchPage.items.isEmpty())
        assertNull(searchPage.errorMessage)

        val directCatalog = runBlocking { provider401.loadFeedCatalog(presetFeed) }
        assertTrue(directCatalog.items.isEmpty())
        assertTrue(directCatalog.errorMessage?.contains("401") == true)
    }

    @Test
    fun archiveBooksSkipsBroadFallbackWhenFocusedSearchHasItemAndLibriVoxQueriesAuthorConcurrently() {
        val archiveRequests = java.util.concurrent.atomic.AtomicInteger(0)
        val archiveProvider = ArchiveBooksProvider(
            httpClient = mockHttpClient { req ->
                val url = req.url.toString()
                if (url.contains("advancedsearch.php")) {
                    archiveRequests.incrementAndGet()
                    val json = """
                        {
                          "response": {
                            "docs": [
                              {
                                "identifier": "single_focused_hit",
                                "title": "White Nights",
                                "creator": "Fyodor Dostoevsky",
                                "year": "2020",
                                "language": "eng"
                              }
                            ]
                          }
                        }
                    """.trimIndent()
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(json.toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
        )
        val abPage = runBlocking {
            archiveProvider.search(BookSearchRequest(query = "white nights", filter = DostoyCatalogFilter.AUDIOBOOK))
        }
        assertEquals(1, abPage.items.size)
        // Focused search already returned 1 item -> must NOT fire a redundant broad fallback search!
        assertEquals(1, archiveRequests.get())

        val seenLibriVoxUrls = java.util.concurrent.CopyOnWriteArrayList<String>()
        val libriVoxProvider = LibriVoxProvider(
            httpClient = mockHttpClient { req ->
                val url = req.url.toString()
                seenLibriVoxUrls.add(url)
                val body = if (url.contains("author=")) {
                    """{"books":[{"id":"902","title":"Notes from Underground","authors":[{"first_name":"Fyodor","last_name":"Dostoevsky"}],"language":"English","totaltime":"04:00:00","url_rss":"https://librivox.org/rss/902"}]}"""
                } else {
                    """{"books":[{"id":"901","title":"Crime and Punishment","authors":[{"first_name":"Fyodor","last_name":"Dostoevsky"}],"language":"English","totaltime":"12:00:00","url_rss":"https://librivox.org/rss/901"}]}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        )
        val lvPage = runBlocking {
            libriVoxProvider.search(BookSearchRequest(query = "dostoevsky", filter = DostoyCatalogFilter.AUDIOBOOK))
        }
        assertEquals(2, lvPage.items.size)
        assertTrue(seenLibriVoxUrls.any { it.contains("title=") })
        assertTrue(seenLibriVoxUrls.any { it.contains("author=") })
    }

    @Test
    fun opdsWarmUpCachesSearchTemplateAndRepeatSearchUsesCache() {
        val opdsHits = java.util.concurrent.atomic.AtomicInteger(0)
        val feed = OpdsFeedConfig(
            id = "opds_warm",
            title = "Warm OPDS",
            url = "https://opds.example.org/catalog",
            enabled = true,
            isPreset = false
        )
        val atomRoot = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <link rel="search" type="application/opensearchdescription+xml" href="/opensearch.xml" />
              <entry>
                <title>Notes from Underground</title>
                <author><name>Fyodor Dostoevsky</name></author>
                <id>warm-1</id>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/books/1.epub" />
              </entry>
            </feed>
        """.trimIndent()
        val openSearchXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
              <Url type="application/atom+xml;profile=opds-catalog" template="/search?q={searchTerms}" />
            </OpenSearchDescription>
        """.trimIndent()
        val provider = OpdsBooksProvider(
            httpClient = mockHttpClient { req ->
                opdsHits.incrementAndGet()
                val url = req.url.toString()
                val body = if (url.contains("opensearch.xml")) openSearchXml else atomRoot
                val ctype = if (url.contains("opensearch")) "application/opensearchdescription+xml" else "application/atom+xml"
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody(ctype.toMediaType()))
                    .build()
            },
            feedsProvider = { listOf(feed) }
        )

        runBlocking { provider.warmUpFeeds() }
        val callsAfterWarmup = opdsHits.get()
        assertEquals(2, callsAfterWarmup)

        // Searching must hit /search?q=notes directly (skipping root + opensearch discovery)
        val firstSearch = runBlocking {
            provider.search(BookSearchRequest(query = "notes", filter = DostoyCatalogFilter.EBOOK))
        }
        assertEquals(1, firstSearch.items.size)
        assertEquals(callsAfterWarmup + 1, opdsHits.get())

        // Repeat search within TTL hits in-memory OPDS searchCache with zero extra HTTP calls
        val cachedSearch = runBlocking {
            provider.search(BookSearchRequest(query = "notes", filter = DostoyCatalogFilter.EBOOK))
        }
        assertEquals(firstSearch.items, cachedSearch.items)
        assertEquals(callsAfterWarmup + 1, opdsHits.get())
    }
}
