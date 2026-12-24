package com.shabeki.player.data.source

import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

data class YtmRadioPage(
    val seedVideoId: String,
    val tracks: List<Track>,
    val continuationToken: String? = null,
    val relatedBrowseId: String? = null
)

data class YtmGenreButton(
    val label: String,
    val browseId: String,
    val params: String? = null
)

data class YtmHomeShelf(
    val title: String,
    val tracks: List<Track>
)

data class YtmArtistRelease(
    val browseId: String,
    val title: String,
    val artist: String,
    val yearLabel: String,
    val artworkUri: String?,
    val isSingle: Boolean = false
)

data class YtmRelatedArtist(
    val browseId: String,
    val name: String,
    val subscriberText: String = "",
    val artworkUri: String? = null
)

data class YtmArtistPage(
    val artistName: String? = null,
    val artistBrowseId: String? = null,
    val artworkUri: String? = null,
    val description: String? = null,
    val subscriberText: String? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<YtmArtistRelease> = emptyList(),
    val singles: List<YtmArtistRelease> = emptyList(),
    val relatedArtists: List<YtmRelatedArtist> = emptyList(),
    val recentReleases: List<Track> = emptyList()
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
    private val relatedCache = ConcurrentHashMap<String, CachedYtmSearch>()
    private val genresCache = ConcurrentHashMap<String, Pair<List<YtmGenreButton>, Long>>()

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

    /**
     * Loads a YouTube Music song radio queue via `/youtubei/v1/next` (`RDAMVM<videoId>`),
     * or fetches the next page when [continuation] is supplied. Also extracts any `Related`
     * browseId exposed on the Up Next tabs.
     */
    suspend fun loadRadioQueue(
        seedVideoId: String,
        continuation: String? = null,
        limit: Int = 25
    ): YtmRadioPage = withContext(Dispatchers.IO) {
        val cleanId = seedVideoId.trim()
        if (cleanId.isEmpty() && continuation.isNullOrBlank()) {
            return@withContext YtmRadioPage(seedVideoId = cleanId, tracks = emptyList())
        }
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else {
                val playlistId = if (cleanId.startsWith("RD") || cleanId.startsWith("VL")) cleanId else "RDAMVM$cleanId"
                if (!cleanId.startsWith("RD") && !cleanId.startsWith("VL")) {
                    put("videoId", cleanId)
                }
                put("playlistId", playlistId)
                put("isAudioOnly", true)
                put("enablePersistentPlaylistPanel", true)
            }
        }
        val root = postWebRemix("next", payload)
            ?: return@withContext YtmRadioPage(seedVideoId = cleanId, tracks = emptyList())
        parseNextRadioResponse(root, cleanId, limit)
    }

    /**
     * Loads tracks from a YouTube Music `/youtubei/v1/browse` endpoint (e.g. Related tab,
     * `"FEmusic_charts"`, `"FEmusic_home"`, or a mood/genre playlist). When a browse page only
     * contains playlist links (`VL...`), automatically follows the first playlist once.
     */
    suspend fun loadBrowseTracks(
        browseId: String,
        params: String? = null,
        limit: Int = 20
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanBrowseId = browseId.trim()
        if (cleanBrowseId.isEmpty()) return@withContext emptyList()
        val cacheKey = "browse_${cleanBrowseId}_${params.orEmpty()}"
        val nowMs = System.currentTimeMillis()
        relatedCache[cacheKey]?.let { cached ->
            if (nowMs - cached.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                return@withContext cached.tracks.take(limit)
            }
        }
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            put("browseId", cleanBrowseId)
            if (!params.isNullOrBlank()) put("params", params)
        }
        val root = postWebRemix("browse", payload) ?: return@withContext emptyList()
        var tracks = parseBrowseTracks(root, limit)
        if (tracks.isEmpty()) {
            val nestedPlaylistBrowseId = extractFirstPlaylistBrowseId(root)
            if (!nestedPlaylistBrowseId.isNullOrBlank() && nestedPlaylistBrowseId != cleanBrowseId) {
                val subPayload = JSONObject().apply {
                    put("context", webRemixContext())
                    put("browseId", nestedPlaylistBrowseId)
                }
                postWebRemix("browse", subPayload)?.let { subRoot ->
                    tracks = parseBrowseTracks(subRoot, limit)
                }
            }
        }
        if (tracks.isNotEmpty()) {
            relatedCache[cacheKey] = CachedYtmSearch(tracks, nowMs)
        }
        tracks
    }

    /**
     * Loads a public YouTube or YouTube Music playlist (or album) with title and continuation
     * paging up to [maxTracks].
     */
    suspend fun loadPlaylistWithTitle(
        browseIdOrListId: String,
        maxTracks: Int = 250
    ): Pair<String, List<Track>> = withContext(Dispatchers.IO) {
        val raw = browseIdOrListId.trim()
        if (raw.isEmpty()) return@withContext "" to emptyList()
        val browseId = when {
            raw.startsWith("VL") || raw.startsWith("MPRE") || raw.startsWith("FEmusic") -> raw
            raw.startsWith("OLAK5") || raw.startsWith("PL") || raw.startsWith("RD") || raw.startsWith("LL") -> "VL$raw"
            else -> "VL$raw"
        }
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            put("browseId", browseId)
        }
        val firstRoot = postWebRemix("browse", payload) ?: return@withContext "" to emptyList()
        var title = extractHeaderTitle(firstRoot)
        val collected = LinkedHashMap<String, Track>()
        parseBrowseTracks(firstRoot, maxTracks).forEach { collected[it.id] = it }

        if (collected.isEmpty()) {
            val nested = extractFirstPlaylistBrowseId(firstRoot)
            if (!nested.isNullOrBlank() && nested != browseId) {
                val subPayload = JSONObject().apply {
                    put("context", webRemixContext())
                    put("browseId", nested)
                }
                postWebRemix("browse", subPayload)?.let { subRoot ->
                    if (title.isBlank()) title = extractHeaderTitle(subRoot)
                    parseBrowseTracks(subRoot, maxTracks).forEach { collected[it.id] = it }
                }
            }
        }

        var contToken = extractContinuationToken(firstRoot)
        var pages = 0
        while (!contToken.isNullOrBlank() && collected.size < maxTracks && pages < 5) {
            pages++
            val contPayload = JSONObject().apply {
                put("context", webRemixContext())
                put("continuation", contToken)
            }
            val nextRoot = postWebRemix("browse", contPayload) ?: break
            val nextTracks = parseBrowseTracks(nextRoot, maxTracks - collected.size)
            if (nextTracks.isEmpty()) break
            nextTracks.forEach { collected[it.id] = it }
            val nextToken = extractContinuationToken(nextRoot)
            if (nextToken == contToken) break
            contToken = nextToken
        }

        title to collected.values.toList()
    }

    private fun extractHeaderTitle(root: JSONObject): String {
        for (key in listOf("musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer", "musicEditablePlaylistDetailHeaderRenderer")) {
            val headers = mutableListOf<JSONObject>()
            collectNodesByKey(root, key, headers)
            headers.forEach { h ->
                val txt = joinRuns(h.optJSONObject("title")?.optJSONArray("runs"))
                    ?: joinRuns(h.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")?.optJSONObject("title")?.optJSONArray("runs"))
                if (!txt.isNullOrBlank()) return txt.trim()
            }
        }
        return ""
    }

    /**
     * Fetches related tracks for a seed song: first via `/youtubei/v1/next`'s Related
     * `browseId` (and radio tracks as fallback), cached by videoId.
     */
    suspend fun loadRelatedForVideo(
        videoId: String,
        cachedRelatedBrowseId: String? = null,
        limit: Int = 20
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return@withContext emptyList()
        val cacheKey = "related_vid_$cleanId"
        val nowMs = System.currentTimeMillis()
        relatedCache[cacheKey]?.let { cached ->
            if (nowMs - cached.cachedAtMs <= SEARCH_CACHE_TTL_MS) {
                return@withContext cached.tracks.take(limit)
            }
        }

        val radioPage = if (cachedRelatedBrowseId.isNullOrBlank()) {
            loadRadioQueue(cleanId, limit = limit)
        } else {
            null
        }
        val browseId = cachedRelatedBrowseId ?: radioPage?.relatedBrowseId
        val fromRelated = if (!browseId.isNullOrBlank()) {
            loadBrowseTracks(browseId, limit = limit)
        } else {
            emptyList()
        }
        val combined = (fromRelated + radioPage?.tracks.orEmpty())
            .filter { it.ytmVideoId != cleanId }
            .distinctBy { it.id }
            .take(limit)
        if (combined.isNotEmpty()) {
            relatedCache[cacheKey] = CachedYtmSearch(combined, nowMs)
        }
        combined
    }

    /**
     * Fetches an artist's tracks (and recent current-year releases when available) via
     * `/youtubei/v1/browse` or artist search fallback.
     */
    suspend fun loadArtistCatalog(
        artistBrowseId: String?,
        artistName: String,
        targetYear: String,
        limit: Int = 15
    ): Pair<List<Track>, List<Track>> {
        val page = loadArtistPage(
            artistBrowseId = artistBrowseId,
            artistName = artistName,
            targetYear = targetYear,
            limit = limit
        )
        return page.topSongs to loadRecentReleaseTracks(page, targetYear)
    }

    /**
     * Loads songs from the releases [page] lists for [targetYear]. Song search cannot do this:
     * its rows carry no year, and "<artist> <year>" mostly returns older songs.
     */
    suspend fun loadRecentReleaseTracks(
        page: YtmArtistPage,
        targetYear: String
    ): List<Track> = coroutineScope {
        val releases = pickReleasesFromYear(page, targetYear)
        if (releases.isEmpty()) return@coroutineScope page.recentReleases
        releases
            .map { release ->
                async {
                    loadBrowseTracks(release.browseId, limit = ALBUM_TRACK_LIMIT)
                        .take(RECENT_TRACKS_PER_RELEASE)
                }
            }
            .awaitAll()
            .flatten()
            .distinctBy { it.id }
    }

    /** Songs credited to [artistName], leaving out other artists that the search mixes in. */
    private suspend fun searchArtistSongs(artistName: String): List<Track> =
        search("$artistName official audio")
            .filter { CatalogPageAggregator.matchesArtistName(it.artist, artistName) }

    private fun searchArtists(artistName: String): List<YtmRelatedArtist> {
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            put("query", artistName)
            put("params", "EgWKAQIgAWoKEAMQBBAJEAoQBQ%3D%3D") // Artists filter
        }
        return postWebRemix("search", payload)?.let(::parseArtistSearchResults).orEmpty()
    }

    /**
     * Fetches a structured artist page from `/youtubei/v1/browse` including portrait artwork,
     * bio/description, subscriber/listener line, top songs, albums, and singles/EPs.
     */
    suspend fun loadArtistPage(
        artistBrowseId: String?,
        artistName: String,
        targetYear: String,
        limit: Int = 20
    ): YtmArtistPage = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        var resolvedBrowseId = artistBrowseId?.trim()?.takeIf { it.isNotEmpty() }
        var fallbackTracks: List<Track> = emptyList()

        if (resolvedBrowseId == null && cleanName.isNotEmpty()) {
            coroutineScope {
                val songs = async { searchArtistSongs(cleanName) }
                val artists = async { searchArtists(cleanName) }
                fallbackTracks = songs.await().take(limit)
                resolvedBrowseId = pickArtistBrowseId(cleanName, songs.await(), artists.await())
            }
        }

        val browseRoot = if (!resolvedBrowseId.isNullOrBlank()) {
            val payload = JSONObject().apply {
                put("context", webRemixContext())
                put("browseId", resolvedBrowseId)
            }
            postWebRemix("browse", payload)
        } else {
            null
        }

        val parsedPage = if (browseRoot != null) {
            parseArtistPage(
                root = browseRoot,
                artistNameFallback = cleanName,
                artistBrowseId = resolvedBrowseId,
                limit = limit
            )
        } else {
            YtmArtistPage(artistName = cleanName.takeIf { it.isNotEmpty() }, artistBrowseId = resolvedBrowseId)
        }

        if (parsedPage.topSongs.isEmpty() && fallbackTracks.isEmpty() && cleanName.isNotEmpty()) {
            fallbackTracks = searchArtistSongs(cleanName).take(limit)
        }

        val topSongs = (parsedPage.topSongs + clearStandInAlbums(fallbackTracks, parsedPage.albums))
            .distinctBy { it.id }
            .take(limit)
        val recentYear = topSongs.filter { t ->
            t.yearLabel.contains(targetYear) ||
                t.linerNote.contains(targetYear) ||
                t.album.contains(targetYear)
        }

        parsedPage.copy(
            artistBrowseId = parsedPage.artistBrowseId ?: resolvedBrowseId,
            topSongs = topSongs,
            recentReleases = recentYear
        )
    }

    /**
     * Fetches mood & genre buttons from `"FEmusic_moods_and_genres"`.
     */
    suspend fun loadMusicGenres(): List<YtmGenreButton> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        genresCache["all"]?.let { (items, ts) ->
            if (nowMs - ts <= SEARCH_CACHE_TTL_MS * 6) return@withContext items
        }
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            put("browseId", "FEmusic_moods_and_genres")
        }
        val root = postWebRemix("browse", payload) ?: return@withContext emptyList()
        val parsed = parseGenreButtons(root)
        if (parsed.isNotEmpty()) {
            genresCache["all"] = parsed to nowMs
        }
        parsed
    }

    /**
     * Fetches Home shelves from `"FEmusic_home"` (e.g. Trending / Community picks), returning
     * titled shelves with playable Track items.
     */
    suspend fun loadHomeShelves(limitPerShelf: Int = 12): List<YtmHomeShelf> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("context", webRemixContext())
            put("browseId", "FEmusic_home")
        }
        val root = postWebRemix("browse", payload) ?: return@withContext emptyList()
        parseHomeShelves(root, limitPerShelf)
    }

    private fun postWebRemix(endpoint: String, payload: JSONObject): JSONObject? = runCatching {
        val visitor = cachedVisitorData ?: ensureVisitorData(forceRefresh = false)
        val builder = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
        if (!visitor.isNullOrBlank()) {
            builder.header("X-Goog-Visitor-Id", visitor)
            payload.optJSONObject("context")?.optJSONObject("client")?.put("visitorData", visitor)
        }
        val req = builder.post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
        searchHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            JSONObject(body)
        }
    }.getOrNull()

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

    /**
     * Fetches synced TimedText captions (`fmt=json3` or XML) for a YouTube Music video ID when
     * lyrics providers have no synced match, preferring non-ASR (manual) captions first.
     */
    suspend fun fetchCaptionsForVideo(videoId: String): Pair<String, Boolean>? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return@withContext null

        val visitorData = ensureVisitorData(forceRefresh = false)
        val profiles = listOf(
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
                name = "WEB_REMIX",
                version = "1.20260707.12.00",
                clientId = "67",
                endpoint = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
                origin = "https://music.youtube.com",
                userAgent = WEB_USER_AGENT
            )
        )

        for (profile in profiles) {
            val payload = JSONObject().apply {
                put("videoId", cleanId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", profile.name)
                        put("clientVersion", profile.version)
                        put("hl", "en")
                        put("gl", "US")
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                        profile.extraClientFields.forEach { (k, v) -> put(k, v) }
                    })
                })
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
            val root = runCatching {
                httpClient.newCall(
                    reqBuilder.post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) null else JSONObject(resp.body?.string() ?: return@use null)
                }
            }.getOrNull() ?: continue

            val captionTracks = root.optJSONObject("captions")
                ?.optJSONObject("playerCaptionsTracklistRenderer")
                ?.optJSONArray("captionTracks") ?: continue
            val chosenBaseUrl = pickBestCaptionBaseUrl(captionTracks) ?: continue

            val sep = if (chosenBaseUrl.contains('?')) "&" else "?"
            val json3Body = runCatching {
                httpClient.newCall(
                    Request.Builder().url("${chosenBaseUrl}${sep}fmt=json3")
                        .header("User-Agent", WEB_USER_AGENT)
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull()
            if (json3Body != null && json3Body.trimStart().startsWith("{")) {
                return@withContext json3Body to true
            }

            val xmlBody = runCatching {
                httpClient.newCall(
                    Request.Builder().url(chosenBaseUrl)
                        .header("User-Agent", WEB_USER_AGENT)
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull()
            if (xmlBody != null) {
                return@withContext xmlBody to false
            }
        }
        null
    }

    private fun pickBestCaptionBaseUrl(tracks: JSONArray): String? {
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until tracks.length()) {
            val obj = tracks.optJSONObject(i) ?: continue
            val url = obj.optString("baseUrl").takeIf { it.isNotBlank() } ?: continue
            val kind = obj.optString("kind")
            val lang = obj.optString("languageCode").lowercase()
            var score = 0
            if (kind != "asr") score += 50
            if (lang.startsWith("en")) score += 10
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun parseSearchTracks(root: JSONObject): List<Track> =
        parseResponsiveItems(root, limit = 25)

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

        /** Browse results are cached at the size first asked for, so every album load uses this. */
        const val ALBUM_TRACK_LIMIT = 50
        private const val RECENT_RELEASES_PER_ARTIST = 2
        private const val RECENT_TRACKS_PER_RELEASE = 5
        private val ALBUM_HEADER_TYPES = setOf("album", "single", "ep")
        private val RELEASE_YEAR_REGEX = Regex("""^(19|20)\d{2}$""")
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

        fun parseNextRadioResponse(
            root: JSONObject,
            seedVideoId: String,
            limit: Int = 25
        ): YtmRadioPage {
            val panelRenderers = mutableListOf<JSONObject>()
            collectNodesByKey(root, "playlistPanelVideoRenderer", panelRenderers)
            val tracks = panelRenderers.mapIndexedNotNull { idx, item ->
                val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                val title = joinRuns(item.optJSONObject("title")?.optJSONArray("runs"))
                    ?: return@mapIndexedNotNull null
                val bylineRuns = item.optJSONObject("longBylineText")?.optJSONArray("runs")
                    ?: item.optJSONObject("shortBylineText")?.optJSONArray("runs")
                val bylineText = joinRuns(bylineRuns) ?: "YouTube Music"
                val bylineParts = bylineText.split(" • ").map { it.trim() }.filter { it.isNotEmpty() }
                val artistRun = firstBrowseRun(bylineRuns) { bId -> !bId.startsWith("MPRE") }
                val albumRun = firstBrowseRun(bylineRuns) { bId -> bId.startsWith("MPRE") }
                val artist = artistRun?.first ?: bylineParts.firstOrNull { !it.contains(":") } ?: "Unknown Artist"
                val artistBrowseId = artistRun?.second
                val album = albumRun?.first
                    ?: bylineParts.firstOrNull { it != artist && !it.matches(Regex("""^\d{4}$""")) && !it.contains(":") }
                    ?: artist
                val year = bylineParts.firstOrNull { it.matches(Regex("""^(19|20)\d{2}$""")) } ?: album
                val durStr = joinRuns(item.optJSONObject("lengthText")?.optJSONArray("runs"))
                val durationMs = parseDurationMs(durStr) ?: 210_000L
                val artUrl = extractLargestThumb(item.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                Track(
                    id = "ytm_$videoId",
                    title = title,
                    artist = artist,
                    album = album,
                    catalogNumber = "RAD-${(idx + 1).toString().padStart(2, '0')}",
                    sideCode = "R${idx + 1}",
                    durationMs = durationMs,
                    sourceType = SourceType.YTM,
                    mediaUri = "ytm://$videoId",
                    artworkUri = artUrl,
                    codecLabel = "YTM AUDIO",
                    formatShort = "YTM",
                    yearLabel = year,
                    linerNote = "YouTube Music Radio ($bylineText).",
                    ytmVideoId = videoId,
                    artistBrowseId = artistBrowseId
                )
            }.distinctBy { it.id }.take(limit)

            val continuationToken = extractContinuationToken(root)
            val relatedBrowseId = extractRelatedTabBrowseId(root)
            return YtmRadioPage(
                seedVideoId = seedVideoId,
                tracks = tracks,
                continuationToken = continuationToken,
                relatedBrowseId = relatedBrowseId
            )
        }

        fun parseBrowseTracks(root: JSONObject, limit: Int = 20): List<Track> {
            val responsive = parseResponsiveItems(root, limit = limit, albumHeader = parseAlbumPageHeader(root))
            val twoRow = parseTwoRowTrackItems(root, limit = limit)
            return (responsive + twoRow).distinctBy { it.id }.take(limit)
        }

        fun parseGenreButtons(root: JSONObject): List<YtmGenreButton> {
            val buttons = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicNavigationButtonRenderer", buttons)
            return buttons.mapNotNull { btn ->
                val label = joinRuns(btn.optJSONObject("buttonText")?.optJSONArray("runs"))
                    ?: return@mapNotNull null
                val ep = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
                    ?: return@mapNotNull null
                val browseId = ep.optString("browseId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val params = ep.optString("params").takeIf { it.isNotBlank() }
                YtmGenreButton(label = label, browseId = browseId, params = params)
            }.distinctBy { "${it.browseId}|${it.params.orEmpty()}" }
        }

        fun parseHomeShelves(root: JSONObject, limitPerShelf: Int = 12): List<YtmHomeShelf> {
            val shelves = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicCarouselShelfRenderer", shelves)
            collectNodesByKey(root, "musicShelfRenderer", shelves)
            val out = mutableListOf<YtmHomeShelf>()
            val seenTitles = HashSet<String>()
            shelves.forEach { shelf ->
                val title = joinRuns(
                    shelf.optJSONObject("header")
                        ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                        ?.optJSONObject("title")
                        ?.optJSONArray("runs")
                        ?: shelf.optJSONObject("title")?.optJSONArray("runs")
                ) ?: return@forEach
                if (!seenTitles.add(title.lowercase())) return@forEach
                val tracks = parseBrowseTracks(shelf, limit = limitPerShelf)
                if (tracks.isNotEmpty()) {
                    out += YtmHomeShelf(title = title, tracks = tracks)
                }
            }
            return out
        }

        /**
         * Picks the artist page for [artistName], accepting only an artist with that name. Songs
         * decide first, by how many of them agree, because same-named artists are common. When
         * nobody has the full name, each credited artist ("A & B") is tried in order.
         */
        internal fun pickArtistBrowseId(
            artistName: String,
            songs: List<Track>,
            artists: List<YtmRelatedArtist>
        ): String? {
            val fullName = CatalogPageAggregator.normalizeCatalogText(artistName)
            val names = (listOf(fullName) + CatalogPageAggregator.splitArtistTokens(artistName))
                .filter { it.isNotBlank() }
                .distinct()
            return names.firstNotNullOfOrNull { name ->
                songs
                    .filter { CatalogPageAggregator.normalizeCatalogText(it.artist) == name }
                    .mapNotNull { song -> song.artistBrowseId?.trim()?.takeIf { it.startsWith("UC") } }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: artists.firstOrNull {
                        CatalogPageAggregator.normalizeCatalogText(it.name) == name
                    }?.browseId
            }
        }

        /**
         * Search repeats the artist as the album when a song has none. Clears that, so the artist
         * page doesn't show an album that doesn't exist, unless [albums] lists a self-titled one.
         */
        internal fun clearStandInAlbums(songs: List<Track>, albums: List<YtmArtistRelease>): List<Track> =
            songs.map { song ->
                val isStandIn = song.album.equals(song.artist, ignoreCase = true) &&
                    albums.none { it.title.equals(song.album, ignoreCase = true) }
                if (isStandIn) song.copy(album = "", yearLabel = "") else song
            }

        /** The newest single and album from [year], topped up from whichever list has more. */
        internal fun pickReleasesFromYear(page: YtmArtistPage, year: String): List<YtmArtistRelease> {
            val singles = page.singles.filter { it.yearLabel == year }
            val albums = page.albums.filter { it.yearLabel == year }
            return (singles.take(1) + albums.take(1) + singles.drop(1) + albums.drop(1))
                .take(RECENT_RELEASES_PER_ARTIST)
        }

        internal fun parseArtistSearchResults(root: JSONObject): List<YtmRelatedArtist> {
            val items = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicResponsiveListItemRenderer", items)
            return items.mapNotNull { item ->
                val browseId = item.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.startsWith("UC") }
                    ?: return@mapNotNull null
                val name = extractRunsText(item.optJSONArray("flexColumns")?.optJSONObject(0))
                    ?: return@mapNotNull null
                YtmRelatedArtist(browseId = browseId, name = name)
            }
        }

        fun parseArtistPage(
            root: JSONObject,
            artistNameFallback: String,
            artistBrowseId: String?,
            limit: Int = 20
        ): YtmArtistPage {
            val immersiveHeaders = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicImmersiveHeaderRenderer", immersiveHeaders)
            val visualHeaders = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicVisualHeaderRenderer", visualHeaders)
            val header = immersiveHeaders.firstOrNull() ?: visualHeaders.firstOrNull()

            val resolvedName = joinRuns(header?.optJSONObject("title")?.optJSONArray("runs"))
                ?: artistNameFallback.takeIf { it.isNotBlank() }

            val headerThumbs = header?.optJSONObject("foregroundThumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
                ?: header?.optJSONObject("thumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
            val portraitUri = extractLargestThumb(headerThumbs)

            val descShelves = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicDescriptionShelfRenderer", descShelves)
            val description = joinRuns(header?.optJSONObject("description")?.optJSONArray("runs"))
                ?: descShelves.firstNotNullOfOrNull { shelf ->
                    joinRuns(shelf.optJSONObject("description")?.optJSONArray("runs"))
                }

            val subBtn = header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
            val subscriberText = joinRuns(header?.optJSONObject("monthlyListenerCount")?.optJSONArray("runs"))
                ?: joinRuns(subBtn?.optJSONObject("longSubscriberCountText")?.optJSONArray("runs"))
                ?: joinRuns(subBtn?.optJSONObject("subscriberCountText")?.optJSONArray("runs"))
                ?: descShelves.firstNotNullOfOrNull { shelf ->
                    joinRuns(shelf.optJSONObject("subheader")?.optJSONArray("runs"))
                }

            val songShelves = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicShelfRenderer", songShelves)
            val carouselShelves = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicCarouselShelfRenderer", carouselShelves)

            val topSongs = mutableListOf<Track>()
            val albums = mutableListOf<YtmArtistRelease>()
            val singles = mutableListOf<YtmArtistRelease>()
            val relatedArtists = mutableListOf<YtmRelatedArtist>()
            val effectiveArtist = resolvedName ?: artistNameFallback

            for (shelf in songShelves) {
                val title = joinRuns(shelf.optJSONObject("title")?.optJSONArray("runs"))?.lowercase().orEmpty()
                if (title.isEmpty() || title.contains("song")) {
                    topSongs += parseResponsiveItems(shelf, limit = limit, blankUnknownAlbum = true)
                }
            }
            if (topSongs.isEmpty()) {
                topSongs += parseResponsiveItems(root, limit = limit, blankUnknownAlbum = true)
            }

            for (shelf in carouselShelves) {
                val title = joinRuns(
                    shelf.optJSONObject("header")
                        ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                        ?.optJSONObject("title")
                        ?.optJSONArray("runs")
                )?.lowercase().orEmpty()
                when {
                    title.contains("album") -> {
                        albums += parseArtistReleaseItems(shelf, effectiveArtist, isSingle = false)
                    }
                    title.contains("single") || title.contains("ep") -> {
                        singles += parseArtistReleaseItems(shelf, effectiveArtist, isSingle = true)
                    }
                    title.contains("fans might also like") ||
                        title.contains("similar") ||
                        title.contains("related") -> {
                        relatedArtists += parseRelatedArtistItems(shelf)
                    }
                }
            }

            val cleanSelfId = artistBrowseId?.trim().orEmpty()
            return YtmArtistPage(
                artistName = resolvedName,
                artistBrowseId = artistBrowseId,
                artworkUri = portraitUri,
                description = description,
                subscriberText = subscriberText,
                topSongs = topSongs.distinctBy { it.id }.take(limit),
                albums = albums.distinctBy { it.browseId },
                singles = singles.distinctBy { it.browseId },
                relatedArtists = relatedArtists
                    .filter { cleanSelfId.isEmpty() || it.browseId != cleanSelfId }
                    .distinctBy { it.browseId }
            )
        }

        private fun parseRelatedArtistItems(shelf: JSONObject): List<YtmRelatedArtist> {
            val items = mutableListOf<JSONObject>()
            collectNodesByKey(shelf, "musicTwoRowItemRenderer", items)
            val out = mutableListOf<YtmRelatedArtist>()
            for (item in items) {
                val browseId = item.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() && !it.startsWith("MPRE") && !it.startsWith("VL") }
                    ?: continue
                val name = joinRuns(item.optJSONObject("title")?.optJSONArray("runs"))
                    ?: continue
                val subscriberText = joinRuns(item.optJSONObject("subtitle")?.optJSONArray("runs")).orEmpty()
                val thumbs = item.optJSONObject("thumbnailRenderer")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
                val artUrl = extractLargestThumb(thumbs)
                out += YtmRelatedArtist(
                    browseId = browseId,
                    name = name,
                    subscriberText = subscriberText,
                    artworkUri = artUrl
                )
            }
            return out
        }

        private fun parseArtistReleaseItems(
            shelf: JSONObject,
            artistFallback: String,
            isSingle: Boolean
        ): List<YtmArtistRelease> {
            val items = mutableListOf<JSONObject>()
            collectNodesByKey(shelf, "musicTwoRowItemRenderer", items)
            val out = mutableListOf<YtmArtistRelease>()
            for (item in items) {
                val browseId = item.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() }
                    ?: continue
                val title = joinRuns(item.optJSONObject("title")?.optJSONArray("runs"))
                    ?: continue
                val subtitle = joinRuns(item.optJSONObject("subtitle")?.optJSONArray("runs")).orEmpty()
                val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotEmpty() }
                val year = parts.firstOrNull { it.matches(Regex("""^(19|20)\d{2}$""")) } ?: ""
                val thumbs = item.optJSONObject("thumbnailRenderer")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
                val artUrl = extractLargestThumb(thumbs)
                out += YtmArtistRelease(
                    browseId = browseId,
                    title = title,
                    artist = artistFallback,
                    yearLabel = year,
                    artworkUri = artUrl,
                    isSingle = isSingle
                )
            }
            return out
        }

        /** Details an album page shows once in its header and leaves out of the song rows. */
        private data class AlbumPageHeader(
            val title: String,
            val artist: String?,
            val artistBrowseId: String?,
            val year: String,
            val artworkUri: String?
        )

        /** Null for playlists and other pages, whose rows carry their own artist and cover. */
        private fun parseAlbumPageHeader(root: JSONObject): AlbumPageHeader? {
            val headers = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicResponsiveHeaderRenderer", headers)
            val header = headers.firstOrNull() ?: return null
            val subtitleParts = joinRuns(header.optJSONObject("subtitle")?.optJSONArray("runs"))
                .orEmpty()
                .split("•")
                .map { it.trim() }
            if (subtitleParts.first().lowercase() !in ALBUM_HEADER_TYPES) return null
            val title = joinRuns(header.optJSONObject("title")?.optJSONArray("runs")) ?: return null
            val artistRuns = header.optJSONObject("straplineTextOne")?.optJSONArray("runs")
            val artistRun = firstBrowseRun(artistRuns) { !it.startsWith("MPRE") }
            return AlbumPageHeader(
                title = title,
                artist = artistRun?.first ?: joinRuns(artistRuns),
                artistBrowseId = artistRun?.second,
                year = subtitleParts.firstOrNull { it.matches(RELEASE_YEAR_REGEX) }.orEmpty(),
                artworkUri = extractLargestThumb(
                    header.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                )
            )
        }

        /** The album a song row links to; artist pages and search put it in different columns. */
        private fun linkedAlbumName(flexCols: JSONArray): String? =
            (1 until flexCols.length()).firstNotNullOfOrNull { i ->
                val runs = flexCols.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")
                    ?.optJSONArray("runs")
                firstBrowseRun(runs) { it.startsWith("MPRE") }?.first
            }

        /**
         * @param albumHeader fills in what album pages leave out of their rows.
         * @param blankUnknownAlbum leaves the album empty when the row names none, instead of
         * repeating the artist, which would show up as an album named after them.
         */
        private fun parseResponsiveItems(
            root: JSONObject,
            limit: Int,
            albumHeader: AlbumPageHeader? = null,
            blankUnknownAlbum: Boolean = false
        ): List<Track> {
            val items = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicResponsiveListItemRenderer", items)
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
                val subtitleCol = flexCols.optJSONObject(1)
                val subtitleRuns = subtitleCol
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")
                    ?.optJSONArray("runs")
                val rowSubtitle = joinRuns(subtitleRuns)
                val subtitleRaw = rowSubtitle ?: albumHeader?.artist ?: "YouTube Music"
                val parts = subtitleRaw.split(" • ").map { it.trim() }.filter { it.isNotEmpty() }

                val artistRun = firstBrowseRun(subtitleRuns) { !it.startsWith("MPRE") }
                val artist = artistRun?.first
                    ?: parts.firstOrNull { !it.equals("Song", true) && !it.contains(":") }
                    ?: "Unknown Artist"
                val artistBrowseId = artistRun?.second
                    ?: albumHeader?.artistBrowseId?.takeIf { rowSubtitle == null }
                val durationStr = parts.lastOrNull { it.contains(":") }
                val fixedColumnText = joinRuns(
                    item.optJSONArray("fixedColumns")
                        ?.optJSONObject(0)
                        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                        ?.optJSONObject("text")
                        ?.optJSONArray("runs")
                )
                val durationMs = parseDurationMs(fixedColumnText) ?: parseDurationMs(durationStr) ?: 210_000L
                val album = albumHeader?.title
                    ?: linkedAlbumName(flexCols)
                    ?: if (blankUnknownAlbum) {
                        ""
                    } else {
                        parts.firstOrNull {
                            it != artist && it != durationStr && !it.equals("Song", true) && !it.endsWith("plays")
                        } ?: artist
                    }

                val thumbs = item.optJSONObject("thumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
                val artUrl = extractLargestThumb(thumbs) ?: albumHeader?.artworkUri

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
                    yearLabel = when {
                        albumHeader != null -> albumHeader.year
                        blankUnknownAlbum -> ""
                        else -> album
                    },
                    linerNote = "YouTube Music ($subtitleRaw).",
                    ytmVideoId = videoId,
                    artistBrowseId = artistBrowseId
                )
            }
            return result.distinctBy { it.id }.take(limit)
        }

        private fun parseTwoRowTrackItems(root: JSONObject, limit: Int): List<Track> {
            val items = mutableListOf<JSONObject>()
            collectNodesByKey(root, "musicTwoRowItemRenderer", items)
            val result = mutableListOf<Track>()
            items.forEachIndexed { idx, item ->
                val watchEp = item.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
                    ?: item.optJSONObject("thumbnailOverlay")
                        ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("musicPlayButtonRenderer")
                        ?.optJSONObject("playNavigationEndpoint")
                        ?.optJSONObject("watchEndpoint")
                val videoId = watchEp?.optString("videoId")?.takeIf { it.isNotBlank() }
                    ?: return@forEachIndexed
                val title = joinRuns(item.optJSONObject("title")?.optJSONArray("runs"))
                    ?: return@forEachIndexed
                val subtitleRuns = item.optJSONObject("subtitle")?.optJSONArray("runs")
                val subtitle = joinRuns(subtitleRuns) ?: "YouTube Music"
                val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotEmpty() }
                val artistRun = firstBrowseRun(subtitleRuns) { !it.startsWith("MPRE") }
                val artist = artistRun?.first
                    ?: parts.firstOrNull { !it.equals("Song", true) && !it.equals("Video", true) && !it.matches(Regex("""^\d{4}$""")) }
                    ?: "Unknown Artist"
                val year = parts.firstOrNull { it.matches(Regex("""^(19|20)\d{2}$""")) } ?: "YTM"
                val thumbs = item.optJSONObject("thumbnailRenderer")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
                val artUrl = extractLargestThumb(thumbs)
                result += Track(
                    id = "ytm_$videoId",
                    title = title,
                    artist = artist,
                    album = year,
                    catalogNumber = "YTM-${(idx + 1).toString().padStart(2, '0')}",
                    sideCode = "Y${idx + 1}",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = "ytm://$videoId",
                    artworkUri = artUrl,
                    codecLabel = "YTM AUDIO",
                    formatShort = "YTM",
                    yearLabel = year,
                    linerNote = "YouTube Music ($subtitle).",
                    ytmVideoId = videoId,
                    artistBrowseId = artistRun?.second
                )
            }
            return result.distinctBy { it.id }.take(limit)
        }

        private fun collectNodesByKey(node: Any?, targetKey: String, out: MutableList<JSONObject>) {
            when (node) {
                is JSONObject -> {
                    if (node.has(targetKey)) {
                        node.optJSONObject(targetKey)?.let(out::add)
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k != targetKey) {
                            collectNodesByKey(node.opt(k), targetKey, out)
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        collectNodesByKey(node.opt(i), targetKey, out)
                    }
                }
            }
        }

        private fun extractContinuationToken(root: JSONObject): String? {
            val nextConts = mutableListOf<JSONObject>()
            collectNodesByKey(root, "nextContinuationData", nextConts)
            nextConts.firstNotNullOfOrNull { it.optString("continuation").takeIf(String::isNotBlank) }?.let { return it }

            val contCmds = mutableListOf<JSONObject>()
            collectNodesByKey(root, "continuationCommand", contCmds)
            return contCmds.firstNotNullOfOrNull { it.optString("token").takeIf(String::isNotBlank) }
        }

        private fun extractRelatedTabBrowseId(root: JSONObject): String? {
            val tabs = mutableListOf<JSONObject>()
            collectNodesByKey(root, "tabRenderer", tabs)
            val relatedTab = tabs.firstOrNull { tab ->
                tab.optString("title").equals("Related", ignoreCase = true)
            } ?: tabs.lastOrNull { tab ->
                tab.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")?.optString("browseId")
                    ?.startsWith("MPTR") == true
            }
            return relatedTab?.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")
                ?.optString("browseId")?.takeIf { it.isNotBlank() }
        }

        private fun extractFirstPlaylistBrowseId(root: JSONObject): String? {
            val eps = mutableListOf<JSONObject>()
            collectNodesByKey(root, "browseEndpoint", eps)
            return eps.mapNotNull { it.optString("browseId").takeIf(String::isNotBlank) }
                .firstOrNull { it.startsWith("VL") || it.startsWith("PL") || it.startsWith("RDCLAK") }
        }

        private fun extractRunsText(flexCol: JSONObject?): String? = joinRuns(
            flexCol?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
        )

        private fun joinRuns(runs: JSONArray?): String? {
            if (runs == null) return null
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text") ?: "")
            }
            return sb.toString().trim().takeIf { it.isNotEmpty() }
        }

        private fun firstBrowseRun(runs: JSONArray?, predicate: (String) -> Boolean): Pair<String, String>? {
            if (runs == null) return null
            for (i in 0 until runs.length()) {
                val run = runs.optJSONObject(i) ?: continue
                val bId = run.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() } ?: continue
                val text = run.optString("text").trim()
                if (text.isNotEmpty() && predicate(bId)) return text to bId
            }
            return null
        }

        private fun extractLargestThumb(thumbs: JSONArray?): String? {
            if (thumbs == null || thumbs.length() == 0) return null
            val raw = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                ?.takeIf { it.isNotBlank() } ?: return null
            return raw
                .replace(Regex("""=w\d+-h\d+"""), "=w1200-h1200")
                .replace(Regex("""=s\d+\b"""), "=s1200")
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
    }
}
