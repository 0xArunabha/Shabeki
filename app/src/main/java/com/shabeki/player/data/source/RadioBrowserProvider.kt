package com.shabeki.player.data.source

import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RadioSearchResult(
    val tracks: List<Track> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Community-maintained Internet Radio directory backed by Radio Browser API.
 * Uses polite Shabeki User-Agent, safe mirror fallback, and non-blocking station click registration.
 */
class RadioBrowserProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MusicProvider {

    override val sourceType: SourceType = SourceType.RADIO

    private val searchCache = ConcurrentHashMap<String, RadioSearchResult>()

    @Volatile
    private var preferredMirrorIndex: Int = 0

    override suspend fun loadCatalog(): List<Track> = loadTopStations().tracks

    suspend fun loadTopStations(limit: Int = 24): RadioSearchResult = withContext(Dispatchers.IO) {
        searchCache[TOP_KEY]?.let { return@withContext it }
        val result = queryMirrors("/json/stations/topvote/$limit")
        if (result.errorMessage == null && result.tracks.isNotEmpty()) {
            searchCache[TOP_KEY] = result
        }
        result
    }

    /**
     * Fetches Radio Browser's most-clicked / most-voted stations prioritized by the user's
     * regional/language preferences (India, Bengali, Hindi) and selected radio tags.
     */
    suspend fun loadHotStations(
        prefersIndia: Boolean,
        prefersBengali: Boolean,
        tags: List<String>,
        limit: Int = 16
    ): RadioSearchResult = withContext(Dispatchers.IO) {
        val cleanTags = tags.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.distinct()
        val key = "hot_${prefersIndia}_${prefersBengali}_${cleanTags.joinToString(",")}_$limit"
        searchCache[key]?.let { return@withContext it }

        val paths = buildList {
            if (prefersBengali) {
                add("/json/stations/search?language=bengali&hidebroken=true&order=clickcount&reverse=true&limit=$limit")
            }
            if (prefersIndia) {
                add("/json/stations/search?countrycode=IN&hidebroken=true&order=clickcount&reverse=true&limit=$limit")
            }
            if (cleanTags.isNotEmpty()) {
                val encodedTag = URLEncoder.encode(cleanTags.first(), "UTF-8")
                add("/json/stations/search?tagList=$encodedTag&hidebroken=true&order=clickcount&reverse=true&limit=$limit")
            }
            add("/json/stations/topclick/$limit")
        }

        val combined = LinkedHashMap<String, Track>()
        var lastError: String? = null
        for (path in paths) {
            val res = queryMirrors(path)
            if (res.tracks.isNotEmpty()) {
                res.tracks.forEach { t -> combined.putIfAbsent(t.id, t) }
                if (combined.size >= limit) break
            } else if (res.errorMessage != null) {
                lastError = res.errorMessage
            }
        }
        val outList = combined.values.take(limit)
        val out = if (outList.isNotEmpty()) RadioSearchResult(tracks = outList) else RadioSearchResult(errorMessage = lastError)
        if (out.tracks.isNotEmpty()) {
            searchCache[key] = out
        }
        out
    }

    override suspend fun search(query: String): List<Track> = searchWithResult(query).tracks

    suspend fun searchWithResult(query: String, limit: Int = 25): RadioSearchResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext loadTopStations(limit)
        val cacheKey = clean.lowercase(Locale.ROOT)
        searchCache[cacheKey]?.let { return@withContext it }

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val path = "/json/stations/search?name=$encoded&tagList=$encoded&hidebroken=true&order=votes&reverse=true&limit=$limit"
        val res = queryMirrors(path)
        if (res.errorMessage == null && res.tracks.isNotEmpty()) {
            searchCache[cacheKey] = res
        }
        res
    }

    suspend fun registerStationClick(stationUuid: String) {
        if (stationUuid.isBlank()) return
        executePoliteHttpGet(
            httpClient = httpClient,
            url = "${MIRROR_HOSTS.first()}/json/url/$stationUuid",
            sourceName = "Radio Browser"
        )
    }

    private suspend fun queryMirrors(pathAndQuery: String): RadioSearchResult {
        var lastError: String? = null
        val startIndex = preferredMirrorIndex.coerceIn(0, MIRROR_HOSTS.lastIndex)
        for (offset in MIRROR_HOSTS.indices) {
            val idx = (startIndex + offset) % MIRROR_HOSTS.size
            val host = MIRROR_HOSTS[idx]
            val res = executePoliteHttpGet(
                httpClient = httpClient,
                url = "$host$pathAndQuery",
                sourceName = "Radio Browser",
                callTimeoutSec = 5L
            )
            val body = res.getOrNull()
            if (body != null) {
                val parsed = runCatching { parseStationsJson(JSONArray(body)) }
                if (parsed.isSuccess) {
                    preferredMirrorIndex = idx
                    return RadioSearchResult(tracks = parsed.getOrThrow())
                } else {
                    lastError = "Radio Browser returned unreadable station data"
                }
            } else {
                lastError = res.exceptionOrNull()?.message
            }
        }
        return RadioSearchResult(errorMessage = lastError ?: "Radio Browser unavailable")
    }

    companion object {
        private const val TOP_KEY = "__radio_browser_top__"
        private val MIRROR_HOSTS = listOf(
            "https://de1.api.radio-browser.info",
            "https://fr1.api.radio-browser.info"
        )

        fun parseStationsJson(arr: JSONArray): List<Track> {
            val out = mutableListOf<Track>()
            val seenUrls = HashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has("hls") && obj.optInt("hls", 0) == 1) continue
                if (obj.has("lastcheckok") && obj.optInt("lastcheckok", 1) == 0) continue

                val uuid = obj.optString("stationuuid").trim().ifBlank { "idx_$i" }
                val name = obj.optString("name").trim().takeIf { it.isNotBlank() } ?: continue
                val streamUrl = obj.optString("url_resolved").trim()
                    .ifBlank { obj.optString("url").trim() }
                if (!streamUrl.startsWith("http://", true) && !streamUrl.startsWith("https://", true)) continue
                if (!seenUrls.add(streamUrl)) continue

                val codec = obj.optString("codec").trim().uppercase(Locale.ROOT).ifBlank { "STREAM" }
                val bitrate = obj.optInt("bitrate", 0)
                val country = obj.optString("country").trim()
                val tags = obj.optString("tags").trim()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .take(3)
                    .joinToString(" · ")
                val favicon = obj.optString("favicon").trim()
                    .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }

                val codecLabel = if (bitrate > 0) "$codec · ${bitrate} KBPS" else "$codec LIVE"
                val subline = listOfNotNull(
                    tags.takeIf { it.isNotBlank() },
                    country.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifBlank { "Community Internet Radio" }

                out += Track(
                    id = "rb_$uuid",
                    title = name,
                    artist = subline,
                    album = country.ifBlank { "Radio Browser" },
                    catalogNumber = "RB-${uuid.take(6).uppercase(Locale.ROOT)}",
                    sideCode = codec.take(4),
                    durationMs = 0L,
                    sourceType = SourceType.RADIO,
                    mediaUri = streamUrl,
                    artworkUri = favicon,
                    codecLabel = codecLabel,
                    formatShort = if (codec == "FLAC") "FLAC LIVE" else codec,
                    yearLabel = country.ifBlank { "RADIO" },
                    linerNote = buildString {
                        append("Radio Browser live directory")
                        if (tags.isNotBlank()) append(" · Tags: $tags")
                        if (bitrate > 0) append(" · $bitrate kbps")
                    },
                    isLiveStream = true,
                    streamChannelId = null
                )
            }
            return out
        }
    }
}
