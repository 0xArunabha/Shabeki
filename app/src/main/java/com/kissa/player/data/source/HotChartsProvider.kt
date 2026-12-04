package com.kissa.player.data.source

import android.content.Context
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.HotShelf
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.RankedHotItem
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches, normalizes, and caches "Hot" charts across all 6 domains:
 *  - Mainstream Music (ListenBrainz site-wide weekly + Apple India RSS / YTM category picks)
 *  - Radio (Radio Browser top clicked & voted, prioritized by India/Bengali/tags)
 *  - Open & Hi-Res Music (Internet Archive weekly downloads)
 *  - Ebooks (Open Library trending + Gutendex popular + Archive downloads)
 *  - Audiobooks (Internet Archive LibriVox collection by downloads)
 *  - Your own hot (strictly offline from app listening log + reading progress)
 *
 * All remote results are cached on disk and refreshed conservatively (every 4 hours).
 * Any source failure resolves silently to empty lists so shelves hide instead of showing noise.
 */
class HotChartsProvider(
    private val cacheFile: File,
    private val httpClient: OkHttpClient,
    private val ytmProvider: YouTubeMusicProvider,
    private val radioBrowserProvider: RadioBrowserProvider,
    private val archiveOrgProvider: ArchiveOrgProvider,
    private val archiveBooksProvider: ArchiveBooksProvider,
    private val modernBooksProvider: ModernBooksProvider,
    private val gutendexProvider: GutendexProvider
) {
    constructor(
        context: Context,
        httpClient: OkHttpClient,
        ytmProvider: YouTubeMusicProvider,
        radioBrowserProvider: RadioBrowserProvider,
        archiveOrgProvider: ArchiveOrgProvider,
        archiveBooksProvider: ArchiveBooksProvider,
        modernBooksProvider: ModernBooksProvider,
        gutendexProvider: GutendexProvider
    ) : this(
        cacheFile = File(context.filesDir, CACHE_FILE_NAME),
        httpClient = httpClient,
        ytmProvider = ytmProvider,
        radioBrowserProvider = radioBrowserProvider,
        archiveOrgProvider = archiveOrgProvider,
        archiveBooksProvider = archiveBooksProvider,
        modernBooksProvider = modernBooksProvider,
        gutendexProvider = gutendexProvider
    )
    private val diskMutex = Mutex()

    private data class CachedTracksBucket(
        val sourceLine: String,
        val tracks: List<Track>,
        val savedAtMs: Long
    )

    private data class CachedBooksBucket(
        val sourceLine: String,
        val books: List<BookItem>,
        val savedAtMs: Long
    )

    private val tracksCache = ConcurrentHashMap<String, CachedTracksBucket>()
    private val booksCache = ConcurrentHashMap<String, CachedBooksBucket>()

    @Volatile
    private var diskLoaded = false

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        diskMutex.withLock {
            tracksCache.clear()
            booksCache.clear()
            runCatching { if (cacheFile.exists()) cacheFile.delete() }
            diskLoaded = false
        }
    }

    suspend fun warmFromDisk() = withContext(Dispatchers.IO) {
        if (diskLoaded) return@withContext
        diskMutex.withLock {
            if (diskLoaded) return@withContext
            runCatching {
                if (!cacheFile.exists()) return@runCatching
                val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
                val trObj = root.optJSONObject("tracks")
                trObj?.keys()?.forEach { key ->
                    val b = trObj.optJSONObject(key) ?: return@forEach
                    val arr = b.optJSONArray("items") ?: return@forEach
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            decodeTrack(arr.optJSONObject(i))?.let(::add)
                        }
                    }
                    if (list.isNotEmpty()) {
                        tracksCache[key] = CachedTracksBucket(
                            sourceLine = b.optString("sourceLine"),
                            tracks = list,
                            savedAtMs = b.optLong("savedAtMs")
                        )
                    }
                }
                val schemaVersion = root.optInt("schemaVersion", 1)
                val bkObj = root.optJSONObject("books")
                bkObj?.keys()?.forEach { key ->
                    // Discard legacy pre-v2 ebooks cache that included uncurated Archive uploads.
                    if (schemaVersion < 2 && key.startsWith("ebooks_")) return@forEach
                    val b = bkObj.optJSONObject(key) ?: return@forEach
                    val arr = b.optJSONArray("items") ?: return@forEach
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            decodeBook(arr.optJSONObject(i))?.let(::add)
                        }
                    }
                    if (list.isNotEmpty()) {
                        booksCache[key] = CachedBooksBucket(
                            sourceLine = b.optString("sourceLine"),
                            books = list,
                            savedAtMs = b.optLong("savedAtMs")
                        )
                    }
                }
            }
            diskLoaded = true
        }
    }

    private suspend fun persistToDisk() = withContext(Dispatchers.IO) {
        diskMutex.withLock {
            runCatching {
                val root = JSONObject()
                val trObj = JSONObject()
                tracksCache.entries.take(18).forEach { (key, bucket) ->
                    val arr = JSONArray()
                    bucket.tracks.take(20).forEach { arr.put(encodeTrack(it)) }
                    trObj.put(key, JSONObject().apply {
                        put("sourceLine", bucket.sourceLine)
                        put("savedAtMs", bucket.savedAtMs)
                        put("items", arr)
                    })
                }
                val bkObj = JSONObject()
                booksCache.entries.take(18).forEach { (key, bucket) ->
                    val arr = JSONArray()
                    bucket.books.take(20).forEach { arr.put(encodeBook(it)) }
                    bkObj.put(key, JSONObject().apply {
                        put("sourceLine", bucket.sourceLine)
                        put("savedAtMs", bucket.savedAtMs)
                        put("items", arr)
                    })
                }
                root.put("schemaVersion", 2)
                root.put("tracks", trObj)
                root.put("books", bkObj)
                cacheFile.writeText(root.toString(), Charsets.UTF_8)
            }
        }
    }

    fun getCachedMainstreamShelf(chipId: String): HotShelf<Track>? {
        val bucket = tracksCache["mainstream_$chipId"] ?: return null
        return HotShelf(
            key = "hot_music",
            title = "Hot right now",
            sourceLine = bucket.sourceLine,
            items = bucket.tracks.toRanked()
        )
    }

    fun getCachedRadioShelf(tastes: TastePreferences): HotShelf<Track>? {
        val bucket = tracksCache[radioCacheKey(tastes)] ?: return null
        return HotShelf(
            key = "hot_radio",
            title = "Hot on radio",
            sourceLine = bucket.sourceLine,
            items = bucket.tracks.toRanked()
        )
    }

    fun getCachedHiResShelf(chipId: String): HotShelf<Track>? {
        val bucket = tracksCache["hires_$chipId"] ?: return null
        return HotShelf(
            key = "hot_hires",
            title = "Hot Hi-Res & concerts",
            sourceLine = bucket.sourceLine,
            items = bucket.tracks.toRanked()
        )
    }

    fun getCachedEbooksShelf(chipId: String): HotShelf<BookItem>? {
        val bucket = booksCache["ebooks_$chipId"] ?: return null
        return HotShelf(
            key = "hot_ebooks",
            title = "Open-Source Classics",
            sourceLine = bucket.sourceLine,
            items = bucket.books.toRanked()
        )
    }

    fun getCachedAudiobooksShelf(chipId: String): HotShelf<BookItem>? {
        val bucket = booksCache["audiobooks_$chipId"] ?: return null
        return HotShelf(
            key = "hot_audiobooks",
            title = "Spoken Word Audiobooks",
            sourceLine = bucket.sourceLine,
            items = bucket.books.toRanked()
        )
    }

    suspend fun loadHotMainstream(
        chipInterest: TasteInterest?,
        tastes: TastePreferences,
        forceRefresh: Boolean = false
    ): HotShelf<Track> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val chipId = chipInterest?.id ?: "for_you"
        val key = "mainstream_$chipId"
        val now = System.currentTimeMillis()
        val cached = tracksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.tracks.isNotEmpty()) {
            return@withContext HotShelf(
                key = "hot_music",
                title = "Hot right now",
                sourceLine = cached.sourceLine,
                items = cached.tracks.toRanked()
            )
        }

        val fetchedPair: Pair<List<Track>, String> = if (chipInterest != null && chipInterest.musicQuerySeed.isNotBlank()) {
            val ytmHits = ytmProvider.search(chipInterest.musicQuerySeed).take(15)
            ytmHits to "Popular ${chipInterest.label} picks · via YouTube Music"
        } else {
            coroutineScope {
                val lbDeferred = async { fetchListenBrainzWeekly() }
                val indiaDeferred = async {
                    if (tastes.prefersIndiaCharts || tastes.hasBengaliPreference) {
                        fetchAppleIndiaChart()
                    } else {
                        emptyList()
                    }
                }
                val regionalDeferred = async {
                    val bnPicked = TasteInterest.MUSIC_BENGALI.id in tastes.selectedIds
                    val hindiPicked = TasteInterest.MUSIC_OLD_HINDI.id in tastes.selectedIds
                    when {
                        bnPicked -> ytmProvider.search(TasteInterest.MUSIC_BENGALI.musicQuerySeed).take(6)
                        hindiPicked -> ytmProvider.search(TasteInterest.MUSIC_OLD_HINDI.musicQuerySeed).take(5)
                        else -> emptyList()
                    }
                }
                val lb = lbDeferred.await()
                val india = indiaDeferred.await()
                val regional = regionalDeferred.await()
                val merged = (lb + india + regional).distinctBy {
                    "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}"
                }.take(16)
                val label = when {
                    india.isNotEmpty() && lb.isNotEmpty() -> "Most played this week · ListenBrainz & India charts"
                    lb.isNotEmpty() -> "Most played this week · via ListenBrainz"
                    india.isNotEmpty() -> "India Top Songs · via Apple Music chart"
                    regional.isNotEmpty() -> "For your tastes · via YouTube Music"
                    else -> "Most played this week · via ListenBrainz"
                }
                merged to label
            }
        }

        val tracks = fetchedPair.first
        val sourceLine = fetchedPair.second
        if (tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket(sourceLine, tracks, now)
            persistToDisk()
            HotShelf("hot_music", "Hot right now", sourceLine, tracks.toRanked())
        } else if (cached != null && cached.tracks.isNotEmpty()) {
            HotShelf("hot_music", "Hot right now", cached.sourceLine, cached.tracks.toRanked())
        } else {
            HotShelf("hot_music", "Hot right now", sourceLine, emptyList())
        }
    }

    suspend fun loadHotRadio(
        tastes: TastePreferences,
        forceRefresh: Boolean = false
    ): HotShelf<Track> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val key = radioCacheKey(tastes)
        val now = System.currentTimeMillis()
        val cached = tracksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.tracks.isNotEmpty()) {
            return@withContext HotShelf("hot_radio", "Hot on radio", cached.sourceLine, cached.tracks.toRanked())
        }
        val tags = tastes.interestsFor(TasteGroup.RADIO).mapNotNull { it.radioTag.takeIf(String::isNotBlank) }
        val res = radioBrowserProvider.loadHotStations(
            prefersIndia = tastes.prefersIndiaCharts,
            prefersBengali = tastes.hasBengaliPreference,
            tags = tags,
            limit = 15
        )
        val regionNote = when {
            tastes.hasBengaliPreference && tastes.prefersIndiaCharts -> "Bengali & India · Most clicked today · Radio Browser"
            tastes.prefersIndiaCharts -> "India & world · Most clicked today · Radio Browser"
            else -> "Most clicked today · via Radio Browser"
        }
        if (res.tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket(regionNote, res.tracks, now)
            persistToDisk()
            HotShelf("hot_radio", "Hot on radio", regionNote, res.tracks.toRanked())
        } else if (cached != null && cached.tracks.isNotEmpty()) {
            HotShelf("hot_radio", "Hot on radio", cached.sourceLine, cached.tracks.toRanked())
        } else {
            HotShelf("hot_radio", "Hot on radio", regionNote, emptyList())
        }
    }

    suspend fun loadHotHiRes(
        chipInterest: TasteInterest?,
        forceRefresh: Boolean = false
    ): HotShelf<Track> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val chipId = chipInterest?.id ?: "for_you"
        val key = "hires_$chipId"
        val now = System.currentTimeMillis()
        val cached = tracksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.tracks.isNotEmpty()) {
            return@withContext HotShelf("hot_hires", "Hot Hi-Res & concerts", cached.sourceLine, cached.tracks.toRanked())
        }
        val topic = when (chipInterest) {
            TasteInterest.MUSIC_JAZZ -> "jazz"
            TasteInterest.MUSIC_CLASSICAL -> "classical"
            TasteInterest.MUSIC_BENGALI -> "indian OR classical"
            else -> null
        }
        val tracks = archiveOrgProvider.loadWeeklyHotHiRes(topicFilter = topic, maxItems = 5)
        val sourceLine = "Most downloaded this week · Internet Archive FLAC"
        if (tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket(sourceLine, tracks, now)
            persistToDisk()
            HotShelf("hot_hires", "Hot Hi-Res & concerts", sourceLine, tracks.toRanked())
        } else if (cached != null && cached.tracks.isNotEmpty()) {
            HotShelf("hot_hires", "Hot Hi-Res & concerts", cached.sourceLine, cached.tracks.toRanked())
        } else {
            HotShelf("hot_hires", "Hot Hi-Res & concerts", sourceLine, emptyList())
        }
    }

    suspend fun loadHotEbooks(
        chipInterest: TasteInterest?,
        tastes: TastePreferences,
        forceRefresh: Boolean = false
    ): HotShelf<BookItem> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val chipId = chipInterest?.id ?: "for_you"
        val key = "ebooks_$chipId"
        val now = System.currentTimeMillis()
        val cached = booksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.books.isNotEmpty()) {
            return@withContext HotShelf("hot_ebooks", "Hot ebooks", cached.sourceLine, cached.books.toRanked())
        }

        val isBengali = chipInterest == TasteInterest.BOOKS_BENGALI ||
            (chipInterest == null && TasteInterest.BOOKS_BENGALI.id in tastes.selectedIds)
        val langFilter = if (chipInterest == TasteInterest.BOOKS_BENGALI) {
            BookLanguageFilter.BENGALI
        } else {
            BookLanguageFilter.ALL
        }
        val topic = when {
            chipInterest != null && chipInterest != TasteInterest.BOOKS_BENGALI -> chipInterest.label.lowercase(Locale.ROOT)
            chipInterest == null && tastes.interestsFor(TasteGroup.BOOKS).isNotEmpty() -> {
                tastes.interestsFor(TasteGroup.BOOKS).firstOrNull { it != TasteInterest.BOOKS_BENGALI }?.label?.lowercase(Locale.ROOT)
            }
            else -> null
        }

        val books = coroutineScope {
            val olJob = async { modernBooksProvider.loadHotTrendingBooks(topic = topic, language = langFilter, limit = 10) }
            val gdJob = async { gutendexProvider.loadPopularBooks(topic = topic, language = langFilter, limit = 10) }
            val iaJob = async { archiveBooksProvider.loadHotEbooks(topic = topic, prefersBengali = isBengali, maxItems = 8) }
            val ol = olJob.await()
            val gd = gdJob.await()
            val ia = iaJob.await()
            val merged = BookMergeEngine.mergeAndFilter(
                items = (gd + ia + ol),
                filter = DostoyCatalogFilter.ALL,
                languageFilter = langFilter
            )
            if (isBengali) {
                val (bn, other) = merged.partition {
                    it.language.equals("Bengali", ignoreCase = true) ||
                        it.title.any { ch -> ch in '\u0980'..'\u09FF' }
                }
                (bn + other).take(16)
            } else {
                merged.take(16)
            }
        }
        val sourceLine = if (chipInterest == TasteInterest.BOOKS_BENGALI) {
            "Bengali classics · Gutenberg, Standard eBooks & Archive"
        } else {
            "Curated public-domain EPUBs · Standard eBooks & Gutenberg"
        }

        if (books.isNotEmpty()) {
            booksCache[key] = CachedBooksBucket(sourceLine, books, now)
            persistToDisk()
            HotShelf("hot_ebooks", "Open-Source Classics", sourceLine, books.toRanked())
        } else if (cached != null && cached.books.isNotEmpty()) {
            HotShelf("hot_ebooks", "Open-Source Classics", cached.sourceLine, cached.books.toRanked())
        } else {
            HotShelf("hot_ebooks", "Open-Source Classics", sourceLine, emptyList())
        }
    }

    suspend fun loadHotAudiobooks(
        chipInterest: TasteInterest?,
        tastes: TastePreferences,
        forceRefresh: Boolean = false
    ): HotShelf<BookItem> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val chipId = chipInterest?.id ?: "for_you"
        val key = "audiobooks_$chipId"
        val now = System.currentTimeMillis()
        val cached = booksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.books.isNotEmpty()) {
            return@withContext HotShelf("hot_audiobooks", "Spoken Word Audiobooks", cached.sourceLine, cached.books.toRanked())
        }
        val isBengali = chipInterest == TasteInterest.BOOKS_BENGALI ||
            (chipInterest == null && TasteInterest.BOOKS_BENGALI.id in tastes.selectedIds)
        val topic = chipInterest?.takeIf { it != TasteInterest.BOOKS_BENGALI }?.label?.lowercase(Locale.ROOT)
        val books = archiveBooksProvider.loadHotAudiobooks(topic = topic, prefersBengali = isBengali, maxItems = 12)
        val sourceLine = "LibriVox recordings · Internet Archive"
        if (books.isNotEmpty()) {
            booksCache[key] = CachedBooksBucket(sourceLine, books, now)
            persistToDisk()
            HotShelf("hot_audiobooks", "Spoken Word Audiobooks", sourceLine, books.toRanked())
        } else if (cached != null && cached.books.isNotEmpty()) {
            HotShelf("hot_audiobooks", "Spoken Word Audiobooks", cached.sourceLine, cached.books.toRanked())
        } else {
            HotShelf("hot_audiobooks", "Spoken Word Audiobooks", sourceLine, emptyList())
        }
    }

    private suspend fun fetchListenBrainzWeekly(): List<Track> {
        val url = "https://api.listenbrainz.org/1/stats/sitewide/recordings?range=this_week&count=25"
        val body = executePoliteHttpGet(httpClient, url, "ListenBrainz", callTimeoutSec = 6L).getOrNull()
            ?: return emptyList()
        return runCatching { parseListenBrainzWeeklyJson(JSONObject(body)) }.getOrDefault(emptyList())
    }

    private suspend fun fetchAppleIndiaChart(): List<Track> {
        val url = "https://rss.marketingtools.apple.com/api/v2/in/music/most-played/15/songs.json"
        val body = executePoliteHttpGet(httpClient, url, "Apple Music Chart", callTimeoutSec = 6L).getOrNull()
            ?: return emptyList()
        return runCatching { parseAppleMusicRssJson(JSONObject(body)) }.getOrDefault(emptyList())
    }

    private fun radioCacheKey(tastes: TastePreferences): String {
        val tags = tastes.interestsFor(TasteGroup.RADIO).map { it.id }.sorted().joinToString(",")
        return "radio_${tastes.prefersIndiaCharts}_${tastes.hasBengaliPreference}_$tags"
    }

    private fun <T> List<T>.toRanked(): List<RankedHotItem<T>> =
        mapIndexed { index, item -> RankedHotItem(rank = index + 1, item = item) }

    companion object {
        private const val CACHE_FILE_NAME = "hot_charts_cache_v2.json"
        private const val CACHE_TTL_MS = 4 * 60 * 60 * 1000L

        /**
         * Computes the offline "Your own hot" music tracks from the last 30 days of listening logs.
         */
        fun computePersonalHotTracks(
            logs: List<ListeningLogEntry>,
            knownTracks: List<Track>,
            nowMs: Long = System.currentTimeMillis(),
            limit: Int = 12,
            notRecommendedIds: Set<String> = emptySet(),
            mutedArtists: Set<String> = emptySet()
        ): HotShelf<Track> {
            val cutoffMs = nowMs - 30L * 24L * 60L * 60L * 1000L
            val eligibleLogs = logs.filter { entry ->
                entry.sourceType != SourceType.AUDIOBOOK &&
                    entry.trackId !in notRecommendedIds &&
                    RecommendationEngine.parseArtists(entry.artist)
                        .none { RecommendationEngine.normalizeArtistKey(it) in mutedArtists }
            }
            val recent = eligibleLogs.filter { it.playedAtMs >= cutoffMs }.ifEmpty { eligibleLogs }
            if (recent.isEmpty()) {
                return HotShelf(
                    key = "hot_own_music",
                    title = "Your own hot",
                    sourceLine = "Your most played this month · On this phone",
                    items = emptyList()
                )
            }
            val knownById = knownTracks.associateBy { it.id }
            val knownByKey = knownTracks.associateBy {
                "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}"
            }
            val ranked = recent.groupBy {
                "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}"
            }.values
                .sortedWith(compareByDescending<List<ListeningLogEntry>> { it.size }.thenByDescending { group -> group.maxOf { it.playedAtMs } })
                .mapNotNull { group ->
                    val lead = group.first()
                    val matched = knownById[lead.trackId]
                        ?: knownByKey["${lead.title.lowercase(Locale.ROOT)}|${lead.artist.lowercase(Locale.ROOT)}"]
                    when {
                        matched != null -> matched
                        lead.sourceType == SourceType.YTM -> Track(
                            id = lead.trackId.ifBlank { "own_${lead.title.hashCode()}" },
                            title = lead.title,
                            artist = lead.artist,
                            album = lead.album,
                            catalogNumber = "LOG-${group.size}x",
                            sideCode = "${group.size}x",
                            durationMs = lead.durationPlayedMs,
                            sourceType = SourceType.YTM,
                            mediaUri = "",
                            artworkUri = null,
                            codecLabel = "${group.size} PLAYS",
                            formatShort = "${group.size}x"
                        )
                        else -> null
                    }
                }
                .distinctBy { it.id }
                .take(limit)
                .mapIndexed { idx, track -> RankedHotItem(idx + 1, track) }

            return HotShelf(
                key = "hot_own_music",
                title = "Your own hot",
                sourceLine = "Your most played this month · On this phone",
                items = ranked
            )
        }

        /**
         * Computes the offline "Your own hot" books from reading progress & saved shelf within the last 30 days.
         */
        fun computePersonalHotBooks(
            savedBooks: List<BookItem>,
            progressMap: Map<String, BookProgress>,
            nowMs: Long = System.currentTimeMillis(),
            limit: Int = 12
        ): HotShelf<BookItem> {
            val cutoffMs = nowMs - 30L * 24L * 60L * 60L * 1000L
            val scored = savedBooks.map { book ->
                val prog = progressMap[book.id]
                val recentBoost = if (prog != null && prog.updatedAtMs >= cutoffMs) 1 else 0
                Triple(book, recentBoost, prog?.updatedAtMs ?: 0L)
            }.filter { (_, boost, ts) -> boost > 0 || ts > 0L }
                .sortedWith(compareByDescending<Triple<BookItem, Int, Long>> { it.second }.thenByDescending { it.third })
                .mapIndexed { idx, (book, _, _) -> RankedHotItem(idx + 1, book) }
                .take(limit)

            return HotShelf(
                key = "hot_own_books",
                title = "Your own hot",
                sourceLine = "Most read this month · On this phone",
                items = scored
            )
        }

        fun parseListenBrainzWeeklyJson(root: JSONObject): List<Track> {
            val recs = root.optJSONObject("payload")?.optJSONArray("recordings") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until recs.length()) {
                val r = recs.optJSONObject(i) ?: continue
                val title = r.optString("track_name").trim().takeIf { it.isNotBlank() } ?: continue
                val artist = r.optString("artist_name").trim().ifBlank { "Various Artists" }
                val release = r.optString("release_name").trim().ifBlank { "ListenBrainz Weekly" }
                val listens = r.optInt("listen_count", 0)
                val mbid = r.optString("recording_mbid").trim()
                val releaseMbid = r.optString("caa_release_mbid").trim()
                    .ifBlank { r.optString("release_mbid").trim() }
                val artUrl = releaseMbid.takeIf { it.isNotBlank() }?.let {
                    "https://coverartarchive.org/release/$it/front-250"
                }
                val stableKey = mbid.ifBlank { "${title.lowercase(Locale.ROOT)}_${artist.lowercase(Locale.ROOT)}".hashCode().toString() }
                out += Track(
                    id = "lb_$stableKey",
                    title = title,
                    artist = artist,
                    album = release,
                    catalogNumber = "LB-${(i + 1).toString().padStart(2, '0')}",
                    sideCode = "HOT",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = "",
                    artworkUri = artUrl,
                    codecLabel = if (listens > 0) "$listens PLAYS" else "CHART",
                    formatShort = "HOT",
                    yearLabel = "THIS WEEK",
                    linerNote = "ListenBrainz weekly top track · taps search YouTube Music"
                )
            }
            return out
        }

        fun parseAppleMusicRssJson(root: JSONObject): List<Track> {
            val results = root.optJSONObject("feed")?.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val title = r.optString("name").trim().takeIf { it.isNotBlank() } ?: continue
                val artist = r.optString("artistName").trim().ifBlank { "Various Artists" }
                val art = r.optString("artworkUrl100").trim()
                    .replace("100x100bb", "360x360bb")
                    .takeIf { it.startsWith("http") }
                val id = r.optString("id").trim().ifBlank { "${title.hashCode()}" }
                out += Track(
                    id = "am_in_$id",
                    title = title,
                    artist = artist,
                    album = "India Top Chart",
                    catalogNumber = "IN-${(i + 1).toString().padStart(2, '0')}",
                    sideCode = "HOT",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = "",
                    artworkUri = art,
                    codecLabel = "INDIA CHART",
                    formatShort = "HOT",
                    yearLabel = "INDIA",
                    linerNote = "Apple Music India top chart · taps search YouTube Music"
                )
            }
            return out
        }

        private fun encodeTrack(t: Track): JSONObject = JSONObject().apply {
            put("id", t.id)
            put("title", t.title)
            put("artist", t.artist)
            put("album", t.album)
            put("catalogNumber", t.catalogNumber)
            put("sideCode", t.sideCode)
            put("durationMs", t.durationMs)
            put("sourceType", t.sourceType.name)
            put("mediaUri", t.mediaUri)
            put("artworkUri", t.artworkUri ?: JSONObject.NULL)
            put("ytmVideoId", t.ytmVideoId ?: JSONObject.NULL)
            put("codecLabel", t.codecLabel)
            put("formatShort", t.formatShort)
            put("yearLabel", t.yearLabel)
            put("linerNote", t.linerNote)
            put("isLiveStream", t.isLiveStream)
        }

        private fun decodeTrack(o: JSONObject?): Track? {
            if (o == null) return null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
            val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
            val src = runCatching { SourceType.valueOf(o.optString("sourceType")) }.getOrDefault(SourceType.YTM)
            return Track(
                id = id,
                title = title,
                artist = o.optString("artist", "Unknown Artist"),
                album = o.optString("album", ""),
                catalogNumber = o.optString("catalogNumber", "HOT"),
                sideCode = o.optString("sideCode", "HOT"),
                durationMs = o.optLong("durationMs", 0L),
                sourceType = src,
                mediaUri = o.optString("mediaUri", ""),
                artworkUri = o.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" },
                ytmVideoId = o.optString("ytmVideoId").takeIf { it.isNotBlank() && it != "null" },
                codecLabel = o.optString("codecLabel", "HOT"),
                formatShort = o.optString("formatShort", "HOT"),
                yearLabel = o.optString("yearLabel", ""),
                linerNote = o.optString("linerNote", ""),
                isLiveStream = o.optBoolean("isLiveStream", false)
            )
        }

        private fun encodeBook(b: BookItem): JSONObject = JSONObject().apply {
            put("id", b.id)
            put("title", b.title)
            put("author", b.author)
            put("mediaType", b.mediaType.name)
            put("description", b.description)
            put("coverUri", b.coverUri ?: JSONObject.NULL)
            put("yearLabel", b.yearLabel)
            put("language", b.language)
            put("downloadUrl", b.downloadUrl ?: JSONObject.NULL)
            put("archiveId", b.archiveId ?: JSONObject.NULL)
            put("sourceFormat", b.sourceFormat)
            put("externalUrl", b.externalUrl ?: JSONObject.NULL)
            put("availabilityNote", b.availabilityNote)
            put("chapterCount", b.chapterCount)
            put("totalDurationMs", b.totalDurationMs)
            put("narrator", b.narrator)
            put("sourceId", b.sourceId)
            put("sourceName", b.sourceName)
            put("wordCountEstimate", b.wordCountEstimate)
        }

        private fun decodeBook(o: JSONObject?): BookItem? {
            if (o == null) return null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
            val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
            val mt = runCatching { BookMediaType.valueOf(o.optString("mediaType")) }.getOrDefault(BookMediaType.EBOOK)
            return BookItem(
                id = id,
                title = title,
                author = o.optString("author", "Unknown Author"),
                mediaType = mt,
                description = o.optString("description", ""),
                coverUri = o.optString("coverUri").takeIf { it.isNotBlank() && it != "null" },
                yearLabel = o.optString("yearLabel", ""),
                language = o.optString("language", "English"),
                downloadUrl = o.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" },
                archiveId = o.optString("archiveId").takeIf { it.isNotBlank() && it != "null" },
                sourceFormat = o.optString("sourceFormat", "EPUB"),
                externalUrl = o.optString("externalUrl").takeIf { it.isNotBlank() && it != "null" },
                availabilityNote = o.optString("availabilityNote", ""),
                chapterCount = o.optInt("chapterCount", 1),
                totalDurationMs = o.optLong("totalDurationMs", 0L),
                narrator = o.optString("narrator", ""),
                sourceId = o.optString("sourceId", ""),
                sourceName = o.optString("sourceName", ""),
                wordCountEstimate = o.optInt("wordCountEstimate", 0)
            )
        }
    }
}
