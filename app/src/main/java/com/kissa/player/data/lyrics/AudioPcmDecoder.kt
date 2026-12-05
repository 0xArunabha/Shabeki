package com.kissa.player.data.lyrics

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.kissa.player.data.db.CachedYtmAudioDao
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.NavidromeProvider
import com.kissa.player.data.source.SHABEKI_USER_AGENT
import com.kissa.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class DecodedAudioSource(
    val mono16kSamples: FloatArray,
    val decodedDurationMs: Long
)

/**
 * Decodes up to the first 180 seconds of a track into a 16 kHz mono float array using Android's
 * hardware/platform MediaExtractor + MediaCodec pipeline, downsampling chunk-by-chunk on the fly.
 */
class AudioPcmDecoder(
    private val context: Context,
    private val cachedYtmAudioDao: CachedYtmAudioDao? = null,
    private val ytmProvider: YouTubeMusicProvider? = null,
    private val navidromeProvider: NavidromeProvider? = null
) {

    suspend fun decodeToMono16k(
        track: Track,
        maxDurationMs: Long = DEFAULT_MAX_DECODE_MS
    ): DecodedAudioSource? = withContext(Dispatchers.IO) {
        if (track.isLiveStream || track.sourceType == SourceType.RADIO || track.sourceType == SourceType.AUDIOBOOK) {
            return@withContext null
        }

        val resolved = resolveDataSource(track) ?: return@withContext null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            when (resolved) {
                is DataSourceTarget.LocalFile -> extractor.setDataSource(resolved.file.absolutePath)
                is DataSourceTarget.ContentUri -> extractor.setDataSource(context, resolved.uri, null)
                is DataSourceTarget.RemoteUrl -> extractor.setDataSource(resolved.url, resolved.headers)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = audioFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var channelCount = audioFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
            var pcmEncoding = audioFormat.getIntegerOrDefault(
                MediaFormat.KEY_PCM_ENCODING,
                AudioFormat.ENCODING_PCM_16BIT
            )

            extractor.selectTrack(audioTrackIndex)
            val created = MediaCodec.createDecoderByType(mime)
            codec = created
            created.configure(audioFormat, null, null, 0)
            created.start()

            val monoOut = ArrayList<Float>(16_000 * 60)
            val maxSamples = ((maxDurationMs / 1000.0) * LyricsAutoSyncDsp.TARGET_SAMPLE_RATE).toInt()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var maxDecodedPtsUs = 0L

            while (!sawOutputEos && monoOut.size < maxSamples) {
                coroutineContext.ensureActive()

                if (!sawInputEos) {
                    val inIdx = created.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = created.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                created.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                if (ptsUs > maxDurationMs * 1000L + 2_000_000L) {
                                    created.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    created.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val outIdx = created.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = created.outputFormat
                        sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channelCount = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount).coerceIn(1, 8)
                        pcmEncoding = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                    }

                    outIdx >= 0 -> {
                        val outBuf = created.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN)

                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = chunk.asFloatBuffer()
                                val count = floatBuf.remaining()
                                val shorts = ShortArray(count)
                                for (k in 0 until count) {
                                    shorts[k] = (floatBuf.get(k).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                }
                                LyricsAutoSyncDsp.downsampleInterleavedPcm16ToMono16k(
                                    shorts,
                                    count,
                                    sampleRate,
                                    channelCount,
                                    monoOut
                                )
                            } else {
                                val shortBuf = chunk.asShortBuffer()
                                val count = shortBuf.remaining()
                                val shorts = ShortArray(count)
                                shortBuf.get(shorts)
                                LyricsAutoSyncDsp.downsampleInterleavedPcm16ToMono16k(
                                    shorts,
                                    count,
                                    sampleRate,
                                    channelCount,
                                    monoOut
                                )
                            }
                            if (bufferInfo.presentationTimeUs > maxDecodedPtsUs) {
                                maxDecodedPtsUs = bufferInfo.presentationTimeUs
                            }
                        }
                        val eos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        created.releaseOutputBuffer(outIdx, false)
                        if (eos) sawOutputEos = true
                    }
                }
            }

            if (monoOut.size < LyricsAutoSyncDsp.TARGET_SAMPLE_RATE * 5) return@withContext null
            val finalSize = monoOut.size.coerceAtMost(maxSamples)
            val resultArr = FloatArray(finalSize) { monoOut[it] }
            DecodedAudioSource(
                mono16kSamples = resultArr,
                decodedDurationMs = (finalSize.toLong() * 1000L) / LyricsAutoSyncDsp.TARGET_SAMPLE_RATE
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun resolveDataSource(track: Track): DataSourceTarget? {
        track.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
            val f = File(path)
            if (f.exists() && f.isFile) return DataSourceTarget.LocalFile(f)
        }

        val cacheKey = track.offlineCacheKey
        if (!cacheKey.isNullOrBlank()) {
            val cached = runCatching { cachedYtmAudioDao?.getByVideoId(cacheKey)?.localFilePath }.getOrNull()
            if (!cached.isNullOrBlank()) {
                val f = File(cached)
                if (f.exists() && f.isFile) return DataSourceTarget.LocalFile(f)
            }
        }

        val rawUri = track.mediaUri
        if (rawUri.startsWith("content://", ignoreCase = true) || rawUri.startsWith("file://", ignoreCase = true)) {
            return DataSourceTarget.ContentUri(Uri.parse(rawUri))
        }
        if (rawUri.startsWith("http://", ignoreCase = true) || rawUri.startsWith("https://", ignoreCase = true)) {
            return DataSourceTarget.RemoteUrl(rawUri, mapOf("User-Agent" to SHABEKI_USER_AGENT))
        }
        if (rawUri.startsWith("ytm://", ignoreCase = true) || !track.ytmVideoId.isNullOrBlank()) {
            val resolved = ytmProvider?.resolveStream(track) ?: return null
            return DataSourceTarget.RemoteUrl(resolved.url, mapOf("User-Agent" to resolved.userAgent))
        }
        if (track.sourceType == SourceType.NAVIDROME || rawUri.startsWith("nd://", ignoreCase = true)) {
            val url = navidromeProvider?.resolveStreamUri(track) ?: return null
            return DataSourceTarget.RemoteUrl(url, mapOf("User-Agent" to SHABEKI_USER_AGENT))
        }
        return null
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultVal: Int): Int =
        if (containsKey(key)) getInteger(key) else defaultVal

    private sealed interface DataSourceTarget {
        data class LocalFile(val file: File) : DataSourceTarget
        data class ContentUri(val uri: Uri) : DataSourceTarget
        data class RemoteUrl(val url: String, val headers: Map<String, String>) : DataSourceTarget
    }

    companion object {
        const val DEFAULT_MAX_DECODE_MS = 180_000L
        private const val TIMEOUT_US = 10_000L
    }
}
