package com.shabeki.player.data.lyrics

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsResult
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin reader for embedded lyrics metadata inside local audio files:
 * - FLAC (`VORBIS_COMMENT` block: `LYRICS`, `SYNCEDLYRICS`, `UNSYNCEDLYRICS`)
 * - MP3 (`ID3v2` `SYLT` binary synced frames, `USLT`, and `TXXX` lyrics frames)
 * - M4A/MP4 (`moov/udta/meta/ilst/©lyr` atom)
 * - Ogg/Opus (`OggS` VorbisComment / `OpusTags`)
 */
object EmbeddedLyricsExtractor {

    private const val MAX_METADATA_BLOCK_BYTES = 2 * 1024 * 1024

    fun extractFromFile(file: File): LyricsResult? {
        if (!file.exists() || !file.isFile || file.length() < 16L) return null
        val ext = file.extension.lowercase()
        return runCatching {
            when (ext) {
                "flac" -> extractFlac(file)
                "mp3" -> extractId3v2(file)
                "m4a", "mp4", "aac" -> extractMp4(file)
                "ogg", "opus" -> extractOgg(file)
                else -> extractFlac(file) ?: extractId3v2(file) ?: extractMp4(file) ?: extractOgg(file)
            }
        }.getOrNull()
    }

    private fun extractFlac(file: File): LyricsResult? {
        RandomAccessFile(file, "r").use { raf ->
            val magic = ByteArray(4)
            raf.readFully(magic)
            if (String(magic, StandardCharsets.US_ASCII) != "fLaC") return null

            while (raf.filePointer + 4 <= raf.length()) {
                val hdr = ByteArray(4)
                raf.readFully(hdr)
                val headerByte = hdr[0].toInt() and 0xFF
                val isLast = (headerByte and 0x80) != 0
                val blockType = headerByte and 0x7F
                val blockLen = ((hdr[1].toInt() and 0xFF) shl 16) or
                    ((hdr[2].toInt() and 0xFF) shl 8) or
                    (hdr[3].toInt() and 0xFF)
                if (blockLen < 0 || blockLen > MAX_METADATA_BLOCK_BYTES || raf.filePointer + blockLen > raf.length()) {
                    return null
                }
                if (blockType == 4) {
                    val payload = ByteArray(blockLen)
                    raf.readFully(payload)
                    parseVorbisCommentPayload(payload, startOffset = 0)?.let { return it }
                } else {
                    raf.seek(raf.filePointer + blockLen)
                }
                if (isLast) break
            }
        }
        return null
    }

    private fun extractOgg(file: File): LyricsResult? {
        val headSize = file.length().coerceAtMost(256L * 1024L).toInt()
        if (headSize < 32) return null
        val buf = RandomAccessFile(file, "r").use { raf ->
            ByteArray(headSize).also { raf.readFully(it) }
        }
        val opusIdx = indexOfBytes(buf, "OpusTags".toByteArray(StandardCharsets.US_ASCII))
        if (opusIdx >= 0) {
            return parseVorbisCommentPayload(buf, opusIdx + 8)
        }
        val vorbisIdx = indexOfBytes(
            buf,
            byteArrayOf(0x03, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte())
        )
        if (vorbisIdx >= 0) {
            return parseVorbisCommentPayload(buf, vorbisIdx + 7)
        }
        return null
    }

    private fun parseVorbisCommentPayload(data: ByteArray, startOffset: Int): LyricsResult? {
        var pos = startOffset
        if (pos + 4 > data.size) return null
        val vendorLen = readIntLE(data, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > data.size) return null
        pos += vendorLen
        val count = readIntLE(data, pos).coerceIn(0, 500)
        pos += 4

        var syncedRaw: String? = null
        var lyricsRaw: String? = null
        var unsyncedRaw: String? = null

        for (i in 0 until count) {
            if (pos + 4 > data.size) break
            val len = readIntLE(data, pos)
            pos += 4
            if (len < 0 || pos + len > data.size) break
            val comment = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            val eq = comment.indexOf('=')
            if (eq <= 0) continue
            val key = comment.substring(0, eq).trim().uppercase()
            val value = comment.substring(eq + 1).trim()
            if (value.isEmpty()) continue
            when (key) {
                "SYNCEDLYRICS" -> if (syncedRaw == null) syncedRaw = value
                "LYRICS" -> if (lyricsRaw == null) lyricsRaw = value
                "UNSYNCEDLYRICS", "UNSYNCED LYRICS" -> if (unsyncedRaw == null) unsyncedRaw = value
            }
        }

        val chosen = syncedRaw ?: lyricsRaw ?: unsyncedRaw ?: return null
        val (lines, isSynced) = LyricsParsers.parseAutoDetect(chosen)
        return if (lines.isNotEmpty()) {
            LyricsResult(
                lines = lines,
                isSynced = isSynced,
                sourceLabel = if (isSynced) "Embedded synced" else "Embedded"
            )
        } else {
            null
        }
    }

    private fun extractId3v2(file: File): LyricsResult? {
        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(10)
            raf.readFully(hdr)
            if (hdr[0] != 'I'.code.toByte() || hdr[1] != 'D'.code.toByte() || hdr[2] != '3'.code.toByte()) {
                return null
            }
            val major = hdr[3].toInt() and 0xFF
            if (major < 3 || major > 4) return null
            val tagSize = decodeSynchsafe(hdr, 6).coerceAtMost(MAX_METADATA_BLOCK_BYTES)
            if (tagSize <= 0 || 10L + tagSize > raf.length()) return null
            val flags = hdr[5].toInt() and 0xFF
            val tagBytes = ByteArray(tagSize)
            raf.readFully(tagBytes)

            var pos = 0
            if ((flags and 0x40) != 0 && tagBytes.size >= 4) {
                val extSize = if (major == 4) decodeSynchsafe(tagBytes, 0) else readIntBE(tagBytes, 0)
                if (extSize > 0 && pos + extSize <= tagBytes.size) pos += extSize
            }

            var bestPlain: LyricsResult? = null
            while (pos + 10 <= tagBytes.size) {
                val frameId = String(tagBytes, pos, 4, StandardCharsets.US_ASCII)
                if (frameId.all { it == '\u0000' }) break
                val rawFrameSize = if (major == 4) decodeSynchsafe(tagBytes, pos + 4) else readIntBE(tagBytes, pos + 4)
                val frameSize = if (rawFrameSize <= 0 || pos + 10 + rawFrameSize > tagBytes.size) {
                    if (major == 4) readIntBE(tagBytes, pos + 4) else rawFrameSize
                } else rawFrameSize
                pos += 10
                if (frameSize <= 0 || pos + frameSize > tagBytes.size) break

                when (frameId) {
                    "SYLT" -> {
                        parseSyltFrame(tagBytes, pos, frameSize)?.let { return it }
                    }
                    "USLT" -> {
                        parseUsltFrame(tagBytes, pos, frameSize)?.let { res ->
                            if (res.isSynced) return res
                            if (bestPlain == null) bestPlain = res
                        }
                    }
                    "TXXX" -> {
                        parseTxxxLyricsFrame(tagBytes, pos, frameSize)?.let { res ->
                            if (res.isSynced) return res
                            if (bestPlain == null) bestPlain = res
                        }
                    }
                }
                pos += frameSize
            }
            return bestPlain
        }
    }

    private fun parseSyltFrame(buf: ByteArray, offset: Int, len: Int): LyricsResult? {
        if (len < 7) return null
        val encByte = buf[offset].toInt() and 0xFF
        val charset = id3Charset(encByte)
        val tsFormat = buf[offset + 4].toInt() and 0xFF
        if (tsFormat != 2) return null // 2 = milliseconds per ID3v2 spec

        val afterDesc = skipNullTerminated(buf, offset + 6, offset + len, isUtf16 = encByte == 1 || encByte == 2)
        if (afterDesc < 0) return null

        val lines = mutableListOf<LyricLine>()
        var cursor = afterDesc
        val end = offset + len
        while (cursor < end) {
            val strEnd = findNullTerminator(buf, cursor, end, isUtf16 = encByte == 1 || encByte == 2)
            if (strEnd < 0) break
            val text = String(buf, cursor, strEnd - cursor, charset).replace('\r', ' ').trim()
            val sepLen = if (encByte == 1 || encByte == 2) 2 else 1
            val tsPos = strEnd + sepLen
            if (tsPos + 4 > end) break
            val timeMs = readIntBE(buf, tsPos).toLong() and 0xFFFFFFFFL
            cursor = tsPos + 4
            if (text.isNotEmpty()) {
                lines += LyricLine(timeMs = timeMs, text = text)
            }
        }
        return if (lines.isNotEmpty()) {
            val sorted = lines.sortedBy { it.timeMs }
            LyricsResult(lines = sorted, isSynced = true, sourceLabel = "Embedded synced")
        } else null
    }

    private fun parseUsltFrame(buf: ByteArray, offset: Int, len: Int): LyricsResult? {
        if (len < 5) return null
        val encByte = buf[offset].toInt() and 0xFF
        val charset = id3Charset(encByte)
        val isUtf16 = encByte == 1 || encByte == 2
        val textStart = skipNullTerminated(buf, offset + 4, offset + len, isUtf16)
        if (textStart < 0 || textStart >= offset + len) return null
        val rawText = String(buf, textStart, (offset + len) - textStart, charset).trim('\u0000', ' ', '\r', '\n')
        if (rawText.isEmpty()) return null
        val (lines, isSynced) = LyricsParsers.parseAutoDetect(rawText)
        return if (lines.isNotEmpty()) {
            LyricsResult(lines = lines, isSynced = isSynced, sourceLabel = if (isSynced) "Embedded synced" else "Embedded")
        } else null
    }

    private fun parseTxxxLyricsFrame(buf: ByteArray, offset: Int, len: Int): LyricsResult? {
        if (len < 3) return null
        val encByte = buf[offset].toInt() and 0xFF
        val charset = id3Charset(encByte)
        val isUtf16 = encByte == 1 || encByte == 2
        val end = offset + len
        val descEnd = findNullTerminator(buf, offset + 1, end, isUtf16)
        if (descEnd < 0) return null
        val desc = String(buf, offset + 1, descEnd - (offset + 1), charset).trim('\u0000', ' ').uppercase()
        if (!desc.contains("LYRIC")) return null
        val valStart = descEnd + (if (isUtf16) 2 else 1)
        if (valStart >= end) return null
        val value = String(buf, valStart, end - valStart, charset).trim('\u0000', ' ', '\r', '\n')
        if (value.isEmpty()) return null
        val (lines, isSynced) = LyricsParsers.parseAutoDetect(value)
        return if (lines.isNotEmpty()) {
            LyricsResult(lines = lines, isSynced = isSynced, sourceLabel = if (isSynced) "Embedded synced" else "Embedded")
        } else null
    }

    private fun extractMp4(file: File): LyricsResult? {
        RandomAccessFile(file, "r").use { raf ->
            val moovRange = findMp4Atom(raf, 0L, raf.length(), "moov") ?: return null
            val udtaRange = findMp4Atom(raf, moovRange.first + 8, moovRange.second, "udta") ?: return null
            val metaRange = findMp4Atom(raf, udtaRange.first + 8, udtaRange.second, "meta") ?: return null
            // 'meta' FullBox starts with 4 version/flags bytes before child atoms
            val ilstRange = findMp4Atom(raf, metaRange.first + 12, metaRange.second, "ilst") ?: return null
            val lyrRange = findMp4AtomBytes(
                raf,
                ilstRange.first + 8,
                ilstRange.second,
                byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
            ) ?: return null
            val dataRange = findMp4Atom(raf, lyrRange.first + 8, lyrRange.second, "data") ?: return null
            val payloadStart = dataRange.first + 16L // atom(8) + type/flags(4) + locale(4)
            val payloadLen = (dataRange.second - payloadStart).toInt()
            if (payloadLen <= 0 || payloadLen > MAX_METADATA_BLOCK_BYTES) return null
            raf.seek(payloadStart)
            val payload = ByteArray(payloadLen)
            raf.readFully(payload)
            val text = String(payload, StandardCharsets.UTF_8).trim()
            if (text.isEmpty()) return null
            val (lines, isSynced) = LyricsParsers.parseAutoDetect(text)
            return if (lines.isNotEmpty()) {
                LyricsResult(lines = lines, isSynced = isSynced, sourceLabel = if (isSynced) "Embedded synced" else "Embedded")
            } else null
        }
    }

    private fun findMp4Atom(raf: RandomAccessFile, start: Long, end: Long, name: String): Pair<Long, Long>? =
        findMp4AtomBytes(raf, start, end, name.toByteArray(StandardCharsets.ISO_8859_1))

    private fun findMp4AtomBytes(raf: RandomAccessFile, start: Long, end: Long, target: ByteArray): Pair<Long, Long>? {
        var pos = start
        val hdr = ByteArray(8)
        while (pos + 8 <= end) {
            raf.seek(pos)
            raf.readFully(hdr)
            var size = readIntBE(hdr, 0).toLong() and 0xFFFFFFFFL
            var atomHeaderLen = 8L
            if (size == 1L && pos + 16 <= end) {
                size = raf.readLong()
                atomHeaderLen = 16L
            } else if (size == 0L) {
                size = end - pos
            }
            if (size < atomHeaderLen || pos + size > end) return null
            if (hdr[4] == target[0] && hdr[5] == target[1] && hdr[6] == target[2] && hdr[7] == target[3]) {
                return pos to (pos + size)
            }
            pos += size
        }
        return null
    }

    private fun id3Charset(b: Int): Charset = when (b) {
        1 -> StandardCharsets.UTF_16
        2 -> StandardCharsets.UTF_16BE
        3 -> StandardCharsets.UTF_8
        else -> StandardCharsets.ISO_8859_1
    }

    private fun findNullTerminator(buf: ByteArray, start: Int, end: Int, isUtf16: Boolean): Int {
        var i = start
        if (isUtf16) {
            while (i + 1 < end) {
                if (buf[i].toInt() == 0 && buf[i + 1].toInt() == 0) return i
                i += 2
            }
        } else {
            while (i < end) {
                if (buf[i].toInt() == 0) return i
                i++
            }
        }
        return -1
    }

    private fun skipNullTerminated(buf: ByteArray, start: Int, end: Int, isUtf16: Boolean): Int {
        val term = findNullTerminator(buf, start, end, isUtf16)
        return if (term < 0) -1 else term + (if (isUtf16) 2 else 1)
    }

    private fun decodeSynchsafe(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun readIntBE(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    private fun readIntLE(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
