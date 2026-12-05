package com.shabeki.player.data.source

import com.shabeki.player.data.model.MigratedTrackCandidate
import com.shabeki.player.data.model.MigrationSource
import com.shabeki.player.data.model.ParsedExternalPlaylist
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class MatchResultSummary(
    val playlistName: String,
    val note: String,
    val source: MigrationSource,
    val sourceUrl: String,
    val resolvedTracks: List<Track>,
    val matchedLocalCount: Int,
    val matchedOnlineCount: Int,
    val notFoundLines: List<String>
)

/**
 * Handles account-free playlist migration from public links (Spotify, Apple Music,
 * YouTube / YouTube Music, Deezer, SoundCloud), playlist files (CSV, M3U/M3U8, PLS, Shabeki JSON),
 * and pasted text lists, matching tracks locally first and resolving remaining songs via YouTube Music.
 */
class PlaylistMigrationEngine(
    private val httpClient: OkHttpClient,
    private val ytmProvider: YouTubeMusicProvider
) {
    private val migrationHttpClient: OkHttpClient = httpClient.newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun readPlaylistFromLink(rawUrl: String): Result<List<ParsedExternalPlaylist>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputUrl = normalizeInputUrl(rawUrl)
                require(inputUrl.isNotBlank()) { "Paste a playlist link first." }
                val initialSource = detectUrlPlatform(inputUrl)

                // Follow shortlinks (spotify.link, on.soundcloud.com, deezer.page.link, etc.) if needed.
                var resolvedUrl = inputUrl
                var prefetchedHtml: String? = null
                if (initialSource == null || isShortLink(inputUrl)) {
                    val fetched = fetchTextWithFinalUrl(inputUrl, acceptHtml = true).getOrNull()
                    if (fetched != null) {
                        resolvedUrl = fetched.first
                        prefetchedHtml = fetched.second
                    }
                }

                val platform = detectUrlPlatform(resolvedUrl)
                    ?: error("Unsupported link. Use a public Spotify, Apple Music, YouTube Music, Deezer, or SoundCloud link.")

                val parsed = when (platform) {
                    MigrationSource.YOUTUBE_MUSIC -> readYouTubeMusicPlaylist(resolvedUrl)
                    MigrationSource.SPOTIFY -> readSpotifyPlaylist(resolvedUrl)
                    MigrationSource.APPLE_MUSIC -> readAppleMusicPlaylist(resolvedUrl, prefetchedHtml)
                    MigrationSource.DEEZER -> readDeezerPlaylist(resolvedUrl)
                    MigrationSource.SOUNDCLOUD -> readSoundCloudPlaylist(resolvedUrl, prefetchedHtml)
                    else -> error("Unsupported service link.")
                }
                if (parsed.candidates.isEmpty() && parsed.alreadyResolvedTracks.isEmpty()) {
                    error("No readable songs found at that link. Check that the playlist is public.")
                }
                listOf(parsed)
            }
        }

    fun readPlaylistsFromFile(
        rawText: String,
        fileName: String,
        localLibrary: List<Track> = emptyList()
    ): Result<List<ParsedExternalPlaylist>> = runCatching {
        val clean = rawText.removePrefix("\uFEFF").trim()
        require(clean.isNotBlank()) { "Selected file is empty." }
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in BINARY_FILE_EXTENSIONS || looksLikeBinaryText(clean)) {
            error("Unsupported file. Choose a CSV, M3U, M3U8, PLS, TXT, or JSON playlist file.")
        }
        val baseTitle = fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "Imported Playlist" }

        when {
            clean.startsWith("{") -> {
                val decoded = PlaylistShareCodec.decodePlaylist(clean, localLibrary = localLibrary).getOrThrow()
                val pl = decoded.playlist
                listOf(
                    ParsedExternalPlaylist(
                        name = pl.name,
                        note = pl.note,
                        source = MigrationSource.fromCode(pl.sourcePlatform) ?: MigrationSource.JSON,
                        sourceUrl = pl.sourceUrl,
                        alreadyResolvedTracks = pl.tracks
                    )
                )
            }
            ext == "m3u" || ext == "m3u8" || clean.contains("#EXTM3U", ignoreCase = true) || clean.contains("#EXTINF:", ignoreCase = true) -> {
                listOf(parseM3u(clean, baseTitle, localLibrary))
            }
            ext == "pls" || clean.startsWith("[playlist]", ignoreCase = true) -> {
                listOf(parsePls(clean, baseTitle, localLibrary))
            }
            ext == "csv" || looksLikeDelimitedCsv(clean) -> {
                parseCsvPlaylists(clean, baseTitle, localLibrary)
            }
            else -> {
                listOf(parsePlainTextList(clean, baseTitle))
            }
        }.also { result ->
            require(result.any { it.candidates.isNotEmpty() || it.alreadyResolvedTracks.isNotEmpty() }) {
                "No valid tracks found in $fileName."
            }
        }
    }

    fun readPlaylistFromPlainText(
        rawText: String,
        playlistName: String
    ): Result<List<ParsedExternalPlaylist>> = runCatching {
        val clean = rawText.trim()
        require(clean.isNotBlank()) { "Paste at least one song title first." }
        val name = playlistName.trim().ifBlank { "Imported Playlist" }
        val parsed = parsePlainTextList(clean, name)
        require(parsed.candidates.isNotEmpty()) { "Could not read any songs from that text." }
        listOf(parsed)
    }

    suspend fun matchAndResolvePlaylist(
        parsed: ParsedExternalPlaylist,
        localLibrary: List<Track>,
        overrideName: String? = null,
        onProgress: (processed: Int, total: Int, matchedLocal: Int, matchedOnline: Int) -> Unit = { _, _, _, _ -> }
    ): MatchResultSummary = withContext(Dispatchers.IO) {
        val finalName = overrideName?.trim()?.ifBlank { null } ?: parsed.name

        // Fast path when all tracks are already resolved (e.g. YouTube Music URL / Shabeki JSON)
        if (parsed.candidates.isEmpty() && parsed.alreadyResolvedTracks.isNotEmpty()) {
            val total = parsed.alreadyResolvedTracks.size
            val localCount = parsed.alreadyResolvedTracks.count { it.sourceType == SourceType.LOCAL }
            val onlineCount = total - localCount
            onProgress(total, total, localCount, onlineCount)
            return@withContext MatchResultSummary(
                playlistName = finalName,
                note = parsed.note,
                source = parsed.source,
                sourceUrl = parsed.sourceUrl,
                resolvedTracks = parsed.alreadyResolvedTracks,
                matchedLocalCount = localCount,
                matchedOnlineCount = onlineCount,
                notFoundLines = emptyList()
            )
        }

        val candidates = parsed.candidates
        val total = candidates.size
        val localIndex = buildLocalIndex(localLibrary)
        val processedCounter = AtomicInteger(0)
        val localCounter = AtomicInteger(0)
        val onlineCounter = AtomicInteger(0)
        val sem = Semaphore(3)

        val resolvedSlots = coroutineScope {
            candidates.mapIndexed { index, candidate ->
                async {
                    currentCoroutineContext().ensureActive()
                    sem.withPermit {
                        currentCoroutineContext().ensureActive()
                        val outcome = resolveCandidate(candidate, localIndex, parsed.source)
                        val done = processedCounter.incrementAndGet()
                        when (outcome.first) {
                            MatchKind.LOCAL -> localCounter.incrementAndGet()
                            MatchKind.ONLINE -> onlineCounter.incrementAndGet()
                            MatchKind.NOT_FOUND -> Unit
                        }
                        onProgress(done, total, localCounter.get(), onlineCounter.get())
                        index to outcome
                    }
                }
            }.awaitAll()
        }

        val tracks = ArrayList<Track>(parsed.alreadyResolvedTracks.size + total)
        tracks += parsed.alreadyResolvedTracks
        val notFound = mutableListOf<String>()

        resolvedSlots.sortedBy { it.first }.forEach { (_, outcome) ->
            val track = outcome.second
            if (track != null) {
                tracks += track
            } else {
                notFound += outcome.third
            }
        }

        MatchResultSummary(
            playlistName = finalName,
            note = parsed.note,
            source = parsed.source,
            sourceUrl = parsed.sourceUrl,
            resolvedTracks = tracks.distinctBy { it.id },
            matchedLocalCount = localCounter.get() + parsed.alreadyResolvedTracks.count { it.sourceType == SourceType.LOCAL },
            matchedOnlineCount = onlineCounter.get() + parsed.alreadyResolvedTracks.count { it.sourceType != SourceType.LOCAL },
            notFoundLines = notFound
        )
    }

    private suspend fun resolveCandidate(
        candidate: MigratedTrackCandidate,
        localIndex: LocalLibraryIndex,
        source: MigrationSource
    ): Triple<MatchKind, Track?, String> {
        val label = if (candidate.artist.isNotBlank() && !candidate.artist.equals("Unknown Artist", true)) {
            "${candidate.title} - ${candidate.artist}"
        } else {
            candidate.title
        }

        // 1. Direct pre-linked YouTube video ID (e.g., Shabeki CSV export)
        val directVid = candidate.ytmVideoId?.trim()?.takeIf { it.isNotBlank() }
        if (directVid != null) {
            val existingYtm = localIndex.byVideoId[directVid]
            if (existingYtm != null) {
                return Triple(MatchKind.ONLINE, existingYtm, "")
            }
            return Triple(
                MatchKind.ONLINE,
                Track(
                    id = "ytm_$directVid",
                    title = candidate.title,
                    artist = candidate.artist.ifBlank { "Unknown Artist" },
                    album = candidate.album.ifBlank { source.label },
                    catalogNumber = source.code.uppercase(Locale.ROOT),
                    sideCode = "IMP",
                    durationMs = candidate.durationMs.takeIf { it > 0L } ?: 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = "ytm://$directVid",
                    artworkUri = candidate.artworkUri,
                    codecLabel = "YT MUSIC",
                    formatShort = "YTM",
                    ytmVideoId = directVid
                ),
                ""
            )
        }

        // 2. Match existing local / saved library tracks first
        localIndex.findMatch(candidate)?.let { localHit ->
            val kind = if (localHit.sourceType == SourceType.LOCAL || localHit.sourceType == SourceType.ARCHIVE_ORG) {
                MatchKind.LOCAL
            } else {
                MatchKind.ONLINE
            }
            return Triple(kind, localHit, "")
        }

        // 3. Search YouTube Music
        val query = buildSearchQuery(candidate)
        val results = try {
            ytmProvider.search(query)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }
        val best = pickBestYtmMatch(candidate, results)
        if (best != null) {
            return Triple(MatchKind.ONLINE, best, "")
        }

        return Triple(MatchKind.NOT_FOUND, null, label)
    }

    private suspend fun readYouTubeMusicPlaylist(url: String): ParsedExternalPlaylist {
        val listId = extractQueryParam(url, "list")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: error("Could not read YouTube playlist ID from link.")
        val (title, tracks) = ytmProvider.loadPlaylistWithTitle(listId, maxTracks = 250)
        return ParsedExternalPlaylist(
            name = title.ifBlank { "YouTube Music Playlist" },
            note = "",
            source = MigrationSource.YOUTUBE_MUSIC,
            sourceUrl = "https://music.youtube.com/playlist?list=${URLEncoder.encode(listId, "UTF-8")}",
            alreadyResolvedTracks = tracks
        )
    }

    private fun readSpotifyPlaylist(url: String): ParsedExternalPlaylist {
        val match = SPOTIFY_LINK_REGEX.find(url)
            ?: error("Could not find a Spotify playlist or album ID in that link.")
        val kind = match.groupValues[1].lowercase(Locale.ROOT)
        val id = match.groupValues[2]
        val canonicalUrl = "https://open.spotify.com/$kind/$id"
        val embedUrl = "https://open.spotify.com/embed/$kind/$id"
        val (_, html) = fetchTextWithFinalUrl(embedUrl, acceptHtml = true).getOrThrow()
        return parseSpotifyEmbedHtml(html, canonicalUrl)
    }

    private fun readAppleMusicPlaylist(url: String, prefetchedHtml: String?): ParsedExternalPlaylist {
        val html = prefetchedHtml ?: fetchTextWithFinalUrl(url, acceptHtml = true).getOrThrow().second
        return parseAppleMusicHtml(html, url)
    }

    private fun readDeezerPlaylist(url: String): ParsedExternalPlaylist {
        val match = DEEZER_LINK_REGEX.find(url)
            ?: error("Could not find a Deezer playlist or album ID in that link.")
        val kind = match.groupValues[1].lowercase(Locale.ROOT)
        val id = match.groupValues[2]
        val apiUrl = "https://api.deezer.com/$kind/$id"
        val (_, firstBody) = fetchTextWithFinalUrl(apiUrl, acceptHtml = false).getOrThrow()
        val firstObj = JSONObject(firstBody)
        if (firstObj.has("error")) {
            val msg = firstObj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "Deezer returned an error." }
            error(msg)
        }
        val extraPages = mutableListOf<JSONObject>()
        var nextUrl = firstObj.optJSONObject("tracks")?.optString("next")?.takeIf { it.startsWith("http") }
        var pageCount = 0
        while (!nextUrl.isNullOrBlank() && pageCount < 3) {
            pageCount++
            val nextBody = fetchTextWithFinalUrl(nextUrl, acceptHtml = false).getOrNull()?.second ?: break
            val nextObj = runCatching { JSONObject(nextBody) }.getOrNull() ?: break
            extraPages += nextObj
            nextUrl = nextObj.optString("next").takeIf { it.startsWith("http") }
        }
        return parseDeezerJson(firstObj, extraPages, url)
    }

    private fun readSoundCloudPlaylist(url: String, prefetchedHtml: String?): ParsedExternalPlaylist {
        val html = prefetchedHtml ?: fetchTextWithFinalUrl(url, acceptHtml = true).getOrThrow().second
        val parsed = parseSoundCloudHtml(html, url)
        if (parsed.missingTrackIds.isNotEmpty() && !parsed.clientId.isNullOrBlank()) {
            val hydrated = fetchSoundCloudTracksByIds(parsed.missingTrackIds, parsed.clientId)
            val allCandidates = parsed.playlist.candidates + hydrated
            return parsed.playlist.copy(candidates = allCandidates.distinctBy { "${it.title.lowercase()}::${it.artist.lowercase()}" })
        }
        return parsed.playlist
    }

    private fun fetchSoundCloudTracksByIds(ids: List<Long>, clientId: String): List<MigratedTrackCandidate> {
        val out = mutableListOf<MigratedTrackCandidate>()
        ids.distinct().chunked(50).take(4).forEach { chunk ->
            val joined = chunk.joinToString(",")
            val url = "https://api-v2.soundcloud.com/tracks?ids=$joined&client_id=$clientId"
            val body = fetchTextWithFinalUrl(url, acceptHtml = false).getOrNull()?.second ?: return@forEach
            val arr = runCatching { JSONArray(body) }.getOrNull() ?: return@forEach
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").trim().ifBlank { continue }
                val artist = o.optJSONObject("user")?.optString("username")?.trim()
                    ?.ifBlank { "SoundCloud Artist" } ?: "SoundCloud Artist"
                val art = o.optString("artwork_url").trim()
                    .takeIf { it.startsWith("http") }
                    ?.replace("-large.", "-t500x500.")
                out += MigratedTrackCandidate(
                    title = title,
                    artist = artist,
                    durationMs = o.optLong("duration", 0L),
                    artworkUri = art
                )
            }
        }
        return out
    }

    private fun fetchTextWithFinalUrl(url: String, acceptHtml: Boolean): Result<Pair<String, String>> = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header(
                "Accept",
                if (acceptHtml) "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
                else "application/json,*/*;q=0.8"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        migrationHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("Empty response")
            val finalUrl = resp.request.url.toString()
            finalUrl to body
        }
    }

    private enum class MatchKind { LOCAL, ONLINE, NOT_FOUND }

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

        private val SPOTIFY_LINK_REGEX = Regex("""(?:open\.spotify\.com/(?:embed/)?|spotify:)(playlist|album)[/:]([A-Za-z0-9]+)""")
        private val DEEZER_LINK_REGEX = Regex("""deezer\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?(playlist|album)/(\d+)""")
        private val NEXT_DATA_REGEX = Regex("""<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val APPLE_SERIALIZED_REGEX = Regex("""<script[^>]*id=["']?serialized-server-data["']?[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val APPLE_JSON_LD_REGEX = Regex("""<script[^>]*id=["']?schema:music-playlist["']?[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val SOUNDCLOUD_HYDRATION_REGEX = Regex("""window\.__sc_hydration\s*=\s*(\[.*?\]);""", setOf(RegexOption.DOT_MATCHES_ALL))
        private val BINARY_FILE_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "heic",
            "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus",
            "mp4", "mkv", "mov", "webm",
            "pdf", "epub", "zip", "rar", "7z", "apk", "exe", "bin"
        )

        private fun looksLikeBinaryText(text: String): Boolean {
            if (text.startsWith("\uFFFD" + "PNG") || text.startsWith("PK\u0003\u0004") || text.startsWith("%PDF-")) {
                return true
            }
            val sampleLen = text.length.coerceAtMost(2048)
            var badChars = 0
            for (i in 0 until sampleLen) {
                val ch = text[i]
                if (ch == '\u0000' || ch == '\uFFFD' || (ch.code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t')) {
                    badChars++
                }
            }
            return badChars > 4 || (sampleLen >= 32 && badChars * 20 > sampleLen)
        }

        fun detectUrlPlatform(rawUrl: String): MigrationSource? {
            val lower = rawUrl.trim().lowercase(Locale.ROOT)
            return when {
                lower.contains("open.spotify.com/") || lower.startsWith("spotify:") -> MigrationSource.SPOTIFY
                lower.contains("music.apple.com/") -> MigrationSource.APPLE_MUSIC
                (lower.contains("youtube.com/") || lower.contains("youtu.be/")) && lower.contains("list=") -> MigrationSource.YOUTUBE_MUSIC
                lower.contains("music.youtube.com/browse/vl") -> MigrationSource.YOUTUBE_MUSIC
                lower.contains("deezer.com/") -> MigrationSource.DEEZER
                lower.contains("soundcloud.com/") -> MigrationSource.SOUNDCLOUD
                else -> null
            }
        }

        private fun isShortLink(url: String): Boolean {
            val lower = url.lowercase(Locale.ROOT)
            return "spotify.link/" in lower ||
                "spoti.fi/" in lower ||
                "deezer.page.link/" in lower ||
                "on.soundcloud.com/" in lower ||
                "tinyurl.com/" in lower
        }

        private fun normalizeInputUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val httpMatch = Regex("""https?://\S+""").find(trimmed)
            if (httpMatch != null) return httpMatch.value.trimEnd(')', ']', '.', ',')
            return trimmed
        }

        fun extractQueryParam(url: String, key: String): String? {
            val query = url.substringAfter('?', "")
            if (query.isBlank()) return null
            return query.split('&')
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
                }
                .firstOrNull { it.first.equals(key, ignoreCase = true) }
                ?.second
                ?.substringBefore('#')
        }

        /** Pure parser for Spotify Embed (`open.spotify.com/embed/...`) `__NEXT_DATA__` HTML. */
        fun parseSpotifyEmbedHtml(html: String, canonicalUrl: String): ParsedExternalPlaylist {
            val nextJson = NEXT_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
                ?: error("Could not read Spotify embed data.")
            val root = JSONObject(nextJson)
            val entity = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity")
                ?: error("Spotify embed missing playlist entity.")
            val title = entity.optString("title").ifBlank { entity.optString("name") }.trim()
                .ifBlank { "Spotify Playlist" }
            val artSources = entity.optJSONObject("coverArt")?.optJSONArray("sources")
            val coverArtUrl = artSources?.optJSONObject(0)?.optString("url")?.takeIf { it.startsWith("http") }

            val trackList = entity.optJSONArray("trackList") ?: JSONArray()
            val candidates = ArrayList<MigratedTrackCandidate>(trackList.length())
            for (i in 0 until trackList.length()) {
                val item = trackList.optJSONObject(i) ?: continue
                val songTitle = item.optString("title").trim().ifBlank { continue }
                val artist = item.optString("subtitle").trim().ifBlank { "Unknown Artist" }
                val dur = item.optLong("duration", 0L)
                candidates += MigratedTrackCandidate(
                    title = songTitle,
                    artist = artist,
                    album = title,
                    durationMs = dur,
                    artworkUri = coverArtUrl
                )
            }
            return ParsedExternalPlaylist(
                name = title,
                note = "",
                source = MigrationSource.SPOTIFY,
                sourceUrl = canonicalUrl,
                candidates = candidates
            )
        }

        /** Pure parser for Apple Music public playlist/album HTML (`serialized-server-data` + JSON-LD fallback). */
        fun parseAppleMusicHtml(html: String, canonicalUrl: String): ParsedExternalPlaylist {
            var playlistName = ""
            val ldJson = APPLE_JSON_LD_REGEX.find(html)?.groupValues?.getOrNull(1)
            val ldCandidates = mutableListOf<MigratedTrackCandidate>()
            if (!ldJson.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(ldJson)
                    playlistName = obj.optString("name").trim()
                    val arr = obj.optJSONArray("track") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val t = arr.optJSONObject(i) ?: continue
                        val name = t.optString("name").trim().ifBlank { continue }
                        val artist = t.optJSONObject("byArtist")?.optString("name")?.trim().orEmpty()
                        val dur = parseIso8601DurationMs(t.optString("duration"))
                        val art = t.optJSONObject("audio")?.optString("thumbnailUrl")?.takeIf { it.startsWith("http") }
                        ldCandidates += MigratedTrackCandidate(
                            title = name,
                            artist = artist,
                            durationMs = dur,
                            artworkUri = art
                        )
                    }
                }
            }

            val serialized = APPLE_SERIALIZED_REGEX.find(html)?.groupValues?.getOrNull(1)
            val richCandidates = mutableListOf<MigratedTrackCandidate>()
            if (!serialized.isNullOrBlank()) {
                runCatching {
                    val trimmed = serialized.trim()
                    val parsedNode: Any = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                    if (playlistName.isBlank()) {
                        playlistName = findApplePlaylistTitle(parsedNode).orEmpty()
                    }
                    collectAppleTrackCandidates(parsedNode, richCandidates)
                }
            }

            // Prefer serialized-server-data when it includes artist names; merge missing artists into JSON-LD if needed.
            val finalCandidates = when {
                richCandidates.isNotEmpty() -> richCandidates.distinctBy {
                    "${it.title.lowercase(Locale.ROOT)}::${it.artist.lowercase(Locale.ROOT)}"
                }
                else -> ldCandidates
            }

            return ParsedExternalPlaylist(
                name = playlistName.ifBlank { "Apple Music Playlist" },
                note = "",
                source = MigrationSource.APPLE_MUSIC,
                sourceUrl = canonicalUrl,
                candidates = finalCandidates
            )
        }

        private fun findApplePlaylistTitle(node: Any?): String? {
            return when (node) {
                is JSONObject -> {
                    val canonical = node.optString("pageTitle").trim()
                    if (canonical.isNotBlank() && canonical.contains(" - ")) {
                        return canonical.substringBefore(" - ").trim()
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val hit = findApplePlaylistTitle(node.opt(keys.next()))
                        if (!hit.isNullOrBlank()) return hit
                    }
                    null
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val hit = findApplePlaylistTitle(node.opt(i))
                        if (!hit.isNullOrBlank()) return hit
                    }
                    null
                }
                else -> null
            }
        }

        private fun collectAppleTrackCandidates(node: Any?, out: MutableList<MigratedTrackCandidate>) {
            when (node) {
                is JSONObject -> {
                    val artistName = node.optString("artistName").trim()
                    val impressionFields = node.optJSONObject("impressionMetrics")?.optJSONObject("fields")
                    val title = node.optString("title").trim()
                        .ifBlank { impressionFields?.optString("name")?.trim().orEmpty() }
                    val kind = impressionFields?.optString("kind").orEmpty()
                    val isSongLike = artistName.isNotBlank() && title.isNotBlank() &&
                        (kind.isBlank() || kind.equals("song", true) || kind.equals("musicVideo", true))
                    if (isSongLike) {
                        val album = node.optJSONArray("tertiaryLinks")
                            ?.optJSONObject(0)
                            ?.optString("title")
                            ?.trim()
                            .orEmpty()
                        val artUrl = node.optJSONObject("artwork")
                            ?.optJSONObject("dictionary")
                            ?.optString("url")
                            ?.replace("{w}", "1000")
                            ?.replace("{h}", "1000")
                            ?.replace("{f}", "jpg")
                            ?.takeIf { it.startsWith("http") }
                        val durMs = node.optLong("duration", 0L).let { if (it in 1..2000) it * 1000L else it }
                        out += MigratedTrackCandidate(
                            title = title,
                            artist = artistName,
                            album = album,
                            durationMs = durMs,
                            artworkUri = artUrl
                        )
                    } else {
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            collectAppleTrackCandidates(node.opt(keys.next()), out)
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        collectAppleTrackCandidates(node.opt(i), out)
                    }
                }
            }
        }

        /** Pure parser for Deezer public REST JSON (`api.deezer.com/playlist/{id}` or `/album/{id}`). */
        fun parseDeezerJson(
            root: JSONObject,
            extraPages: List<JSONObject> = emptyList(),
            canonicalUrl: String = ""
        ): ParsedExternalPlaylist {
            val title = root.optString("title").trim().ifBlank { "Deezer Playlist" }
            val fallbackArtist = root.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
            val albumCover = root.optString("cover_medium").takeIf { it.startsWith("http") }

            val candidates = mutableListOf<MigratedTrackCandidate>()
            fun collectFromArr(arr: JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val songTitle = item.optString("title").trim().ifBlank { continue }
                    val artist = item.optJSONObject("artist")?.optString("name")?.trim()
                        ?.ifBlank { fallbackArtist }
                        ?: fallbackArtist.ifBlank { "Unknown Artist" }
                    val album = item.optJSONObject("album")?.optString("title")?.trim().orEmpty()
                    val art = item.optJSONObject("album")?.optString("cover_medium")?.takeIf { it.startsWith("http") }
                        ?: albumCover
                    val durMs = item.optLong("duration", 0L) * 1000L
                    candidates += MigratedTrackCandidate(
                        title = songTitle,
                        artist = artist,
                        album = album,
                        durationMs = durMs,
                        artworkUri = art
                    )
                }
            }

            collectFromArr(root.optJSONObject("tracks")?.optJSONArray("data"))
            extraPages.forEach { page -> collectFromArr(page.optJSONArray("data")) }

            return ParsedExternalPlaylist(
                name = title,
                note = "",
                source = MigrationSource.DEEZER,
                sourceUrl = canonicalUrl,
                candidates = candidates
            )
        }

        data class SoundCloudParsedResult(
            val playlist: ParsedExternalPlaylist,
            val clientId: String?,
            val missingTrackIds: List<Long>
        )

        /** Pure parser for SoundCloud page hydration JSON. */
        fun parseSoundCloudHtml(html: String, canonicalUrl: String): SoundCloudParsedResult {
            val hydrationRaw = SOUNDCLOUD_HYDRATION_REGEX.find(html)?.groupValues?.getOrNull(1)
                ?: error("Could not read SoundCloud playlist data.")
            val arr = JSONArray(hydrationRaw)
            var clientId: String? = null
            var playlistObj: JSONObject? = null
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                when (entry.optString("hydratable")) {
                    "apiClient" -> clientId = entry.optJSONObject("data")?.optString("id")?.takeIf { it.isNotBlank() }
                    "playlist" -> playlistObj = entry.optJSONObject("data")
                }
            }
            val pl = playlistObj ?: error("SoundCloud playlist not found at that link.")
            val title = pl.optString("title").trim().ifBlank { "SoundCloud Set" }
            val fallbackUser = pl.optJSONObject("user")?.optString("username")?.trim().orEmpty()
            val tracksArr = pl.optJSONArray("tracks") ?: JSONArray()

            val candidates = mutableListOf<MigratedTrackCandidate>()
            val missingIds = mutableListOf<Long>()
            for (i in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(i) ?: continue
                val tTitle = t.optString("title").trim()
                if (tTitle.isBlank()) {
                    val tid = t.optLong("id", 0L)
                    if (tid > 0L) missingIds += tid
                    continue
                }
                val artist = t.optJSONObject("user")?.optString("username")?.trim()
                    ?.ifBlank { fallbackUser }
                    ?: fallbackUser.ifBlank { "SoundCloud Artist" }
                val art = t.optString("artwork_url").trim()
                    .takeIf { it.startsWith("http") }
                    ?.replace("-large.", "-t500x500.")
                candidates += MigratedTrackCandidate(
                    title = tTitle,
                    artist = artist,
                    durationMs = t.optLong("duration", 0L),
                    artworkUri = art
                )
            }

            return SoundCloudParsedResult(
                playlist = ParsedExternalPlaylist(
                    name = title,
                    note = "",
                    source = MigrationSource.SOUNDCLOUD,
                    sourceUrl = canonicalUrl,
                    candidates = candidates
                ),
                clientId = clientId,
                missingTrackIds = missingIds
            )
        }

        /**
         * Pure parser for TuneMyMusic CSV, Exportify/Spotify CSV, Apple CSV, and Shabeki CSV.
         * Groups rows by "Playlist name" column if present and non-empty.
         */
        fun parseCsvPlaylists(
            rawCsv: String,
            fallbackTitle: String,
            localLibrary: List<Track> = emptyList()
        ): List<ParsedExternalPlaylist> {
            val lines = rawCsv.removePrefix("\uFEFF")
                .split(Regex("""\r?\n"""))
                .filter { it.isNotBlank() }
            if (lines.size < 2) error("CSV file has no track rows.")

            val delimiter = detectCsvDelimiter(lines.first())
            val rawHeaders = splitCsvRow(lines.first(), delimiter)
            val normHeaders = rawHeaders.map { it.trim().lowercase(Locale.ROOT) }

            val titleCol = findHeaderIndex(normHeaders, listOf("track name", "track", "title", "song", "name", "song name"))
            val artistCol = findHeaderIndex(normHeaders, listOf("artist name(s)", "artist name", "artists", "artist", "artist(s)"))
            val albumCol = findHeaderIndex(normHeaders, listOf("album name", "album"))
            val playlistCol = findHeaderIndex(normHeaders, listOf("playlist name", "playlist"))
            val durMsCol = findHeaderIndex(normHeaders, listOf("duration (ms)", "duration_ms", "durationms"))
            val durTextCol = findHeaderIndex(normHeaders, listOf("duration", "time", "length"))
            val videoIdCol = findHeaderIndex(normHeaders, listOf("youtube video id", "ytm_video_id", "videoid"))
            val sourceCol = findHeaderIndex(normHeaders, listOf("source", "type"))

            if (titleCol < 0) error("CSV missing a track title column.")

            val localUriOrPathIndex = localLibrary.associateBy { normalizeMatchKey(it.title, it.artist) }
            val groupedCandidates = LinkedHashMap<String, MutableList<MigratedTrackCandidate>>()
            val groupedDirectLocal = LinkedHashMap<String, MutableList<Track>>()

            for (r in 1 until lines.size) {
                val cols = splitCsvRow(lines[r], delimiter)
                val title = cols.getOrNull(titleCol)?.trim()?.takeIf { it.isNotBlank() } ?: continue
                val artistRaw = if (artistCol >= 0) cols.getOrNull(artistCol)?.trim().orEmpty() else ""
                val artist = artistRaw.replace(';', ',').ifBlank { "Unknown Artist" }
                val album = if (albumCol >= 0) cols.getOrNull(albumCol)?.trim().orEmpty() else ""
                val playlistName = if (playlistCol >= 0) {
                    cols.getOrNull(playlistCol)?.trim()?.ifBlank { fallbackTitle } ?: fallbackTitle
                } else {
                    fallbackTitle
                }

                val durMs = when {
                    durMsCol >= 0 -> cols.getOrNull(durMsCol)?.trim()?.toLongOrNull() ?: 0L
                    durTextCol >= 0 -> parseFlexibleDurationMs(cols.getOrNull(durTextCol))
                    else -> 0L
                }
                val videoId = if (videoIdCol >= 0) {
                    cols.getOrNull(videoIdCol)?.trim()?.takeIf { it.isNotBlank() }
                } else null
                val srcRaw = if (sourceCol >= 0) cols.getOrNull(sourceCol)?.trim().orEmpty() else ""

                val directLocal = if (srcRaw.equals("LOCAL", true) && videoId == null) {
                    localUriOrPathIndex[normalizeMatchKey(title, artist)]
                } else null

                if (directLocal != null) {
                    groupedDirectLocal.getOrPut(playlistName) { mutableListOf() } += directLocal
                } else {
                    groupedCandidates.getOrPut(playlistName) { mutableListOf() } += MigratedTrackCandidate(
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durMs,
                        ytmVideoId = videoId
                    )
                }
            }

            val allNames = (groupedCandidates.keys + groupedDirectLocal.keys).distinct()
            return allNames.map { plName ->
                ParsedExternalPlaylist(
                    name = plName,
                    note = "",
                    source = MigrationSource.CSV,
                    sourceUrl = "",
                    candidates = groupedCandidates[plName].orEmpty(),
                    alreadyResolvedTracks = groupedDirectLocal[plName].orEmpty()
                )
            }
        }

        /** Pure parser for M3U / M3U8 playlists. */
        fun parseM3u(
            raw: String,
            fallbackTitle: String,
            localLibrary: List<Track> = emptyList()
        ): ParsedExternalPlaylist {
            val localByUri = localLibrary.associateBy { it.mediaUri.trim() }
            val localByFile = localLibrary.associateBy {
                it.mediaUri.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
            }
            var playlistName = fallbackTitle
            var pendingDurationMs = 0L
            var pendingArtist = ""
            var pendingTitle = ""

            val candidates = mutableListOf<MigratedTrackCandidate>()
            val directLocal = mutableListOf<Track>()

            raw.split(Regex("""\r?\n""")).forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty()) return@forEach
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                        val named = line.substringAfter(':').trim()
                        if (named.isNotBlank()) playlistName = named
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val meta = line.substringAfter(':')
                        val commaIdx = meta.indexOf(',')
                        val sec = if (commaIdx > 0) meta.substring(0, commaIdx).trim().toLongOrNull() ?: 0L else 0L
                        pendingDurationMs = if (sec > 0L) sec * 1000L else 0L
                        val label = if (commaIdx >= 0) meta.substring(commaIdx + 1).trim() else meta.trim()
                        val split = splitArtistAndTitle(label)
                        pendingArtist = split.first
                        pendingTitle = split.second
                    }
                    line.startsWith("#") -> Unit
                    else -> {
                        val fileName = line.substringAfterLast('/').substringAfterLast('\\')
                        val matchedLocal = localByUri[line] ?: localByFile[fileName.lowercase(Locale.ROOT)]
                        if (matchedLocal != null) {
                            directLocal += matchedLocal
                        } else {
                            val titleFromPath = fileName.substringBeforeLast('.').ifBlank { line }
                            val fallbackSplit = splitArtistAndTitle(titleFromPath)
                            val finalTitle = pendingTitle.ifBlank { fallbackSplit.second }
                            val finalArtist = pendingArtist.ifBlank { fallbackSplit.first }
                            candidates += MigratedTrackCandidate(
                                title = finalTitle,
                                artist = finalArtist,
                                durationMs = pendingDurationMs
                            )
                        }
                        pendingDurationMs = 0L
                        pendingArtist = ""
                        pendingTitle = ""
                    }
                }
            }

            return ParsedExternalPlaylist(
                name = playlistName,
                note = "",
                source = MigrationSource.M3U,
                sourceUrl = "",
                candidates = candidates,
                alreadyResolvedTracks = directLocal
            )
        }

        /** Pure parser for PLS (`[playlist]`) files. */
        fun parsePls(
            raw: String,
            fallbackTitle: String,
            localLibrary: List<Track> = emptyList()
        ): ParsedExternalPlaylist {
            val titles = HashMap<Int, String>()
            val files = HashMap<Int, String>()
            val lengths = HashMap<Int, Long>()
            raw.split(Regex("""\r?\n""")).forEach { rawLine ->
                val line = rawLine.trim()
                val eq = line.indexOf('=')
                if (eq <= 0) return@forEach
                val k = line.substring(0, eq).trim()
                val v = line.substring(eq + 1).trim()
                val idx = Regex("""(\d+)$""").find(k)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@forEach
                when {
                    k.startsWith("Title", true) -> titles[idx] = v
                    k.startsWith("File", true) -> files[idx] = v
                    k.startsWith("Length", true) -> lengths[idx] = (v.toLongOrNull() ?: -1L).let { if (it > 0L) it * 1000L else 0L }
                }
            }
            val localByUri = localLibrary.associateBy { it.mediaUri.trim() }
            val candidates = mutableListOf<MigratedTrackCandidate>()
            val directLocal = mutableListOf<Track>()

            (titles.keys + files.keys).distinct().sorted().forEach { idx ->
                val fileRef = files[idx].orEmpty()
                val localHit = localByUri[fileRef]
                if (localHit != null) {
                    directLocal += localHit
                } else {
                    val label = titles[idx]?.ifBlank { null }
                        ?: fileRef.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                    if (label.isNotBlank()) {
                        val (artist, title) = splitArtistAndTitle(label)
                        candidates += MigratedTrackCandidate(
                            title = title,
                            artist = artist,
                            durationMs = lengths[idx] ?: 0L
                        )
                    }
                }
            }
            return ParsedExternalPlaylist(
                name = fallbackTitle,
                note = "",
                source = MigrationSource.M3U,
                sourceUrl = "",
                candidates = candidates,
                alreadyResolvedTracks = directLocal
            )
        }

        /** Pure parser for pasted `"Artist - Song"` / `"Song — Artist"` text lines. */
        fun parsePlainTextList(raw: String, playlistName: String): ParsedExternalPlaylist {
            val candidates = raw.split(Regex("""\r?\n"""))
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { rawLine ->
                    val cleaned = rawLine.replace(Regex("""^\d+[.)]\s*"""), "").trim()
                    if (cleaned.isBlank()) return@mapNotNull null
                    val (artist, title) = splitArtistAndTitle(cleaned)
                    MigratedTrackCandidate(title = title, artist = artist)
                }
            return ParsedExternalPlaylist(
                name = playlistName.ifBlank { "Imported Playlist" },
                note = "",
                source = MigrationSource.TEXT,
                sourceUrl = "",
                candidates = candidates
            )
        }

        private fun splitArtistAndTitle(raw: String): Pair<String, String> {
            val separators = listOf(" — ", " – ", " - ", " by ")
            for (sep in separators) {
                val idx = raw.indexOf(sep, ignoreCase = sep == " by ")
                if (idx > 0) {
                    val left = raw.substring(0, idx).trim()
                    val right = raw.substring(idx + sep.length).trim()
                    if (left.isNotEmpty() && right.isNotEmpty()) {
                        return if (sep == " by ") right to left else left to right
                    }
                }
            }
            return "" to raw.trim()
        }

        private fun looksLikeDelimitedCsv(raw: String): Boolean {
            val firstLine = raw.lineSequence().firstOrNull()?.lowercase(Locale.ROOT) ?: return false
            val hasSep = ',' in firstLine || ';' in firstLine || '\t' in firstLine
            return hasSep && (
                firstLine.contains("track") ||
                    firstLine.contains("title") ||
                    firstLine.contains("artist") ||
                    firstLine.contains("song")
                )
        }

        private fun detectCsvDelimiter(headerLine: String): Char {
            val comma = headerLine.count { it == ',' }
            val semi = headerLine.count { it == ';' }
            val tab = headerLine.count { it == '\t' }
            return when {
                tab >= comma && tab >= semi && tab > 0 -> '\t'
                semi > comma -> ';'
                else -> ','
            }
        }

        private fun splitCsvRow(line: String, delimiter: Char): List<String> {
            val out = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        out += current.toString()
                        current.setLength(0)
                    }
                    else -> current.append(ch)
                }
                i++
            }
            out += current.toString()
            return out
        }

        private fun findHeaderIndex(normHeaders: List<String>, candidates: List<String>): Int {
            for (name in candidates) {
                val exact = normHeaders.indexOf(name)
                if (exact >= 0) return exact
            }
            for (name in candidates) {
                val partial = normHeaders.indexOfFirst { it.contains(name) }
                if (partial >= 0) return partial
            }
            return -1
        }

        private fun parseFlexibleDurationMs(raw: String?): Long {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return 0L
            clean.toLongOrNull()?.let { num ->
                return if (num > 30_000L) num else num * 1000L
            }
            val parts = clean.split(':').mapNotNull { it.trim().toLongOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60L + parts[1]) * 1000L
                3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                else -> 0L
            }
        }

        private fun parseIso8601DurationMs(raw: String?): Long {
            if (raw.isNullOrBlank()) return 0L
            val m = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""").find(raw.uppercase(Locale.ROOT)) ?: return 0L
            val h = m.groupValues[1].toLongOrNull() ?: 0L
            val min = m.groupValues[2].toLongOrNull() ?: 0L
            val s = m.groupValues[3].toLongOrNull() ?: 0L
            return (h * 3600L + min * 60L + s) * 1000L
        }

        private fun buildSearchQuery(c: MigratedTrackCandidate): String {
            val titleClean = stripNoiseTags(c.title)
            val artistClean = c.artist
                .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", true) }
                ?.substringBefore(',')
                ?.trim()
                .orEmpty()
            return "$titleClean $artistClean".trim()
        }

        private fun pickBestYtmMatch(candidate: MigratedTrackCandidate, results: List<Track>): Track? {
            if (results.isEmpty()) return null
            val targetTitleWords = tokenizeNormalized(stripNoiseTags(candidate.title))
            val targetArtistWords = tokenizeNormalized(candidate.artist)
            if (targetTitleWords.isEmpty()) return results.firstOrNull()

            var bestScore = -1.0
            var bestTrack: Track? = null
            results.forEachIndexed { idx, track ->
                val candTitleWords = tokenizeNormalized(stripNoiseTags(track.title))
                val candArtistWords = tokenizeNormalized(track.artist)
                val titleOverlap = if (targetTitleWords.isEmpty()) 0.0 else {
                    targetTitleWords.count { it in candTitleWords }.toDouble() / targetTitleWords.size
                }
                val artistOverlap = if (targetArtistWords.isEmpty()) 0.5 else {
                    targetArtistWords.count { it in candArtistWords }.toDouble() / targetArtistWords.size
                }
                val rankBias = (10 - idx.coerceAtMost(9)) * 0.015
                val score = titleOverlap * 0.65 + artistOverlap * 0.35 + rankBias
                if (titleOverlap >= 0.34 && score > bestScore) {
                    bestScore = score
                    bestTrack = track
                }
            }
            return bestTrack
        }

        private fun stripNoiseTags(raw: String): String =
            raw.replace(Regex("""\((?:feat|ft|with|official|lyrics|audio|remaster|video)[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\[(?:official|lyrics|audio|remaster|explicit|hd|4k)[^]]*]""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()

        private fun normalizeText(raw: String): String {
            val folded = Normalizer.normalize(stripNoiseTags(raw), Normalizer.Form.NFD)
                .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            return folded.lowercase(Locale.ROOT)
                .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        private fun tokenizeNormalized(raw: String): Set<String> =
            normalizeText(raw).split(' ').filter { it.length >= 2 }.toSet()

        private fun normalizeMatchKey(title: String, artist: String): String =
            "${normalizeText(title)}::${normalizeText(artist)}"

        private class LocalLibraryIndex(
            val byExactKey: Map<String, Track>,
            val byTitleOnly: Map<String, List<Track>>,
            val byVideoId: Map<String, Track>
        ) {
            fun findMatch(candidate: MigratedTrackCandidate): Track? {
                val exact = byExactKey[normalizeMatchKey(candidate.title, candidate.artist)]
                if (exact != null) return exact
                val normTitle = normalizeText(candidate.title)
                if (normTitle.isBlank()) return null
                val titleHits = byTitleOnly[normTitle].orEmpty()
                if (titleHits.isEmpty()) return null
                val targetArtistWords = tokenizeNormalized(candidate.artist)
                if (targetArtistWords.isEmpty()) return titleHits.first()
                return titleHits.firstOrNull { tr ->
                    val hitArtistWords = tokenizeNormalized(tr.artist)
                    targetArtistWords.any { it in hitArtistWords }
                }
            }
        }

        private fun buildLocalIndex(library: List<Track>): LocalLibraryIndex {
            // Prefer Local > Hi-Res > YTM when indexing
            val ordered = library.sortedBy {
                when (it.sourceType) {
                    SourceType.LOCAL -> 0
                    SourceType.ARCHIVE_ORG -> 1
                    SourceType.NAVIDROME -> 2
                    SourceType.YTM -> 3
                    else -> 4
                }
            }
            val exactMap = HashMap<String, Track>(ordered.size)
            val titleMap = HashMap<String, MutableList<Track>>(ordered.size)
            val vidMap = HashMap<String, Track>()
            ordered.forEach { t ->
                val exactKey = normalizeMatchKey(t.title, t.artist)
                if (!exactMap.containsKey(exactKey)) exactMap[exactKey] = t
                val normT = normalizeText(t.title)
                if (normT.isNotBlank()) {
                    titleMap.getOrPut(normT) { mutableListOf() } += t
                }
                val vid = t.ytmVideoId
                if (!vid.isNullOrBlank() && !vidMap.containsKey(vid)) {
                    vidMap[vid] = t
                }
            }
            return LocalLibraryIndex(exactMap, titleMap, vidMap)
        }
    }
}
