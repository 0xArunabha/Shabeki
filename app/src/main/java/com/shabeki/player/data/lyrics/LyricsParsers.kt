package com.shabeki.player.data.lyrics

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

object LyricsParsers {

    private val LRC_TAG_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val LRC_OFFSET_REGEX = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val ELRC_WORD_REGEX = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>([^<\r\n]*)""")
    private val AGENT_PREFIX_REGEX = Regex("""^\{agent:([^}]+)\}\s*""", RegexOption.IGNORE_CASE)
    private val SHORT_AGENT_REGEX = Regex("""^(v\d+|v1000):\s*""", RegexOption.IGNORE_CASE)
    private val BG_MARKER_REGEX = Regex("""(\{bg\}|\[bg\])""", RegexOption.IGNORE_CASE)

    /**
     * Parses standard LRC, multi-timestamp LRC (`[00:10][01:20]Line`), Enhanced LRC word tags
     * (`<00:12.30>word <00:12.60>next`), `{agent:v1}` / `v1:` tags, and `{bg}` backing markers.
     */
    fun parseLrc(lrcContent: String): List<LyricLine> {
        if (lrcContent.isBlank()) return emptyList()

        var offsetMs = 0L
        lrcContent.lineSequence().forEach { raw ->
            val m = LRC_OFFSET_REGEX.matchEntire(raw.trim())
            if (m != null) {
                offsetMs = m.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        val parsed = mutableListOf<LyricLine>()
        lrcContent.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val tagMatches = LRC_TAG_REGEX.findAll(trimmed).toList()
            if (tagMatches.isEmpty()) return@forEach

            val lastTagEnd = tagMatches.last().range.last + 1
            var body = trimmed.substring(lastTagEnd).trim()
            if (body.isEmpty()) return@forEach

            var isBg = false
            if (BG_MARKER_REGEX.containsMatchIn(body)) {
                isBg = true
                body = BG_MARKER_REGEX.replace(body, "").trim()
            }

            var agent: String? = null
            AGENT_PREFIX_REGEX.find(body)?.let { match ->
                agent = match.groupValues[1].trim().ifEmpty { null }
                body = body.removeRange(match.range).trim()
            }
            if (agent == null) {
                SHORT_AGENT_REGEX.find(body)?.let { match ->
                    agent = match.groupValues[1].lowercase()
                    body = body.removeRange(match.range).trim()
                }
            }

            if (body.isEmpty()) return@forEach

            val rawWords = parseEnhancedLrcWords(body)
            val cleanText = if (rawWords.isNotEmpty()) {
                rawWords.joinToString("") { it.text }.trim()
            } else {
                body
            }
            if (cleanText.isEmpty()) return@forEach

            for (tag in tagMatches) {
                val baseTimeMs = (parseMinutesSecondsMillis(
                    tag.groupValues[1],
                    tag.groupValues[2],
                    tag.groupValues[3]
                ) - offsetMs).coerceAtLeast(0L)

                val lineWords = if (rawWords.isNotEmpty()) {
                    rawWords.mapIndexed { index, w ->
                        val start = (w.startMs - offsetMs).coerceAtLeast(0L)
                        val end = if (index < rawWords.lastIndex) {
                            (rawWords[index + 1].startMs - offsetMs).coerceAtLeast(start)
                        } else {
                            (w.endMs - offsetMs).coerceAtLeast(start)
                        }
                        w.copy(startMs = start, endMs = end)
                    }
                } else {
                    emptyList()
                }

                parsed += LyricLine(
                    timeMs = baseTimeMs,
                    text = cleanText,
                    words = lineWords,
                    agent = agent,
                    isBackground = isBg
                )
            }
        }

        return finalizeTimingSpans(parsed)
    }

    private fun parseEnhancedLrcWords(body: String): List<LyricWord> {
        val matches = ELRC_WORD_REGEX.findAll(body).toList()
        if (matches.isEmpty()) return emptyList()

        val words = mutableListOf<LyricWord>()
        matches.forEachIndexed { idx, match ->
            val start = parseMinutesSecondsMillis(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3]
            )
            val rawWord = match.groupValues[4]
            if (rawWord.isEmpty()) return@forEachIndexed
            val nextStart = matches.getOrNull(idx + 1)?.let { next ->
                parseMinutesSecondsMillis(
                    next.groupValues[1],
                    next.groupValues[2],
                    next.groupValues[3]
                )
            } ?: (start + 450L)
            words += LyricWord(
                startMs = start,
                endMs = nextStart.coerceAtLeast(start),
                text = rawWord
            )
        }
        return words
    }

    /**
     * Parses Apple Music / BetterLyrics / Unison TTML XML documents including word-level
     * `<span>` timings, `ttm:agent`, and `ttm:role="x-bg"` backing vocal sections.
     */
    fun parseTtml(ttmlXml: String): List<LyricLine> {
        val trimmed = ttmlXml.trim()
        if (!trimmed.contains("<tt", ignoreCase = true) && !trimmed.contains("<p", ignoreCase = true)) {
            return emptyList()
        }

        val doc = runCatching {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            dbf.newDocumentBuilder().parse(InputSource(StringReader(trimmed)))
        }.getOrNull() ?: return emptyList()

        val lines = mutableListOf<LyricLine>()
        val paragraphs = doc.getElementsByTagName("p")
        for (i in 0 until paragraphs.length) {
            val pNode = paragraphs.item(i) as? Element ?: continue
            val pBegin = parseTtmlTimeMs(pNode.getAttribute("begin"))
            val pEnd = parseTtmlTimeMs(pNode.getAttribute("end"))
            val agent = pNode.getAttribute("ttm:agent").ifBlank { pNode.getAttribute("agent") }.trim().ifEmpty { null }
            val pRole = pNode.getAttribute("ttm:role").ifBlank { pNode.getAttribute("role") }.trim()
            val pIsBg = pRole.equals("x-bg", ignoreCase = true)

            val mainWords = mutableListOf<LyricWord>()
            val mainTextBuilder = StringBuilder()

            val bgSpans = mutableListOf<Element>()

            val children = pNode.childNodes
            for (c in 0 until children.length) {
                val child = children.item(c)
                when (child.nodeType) {
                    Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                        val txt = child.nodeValue.orEmpty().replace('\n', ' ').replace('\r', ' ')
                        if (txt.isNotEmpty()) {
                            mainTextBuilder.append(txt)
                            if (mainWords.isNotEmpty() && txt.isBlank()) {
                                val last = mainWords.removeAt(mainWords.lastIndex)
                                if (!last.text.endsWith(" ")) {
                                    mainWords += last.copy(text = last.text + " ")
                                } else {
                                    mainWords += last
                                }
                            }
                        }
                    }

                    Node.ELEMENT_NODE -> {
                        val el = child as Element
                        if (el.tagName.equals("br", ignoreCase = true)) {
                            mainTextBuilder.append(' ')
                        } else if (el.tagName.equals("span", ignoreCase = true)) {
                            val role = el.getAttribute("ttm:role").ifBlank { el.getAttribute("role") }
                            if (role.equals("x-bg", ignoreCase = true)) {
                                bgSpans += el
                            } else {
                                appendTtmlSpanWord(el, pBegin, mainWords, mainTextBuilder)
                            }
                        }
                    }
                }
            }

            val mainText = mainTextBuilder.toString().replace(Regex("\\s+"), " ").trim()
            val resolvedBegin = when {
                pBegin >= 0L -> pBegin
                mainWords.isNotEmpty() -> mainWords.first().startMs
                else -> -1L
            }
            val resolvedEnd = when {
                pEnd >= 0L -> pEnd
                mainWords.isNotEmpty() -> mainWords.last().endMs
                else -> -1L
            }

            if (mainText.isNotEmpty() && resolvedBegin >= 0L) {
                lines += LyricLine(
                    timeMs = resolvedBegin,
                    text = mainText,
                    endTimeMs = resolvedEnd,
                    words = mainWords,
                    agent = agent,
                    isBackground = pIsBg
                )
            }

            for (bgEl in bgSpans) {
                val bgBegin = parseTtmlTimeMs(bgEl.getAttribute("begin")).let { if (it >= 0L) it else resolvedBegin }
                val bgEnd = parseTtmlTimeMs(bgEl.getAttribute("end")).let { if (it >= 0L) it else resolvedEnd }
                val bgWords = mutableListOf<LyricWord>()
                val bgTextBuilder = StringBuilder()
                val nested = bgEl.childNodes
                for (n in 0 until nested.length) {
                    val item = nested.item(n)
                    when (item.nodeType) {
                        Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                            val txt = item.nodeValue.orEmpty().replace('\n', ' ').replace('\r', ' ')
                            bgTextBuilder.append(txt)
                            if (bgWords.isNotEmpty() && txt.isBlank()) {
                                val last = bgWords.removeAt(bgWords.lastIndex)
                                bgWords += if (last.text.endsWith(" ")) last else last.copy(text = last.text + " ")
                            }
                        }
                        Node.ELEMENT_NODE -> {
                            val sub = item as Element
                            if (sub.tagName.equals("span", ignoreCase = true)) {
                                appendTtmlSpanWord(sub, bgBegin, bgWords, bgTextBuilder)
                            } else {
                                bgTextBuilder.append(sub.textContent.orEmpty())
                            }
                        }
                    }
                }
                val bgText = bgTextBuilder.toString().replace(Regex("\\s+"), " ").trim()
                val cleanBgBegin = bgWords.firstOrNull()?.startMs ?: bgBegin
                val cleanBgEnd = bgWords.lastOrNull()?.endMs ?: bgEnd
                if (bgText.isNotEmpty() && cleanBgBegin >= 0L) {
                    lines += LyricLine(
                        timeMs = cleanBgBegin,
                        text = bgText,
                        endTimeMs = cleanBgEnd,
                        words = bgWords,
                        agent = agent,
                        isBackground = true
                    )
                }
            }
        }

        return finalizeTimingSpans(lines)
    }

    private fun appendTtmlSpanWord(
        span: Element,
        fallbackStartMs: Long,
        wordsOut: MutableList<LyricWord>,
        textBuilder: StringBuilder
    ) {
        val raw = span.textContent.orEmpty().replace('\n', ' ').replace('\r', ' ')
        if (raw.isEmpty()) return
        textBuilder.append(raw)
        val wBegin = parseTtmlTimeMs(span.getAttribute("begin"))
        val wEnd = parseTtmlTimeMs(span.getAttribute("end"))
        if (wBegin >= 0L) {
            val end = if (wEnd >= wBegin) wEnd else wBegin + 350L
            wordsOut += LyricWord(startMs = wBegin, endMs = end, text = raw)
        } else if (fallbackStartMs >= 0L && wordsOut.isNotEmpty() && raw.isBlank()) {
            val last = wordsOut.removeAt(wordsOut.lastIndex)
            wordsOut += last.copy(text = last.text + raw)
        }
    }

    /** Parses YouTube TimedText `fmt=json3` captions with optional word segment offsets (`tOffsetMs`). */
    fun parseYouTubeCaptionsJson3(jsonBody: String): List<LyricLine> {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
        val events = root.optJSONArray("events") ?: return emptyList()
        val lines = mutableListOf<LyricLine>()

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val startMs = ev.optLong("tStartMs", -1L)
            if (startMs < 0L) continue
            val durMs = ev.optLong("dDurationMs", 0L).coerceAtLeast(0L)
            val segs = ev.optJSONArray("segs") ?: continue

            val textBuilder = StringBuilder()
            val words = mutableListOf<LyricWord>()
            for (j in 0 until segs.length()) {
                val seg = segs.optJSONObject(j) ?: continue
                val utf8 = seg.optString("utf8").replace('\n', ' ').replace('\r', ' ')
                if (utf8.isEmpty()) continue
                textBuilder.append(utf8)
                val segOffsetMs = seg.optLong("tOffsetMs", -1L)
                if (segOffsetMs >= 0L) {
                    val wordStart = startMs + segOffsetMs
                    val nextOffset = segs.optJSONObject(j + 1)?.optLong("tOffsetMs", -1L) ?: -1L
                    val wordEnd = if (nextOffset > segOffsetMs) {
                        startMs + nextOffset
                    } else if (durMs > 0L) {
                        (startMs + durMs).coerceAtLeast(wordStart)
                    } else {
                        wordStart + 350L
                    }
                    words += LyricWord(startMs = wordStart, endMs = wordEnd, text = utf8)
                }
            }

            val clean = textBuilder.toString().replace(Regex("\\s+"), " ").trim()
            if (isNonLyricNoiseLine(clean)) continue

            lines += LyricLine(
                timeMs = startMs,
                text = clean,
                endTimeMs = if (durMs > 0L) startMs + durMs else -1L,
                words = if (words.size >= 2) words else emptyList()
            )
        }
        return finalizeTimingSpans(lines)
    }

    /** Parses YouTube TimedText XML (`<text start="12.3" dur="4.1">...`) captions. */
    fun parseYouTubeCaptionsXml(xmlBody: String): List<LyricLine> {
        val trimmed = xmlBody.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("<")) return emptyList()

        val doc = runCatching {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            dbf.newDocumentBuilder().parse(InputSource(StringReader(trimmed)))
        }.getOrNull() ?: return emptyList()

        val lines = mutableListOf<LyricLine>()
        val textNodes = doc.getElementsByTagName("text")
        for (i in 0 until textNodes.length) {
            val el = textNodes.item(i) as? Element ?: continue
            val startSec = el.getAttribute("start").toDoubleOrNull() ?: continue
            val durSec = el.getAttribute("dur").toDoubleOrNull() ?: 0.0
            val clean = decodeHtmlEntities(el.textContent.orEmpty())
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            if (isNonLyricNoiseLine(clean)) continue
            val startMs = (startSec * 1000.0).roundToLong().coerceAtLeast(0L)
            val endMs = if (durSec > 0.0) startMs + (durSec * 1000.0).roundToLong() else -1L
            lines += LyricLine(timeMs = startMs, text = clean, endTimeMs = endMs)
        }
        return finalizeTimingSpans(lines)
    }

    /** Dispatches raw lyric payload by extension/content type (TTML XML vs LRC vs plain text). */
    fun parseAutoDetect(rawContent: String): Pair<List<LyricLine>, Boolean> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList<LyricLine>() to false

        if (trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("<p begin=", ignoreCase = true)) {
            val ttml = parseTtml(trimmed)
            if (ttml.isNotEmpty()) return ttml to true
        }

        val lrc = parseLrc(trimmed)
        if (lrc.isNotEmpty()) return lrc to true

        val plain = trimmed.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(timeMs = -1L, text = it) }
        return plain to false
    }

    /**
     * Parses editor text where `[mm:ss.xx]` timed lines and plain untimed lines may coexist
     * (e.g. partially tap-synced lyrics), preserving untimed lines instead of dropping them.
     */
    fun parseMixedLrcOrPlain(rawInput: String): List<LyricLine> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("<p begin=", ignoreCase = true)) {
            val (ttml, _) = parseAutoDetect(trimmed)
            if (ttml.isNotEmpty()) return ttml
        }
        val out = mutableListOf<LyricLine>()
        for (rawLine in rawInput.lines()) {
            val clean = rawLine.trim()
            if (clean.isEmpty()) continue
            val lrcLine = parseLrc(clean)
            if (lrcLine.isNotEmpty()) {
                out += lrcLine
            } else {
                out += LyricLine(timeMs = -1L, text = clean)
            }
        }
        return out
    }

    fun encodeLinesJson(lines: List<LyricLine>): String {
        val arr = JSONArray()
        for (line in lines) {
            val obj = JSONObject().apply {
                put("t", line.timeMs)
                put("tx", line.text)
                if (line.endTimeMs >= 0L) put("e", line.endTimeMs)
                if (!line.agent.isNullOrBlank()) put("ag", line.agent)
                if (line.isBackground) put("bg", true)
                if (line.words.isNotEmpty()) {
                    val wArr = JSONArray()
                    for (w in line.words) {
                        wArr.put(JSONObject().apply {
                            put("s", w.startMs)
                            put("e", w.endMs)
                            put("tx", w.text)
                        })
                    }
                    put("w", wArr)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeLinesJson(json: String): List<LyricLine> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val timeMs = obj.optLong("t", -1L)
                val text = obj.optString("tx")
                if (text.isEmpty()) continue
                val endMs = obj.optLong("e", -1L)
                val agent = obj.optString("ag").ifBlank { null }
                val isBg = obj.optBoolean("bg", false)
                val wArr = obj.optJSONArray("w")
                val words = if (wArr != null) {
                    buildList(wArr.length()) {
                        for (j in 0 until wArr.length()) {
                            val wo = wArr.optJSONObject(j) ?: continue
                            add(
                                LyricWord(
                                    startMs = wo.optLong("s", 0L),
                                    endMs = wo.optLong("e", 0L),
                                    text = wo.optString("tx")
                                )
                            )
                        }
                    }
                } else {
                    emptyList()
                }
                add(
                    LyricLine(
                        timeMs = timeMs,
                        text = text,
                        endTimeMs = endMs,
                        words = words,
                        agent = agent,
                        isBackground = isBg
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    internal fun parseTtmlTimeMs(raw: String): Long {
        val value = raw.trim()
        if (value.isEmpty()) return -1L
        if (value.endsWith("ms", ignoreCase = true)) {
            return value.dropLast(2).toDoubleOrNull()?.roundToLong()?.coerceAtLeast(0L) ?: -1L
        }
        if (value.endsWith("s", ignoreCase = true)) {
            return (value.dropLast(1).toDoubleOrNull()?.times(1000.0))?.roundToLong()?.coerceAtLeast(0L) ?: -1L
        }
        if (value.endsWith("m", ignoreCase = true)) {
            return (value.dropLast(1).toDoubleOrNull()?.times(60_000.0))?.roundToLong()?.coerceAtLeast(0L) ?: -1L
        }
        if (value.endsWith("h", ignoreCase = true)) {
            return (value.dropLast(1).toDoubleOrNull()?.times(3_600_000.0))?.roundToLong()?.coerceAtLeast(0L) ?: -1L
        }
        val parts = value.split(':')
        return when (parts.size) {
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return -1L
                val mins = parts[1].toLongOrNull() ?: return -1L
                val secs = parts[2].toDoubleOrNull() ?: return -1L
                ((hours * 3600L + mins * 60L) * 1000L + (secs * 1000.0).roundToLong()).coerceAtLeast(0L)
            }
            2 -> {
                val mins = parts[0].toLongOrNull() ?: return -1L
                val secs = parts[1].toDoubleOrNull() ?: return -1L
                (mins * 60_000L + (secs * 1000.0).roundToLong()).coerceAtLeast(0L)
            }
            1 -> {
                val secs = parts[0].toDoubleOrNull() ?: return -1L
                (secs * 1000.0).roundToLong().coerceAtLeast(0L)
            }
            else -> -1L
        }
    }

    private fun parseMinutesSecondsMillis(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracStr.length) {
            1 -> fracStr.toLong() * 100L
            2 -> fracStr.toLong() * 10L
            3 -> fracStr.toLong()
            else -> 0L
        }
        return (min * 60L + sec) * 1000L + ms
    }

    private fun finalizeTimingSpans(rawLines: List<LyricLine>): List<LyricLine> {
        if (rawLines.isEmpty()) return emptyList()
        val sorted = rawLines.sortedBy { it.timeMs }
        return sorted.mapIndexed { idx, line ->
            val nextTime = sorted.getOrNull(idx + 1)?.timeMs ?: -1L
            val effectiveEnd = when {
                line.endTimeMs >= line.timeMs -> line.endTimeMs
                nextTime > line.timeMs -> nextTime
                else -> line.timeMs + 4000L
            }
            val fixedWords = if (line.words.isNotEmpty()) {
                val lastIdx = line.words.lastIndex
                line.words.mapIndexed { wIdx, word ->
                    if (wIdx == lastIdx && word.endMs <= word.startMs && effectiveEnd > word.startMs) {
                        word.copy(endMs = effectiveEnd)
                    } else {
                        word
                    }
                }
            } else {
                emptyList()
            }
            line.copy(endTimeMs = effectiveEnd, words = fixedWords)
        }
    }

    private fun isNonLyricNoiseLine(text: String): Boolean {
        if (text.isBlank()) return true
        val lower = text.lowercase().trim()
        return lower == "[music]" ||
            lower == "(music)" ||
            lower == "[applause]" ||
            lower == "(applause)" ||
            lower == "♪" ||
            lower == "♪♪"
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
}
