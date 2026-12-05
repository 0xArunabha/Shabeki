package com.shabeki.player

import com.shabeki.player.data.lyrics.EmbeddedLyricsExtractor
import com.shabeki.player.data.lyrics.LyricsParsers
import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class LyricsParserTest {
    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun parseLrcEnhancedWordsOffsetMultiTagAgentAndBg() {
        val lrc = """
            [offset:+500]
            [00:10.00][00:40.00]{agent:v2}<00:10.00>Hello <00:10.50>world
            [00:15.00]{bg}(ooh yeah)
        """.trimIndent()

        val lines = LyricsRepository.parseLrc(lrc)
        assertEquals(3, lines.size)

        // [00:10.00] minus positive [offset:+500] -> 9500ms, endTimeMs filled to next line (14500ms)
        val first = lines[0]
        assertEquals(9_500L, first.timeMs)
        assertEquals(14_500L, first.endTimeMs)
        assertEquals("v2", first.agent)
        assertFalse(first.isBackground)
        assertEquals("Hello world", first.text)
        assertEquals(2, first.words.size)
        assertEquals("Hello ", first.words[0].text)
        assertEquals(9_500L, first.words[0].startMs)
        assertEquals(10_000L, first.words[0].endMs)
        assertEquals("world", first.words[1].text)
        assertEquals(10_000L, first.words[1].startMs)

        // Backing vocal line
        val second = lines[1]
        assertEquals(14_500L, second.timeMs)
        assertEquals("(ooh yeah)", second.text)
        assertTrue(second.isBackground)
        assertNull(second.agent)

        // Expanded second timestamp [00:40.00] minus 500ms -> 39500ms
        val third = lines[2]
        assertEquals(39_500L, third.timeMs)
        assertEquals("v2", third.agent)
        assertEquals("Hello world", third.text)
        assertEquals(2, third.words.size)
    }

    @Test
    fun parseTtmlExtractsWordSpansAgentsAndBackgroundVocals() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="0:05.000" end="0:08.500" ttm:agent="v1">
                    <span begin="0:05.000" end="0:05.600">Midnight </span><span begin="0:05.600" end="0:06.800">rain</span>
                    <span ttm:role="x-bg"><span begin="0:06.900" end="0:07.800">(falling)</span></span>
                  </p>
                  <p begin="10.000s" end="12.000s" ttm:agent="v2">Echoes remain</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val lines = LyricsRepository.parseTtml(ttml)
        assertEquals(3, lines.size)

        assertEquals(5_000L, lines[0].timeMs)
        assertEquals(8_500L, lines[0].endTimeMs)
        assertEquals("Midnight rain", lines[0].text)
        assertEquals("v1", lines[0].agent)
        assertFalse(lines[0].isBackground)
        assertEquals(2, lines[0].words.size)
        assertEquals(5_000L, lines[0].words[0].startMs)
        assertEquals(5_600L, lines[0].words[0].endMs)

        assertTrue(lines[1].isBackground)
        assertEquals("(falling)", lines[1].text)
        assertEquals(6_900L, lines[1].timeMs)
        assertEquals("v1", lines[1].agent)

        assertEquals(10_000L, lines[2].timeMs)
        assertEquals(12_000L, lines[2].endTimeMs)
        assertEquals("Echoes remain", lines[2].text)
        assertEquals("v2", lines[2].agent)
        assertTrue(lines[2].words.isEmpty())
    }

    @Test
    fun parseYouTubeJson3AndXmlSkipsNonLyricNoise() {
        val json3 = JSONObject().put(
            "events",
            JSONArray()
                .put(
                    JSONObject()
                        .put("tStartMs", 1_000L)
                        .put("dDurationMs", 1_500L)
                        .put("segs", JSONArray().put(JSONObject().put("utf8", "[Music]")))
                )
                .put(
                    JSONObject()
                        .put("tStartMs", 4_000L)
                        .put("dDurationMs", 2_000L)
                        .put(
                            "segs",
                            JSONArray()
                                .put(JSONObject().put("utf8", "City ").put("tOffsetMs", 0L))
                                .put(JSONObject().put("utf8", "lights").put("tOffsetMs", 600L))
                        )
                )
        ).toString()

        val jsonLines = LyricsParsers.parseYouTubeCaptionsJson3(json3)
        assertEquals(1, jsonLines.size)
        assertEquals(4_000L, jsonLines[0].timeMs)
        assertEquals(6_000L, jsonLines[0].endTimeMs)
        assertEquals("City lights", jsonLines[0].text)
        assertEquals(2, jsonLines[0].words.size)
        assertEquals(4_600L, jsonLines[0].words[1].startMs)

        val xml = """
            <transcript>
              <text start="1.2" dur="2.0">[Applause]</text>
              <text start="5.5" dur="3.0">Tom &amp; Jerry&#39;s song</text>
            </transcript>
        """.trimIndent()
        val xmlLines = LyricsParsers.parseYouTubeCaptionsXml(xml)
        assertEquals(1, xmlLines.size)
        assertEquals(5_500L, xmlLines[0].timeMs)
        assertEquals(8_500L, xmlLines[0].endTimeMs)
        assertEquals("Tom & Jerry's song", xmlLines[0].text)
    }

    @Test
    fun lyricsJsonRoundTripPreservesWordsAgentAndBackground() {
        val original = listOf(
            LyricLine(
                timeMs = 1_200L,
                text = "Golden hour",
                endTimeMs = 3_400L,
                words = listOf(
                    LyricWord(1_200L, 2_100L, "Golden "),
                    LyricWord(2_100L, 3_400L, "hour")
                ),
                agent = "v1",
                isBackground = false
            ),
            LyricLine(
                timeMs = 3_500L,
                text = "(humming)",
                endTimeMs = 4_800L,
                words = emptyList(),
                agent = "v2",
                isBackground = true
            )
        )

        val decoded = LyricsParsers.decodeLinesJson(LyricsParsers.encodeLinesJson(original))
        assertEquals(original, decoded)
    }

    @Test
    fun repositoryProviderParsersAndSearchScoringWorkAccurately() {
        assertEquals("Dreams", LyricsRepository.cleanTitleForLookup("Dreams (Official Music Video) [2004 Remaster]"))
        assertEquals("Fleetwood Mac", LyricsRepository.cleanArtistForLookup("Fleetwood Mac - Topic"))

        val ttmlSample = """
            <tt><body><div><p begin="2.0s" end="4.0s"><span begin="2.0s" end="2.8s">Hold </span><span begin="2.8s" end="4.0s">on</span></p></div></body></tt>
        """.trimIndent()

        val better = LyricsRepository.parseBetterLyricsResponse(JSONObject().put("ttml", ttmlSample).toString())
        assertNotNull(better)
        assertEquals("Apple Music", better!!.sourceLabel)
        assertTrue(better.lines[0].words.isNotEmpty())

        val unison = LyricsRepository.parseUnisonResponse(
            JSONObject().put("lyrics", JSONObject().put("ttmlContent", ttmlSample)).toString()
        )
        assertNotNull(unison)
        assertEquals("Unison", unison!!.sourceLabel)

        val youlyJson = JSONObject().put(
            "lyrics",
            JSONArray().put(
                JSONObject()
                    .put("time", 12_000L)
                    .put("duration", 2_000L)
                    .put("text", "Sing along")
                    .put("element", JSONObject().put("singer", "v2").put("isBackground", true))
                    .put(
                        "syllabus",
                        JSONArray()
                            .put(JSONObject().put("time", 12_000L).put("duration", 700L).put("text", "Sing "))
                            .put(JSONObject().put("time", 12_700L).put("duration", 1_100L).put("text", "along"))
                    )
            )
        ).toString()
        val youly = LyricsRepository.parseYouLyPlusResponse(youlyJson)
        assertNotNull(youly)
        assertEquals("YouLyPlus", youly!!.sourceLabel)
        assertEquals("v2", youly.lines[0].agent)
        assertTrue(youly.lines[0].isBackground)
        assertEquals(2, youly.lines[0].words.size)

        val simpMusicJson = JSONObject().put(
            "data",
            JSONArray().put(JSONObject().put("syncedLyrics", "[00:08.00]SimpMusic line"))
        ).toString()
        val simp = LyricsRepository.parseSimpMusicResponse(simpMusicJson)
        assertNotNull(simp)
        assertEquals("SimpMusic", simp!!.sourceLabel)
        assertEquals(8_000L, simp.lines[0].timeMs)

        val candidates = JSONArray()
            .put(
                JSONObject()
                    .put("trackName", "Dreams")
                    .put("artistName", "Wrong Artist")
                    .put("duration", 250.0)
                    .put("syncedLyrics", "[00:01.00]Wrong")
            )
            .put(
                JSONObject()
                    .put("trackName", "Dreams")
                    .put("artistName", "Fleetwood Mac")
                    .put("duration", 254.0)
                    .put("plainLyrics", "Only plain")
            )
            .put(
                JSONObject()
                    .put("trackName", "Dreams")
                    .put("artistName", "Fleetwood Mac")
                    .put("duration", 255.0)
                    .put("syncedLyrics", "[00:05.00]Right match")
            )
        val best = LyricsRepository.pickBestLrcLibCandidate(candidates, 254L, "dreams", "fleetwood mac")
        assertNotNull(best)
        assertEquals("[00:05.00]Right match", best!!.getString("syncedLyrics"))
    }

    @Test
    fun embeddedLyricsExtractorReadsFlacVorbisAndId3UsltAndSylt() {
        // 1) FLAC VORBIS_COMMENT SYNCEDLYRICS
        val flacFile = tempFolder.newFile("sample.flac")
        flacFile.writeBytes(buildMinimalFlacWithVorbisLyrics("[00:05.00]Hello FLAC\n[00:10.00]Second line"))
        val flacRes = EmbeddedLyricsExtractor.extractFromFile(flacFile)
        assertNotNull(flacRes)
        assertTrue(flacRes!!.isSynced)
        assertEquals("Embedded synced", flacRes.sourceLabel)
        assertEquals("Hello FLAC", flacRes.lines[0].text)
        assertEquals(5_000L, flacRes.lines[0].timeMs)

        // 2) ID3v2.3 USLT frame
        val usltMp3 = tempFolder.newFile("uslt.mp3")
        usltMp3.writeBytes(buildId3v2UsltMp3("[00:03.50]Hello USLT"))
        val usltRes = EmbeddedLyricsExtractor.extractFromFile(usltMp3)
        assertNotNull(usltRes)
        assertTrue(usltRes!!.isSynced)
        assertEquals(3_500L, usltRes.lines[0].timeMs)
        assertEquals("Hello USLT", usltRes.lines[0].text)

        // 3) ID3v2.3 SYLT frame
        val syltMp3 = tempFolder.newFile("sylt.mp3")
        syltMp3.writeBytes(buildId3v2SyltMp3(listOf(2_500L to "First", 6_000L to "Second")))
        val syltRes = EmbeddedLyricsExtractor.extractFromFile(syltMp3)
        assertNotNull(syltRes)
        assertTrue(syltRes!!.isSynced)
        assertEquals(2, syltRes.lines.size)
        assertEquals(2_500L, syltRes.lines[0].timeMs)
        assertEquals("First", syltRes.lines[0].text)
        assertEquals(6_000L, syltRes.lines[1].timeMs)
        assertEquals("Second", syltRes.lines[1].text)
    }

    private fun buildMinimalFlacWithVorbisLyrics(lrc: String): ByteArray {
        val commentBytes = "SYNCEDLYRICS=$lrc".toByteArray(StandardCharsets.UTF_8)
        val payload = ByteArrayOutputStream().apply {
            writeIntLE(0) // vendor length
            writeIntLE(1) // comment count
            writeIntLE(commentBytes.size)
            write(commentBytes)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(StandardCharsets.US_ASCII))
            write(0x84) // last block + type 4 (VORBIS_COMMENT)
            write((payload.size ushr 16) and 0xFF)
            write((payload.size ushr 8) and 0xFF)
            write(payload.size and 0xFF)
            write(payload)
        }.toByteArray()
    }

    private fun buildId3v2UsltMp3(lyricsText: String): ByteArray {
        val textBytes = lyricsText.toByteArray(StandardCharsets.ISO_8859_1)
        val framePayload = ByteArrayOutputStream().apply {
            write(0x00) // ISO-8859-1
            write("eng".toByteArray(StandardCharsets.US_ASCII))
            write(0x00) // empty descriptor null terminator
            write(textBytes)
        }.toByteArray()
        return wrapId3v23Frame("USLT", framePayload)
    }

    private fun buildId3v2SyltMp3(entries: List<Pair<Long, String>>): ByteArray {
        val framePayload = ByteArrayOutputStream().apply {
            write(0x00) // ISO-8859-1
            write("eng".toByteArray(StandardCharsets.US_ASCII))
            write(0x02) // millisecond timestamp format
            write(0x01) // lyrics content type
            write(0x00) // empty descriptor null terminator
            for ((timeMs, line) in entries) {
                write(line.toByteArray(StandardCharsets.ISO_8859_1))
                write(0x00)
                val ts = timeMs.toInt()
                write((ts ushr 24) and 0xFF)
                write((ts ushr 16) and 0xFF)
                write((ts ushr 8) and 0xFF)
                write(ts and 0xFF)
            }
        }.toByteArray()
        return wrapId3v23Frame("SYLT", framePayload)
    }

    private fun wrapId3v23Frame(frameId: String, framePayload: ByteArray): ByteArray {
        val frame = ByteArrayOutputStream().apply {
            write(frameId.toByteArray(StandardCharsets.US_ASCII))
            val len = framePayload.size
            write((len ushr 24) and 0xFF)
            write((len ushr 16) and 0xFF)
            write((len ushr 8) and 0xFF)
            write(len and 0xFF)
            write(0)
            write(0)
            write(framePayload)
        }.toByteArray()

        val tagSize = frame.size
        return ByteArrayOutputStream().apply {
            write("ID3".toByteArray(StandardCharsets.US_ASCII))
            write(3) // ID3v2.3
            write(0)
            write(0)
            write((tagSize ushr 21) and 0x7F)
            write((tagSize ushr 14) and 0x7F)
            write((tagSize ushr 7) and 0x7F)
            write(tagSize and 0x7F)
            write(frame)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeIntLE(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 24) and 0xFF)
    }
    @Test
    fun parseLrcHandlesStandardAndMillisecondFormats() {
        val sample = """
            [01:05.5] Piano chords ring softly
            [00:12.34] Warm rain along Aoyama
            [02:10] End of side A
        """.trimIndent()

        val parsed = LyricsRepository.parseLrc(sample)

        assertEquals(3, parsed.size)
        assertEquals(12_340L, parsed[0].timeMs)
        assertEquals("Warm rain along Aoyama", parsed[0].text)
        assertEquals(65_500L, parsed[1].timeMs)
        assertEquals(130_000L, parsed[2].timeMs)
    }
}
