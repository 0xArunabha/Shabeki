package com.kissa.player

import com.kissa.player.data.model.BlockKind
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.source.EpubTextParser
import com.kissa.player.ui.reader.MeasuredBlock
import com.kissa.player.ui.reader.minutesLeft
import com.kissa.player.ui.reader.pageAnchor
import com.kissa.player.ui.reader.pageIndexFor
import com.kissa.player.ui.reader.paginate
import com.kissa.player.ui.reader.searchBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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
}
