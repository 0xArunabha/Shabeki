package com.kissa.player.data.source

import com.kissa.player.data.model.BookChapter
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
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

    fun parseEpub(input: InputStream, fallbackTitle: String = "Untitled Book"): ParsedBookContent {
        val entries = readZipEntries(input)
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
            }
        }

        val tocTitlesByPath = ncxHref?.let { entries[normalizeZipPath(it)] }?.let {
            parseNcxTitles(it, opfDir)
        }.orEmpty()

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

        val finalChapters = coalescePageScannedChapters(rawChapters)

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

        for (ch in rawChapters) {
            if (currentTitle == null) {
                val genericSection = Regex("""^(Section|Page)\s+\d+$""", RegexOption.IGNORE_CASE).matches(ch.title)
                currentTitle = if (!genericSection) ch.title else null
            }
            currentParas.addAll(ch.bodyParagraphs)
            currentWords += ch.bodyParagraphs.sumOf { p -> p.split(Regex("\\s+")).size }
            pagesInBatch++
            if (pagesInBatch >= 15 || currentWords >= 3200) {
                val idx = grouped.size
                grouped += BookChapter(
                    index = idx,
                    title = currentTitle ?: "Part ${(idx + 1).toString().padStart(2, '0')}",
                    bodyParagraphs = currentParas
                )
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
                bodyParagraphs = currentParas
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
            chapters = finalChapters
        )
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

    private fun readZipEntries(input: InputStream): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val norm = normalizeZipPath(entry.name)
                    if (isRelevantEpubEntry(norm)) {
                        val bytes = zis.readBytes()
                        totalBytes += bytes.size
                        if (totalBytes <= MAX_EPUB_IN_MEMORY_BYTES) {
                            map[norm] = bytes
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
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

    private fun htmlToChapter(
        index: Int,
        html: String,
        fallbackTitle: String,
        preferredTitle: String? = null
    ): BookChapter? {
        val noHead = html
            .replace(Regex("<head\\b[^>]*>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<script\\b[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style\\b[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val headingMatch = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(noHead)
        val extractedHeading = headingMatch?.groupValues?.getOrNull(1)?.let(::stripHtmlAndDecode)?.trim()
        val resolvedTitle = preferredTitle?.takeIf { it.isNotBlank() }
            ?: extractedHeading?.takeIf { it.isNotBlank() && it.length <= 120 }
            ?: fallbackTitle

        val blockMarked = noHead
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</?(?:p|div|h[1-6]|li|blockquote|section|article|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n\n")

        val plain = stripHtmlAndDecode(blockMarked)
        val paragraphs = plain
            .split(Regex("\n\\s*\n"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        if (paragraphs.isEmpty()) return null
        return BookChapter(
            index = index,
            title = resolvedTitle,
            bodyParagraphs = paragraphs
        )
    }

    private fun stripHtmlAndDecode(input: String): String {
        val noTags = input.replace(Regex("<[^>]+>"), " ")
        return decodeHtmlEntities(noTags)
    }

    internal fun decodeHtmlEntities(text: String): String {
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
