package com.kissa.player.data.lyrics

import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class LyricsRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val cache = ConcurrentHashMap<String, List<LyricLine>>()

    suspend fun getLyricsForTrack(track: Track): List<LyricLine> {
        cache[track.id]?.let { return it }

        // Try sidecar .lrc file first for local tracks
        if (track.localFilePath != null) {
            val audioFile = File(track.localFilePath)
            val lrcFile = File(audioFile.parentFile, audioFile.nameWithoutExtension + ".lrc")
            if (lrcFile.exists()) {
                runCatching { parseLrc(lrcFile.readText()) }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let {
                        cache[track.id] = it
                        return it
                    }
            }
        }

        val remote = fetchFromLrcLib(track)
        if (remote.isNotEmpty()) {
            cache[track.id] = remote
        }
        return remote
    }

    private suspend fun fetchFromLrcLib(track: Track): List<LyricLine> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanArtist = track.artist.substringBefore("·").trim()
            val cleanTitle = track.title.substringBefore("(").trim()
            val durSec = (track.durationMs / 1000L).coerceAtLeast(1L)

            val url = "https://lrclib.net/api/get?" +
                "artist_name=${URLEncoder.encode(cleanArtist, "UTF-8")}" +
                "&track_name=${URLEncoder.encode(cleanTitle, "UTF-8")}" +
                "&album_name=${URLEncoder.encode(track.album, "UTF-8")}" +
                "&duration=$durSec"

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ShabekiPlayer/1.0.0")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val json = JSONObject(resp.body?.string() ?: return@withContext emptyList())
                val synced = json.optString("syncedLyrics")
                if (synced.isNotBlank()) {
                    parseLrc(synced)
                } else {
                    val plain = json.optString("plainLyrics")
                    if (plain.isNotBlank()) {
                        plain.lines().filter { it.isNotBlank() }.mapIndexed { idx, line ->
                            LyricLine(timeMs = idx * 4500L, text = line.trim())
                        }
                    } else {
                        emptyList()
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        fun parseLrc(lrcContent: String): List<LyricLine> {
            val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
            val lines = mutableListOf<LyricLine>()
            lrcContent.lineSequence().forEach { raw ->
                val match = regex.find(raw.trim()) ?: return@forEach
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    3 -> fracRaw.toLong()
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines += LyricLine(timeMs = (min * 60 + sec) * 1000L + ms, text = text)
                }
            }
            return lines.sortedBy { it.timeMs }
        }
    }
}
