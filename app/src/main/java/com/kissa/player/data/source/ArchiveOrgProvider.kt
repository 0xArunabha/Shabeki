package com.kissa.player.data.source

import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Free public Hi-Res & CD-quality lossless provider backed by Internet Archive (`archive.org`).
 * Requires zero API keys or user login and streams 24-bit & 16-bit FLAC recordings directly over HTTPS.
 */
class ArchiveOrgProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()
) : MusicProvider {

    override val sourceType: SourceType = SourceType.ARCHIVE_ORG

    private val metadataCache = ConcurrentHashMap<String, List<Track>>()
    private val searchCache = ConcurrentHashMap<String, List<Track>>()

    override suspend fun loadCatalog(): List<Track> = emptyList()

    /**
     * Loads featured live 24-bit / 16-bit FLAC concerts and recordings from Archive.org
     * for Lounge discovery without any hardcoded fake tracks or artist names.
     */
    suspend fun loadFeaturedHiResPressings(): List<Track> = withContext(Dispatchers.IO) {
        searchCache[FEATURED_CACHE_KEY]?.let { return@withContext it }
        val query = """collection:(etree OR netlabels) AND format:"24bit Flac" AND avg_rating:[4 TO 5] $NON_MUSIC_EXCLUSION_CLAUSE"""
        val results = executeArchiveSearch(
            rawLucasQuery = query,
            maxItems = 6,
            tracksPerItem = 3,
            totalLimit = 14
        )
        if (results.isNotEmpty()) {
            searchCache[FEATURED_CACHE_KEY] = results
        }
        results
    }

    private val searchHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .callTimeout(6L, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private val metadataHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .callTimeout(5L, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    suspend fun loadWeeklyHotHiRes(
        topicFilter: String? = null,
        maxItems: Int = 5
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanTopic = topicFilter?.trim()?.takeIf { it.isNotBlank() }
        val cacheKey = "hot_weekly_${cleanTopic.orEmpty().lowercase()}_$maxItems"
        searchCache[cacheKey]?.let { return@withContext it }

        val topicClause = cleanTopic?.let { t ->
            val sanitized = t.replace("\"", " ").replace("(", " ").replace(")", " ").trim()
            if (sanitized.isNotBlank()) "($sanitized) AND " else ""
        }.orEmpty()
        val query = """${topicClause}mediatype:audio AND (collection:etree OR collection:netlabels) AND format:("24bit Flac" OR "Flac") $NON_MUSIC_EXCLUSION_CLAUSE"""
        var results = executeArchiveSearch(
            rawLucasQuery = query,
            maxItems = maxItems + 3,
            tracksPerItem = 2,
            totalLimit = maxItems * 2,
            sortSpec = "week+desc"
        )
        if (results.isEmpty() && cleanTopic != null) {
            val broadQuery = """mediatype:audio AND (collection:etree OR collection:netlabels) AND format:("24bit Flac" OR "Flac") $NON_MUSIC_EXCLUSION_CLAUSE"""
            results = executeArchiveSearch(
                rawLucasQuery = broadQuery,
                maxItems = maxItems + 3,
                tracksPerItem = 2,
                totalLimit = maxItems * 2,
                sortSpec = "week+desc"
            )
        }
        if (results.isNotEmpty()) {
            searchCache[cacheKey] = results
        }
        results
    }

    override suspend fun search(query: String): List<Track> = search(query, maxItems = 8)

    suspend fun search(query: String, maxItems: Int = 8): List<Track> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val effectiveItems = maxItems.coerceIn(1, 12)
        val cacheKey = "${clean.lowercase()}:$effectiveItems"
        searchCache[cacheKey]?.let { return@withContext it }

        val escaped = clean
            .replace("\"", " ")
            .replace("(", " ")
            .replace(")", " ")
            .trim()
        val lucene = """($escaped) AND mediatype:audio AND """ +
            """(collection:etree OR collection:netlabels OR collection:audio_music OR subject:(music OR jazz OR classical OR ambient OR acoustic OR live)) """ +
            """AND format:("24bit Flac" OR "Flac") $NON_MUSIC_EXCLUSION_CLAUSE"""

        val tracks = executeArchiveSearch(
            rawLucasQuery = lucene,
            maxItems = effectiveItems,
            tracksPerItem = Int.MAX_VALUE,
            totalLimit = 120
        )
        if (tracks.isNotEmpty()) {
            searchCache[cacheKey] = tracks
        }
        tracks
    }

    suspend fun loadFullAlbum(identifier: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        val doc = ArchiveSearchDoc(
            identifier = identifier,
            title = identifier,
            creator = "Archive Artist",
            yearLabel = "ARCHIVE"
        )
        val cached = metadataCache[identifier]
        if (!cached.isNullOrEmpty()) return@withContext Result.success(attachCachedSpecs(cached))
        executePoliteHttpGet(
            httpClient = httpClient,
            url = "https://archive.org/metadata/$identifier",
            sourceName = "Archive.org",
            callTimeoutSec = 5L
        )
            .mapCatching { body ->
                val tracks = attachCachedSpecs(parseArchiveMetadataJson(doc, JSONObject(body)))
                if (tracks.isNotEmpty()) metadataCache[identifier] = tracks
                tracks
            }
    }

    /**
     * Attaches any cached [FlacStreamSpec] telemetry to [track] without performing network I/O.
     */
    fun attachCachedSpec(track: Track): Track = attachCachedFlacSpec(track)

    /**
     * Attaches cached [FlacStreamSpec] telemetry across a list of tracks without network I/O.
     */
    fun attachCachedSpecs(tracks: List<Track>): List<Track> = attachCachedFlacSpecs(tracks)

    /**
     * Lazily probes the FLAC header over HTTP Range (`bytes=0-41`) if not cached yet and returns
     * an enriched copy of [track] when STREAMINFO is decoded.
     */
    suspend fun probeAndAttachFlacSpec(track: Track): Track {
        if (track.sourceType != SourceType.ARCHIVE_ORG &&
            !track.mediaUri.endsWith(".flac", ignoreCase = true)
        ) {
            return track
        }
        val cached = FlacHeaderProber.getCached(track.mediaUri)
        if (cached != null) return applyFlacSpec(track, cached)
        val probed = FlacHeaderProber.probeUrl(track.mediaUri, metadataHttpClient) ?: return track
        return applyFlacSpec(track, probed)
    }

    private suspend fun executeArchiveSearch(
        rawLucasQuery: String,
        maxItems: Int,
        tracksPerItem: Int,
        totalLimit: Int,
        sortSpec: String = "downloads+desc"
    ): List<Track> = coroutineScope {
        val items = runCatching {
            val encoded = URLEncoder.encode(rawLucasQuery, "UTF-8")
            val url = "https://archive.org/advancedsearch.php?q=$encoded" +
                "&fl[]=identifier,title,creator,year,date,downloads,collection,subject,description,mediatype" +
                "&sort[]=$sortSpec&rows=$maxItems&output=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            searchHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList<ArchiveSearchDoc>()
                val body = resp.body?.string() ?: return@runCatching emptyList<ArchiveSearchDoc>()
                parseSearchDocs(JSONObject(body))
            }
        }.getOrDefault(emptyList())

        if (items.isEmpty()) return@coroutineScope emptyList()

        val deferred = items.map { doc ->
            async(Dispatchers.IO) {
                fetchTracksForItem(doc).take(tracksPerItem)
            }
        }
        deferred.flatMap { it.await() }.distinctBy { it.id }.take(totalLimit)
    }

    private fun fetchTracksForItem(doc: ArchiveSearchDoc): List<Track> {
        metadataCache[doc.identifier]?.let { return attachCachedSpecs(it) }
        val loaded = runCatching {
            val req = Request.Builder()
                .url("https://archive.org/metadata/${doc.identifier}")
                .header("User-Agent", USER_AGENT)
                .build()
            metadataHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList<Track>()
                val body = resp.body?.string() ?: return@runCatching emptyList<Track>()
                attachCachedSpecs(parseArchiveMetadataJson(doc, JSONObject(body)))
            }
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) {
            metadataCache[doc.identifier] = loaded
        }
        return loaded
    }

    data class ArchiveSearchDoc(
        val identifier: String,
        val title: String,
        val creator: String,
        val yearLabel: String
    )

    companion object {
        private const val USER_AGENT = "ShabekiPlayer/1.0.0"
        private const val FEATURED_CACHE_KEY = "__featured_hires_v2__"
        private const val NON_MUSIC_EXCLUSION_CLAUSE =
            """-collection:(librivoxaudio OR audio_bookspoetry OR podcasts OR opensource_audio OR radio OR spiritualityandreligion OR oldtimeradio OR 78rpm_spoken OR audio_tech OR newsandpublicaffairs OR audio_religion) """ +
                """-subject:(audiobook OR "audio book" OR spoken OR "spoken word" OR lecture OR "poetry reading" OR "book reading" OR sermon OR speech OR interview OR podcast OR talk OR storytelling OR bible OR drama OR monologue)"""

        private val SPOKEN_COLLECTIONS = setOf(
            "librivoxaudio",
            "audio_bookspoetry",
            "podcasts",
            "opensource_audio",
            "radio",
            "spiritualityandreligion",
            "oldtimeradio",
            "78rpm_spoken",
            "audio_tech",
            "newsandpublicaffairs",
            "audio_religion"
        )

        private val SPOKEN_ITEM_REGEX = Regex(
            """\b(audiobook|audio\s+book|librivox|spoken\s+word|spokenword|poetry\s+reading|read\s+by|narrated\s+by|dharma\s+talk|lecture|sermon|homily|podcast|interview|q\s*&\s*a|symposium|fireside\s+chat|storytelling|story\s+reading|book\s+reading|dramatic\s+reading|monologue|audiopoetry|panel\s+discussion|discussion\s+on|talk\s+show|radio\s+drama|bible\s+study|scripture\s+reading|chapter\s+\d+)\b""",
            RegexOption.IGNORE_CASE
        )

        private val SPOKEN_SUBJECT_TOKENS = setOf(
            "audiobook",
            "audiobooks",
            "audio book",
            "audio books",
            "spoken word",
            "spoken",
            "poetry reading",
            "reading",
            "readings",
            "lecture",
            "lectures",
            "sermon",
            "sermons",
            "speech",
            "speeches",
            "podcast",
            "podcasts",
            "storytelling",
            "librivox",
            "old time radio",
            "talk"
        )

        private val SPOKEN_TRACK_REGEX = Regex(
            """\b(chapter\s+\d+|ch\.?\s*\d+|preface|foreword|epilogue|prologue|audiobook|librivox|narrated\s+by|read\s+by|spoken\s+word|stage\s+banter|crowd\s+banter|tuning\s*/?\s*banter)\b""",
            RegexOption.IGNORE_CASE
        )

        private val EXPLICIT_24BIT_REGEX = Regex(
            """(?:^|[^0-9])24\s*[-_]?\s*bit(?:$|[^a-z0-9])|(?:^|[^0-9])24\s*[-_/]\s*(?:(?:44(?:\.1)?|48|88(?:\.2)?|96|176(?:\.4)?|192)\s*k(?:hz)?|(?:88\.2|96|176\.4|192))(?:$|[^a-z0-9])""",
            RegexOption.IGNORE_CASE
        )

        internal fun isDeclared24BitFlac(formatStr: String, fileName: String): Boolean {
            if (formatStr.equals("24bit Flac", ignoreCase = true) ||
                EXPLICIT_24BIT_REGEX.containsMatchIn(formatStr)
            ) {
                return true
            }
            return EXPLICIT_24BIT_REGEX.containsMatchIn(fileName)
        }

        fun applyFlacSpec(track: Track, spec: FlacStreamSpec): Track = track.copy(
            sampleRateHz = spec.sampleRateHz,
            bitDepth = spec.bitDepth,
            codecLabel = spec.formatCodecLabel(),
            formatShort = spec.formatBitAndRateBadge()
        )

        fun attachCachedFlacSpec(track: Track): Track {
            val spec = FlacHeaderProber.getCached(track.mediaUri) ?: return track
            return applyFlacSpec(track, spec)
        }

        fun attachCachedFlacSpecs(tracks: List<Track>): List<Track> =
            if (tracks.isEmpty()) tracks else tracks.map(::attachCachedFlacSpec)

        private fun extractStringList(raw: Any?): List<String> = when (raw) {
            is org.json.JSONArray -> buildList {
                for (i in 0 until raw.length()) {
                    val v = raw.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            is String -> raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }

        internal fun isSpokenOrNonMusic(
            collections: List<String>,
            subjects: List<String>,
            title: String,
            creator: String,
            description: String = "",
            identifier: String = ""
        ): Boolean {
            if (collections.any { it.lowercase() in SPOKEN_COLLECTIONS }) return true
            if (subjects.any { subj ->
                    val low = subj.lowercase().trim()
                    low in SPOKEN_SUBJECT_TOKENS || SPOKEN_ITEM_REGEX.containsMatchIn(low)
                }
            ) return true
            val combinedText = "$identifier $title $creator ${description.take(600)}"
            return SPOKEN_ITEM_REGEX.containsMatchIn(combinedText)
        }

        fun parseSearchDocs(root: JSONObject): List<ArchiveSearchDoc> {
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
            val out = mutableListOf<ArchiveSearchDoc>()
            for (i in 0 until docs.length()) {
                val obj = docs.optJSONObject(i) ?: continue
                val id = obj.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: id
                val creatorRaw = obj.opt("creator")
                val creator = when (creatorRaw) {
                    is org.json.JSONArray -> creatorRaw.optString(0).ifBlank { "Archive Artist" }
                    is String -> creatorRaw.ifBlank { "Archive Artist" }
                    else -> "Archive Artist"
                }
                val collections = extractStringList(obj.opt("collection"))
                val subjects = extractStringList(obj.opt("subject"))
                val description = obj.optString("description")
                if (isSpokenOrNonMusic(collections, subjects, title, creator, description, id)) {
                    continue
                }
                val year = obj.optString("year").takeIf { it.isNotBlank() }
                    ?: obj.optString("date").takeIf { it.length >= 4 }?.take(4)
                    ?: "ARCHIVE"
                out += ArchiveSearchDoc(id, title, creator, year)
            }
            return out
        }

        fun parseArchiveMetadataJson(doc: ArchiveSearchDoc, root: JSONObject): List<Track> {
            val server = root.optString("server").takeIf { it.isNotBlank() } ?: "archive.org"
            val dir = root.optString("dir").takeIf { it.isNotBlank() } ?: "/download/${doc.identifier}"
            val files = root.optJSONArray("files") ?: return emptyList()
            val metaObj = root.optJSONObject("metadata")

            val resolvedAlbum = metaObj?.optString("title")?.takeIf { it.isNotBlank() } ?: doc.title
            val resolvedArtist = when (val c = metaObj?.opt("creator")) {
                is org.json.JSONArray -> c.optString(0).ifBlank { doc.creator }
                is String -> c.ifBlank { doc.creator }
                else -> doc.creator
            }
            if (isSpokenOrNonMusic(
                    collections = extractStringList(metaObj?.opt("collection")),
                    subjects = extractStringList(metaObj?.opt("subject")),
                    title = resolvedAlbum,
                    creator = resolvedArtist,
                    description = metaObj?.optString("description").orEmpty(),
                    identifier = doc.identifier
                )
            ) {
                return emptyList()
            }
            val artworkUrl = "https://archive.org/services/img/${doc.identifier}"

            // Prefer 24-bit FLAC files when an item contains multiple encodings
            val allFlac = mutableListOf<JSONObject>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val fmt = f.optString("format")
                val name = f.optString("name")
                if ((fmt.equals("24bit Flac", ignoreCase = true) ||
                        fmt.equals("Flac", ignoreCase = true) ||
                        name.endsWith(".flac", ignoreCase = true)) &&
                    !name.contains("sample", ignoreCase = true)
                ) {
                    allFlac += f
                }
            }
            val has24Bit = allFlac.any {
                isDeclared24BitFlac(it.optString("format"), it.optString("name"))
            }
            val selectedFiles = if (has24Bit) {
                val hi24 = allFlac.filter {
                    isDeclared24BitFlac(it.optString("format"), it.optString("name"))
                }
                hi24.ifEmpty { allFlac }
            } else {
                allFlac
            }

            return selectedFiles.mapIndexedNotNull { idx, f ->
                val fileName = f.optString("name").takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                val encodedPath = fileName.split("/").joinToString("/") { seg ->
                    URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
                }
                val streamUrl = "https://$server$dir/$encodedPath"
                val fmtStr = f.optString("format")
                val cachedSpec = FlacHeaderProber.getCached(streamUrl)
                val isDeclared24 = isDeclared24BitFlac(fmtStr, fileName)
                val bitTag = when {
                    cachedSpec != null -> cachedSpec.formatCodecLabel()
                    isDeclared24 -> "24-BIT FLAC"
                    else -> "FLAC"
                }
                val formatShort = cachedSpec?.formatBitAndRateBadge() ?: bitTag
                val bitDepth = cachedSpec?.bitDepth ?: if (isDeclared24) 24 else null
                val sampleRateHz = cachedSpec?.sampleRateHz
                val durationMs = parseLengthMs(f.optString("length")) ?: 240_000L
                val trackNumStr = f.optString("track").ifBlank { (idx + 1).toString() }
                val rawTitle = f.optString("title").takeIf { it.isNotBlank() }
                    ?: fileName.substringAfterLast('/').substringBeforeLast('.')
                        .replace('_', ' ')
                        .trim()
                if (SPOKEN_TRACK_REGEX.containsMatchIn("$rawTitle $fileName")) {
                    return@mapIndexedNotNull null
                }

                Track(
                    id = "ia_${doc.identifier}_${fileName.hashCode()}",
                    title = rawTitle,
                    artist = f.optString("artist").takeIf { it.isNotBlank() } ?: resolvedArtist,
                    album = f.optString("album").takeIf { it.isNotBlank() } ?: resolvedAlbum,
                    catalogNumber = "IA-${doc.identifier.take(6).uppercase()}",
                    sideCode = "H${trackNumStr.take(2)}",
                    durationMs = durationMs,
                    sourceType = SourceType.ARCHIVE_ORG,
                    mediaUri = streamUrl,
                    artworkUri = artworkUrl,
                    folderName = doc.identifier,
                    codecLabel = bitTag,
                    formatShort = formatShort,
                    yearLabel = doc.yearLabel,
                    linerNote = "Internet Archive · ${doc.identifier} ($bitTag, lossless public stream).",
                    sampleRateHz = sampleRateHz,
                    bitDepth = bitDepth
                )
            }
        }

        private fun parseLengthMs(raw: String?): Long? {
            val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (clean.contains(':')) {
                val parts = clean.split(':').mapNotNull { it.toDoubleOrNull() }
                return when (parts.size) {
                    2 -> ((parts[0] * 60 + parts[1]) * 1000.0).toLong()
                    3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000.0).toLong()
                    else -> null
                }
            }
            return clean.toDoubleOrNull()?.let { (it * 1000.0).toLong().coerceAtLeast(1000L) }
        }
    }
}
