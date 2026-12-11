package com.shabeki.player.data.source

import android.content.Context
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.RankedHotItem
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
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
        val title: String,
        val sourceLine: String,
        val tracks: List<Track>,
        val savedAtMs: Long
    )

    private data class CachedBooksBucket(
        val sourceLine: String,
        val books: List<BookItem>,
        val savedAtMs: Long
    )

    private data class CachedPlaylistBucket(
        val playlist: TopChartPlaylist,
        val savedAtMs: Long
    )

    private val tracksCache = ConcurrentHashMap<String, CachedTracksBucket>()
    private val booksCache = ConcurrentHashMap<String, CachedBooksBucket>()
    private val playlistsCache = ConcurrentHashMap<String, CachedPlaylistBucket>()

    @Volatile
    private var diskLoaded = false

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        diskMutex.withLock {
            tracksCache.clear()
            booksCache.clear()
            playlistsCache.clear()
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
                val schemaVersion = root.optInt("schemaVersion", 1)
                val trObj = root.optJSONObject("tracks")
                trObj?.keys()?.forEach { key ->
                    if (schemaVersion < 3 && key.startsWith("mainstream_")) return@forEach
                    val b = trObj.optJSONObject(key) ?: return@forEach
                    val arr = b.optJSONArray("items") ?: return@forEach
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            decodeTrack(arr.optJSONObject(i))?.let(::add)
                        }
                    }
                    if (list.isNotEmpty()) {
                        tracksCache[key] = CachedTracksBucket(
                            title = b.optString("title").ifBlank { "Hot right now" },
                            sourceLine = b.optString("sourceLine"),
                            tracks = list,
                            savedAtMs = b.optLong("savedAtMs")
                        )
                    }
                }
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
                val plObj = root.optJSONObject("playlists")
                plObj?.keys()?.forEach { key ->
                    val b = plObj.optJSONObject(key) ?: return@forEach
                    val arr = b.optJSONArray("tracks") ?: return@forEach
                    val tracks = buildList {
                        for (i in 0 until arr.length()) {
                            decodeTrack(arr.optJSONObject(i))?.let(::add)
                        }
                    }
                    if (tracks.isNotEmpty()) {
                        val pl = TopChartPlaylist(
                            id = b.optString("id", key),
                            regionCode = b.optString("regionCode", "CHART"),
                            title = b.optString("title", "Top 50"),
                            subtitle = b.optString("subtitle", ""),
                            sourceLine = b.optString("sourceLine", ""),
                            tracks = tracks,
                            accentHex = b.optLong("accentHex", 0xFF102A42L),
                            secondaryHex = b.optLong("secondaryHex", 0xFF1D4D73L)
                        )
                        playlistsCache[key] = CachedPlaylistBucket(
                            playlist = pl,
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
                        put("title", bucket.title)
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
                val plObj = JSONObject()
                playlistsCache.entries.take(10).forEach { (key, bucket) ->
                    val arr = JSONArray()
                    bucket.playlist.tracks.take(50).forEach { arr.put(encodeTrack(it)) }
                    plObj.put(key, JSONObject().apply {
                        put("id", bucket.playlist.id)
                        put("regionCode", bucket.playlist.regionCode)
                        put("title", bucket.playlist.title)
                        put("subtitle", bucket.playlist.subtitle)
                        put("sourceLine", bucket.playlist.sourceLine)
                        put("accentHex", bucket.playlist.accentHex)
                        put("secondaryHex", bucket.playlist.secondaryHex)
                        put("savedAtMs", bucket.savedAtMs)
                        put("tracks", arr)
                    })
                }
                root.put("schemaVersion", 3)
                root.put("tracks", trObj)
                root.put("books", bkObj)
                root.put("playlists", plObj)
                cacheFile.writeText(root.toString(), Charsets.UTF_8)
            }
        }
    }

    fun getCachedMainstreamShelf(
        chipId: String,
        tastes: TastePreferences = TastePreferences(emptySet())
    ): HotShelf<Track>? {
        val key = mainstreamCacheKey(chipId, tastes)
        val bucket = tracksCache[key] ?: return null
        return HotShelf(
            key = "hot_music",
            title = bucket.title,
            sourceLine = bucket.sourceLine,
            items = bucket.tracks.toRanked()
        )
    }

    fun getCachedTop50Playlists(tastes: TastePreferences): List<TopChartPlaylist> {
        val ordered = orderedPlaylistSpecs(tastes)
        return ordered.mapNotNull { spec ->
            playlistsCache[spec.id]?.playlist
        }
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
            title = "Hi-res concerts",
            sourceLine = bucket.sourceLine,
            items = bucket.tracks.toRanked()
        )
    }

    fun getCachedEbooksShelf(chipId: String): HotShelf<BookItem>? {
        val bucket = booksCache["ebooks_$chipId"] ?: return null
        return HotShelf(
            key = "hot_ebooks",
            title = "Free classics",
            sourceLine = bucket.sourceLine,
            items = bucket.books.toRanked()
        )
    }

    fun getCachedAudiobooksShelf(chipId: String): HotShelf<BookItem>? {
        val bucket = booksCache["audiobooks_$chipId"] ?: return null
        return HotShelf(
            key = "hot_audiobooks",
            title = "Audiobooks",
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
        val key = mainstreamCacheKey(chipId, tastes)
        val now = System.currentTimeMillis()
        val cached = tracksCache[key]
        if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.tracks.isNotEmpty()) {
            return@withContext HotShelf(
                key = "hot_music",
                title = cached.title,
                sourceLine = cached.sourceLine,
                items = cached.tracks.toRanked()
            )
        }

        val pickedMusic = tastes.interestsFor(TasteGroup.MUSIC)
        val fetchedTriple: Triple<List<Track>, String, String> = if (chipInterest != null && chipInterest.musicQuerySeed.isNotBlank()) {
            val ytmHits = ytmProvider.search(chipInterest.musicQuerySeed).take(16)
            Triple(
                ytmHits,
                "Picked in ${chipInterest.label}",
                "YouTube Music"
            )
        } else if (pickedMusic.isNotEmpty()) {
            coroutineScope {
                val chosenGenres = pickedMusic.take(4)
                val perGenreDeferred = chosenGenres.map { interest ->
                    async {
                        runCatching { ytmProvider.search(interest.musicQuerySeed).take(8) }
                            .getOrDefault(emptyList())
                    }
                }
                val perGenreLists = perGenreDeferred.map { it.await() }
                val interleaved = interleaveTracks(perGenreLists, limit = 16)
                if (interleaved.isNotEmpty()) {
                    val tasteSummary = pickedMusic.take(3).joinToString(", ") { it.label } +
                        if (pickedMusic.size > 3) " +${pickedMusic.size - 3}" else ""
                    Triple(
                        interleaved,
                        "For your taste",
                        "YouTube Music ($tasteSummary)"
                    )
                } else {
                    fetchDefaultMainstreamFallback(tastes)
                }
            }
        } else {
            fetchDefaultMainstreamFallback(tastes)
        }

        val tracks = fetchedTriple.first
        val title = fetchedTriple.second
        val sourceLine = fetchedTriple.third
        if (tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket(title, sourceLine, tracks, now)
            persistToDisk()
            HotShelf("hot_music", title, sourceLine, tracks.toRanked())
        } else if (cached != null && cached.tracks.isNotEmpty()) {
            HotShelf("hot_music", cached.title, cached.sourceLine, cached.tracks.toRanked())
        } else {
            HotShelf("hot_music", title, sourceLine, emptyList())
        }
    }

    private val chipMixCache = ConcurrentHashMap<String, Pair<Long, List<HotShelf<Track>>>>()

    fun getCachedChipMixes(interestId: String): List<HotShelf<Track>>? =
        chipMixCache[interestId]?.second?.takeIf { it.isNotEmpty() }

    /**
     * The moods of one genre tab (late night, deep cuts, live...), each a short search of the genre's own name,
     * so a tab's crate on Home holds several playlists instead of one. A mood that finds nothing new is dropped;
     * the songs are never repeated from one mood to the next. Kept in memory for the cache window.
     */
    suspend fun loadChipMixes(
        interest: TasteInterest,
        forceRefresh: Boolean = false
    ): List<HotShelf<Track>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        chipMixCache[interest.id]?.let { (savedAt, shelves) ->
            if (!forceRefresh && now - savedAt < CACHE_TTL_MS && shelves.isNotEmpty()) return@withContext shelves
        }
        val stem = if (interest.label.all { it.code < 0x250 }) {
            interest.label
        } else {
            interest.musicQuerySeed.substringBefore(' ')
        }
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val moods = listOf(
            Triple("late", "Late night $stem", "$stem late night"),
            Triple("deep", "$stem deep cuts", "$stem deep cuts hidden gems"),
            Triple("live", "$stem live", "$stem live session concert"),
            Triple("new", "New in $stem", "$stem new releases $year"),
            Triple("best", "$stem essentials", "$stem essentials best of")
        )
        val seen = HashSet<String>()
        val shelves = coroutineScope {
            moods.map { (slug, title, query) ->
                async { Triple(slug, title, runCatching { ytmProvider.search(query).take(16) }.getOrDefault(emptyList())) }
            }.map { it.await() }
        }.mapNotNull { (slug, title, hits) ->
            val fresh = hits.filter { seen.add(it.id) }
            if (fresh.size < 5) null else HotShelf(
                key = "stage_mix_${interest.id}_$slug",
                title = title,
                sourceLine = "YouTube Music",
                items = fresh.toRanked()
            )
        }
        if (shelves.isNotEmpty()) chipMixCache[interest.id] = now to shelves
        shelves
    }

    private suspend fun fetchDefaultMainstreamFallback(tastes: TastePreferences): Triple<List<Track>, String, String> =
        coroutineScope {
            val lbDeferred = async { fetchListenBrainzWeekly(count = 25) }
            val indiaDeferred = async {
                if (tastes.prefersIndiaCharts || tastes.hasBengaliPreference) {
                    fetchAppleIndiaChart()
                } else {
                    emptyList()
                }
            }
            val lb = lbDeferred.await()
            val india = indiaDeferred.await()
            val merged = (lb + india).distinctBy {
                "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}"
            }.take(16)
            val label = when {
                india.isNotEmpty() && lb.isNotEmpty() -> "ListenBrainz and India charts"
                lb.isNotEmpty() -> "ListenBrainz"
                india.isNotEmpty() -> "Apple Music India"
                else -> "ListenBrainz"
            }
            Triple(merged, "Hot right now", label)
        }

    suspend fun loadTop50Playlists(
        tastes: TastePreferences,
        forceRefresh: Boolean = false
    ): List<TopChartPlaylist> = withContext(Dispatchers.IO) {
        warmFromDisk()
        val now = System.currentTimeMillis()
        val specs = orderedPlaylistSpecs(tastes)

        val resolved = coroutineScope {
            specs.map { spec ->
                async {
                    val cached = playlistsCache[spec.id]
                    if (!forceRefresh && cached != null && now - cached.savedAtMs < CACHE_TTL_MS && cached.playlist.tracks.isNotEmpty()) {
                        cached.playlist
                    } else {
                        val tracks = fetchPlaylistTracks(spec)
                        if (tracks.isNotEmpty()) {
                            val built = TopChartPlaylist(
                                id = spec.id,
                                regionCode = spec.regionCode,
                                title = spec.title,
                                subtitle = "${tracks.size} songs, ${spec.cadenceLabel}",
                                sourceLine = spec.sourceLine,
                                tracks = tracks.take(50),
                                accentHex = spec.accentHex,
                                secondaryHex = spec.secondaryHex
                            )
                            playlistsCache[spec.id] = CachedPlaylistBucket(built, now)
                            built
                        } else {
                            cached?.playlist
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (resolved.isNotEmpty()) {
            persistToDisk()
        }
        resolved
    }

    private suspend fun fetchPlaylistTracks(spec: TopChartSpec): List<Track> {
        val raw = when (spec.kind) {
            ChartSourceKind.WORLD_LISTENBRAINZ -> {
                val lb = fetchListenBrainzWeekly(count = 50)
                if (lb.size >= 40) lb else (lb + fetchItunesCountryChart("us", "WORLD", "itw")).distinctBy {
                    "${it.title.lowercase(Locale.ROOT)}|${it.artist.lowercase(Locale.ROOT)}"
                }
            }
            ChartSourceKind.ITUNES_COUNTRY -> {
                val primary = fetchItunesCountryChart(spec.countryCode, spec.regionCode, "it_${spec.countryCode}")
                if (primary.isNotEmpty()) primary
                else if (spec.countryCode == "in") fetchAppleIndiaChart()
                else fetchAppleMarketingChart(spec.countryCode, spec.regionCode)
            }
            ChartSourceKind.ITUNES_GENRE -> {
                fetchItunesCountryChart(spec.countryCode, spec.regionCode, "it_${spec.countryCode}_g${spec.genreId}", spec.genreId)
            }
        }
        return raw.take(50)
    }

    private fun interleaveTracks(lists: List<List<Track>>, limit: Int): List<Track> {
        val seen = HashSet<String>()
        val out = ArrayList<Track>(limit)
        val maxSize = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxSize) {
            for (list in lists) {
                if (i >= list.size) continue
                val t = list[i]
                val key = "${t.title.trim().lowercase(Locale.ROOT)}|${t.artist.trim().lowercase(Locale.ROOT)}"
                if (seen.add(key)) {
                    out += t
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    private fun mainstreamCacheKey(chipId: String, tastes: TastePreferences): String {
        if (chipId != "for_you") return "mainstream_$chipId"
        val sig = tastes.interestsFor(TasteGroup.MUSIC).map { it.id }.sorted().joinToString("_")
        return if (sig.isBlank()) "mainstream_for_you" else "mainstream_for_you_$sig"
    }

    private enum class ChartSourceKind {
        WORLD_LISTENBRAINZ,
        ITUNES_COUNTRY,
        ITUNES_GENRE
    }

    private data class TopChartSpec(
        val id: String,
        val regionCode: String,
        val title: String,
        val cadenceLabel: String,
        val sourceLine: String,
        val kind: ChartSourceKind,
        val countryCode: String,
        val genreId: Int = 0,
        val accentHex: Long,
        val secondaryHex: Long
    )

    private fun orderedPlaylistSpecs(tastes: TastePreferences): List<TopChartSpec> {
        val world = TopChartSpec(
            id = "top50_world",
            regionCode = "WORLD",
            title = "World Top 50",
            cadenceLabel = "Weekly chart",
            sourceLine = "Most played worldwide on ListenBrainz",
            kind = ChartSourceKind.WORLD_LISTENBRAINZ,
            countryCode = "us",
            accentHex = 0xFF102A42L,
            secondaryHex = 0xFF1E4C75L
        )
        val india = TopChartSpec(
            id = "top50_in",
            regionCode = "INDIA",
            title = "India Top 50",
            cadenceLabel = "India chart",
            sourceLine = "Top songs in India",
            kind = ChartSourceKind.ITUNES_COUNTRY,
            countryCode = "in",
            accentHex = 0xFF471E14L,
            secondaryHex = 0xFF7B3823L
        )
        val pop = TopChartSpec(
            id = "top50_pop",
            regionCode = "POP",
            title = "Pop Hits Top 50",
            cadenceLabel = "Pop hits",
            sourceLine = "Top charting pop songs",
            kind = ChartSourceKind.ITUNES_GENRE,
            countryCode = "us",
            genreId = 14,
            accentHex = 0xFF0E393CL,
            secondaryHex = 0xFF1B6463L
        )
        val usa = TopChartSpec(
            id = "top50_us",
            regionCode = "USA",
            title = "USA Top 50",
            cadenceLabel = "United States chart",
            sourceLine = "Top songs in the United States",
            kind = ChartSourceKind.ITUNES_COUNTRY,
            countryCode = "us",
            accentHex = 0xFF33141EL,
            secondaryHex = 0xFF5D2335L
        )
        val uk = TopChartSpec(
            id = "top50_gb",
            regionCode = "UK",
            title = "UK Top 50",
            cadenceLabel = "United Kingdom chart",
            sourceLine = "Top songs in the United Kingdom",
            kind = ChartSourceKind.ITUNES_COUNTRY,
            countryCode = "gb",
            accentHex = 0xFF102B22L,
            secondaryHex = 0xFF1E4E3FL
        )
        val japan = TopChartSpec(
            id = "top50_jp",
            regionCode = "JAPAN",
            title = "Japan Top 50",
            cadenceLabel = "Japan chart",
            sourceLine = "Top songs in Japan",
            kind = ChartSourceKind.ITUNES_COUNTRY,
            countryCode = "jp",
            accentHex = 0xFF23192DL,
            secondaryHex = 0xFF412D54L
        )
        return if (tastes.prefersIndiaCharts) {
            listOf(india, world, pop, usa, uk, japan)
        } else {
            listOf(world, india, pop, usa, uk, japan)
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
            tastes.hasBengaliPreference && tastes.prefersIndiaCharts -> "Bengali and India on Radio Browser"
            tastes.prefersIndiaCharts -> "India and world on Radio Browser"
            else -> "Radio Browser"
        }
        if (res.tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket("Hot on radio", regionNote, res.tracks, now)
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
            return@withContext HotShelf("hot_hires", "Hi-res concerts", cached.sourceLine, cached.tracks.toRanked())
        }
        val topic = when (chipInterest) {
            TasteInterest.MUSIC_JAZZ -> "jazz"
            TasteInterest.MUSIC_ROCK -> "rock OR grateful"
            TasteInterest.MUSIC_BLUES -> "blues"
            TasteInterest.MUSIC_FOLK -> "folk OR acoustic"
            TasteInterest.MUSIC_ELECTRONIC, TasteInterest.MUSIC_AMBIENT -> "electronic OR ambient"
            TasteInterest.MUSIC_CLASSICAL -> "classical"
            TasteInterest.MUSIC_BENGALI, TasteInterest.MUSIC_OLD_HINDI, TasteInterest.MUSIC_GHAZAL -> "indian OR classical"
            else -> null
        }
        val tracks = archiveOrgProvider.loadWeeklyHotHiRes(topicFilter = topic, maxItems = 5)
        val sourceLine = "Internet Archive"
        if (tracks.isNotEmpty()) {
            tracksCache[key] = CachedTracksBucket("Hi-res concerts", sourceLine, tracks, now)
            persistToDisk()
            HotShelf("hot_hires", "Hi-res concerts", sourceLine, tracks.toRanked())
        } else if (cached != null && cached.tracks.isNotEmpty()) {
            HotShelf("hot_hires", "Hi-res concerts", cached.sourceLine, cached.tracks.toRanked())
        } else {
            HotShelf("hot_hires", "Hi-res concerts", sourceLine, emptyList())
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
            "Gutenberg and Internet Archive"
        } else {
            "Standard eBooks and Gutenberg"
        }

        if (books.isNotEmpty()) {
            booksCache[key] = CachedBooksBucket(sourceLine, books, now)
            persistToDisk()
            HotShelf("hot_ebooks", "Free classics", sourceLine, books.toRanked())
        } else if (cached != null && cached.books.isNotEmpty()) {
            HotShelf("hot_ebooks", "Free classics", cached.sourceLine, cached.books.toRanked())
        } else {
            HotShelf("hot_ebooks", "Free classics", sourceLine, emptyList())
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
            return@withContext HotShelf("hot_audiobooks", "Audiobooks", cached.sourceLine, cached.books.toRanked())
        }
        val isBengali = chipInterest == TasteInterest.BOOKS_BENGALI ||
            (chipInterest == null && TasteInterest.BOOKS_BENGALI.id in tastes.selectedIds)
        val topic = chipInterest?.takeIf { it != TasteInterest.BOOKS_BENGALI }?.label?.lowercase(Locale.ROOT)
        val books = archiveBooksProvider.loadHotAudiobooks(topic = topic, prefersBengali = isBengali, maxItems = 12)
        val sourceLine = "LibriVox"
        if (books.isNotEmpty()) {
            booksCache[key] = CachedBooksBucket(sourceLine, books, now)
            persistToDisk()
            HotShelf("hot_audiobooks", "Audiobooks", sourceLine, books.toRanked())
        } else if (cached != null && cached.books.isNotEmpty()) {
            HotShelf("hot_audiobooks", "Audiobooks", cached.sourceLine, cached.books.toRanked())
        } else {
            HotShelf("hot_audiobooks", "Audiobooks", sourceLine, emptyList())
        }
    }

    private suspend fun fetchListenBrainzWeekly(count: Int = 25): List<Track> {
        val url = "https://api.listenbrainz.org/1/stats/sitewide/recordings?range=this_week&count=$count"
        val body = executePoliteHttpGet(httpClient, url, "ListenBrainz", callTimeoutSec = 8L).getOrNull()
            ?: return emptyList()
        return runCatching { parseListenBrainzWeeklyJson(JSONObject(body)) }.getOrDefault(emptyList())
    }

    private suspend fun fetchAppleIndiaChart(): List<Track> {
        val url = "https://rss.marketingtools.apple.com/api/v2/in/music/most-played/15/songs.json"
        val body = executePoliteHttpGet(httpClient, url, "Apple Music Chart", callTimeoutSec = 6L).getOrNull()
            ?: return emptyList()
        return runCatching { parseAppleMusicRssJson(JSONObject(body)) }.getOrDefault(emptyList())
    }

    private suspend fun fetchAppleMarketingChart(countryCode: String, regionTag: String): List<Track> {
        val url = "https://rss.marketingtools.apple.com/api/v2/$countryCode/music/most-played/50/songs.json"
        val body = executePoliteHttpGet(httpClient, url, "Apple Music Chart", callTimeoutSec = 8L).getOrNull()
            ?: return emptyList()
        return runCatching {
            parseAppleMusicRssJson(JSONObject(body), regionTag = regionTag, idPrefix = "am_$countryCode")
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchItunesCountryChart(
        countryCode: String,
        regionTag: String,
        idPrefix: String,
        genreId: Int = 0
    ): List<Track> {
        val genreSegment = if (genreId > 0) "genre=$genreId/" else ""
        val url = "https://itunes.apple.com/$countryCode/rss/topsongs/limit=50/${genreSegment}json"
        val body = executePoliteHttpGet(httpClient, url, "iTunes Chart $countryCode", callTimeoutSec = 9L).getOrNull()
            ?: return emptyList()
        return runCatching {
            parseItunesRssJson(JSONObject(body), regionTag = regionTag, idPrefix = idPrefix)
        }.getOrDefault(emptyList())
    }

    private fun radioCacheKey(tastes: TastePreferences): String {
        val tags = tastes.interestsFor(TasteGroup.RADIO).map { it.id }.sorted().joinToString(",")
        return "radio_${tastes.prefersIndiaCharts}_${tastes.hasBengaliPreference}_$tags"
    }

    private fun <T> List<T>.toRanked(): List<RankedHotItem<T>> =
        mapIndexed { index, item -> RankedHotItem(rank = index + 1, item = item) }

    companion object {
        private const val CACHE_FILE_NAME = "hot_charts_cache_v3.json"
        private const val CACHE_TTL_MS = 4 * 60 * 60 * 1000L

        fun buildYtmSearchUri(title: String, artist: String): String {
            val q = "$title $artist".trim()
            val encoded = runCatching { URLEncoder.encode(q, "UTF-8") }.getOrDefault(q)
            return "ytmsearch://resolve?q=$encoded"
        }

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
                    title = "Hot for you",
                    sourceLine = "Most played on this phone",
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
                            codecLabel = "${group.size} plays",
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
                title = "Hot for you",
                sourceLine = "Most played on this phone",
                items = ranked
            )
        }

        /**
         * Computes the offline "Hot for you" books from reading progress & saved shelf within the last 30 days.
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
                title = "Hot for you",
                sourceLine = "Most read on this phone",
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
                    sideCode = "Hot",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = buildYtmSearchUri(title, artist),
                    artworkUri = artUrl,
                    codecLabel = if (listens > 0) "$listens plays" else "Chart",
                    formatShort = "Hot",
                    yearLabel = "This week",
                    linerNote = "Plays through YouTube Music"
                )
            }
            return out
        }

        fun parseAppleMusicRssJson(
            root: JSONObject,
            regionTag: String = "INDIA",
            idPrefix: String = "am_in"
        ): List<Track> {
            val results = root.optJSONObject("feed")?.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val title = r.optString("name").trim().takeIf { it.isNotBlank() } ?: continue
                val artist = r.optString("artistName").trim().ifBlank { "Various Artists" }
                val art = r.optString("artworkUrl100").trim()
                    .replace("100x100bb", "1000x1000bb")
                    .takeIf { it.startsWith("http") }
                val id = r.optString("id").trim().ifBlank { "${title.hashCode()}" }
                out += Track(
                    id = "${idPrefix}_$id",
                    title = title,
                    artist = artist,
                    album = "$regionTag Top Chart",
                    catalogNumber = "${regionTag.take(2)}-${(i + 1).toString().padStart(2, '0')}",
                    sideCode = "TOP 50",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = buildYtmSearchUri(title, artist),
                    artworkUri = art,
                    codecLabel = "$regionTag CHART",
                    formatShort = "TOP 50",
                    yearLabel = regionTag,
                    linerNote = "Plays through YouTube Music"
                )
            }
            return out
        }

        fun parseItunesRssJson(
            root: JSONObject,
            regionTag: String = "TOP",
            idPrefix: String = "it"
        ): List<Track> {
            val entries = root.optJSONObject("feed")?.optJSONArray("entry") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val title = e.optJSONObject("im:name")?.optString("label")?.trim()
                    ?.takeIf { it.isNotBlank() } ?: continue
                val artist = e.optJSONObject("im:artist")?.optString("label")?.trim()
                    ?.ifBlank { "Various Artists" } ?: "Various Artists"
                val album = e.optJSONObject("im:collection")?.optJSONObject("im:name")
                    ?.optString("label")?.trim()?.takeIf { it.isNotBlank() }
                    ?: "$regionTag Top 50"
                val images = e.optJSONArray("im:image")
                var bestArt: String? = null
                if (images != null && images.length() > 0) {
                    bestArt = images.optJSONObject(images.length() - 1)
                        ?.optString("label")
                        ?.trim()
                        ?.replace("170x170bb", "1000x1000bb")
                        ?.replace("60x60bb", "1000x1000bb")
                        ?.takeIf { it.startsWith("http") }
                }
                val idObj = e.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")?.trim()
                val rawId = idObj?.takeIf { it.isNotBlank() } ?: "${title.hashCode()}_$i"
                out += Track(
                    id = "${idPrefix}_$rawId",
                    title = title,
                    artist = artist,
                    album = album,
                    catalogNumber = "${regionTag.take(2)}-${(i + 1).toString().padStart(2, '0')}",
                    sideCode = "TOP 50",
                    durationMs = 210_000L,
                    sourceType = SourceType.YTM,
                    mediaUri = buildYtmSearchUri(title, artist),
                    artworkUri = bestArt,
                    codecLabel = "$regionTag CHART",
                    formatShort = "TOP 50",
                    yearLabel = regionTag,
                    linerNote = "Plays through YouTube Music"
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
