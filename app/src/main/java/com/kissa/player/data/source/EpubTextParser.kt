package com.kissa.player.data.source

import com.kissa.player.data.model.BlockKind
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.TextEmphasis
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin EPUB & Plain-Text E-Book parser built on JDK `ZipInputStream` + DOM XML,
 * keeping book parsing dependency-free and testable across JVM & Android.
 */
object EpubTextParser {

    data class ParsedBookContent(
        val title: String?,
        val author: String?,
        val chapters: List<BookChapter>
    )

    private const val MAX_EPUB_IN_MEMORY_BYTES = 24 * 1024 * 1024
    private const val MAX_EPUB_ENTRY_BYTES = 8 * 1024 * 1024
    internal const val TRUNCATED_CHAPTER_TITLE = "Not all of this book loaded"

    private class ZipContent(val entries: Map<String, ByteArray>, val truncated: Boolean)

    fun parseEpub(input: InputStream, fallbackTitle: String = "Untitled Book"): ParsedBookContent {
        val zip = readZipEntries(input)
        val entries = zip.entries
        if (entries.isEmpty()) {
            return ParsedBookContent(fallbackTitle, null, emptyList())
        }

        val opfPath = findOpfPath(entries)
        val opfBytes = opfPath?.let { entries[normalizeZipPath(it)] }
            ?: entries.entries.firstOrNull { it.key.endsWith(".opf", ignoreCase = true) }?.value
        val opfDir = opfPath?.substringBeforeLast('/', "")?.let {
            if (it == opfPath) "" else it
        }.orEmpty()

        if (opfBytes == null) {
            val htmlFallback = entries.entries
                .filter { it.key.endsWith(".xhtml", true) || it.key.endsWith(".html", true) || it.key.endsWith(".htm", true) }
                .sortedBy { it.key }
                .mapIndexedNotNull { idx, (name, bytes) ->
                    htmlToChapter(idx, bytes.toString(Charsets.UTF_8), name.substringAfterLast('/'))
                }
            return ParsedBookContent(fallbackTitle, null, htmlFallback)
        }

        val opfDoc = runCatching {
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
            }.newDocumentBuilder().parse(ByteArrayInputStream(opfBytes))
        }.getOrNull() ?: return ParsedBookContent(fallbackTitle, null, emptyList())

        val title = firstTextByLocalName(opfDoc.documentElement, "title")?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val author = firstTextByLocalName(opfDoc.documentElement, "creator")?.takeIf { it.isNotBlank() }

        val manifestHrefById = HashMap<String, String>()
        var ncxHref: String? = null
        var navHref: String? = null
        val itemNodes = opfDoc.getElementsByTagNameNS("*", "item")
        val fallbackItemNodes = if (itemNodes.length == 0) opfDoc.getElementsByTagName("item") else itemNodes
        for (i in 0 until fallbackItemNodes.length) {
            val el = fallbackItemNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("id")
            val href = decodeHref(el.getAttribute("href"))
            val mediaType = el.getAttribute("media-type")
            if (id.isNotBlank() && href.isNotBlank()) {
                val resolved = resolveRelativePath(opfDir, href)
                manifestHrefById[id] = resolved
                if (mediaType.contains("dtbncx", ignoreCase = true) || href.endsWith(".ncx", true)) {
                    ncxHref = resolved
                }
                if (el.getAttribute("properties").split(' ').contains("nav")) {
                    navHref = resolved
                }
            }
        }

        val ncxTitles = ncxHref?.let { entries[normalizeZipPath(it)] }?.let {
            parseNcxTitles(it, opfDir)
        }.orEmpty()
        // EPUB 3 books may list their contents only in a navigation document.
        val tocTitlesByPath = ncxTitles.ifEmpty {
            navHref?.let { path ->
                entries[normalizeZipPath(path)]?.let {
                    parseNavTitles(it.toString(Charsets.UTF_8), path.substringBeforeLast('/', ""))
                }
            }.orEmpty()
        }

        val spinePaths = mutableListOf<String>()
        val itemRefNodes = opfDoc.getElementsByTagNameNS("*", "itemref")
        val fallbackRefNodes = if (itemRefNodes.length == 0) opfDoc.getElementsByTagName("itemref") else itemRefNodes
        for (i in 0 until fallbackRefNodes.length) {
            val el = fallbackRefNodes.item(i) as? Element ?: continue
            val idRef = el.getAttribute("idref")
            manifestHrefById[idRef]?.let { spinePaths += it }
        }

        val rawChapters = mutableListOf<BookChapter>()
        var chapterIdx = 0
        spinePaths.forEach { path ->
            val cleanPath = normalizeZipPath(path.substringBefore('#'))
            val bytes = entries[cleanPath] ?: return@forEach
            val tocTitle = tocTitlesByPath[cleanPath]
            val parsed = htmlToChapter(
                index = chapterIdx,
                html = bytes.toString(Charsets.UTF_8),
                fallbackTitle = tocTitle ?: "Section ${chapterIdx + 1}",
                preferredTitle = tocTitle
            )
            if (parsed != null && parsed.bodyParagraphs.isNotEmpty()) {
                rawChapters += parsed
                chapterIdx++
            }
        }

        var finalChapters = coalescePageScannedChapters(rawChapters)
        if (zip.truncated) {
            finalChapters = finalChapters + BookChapter(
                index = finalChapters.size,
                title = TRUNCATED_CHAPTER_TITLE,
                bodyParagraphs = listOf(
                    "This edition is too large to open completely, so some sections are missing."
                )
            )
        }

        return ParsedBookContent(
            title = title,
            author = author,
            chapters = finalChapters
        )
    }

    /**
     * Internet Archive auto-OCR EPUBs often emit one XHTML spine file per scanned physical page
     * (e.g. 500+ tiny chapters). When a book has >80 short spine items, coalesce consecutive pages
     * into comfortable reading sections (~15 pages / ~3,200 words) so navigation stays readable.
     */
    internal fun coalescePageScannedChapters(rawChapters: List<BookChapter>): List<BookChapter> {
        if (rawChapters.size <= 80) return rawChapters
        val avgChars = rawChapters.sumOf { ch -> ch.bodyParagraphs.sumOf { it.length } } / rawChapters.size.coerceAtLeast(1)
        if (avgChars > 2400) return rawChapters

        val grouped = mutableListOf<BookChapter>()
        var currentParas = mutableListOf<String>()
        var currentWords = 0
        var pagesInBatch = 0
        var currentTitle: String? = null
        var kinds = HashMap<Int, BlockKind>()
        var emphasis = HashMap<Int, List<TextEmphasis>>()
        var breaks = HashSet<Int>()

        for (ch in rawChapters) {
            if (currentTitle == null) {
                val genericSection = Regex("""^(Section|Page)\s+\d+$""", RegexOption.IGNORE_CASE).matches(ch.title)
                currentTitle = if (!genericSection) ch.title else null
            }
            val shift = currentParas.size
            ch.kinds.forEach { (i, kind) -> kinds[i + shift] = kind }
            ch.emphasis.forEach { (i, runs) -> emphasis[i + shift] = runs }
            ch.sceneBreaks.forEach { breaks.add(it + shift) }
            currentParas.addAll(ch.bodyParagraphs)
            currentWords += ch.bodyParagraphs.sumOf { p -> p.split(Regex("\\s+")).size }
            pagesInBatch++
            if (pagesInBatch >= 15 || currentWords >= 3200) {
                val idx = grouped.size
                grouped += BookChapter(
                    index = idx,
                    title = currentTitle ?: "Part ${(idx + 1).toString().padStart(2, '0')}",
                    bodyParagraphs = currentParas,
                    kinds = kinds,
                    emphasis = emphasis,
                    sceneBreaks = breaks
                )
                kinds = HashMap()
                emphasis = HashMap()
                breaks = HashSet()
                currentParas = mutableListOf()
                currentWords = 0
                pagesInBatch = 0
                currentTitle = null
            }
        }
        if (currentParas.isNotEmpty()) {
            val idx = grouped.size
            grouped += BookChapter(
                index = idx,
                title = currentTitle ?: "Part ${(idx + 1).toString().padStart(2, '0')}",
                bodyParagraphs = currentParas,
                kinds = kinds,
                emphasis = emphasis,
                sceneBreaks = breaks
            )
        }
        return grouped
    }

    fun parsePlainTextBook(rawText: String, fallbackTitle: String = "Full Text"): ParsedBookContent {
        val cleaned = stripGutenbergChrome(rawText).replace("\r\n", "\n").trim()
        if (cleaned.isBlank()) {
            return ParsedBookContent(fallbackTitle, null, emptyList())
        }

        val chapterHeadingRegex = Regex(
            """^\s*(CHAPTER|PART|BOOK|ACT|LETTER|STAVE|CANTO)\s+([IVXLC0-9]+|[A-Z][A-Za-z-]+)(?:[\s.:—\-]+(.*))?$""",
            RegexOption.IGNORE_CASE
        )

        val lines = cleaned.lines()
        val sections = mutableListOf<Pair<String, MutableList<String>>>()
        var currentTitle = "Opening"
        var currentBuffer = mutableListOf<String>()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.length in 5..90 && chapterHeadingRegex.matches(trimmed)) {
                if (currentBuffer.isNotEmpty()) {
                    val body = joinWrappedLinesToParagraphs(currentBuffer)
                    if (body.isNotEmpty()) {
                        sections += currentTitle to body.toMutableList()
                    }
                    currentBuffer = mutableListOf()
                }
                currentTitle = trimmed
            } else {
                currentBuffer += line
            }
        }
        if (currentBuffer.isNotEmpty()) {
            val body = joinWrappedLinesToParagraphs(currentBuffer)
            if (body.isNotEmpty()) {
                sections += currentTitle to body.toMutableList()
            }
        }

        // If no chapter headings detected (e.g., _djvu.txt or short story), chunk paragraphs cleanly
        val finalChapters = if (sections.size <= 1) {
            val allParagraphs = joinWrappedLinesToParagraphs(lines)
            if (allParagraphs.isEmpty()) {
                emptyList()
            } else {
                chunkParagraphsIntoChapters(allParagraphs, fallbackTitle)
            }
        } else {
            sections.mapIndexed { idx, (heading, paras) ->
                BookChapter(
                    index = idx,
                    title = heading,
                    bodyParagraphs = paras
                )
            }
        }

        return ParsedBookContent(
            title = fallbackTitle,
            author = null,
            chapters = finalChapters.map(::formatPlainChapter)
        )
    }

    private val ORNAMENT_REGEX = Regex("""^\s*(?:[*⁂•·~#]\s*){1,7}$""")
    private val UNDERSCORE_ITALIC_REGEX = Regex("""(?<![\p{L}\p{N}_])_([^_]+?)_(?![\p{L}\p{N}_])""")

    /** Marks scene breaks and turns Gutenberg-style _underscores_ into italics. */
    private fun formatPlainChapter(chapter: BookChapter): BookChapter {
        val kinds = HashMap<Int, BlockKind>()
        val emphasis = HashMap<Int, List<TextEmphasis>>()
        val paragraphs = chapter.bodyParagraphs.mapIndexed { index, paragraph ->
            if (ORNAMENT_REGEX.matches(paragraph)) {
                kinds[index] = BlockKind.SEPARATOR
                return@mapIndexed paragraph
            }
            val out = StringBuilder()
            val runs = mutableListOf<TextEmphasis>()
            var copied = 0
            UNDERSCORE_ITALIC_REGEX.findAll(paragraph).forEach { match ->
                out.append(paragraph, copied, match.range.first)
                val start = out.length
                out.append(match.groupValues[1])
                runs += TextEmphasis(start, out.length, italic = true, bold = false)
                copied = match.range.last + 1
            }
            out.append(paragraph, copied, paragraph.length)
            if (runs.isNotEmpty()) emphasis[index] = runs
            out.toString()
        }
        return chapter.copy(bodyParagraphs = paragraphs, kinds = kinds, emphasis = emphasis)
    }

    private fun chunkParagraphsIntoChapters(
        paragraphs: List<String>,
        fallbackTitle: String,
        targetWordsPerSection: Int = 1800
    ): List<BookChapter> {
        val out = mutableListOf<BookChapter>()
        var batch = mutableListOf<String>()
        var wordCount = 0

        for (p in paragraphs) {
            batch += p
            wordCount += p.split(Regex("\\s+")).size
            if (wordCount >= targetWordsPerSection) {
                val secIndex = out.size
                out += BookChapter(
                    index = secIndex,
                    title = if (secIndex == 0 && paragraphs.size <= 40) fallbackTitle else "Section ${secIndex + 1}",
                    bodyParagraphs = batch
                )
                batch = mutableListOf()
                wordCount = 0
            }
        }
        if (batch.isNotEmpty()) {
            val secIndex = out.size
            out += BookChapter(
                index = secIndex,
                title = if (secIndex == 0) fallbackTitle else "Section ${secIndex + 1}",
                bodyParagraphs = batch
            )
        }
        return out
    }

    private fun stripGutenbergChrome(raw: String): String {
        val startMatch = Regex("""\*\*\*\s*START OF (?:THIS|THE) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE).find(raw)
        val afterStart = if (startMatch != null) raw.substring(startMatch.range.last + 1) else raw
        val endMatch = Regex("""\*\*\*\s*END OF (?:THIS|THE) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE).find(afterStart)
        return if (endMatch != null) afterStart.substring(0, endMatch.range.first) else afterStart
    }

    private fun joinWrappedLinesToParagraphs(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                if (sb.isNotEmpty()) {
                    out += sb.toString().trim()
                    sb.clear()
                }
            } else {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(trimmed)
            }
        }
        if (sb.isNotEmpty()) {
            out += sb.toString().trim()
        }
        return out
    }

    /** Reads text entries without ever holding more than the size limits in memory. */
    private fun readZipEntries(input: InputStream): ZipContent {
        val map = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0
        var truncated = false
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val norm = normalizeZipPath(entry.name)
                    if (isRelevantEpubEntry(norm)) {
                        val limit = minOf(MAX_EPUB_ENTRY_BYTES, MAX_EPUB_IN_MEMORY_BYTES - totalBytes)
                        val bytes = readAtMost(zis, limit)
                        if (bytes == null) {
                            truncated = true
                        } else {
                            totalBytes += bytes.size
                            map[norm] = bytes
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return ZipContent(map, truncated)
    }

    /** The whole stream, or null if it is longer than [limit] bytes. */
    private fun readAtMost(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > limit) return null
            out.write(buffer, 0, read)
        }
    }

    private fun isRelevantEpubEntry(path: String): Boolean {
        val lower = path.lowercase()
        return lower == "meta-inf/container.xml" ||
            lower.endsWith(".opf") ||
            lower.endsWith(".ncx") ||
            lower.endsWith(".xhtml") ||
            lower.endsWith(".html") ||
            lower.endsWith(".htm") ||
            lower.endsWith(".xml")
    }

    private fun findOpfPath(entries: Map<String, ByteArray>): String? {
        val container = entries["meta-inf/container.xml"] ?: return null
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(container))
        }.getOrNull() ?: return null
        val rootfiles = doc.getElementsByTagName("rootfile")
        if (rootfiles.length > 0) {
            val el = rootfiles.item(0) as? Element
            return el?.getAttribute("full-path")?.takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun parseNcxTitles(ncxBytes: ByteArray, opfDir: String): Map<String, String> {
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
            }.newDocumentBuilder().parse(ByteArrayInputStream(ncxBytes))
        }.getOrNull() ?: return emptyMap()

        val result = HashMap<String, String>()
        val navPoints = doc.getElementsByTagNameNS("*", "navPoint")
        val nodes = if (navPoints.length == 0) doc.getElementsByTagName("navPoint") else navPoints
        for (i in 0 until nodes.length) {
            val point = nodes.item(i) as? Element ?: continue
            val label = firstTextByLocalName(point, "text")?.trim().orEmpty()
            val contentNodes = point.getElementsByTagNameNS("*", "content")
            val cEl = (if (contentNodes.length > 0) contentNodes.item(0) else point.getElementsByTagName("content").item(0)) as? Element
            val src = decodeHref(cEl?.getAttribute("src").orEmpty()).substringBefore('#')
            if (label.isNotBlank() && src.isNotBlank()) {
                val resolved = normalizeZipPath(resolveRelativePath(opfDir, src))
                result.putIfAbsent(resolved, label)
            }
        }
        return result
    }

    private val DROPPED_SECTIONS = listOf("head", "script", "style").map { tag ->
        Regex("<$tag\\b[^>]*>.*?</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    }
    private val COMMENT_REGEX = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val TOKEN_REGEX = Regex("""<(/?)([A-Za-z][A-Za-z0-9:_-]*)([^<>]*?)(/?)>|<[!?][^>]*>|[^<]+|<""")
    private val SPACE_RUN_REGEX = Regex("""[ \t\r\n\u000C\u00A0]+""")
    private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val BLOCK_TAGS = HEADING_TAGS + setOf(
        "p", "div", "li", "blockquote", "section", "article", "tr", "ul", "ol", "table",
        "nav", "aside", "header", "footer", "figure", "figcaption", "body", "pre"
    )

    private class HtmlBlock(
        val text: String,
        val kind: BlockKind,
        val emphasis: List<TextEmphasis>,
        val sceneBreakBefore: Boolean
    )

    /**
     * Walks the markup once, keeping headings, quotations, line breaks, italics, bold
     * and scene breaks. Inline tags add no space, so "<i>word</i>," stays "word,".
     */
    private fun htmlToBlocks(html: String): List<HtmlBlock> {
        var source = html.replace(COMMENT_REGEX, "")
        DROPPED_SECTIONS.forEach { source = source.replace(it, "") }

        val blocks = mutableListOf<HtmlBlock>()
        val text = StringBuilder()
        val runs = mutableListOf<TextEmphasis>()
        var italicDepth = 0
        var boldDepth = 0
        var quoteDepth = 0
        var preDepth = 0
        var heading = false
        var pendingBreak = false

        fun appendPiece(piece: String) {
            if (piece.isEmpty()) return
            var value = piece
            if (value.startsWith(" ") && (text.isEmpty() || text.last() == ' ' || text.last() == '\n')) {
                value = value.substring(1)
            }
            if (value.isEmpty()) return
            val start = text.length
            text.append(value)
            val italic = italicDepth > 0
            val bold = boldDepth > 0
            if (italic || bold) {
                val last = runs.lastOrNull()
                if (last != null && last.end == start && last.italic == italic && last.bold == bold) {
                    runs[runs.lastIndex] = last.copy(end = text.length)
                } else {
                    runs += TextEmphasis(start, text.length, italic, bold)
                }
            }
        }

        fun flush() {
            var begin = 0
            var finish = text.length
            while (begin < finish && text[begin].isWhitespace()) begin++
            while (finish > begin && text[finish - 1].isWhitespace()) finish--
            if (finish > begin) {
                val value = text.substring(begin, finish)
                val kind = when {
                    ORNAMENT_REGEX.matches(value) -> BlockKind.SEPARATOR
                    heading -> BlockKind.HEADING
                    value.contains('\n') -> BlockKind.VERSE
                    quoteDepth > 0 -> BlockKind.QUOTE
                    else -> BlockKind.BODY
                }
                val shifted = runs.mapNotNull { run ->
                    val from = (run.start - begin).coerceAtLeast(0)
                    val to = (run.end - begin).coerceAtMost(value.length)
                    if (to > from) run.copy(start = from, end = to) else null
                }
                blocks += HtmlBlock(value, kind, shifted, pendingBreak && blocks.isNotEmpty())
                pendingBreak = false
            }
            text.clear()
            runs.clear()
        }

        fun lineBreak() {
            while (text.isNotEmpty() && text.last() == ' ') text.deleteCharAt(text.length - 1)
            if (text.isEmpty()) return
            // Two breaks in a row end the paragraph; many older books mark paragraphs that way.
            if (preDepth == 0 && text.last() == '\n') flush() else text.append('\n')
        }

        TOKEN_REGEX.findAll(source).forEach { token ->
            val raw = token.value
            val name = token.groups[2]?.value?.lowercase()?.substringAfter(':')
            if (name == null) {
                if (raw.startsWith("<!") || raw.startsWith("<?")) return@forEach
                if (preDepth > 0) {
                    decodeHtmlEntities(raw).split('\n').forEachIndexed { i, line ->
                        if (i > 0) lineBreak()
                        appendPiece(line)
                    }
                } else {
                    // Collapse source whitespace first, so that a decoded entity is not mistaken for markup.
                    appendPiece(decodeHtmlEntities(raw.replace(SPACE_RUN_REGEX, " ")).replace('\u00A0', ' '))
                }
                return@forEach
            }
            val closing = token.groups[1]?.value == "/"
            val selfClosing = token.groups[4]?.value == "/"
            val step = if (closing) -1 else if (selfClosing) 0 else 1
            when (name) {
                "br" -> lineBreak()
                "hr" -> {
                    flush()
                    pendingBreak = true
                }
                "i", "em", "cite" -> italicDepth = (italicDepth + step).coerceAtLeast(0)
                "b", "strong" -> boldDepth = (boldDepth + step).coerceAtLeast(0)
                "td", "th" -> appendPiece(" ")
                in BLOCK_TAGS -> {
                    flush()
                    if (name == "blockquote") quoteDepth = (quoteDepth + step).coerceAtLeast(0)
                    if (name == "pre") preDepth = (preDepth + step).coerceAtLeast(0)
                    if (name in HEADING_TAGS) heading = step > 0
                }
            }
        }
        flush()
        return blocks
    }

    private fun htmlToChapter(
        index: Int,
        html: String,
        fallbackTitle: String,
        preferredTitle: String? = null
    ): BookChapter? {
        val blocks = htmlToBlocks(html)
        if (blocks.isEmpty()) return null

        val extractedHeading = blocks.firstOrNull { it.kind == BlockKind.HEADING }
            ?.text?.replace('\n', ' ')
        val resolvedTitle = preferredTitle?.takeIf { it.isNotBlank() }
            ?: extractedHeading?.takeIf { it.isNotBlank() && it.length <= 120 }
            ?: fallbackTitle

        val kinds = HashMap<Int, BlockKind>()
        val emphasis = HashMap<Int, List<TextEmphasis>>()
        val breaks = HashSet<Int>()
        blocks.forEachIndexed { i, block ->
            val echoesTitle = i == 0 && block.kind == BlockKind.HEADING &&
                block.text.replace('\n', ' ').equals(resolvedTitle.trim(), ignoreCase = true)
            val kind = if (echoesTitle) BlockKind.TITLE_ECHO else block.kind
            if (kind != BlockKind.BODY) kinds[i] = kind
            if (block.emphasis.isNotEmpty()) emphasis[i] = block.emphasis
            if (block.sceneBreakBefore) breaks += i
        }
        return BookChapter(
            index = index,
            title = resolvedTitle,
            bodyParagraphs = blocks.map { it.text },
            kinds = kinds,
            emphasis = emphasis,
            sceneBreaks = breaks
        )
    }

    private fun parseNavTitles(html: String, navDir: String): Map<String, String> {
        val tocOnly = Regex(
            """<nav\b[^>]*type\s*=\s*["']toc["'][^>]*>(.*?)</nav>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)?.groupValues?.get(1) ?: html
        val link = Regex(
            """<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val result = HashMap<String, String>()
        link.findAll(tocOnly).forEach { match ->
            val target = decodeHref(match.groupValues[1]).substringBefore('#')
            val label = decodeHtmlEntities(match.groupValues[2].replace(Regex("<[^>]+>"), ""))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (target.isNotBlank() && label.isNotBlank()) {
                result.putIfAbsent(normalizeZipPath(resolveRelativePath(navDir, target)), label)
            }
        }
        return result
    }

    internal fun decodeHtmlEntities(text: String): String {
        if ('&' !in text) return text
        val named = text
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&hellip;", "…")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")

        return Regex("&#(x?[0-9a-fA-F]+);").replace(named) { match ->
            val raw = match.groupValues[1]
            val code = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull()
            }
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                ""
            }
        }
    }

    private fun firstTextByLocalName(root: Node, localName: String): String? {
        if (root.nodeType == Node.ELEMENT_NODE) {
            val name = root.localName ?: root.nodeName.substringAfter(':')
            if (name.equals(localName, ignoreCase = true)) {
                val txt = root.textContent?.trim()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        val children = root.childNodes
        for (i in 0 until children.length) {
            val found = firstTextByLocalName(children.item(i), localName)
            if (!found.isNullOrBlank()) return found
        }
        return null
    }

    private fun resolveRelativePath(baseDir: String, href: String): String {
        val cleanHref = href.trimStart('/')
        return if (baseDir.isBlank()) cleanHref else "$baseDir/$cleanHref"
    }

    private fun normalizeZipPath(path: String): String = path
        .replace('\\', '/')
        .trimStart('/')
        .lowercase()

    private fun decodeHref(raw: String): String = runCatching {
        URLDecoder.decode(raw, "UTF-8")
    }.getOrDefault(raw)
}
