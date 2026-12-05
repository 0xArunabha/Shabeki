package com.shabeki.player

import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BlockKind
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.PageTurnStyle
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.source.DictionaryProvider
import com.shabeki.player.data.source.EpubTextParser
import com.shabeki.player.data.source.formatBatchImportSummary
import com.shabeki.player.data.source.inferLocalBookFormat
import com.shabeki.player.ui.reader.MeasuredBlock
import com.shabeki.player.ui.reader.computeMeasuredSampleWpm
import com.shabeki.player.ui.reader.computePageCurlGeometry
import com.shabeki.player.ui.reader.computeReaderTextMetrics
import com.shabeki.player.ui.reader.containsBengaliScript
import com.shabeki.player.ui.reader.findSentenceIndexForPosition
import com.shabeki.player.ui.reader.formatBookNotesText
import com.shabeki.player.ui.reader.highlightRangeForItem
import com.shabeki.player.ui.reader.isBengaliChapter
import com.shabeki.player.ui.reader.minutesLeft
import com.shabeki.player.ui.reader.minutesLeftInBook
import com.shabeki.player.ui.reader.normalizeWordForLookup
import com.shabeki.player.ui.reader.pageAnchor
import com.shabeki.player.ui.reader.pageIndexFor
import com.shabeki.player.ui.reader.paginate
import com.shabeki.player.ui.reader.searchBook
import com.shabeki.player.ui.reader.splitChapterIntoSpeechSentences
import com.shabeki.player.ui.reader.summarizeDailyReading
import com.shabeki.player.ui.reader.wordBoundsAt
import com.shabeki.player.ui.screens.estimateBookTimeLeftLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReaderTest {

    /** A block of [lines] lines, 10 px and 10 characters each. */
    private fun block(lines: Int, spaceBefore: Float = 0f, keepWithNext: Boolean = false) = MeasuredBlock(
        lineTops = FloatArray(lines) { it * 10f },
        lineBottoms = FloatArray(lines) { (it + 1) * 10f },
        lineStarts = IntArray(lines) { it * 10 },
        textLength = lines * 10,
        spaceBefore = spaceBefore,
        keepWithNext = keepWithNext
    )

    @Test
    fun longParagraphSplitsAcrossPages() {
        val pages = paginate(listOf(block(25)), 100f)
        assertEquals(3, pages.size)
        assertEquals(0, pages[0].slices.single().firstLine)
        assertEquals(10, pages[1].slices.single().firstLine)
        assertEquals(25, pages[2].slices.single().endLine)
    }

    @Test
    fun noSingleLineIsStranded() {
        // 9 lines used, 2 line paragraph: one line would fit, so the whole paragraph moves.
        val moved = paginate(listOf(block(9), block(2)), 100f)
        assertEquals(1, moved[0].slices.size)
        assertEquals(2, moved[1].slices.single().endLine)
        // 11 lines on a 10 line page: carry two lines over, not one.
        val split = paginate(listOf(block(11)), 100f)
        assertEquals(9, split[0].slices.single().endLine)
    }

    @Test
    fun headingStaysWithFollowingText() {
        val pages = paginate(listOf(block(8), block(1, keepWithNext = true), block(5)), 100f)
        assertEquals(listOf(0), pages[0].slices.map { it.block })
        assertEquals(listOf(1, 2), pages[1].slices.map { it.block })
    }

    @Test
    fun linesTallerThanThePageStillMakeProgress() {
        val pages = paginate(listOf(block(3), block(0), block(2)), 4f)
        assertEquals(5, pages.size)
    }

    @Test
    fun randomLayoutsKeepEveryLineOnceAndInOrder() {
        val random = Random(7)
        repeat(3000) {
            val blocks = List(1 + random.nextInt(12)) {
                block(random.nextInt(30), random.nextInt(3) * 5f, random.nextInt(5) == 0)
            }
            val height = 5f + random.nextInt(200)
            val pages = paginate(blocks, height)
            val seen = pages.flatMap { p -> p.slices.flatMap { s -> (s.firstLine until s.endLine).map { s.block to it } } }
            val expected = blocks.flatMapIndexed { i, b -> (0 until b.lineCount).map { i to it } }
            assertEquals(expected, seen)
            pages.forEach { page ->
                assertTrue(page.slices.isNotEmpty())
                page.slices.forEach { s ->
                    val bottom = s.top + (s.endLine - s.firstLine) * 10f
                    if (height >= 10f) assertTrue("overflow $bottom > $height", bottom <= height + 0.5f)
                }
            }
            // Saving a page's anchor and reopening must not drift.
            pages.forEachIndexed { index, page ->
                val (b, c) = pageAnchor(page)
                val back = pageIndexFor(pages, b, c)
                assertEquals(pageAnchor(pages[index]), pageAnchor(pages[back]))
            }
        }
    }

    @Test
    fun positionPastTheEndOpensLastPage() {
        val pages = paginate(listOf(block(25)), 100f)
        assertEquals(2, pageIndexFor(pages, 99, Int.MAX_VALUE))
        assertEquals(1, pageIndexFor(pages, 0, 105))
    }

    @Test
    fun searchFindsEveryMatchAndSkipsEchoedTitles() {
        val chapters = listOf(
            BookChapter(0, "Night", listOf("Night", "A night, another NIGHT."), kinds = mapOf(0 to BlockKind.TITLE_ECHO))
        )
        val hits = searchBook(chapters, "night")
        assertEquals(2, hits.size)
        assertEquals(1, hits[0].paragraph)
        assertEquals(2, hits[0].charOffset)
        assertTrue(searchBook(chapters, "n").isEmpty())
    }

    @Test
    fun minutesLeftRoundsUp() {
        val chapter = BookChapter(0, "c", listOf(List(221) { "word" }.joinToString(" ")))
        assertEquals(2, minutesLeft(chapter, 0))
        assertEquals(0, minutesLeft(chapter, 1))
    }

    private fun epub(files: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun book(body: String, extra: Map<String, String> = emptyMap(), navItem: String = "") = epub(
        mapOf(
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="O/c.opf"/></rootfiles></container>""",
            "O/c.opf" to """<package xmlns="http://www.idpf.org/2007/opf"><metadata/><manifest>$navItem
                <item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest>
                <spine><itemref idref="a"/></spine></package>""",
            "O/a.xhtml" to body
        ) + extra
    )

    @Test
    fun parserKeepsBookFormatting() {
        val html = """<html><head><title>x</title></head><body>
            <h1>Chapter One</h1>
            <p><span>T</span>he <i>quiet</i>, <b>bold</b> start
               continues here.</p>
            <hr/>
            <blockquote><p>A quoted line.</p></blockquote>
            <p>Roses are red,<br/>violets are blue.</p>
            <p>* * *</p>
            <p>Tom &amp; Huck &lt;home&gt;</p>
            </body></html>"""
        val chapter = EpubTextParser.parseEpub(ByteArrayInputStream(book(html))).chapters.single()
        val p = chapter.bodyParagraphs
        assertEquals("Chapter One", chapter.title)
        assertEquals(BlockKind.TITLE_ECHO, chapter.kinds[0])
        assertEquals("The quiet, bold start continues here.", p[1])
        val runs = chapter.emphasis.getValue(1)
        assertEquals("quiet", p[1].substring(runs[0].start, runs[0].end))
        assertTrue(runs[0].italic)
        assertEquals("bold", p[1].substring(runs[1].start, runs[1].end))
        assertTrue(runs[1].bold)
        assertTrue(2 in chapter.sceneBreaks)
        assertEquals(BlockKind.QUOTE, chapter.kinds[2])
        assertEquals("Roses are red,\nviolets are blue.", p[3])
        assertEquals(BlockKind.VERSE, chapter.kinds[3])
        assertEquals(BlockKind.SEPARATOR, chapter.kinds[4])
        assertEquals("Tom & Huck <home>", p[5])
    }

    @Test
    fun doubleBreaksStartANewParagraph() {
        val html = "<html><body><div>First paragraph.<br/><br/>\n  Second paragraph.<br />\n<br />Third.<br/></div></body></html>"
        val chapter = EpubTextParser.parseEpub(ByteArrayInputStream(book(html))).chapters.single()
        assertEquals(listOf("First paragraph.", "Second paragraph.", "Third."), chapter.bodyParagraphs)
        assertTrue(chapter.kinds.isEmpty())
    }

    @Test
    fun parserReadsEpub3ContentsTitles() {
        val bytes = book(
            body = "<html><body><p>Text.</p></body></html>",
            extra = mapOf("O/nav.xhtml" to """<html><body><nav epub:type="toc"><ol><li><a href="a.xhtml#s">The <em>Real</em> Title</a></li></ol></nav></body></html>"""),
            navItem = """<item id="n" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>"""
        )
        assertEquals("The Real Title", EpubTextParser.parseEpub(ByteArrayInputStream(bytes)).chapters.single().title)
    }

    @Test
    fun oversizedSectionIsReportedInsteadOfSilentlyDropped() {
        val huge = "<html><body><p>" + "a ".repeat(5_000_000) + "</p></body></html>"
        val bytes = book("<html><body><p>Small.</p></body></html>", extra = mapOf("O/huge.xhtml" to huge))
        val chapters = EpubTextParser.parseEpub(ByteArrayInputStream(bytes)).chapters
        assertEquals(EpubTextParser.TRUNCATED_CHAPTER_TITLE, chapters.last().title)
    }

    @Test
    fun plainTextUnderscoresBecomeItalics() {
        val parsed = EpubTextParser.parsePlainTextBook("He was _very_ sure about file_name_here.\n\n* * *\n\nDone.", "t")
        val chapter = parsed.chapters.single()
        assertEquals("He was very sure about file_name_here.", chapter.bodyParagraphs[0])
        assertEquals(1, chapter.emphasis.getValue(0).size)
        assertEquals(BlockKind.SEPARATOR, chapter.kinds[1])
    }

    @Test
    fun tallPictureStaysOnItsOwnPageWhileSmallPictureShares() {
        val smallPic = MeasuredBlock(
            lineTops = floatArrayOf(0f),
            lineBottoms = floatArrayOf(35f),
            lineStarts = intArrayOf(0),
            textLength = 0,
            soloPage = false
        )
        val tallPic = MeasuredBlock(
            lineTops = floatArrayOf(0f),
            lineBottoms = floatArrayOf(80f),
            lineStarts = intArrayOf(0),
            textLength = 0,
            soloPage = true
        )
        val pages = paginate(listOf(block(3), smallPic, tallPic, block(2)), 100f)
        // Page 0 holds the 3 lines + the small picture; Page 1 holds only the tall picture; Page 2 holds the remaining prose.
        assertEquals(3, pages.size)
        assertEquals(listOf(0, 1), pages[0].slices.map { it.block })
        assertEquals(listOf(2), pages[1].slices.map { it.block })
        assertEquals(listOf(3), pages[2].slices.map { it.block })
    }

    @Test
    fun parserExtractsCoverAndRelativeInlineImages() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write("""<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(
                """
                <package xmlns="http://www.idpf.org/2007/opf">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Illustrated Tale</dc:title></metadata>
                  <manifest>
                    <item id="cov" href="Images/cover.png" properties="cover-image" media-type="image/png"/>
                    <item id="fig" href="Images/plate1.png" media-type="image/png"/>
                    <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine><itemref idref="ch1"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/Text/ch1.xhtml"))
            zip.write(
                """<html><body><h1>One</h1><p>Before</p><img src="../Images/plate1.png" alt="Plate One"/><p>After</p></body></html>"""
                    .toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/Images/cover.png"))
            zip.write(fakePng)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/Images/plate1.png"))
            zip.write(fakePng)
            zip.closeEntry()
        }
        val parsed = EpubTextParser.parseEpub(ByteArrayInputStream(out.toByteArray()))
        assertEquals("oebps/images/cover.png", parsed.coverImagePath)
        val ch = parsed.chapters.single()
        assertEquals(BlockKind.IMAGE, ch.kinds[2])
        assertEquals("oebps/images/plate1.png", ch.images[2]?.path)
        assertEquals("Plate One", ch.images[2]?.altText)
        assertEquals("Before", ch.bodyParagraphs[1])
        assertEquals("After", ch.bodyParagraphs[3])
    }

    @Test
    fun bengaliTextDetectsScriptAddsLineSpacingAndDisablesHyphens() {
        val bengaliChapter = BookChapter(
            index = 0,
            title = "প্রথম অধ্যায়",
            bodyParagraphs = listOf("অনেক দিন আগে বাংলার একটি গ্রামে দুটি ভাই বাস করত।")
        )
        val englishChapter = BookChapter(
            index = 0,
            title = "Chapter One",
            bodyParagraphs = listOf("It was a bright cold day in April.")
        )
        assertTrue(containsBengaliScript("পথের পাঁচালী"))
        assertTrue(!containsBengaliScript("Pather Panchali"))
        assertTrue(isBengaliChapter(bengaliChapter))
        assertTrue(!isBengaliChapter(englishChapter))

        val prefs = ReaderPrefs()
        val bnMetrics = computeReaderTextMetrics(prefs, isBengali = true)
        val enMetrics = computeReaderTextMetrics(prefs, isBengali = false)
        assertTrue(bnMetrics.spacingMultiplier > enMetrics.spacingMultiplier)
        assertTrue(!bnMetrics.enableHyphens)
        assertTrue(enMetrics.enableHyphens)
    }

    @Test
    fun wordSelectionPreservesEnglishAndBengaliConjuncts() {
        val enText = "It's “unravelling,” he said."
        val enRange = wordBoundsAt(enText, 8)
        assertEquals("unravelling", enText.substring(enRange))
        assertEquals("unravelling", normalizeWordForLookup("“unravelling,”"))

        val bnText = "আমার সোনার বাংলা।"
        // Inside "বাংলা" (starts at index 11, 'া' at index 12, 'ং' at index 13)
        val bnStart = bnText.indexOf("বাংলা")
        val bnRange = wordBoundsAt(bnText, bnStart + 2)
        assertEquals("বাংলা", bnText.substring(bnRange))
    }

    @Test
    fun highlightMappingAndNotesExportWorkCleanly() {
        val hl = BookHighlightEntity(
            id = 1L,
            bookId = "b1",
            chapterIndex = 0,
            itemIndex = 1,
            startChar = 4,
            endChar = 10,
            endItemIndex = 2,
            colorId = "ROSE",
            selectedText = "quiet start\nnext para",
            note = "Opening imagery",
            chapterTitle = "Chapter I",
            createdAtMs = 1L,
            updatedAtMs = 2L
        )
        assertEquals(4 until 20, highlightRangeForItem(hl, 1, 20))
        assertEquals(0 until 10, highlightRangeForItem(hl, 2, 18))
        assertEquals(null, highlightRangeForItem(hl, 3, 18))

        val exported = formatBookNotesText("Test Book", "Author Name", listOf(hl))
        assertTrue(exported.contains("Test Book"))
        assertTrue(exported.contains("[Chapter I]"))
        assertTrue(exported.contains("Note: Opening imagery"))
    }

    @Test
    fun dictionaryJsonParsesMeaningsAndPhoneticOffline() {
        val raw = """
            [
              {
                "word": "kissa",
                "phonetic": "/ˈkɪsə/",
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "A small traditional Japanese coffee house.",
                        "example": "They spent the evening at a jazz kissa."
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()
        val entry = DictionaryProvider.parseDictionaryJson(raw)
        assertEquals("kissa", entry?.word)
        assertEquals("/ˈkɪsə/", entry?.phonetic)
        assertEquals("noun", entry?.meanings?.single()?.partOfSpeech)
        assertEquals("They spent the evening at a jazz kissa.", entry?.meanings?.single()?.definitions?.single()?.example)
        assertEquals(null, DictionaryProvider.parseDictionaryJson("{\"title\":\"No Definitions Found\"}"))
    }

    @Test
    fun speechSentenceSplitterHandlesEnglishBengaliAndResumesFromPage() {
        val ch = BookChapter(
            index = 1,
            title = "Chapter 2",
            bodyParagraphs = listOf(
                "Chapter 2",
                "Mr. Smith paid 3.50 today. Then he left!",
                "আমি বই পড়ছি। তুমি কেমন আছ?"
            ),
            kinds = mapOf(0 to BlockKind.TITLE_ECHO)
        )
        val sentences = splitChapterIntoSpeechSentences(ch)
        assertEquals(5, sentences.size)
        assertEquals("Chapter 2", sentences[0].text)
        assertEquals(0, sentences[0].itemIndex)
        assertEquals("Mr. Smith paid 3.50 today.", sentences[1].text)
        assertEquals(2, sentences[1].itemIndex)
        assertEquals("Then he left!", sentences[2].text)
        assertEquals("আমি বই পড়ছি।", sentences[3].text)
        assertEquals(3, sentences[3].itemIndex)
        assertEquals("তুমি কেমন আছ?", sentences[4].text)

        // Starting from item 2, char 27 picks "Then he left!"
        val startIdx = findSentenceIndexForPosition(sentences, 1, 2, 27)
        assertEquals(2, startIdx)
    }

    @Test
    fun measuredReadingSpeedReplacesFixedWpmAndEstimatesBookTimeLeft() {
        assertEquals(null, computeMeasuredSampleWpm(10, 10_000L))
        assertEquals(null, computeMeasuredSampleWpm(100, 1_500L))
        assertEquals(null, computeMeasuredSampleWpm(100, 300_000L))
        assertEquals(300, computeMeasuredSampleWpm(150, 30_000L))

        val chapter = BookChapter(0, "c", listOf(List(300) { "word" }.joinToString(" ")))
        assertEquals(1, minutesLeft(chapter, 0, wordsPerMinute = 300))
        assertEquals(2, minutesLeft(chapter, 0, wordsPerMinute = 150))

        assertEquals(5, minutesLeftInBook(totalWords = 3000, progressFraction = 0.5f, wordsPerMinute = 300))
        assertEquals(0, minutesLeftInBook(totalWords = 3000, progressFraction = 1.0f, wordsPerMinute = 300))
    }

    @Test
    fun bookTimeLeftLabelCoversEbookAudiobookAndFinishedMark() {
        val ebook = BookItem(id = "eb1", title = "Gora", author = "Tagore", mediaType = BookMediaType.EBOOK)
        assertEquals(
            "~15m left",
            estimateBookTimeLeftLabel(
                ebook,
                BookProgress(bookId = "eb1", progressFraction = 0.5f, totalWords = 9000),
                measuredWpm = 300
            )
        )
        assertEquals(
            "Finished",
            estimateBookTimeLeftLabel(
                ebook,
                BookProgress(bookId = "eb1", progressFraction = 0.5f, isFinished = true, totalWords = 9000),
                measuredWpm = 300
            )
        )

        val audiobook = BookItem(
            id = "ab1",
            title = "Crime & Punishment",
            author = "Dostoevsky",
            mediaType = BookMediaType.AUDIOBOOK,
            totalDurationMs = 120 * 60_000L
        )
        assertEquals(
            "1h 30m left",
            estimateBookTimeLeftLabel(audiobook, BookProgress(bookId = "ab1", progressFraction = 0.25f))
        )
        assertEquals(
            "1m left",
            estimateBookTimeLeftLabel(audiobook, BookProgress(bookId = "ab1", progressFraction = 0.99f))
        )
        assertEquals(
            "Finished",
            estimateBookTimeLeftLabel(audiobook, BookProgress(bookId = "ab1", progressFraction = 0.995f))
        )
    }

    @Test
    fun dailyReadingSummaryAggregatesTodaySevenDaysAndAllTime() {
        val today = LocalDate.of(2026, 12, 2)
        val stats = listOf(
            DailyReadingStat("2026-12-02", readingSeconds = 750L),   // today = 13m (12.5 -> 13)
            DailyReadingStat("2026-11-29", readingSeconds = 600L),   // within 7d = 10m
            DailyReadingStat("2026-11-26", readingSeconds = 120L),   // earliest of 7d = 2m
            DailyReadingStat("2026-11-20", readingSeconds = 1800L)   // older than 7d = 30m
        )
        val summary = summarizeDailyReading(stats, today = today)
        assertEquals(13, summary.todayMinutes)
        assertEquals(25, summary.sevenDayMinutes)
        assertEquals(55, summary.totalMinutes)
        assertEquals(7, summary.recentDays.size)
        assertEquals("2026-11-26", summary.recentDays.first().dateIso)
        assertEquals("2026-12-02", summary.recentDays.last().dateIso)
    }

    @Test
    fun bookImportDetectionAndBatchSummaryHandleOpenWithAndMultipleBooks() {
        assertEquals("EPUB", inferLocalBookFormat("Brothers_Karamazov.EPUB"))
        assertEquals("TXT", inferLocalBookFormat("notes.txt"))
        assertEquals("EPUB", inferLocalBookFormat("document", mimeType = "application/epub+zip"))
        assertEquals("EPUB", inferLocalBookFormat("12345", mimeType = "application/x-epub+zip"))
        assertEquals("TXT", inferLocalBookFormat("share_item", mimeType = "text/plain; charset=utf-8"))
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertEquals("EPUB", inferLocalBookFormat("blob", mimeType = "application/octet-stream", headBytes = zipHeader))
        assertEquals(null, inferLocalBookFormat("image.png", mimeType = "image/png", headBytes = byteArrayOf(0x89.toByte(), 0x50)))
        assertEquals(null, inferLocalBookFormat("unknown.bin", mimeType = "application/octet-stream", headBytes = byteArrayOf(0x00, 0x01, 0x02, 0x03)))

        assertEquals("Pick an EPUB or TXT file.", formatBatchImportSummary(emptyList(), 2))
        assertEquals("Saved 'Gora'", formatBatchImportSummary(listOf("Gora"), 0))
        assertEquals(
            "Saved 'Gora'. 1 unsupported skipped.",
            formatBatchImportSummary(listOf("Gora"), 1)
        )
        assertEquals(
            "Saved 3 books",
            formatBatchImportSummary(listOf("Book 1", "Book 2", "Book 3"), 0)
        )
        assertEquals(
            "Saved 2 books. 1 unsupported skipped.",
            formatBatchImportSummary(listOf("Book 1", "Book 2"), 1)
        )
    }

    @Test
    fun thousandPageBookParsesSplitsAndPaginatesQuickly() {
        // ~250,000 words (~1,000 paperback pages) inside a plain-text volume with chapter splits
        val paragraph = "The silver light of late autumn rested quietly upon the wooden sill while pages turned without hesitation. " +
            "Every distant clock along the canal struck the hour in calm succession across the misty square."
        val bigText = buildString(1_800_000) {
            appendLine("Synthetic Thousand Page Edition")
            appendLine()
            for (i in 1..7_500) {
                append(paragraph).appendLine()
                appendLine()
            }
        }
        val parseStartMs = System.nanoTime() / 1_000_000L
        val parsed = EpubTextParser.parsePlainTextBook(bigText, "Thousand Page Test")
        val parseElapsedMs = (System.nanoTime() / 1_000_000L) - parseStartMs

        assertTrue("Expected >= 240,000 words, got ${parsed.totalWords}", parsed.totalWords >= 240_000)
        assertTrue("Expected oversized book to split into multiple chapters, got ${parsed.chapters.size}", parsed.chapters.size >= 15)
        assertTrue("Parsing took ${parseElapsedMs}ms (expected < 10000ms)", parseElapsedMs < 10_000L)

        // Paginate across chapters into 1,000+ simulated pages (12 lines per page across ~13,000 lines)
        val paginateStartMs = System.nanoTime() / 1_000_000L
        var totalPages = 0
        parsed.chapters.forEach { ch ->
            val blocks = ch.bodyParagraphs.indices.map { block(lines = 6, spaceBefore = 8f) }
            totalPages += paginate(blocks, pageHeight = 150f).size
        }
        val paginateElapsedMs = (System.nanoTime() / 1_000_000L) - paginateStartMs

        assertTrue("Expected >= 1000 pages across book, got $totalPages", totalPages >= 1000)
        assertTrue("Pagination took ${paginateElapsedMs}ms (expected < 5000ms)", paginateElapsedMs < 5_000L)
    }

    @Test
    fun pageCurlIsDefaultTurnStyleAndDiagonalFoldGeometryIsValid() {
        assertEquals(PageTurnStyle.CURL, ReaderPrefs().turnStyle)

        val start = computePageCurlGeometry(
            progress = 0f,
            width = 1000f,
            height = 2000f,
            anchorYFraction = 0.85f,
            maxCurlWidthPx = 180f
        )
        assertEquals(1000f, start.topCreaseX, 0.01f)
        assertEquals(1000f, start.bottomCreaseX, 0.01f)
        assertEquals(0f, start.archFactor, 0.001f)

        val midBottomGrab = computePageCurlGeometry(
            progress = 0.5f,
            width = 1000f,
            height = 2000f,
            anchorYFraction = 0.85f,
            maxCurlWidthPx = 180f
        )
        assertTrue(midBottomGrab.bottomCreaseX < midBottomGrab.topCreaseX)
        assertTrue(midBottomGrab.normalX < 0f)
        assertTrue(midBottomGrab.flapWidth > 100f)

        val end = computePageCurlGeometry(
            progress = 1f,
            width = 1000f,
            height = 2000f,
            anchorYFraction = 0.85f,
            maxCurlWidthPx = 180f
        )
        assertEquals(0f, end.topCreaseX, 0.01f)
        assertEquals(0f, end.bottomCreaseX, 0.01f)
        assertTrue(end.archFactor < 0.001f)
    }
}
