package com.shabeki.player.data.source

import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.RankedHotItem
import com.shabeki.player.data.model.SkipSignal
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.random.Random

/**
 * Pure JVM on-device recommendation & negative-feedback engine modeled after Mochy's hybrid pipeline:
 *  - Early-skip recording (`>= 300 ms` played, `< 30 s` and `< duration / 2` on `>= 40 s` tracks, capped at 200 skips)
 *  - 14-day artist muting when an artist is skipped `>= 3` times
 *  - 90-day exponential decay (`exp(-days / 14.0)`) + `+1.5` favorite artist boost
 *  - Efraimidis-Spirakis weighted sampling without replacement (`ln(u) / max(score, 1e-6)`)
 *  - ~25% familiar / ~75% discovery shelf mixing with deduplication & per-artist repetition caps
 */
object RecommendationEngine {

    const val MAX_SKIP_SIGNALS = 200
    const val MIN_SKIP_LISTEN_MS = 300L
    const val LONG_TRACK_MIN_MS = 40_000L
    const val EARLY_SKIP_MAX_MS = 30_000L
    const val SKIP_WINDOW_DAYS = 14L
    const val ARTIST_MUTE_SKIP_THRESHOLD = 3
    const val PLAY_DECAY_CUTOFF_DAYS = 90.0
    const val PLAY_DECAY_TAU_DAYS = 14.0
    const val FAVORITE_ARTIST_BOOST = 1.5
    const val SEED_ARTIST_POOL_LIMIT = 14
    const val SAMPLED_ARTIST_COUNT = 8
    const val RECENT_SEED_SONG_WINDOW_DAYS = 30L
    const val RECENT_SEED_SONG_LIMIT = 14

    data class SeedArtist(
        val name: String,
        val normalizedName: String,
        val score: Double,
        val artistBrowseId: String? = null
    )

    data class TasteProfile(
        val sampledArtists: List<SeedArtist>,
        val recentSeedSongs: List<Track>,
        val excludedTrackIds: Set<String>,
        val mutedArtists: Set<String>,
        val knownTracks: List<Track>,
        val knownTrackKeys: Set<String>
    )

    /**
     * Returns true when leaving a track counts as an intentional early skip signal.
     */
    fun shouldRecordSkip(playedMs: Long, trackDurationMs: Long): Boolean {
        if (playedMs < MIN_SKIP_LISTEN_MS) return false
        if (trackDurationMs > 0L && trackDurationMs < LONG_TRACK_MIN_MS) return false
        return playedMs < EARLY_SKIP_MAX_MS &&
            (trackDurationMs <= 0L || playedMs < trackDurationMs / 2L)
    }

    /**
     * Appends a new skip signal into a bounded newest-last deque (max [MAX_SKIP_SIGNALS] items).
     */
    fun appendSkipSignal(current: List<SkipSignal>, newSignal: SkipSignal): List<SkipSignal> {
        val next = current + newSignal
        return if (next.size <= MAX_SKIP_SIGNALS) next else next.takeLast(MAX_SKIP_SIGNALS)
    }

    /**
     * Splits credit lines into normalized artist tokens while discarding generic placeholders.
     */
    fun parseArtists(rawArtist: String): List<String> {
        val cleaned = rawArtist.trim()
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned.split(ARTIST_SPLIT_REGEX)
            .map { it.trim() }
            .filter { token ->
                token.length >= 2 &&
                    !token.equals("Unknown Artist", ignoreCase = true) &&
                    !token.equals("YouTube Music", ignoreCase = true) &&
                    !token.equals("Archive Artist", ignoreCase = true)
            }
        return if (parts.isNotEmpty()) parts.distinctBy { it.lowercase() } else listOf(cleaned)
    }

    fun normalizeArtistKey(artist: String): String =
        artist.trim().lowercase()

    fun normalizeTrackKey(title: String, artist: String): String =
        "${title.trim().lowercase()}|${artist.trim().lowercase()}"

    /**
     * Computes artist affinities, muted artists, sampled artist seeds, and recent seed tracks
     * purely on-device from logs, favorites, local/library tracks, skips, and blocklist.
     */
    fun buildTasteProfile(
        logs: List<ListeningLogEntry>,
        favoriteTracks: List<Track>,
        knownLibraryTracks: List<Track>,
        tastePreferences: TastePreferences,
        skipSignals: List<SkipSignal>,
        notRecommendedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): TasteProfile {
        val skipCutoffMs = nowMs - SKIP_WINDOW_DAYS * MS_PER_DAY
        val recentSkips = skipSignals.filter { it.timestampMs >= skipCutoffMs }

        val excludedTrackIds = HashSet<String>(notRecommendedIds.size + recentSkips.size).apply {
            addAll(notRecommendedIds)
            recentSkips.forEach { add(it.trackId) }
        }

        val skipCountsByArtist = HashMap<String, Int>()
        recentSkips.forEach { sig ->
            parseArtists(sig.artist).forEach { artist ->
                val key = normalizeArtistKey(artist)
                skipCountsByArtist[key] = (skipCountsByArtist[key] ?: 0) + 1
            }
        }
        val mutedArtists = skipCountsByArtist
            .filterValues { it >= ARTIST_MUTE_SKIP_THRESHOLD }
            .keys
            .toSet()

        val displayNames = HashMap<String, String>()
        val browseIdByArtist = HashMap<String, String>()
        knownLibraryTracks.forEach { t ->
            val bId = t.artistBrowseId
            parseArtists(t.artist).forEach { artist ->
                val key = normalizeArtistKey(artist)
                displayNames.putIfAbsent(key, artist)
                if (!bId.isNullOrBlank()) browseIdByArtist.putIfAbsent(key, bId)
            }
        }

        val scores = HashMap<String, Double>()
        logs.asSequence()
            .filter { it.sourceType != SourceType.AUDIOBOOK && it.trackId !in notRecommendedIds }
            .forEach { entry ->
                val elapsedMs = (nowMs - entry.playedAtMs).coerceAtLeast(0L)
                val days = elapsedMs.toDouble() / MS_PER_DAY.toDouble()
                if (days <= PLAY_DECAY_CUTOFF_DAYS) {
                    val durationFactor = when {
                        entry.durationPlayedMs <= 0L -> 0.5
                        entry.durationPlayedMs < 15_000L -> 0.35
                        else -> 1.0
                    }
                    val weight = exp(-days / PLAY_DECAY_TAU_DAYS) * durationFactor
                    parseArtists(entry.artist).forEach { artist ->
                        val key = normalizeArtistKey(artist)
                        displayNames.putIfAbsent(key, artist)
                        scores[key] = (scores[key] ?: 0.0) + weight
                    }
                }
            }

        favoriteTracks.take(50).forEach { fav ->
            if (fav.sourceType == SourceType.AUDIOBOOK || fav.id in notRecommendedIds) return@forEach
            val bId = fav.artistBrowseId
            parseArtists(fav.artist).forEach { artist ->
                val key = normalizeArtistKey(artist)
                displayNames.putIfAbsent(key, artist)
                if (!bId.isNullOrBlank()) browseIdByArtist.putIfAbsent(key, bId)
                scores[key] = (scores[key] ?: 0.0) + FAVORITE_ARTIST_BOOST
            }
        }

        val topPool = scores.entries
            .asSequence()
            .filter { (key, score) -> key !in mutedArtists && score > 0.0 }
            .sortedByDescending { it.value }
            .take(SEED_ARTIST_POOL_LIMIT)
            .map { (key, score) ->
                SeedArtist(
                    name = displayNames[key] ?: key,
                    normalizedName = key,
                    score = score,
                    artistBrowseId = browseIdByArtist[key]
                )
            }
            .toList()

        val sampledArtists = if (topPool.size <= SAMPLED_ARTIST_COUNT) {
            weightedSampleWithoutReplacement(topPool, topPool.size, random)
        } else {
            weightedSampleWithoutReplacement(topPool, SAMPLED_ARTIST_COUNT, random)
        }

        val knownById = knownLibraryTracks.associateBy { it.id }
        val knownByPair = knownLibraryTracks.associateBy { normalizeTrackKey(it.title, it.artist) }
        val songCutoffMs = nowMs - RECENT_SEED_SONG_WINDOW_DAYS * MS_PER_DAY
        val seedSongs = buildList {
            val seenSeedIds = HashSet<String>()
            val recentPlayLogs = logs
                .asSequence()
                .filter { it.sourceType != SourceType.AUDIOBOOK && it.playedAtMs >= songCutoffMs }
                .ifEmpty { logs.asSequence().filter { it.sourceType != SourceType.AUDIOBOOK } }

            for (log in recentPlayLogs) {
                if (log.trackId in excludedTrackIds) continue
                val artists = parseArtists(log.artist)
                if (artists.any { normalizeArtistKey(it) in mutedArtists }) continue
                val resolved = knownById[log.trackId]
                    ?: knownByPair[normalizeTrackKey(log.title, log.artist)]
                    ?: if (log.sourceType == SourceType.YTM) {
                        Track(
                            id = log.trackId,
                            title = log.title,
                            artist = log.artist,
                            album = log.album,
                            catalogNumber = log.catalogNumber,
                            sideCode = "S",
                            durationMs = log.durationPlayedMs.coerceAtLeast(180_000L),
                            sourceType = SourceType.YTM,
                            mediaUri = "ytm://${log.trackId.removePrefix("ytm_")}",
                            ytmVideoId = log.trackId.removePrefix("ytm_").takeIf { it.isNotBlank() }
                        )
                    } else null
                if (resolved != null && seenSeedIds.add(resolved.id)) {
                    add(resolved)
                }
                if (size >= RECENT_SEED_SONG_LIMIT) break
            }

            if (isEmpty()) {
                for (fav in favoriteTracks) {
                    if (fav.sourceType == SourceType.AUDIOBOOK || fav.id in excludedTrackIds) continue
                    val artists = parseArtists(fav.artist)
                    if (artists.any { normalizeArtistKey(it) in mutedArtists }) continue
                    if (seenSeedIds.add(fav.id)) add(fav)
                    if (size >= RECENT_SEED_SONG_LIMIT) break
                }
            }
        }

        // Only inject taste-selected genre hints as artist/query seeds if user has empty history
        val combinedKnown = (favoriteTracks + seedSongs + knownLibraryTracks)
            .asSequence()
            .filter { it.sourceType != SourceType.AUDIOBOOK && it.id !in excludedTrackIds }
            .filter { t -> parseArtists(t.artist).none { normalizeArtistKey(it) in mutedArtists } }
            .distinctBy { it.id }
            .toList()
        val knownKeys = combinedKnown.mapTo(HashSet()) { normalizeTrackKey(it.title, it.artist) }

        return TasteProfile(
            sampledArtists = sampledArtists,
            recentSeedSongs = seedSongs,
            excludedTrackIds = excludedTrackIds,
            mutedArtists = mutedArtists,
            knownTracks = combinedKnown,
            knownTrackKeys = knownKeys
        )
    }

    /**
     * Efraimidis-Spirakis weighted sampling without replacement: `key = ln(u) / max(score, 1e-6)`.
     */
    fun weightedSampleWithoutReplacement(
        candidates: List<SeedArtist>,
        count: Int,
        random: Random = Random.Default
    ): List<SeedArtist> {
        if (candidates.isEmpty() || count <= 0) return emptyList()
        return candidates
            .map { item ->
                val u = random.nextDouble(1e-9, 1.0)
                val weight = max(item.score, 1e-6)
                val key = ln(u) / weight
                key to item
            }
            .sortedByDescending { it.first }
            .take(count)
            .map { it.second }
    }

    /**
     * Filters candidates by skips, blocklist, muted artists, spoken-word titles, and blends
     * `~25%` known library/favorite tracks with `~75%` fresh discovery items while capping
     * artist repetition (`maxPerArtist`).
     */
    fun mixAndFilterCandidates(
        discoveryCandidates: List<Track>,
        profile: TasteProfile,
        limit: Int = 16,
        knownRatioFraction: Int = 4,
        maxPerArtist: Int = 2,
        random: Random = Random.Default
    ): List<Track> {
        if (limit <= 0) return emptyList()

        fun isTrackEligible(t: Track): Boolean {
            if (t.sourceType == SourceType.AUDIOBOOK) return false
            if (t.id in profile.excludedTrackIds) return false
            if (!t.ytmVideoId.isNullOrBlank() && "ytm_${t.ytmVideoId}" in profile.excludedTrackIds) return false
            if (t.sourceType == SourceType.ARCHIVE_ORG &&
                ArchiveOrgProvider.isSpokenOrNonMusic(
                    collections = emptyList(),
                    subjects = emptyList(),
                    title = t.title,
                    creator = t.artist,
                    description = t.linerNote
                )
            ) return false
            val artists = parseArtists(t.artist)
            return artists.none { normalizeArtistKey(it) in profile.mutedArtists }
        }

        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        val artistCounts = HashMap<String, Int>()
        val out = mutableListOf<Track>()

        fun tryAdd(track: Track): Boolean {
            if (!isTrackEligible(track)) return false
            val key = normalizeTrackKey(track.title, track.artist)
            if (track.id in seenIds || key in seenKeys) return false
            val primaryArtist = parseArtists(track.artist).firstOrNull()?.let(::normalizeArtistKey)
                ?: normalizeArtistKey(track.artist)
            if (primaryArtist.isNotEmpty() && (artistCounts[primaryArtist] ?: 0) >= maxPerArtist) {
                return false
            }
            seenIds += track.id
            seenKeys += key
            if (primaryArtist.isNotEmpty()) {
                artistCounts[primaryArtist] = (artistCounts[primaryArtist] ?: 0) + 1
            }
            out += track
            return true
        }

        val discoveryPool = discoveryCandidates
            .filter { normalizeTrackKey(it.title, it.artist) !in profile.knownTrackKeys }
            .ifEmpty { discoveryCandidates }
        val knownTarget = max(1, limit / knownRatioFraction).coerceAtMost(profile.knownTracks.size)
        val discoveryTarget = (limit - knownTarget).coerceAtLeast(1)

        val shuffledDiscovery = discoveryPool.shuffled(random)
        for (track in shuffledDiscovery) {
            if (out.size >= discoveryTarget) break
            tryAdd(track)
        }

        val shuffledKnown = profile.knownTracks
            .filter { it.sourceType != SourceType.RADIO }
            .shuffled(random)
        for (track in shuffledKnown) {
            if (out.size >= limit) break
            tryAdd(track)
        }

        // Fill remaining slots from any eligible discovery item if known pool was small
        if (out.size < limit) {
            for (track in shuffledDiscovery) {
                if (out.size >= limit) break
                tryAdd(track)
            }
        }

        return out.shuffled(random).take(limit)
    }

    /**
     * Filters any queue / autoplay candidate list against active queue IDs, not-recommended
     * tracks, recent skips, and muted artists.
     */
    fun filterQueueCandidates(
        candidates: List<Track>,
        existingQueue: List<Track>,
        notRecommendedIds: Set<String>,
        mutedArtists: Set<String> = emptySet(),
        recentSkippedIds: Set<String> = emptySet()
    ): List<Track> {
        val existingIds = existingQueue.mapTo(HashSet()) { it.id }
        val existingVideoIds = existingQueue.mapNotNullTo(HashSet()) { it.ytmVideoId }
        val existingKeys = existingQueue.mapTo(HashSet()) { normalizeTrackKey(it.title, it.artist) }
        val seenNew = HashSet<String>()

        return candidates.filter { t ->
            if (t.sourceType == SourceType.AUDIOBOOK) return@filter false
            if (t.id in existingIds || t.id in notRecommendedIds || t.id in recentSkippedIds) return@filter false
            val vid = t.ytmVideoId
            if (!vid.isNullOrBlank() && (vid in existingVideoIds || "ytm_$vid" in notRecommendedIds || "ytm_$vid" in recentSkippedIds)) {
                return@filter false
            }
            val key = normalizeTrackKey(t.title, t.artist)
            if (key in existingKeys || !seenNew.add(key)) return@filter false
            if (mutedArtists.isNotEmpty() &&
                parseArtists(t.artist).any { normalizeArtistKey(it) in mutedArtists }
            ) {
                return@filter false
            }
            true
        }
    }

    /**
     * Matches the user's selected [TastePreferences] against live YTM genres first (never forcing
     * regional genres that the user did not select), then adds remaining general discovery genres.
     */
    fun selectGenreButtonsForUser(
        availableGenres: List<YtmGenreButton>,
        tastePreferences: TastePreferences,
        maxMatched: Int = 3,
        maxDiscovery: Int = 2,
        random: Random = Random.Default
    ): List<YtmGenreButton> {
        if (availableGenres.isEmpty()) return emptyList()
        val selectedMusicInterests = tastePreferences.interestsFor(TasteGroup.MUSIC)
        val keywords = selectedMusicInterests.flatMap { interest ->
            buildList {
                add(interest.label.lowercase())
                interest.musicQuerySeed.lowercase().split(" ")
                    .filter { it.length >= 4 }
                    .forEach(::add)
            }
        }
        val matched = availableGenres
            .filter { btn ->
                val low = btn.label.lowercase()
                keywords.any { kw -> low.contains(kw) || kw.contains(low) }
            }
            .take(maxMatched)

        val matchedKeys = matched.mapTo(HashSet()) { "${it.browseId}|${it.params.orEmpty()}" }
        val discoveryPool = availableGenres
            .filter { btn ->
                val key = "${btn.browseId}|${btn.params.orEmpty()}"
                if (key in matchedKeys) return@filter false
                // Do not surprise non-Bengali users with regional playlists if not picked
                val low = btn.label.lowercase()
                if (!tastePreferences.hasBengaliPreference && (low.contains("bengali") || low.contains("bangla"))) {
                    return@filter false
                }
                true
            }
            .shuffled(random)
            .take(maxDiscovery)

        return (matched + discoveryPool).distinctBy { "${it.browseId}|${it.params.orEmpty()}" }
    }

    /**
     * Ranks [candidates] by similarity to [seed]'s style/tags (`linerNote`, `album`, `folderName`),
     * artists, and optional [searchQuery], keeping similar and same-artist tracks ahead of unrelated
     * library items while preserving relative order on ties.
     */
    fun rankSameGenreOrArtistTracks(
        seed: Track,
        candidates: List<Track>,
        searchQuery: String = ""
    ): List<Track> {
        if (candidates.size <= 1) return candidates
        val seedStyleTokens = tokenizeTags("${seed.linerNote} ${seed.album} ${seed.folderName}")
        val seedArtists = parseArtists(seed.artist).mapTo(HashSet()) { normalizeArtistKey(it) }
        val queryTokens = tokenizeQueryHints(searchQuery)
        if (seedStyleTokens.isEmpty() && seedArtists.isEmpty() && queryTokens.isEmpty()) {
            return candidates
        }
        return candidates.sortedByDescending { candidate ->
            var score = 0
            val candStyleTokens = tokenizeTags("${candidate.linerNote} ${candidate.album} ${candidate.folderName}")
            if (seedStyleTokens.isNotEmpty() && candStyleTokens.any { it in seedStyleTokens }) {
                score += 4
            }
            if (seedArtists.isNotEmpty() &&
                parseArtists(candidate.artist).any { normalizeArtistKey(it) in seedArtists }
            ) {
                score += 3
            }
            if (queryTokens.isNotEmpty()) {
                val candMeta = "${candidate.linerNote} ${candidate.artist} ${candidate.album} ${candidate.folderName}".lowercase()
                if (queryTokens.any { it in candMeta }) {
                    score += 2
                }
            }
            score
        }
    }

    /**
     * Builds an online radio/genre search fallback query when `/next` radio yields no tracks for [seed].
     */
    fun buildGenreContinuationQuery(seed: Track, searchQuery: String = ""): String {
        val cleanedQuery = cleanSearchHint(searchQuery)
        val seedArtist = seed.artist.trim().takeIf {
            it.isNotEmpty() && !it.equals("Unknown Artist", ignoreCase = true) && !it.equals("YouTube Music", ignoreCase = true)
        }
        if (cleanedQuery.isNotEmpty() && !cleanedQuery.equals(seed.title.trim(), ignoreCase = true)) {
            return "$cleanedQuery similar songs"
        }
        if (!seedArtist.isNullOrBlank()) {
            return "$seedArtist similar artists songs"
        }
        return if (cleanedQuery.isNotEmpty()) "$cleanedQuery similar songs" else ""
    }

    private fun tokenizeTags(raw: String): Set<String> = raw
        .lowercase()
        .split(TAG_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.length >= 3 && it !in GENERIC_MEDIA_WORDS }
        .toSet()

    private fun tokenizeQueryHints(raw: String): Set<String> = cleanSearchHint(raw)
        .lowercase()
        .split(TAG_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.length >= 3 && it !in GENERIC_MEDIA_WORDS }
        .toSet()

    private fun cleanSearchHint(raw: String): String = raw
        .replace(Regex("""\([^)]*\)|\[[^]]*]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    fun List<Track>.toRankedShelf(
        key: String,
        title: String,
        sourceLine: String
    ): HotShelf<Track> = HotShelf(
        key = key,
        title = title,
        sourceLine = sourceLine,
        items = mapIndexed { idx, track -> RankedHotItem(rank = idx + 1, item = track) }
    )

    private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:feat\.?|ft\.?|&|;|,|/|\sx\s)\s*""", RegexOption.IGNORE_CASE)
    private val TAG_SPLIT_REGEX = Regex("""[\s,/|;&·]+""")
    private val GENERIC_MEDIA_WORDS = setOf(
        "song", "songs", "music", "audio", "video", "official", "lyrics", "lyric",
        "hd", "hq", "live", "remix", "cover", "unknown", "other", "youtube"
    )
    private const val MS_PER_DAY = 86_400_000L
}
