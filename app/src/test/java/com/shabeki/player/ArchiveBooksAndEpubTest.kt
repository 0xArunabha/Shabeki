package com.shabeki.player

import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.EpubTextParser
import com.shabeki.player.data.source.LocalMediaProvider
import com.shabeki.player.data.source.newSecureXmlDocumentBuilderFactory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

class ArchiveBooksAndEpubTest {

    @Test
    fun parseAudiobookMetadataDeduplicatesDerivativesAndOrdersChapters() {
        val doc = ArchiveBooksProvider.BookSearchDoc(
            identifier = "notes_underground_librivox",
            title = "Notes from the Underground",
            author = "Fyodor Dostoevsky",
            yearLabel = "1864",
            language = "English"
        )
        val root = JSONObject(
            """
            {
              "server": "ia800200.us.archive.org",
              "dir": "/15/items/notes_underground_librivox",
              "metadata": {
                "title": "Notes from the Underground",
                "creator": "Fyodor Dostoevsky",
                "description": "<p>Read in English by John Greenman.</p>"
              },
              "files": [
                {
                  "name": "notes_02_dostoevsky_64kb.mp3",
                  "format": "64Kbps MP3",
                  "length": "610.0",
                  "track": "2",
                  "title": "Chapter 2",
                  "size": "4880000"
                },
                {
                  "name": "notes_02_dostoevsky_128kb.mp3",
                  "format": "128Kbps MP3",
                  "length": "610.0",
                  "track": "2",
                  "title": "Chapter 2",
                  "size": "9760000"
                },
                {
                  "name": "notes_01_dostoevsky_128kb.mp3",
                  "format": "128Kbps MP3",
                  "length": "08:20",
                  "track": "1",
                  "title": "Chapter 1",
                  "size": "8000000"
                }
              ]
            }
            """.trimIndent()
        )

        val item = ArchiveBooksProvider.parseAudiobookMetadataJson(doc, root)
        assertNotNull(item)
        item!!
        assertEquals(BookMediaType.AUDIOBOOK, item.mediaType)
        assertEquals(2, item.chapters.size)
        assertEquals("Chapter 1", item.chapters[0].title)
        assertEquals(500_000L, item.chapters[0].durationMs)
        assertTrue(item.chapters[1].streamUrl.endsWith("notes_02_dostoevsky_128kb.mp3"))
        assertEquals(1_110_000L, item.totalDurationMs)
        assertEquals("John Greenman", item.narrator)
    }

    @Test
    fun parseEbookMetadataPrefersPublicEpubOverTxtAndSkipsPrivateFiles() {
        val doc = ArchiveBooksProvider.BookSearchDoc(
            identifier = "crime_punishment_demo",
            title = "Crime and Punishment",
            author = "Fyodor Dostoevsky",
            yearLabel = "1866",
            language = "English"
        )
        val root = JSONObject(
            """
            {
              "server": "ia800300.us.archive.org",
              "dir": "/4/items/crime_punishment_demo",
              "metadata": {
                "title": "Crime and Punishment",
                "creator": ["Fyodor Dostoevsky", "Constance Garnett"]
              },
              "files": [
                {
                  "name": "protected_copy.epub",
                  "format": "EPUB",
                  "private": "true",
                  "size": "1200000"
                },
                {
                  "name": "crime_djvu.txt",
                  "format": "DjVuTXT",
                  "size": "900000"
                },
                {
                  "name": "crime_open.epub",
                  "format": "EPUB",
                  "size": "780000"
                }
              ]
            }
            """.trimIndent()
        )

        val book = ArchiveBooksProvider.parseEbookMetadataJson(doc, root)
        assertNotNull(book)
        book!!
        assertEquals(BookMediaType.EBOOK, book.mediaType)
        assertEquals("EPUB", book.sourceFormat)
        assertEquals(
            "https://ia800300.us.archive.org/4/items/crime_punishment_demo/crime_open.epub",
            book.downloadUrl
        )
    }

    @Test
    fun epubParserExtractsOrderedSpineChaptersAndDecodesEntities() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>White Nights</dc:title>
                    <dc:creator>Fyodor Dostoevsky</dc:creator>
                  </metadata>
                  <manifest>
                    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                    <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine toc="ncx">
                    <itemref idref="ch1"/>
                    <itemref idref="ch2"/>
                  </spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/toc.ncx"))
            zip.write(
                """
                <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
                  <navMap>
                    <navPoint id="n1"><navLabel><text>First Night</text></navLabel><content src="ch1.xhtml"/></navPoint>
                    <navPoint id="n2"><navLabel><text>Second Night</text></navLabel><content src="ch2.xhtml"/></navPoint>
                  </navMap>
                </ncx>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zip.write(
                """
                <html><body>
                <h2>Night I</h2>
                <p>It was a wonderful night &mdash; one such as we only know when we&rsquo;re young.</p>
                <p>The sky looked &#x201C;clear&#x201D; over Petersburg.</p>
                </body></html>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/ch2.xhtml"))
            zip.write(
                """
                <html><body>
                <p>Wait till the second night begins.</p>
                </body></html>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()
        }

        val parsed = EpubTextParser.parseEpub(ByteArrayInputStream(baos.toByteArray()))
        assertEquals("White Nights", parsed.title)
        assertEquals("Fyodor Dostoevsky", parsed.author)
        assertEquals(2, parsed.chapters.size)
        assertEquals("First Night", parsed.chapters[0].title)
        assertTrue(parsed.chapters[0].bodyParagraphs.any { it.contains("wonderful night — one") })
        assertTrue(parsed.chapters[0].bodyParagraphs.any { it.contains("“clear”") })
        assertEquals("Second Night", parsed.chapters[1].title)
    }

    @Test
    fun plainTextBookParserSplitsChaptersAndStripsGutenbergHeader() {
        val sample = """
            *** START OF THIS PROJECT GUTENBERG EBOOK WHITE NIGHTS ***
            WHITE NIGHTS
            By Fyodor Dostoevsky

            CHAPTER I
            It was a warm evening in May.
            Wrapped lines belong in one paragraph.

            CHAPTER II
            On the embankment we met again.
            *** END OF THIS PROJECT GUTENBERG EBOOK WHITE NIGHTS ***
        """.trimIndent()

        val parsed = EpubTextParser.parsePlainTextBook(sample, "White Nights")
        assertTrue(parsed.chapters.size >= 2)
        val ch1 = parsed.chapters.first { it.title.startsWith("CHAPTER I") }
        assertTrue(ch1.bodyParagraphs.first().contains("Wrapped lines belong in one paragraph."))
        assertTrue(parsed.chapters.none { it.bodyParagraphs.any { p -> p.contains("END OF THIS PROJECT") } })
    }

    @Test
    fun pageScannedEpubChaptersCoalesceIntoReadableParts() {
        val rawPages = (0 until 150).map { idx ->
            com.shabeki.player.data.model.BookChapter(
                index = idx,
                title = "Section ${idx + 1}",
                bodyParagraphs = listOf("Page ${idx + 1} paragraph one with enough prose to simulate an OCR page.", "Second paragraph.")
            )
        }
        val merged = EpubTextParser.coalescePageScannedChapters(rawPages)
        assertEquals(10, merged.size)
        assertEquals("Part 01", merged[0].title)
        assertEquals("Part 10", merged[9].title)
        assertEquals(30, merged[0].bodyParagraphs.size)
    }

    @Test
    fun xmlBuilderFactoryToleratesUnsupportedXIncludeLikeAndroidLibcore() {
        val delegate = DocumentBuilderFactory.newInstance()
        val androidLikeFactory = object : DocumentBuilderFactory() {
            override fun newDocumentBuilder(): DocumentBuilder = delegate.newDocumentBuilder()
            override fun setNamespaceAware(awareness: Boolean) {
                super.setNamespaceAware(awareness)
                delegate.isNamespaceAware = awareness
            }
            override fun isNamespaceAware(): Boolean = delegate.isNamespaceAware
            override fun setAttribute(name: String?, value: Any?) = delegate.setAttribute(name, value)
            override fun getAttribute(name: String?): Any? = delegate.getAttribute(name)
            override fun setFeature(name: String?, value: Boolean) = delegate.setFeature(name, value)
            override fun getFeature(name: String?): Boolean = delegate.getFeature(name)
            override fun setXIncludeAware(state: Boolean) {
                throw UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\"")
            }
            override fun setExpandEntityReferences(expandEntityRef: Boolean) {
                throw UnsupportedOperationException("Unsupported on Android XML factory")
            }
        }

        val configured = newSecureXmlDocumentBuilderFactory(
            namespaceAware = true,
            disallowDoctype = false,
            baseFactory = androidLikeFactory
        )
        assertTrue(configured.isNamespaceAware)
        val doc = configured.newDocumentBuilder().parse(
            ByteArrayInputStream("""<package xmlns="http://www.idpf.org/2007/opf"><metadata/></package>""".toByteArray())
        )
        assertEquals("package", doc.documentElement.localName)
    }

    @Test
    fun epub3SubdirectoryOpfAndXhtmlSpineExtractCleanly() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val entries = listOf(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="epub/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                """.trimIndent(),
                "epub/content.opf" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Dracula</dc:title>
                        <dc:creator>Bram Stoker</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                        <item id="nav" href="toc.xhtml" media-type="application/xhtml+xml" properties="nav"/>
                        <item id="chapter-1.xhtml" href="text/chapter-1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="chapter-2.xhtml" href="text/chapter-2.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine toc="ncx">
                        <itemref idref="chapter-1.xhtml"/>
                        <itemref idref="chapter-2.xhtml"/>
                      </spine>
                    </package>
                """.trimIndent(),
                "epub/toc.ncx" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                      <navMap>
                        <navPoint id="np1"><navLabel><text>I</text></navLabel><content src="text/chapter-1.xhtml"/></navPoint>
                        <navPoint id="np2"><navLabel><text>II</text></navLabel><content src="text/chapter-2.xhtml"/></navPoint>
                      </navMap>
                    </ncx>
                """.trimIndent(),
                "epub/toc.xhtml" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <html xmlns="http://www.w3.org/1999/xhtml"><body><nav><ol>
                      <li><a href="text/chapter-1.xhtml">I</a></li>
                      <li><a href="text/chapter-2.xhtml">II</a></li>
                    </ol></nav></body></html>
                """.trimIndent(),
                "epub/text/chapter-1.xhtml" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <html xmlns="http://www.w3.org/1999/xhtml"><body>
                    <section><h2>Chapter I</h2>
                    <p>3 May. Bistritz.—Left Munich at 8:35 P.M., on 1st May, arriving at Vienna early next morning.</p>
                    </section></body></html>
                """.trimIndent(),
                "epub/text/chapter-2.xhtml" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <html xmlns="http://www.w3.org/1999/xhtml"><body>
                    <section><h2>Chapter II</h2>
                    <p>5 May.—I must have been asleep, for certainly if I had been fully awake I must have noticed.</p>
                    </section></body></html>
                """.trimIndent()
            )
            entries.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }

        val parsed = EpubTextParser.parseEpub(ByteArrayInputStream(baos.toByteArray()))
        assertEquals("Dracula", parsed.title)
        assertEquals("Bram Stoker", parsed.author)
        assertEquals(2, parsed.chapters.size)
        assertEquals("I", parsed.chapters[0].title)
        assertTrue(parsed.chapters[0].bodyParagraphs.any { it.contains("Bistritz.") })
        assertEquals("II", parsed.chapters[1].title)
        assertTrue(parsed.chapters[1].bodyParagraphs.any { it.contains("5 May.") })
    }

    @Test
    fun curatedOpenSourceGenreShelvesContainValidEpubsAndMojibakeTagsRepairCleanly() {
        ArchiveBooksProvider.Companion.OpenSourceBookGenre.entries.forEach { genre ->
            val items = ArchiveBooksProvider.curatedGenreShelf(genre)
            assertTrue("Expected non-empty shelf for ${genre.title}", items.isNotEmpty())
            items.forEach { book ->
                assertTrue("Expected epub format on ${book.title}", book.sourceFormat == "EPUB")
                assertTrue("Expected archiveId on ${book.title}", !book.archiveId.isNullOrBlank())
                assertTrue("Expected cover URL on ${book.title}", !book.coverUri.isNullOrBlank())
            }
        }

        assertEquals(
            "+-=÷× (TOUR COLLECTION)",
            LocalMediaProvider.repairUtf8Mojibake("+-=Ã·Ã— (TOUR COLLECTION)")
        )
        assertEquals("আমার সোনার বাংলা", LocalMediaProvider.repairUtf8Mojibake("আমার সোনার বাংলা"))
        assertEquals("Bill Evans", LocalMediaProvider.repairUtf8Mojibake("Bill Evans"))
    }
}
