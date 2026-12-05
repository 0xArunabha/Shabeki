package com.shabeki.player.data.source

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.io.File

class LocalMediaProvider(private val context: Context) : MusicProvider {

    override val sourceType: SourceType = SourceType.LOCAL

    override suspend fun loadCatalog(): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        @Suppress("DEPRECATION")
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.YEAR,
                MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATA
            )
        } else {
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.YEAR,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DISPLAY_NAME
            )
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 2000"
        val sortOrder = "${MediaStore.Audio.Media.ALBUM} ASC, ${MediaStore.Audio.Media.TRACK} ASC"

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                var index = 1
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.let(::repairUtf8Mojibake)?.takeIf { it.isNotBlank() }
                        ?: "Untitled Track"
                    val artist = cursor.getString(artistCol)?.let(::repairUtf8Mojibake)?.takeIf { it != "<unknown>" && it.isNotBlank() }
                        ?: "Unknown Artist"
                    val album = cursor.getString(albumCol)?.let(::repairUtf8Mojibake)?.takeIf { it != "<unknown>" && it.isNotBlank() }
                        ?: "Device Folder"
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val trackNum = cursor.getInt(trackCol) % 1000
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val year = cursor.getInt(yearCol)
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol).orEmpty() else ""
                    val directPath = if (dataCol >= 0) cursor.getString(dataCol)?.takeIf { it.isNotBlank() } else null
                    val resolvedFilePath = directPath ?: buildPathFromRelative(relPath, displayName)
                    val folderName = extractFolderLabel(relPath.ifBlank { resolvedFilePath.orEmpty() })

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else null

                    val codecShort = codecLabelFromMime(mime)
                    val sideCode = if (trackNum > 0) {
                        val side = if (trackNum <= 6) "A" else "B"
                        val slot = if (trackNum <= 6) trackNum else trackNum - 6
                        "$side$slot"
                    } else {
                        "L${index.toString().padStart(2, '0')}"
                    }

                    tracks += Track(
                        id = "local_$id",
                        title = title,
                        artist = artist,
                        album = album,
                        catalogNumber = "LOC-${albumId.toString().takeLast(3).padStart(3, '0')}",
                        sideCode = sideCode,
                        durationMs = durationMs,
                        sourceType = SourceType.LOCAL,
                        mediaUri = contentUri.toString(),
                        artworkUri = artUri,
                        albumId = albumId,
                        folderName = folderName,
                        codecLabel = codecShort,
                        formatShort = codecShort,
                        yearLabel = if (year > 1900) "$year · $codecShort" else codecShort,
                        linerNote = "Local device audio ($mime).",
                        localFilePath = resolvedFilePath
                    )
                    index++
                }
            }
        }
        tracks
    }

    private fun buildPathFromRelative(relPath: String, displayName: String): String? {
        if (relPath.isBlank() || displayName.isBlank()) return null
        val root = Environment.getExternalStorageDirectory() ?: return null
        return File(File(root, relPath), displayName).absolutePath
    }

    override suspend fun search(query: String): List<Track> {
        val q = query.trim().lowercase()
        val all = loadCatalog()
        return if (q.isEmpty()) all else all.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }

    fun readTechnicalTelemetry(uriString: String): String? {
        val headerInfo = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                val head = ByteArray(256)
                val read = stream.read(head)
                if (read > 0) parseLosslessHeader(head, read) else null
            }
        }.getOrNull()

        return runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, Uri.parse(uriString), null)
                var label: String? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        val sampleRateHz = headerInfo?.sampleRateHz
                            ?: if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            } else 44_100
                        val sampleRate = sampleRateHz / 1000.0
                        val bitDepth = headerInfo?.bitDepth
                            ?: if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                    AudioFormat.ENCODING_PCM_FLOAT -> 32
                                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                    AudioFormat.ENCODING_PCM_32BIT -> 32
                                    AudioFormat.ENCODING_PCM_16BIT -> 16
                                    else -> null
                                }
                            } else null
                        val bitrate = if (bitDepth == null && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            "${format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000} KBPS"
                        } else null
                        val srText = if (sampleRate % 1.0 == 0.0) {
                            "${sampleRate.toInt()} KHZ"
                        } else {
                            "${"%.1f".format(sampleRate)} KHZ"
                        }
                        val depthText = bitDepth?.let { "$it-BIT" }
                        label = listOfNotNull(codecLabelFromMime(mime), depthText, srText, bitrate).joinToString(" · ")
                        break
                    }
                }
                label
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrNull() ?: headerInfo?.let { info ->
            val sr = info.sampleRateHz / 1000.0
            val srText = if (sr % 1.0 == 0.0) "${sr.toInt()} KHZ" else "${"%.1f".format(sr)} KHZ"
            "${info.codecLabel} · ${info.bitDepth}-BIT · $srText"
        }
    }

    data class LosslessHeaderInfo(
        val codecLabel: String,
        val sampleRateHz: Int,
        val bitDepth: Int
    )

    companion object {
        /** Repairs ID3 tags stored as UTF-8 bytes misread through Windows-1252 / Latin-1 (e.g. "+-=Ã·Ã—" -> "+-=÷×"). */
        internal fun repairUtf8Mojibake(raw: String): String {
            if (raw.none { it in '\u00C2'..'\u00F4' }) return raw
            val cp1252 = Charset.forName("windows-1252")
            if (!cp1252.newEncoder().canEncode(raw)) return raw
            return runCatching {
                val bytes = raw.toByteArray(cp1252)
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val decoded = decoder.decode(ByteBuffer.wrap(bytes)).toString()
                if (decoded != raw) decoded else raw
            }.getOrDefault(raw)
        }

        fun parseLosslessHeader(bytes: ByteArray, length: Int = bytes.size): LosslessHeaderInfo? {
            if (length < 26) return null
            // FLAC signature "fLaC" followed by STREAMINFO (type 0)
            if (bytes[0] == 'f'.code.toByte() &&
                bytes[1] == 'L'.code.toByte() &&
                bytes[2] == 'a'.code.toByte() &&
                bytes[3] == 'C'.code.toByte() &&
                length >= 24
            ) {
                val base = 8 // 4 byte magic + 4 byte metadata block header
                val b10 = bytes[base + 10].toInt() and 0xFF
                val b11 = bytes[base + 11].toInt() and 0xFF
                val b12 = bytes[base + 12].toInt() and 0xFF
                val b13 = bytes[base + 13].toInt() and 0xFF
                val sampleRate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                val bitsPerSample = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
                if (sampleRate > 0 && bitsPerSample in 8..32) {
                    return LosslessHeaderInfo("FLAC", sampleRate, bitsPerSample)
                }
            }

            // RIFF....WAVE container scanning for "fmt " chunk
            if (length >= 40 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'A'.code.toByte() &&
                bytes[10] == 'V'.code.toByte() &&
                bytes[11] == 'E'.code.toByte()
            ) {
                var off = 12
                while (off + 8 <= length) {
                    val isFmt = bytes[off] == 'f'.code.toByte() &&
                        bytes[off + 1] == 'm'.code.toByte() &&
                        bytes[off + 2] == 't'.code.toByte() &&
                        bytes[off + 3] == ' '.code.toByte()
                    val chunkSize = ((bytes[off + 4].toInt() and 0xFF)) or
                        ((bytes[off + 5].toInt() and 0xFF) shl 8) or
                        ((bytes[off + 6].toInt() and 0xFF) shl 16) or
                        ((bytes[off + 7].toInt() and 0xFF) shl 24)
                    val dataStart = off + 8
                    if (isFmt && dataStart + 16 <= length) {
                        val sr = (bytes[dataStart + 4].toInt() and 0xFF) or
                            ((bytes[dataStart + 5].toInt() and 0xFF) shl 8) or
                            ((bytes[dataStart + 6].toInt() and 0xFF) shl 16) or
                            ((bytes[dataStart + 7].toInt() and 0xFF) shl 24)
                        val bps = (bytes[dataStart + 14].toInt() and 0xFF) or
                            ((bytes[dataStart + 15].toInt() and 0xFF) shl 8)
                        if (sr > 0 && bps in 8..64) {
                            return LosslessHeaderInfo("WAV", sr, bps)
                        }
                        break
                    }
                    if (chunkSize < 0) break
                    off = dataStart + chunkSize + (chunkSize and 1)
                }
            }
            return null
        }
    }

    private fun extractFolderLabel(rawPath: String): String {
        val clean = rawPath.trim().replace('\\', '/').trim('/')
        if (clean.isEmpty()) return "Device Audio"
        val segments = clean.split('/').filter { it.isNotBlank() }
        // DATA gives .../Folder/song.ext while RELATIVE_PATH gives Music/Folder
        val folderSegments = if (segments.lastOrNull()?.contains('.') == true) {
            segments.dropLast(1)
        } else {
            segments
        }
        return folderSegments.takeLast(2).joinToString(" / ").ifBlank { "Device Audio" }
    }

    private fun codecLabelFromMime(mime: String): String = when {
        mime.contains("flac", ignoreCase = true) -> "FLAC"
        mime.contains("wav", ignoreCase = true) || mime.contains("pcm", ignoreCase = true) -> "WAV"
        mime.contains("raw", ignoreCase = true) -> "PCM"
        mime.contains("opus", ignoreCase = true) -> "OPUS"
        mime.contains("ogg", ignoreCase = true) || mime.contains("vorbis", ignoreCase = true) -> "OGG"
        mime.contains("mp4", ignoreCase = true) || mime.contains("aac", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) -> "AAC"
        mime.contains("alac", ignoreCase = true) -> "ALAC"
        else -> "MP3"
    }
}
