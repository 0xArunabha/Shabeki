package com.shabeki.player.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class FlacStreamSpec(
    val sampleRateHz: Int,
    val channels: Int,
    val bitDepth: Int,
    val totalSamples: Long = 0L
) {
    val isHiRes: Boolean
        get() = bitDepth > 16 || sampleRateHz > 48_000

    fun formatSampleRateKhz(): String {
        val khz = sampleRateHz / 1000.0
        return if (khz % 1.0 == 0.0) {
            "${khz.toInt()} KHZ"
        } else {
            String.format(Locale.US, "%.1f KHZ", khz)
        }
    }

    fun formatCodecLabel(): String = "${bitDepth}-BIT · ${formatSampleRateKhz()} FLAC"

    fun formatBitAndRateBadge(): String = "${bitDepth}-BIT / ${formatSampleRateKhz()}"
}

/**
 * Pure-Kotlin fLaC STREAMINFO parser and minimal HTTP Range header prober.
 * Parses sample rate, channel count, and bit depth from either:
 * - in-memory FLAC container headers / Media3 Format.initializationData
 * - remote HTTP(S) FLAC URLs via `Range: bytes=0-41` capped strictly at 42 bytes
 */
object FlacHeaderProber {

    const val MAX_HEADER_BYTES = 42
    private const val STREAMINFO_OFFSET = 8
    private const val STREAMINFO_BYTES = 34
    private const val MIN_HEADER_BYTES_FOR_SPEC = STREAMINFO_OFFSET + 14

    private val cache = ConcurrentHashMap<String, FlacStreamSpec>()

    private val defaultHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun getCached(url: String?): FlacStreamSpec? {
        val key = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return cache[key]
    }

    fun cacheSpec(url: String?, spec: FlacStreamSpec) {
        val key = url?.trim()?.takeIf { it.isNotEmpty() } ?: return
        cache[key] = spec
    }

    fun clearCache() {
        cache.clear()
    }

    /**
     * Parses Media3 `Format.initializationData` for `audio/flac`.
     * Supports both 42-byte `"fLaC"` headers and raw 34-byte STREAMINFO payloads.
     */
    fun parseInitializationData(initializationData: List<ByteArray>?): FlacStreamSpec? {
        if (initializationData.isNullOrEmpty()) return null
        for (buf in initializationData) {
            parseFlacHeader(buf)?.let { return it }
            if (buf.size == STREAMINFO_BYTES) {
                parseRawStreamInfo(buf)?.let { return it }
            }
        }
        return null
    }

    /**
     * Parses a `"fLaC"` header starting at byte 0 followed by a STREAMINFO metadata block.
     */
    fun parseFlacHeader(bytes: ByteArray, length: Int = bytes.size): FlacStreamSpec? {
        val safeLen = length.coerceAtMost(bytes.size)
        if (safeLen < MIN_HEADER_BYTES_FOR_SPEC) return null
        if (bytes[0] != 'f'.code.toByte() ||
            bytes[1] != 'L'.code.toByte() ||
            bytes[2] != 'a'.code.toByte() ||
            bytes[3] != 'C'.code.toByte()
        ) {
            return null
        }
        val blockType = bytes[4].toInt() and 0x7F
        if (blockType != 0) return null
        return parseRawStreamInfo(bytes, offset = STREAMINFO_OFFSET, length = safeLen - STREAMINFO_OFFSET)
    }

    /**
     * Parses a raw STREAMINFO metadata payload (typically 34 bytes; requires at least 14 bytes).
     */
    fun parseRawStreamInfo(
        bytes: ByteArray,
        offset: Int = 0,
        length: Int = bytes.size - offset
    ): FlacStreamSpec? {
        if (offset < 0 || length < 14 || offset + length > bytes.size) return null
        val minBlockSize = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
        val maxBlockSize = ((bytes[offset + 2].toInt() and 0xFF) shl 8) or (bytes[offset + 3].toInt() and 0xFF)
        // Per FLAC spec, block sizes are 16..65535 when populated; reject blatantly invalid non-zero mismatch
        if (minBlockSize != 0 && minBlockSize < 16) return null
        if (maxBlockSize != 0 && maxBlockSize < minBlockSize) return null

        val b10 = bytes[offset + 10].toInt() and 0xFF
        val b11 = bytes[offset + 11].toInt() and 0xFF
        val b12 = bytes[offset + 12].toInt() and 0xFF
        val b13 = bytes[offset + 13].toInt() and 0xFF

        val sampleRateHz = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
        val channels = ((b12 ushr 1) and 0x07) + 1
        val bitDepth = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1

        if (sampleRateHz !in 4_000..655_350) return null
        if (channels !in 1..8) return null
        if (bitDepth !in 4..32) return null

        val totalSamples = if (length >= 18) {
            val b14 = bytes[offset + 14].toLong() and 0xFFL
            val b15 = bytes[offset + 15].toLong() and 0xFFL
            val b16 = bytes[offset + 16].toLong() and 0xFFL
            val b17 = bytes[offset + 17].toLong() and 0xFFL
            ((b13.toLong() and 0x0FL) shl 32) or (b14 shl 24) or (b15 shl 16) or (b16 shl 8) or b17
        } else {
            0L
        }

        return FlacStreamSpec(
            sampleRateHz = sampleRateHz,
            channels = channels,
            bitDepth = bitDepth,
            totalSamples = totalSamples
        )
    }

    /**
     * Fetches up to 42 bytes (`Range: bytes=0-41`) from an HTTP(S) FLAC URL, parses STREAMINFO,
     * and caches successful results in memory.
     */
    suspend fun probeUrl(
        url: String,
        httpClient: OkHttpClient = defaultHttpClient
    ): FlacStreamSpec? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            return@withContext null
        }
        cache[cleanUrl]?.let { return@withContext it }

        val client = httpClient.newBuilder()
            .callTimeout(5L, TimeUnit.SECONDS)
            .build()

        val req = Request.Builder()
            .url(cleanUrl)
            .header("User-Agent", SHABEKI_USER_AGENT)
            .header("Range", "bytes=0-${MAX_HEADER_BYTES - 1}")
            .build()

        val spec = runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.code != 200 && resp.code != 206) return@use null
                val body = resp.body ?: return@use null
                val buf = ByteArray(MAX_HEADER_BYTES)
                var totalRead = 0
                body.byteStream().use { inp ->
                    while (totalRead < MAX_HEADER_BYTES) {
                        val n = inp.read(buf, totalRead, MAX_HEADER_BYTES - totalRead)
                        if (n <= 0) break
                        totalRead += n
                    }
                }
                parseFlacHeader(buf, totalRead)
            }
        }.getOrNull()

        if (spec != null) {
            cache[cleanUrl] = spec
        }
        spec
    }
}
