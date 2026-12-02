package com.kissa.player.data.lyrics

import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.LyricsResult
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.SHABEKI_USER_AGENT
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
    private val cache = ConcurrentHashMap<String, LyricsResult>()

    suspend fun getLyricsResultForTrack(track: Track): LyricsResult {
        cache[track.id]?.let { return it }

        // Try sidecar .lrc file first for local tracks
        if (track.localFilePath != null) {
            val audioFile = File(track.localFilePath)
            val lrcFile = File(audioFile.parentFile, audioFile.nameWithoutExtension + ".lrc")
            if (lrcFile.exists()) {
                runCatching { parseLrc(lrcFile.readText()) }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { lines ->
                        val res = LyricsResult(lines = lines, isSynced = true, sourceLabel = "Sidecar .lrc")
                        cache[track.id] = res
                        return res
                    }
            }
        }

        val remote = fetchFromLrcLib(track)
        if (remote.lines.isNotEmpty()) {
            cache[track.id] = remote
        }
        return remote
    }

    suspend fun getLyricsForTrack(track: Track): List<LyricLine> =
        getLyricsResultForTrack(track).lines

    private suspend fun fetchFromLrcLib(track: Track): LyricsResult = withContext(Dispatchers.IO) {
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
                .header("User-Agent", SHABEKI_USER_AGENT)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext LyricsResult()
                val body = resp.body?.string() ?: return@withContext LyricsResult()
                parseLrcLibJson(JSONObject(body))
            }
        }.getOrDefault(LyricsResult())
    }

    companion object {
        fun parseLrcLibJson(json: JSONObject): LyricsResult {
            val synced = json.optString("syncedLyrics")
            if (synced.isNotBlank()) {
                val parsedSynced = parseLrc(synced)
                if (parsedSynced.isNotEmpty()) {
                    return LyricsResult(lines = parsedSynced, isSynced = true, sourceLabel = "LRCLIB Synced")
                }
            }
            val plain = json.optString("plainLyrics")
            if (plain.isNotBlank()) {
                val plainLines = plain.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { LyricLine(timeMs = -1L, text = it) }
                if (plainLines.isNotEmpty()) {
                    return LyricsResult(lines = plainLines, isSynced = false, sourceLabel = "LRCLIB Plain")
                }
            }
            return LyricsResult()
        }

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
