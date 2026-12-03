package com.kissa.player.data.source

import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedYtmStream(
    val url: String,
    val userAgent: String,
    val codecLabel: String,
    val expiresAtMs: Long,
    val isWebmContainer: Boolean = false,
    val resolvedAtMs: Long = System.currentTimeMillis()
)

/**
 * Modular YouTube Music InnerTube provider.
 * Uses `youtubei/v1/search` (`WEB_REMIX` songs filter) for discovery and resolves
 * verified full-length audio streams (probed across start, mid-file >1.5MB, and tail ranges
 * plus unbounded GET so ExoPlayer never hits HTTP 403 cutoffs).
 */
class YouTubeMusicProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MusicProvider {

    override val sourceType: SourceType = SourceType.YTM

    private val streamCache = ConcurrentHashMap<String, ResolvedYtmStream>()
    private val searchCache = ConcurrentHashMap<String, CachedYtmSearch>()

    private data class CachedYtmSearch(
        val tracks: List<Track>,
        val cachedAtMs: Long
    )

    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    override suspend fun loadCatalog(): List<Track> = emptyList()

    private val searchHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .callTimeout(SEARCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val cacheKey = trimmed.lowercase(java.util.Locale.ROOT)
        val nowMs = System.currentTimeMillis()
        searchCache[cacheKey]?.let { cached ->
            if (nowMs - cached.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                return@withContext cached.tracks
            }
            searchCache.remove(cacheKey)
        }

        val tracks = runCatching {
            val payload = JSONObject().apply {
                put("context", webRemixContext())
                put("query", trimmed)
                put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D") // Songs filter
            }

            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .header("User-Agent", WEB_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            searchHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string() ?: return@withContext emptyList()
                parseSearchTracks(JSONObject(body))
            }
        }.getOrDefault(emptyList())

        if (tracks.isNotEmpty()) {
            if (searchCache.size >= MAX_SEARCH_CACHE_ENTRIES) {
                val oldestKey = searchCache.entries.minByOrNull { it.value.cachedAtMs }?.key
                if (oldestKey != null) searchCache.remove(oldestKey)
            }
            searchCache[cacheKey] = CachedYtmSearch(tracks = tracks, cachedAtMs = nowMs)
        }
        tracks
    }

    fun resolvedCodecFor(videoId: String): String? = streamCache[videoId]?.codecLabel

    fun invalidateCachedStream(videoId: String) {
        streamCache.remove(videoId)
    }

    override suspend fun resolveStreamUri(track: Track): String? = resolveStream(track)?.url

    suspend fun resolveStream(
        track: Track,
        forceRefresh: Boolean = false
    ): ResolvedYtmStream? = withContext(Dispatchers.IO) {
        val videoId = track.ytmVideoId ?: return@withContext null
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && now < cached.expiresAtMs) {
                val isFresh = now - cached.resolvedAtMs < FRESH_CACHE_WINDOW_MS
                if (isFresh || probeFullStream(cached.url, cached.userAgent) == ProbeOutcome.OK) {
                    return@withContext cached
                }
            }
        } else {
            streamCache.remove(videoId)
        }

        val visitorData = ensureVisitorData(forceRefresh = false)
        resolveWithProfiles(videoId, visitorData, now)?.let {
            streamCache[videoId] = it
            return@withContext it
        }

        // Retry once with a fresh watch-page visitorData token in case the old session expired
        val freshVisitor = ensureVisitorData(forceRefresh = true)
        if (!freshVisitor.isNullOrBlank() && freshVisitor != visitorData) {
            resolveWithProfiles(videoId, freshVisitor, now)?.let {
                streamCache[videoId] = it
                return@withContext it
            }
        }
        null
    }

    private fun resolveWithProfiles(
        videoId: String,
        visitorData: String?,
        nowMs: Long
    ): ResolvedYtmStream? {
        val profiles = listOf(
            // Primary unauthenticated YTM audio profile (full-length adaptive OPUS/AAC when paired with watch visitorData)
            ClientProfile(
                name = "VISIONOS",
                version = "0.1",
                clientId = "101",
                endpoint = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://music.youtube.com",
                userAgent = VISIONOS_0_1_USER_AGENT,
                extraClientFields = mapOf(
                    "osName" to "VISION_OS",
                    "osVersion" to "1.3",
                    "deviceMake" to "Apple",
                    "deviceModel" to "RealityDevice14,1",
                    "platform" to "MOBILE"
                )
            ),
            ClientProfile(
                name = "VISIONOS",
                version = "1.02",
                clientId = "101",
                endpoint = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://music.youtube.com",
                userAgent = VISIONOS_1_02_USER_AGENT,
                extraClientFields = mapOf(
                    "osName" to "visionOS",
                    "osVersion" to "26.5.23O471",
                    "deviceMake" to "Apple",
                    "deviceModel" to "RealityDevice17,1"
                )
            ),
            // Tokenless progressive fallback (handles explicit/restricted releases cleanly via itag 18)
            ClientProfile(
                name = "IOS_PRODUCER",
                version = "0.10",
                clientId = "92",
                endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://www.youtube.com",
                userAgent = IOS_PRODUCER_USER_AGENT,
                extraClientFields = mapOf(
                    "osName" to "iPhone",
                    "osVersion" to "18.6.2.22G100",
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2"
                )
            ),
            ClientProfile(
                name = "ANDROID",
                version = "21.26.364",
                clientId = "3",
                endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://www.youtube.com",
                userAgent = ANDROID_YT_USER_AGENT,
                extraClientFields = mapOf(
                    "osName" to "Android",
                    "osVersion" to "11",
                    "androidSdkVersion" to 30
                )
            ),
            ClientProfile(
                name = "IOS",
                version = "21.26.4",
                clientId = "5",
                endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://www.youtube.com",
                userAgent = IOS_USER_AGENT,
                extraClientFields = mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2",
                    "osName" to "iPhone",
                    "osVersion" to "18.3.2.22D82"
                )
            ),
            ClientProfile(
                name = "ANDROID_VR",
                version = "1.65.10",
                clientId = "28",
                endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://www.youtube.com",
                userAgent = ANDROID_VR_USER_AGENT,
                extraClientFields = mapOf(
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "androidSdkVersion" to 32
                )
            )
        )

        for (profile in profiles) {
            val resolved = fetchAndVerifyStream(videoId, profile, visitorData, nowMs)
            if (resolved != null) return resolved
        }
        return null
    }

    private fun ensureVisitorData(forceRefresh: Boolean): String? {
        val now = System.currentTimeMillis()
        val existing = cachedVisitorData
        if (!forceRefresh && !existing.isNullOrBlank() && now - visitorFetchedAtMs < 30 * 60 * 1000L) {
            return existing
        }

        // Watch/home page HTML carries a full watch-config VISITOR_DATA token accepted by YTM clients
        val fromHtml = runCatching {
            val req = Request.Builder()
                .url("https://music.youtube.com/")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val html = resp.body?.string().orEmpty()
                VISITOR_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
            }
        }.getOrNull()

        val resolved = fromHtml ?: runCatching {
            val payload = JSONObject().apply {
                put("context", webRemixContext())
            }
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .header("User-Agent", WEB_USER_AGENT)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(resp.body?.string() ?: return@runCatching null)
                json.optJSONObject("responseContext")?.optString("visitorData")?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()

        if (!resolved.isNullOrBlank()) {
            cachedVisitorData = resolved
            visitorFetchedAtMs = now
        }
        return resolved ?: existing
    }

    private data class ClientProfile(
        val name: String,
        val version: String,
        val clientId: String,
        val endpoint: String,
        val origin: String,
        val userAgent: String,
        val extraClientFields: Map<String, Any> = emptyMap()
    )

    private fun fetchAndVerifyStream(
        videoId: String,
        profile: ClientProfile,
        visitorData: String?,
        nowMs: Long
    ): ResolvedYtmStream? = runCatching {
        val clientObj = JSONObject().apply {
            put("clientName", profile.name)
            put("clientVersion", profile.version)
            put("hl", "en")
            put("gl", "US")
            if (!visitorData.isNullOrBlank()) {
                put("visitorData", visitorData)
            }
            profile.extraClientFields.forEach { (k, v) -> put(k, v) }
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("context", JSONObject().apply { put("client", clientObj) })
        }

        val reqBuilder = Request.Builder()
            .url(profile.endpoint)
            .header("User-Agent", profile.userAgent)
            .header("Origin", profile.origin)
            .header("Referer", "${profile.origin}/")
            .header("X-YouTube-Client-Name", profile.clientId)
            .header("X-YouTube-Client-Version", profile.version)
        if (!visitorData.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitorData)
        }
        val req = reqBuilder
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val root = JSONObject(resp.body?.string() ?: return@runCatching null)
            val streamingData = root.optJSONObject("streamingData") ?: return@runCatching null

            val candidates = mutableListOf<StreamCandidate>()
            val adaptive = streamingData.optJSONArray("adaptiveFormats")
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val fmt = adaptive.optJSONObject(i) ?: continue
                    val mime = fmt.optString("mimeType")
                    if (!mime.startsWith("audio/")) continue
                    val url = fmt.optString("url")
                    if (url.isBlank()) continue
                    val bitrate = fmt.optInt("bitrate", 0)
                    val kbps = (bitrate / 1000).coerceAtLeast(48)
                    val isWebm = mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true)
                    val codec = if (mime.contains("opus")) "OPUS $kbps" else "AAC $kbps"
                    candidates += StreamCandidate(
                        priority = bitrate + 1_000_000,
                        url = url,
                        codecLabel = codec,
                        isWebm = isWebm
                    )
                }
            }

            val progressive = streamingData.optJSONArray("formats")
            if (progressive != null) {
                for (i in 0 until progressive.length()) {
                    val fmt = progressive.optJSONObject(i) ?: continue
                    val mime = fmt.optString("mimeType")
                    if (!mime.contains("mp4a") && !mime.contains("audio") && !mime.contains("opus")) continue
                    val url = fmt.optString("url")
                    if (url.isBlank()) continue
                    val itag = fmt.optInt("itag", 18)
                    val codec = if (mime.contains("mp4a")) "AAC · MP4" else "YTM · $itag"
                    candidates += StreamCandidate(
                        priority = 500_000 + itag,
                        url = url,
                        codecLabel = codec,
                        isWebm = false
                    )
                }
            }

            for (candidate in candidates.sortedByDescending { it.priority }) {
                when (probeFullStream(candidate.url, profile.userAgent)) {
                    ProbeOutcome.OK -> {
                        return@runCatching ResolvedYtmStream(
                            url = candidate.url,
                            userAgent = profile.userAgent,
                            codecLabel = candidate.codecLabel,
                            expiresAtMs = nowMs + 45 * 60 * 1000L,
                            isWebmContainer = candidate.isWebm,
                            resolvedAtMs = nowMs
                        )
                    }
                    ProbeOutcome.FORBIDDEN -> break
                    ProbeOutcome.FAILED -> Unit
                }
            }
            null
        }
    }.getOrNull()

    private enum class ProbeOutcome { OK, FORBIDDEN, FAILED }

    private data class StreamCandidate(
        val priority: Int,
        val url: String,
        val codecLabel: String,
        val isWebm: Boolean
    )

    /**
     * Verifies BOTH ExoPlayer's initial unbounded GET AND range requests past 1.5 MB + tail,
     * rejecting any URL throttled or cut off at ~1 MiB before returning to ExoPlayer.
     */
    private fun probeFullStream(url: String, userAgent: String): ProbeOutcome = runCatching {
        val fullReq = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        val (statusCode, headerLength) = httpClient.newCall(fullReq).execute().use { resp ->
            val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
            resp.code to len
        }
        if (statusCode == 401 || statusCode == 403) return@runCatching ProbeOutcome.FORBIDDEN
        if (statusCode !in 200..299) return@runCatching ProbeOutcome.FAILED

        val contentLength = if (headerLength > 0L) {
            headerLength
        } else {
            CLEN_REGEX.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        }
        if (contentLength in 1L..1_400_000L) return@runCatching ProbeOutcome.OK

        val midReq = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=1500000-1501023")
            .build()
        val midOk = httpClient.newCall(midReq).execute().use { resp ->
            resp.code == 206 || resp.code == 200
        }
        if (!midOk) return@runCatching ProbeOutcome.FAILED

        // Also check near end of stream when file exceeds 3 MB
        if (contentLength > 3_000_000L) {
            val tailStart = (contentLength - 2048L).coerceAtLeast(0L)
            val tailEnd = contentLength - 1L
            val tailReq = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=$tailStart-$tailEnd")
                .build()
            val tailOk = httpClient.newCall(tailReq).execute().use { resp ->
                resp.code == 206 || resp.code == 200
            }
            if (!tailOk) return@runCatching ProbeOutcome.FAILED
        }
        ProbeOutcome.OK
    }.getOrDefault(ProbeOutcome.FAILED)

    private fun parseSearchTracks(root: JSONObject): List<Track> {
        val items = mutableListOf<JSONObject>()
        collectMusicResponsiveItems(root, items)
        val result = mutableListOf<Track>()

        items.forEachIndexed { idx, item ->
            val videoId = item.optJSONObject("playlistItemData")?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
                ?: item.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    ?.takeIf { it.isNotBlank() }
                ?: return@forEachIndexed

            val flexCols = item.optJSONArray("flexColumns") ?: return@forEachIndexed
            val title = extractRunsText(flexCols.optJSONObject(0)) ?: return@forEachIndexed
            val subtitleRaw = extractRunsText(flexCols.optJSONObject(1)) ?: "YouTube Music"
            val parts = subtitleRaw.split(" • ").map { it.trim() }.filter { it.isNotEmpty() }

            val artist = parts.firstOrNull { !it.equals("Song", true) && !it.contains(":") } ?: "Unknown Artist"
            val durationStr = parts.lastOrNull { it.contains(":") }
            val durationMs = parseDurationMs(durationStr) ?: 210_000L
            val album = parts.firstOrNull {
                it != artist && it != durationStr && !it.equals("Song", true) && !it.endsWith("plays")
            } ?: artist

            val thumbs = item.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            val artUrl = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")
                ?.let { raw ->
                    raw.replace(Regex("""=w\d+-h\d+"""), "=w360-h360")
                }

            result += Track(
                id = "ytm_$videoId",
                title = title,
                artist = artist,
                album = album,
                catalogNumber = "YTM-${(idx + 1).toString().padStart(2, '0')}",
                sideCode = "Y${idx + 1}",
                durationMs = durationMs,
                sourceType = SourceType.YTM,
                mediaUri = "ytm://$videoId",
                artworkUri = artUrl,
                codecLabel = "YTM AUDIO",
                formatShort = "YTM",
                yearLabel = album,
                linerNote = "Streamed via YouTube Music InnerTube ($subtitleRaw).",
                ytmVideoId = videoId
            )
        }
        return result.distinctBy { it.id }.take(25)
    }

    private fun collectMusicResponsiveItems(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (node.has("musicResponsiveListItemRenderer")) {
                    node.optJSONObject("musicResponsiveListItemRenderer")?.let(out::add)
                } else {
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        collectMusicResponsiveItems(node.opt(keys.next()), out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectMusicResponsiveItems(node.opt(i), out)
                }
            }
        }
    }

    private fun extractRunsText(flexCol: JSONObject?): String? {
        val runs = flexCol
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text") ?: "")
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun parseDurationMs(raw: String?): Long? {
        val clean = raw?.trim() ?: return null
        val segments = clean.split(":").mapNotNull { it.toLongOrNull() }
        return when (segments.size) {
            2 -> (segments[0] * 60 + segments[1]) * 1000L
            3 -> (segments[0] * 3600 + segments[1] * 60 + segments[2]) * 1000L
            else -> null
        }
    }

    private fun webRemixContext() = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20260707.12.00")
            put("hl", "en")
            put("gl", "US")
        })
    }

    companion object {
        private const val FRESH_CACHE_WINDOW_MS = 5 * 60 * 1000L
        private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L
        private const val MAX_SEARCH_CACHE_ENTRIES = 64
        private const val SEARCH_TIMEOUT_SECONDS = 6L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val VISITOR_DATA_REGEX = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""")
        private val CLEN_REGEX = Regex("""[?&]clen=(\d+)""")
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private const val VISIONOS_0_1_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"
        private const val VISIONOS_1_02_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        private const val IOS_PRODUCER_USER_AGENT =
            "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)"
        private const val ANDROID_YT_USER_AGENT =
            "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip"
        private const val IOS_USER_AGENT =
            "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    }
}
