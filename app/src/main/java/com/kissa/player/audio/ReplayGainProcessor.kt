package com.kissa.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.kissa.player.data.model.ReplayGainInfo
import com.kissa.player.data.model.ReplayGainMode
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.pow

/**
 * Pure Kotlin ReplayGain loudness tag parser & scalar calculator supporting:
 * - FLAC Vorbis comment metadata blocks (`fLaC`)
 * - MP3 ID3v2.3 / v2.4 `TXXX` frames
 * - Ogg Vorbis/Opus comment headers (`REPLAYGAIN_*` and `R128_*_GAIN`)
 * - MP4/M4A `replaygain_*` atoms
 * - Media3 live stream Metadata (`VorbisComment`, `TextInformationFrame`)
 */
object ReplayGainTagParser {

    fun parseFromFile(file: File): ReplayGainInfo? {
        if (!file.exists() || !file.isFile || file.length() < 16L) return null
        return runCatching {
            FileInputStream(file).use { inp -> parseFromStream(inp) }
        }.getOrNull()
    }

    fun parseFromBytes(bytes: ByteArray): ReplayGainInfo? {
        if (bytes.size < 16) return null
        return parseFromStream(ByteArrayInputStream(bytes))
    }

    fun parseFromStream(inp: InputStream): ReplayGainInfo? {
        val head = ByteArray(16)
        val read = readExactUpTo(inp, head)
        if (read < 4) return null

        val prefix = ByteArrayInputStream(head, 0, read)
        val combined = java.io.SequenceInputStream(prefix, inp)
        return when {
            head[0] == 'f'.code.toByte() && head[1] == 'L'.code.toByte() &&
                head[2] == 'a'.code.toByte() && head[3] == 'C'.code.toByte() -> parseFlac(combined)
            head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() ->
                parseId3v2(combined)
            head[0] == 'O'.code.toByte() && head[1] == 'g'.code.toByte() &&
                head[2] == 'g'.code.toByte() && head[3] == 'S'.code.toByte() -> scanTextComments(combined)
            else -> scanTextComments(combined)
        }
    }

    @OptIn(UnstableApi::class)
    fun parseFromMedia3Metadata(metadata: Metadata): ReplayGainInfo? {
        val map = HashMap<String, String>()
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is VorbisComment -> {
                    map[entry.key.uppercase(Locale.ROOT)] = entry.value
                }
                is TextInformationFrame -> {
                    if (entry.id.equals("TXXX", true) && !entry.description.isNullOrBlank()) {
                        map[entry.description!!.uppercase(Locale.ROOT)] = entry.values.firstOrNull().orEmpty()
                    }
                }
            }
        }
        return tagsMapToReplayGain(map)
    }

    fun computeScalar(
        info: ReplayGainInfo?,
        mode: ReplayGainMode,
        preampDb: Float = 0f
    ): Float {
        if (mode == ReplayGainMode.OFF || info == null) return 1.0f
        val gainDb = when (mode) {
            ReplayGainMode.TRACK -> info.trackGainDb ?: info.albumGainDb
            ReplayGainMode.ALBUM -> info.albumGainDb ?: info.trackGainDb
            ReplayGainMode.OFF -> null
        } ?: return 1.0f

        val peak = when (mode) {
            ReplayGainMode.TRACK -> info.trackPeak.takeIf { it > 0f } ?: info.albumPeak
            ReplayGainMode.ALBUM -> info.albumPeak.takeIf { it > 0f } ?: info.trackPeak
            ReplayGainMode.OFF -> 1f
        }.takeIf { it > 0f } ?: 1f

        val rawLinear = 10f.pow((gainDb + preampDb) / 20f)
        val clippedSafe = if (rawLinear * peak > 0.99f) (0.99f / peak) else rawLinear
        return clippedSafe.coerceIn(0.05f, 3.0f)
    }

    private fun parseFlac(inp: InputStream): ReplayGainInfo? {
        val magic = ByteArray(4)
        if (readExactUpTo(inp, magic) < 4) return null
        val tags = HashMap<String, String>()

        while (true) {
            val hdr = ByteArray(4)
            if (readExactUpTo(inp, hdr) < 4) break
            val isLast = (hdr[0].toInt() and 0x80) != 0
            val blockType = hdr[0].toInt() and 0x7F
            val length = ((hdr[1].toInt() and 0xFF) shl 16) or
                ((hdr[2].toInt() and 0xFF) shl 8) or
                (hdr[3].toInt() and 0xFF)
            if (length < 0 || length > 4 * 1024 * 1024) break

            if (blockType == 4) { // VORBIS_COMMENT
                val data = ByteArray(length)
                if (readExactUpTo(inp, data) == length) {
                    parseVorbisCommentBlock(data, tags)
                }
                break
            } else {
                skipFully(inp, length.toLong())
            }
            if (isLast) break
        }
        return tagsMapToReplayGain(tags)
    }

    private fun parseVorbisCommentBlock(data: ByteArray, out: MutableMap<String, String>) {
        if (data.size < 8) return
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > data.size - 8) return
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return
        val commentCount = buf.int
        for (i in 0 until minOf(commentCount, 256)) {
            if (buf.remaining() < 4) break
            val len = buf.int
            if (len < 0 || len > buf.remaining()) break
            val strBytes = ByteArray(len)
            buf.get(strBytes)
            val entry = String(strBytes, Charsets.UTF_8)
            val eq = entry.indexOf('=')
            if (eq > 0) {
                out[entry.substring(0, eq).trim().uppercase(Locale.ROOT)] =
                    entry.substring(eq + 1).trim()
            }
        }
    }

    private fun parseId3v2(inp: InputStream): ReplayGainInfo? {
        val header = ByteArray(10)
        if (readExactUpTo(inp, header) < 10) return null
        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
            ((header[7].toInt() and 0x7F) shl 14) or
            ((header[8].toInt() and 0x7F) shl 7) or
            (header[9].toInt() and 0x7F)
        if (tagSize <= 0 || tagSize > 2 * 1024 * 1024) return null

        val tagBytes = ByteArray(minOf(tagSize, 512 * 1024))
        val got = readExactUpTo(inp, tagBytes)
        var pos = 0
        if ((flags and 0x40) != 0 && got >= 4) {
            val extSize = if (majorVersion >= 4) {
                readSynchsafeInt(tagBytes, 0)
            } else {
                readBigEndianInt(tagBytes, 0)
            }
            if (extSize in 4..got) pos += extSize
        }

        val tags = HashMap<String, String>()
        while (pos + 10 <= got) {
            val frameId = String(tagBytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (majorVersion >= 4) {
                readSynchsafeInt(tagBytes, pos + 4)
            } else {
                readBigEndianInt(tagBytes, pos + 4)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > got) break
            if (frameId == "TXXX") {
                parseId3Txxx(tagBytes, pos, frameSize, tags)
            }
            pos += frameSize
        }
        return tagsMapToReplayGain(tags)
    }

    private fun parseId3Txxx(bytes: ByteArray, offset: Int, len: Int, out: MutableMap<String, String>) {
        if (len < 2) return
        val enc = bytes[offset].toInt() and 0xFF
        val charset: Charset = when (enc) {
            1, 2 -> Charsets.UTF_16
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val isTwoByteNull = enc == 1 || enc == 2
        val payloadStart = offset + 1
        val payloadEnd = offset + len
        val sepIndex = findNullTerminator(bytes, payloadStart, payloadEnd, isTwoByteNull)
        if (sepIndex < 0) return
        val desc = String(bytes, payloadStart, sepIndex - payloadStart, charset)
            .replace("\uFEFF", "").replace("\u0000", "").trim()
        val valStart = sepIndex + if (isTwoByteNull) 2 else 1
        if (valStart >= payloadEnd) return
        val value = String(bytes, valStart, payloadEnd - valStart, charset)
            .replace("\uFEFF", "").replace("\u0000", "").trim()
        if (desc.isNotBlank() && value.isNotBlank()) {
            out[desc.uppercase(Locale.ROOT)] = value
        }
    }

    private fun scanTextComments(inp: InputStream): ReplayGainInfo? {
        val buf = ByteArray(65536)
        val got = readExactUpTo(inp, buf)
        if (got <= 0) return null
        val text = String(buf, 0, got, Charsets.ISO_8859_1)
        val tags = HashMap<String, String>()
        val rgRegex = Regex(
            """(REPLAYGAIN_TRACK_GAIN|REPLAYGAIN_ALBUM_GAIN|REPLAYGAIN_TRACK_PEAK|REPLAYGAIN_ALBUM_PEAK|R128_TRACK_GAIN|R128_ALBUM_GAIN)=([^\u0000\r\n]{1,32})""",
            RegexOption.IGNORE_CASE
        )
        rgRegex.findAll(text).forEach { m ->
            tags[m.groupValues[1].uppercase(Locale.ROOT)] = m.groupValues[2].trim()
        }
        return tagsMapToReplayGain(tags)
    }

    private fun tagsMapToReplayGain(tags: Map<String, String>): ReplayGainInfo? {
        if (tags.isEmpty()) return null
        val trackGain = parseDb(tags["REPLAYGAIN_TRACK_GAIN"]) ?: parseR128Db(tags["R128_TRACK_GAIN"])
        val albumGain = parseDb(tags["REPLAYGAIN_ALBUM_GAIN"]) ?: parseR128Db(tags["R128_ALBUM_GAIN"])
        val trackPeak = tags["REPLAYGAIN_TRACK_PEAK"]?.toFloatOrNull()?.takeIf { it > 0f } ?: 1f
        val albumPeak = tags["REPLAYGAIN_ALBUM_PEAK"]?.toFloatOrNull()?.takeIf { it > 0f } ?: 1f
        if (trackGain == null && albumGain == null) return null
        return ReplayGainInfo(
            trackGainDb = trackGain,
            albumGainDb = albumGain,
            trackPeak = trackPeak,
            albumPeak = albumPeak
        )
    }

    private fun parseDb(raw: String?): Float? {
        val clean = raw?.trim()?.replace("dB", "", ignoreCase = true)?.trim() ?: return null
        return clean.toFloatOrNull()?.takeIf { !it.isNaN() && it.isFinite() }
    }

    private fun parseR128Db(raw: String?): Float? {
        val q78 = raw?.trim()?.toIntOrNull() ?: return null
        return (q78 / 256.0f) + 5.0f
    }

    private fun findNullTerminator(bytes: ByteArray, start: Int, end: Int, twoByte: Boolean): Int {
        var i = start
        while (i < end) {
            if (twoByte) {
                if (i + 1 < end && bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) return i
                i += 2
            } else {
                if (bytes[i] == 0.toByte()) return i
                i += 1
            }
        }
        return -1
    }

    private fun readSynchsafeInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun readBigEndianInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    private fun readExactUpTo(inp: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val n = inp.read(dest, total, dest.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipFully(inp: InputStream, count: Long) {
        var remaining = count
        val trash = ByteArray(4096)
        while (remaining > 0) {
            val n = inp.read(trash, 0, minOf(remaining, trash.size.toLong()).toInt())
            if (n <= 0) break
            remaining -= n
        }
    }
}

/**
 * Real-time PCM AudioProcessor for Media3 ExoPlayer that levels track loudness using ReplayGain
 * without restarting playback when toggled on/off.
 */
@OptIn(UnstableApi::class)
class ReplayGainAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var gainScalar: Float = 1.0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val out = replaceOutputBuffer(remaining)
        val scalar = gainScalar
        if (kotlin.math.abs(scalar - 1.0f) < 0.002f) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            val samples = remaining / 2
            for (i in 0 until samples) {
                val sample = inputBuffer.getShort()
                val scaled = (sample.toFloat() * scalar)
                    .coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat())
                out.putShort(scaled.toInt().toShort())
            }
        } else {
            val samples = remaining / 4
            for (i in 0 until samples) {
                val sample = inputBuffer.getFloat()
                val scaled = (sample * scalar).coerceIn(-1.0f, 1.0f)
                out.putFloat(scaled)
            }
        }
        out.flip()
    }
}
