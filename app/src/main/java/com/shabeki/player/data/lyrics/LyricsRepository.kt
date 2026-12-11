package com.shabeki.player.data.lyrics

import com.shabeki.player.data.db.CachedYtmAudioDao
import com.shabeki.player.data.db.TrackLyricsDao
import com.shabeki.player.data.db.TrackLyricsEntity
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.SHABEKI_USER_AGENT
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class LyricsRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val ytmProvider: YouTubeMusicProvider? = null,
    private val trackLyricsDao: TrackLyricsDao? = null,
    private val cachedYtmAudioDao: CachedYtmAudioDao? = null
) {
    private val cache = ConcurrentHashMap<String, LyricsResult>()
    private val inFlightLookups = ConcurrentHashMap<String, CompletableDeferred<LyricsResult>>()
    private val inFlightLock = Any()
    private val _lyricsRevision = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val lyricsRevision: SharedFlow<String> = _lyricsRevision.asSharedFlow()

    // Lyrics saved before the word-timed sources came first are looked up again once, in the
    // background, and swapped in when a source has them timed word by word.
    private val upgradeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val upgradeChecked = ConcurrentHashMap.newKeySet<String>()
    private val _lyricsUpgraded = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Track ids whose saved lyrics were just replaced by word-timed ones; read them with [getCachedLyrics]. */
    val lyricsUpgraded: SharedFlow<String> = _lyricsUpgraded.asSharedFlow()

    fun getCachedLyrics(trackId: String): LyricsResult? = cache[trackId]

    suspend fun getLyricsResultForTrack(track: Track, forceRefresh: Boolean = false): LyricsResult {
        if (!forceRefresh) {
            cache[track.id]?.let { return it }
            val existingDeferred = synchronized(inFlightLock) {
                inFlightLookups[track.id]
            }
            if (existingDeferred != null) {
                return existingDeferred.await()
            }
        }

        var ownedDeferred: CompletableDeferred<LyricsResult>? = null
        if (!forceRefresh) {
            val created = CompletableDeferred<LyricsResult>()
            val existing = synchronized(inFlightLock) {
                cache[track.id]?.let { return it }
                val prev = inFlightLookups[track.id]
                if (prev != null) prev
                else {
                    inFlightLookups[track.id] = created
                    ownedDeferred = created
                    null
                }
            }
            if (existing != null) {
                return existing.await()
            }
        }

        return try {
            val persisted = runCatching {
                withContext(Dispatchers.IO) { trackLyricsDao?.getForTrackOnce(track.id) }
            }.getOrNull()
            val savedOffsetMs = persisted?.offsetMs ?: 0L

            if (!forceRefresh && persisted != null) {
                val cachedLines = LyricsParsers.decodeLinesJson(persisted.linesJson)
                val ageMs = System.currentTimeMillis() - persisted.updatedAtMs
                val freshUnsynced = cachedLines.isNotEmpty() && !persisted.isSynced && ageMs < UNSYNCED_RETRY_WINDOW_MS
                if (persisted.isUserEdited || (persisted.isSynced && cachedLines.isNotEmpty()) || freshUnsynced) {
                    val hydrated = LyricsResult(
                        lines = cachedLines,
                        isSynced = persisted.isSynced,
                        sourceLabel = persisted.sourceLabel,
                        offsetMs = savedOffsetMs
                    )
                    cache[track.id] = hydrated
                    ownedDeferred?.complete(hydrated)
                    val lineTimedOnly = cachedLines.none { it.words.isNotEmpty() }
                    if (!persisted.isUserEdited && persisted.isSynced && lineTimedOnly &&
                        persisted.updatedAtMs < WORD_TIMING_SOURCES_SINCE_MS
                    ) {
                        scheduleWordTimingUpgrade(track, hydrated, persisted.updatedAtMs)
                    }
                    return hydrated
                }
            }

            val carryOffsetMs = if (forceRefresh && persisted?.isUserEdited == true) 0L else savedOffsetMs
            val resolved = resolveFreshLyrics(track).copy(offsetMs = carryOffsetMs)
            val result = if (resolved.lines.isNotEmpty()) {
                cache[track.id] = resolved
                persistResult(track.id, resolved, isUserEdited = false)
                _lyricsRevision.tryEmit(track.id)
                resolved
            } else if (forceRefresh && persisted != null) {
                // Keep existing lyrics when offline refresh finds nothing
                val fallback = LyricsResult(
                    lines = LyricsParsers.decodeLinesJson(persisted.linesJson),
                    isSynced = persisted.isSynced,
                    sourceLabel = persisted.sourceLabel,
                    offsetMs = savedOffsetMs
                )
                if (fallback.lines.isNotEmpty()) {
                    cache[track.id] = fallback
                    fallback
                } else resolved
            } else {
                resolved
            }
            ownedDeferred?.complete(result)
            result
        } catch (t: Throwable) {
            ownedDeferred?.completeExceptionally(t)
            throw t
        } finally {
            ownedDeferred?.let { def ->
                synchronized(inFlightLock) {
                    if (inFlightLookups[track.id] === def) {
                        inFlightLookups.remove(track.id)
                    }
                }
            }
        }
    }

    suspend fun getLyricsForTrack(track: Track): List<LyricLine> =
        getLyricsResultForTrack(track).lines

    suspend fun saveOffset(track: Track, currentResult: LyricsResult?, offsetMs: Long) {
        val clamped = offsetMs.coerceIn(-10_000L, 10_000L)
        val cur = cache[track.id] ?: currentResult
        if (cur != null) {
            cache[track.id] = cur.copy(offsetMs = clamped)
        }
        _lyricsRevision.tryEmit(track.id)
        withContext(Dispatchers.IO) {
            val dao = trackLyricsDao ?: return@withContext
            val now = System.currentTimeMillis()
            val existing = runCatching { dao.getForTrackOnce(track.id) }.getOrNull()
            if (existing != null) {
                dao.updateOffset(track.id, clamped, now)
            } else if (cur != null && cur.lines.isNotEmpty()) {
                dao.upsert(
                    TrackLyricsEntity(
                        trackId = track.id,
                        sourceLabel = cur.sourceLabel,
                        isSynced = cur.isSynced,
                        linesJson = LyricsParsers.encodeLinesJson(cur.lines),
                        offsetMs = clamped,
                        isUserEdited = false,
                        updatedAtMs = now
                    )
                )
            }
        }
    }

    suspend fun saveUserEditedLyrics(
        track: Track,
        lines: List<LyricLine>,
        offsetMs: Long = 0L
    ): LyricsResult {
        val normalized = normalizeEditedLines(lines)
        val result = LyricsResult(
            lines = normalized,
            isSynced = normalized.any { it.timeMs >= 0L },
            sourceLabel = "Edited",
            offsetMs = offsetMs.coerceIn(-10_000L, 10_000L)
        )
        cache[track.id] = result
        persistResult(track.id, result, isUserEdited = true)
        _lyricsRevision.tryEmit(track.id)
        return result
    }

    suspend fun clearUserOverrideAndRefresh(track: Track): LyricsResult {
        cache.remove(track.id)
        withContext(Dispatchers.IO) {
            runCatching { trackLyricsDao?.deleteForTrack(track.id) }
        }
        return getLyricsResultForTrack(track, forceRefresh = true)
    }

    private fun normalizeEditedLines(lines: List<LyricLine>): List<LyricLine> {
        val cleaned = lines.mapNotNull { line ->
            val txt = line.text.trim()
            if (txt.isEmpty()) null else line.copy(text = txt)
        }
        if (cleaned.none { it.timeMs >= 0L }) return cleaned
        val sorted = cleaned.sortedBy { if (it.timeMs >= 0L) it.timeMs else Long.MAX_VALUE }
        return sorted.mapIndexed { idx, line ->
            if (line.timeMs < 0L) {
                line
            } else if (line.endTimeMs > line.timeMs) {
                line
            } else {
                val nextStart = sorted.getOrNull(idx + 1)?.timeMs ?: -1L
                val inferredEnd = if (nextStart > line.timeMs) nextStart else line.timeMs + 3500L
                line.copy(endTimeMs = inferredEnd)
            }
        }
    }

    /**
     * Looks [track] up again once, away from the caller, for lyrics timed word by word. They replace
     * [current] only if nobody has edited, re-timed or replaced the saved lyrics meanwhile; otherwise,
     * or if no source has them, the saved lyrics stay and are marked as checked.
     */
    private fun scheduleWordTimingUpgrade(track: Track, current: LyricsResult, savedAtMs: Long) {
        if (!upgradeChecked.add(track.id)) return
        upgradeScope.launch {
            val fresh = runCatching { resolveFreshLyrics(track) }.getOrNull() ?: return@launch
            // Nothing found, most likely offline: keep what is saved and try again another day.
            if (fresh.lines.isEmpty()) return@launch
            val latest = runCatching { trackLyricsDao?.getForTrackOnce(track.id) }.getOrNull() ?: return@launch
            if (latest.isUserEdited || latest.updatedAtMs != savedAtMs) return@launch
            val wordTimed = fresh.isSynced && fresh.lines.any { it.words.isNotEmpty() }
            // An offset was set against the old source's timing, so it only carries over within a source.
            val kept = if (wordTimed) {
                fresh.copy(offsetMs = if (fresh.sourceLabel == current.sourceLabel) current.offsetMs else 0L)
            } else {
                current
            }
            if (wordTimed) cache[track.id] = kept
            persistResult(track.id, kept, isUserEdited = false)
            if (wordTimed) {
                _lyricsRevision.tryEmit(track.id)
                _lyricsUpgraded.tryEmit(track.id)
            }
        }
    }

    private suspend fun persistResult(trackId: String, result: LyricsResult, isUserEdited: Boolean) {
        val dao = trackLyricsDao ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                dao.upsert(
                    TrackLyricsEntity(
                        trackId = trackId,
                        sourceLabel = result.sourceLabel,
                        isSynced = result.isSynced,
                        linesJson = LyricsParsers.encodeLinesJson(result.lines),
                        offsetMs = result.offsetMs,
                        isUserEdited = isUserEdited,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun resolveFreshLyrics(track: Track): LyricsResult = withContext(Dispatchers.IO) {
        // 1. Local sidecar (.ttml first for word-level timing, then .lrc)
        readLocalSidecar(track.localFilePath)?.let { return@withContext it }

        // 2. Embedded metadata inside local audio file or offline cached YTM audio file
        val localFile = track.localFilePath?.let(::File)?.takeIf { it.exists() }
            ?: track.ytmVideoId?.takeIf { it.isNotBlank() }?.let { vid ->
                cachedYtmAudioDao?.getByVideoId(vid)?.localFilePath?.let(::File)?.takeIf { it.exists() }
            }
        if (localFile != null) {
            val embedded = EmbeddedLyricsExtractor.extractFromFile(localFile)
            if (embedded != null && embedded.lines.isNotEmpty() && embedded.isSynced) {
                return@withContext embedded
            }
            if (embedded != null && embedded.lines.isNotEmpty()) {
                // Keep embedded plain text as fallback, but try remote providers for synced timestamps.
                return@withContext resolveRemoteWaterfall(track, fallbackPlain = embedded)
            }
        }

        // Skip remote guessing for live streams without track duration
        if (track.sourceType == SourceType.RADIO && track.durationMs <= 0L) {
            return@withContext LyricsResult()
        }

        resolveRemoteWaterfall(track, fallbackPlain = null)
    }

    private suspend fun resolveRemoteWaterfall(
        track: Track,
        fallbackPlain: LyricsResult?
    ): LyricsResult {
        var bestPlain = fallbackPlain

        fun acceptCandidate(candidate: LyricsResult?): LyricsResult? {
            if (candidate == null || candidate.lines.isEmpty()) return null
            if (candidate.isSynced) return candidate
            if (bestPlain == null) bestPlain = candidate
            return null
        }

        val cleanArtist = cleanArtistForLookup(track.artist)
        val cleanTitle = cleanTitleForLookup(track.title)
        if (cleanTitle.isBlank()) return bestPlain ?: LyricsResult()

        // Steps A-D are asked at once. Lyrics timed word by word win, so the card can ink each word as
        // it is sung: Unison matched on this very recording first, then YouLyPlus, Unison matched on
        // title and artist, and BetterLyrics. Failing those, LRCLIB's line timing comes first, as it
        // always has, then the others' line timing.
        val videoId = track.ytmVideoId?.takeIf { it.isNotBlank() }
        val (unisonByVideo, youLyPlus, unisonBySong, betterLyrics, lrcLib) = coroutineScope {
            listOf(
                async { videoId?.let { fetchFromUnisonByVideo(it) } },
                async { fetchFromYouLyPlus(cleanTitle, cleanArtist, track.album, track.durationMs, videoId) },
                async { fetchFromUnisonBySong(cleanTitle, cleanArtist) },
                async { fetchFromBetterLyrics(cleanTitle, cleanArtist, track.album, track.durationMs) },
                async { fetchFromLrcLib(cleanTitle, cleanArtist, track.album, track.durationMs) }
            ).awaitAll()
        }
        pickWordTimedOrSynced(
            wordTimedOrder = listOf(unisonByVideo, youLyPlus, unisonBySong, betterLyrics),
            syncedOrder = listOf(lrcLib, unisonByVideo, youLyPlus, unisonBySong, betterLyrics)
        )?.let { return it }
        listOf(lrcLib, unisonByVideo, youLyPlus, unisonBySong, betterLyrics).forEach { acceptCandidate(it) }

        // Step E: SimpMusic API (RichSync / synced LRC indexed by YTM video ID)
        if (videoId != null) {
            acceptCandidate(fetchFromSimpMusic(videoId))?.let { return it }

            // Step F: YouTube TimedText captions (manual/auto captions for YT Music videos)
            acceptCandidate(fetchFromYouTubeCaptions(videoId))?.let { return it }
        }

        return bestPlain ?: LyricsResult()
    }

    private fun readLocalSidecar(localFilePath: String?): LyricsResult? {
        if (localFilePath.isNullOrBlank()) return null
        val audioFile = File(localFilePath)
        val parent = audioFile.parentFile ?: return null
        val baseName = audioFile.nameWithoutExtension

        val ttmlFile = File(parent, "$baseName.ttml")
        if (ttmlFile.exists()) {
            val lines = runCatching { LyricsParsers.parseTtml(ttmlFile.readText()) }.getOrNull().orEmpty()
            if (lines.isNotEmpty()) {
                return LyricsResult(lines = lines, isSynced = true, sourceLabel = "Sidecar .ttml")
            }
        }

        val lrcFile = File(parent, "$baseName.lrc")
        if (lrcFile.exists()) {
            val raw = runCatching { lrcFile.readText() }.getOrNull().orEmpty()
            val (lines, synced) = LyricsParsers.parseAutoDetect(raw)
            if (lines.isNotEmpty()) {
                return LyricsResult(lines = lines, isSynced = synced, sourceLabel = "Sidecar .lrc")
            }
        }
        return null
    }

    private fun fetchFromBetterLyrics(
        cleanTitle: String,
        cleanArtist: String,
        album: String,
        durationMs: Long
    ): LyricsResult? = runCatching {
        val durSec = (durationMs / 1000L).coerceAtLeast(0L)
        val url = buildString {
            append("https://lyrics-api.boidu.dev/getLyrics?")
            append("s=").append(enc(cleanTitle))
            if (cleanArtist.isNotBlank()) append("&a=").append(enc(cleanArtist))
            if (album.isNotBlank()) append("&al=").append(enc(album))
            if (durSec > 0L) append("&d=").append(durSec)
        }
        executeGet(url)?.let { body -> parseBetterLyricsResponse(body) }
    }.getOrNull()

    private fun fetchFromLrcLib(
        cleanTitle: String,
        cleanArtist: String,
        album: String,
        durationMs: Long
    ): LyricsResult? {
        val durSec = (durationMs / 1000L).coerceAtLeast(1L)
        val exactUrl = buildString {
            append("https://lrclib.net/api/get?")
            append("artist_name=").append(enc(cleanArtist))
            append("&track_name=").append(enc(cleanTitle))
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (durationMs > 0L) append("&duration=").append(durSec)
        }

        var plainCandidate: LyricsResult? = null
        executeGet(exactUrl)?.let { body ->
            runCatching { parseLrcLibJson(JSONObject(body)) }.getOrNull()?.let { res ->
                if (res.isSynced && res.lines.isNotEmpty()) return res
                if (res.lines.isNotEmpty()) plainCandidate = res
            }
        }

        // Fallback to LRCLIB fuzzy search when exact duration/album differs slightly
        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = "https://lrclib.net/api/search?q=${enc(query)}"
        executeGet(searchUrl)?.let { body ->
            runCatching {
                val arr = JSONArray(body)
                val best = pickBestLrcLibCandidate(arr, if (durationMs > 0L) durSec else -1L, cleanTitle, cleanArtist)
                best?.let { parseLrcLibJson(it) }
            }.getOrNull()?.let { res ->
                if (res.isSynced && res.lines.isNotEmpty()) return res
                if (res.lines.isNotEmpty() && plainCandidate == null) plainCandidate = res
            }
        }
        return plainCandidate
    }

    /** Unison's lyrics for this exact YouTube recording, so their timing fits what is playing. */
    private fun fetchFromUnisonByVideo(videoId: String): LyricsResult? =
        fetchFromUnisonUrl("https://unison.betterlyrics.org/lyrics?v=${enc(videoId)}")

    private fun fetchFromUnisonBySong(cleanTitle: String, cleanArtist: String): LyricsResult? =
        fetchFromUnisonUrl(
            buildString {
                append("https://unison.betterlyrics.org/lyrics?")
                append("song=").append(enc(cleanTitle))
                if (cleanArtist.isNotBlank()) append("&artist=").append(enc(cleanArtist))
            }
        )

    private fun fetchFromUnisonUrl(url: String): LyricsResult? = runCatching {
        executeGet(url)?.let { body -> parseUnisonResponse(body) }?.takeIf { it.lines.isNotEmpty() }
    }.getOrNull()

    private fun fetchFromYouLyPlus(
        cleanTitle: String,
        cleanArtist: String,
        album: String,
        durationMs: Long,
        videoId: String?
    ): LyricsResult? = runCatching {
        val durSec = (durationMs / 1000L).coerceAtLeast(0L)
        // binimum answers; prjktla has been failing at its origin (HTTP 530), so it is asked second.
        val hosts = listOf(
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.my.id"
        )
        for (host in hosts) {
            val url = buildString {
                append(host).append("/v2/lyrics/get?")
                append("title=").append(enc(cleanTitle))
                if (cleanArtist.isNotBlank()) append("&artist=").append(enc(cleanArtist))
                if (album.isNotBlank()) append("&album=").append(enc(album))
                if (durSec > 0L) append("&duration=").append(durSec)
                if (!videoId.isNullOrBlank()) append("&id=").append(enc(videoId))
            }
            val body = executeGet(url) ?: continue
            val parsed = parseYouLyPlusResponse(body)
            if (parsed != null && parsed.lines.isNotEmpty()) return@runCatching parsed
        }
        null
    }.getOrNull()

    private fun fetchFromSimpMusic(videoId: String): LyricsResult? = runCatching {
        val hosts = listOf(
            "https://api-lyrics.simpmusic.org/v1/",
            "https://musicfy-yt-music-server.onrender.com/v1/"
        )
        for (host in hosts) {
            val body = executeGet("$host${enc(videoId)}", userAgent = "SimpMusicLyrics/1.0") ?: continue
            val parsed = parseSimpMusicResponse(body)
            if (parsed != null && parsed.lines.isNotEmpty()) return@runCatching parsed
        }
        null
    }.getOrNull()

    private suspend fun fetchFromYouTubeCaptions(videoId: String): LyricsResult? {
        val provider = ytmProvider ?: return null
        val (payload, isJson3) = provider.fetchCaptionsForVideo(videoId) ?: return null
        val lines = if (isJson3) {
            LyricsParsers.parseYouTubeCaptionsJson3(payload)
        } else {
            LyricsParsers.parseYouTubeCaptionsXml(payload)
        }
        return if (lines.isNotEmpty()) {
            LyricsResult(lines = lines, isSynced = true, sourceLabel = "YouTube Captions")
        } else {
            null
        }
    }

    private fun executeGet(url: String, userAgent: String = SHABEKI_USER_AGENT): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val UNSYNCED_RETRY_WINDOW_MS = 24L * 60L * 60L * 1000L

        /**
         * When word-timed sources started coming first (11 Dec 2026, 18:30 IST). Line-timed lyrics
         * saved before then are looked up again once for word timing.
         */
        private const val WORD_TIMING_SOURCES_SINCE_MS = 1_796_994_000_000L

        /**
         * The first candidate in [wordTimedOrder] timed word by word, else the first synced one in
         * [syncedOrder], else null.
         */
        internal fun pickWordTimedOrSynced(
            wordTimedOrder: List<LyricsResult?>,
            syncedOrder: List<LyricsResult?>
        ): LyricsResult? {
            wordTimedOrder.firstOrNull { c ->
                c != null && c.isSynced && c.lines.any { it.words.isNotEmpty() }
            }?.let { return it }
            return syncedOrder.firstOrNull { c -> c != null && c.isSynced && c.lines.isNotEmpty() }
        }

        private val TITLE_SUFFIX_NOISE = Regex(
            """\s*[\(\[](?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|lyrics?|audio|hd|4k|explicit|clean|[^\]\)]*\bremaster(?:ed)?\b[^\]\)]*)[\)\]]""",
            RegexOption.IGNORE_CASE
        )
        private val TOPIC_SUFFIX = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)
        private val FEAT_SUFFIX = Regex("""\s+(?:feat\.|ft\.|featuring)\b.*$""", RegexOption.IGNORE_CASE)

        fun parseLrc(lrcContent: String): List<LyricLine> = LyricsParsers.parseLrc(lrcContent)

        fun parseTtml(ttmlXml: String): List<LyricLine> = LyricsParsers.parseTtml(ttmlXml)

        fun cleanTitleForLookup(raw: String): String {
            var cleaned = TITLE_SUFFIX_NOISE.replace(raw, "").trim()
            cleaned = cleaned.substringBefore(" feat.").substringBefore(" ft.").trim()
            return cleaned.ifBlank { raw.substringBefore("(").trim() }
        }

        fun cleanArtistForLookup(raw: String): String {
            val stripped = TOPIC_SUFFIX.replace(raw.trim(), "").trim()
            val base = FEAT_SUFFIX.replace(stripped.substringBefore("·").substringBefore(","), "").trim()
            return base.ifBlank { stripped.ifBlank { raw.trim() } }
        }

        fun pickBestLrcLibCandidate(
            candidates: JSONArray,
            targetDurationSec: Long,
            cleanTitle: String,
            cleanArtist: String
        ): JSONObject? {
            var bestObj: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            val normTitle = cleanTitle.lowercase().trim()
            val normArtist = cleanArtist.lowercase().trim()

            for (i in 0 until candidates.length()) {
                val obj = candidates.optJSONObject(i) ?: continue
                val synced = obj.optString("syncedLyrics")
                val plain = obj.optString("plainLyrics")
                if (synced.isBlank() && plain.isBlank()) continue

                val candDur = obj.optDouble("duration", -1.0).toLong()
                if (targetDurationSec > 0L && candDur > 0L && abs(candDur - targetDurationSec) > 15L) {
                    continue
                }

                var score = if (synced.isNotBlank()) 100 else 10
                if (targetDurationSec > 0L && candDur > 0L) {
                    score -= (abs(candDur - targetDurationSec) * 3L).toInt()
                }
                val candTitle = obj.optString("trackName").ifBlank { obj.optString("name") }.lowercase().trim()
                val candArtist = obj.optString("artistName").lowercase().trim()
                if (normTitle.isNotEmpty() && (candTitle == normTitle || candTitle.contains(normTitle))) score += 25
                if (normArtist.isNotEmpty() && (candArtist == normArtist || candArtist.contains(normArtist))) score += 20

                if (score > bestScore) {
                    bestScore = score
                    bestObj = obj
                }
            }
            return bestObj
        }

        fun parseLrcLibJson(json: JSONObject): LyricsResult {
            val synced = json.optString("syncedLyrics")
            if (synced.isNotBlank()) {
                val parsedSynced = LyricsParsers.parseLrc(synced)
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

        fun parseBetterLyricsResponse(body: String): LyricsResult? {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("<")) {
                val ttml = LyricsParsers.parseTtml(trimmed)
                return if (ttml.isNotEmpty()) {
                    LyricsResult(lines = ttml, isSynced = true, sourceLabel = "Apple Music")
                } else null
            }
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            val raw = obj.optString("ttml").ifBlank { obj.optString("lyrics") }
            if (raw.isBlank()) return null
            val (lines, isSynced) = LyricsParsers.parseAutoDetect(raw)
            return if (lines.isNotEmpty()) {
                LyricsResult(lines = lines, isSynced = isSynced, sourceLabel = "Apple Music")
            } else null
        }

        fun parseUnisonResponse(body: String): LyricsResult? {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("<")) {
                val lines = LyricsParsers.parseTtml(trimmed)
                return if (lines.isNotEmpty()) LyricsResult(lines = lines, isSynced = true, sourceLabel = "Unison") else null
            }
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            if (!obj.optBoolean("success", true)) return null
            // Unison now answers {"success": true, "data": {"lyrics": "<tt …>", "format": "ttml", …}}.
            val lyricsObj = obj.optJSONObject("lyrics") ?: obj.optJSONObject("data") ?: obj
            val raw = lyricsObj.optString("ttmlContent")
                .ifBlank { lyricsObj.optString("ttml") }
                .ifBlank { lyricsObj.optString("lyrics") }
                .ifBlank { obj.optString("lyrics") }
            if (raw.isBlank()) return null
            val (lines, isSynced) = LyricsParsers.parseAutoDetect(raw)
            return if (lines.isNotEmpty()) {
                LyricsResult(lines = lines, isSynced = isSynced, sourceLabel = "Unison")
            } else null
        }

        fun parseYouLyPlusResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null

            val rawTtml = obj.optString("ttml").ifBlank { obj.optString("ttmlContent") }
            if (rawTtml.isNotBlank()) {
                val ttml = LyricsParsers.parseTtml(rawTtml)
                if (ttml.isNotEmpty()) return LyricsResult(lines = ttml, isSynced = true, sourceLabel = "YouLyPlus")
            }

            val rawLrc = obj.optString("lrc").ifBlank { obj.optString("syncedLyrics") }
            if (rawLrc.isNotBlank()) {
                val lrc = LyricsParsers.parseLrc(rawLrc)
                if (lrc.isNotEmpty()) return LyricsResult(lines = lrc, isSynced = true, sourceLabel = "YouLyPlus")
            }

            val arr = obj.optJSONArray("lyrics") ?: return null
            val lines = mutableListOf<LyricLine>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val startMs = item.optLong("time", -1L)
                val durMs = item.optLong("duration", 0L).coerceAtLeast(0L)
                val text = item.optString("text").trim()
                val syllabusArr = item.optJSONArray("syllabus")
                val words = if (syllabusArr != null && syllabusArr.length() > 0) {
                    buildList(syllabusArr.length()) {
                        for (j in 0 until syllabusArr.length()) {
                            val syl = syllabusArr.optJSONObject(j) ?: continue
                            val sTime = syl.optLong("time", -1L)
                            val sDur = syl.optLong("duration", 250L).coerceAtLeast(0L)
                            val sText = syl.optString("text")
                            if (sTime >= 0L && sText.isNotEmpty()) {
                                add(LyricWord(startMs = sTime, endMs = sTime + sDur, text = sText))
                            }
                        }
                    }
                } else emptyList()

                val resolvedText = text.ifBlank { words.joinToString("") { it.text }.trim() }
                if (resolvedText.isEmpty()) continue
                val elObj = item.optJSONObject("element")
                val agent = elObj?.optString("singer")?.ifBlank { null }
                val isBg = elObj?.optBoolean("isBackground", false) == true
                lines += LyricLine(
                    timeMs = startMs,
                    text = resolvedText,
                    endTimeMs = if (startMs >= 0L && durMs > 0L) startMs + durMs else -1L,
                    words = words,
                    agent = agent,
                    isBackground = isBg
                )
            }
            if (lines.isEmpty()) return null
            val hasTimestamps = lines.any { it.timeMs >= 0L }
            return LyricsResult(lines = lines, isSynced = hasTimestamps, sourceLabel = "YouLyPlus")
        }

        fun parseSimpMusicResponse(body: String): LyricsResult? {
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val dataArr = obj.optJSONArray("data") ?: return null
            var plainCandidate: LyricsResult? = null

            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val richSync = item.optString("richSyncLyrics")
                if (richSync.isNotBlank() && richSync != "null") {
                    val parsed = LyricsParsers.parseAutoDetect(richSync)
                    if (parsed.first.isNotEmpty() && parsed.second) {
                        return LyricsResult(lines = parsed.first, isSynced = true, sourceLabel = "SimpMusic")
                    }
                }
                val synced = item.optString("syncedLyrics")
                if (synced.isNotBlank() && synced != "null") {
                    val lrc = LyricsParsers.parseLrc(synced)
                    if (lrc.isNotEmpty()) {
                        return LyricsResult(lines = lrc, isSynced = true, sourceLabel = "SimpMusic")
                    }
                }
                val plain = item.optString("plainLyrics")
                if (plain.isNotBlank() && plain != "null" && plainCandidate == null) {
                    val lines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        .map { LyricLine(timeMs = -1L, text = it) }
                    if (lines.isNotEmpty()) {
                        plainCandidate = LyricsResult(lines = lines, isSynced = false, sourceLabel = "SimpMusic")
                    }
                }
            }
            return plainCandidate
        }
    }
}
