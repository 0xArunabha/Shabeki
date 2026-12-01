package com.kissa.player.data.source

import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RadioCue(
    val title: String,
    val artist: String,
    val album: String,
    val year: String,
    val artworkUri: String?,
    val elapsedMs: Long,
    val durationMs: Long
)

data class ResolvedRadioBlock(
    val channelId: String,
    val streamUrl: String,
    val lengthMs: Long,
    val endEvent: Long,
    val cues: List<RadioCue>
)

/**
 * Curated HTTPS native-FLAC Internet Radio provider (Radio Paradise block FLAC streams +
 * live Classical/Independent HTTPS FLAC broadcasters) with dynamic song/cover cue tracking.
 */
class LosslessRadioProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MusicProvider {

    override val sourceType: SourceType = SourceType.RADIO

    private val activeBlocks = ConcurrentHashMap<String, ResolvedRadioBlock>()

    override suspend fun loadCatalog(): List<Track> = BUILTIN_STATIONS

    override suspend fun search(query: String): List<Track> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return BUILTIN_STATIONS
        return BUILTIN_STATIONS.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.linerNote.lowercase().contains(q)
        }
    }

    suspend fun resolveRadioBlock(channelId: String, event: Long? = null): ResolvedRadioBlock? = withContext(Dispatchers.IO) {
        val url = buildString {
            append("https://api.radioparadise.com/api/get_block?bitrate=4&info=true&chan=")
            append(channelId)
            if (event != null && event > 0L) {
                append("&event=")
                append(event)
            }
        }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ShabekiPlayer/1.0.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val parsed = parseRadioParadiseBlock(JSONObject(body), channelId)
                if (parsed != null) {
                    activeBlocks[channelId] = parsed
                }
                parsed
            }
        }.getOrNull()
    }

    fun currentCueFor(channelId: String, positionMs: Long): RadioCue? {
        val block = activeBlocks[channelId] ?: return null
        return cueForPosition(block.cues, positionMs)
    }

    companion object {
        fun parseRadioParadiseBlock(root: JSONObject, channelId: String): ResolvedRadioBlock? {
            val url = root.optString("url").takeIf { it.isNotBlank() } ?: return null
            // RP `length` field is returned in seconds (float/double)
            val lengthSec = root.optDouble("length", 0.0)
            val lengthMs = if (lengthSec > 0.0) (lengthSec * 1000.0).toLong() else 1_200_000L
            val endEvent = root.optLong("end_event", 0L)

            val songObj = root.optJSONObject("song")
            val cues = mutableListOf<RadioCue>()
            if (songObj != null) {
                val keys = songObj.keys()
                while (keys.hasNext()) {
                    val s = songObj.optJSONObject(keys.next()) ?: continue
                    val title = s.optString("title").takeIf { it.isNotBlank() } ?: continue
                    val artist = s.optString("artist").ifBlank { "Radio Paradise" }
                    val album = s.optString("album").ifBlank { "FLAC Stream" }
                    val year = s.optString("year").ifBlank { "" }
                    val rawCover = s.optString("cover").takeIf { it.isNotBlank() }
                    val coverUrl = when {
                        rawCover == null -> null
                        rawCover.startsWith("http") -> rawCover
                        else -> "https://img.radioparadise.com/${rawCover.trimStart('/')}"
                    }
                    cues += RadioCue(
                        title = title,
                        artist = artist,
                        album = album,
                        year = year,
                        artworkUri = coverUrl,
                        elapsedMs = s.optLong("elapsed", 0L).coerceAtLeast(0L),
                        durationMs = s.optLong("duration", 180_000L).coerceAtLeast(1_000L)
                    )
                }
            }
            return ResolvedRadioBlock(
                channelId = channelId,
                streamUrl = url,
                lengthMs = lengthMs,
                endEvent = endEvent,
                cues = cues.sortedBy { it.elapsedMs }
            )
        }

        fun cueForPosition(cues: List<RadioCue>, positionMs: Long): RadioCue? {
            if (cues.isEmpty()) return null
            return cues.lastOrNull { positionMs >= it.elapsedMs } ?: cues.first()
        }

        val BUILTIN_STATIONS: List<Track> = listOf(
            Track(
                id = "radio_rp_0",
                title = "Radio Paradise · Main Mix",
                artist = "Eclectic · Listener-Supported FLAC",
                album = "Live Lossless Stream",
                catalogNumber = "FLAC-01",
                sideCode = "R1",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "rpradio://0",
                artworkUri = "https://img.radioparadise.com/channels/0/channel_image_large.jpg",
                codecLabel = "16-BIT · 44.1 KHZ FLAC",
                formatShort = "FLAC LIVE",
                yearLabel = "LIVE MIX",
                linerNote = "Uncompressed native FLAC stream (Main Eclectic Mix) with live track & cover cues.",
                isLiveStream = true,
                streamChannelId = "0"
            ),
            Track(
                id = "radio_rp_1",
                title = "Radio Paradise · Mellow Mix",
                artist = "Acoustic · Downtempo · FLAC",
                album = "Live Lossless Stream",
                catalogNumber = "FLAC-02",
                sideCode = "R2",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "rpradio://1",
                artworkUri = "https://img.radioparadise.com/channels/1/channel_image_large.jpg",
                codecLabel = "16-BIT · 44.1 KHZ FLAC",
                formatShort = "FLAC LIVE",
                yearLabel = "LIVE MIX",
                linerNote = "Laid-back acoustic, indie folk, and atmospheric cuts in native FLAC.",
                isLiveStream = true,
                streamChannelId = "1"
            ),
            Track(
                id = "radio_rp_2",
                title = "Radio Paradise · Rock Mix",
                artist = "Classic & Indie Rock · FLAC",
                album = "Live Lossless Stream",
                catalogNumber = "FLAC-03",
                sideCode = "R3",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "rpradio://2",
                artworkUri = "https://img.radioparadise.com/channels/2/channel_image_large.jpg",
                codecLabel = "16-BIT · 44.1 KHZ FLAC",
                formatShort = "FLAC LIVE",
                yearLabel = "LIVE MIX",
                linerNote = "Heavier guitar-driven rock and progressive classics in native FLAC.",
                isLiveStream = true,
                streamChannelId = "2"
            ),
            Track(
                id = "radio_rp_3",
                title = "Radio Paradise · Global Mix",
                artist = "World · Jazz Fusion · Groove · FLAC",
                album = "Live Lossless Stream",
                catalogNumber = "FLAC-04",
                sideCode = "R4",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "rpradio://3",
                artworkUri = "https://img.radioparadise.com/channels/3/channel_image_large.jpg",
                codecLabel = "16-BIT · 44.1 KHZ FLAC",
                formatShort = "FLAC LIVE",
                yearLabel = "LIVE MIX",
                linerNote = "Global grooves, afro-jazz, dub, and contemporary instrumental music in native FLAC.",
                isLiveStream = true,
                streamChannelId = "3"
            ),
            Track(
                id = "radio_rp_42",
                title = "Radio Paradise · Serenity",
                artist = "Ambient · Soundscapes · FLAC",
                album = "Live Lossless Stream",
                catalogNumber = "FLAC-05",
                sideCode = "R5",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "rpradio://42",
                artworkUri = "https://img.radioparadise.com/channels/42/channel_image_large.jpg",
                codecLabel = "16-BIT · 44.1 KHZ FLAC",
                formatShort = "FLAC LIVE",
                yearLabel = "LIVE MIX",
                linerNote = "Continuous ambient & deep-focus soundscapes streamed in lossless FLAC.",
                isLiveStream = true,
                streamChannelId = "42"
            ),
            Track(
                id = "radio_klasu_pro",
                title = "Rondo Classic · Klasu Pro",
                artist = "Orchestral & Chamber Classical · Hi-Res FLAC",
                album = "Rondo Classic Finland",
                catalogNumber = "FLAC-06",
                sideCode = "R6",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "https://iradio.fi/klasupro.flac",
                codecLabel = "HI-RES FLAC LIVE",
                formatShort = "FLAC LIVE",
                yearLabel = "CLASSICAL",
                linerNote = "Uncompressed high-resolution classical & symphonic recordings streamed live.",
                isLiveStream = true
            ),
            Track(
                id = "radio_klasu",
                title = "Rondo Classic · Klasu",
                artist = "Classical Repertoire · Lossless FLAC",
                album = "Rondo Classic Finland",
                catalogNumber = "FLAC-07",
                sideCode = "R7",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "https://iradio.fi/klasu.flac",
                codecLabel = "FLAC LIVE",
                formatShort = "FLAC LIVE",
                yearLabel = "CLASSICAL",
                linerNote = "Lossless HTTPS FLAC classical concert & chamber broadcast.",
                isLiveStream = true
            ),
            Track(
                id = "radio_zyrardio",
                title = "Żyrardio · Independent Hi-Fi",
                artist = "Jazz · Soul · Electronic · FLAC",
                album = "Community Lossless Broadcast",
                catalogNumber = "FLAC-08",
                sideCode = "R8",
                durationMs = 0L,
                sourceType = SourceType.RADIO,
                mediaUri = "https://radio.hszyr.space/",
                codecLabel = "FLAC LIVE",
                formatShort = "FLAC LIVE",
                yearLabel = "RADIO",
                linerNote = "Direct HTTPS uncompressed FLAC independent music broadcast.",
                isLiveStream = true
            )
        )
    }
}
