package com.kissa.player.data.source

import com.kissa.player.data.model.BookEdition
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.DostoyCatalogFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Modern & contemporary popular books catalog backed by Open Library metadata and
 * officially free open-license editions where available.
 *
 * Commercial copyrighted titles expose honest preview/library metadata, external sample
 * links, and support attaching the user's own local EPUB/TXT or audio files without
 * misrepresenting unavailable full texts.
 */
class ModernBooksProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    baseUrl: String = OPEN_LIBRARY_BASE_URL
) : BookSourceProvider {
    private val apiBaseUrl: String = baseUrl.trimEnd('/')
    override val sourceId: String = SOURCE_ID
    override val sourceName: String = SOURCE_NAME
    override val supportedMediaTypes: Set<BookMediaType> = setOf(BookMediaType.EBOOK)

    private val searchCache = ConcurrentHashMap<String, BookSearchPage>()
    private val descriptionCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedEssentials: List<BookItem>? = null

    suspend fun loadModernEssentials(): List<BookItem> = withContext(Dispatchers.IO) {
        cachedEssentials?.let { return@withContext it }

        val curated = CURATED_MODERN_BOOKS.map(::tagAsOpenLibrary).toMutableList()
        val existingKeys = curated.mapTo(HashSet()) { normalizedKey(it.title, it.author) }

        val trending = fetchTrendingModernBooks(limit = 24)
            .filter { item -> normalizedKey(item.title, item.author) !in existingKeys }
            .take(8)

        val combined = curated + trending
        if (trending.isNotEmpty()) {
            cachedEssentials = combined
        }
        combined
    }

    fun searchInstantMatches(request: BookSearchRequest): List<BookItem> {
        if (request.filter == DostoyCatalogFilter.AUDIOBOOK) return emptyList()
        val clean = request.query.trim()
        if (clean.isEmpty()) return emptyList()
        val rawMatches = findCuratedMatches(clean).map(::tagAsOpenLibrary)
        val langFiltered = rawMatches.filter { book -> BookMergeEngine.matchesLanguageFilter(book, request.language) }
        return when (request.filter) {
            DostoyCatalogFilter.ALL,
            DostoyCatalogFilter.MODERN -> langFiltered
            DostoyCatalogFilter.EBOOK -> langFiltered.filter { it.hasInAppContent }
            DostoyCatalogFilter.AUDIOBOOK -> emptyList()
        }
    }

    override suspend fun search(request: BookSearchRequest): BookSearchPage = withContext(Dispatchers.IO) {
        if (request.filter == DostoyCatalogFilter.AUDIOBOOK) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val clean = request.query.trim()
        if (clean.isEmpty()) return@withContext BookSearchPage(sourceId, sourceName, emptyList())

        val page = request.page.coerceAtLeast(1)
        val pageSize = request.pageSize.coerceAtLeast(20)
        val cacheKey = "${clean.lowercase(Locale.ROOT)}|${request.language.name}|$page|$pageSize"
        searchCache[cacheKey]?.let { return@withContext it }

        val curatedMatches = if (page == 1) {
            findCuratedMatches(clean)
                .map(::tagAsOpenLibrary)
                .filter { BookMergeEngine.matchesLanguageFilter(it, request.language) }
        } else {
            emptyList()
        }

        if (request.filter == DostoyCatalogFilter.EBOOK) {
            val openOnly = curatedMatches.filter { it.hasInAppContent }
            return@withContext BookSearchPage(sourceId, sourceName, openOnly, hasMore = false)
        }

        val remoteResult = fetchSearchModernBooks(
            query = clean,
            language = request.language,
            page = page,
            pageSize = pageSize
        )
        val remoteItems = remoteResult.getOrDefault(emptyList())
        val combined = mergeDistinctBooks(curatedMatches, remoteItems)
        val hasMore = remoteItems.size >= pageSize
        val pageResult = BookSearchPage(
            sourceId = sourceId,
            sourceName = sourceName,
            items = combined,
            hasMore = hasMore,
            nextPage = if (hasMore) page + 1 else null,
            errorMessage = remoteResult.exceptionOrNull()?.message
        )
        if (pageResult.errorMessage == null && pageResult.items.isNotEmpty()) {
            searchCache[cacheKey] = pageResult
        }
        pageResult
    }

    override suspend fun loadDetails(book: BookItem): BookDetailsResult = withContext(Dispatchers.IO) {
        val workKey = extractWorkKey(book.externalUrl) ?: return@withContext BookDetailsResult(book)
        val cachedDesc = descriptionCache[workKey]
        if (!cachedDesc.isNullOrBlank()) {
            val enriched = if (cachedDesc.length > book.description.length) book.copy(description = cachedDesc) else book
            return@withContext BookDetailsResult(enriched)
        }
        val res = fetchWorkDescription(workKey)
        val desc = res.getOrNull()
        if (!desc.isNullOrBlank()) {
            descriptionCache[workKey] = desc
            BookDetailsResult(book.copy(description = desc))
        } else {
            BookDetailsResult(book, errorMessage = res.exceptionOrNull()?.message)
        }
    }

    suspend fun searchModernBooks(query: String): List<BookItem> =
        search(BookSearchRequest(query = query, filter = DostoyCatalogFilter.ALL)).items

    fun searchOpenModernBooks(query: String): List<BookItem> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return findCuratedMatches(clean).map(::tagAsOpenLibrary).filter { it.hasInAppContent }
    }

    suspend fun loadHotTrendingBooks(
        topic: String? = null,
        language: BookLanguageFilter = BookLanguageFilter.ALL,
        limit: Int = 14
    ): List<BookItem> = withContext(Dispatchers.IO) {
        val cleanTopic = topic?.trim()?.takeIf { it.isNotBlank() }
        if (cleanTopic == null && language == BookLanguageFilter.ALL) {
            val url = "$apiBaseUrl/trending/weekly.json?limit=$limit"
            val body = executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L).getOrNull()
            if (!body.isNullOrBlank()) {
                val parsed = runCatching {
                    parseOpenLibraryWorksArray(
                        root = JSONObject(body),
                        arrayKey = "works",
                        minPublishYear = 0
                    )
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return@withContext parsed.take(limit)
            }
            return@withContext fetchTrendingModernBooks(limit)
        }
        val query = cleanTopic ?: language.label
        val encoded = URLEncoder.encode(query, "UTF-8")
        val langQuery = openLibraryLanguageParam(language)
        val fields = "key,title,author_name,first_publish_year,cover_i,ebook_access,language,first_sentence"
        val url = "$apiBaseUrl/search.json?q=$encoded$langQuery&sort=trending&limit=$limit&fields=$fields"
        executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L).mapCatching { body ->
            parseOpenLibraryWorksArray(
                root = JSONObject(body),
                arrayKey = "docs",
                minPublishYear = 0,
                allowNonLatin = language != BookLanguageFilter.ALL && language != BookLanguageFilter.ENGLISH,
                preferredLanguage = language
            )
        }.getOrDefault(emptyList())
    }

    suspend fun loadModernBookDetails(book: BookItem): BookItem = loadDetails(book).book

    private suspend fun fetchTrendingModernBooks(limit: Int): List<BookItem> {
        val url = "$apiBaseUrl/trending/now.json?limit=$limit"
        val body = executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L).getOrNull() ?: return emptyList()
        return runCatching {
            parseOpenLibraryWorksArray(
                root = JSONObject(body),
                arrayKey = "works",
                minPublishYear = 1990
            )
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchSearchModernBooks(
        query: String,
        language: BookLanguageFilter,
        page: Int,
        pageSize: Int
    ): Result<List<BookItem>> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val offset = (page - 1) * pageSize
        val langQuery = openLibraryLanguageParam(language)
        val fields = "key,title,author_name,first_publish_year,cover_i,ebook_access,language,first_sentence"
        val url = "$apiBaseUrl/search.json?q=$encoded$langQuery&limit=$pageSize&offset=$offset&fields=$fields"
        return executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L).mapCatching { body ->
            parseOpenLibraryWorksArray(
                root = JSONObject(body),
                arrayKey = "docs",
                minPublishYear = 1970,
                allowNonLatin = language != BookLanguageFilter.ALL && language != BookLanguageFilter.ENGLISH,
                preferredLanguage = language
            )
        }
    }

    private suspend fun fetchWorkDescription(workKey: String): Result<String?> {
        val normalized = if (workKey.startsWith("/")) workKey else "/works/$workKey"
        return executePoliteHttpGet(httpClient, "$apiBaseUrl$normalized.json", sourceName)
            .mapCatching { body -> parseWorkDescriptionJson(JSONObject(body)) }
    }

    companion object {
        const val SOURCE_ID = "openlibrary"
        const val SOURCE_NAME = "Open Library"
        const val OPEN_LIBRARY_BASE_URL = "https://openlibrary.org"

        private val EXCLUDED_TRENDING_TERMS = setOf(
            "workbook", "study guide", "summary of", "exam", "test prep", "textbook",
            "drawing for secondary", "manual of", "syllabus", "pdf download"
        )

        private val CURATED_MODERN_BOOKS: List<BookItem> = listOf(
            BookItem(
                id = "ol_OL22255847W",
                title = "The Almanack of Naval Ravikant",
                author = "Eric Jorgenson",
                mediaType = BookMediaType.EBOOK,
                description = "A curated guide to wealth and happiness gathered from Naval Ravikant's essays, podcasts, and threads. Officially released free by Eric Jorgenson.",
                coverUri = openLibraryCoverUrl(10449931L),
                yearLabel = "2020",
                language = "English",
                sourceFormat = "EPUB",
                downloadUrl = "https://navalmanack.s3.amazonaws.com/Eric-Jorgenson_The-Almanack-of-Naval-Ravikant_EBOOK_v103.epub",
                externalUrl = "https://www.navalmanack.com/"
            ),
            modernPreviewBook(
                workId = "OL21237606W",
                title = "Think Like a Monk",
                author = "Jay Shetty",
                year = "2020",
                coverId = 10355397L,
                ebookAccess = "printdisabled",
                description = "Jay Shetty distills timeless monastic wisdom into practical daily habits for overcoming negativity, finding purpose, and cultivating calm focus."
            ),
            modernPreviewBook(
                workId = "OL21640039W",
                title = "The Psychology of Money",
                author = "Morgan Housel",
                year = "2020",
                coverId = 10389354L,
                ebookAccess = "printdisabled",
                description = "Timeless lessons on wealth, greed, and happiness — 19 short stories exploring the behavioral psychology behind everyday financial decisions."
            ),
            modernPreviewBook(
                workId = "OL2010879W",
                title = "Rich Dad Poor Dad",
                author = "Robert T. Kiyosaki",
                year = "1997",
                coverId = 8315603L,
                ebookAccess = "borrowable",
                description = "Contrasts two opposing philosophies on money, assets, liabilities, and financial literacy shaped through Kiyosaki's upbringing."
            ),
            modernPreviewBook(
                workId = "OL1968368W",
                title = "The 48 Laws of Power",
                author = "Robert Greene",
                year = "1998",
                coverId = 6424160L,
                ebookAccess = "borrowable",
                description = "Draws on 3,000 years of political strategy, historical biography, and statecraft to examine the timeless dynamics of influence and power."
            ),
            modernPreviewBook(
                workId = "OL17930368W",
                title = "Atomic Habits",
                author = "James Clear",
                year = "2018",
                coverId = 12539702L,
                ebookAccess = "printdisabled",
                description = "An actionable framework for compounding 1% daily improvements by reshaping cue, craving, response, and reward systems."
            ),
            modernPreviewBook(
                workId = "OL17713267W",
                title = "Deep Work",
                author = "Cal Newport",
                year = "2016",
                coverId = 7988607L,
                ebookAccess = "printdisabled",
                description = "Makes the case for distraction-free concentration as a rare modern superpower for mastering complex work in less time."
            ),
            modernPreviewBook(
                workId = "OL17075811W",
                title = "Sapiens",
                author = "Yuval Noah Harari",
                year = "2011",
                coverId = 8634250L,
                ebookAccess = "borrowable",
                description = "Traces human history from early foragers through the Cognitive, Agricultural, and Scientific Revolutions."
            ),
            modernPreviewBook(
                workId = "OL15992072W",
                title = "Thinking, Fast and Slow",
                author = "Daniel Kahneman",
                year = "2011",
                coverId = 13290711L,
                ebookAccess = "borrowable",
                description = "Nobel laureate Daniel Kahneman contrasts fast intuitive thinking with slow deliberate reasoning across human judgment and bias."
            ),
            modernPreviewBook(
                workId = "OL19744000W",
                title = "The Courage to Be Disliked",
                author = "Ichiro Kishimi & Fumitake Koga",
                year = "2013",
                coverId = 10873626L,
                ebookAccess = "borrowable",
                description = "A philosophical dialogue introducing Adlerian psychology — letting go of others' expectations to build self-determination and freedom."
            )
        )

        private fun modernPreviewBook(
            workId: String,
            title: String,
            author: String,
            year: String,
            coverId: Long,
            ebookAccess: String,
            description: String
        ): BookItem = BookItem(
            id = "ol_$workId",
            title = title,
            author = author,
            mediaType = BookMediaType.EBOOK,
            description = description,
            coverUri = openLibraryCoverUrl(coverId),
            yearLabel = year,
            language = "English",
            sourceFormat = "PREVIEW",
            externalUrl = "https://openlibrary.org/works/$workId",
            availabilityNote = buildAvailabilityNote(ebookAccess)
        )

        fun openLibraryCoverUrl(coverId: Long): String? =
            if (coverId > 0L) "https://covers.openlibrary.org/b/id/$coverId-L.jpg?default=false" else null

        fun buildAvailabilityNote(ebookAccess: String?): String = when (ebookAccess?.lowercase(Locale.ROOT)) {
            "borrowable" ->
                "Borrowable edition — full text isn't bundled free. Preview/borrow on Open Library or attach your EPUB/audio."
            "printdisabled" ->
                "Under copyright — full text isn't bundled free. Read a sample on Open Library or attach your EPUB/audio."
            else ->
                "In-copyright book — full edition isn't available free. Open on Open Library or attach your EPUB/audio."
        }

        fun extractWorkKey(url: String?): String? {
            if (url.isNullOrBlank() || !url.contains("openlibrary.org/works/")) return null
            val raw = url.substringAfter("openlibrary.org").substringBefore('?').trimEnd('/')
            return raw.takeIf { it.startsWith("/works/") }
        }

        fun parseWorkDescriptionJson(root: JSONObject): String? {
            val raw = root.opt("description") ?: return null
            val text = when (raw) {
                is String -> raw
                is JSONObject -> raw.optString("value")
                else -> ""
            }
            val cleaned = ArchiveBooksProvider.cleanDescription(text)
            return cleaned.takeIf { it.isNotBlank() }
        }

        fun parseOpenLibraryWorksArray(
            root: JSONObject,
            arrayKey: String,
            minPublishYear: Int,
            allowNonLatin: Boolean = false,
            preferredLanguage: BookLanguageFilter = BookLanguageFilter.ALL
        ): List<BookItem> {
            val arr = root.optJSONArray(arrayKey) ?: return emptyList()
            val out = mutableListOf<BookItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key").trim()
                if (!key.startsWith("/works/")) continue
                val workId = key.removePrefix("/works/").trim()
                if (workId.isBlank()) continue

                val title = obj.optString("title").trim()
                if (title.isBlank() || title.length < 2) continue
                val titleLower = title.lowercase(Locale.ROOT)
                if (EXCLUDED_TRENDING_TERMS.any { titleLower.contains(it) }) continue
                if (!allowNonLatin && !looksAllowedScriptTitle(title)) continue

                val authors = extractAuthorNames(obj.optJSONArray("author_name"))
                if (authors.isBlank()) continue

                val year = obj.optInt("first_publish_year", 0)
                if (year in 1 until minPublishYear) continue

                val coverId = obj.optLong("cover_i", 0L)
                if (coverId <= 0L) continue

                val ebookAccess = obj.optString("ebook_access")
                val sentence = extractFirstStringOrArray(obj.opt("first_sentence"))
                val languageLabel = extractOpenLibraryLanguage(obj.optJSONArray("language"), preferredLanguage)
                val externalUrl = "https://openlibrary.org/works/$workId"
                val avail = buildAvailabilityNote(ebookAccess)
                val cover = openLibraryCoverUrl(coverId)
                val yearStr = if (year > 0) year.toString() else "MODERN"
                val bookId = "ol_$workId"

                out += BookItem(
                    id = bookId,
                    title = title,
                    author = authors,
                    mediaType = BookMediaType.EBOOK,
                    description = sentence,
                    coverUri = cover,
                    yearLabel = yearStr,
                    language = languageLabel,
                    sourceFormat = "PREVIEW",
                    externalUrl = externalUrl,
                    availabilityNote = avail,
                    sourceId = SOURCE_ID,
                    sourceName = SOURCE_NAME,
                    editions = listOf(
                        BookEdition(
                            id = bookId,
                            sourceId = SOURCE_ID,
                            sourceName = SOURCE_NAME,
                            mediaType = BookMediaType.EBOOK,
                            format = "PREVIEW",
                            externalUrl = externalUrl,
                            language = languageLabel,
                            availabilityNote = avail,
                            bookId = bookId,
                            description = sentence,
                            coverUri = cover,
                            yearLabel = yearStr
                        )
                    )
                )
            }
            return out
        }

        private fun openLibraryLanguageParam(language: BookLanguageFilter): String {
            val code = when (language) {
                BookLanguageFilter.ALL -> null
                BookLanguageFilter.ENGLISH -> "eng"
                BookLanguageFilter.BENGALI -> "ben"
                BookLanguageFilter.HINDI -> "hin"
                BookLanguageFilter.RUSSIAN -> "rus"
                BookLanguageFilter.FRENCH -> "fre"
                BookLanguageFilter.SPANISH -> "spa"
                BookLanguageFilter.GERMAN -> "ger"
            } ?: return ""
            return "&language=$code"
        }

        private fun extractOpenLibraryLanguage(
            arr: JSONArray?,
            preferred: BookLanguageFilter
        ): String {
            if (arr == null || arr.length() == 0) {
                return if (preferred != BookLanguageFilter.ALL) preferred.label else "English"
            }
            val langs = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val raw = arr.optString(i).trim()
                if (raw.isNotBlank()) langs += raw
            }
            if (preferred != BookLanguageFilter.ALL) {
                val match = langs.firstOrNull { raw ->
                    raw.lowercase(Locale.ROOT) in preferred.isoCodes
                }
                if (match != null) return BookMergeEngine.normalizeLanguage(match)
            }
            val firstEng = langs.firstOrNull { it.equals("eng", true) || it.equals("en", true) }
            return BookMergeEngine.normalizeLanguage(firstEng ?: langs.firstOrNull() ?: "English")
        }

        private fun tagAsOpenLibrary(book: BookItem): BookItem {
            if (book.sourceId == SOURCE_ID && book.editions.isNotEmpty()) return book
            return book.copy(
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = BookMergeEngine.bookToEditions(book.copy(sourceId = SOURCE_ID, sourceName = SOURCE_NAME))
            )
        }

        private fun looksAllowedScriptTitle(title: String): Boolean {
            val letters = title.count { it.isLetter() }
            if (letters == 0) return false
            val supportedLetters = title.count { ch ->
                val block = Character.UnicodeBlock.of(ch)
                (ch in 'a'..'z' || ch in 'A'..'Z') ||
                    block == Character.UnicodeBlock.LATIN_1_SUPPLEMENT ||
                    block == Character.UnicodeBlock.BENGALI ||
                    block == Character.UnicodeBlock.DEVANAGARI ||
                    block == Character.UnicodeBlock.CYRILLIC
            }
            return supportedLetters * 2 >= letters
        }

        private fun findCuratedMatches(query: String): List<BookItem> {
            val tokens = query.lowercase(Locale.ROOT)
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
            if (tokens.isEmpty()) return emptyList()

            return CURATED_MODERN_BOOKS.mapNotNull { book ->
                val hay = "${book.title} ${book.author} ${book.description}".lowercase(Locale.ROOT)
                val hits = tokens.count { hay.contains(it) }
                if (hits == 0) null else hits to book
            }
                .sortedByDescending { it.first }
                .map { it.second }
        }

        private fun mergeDistinctBooks(primary: List<BookItem>, secondary: List<BookItem>): List<BookItem> {
            val out = mutableListOf<BookItem>()
            val seenIds = HashSet<String>()
            val seenTitles = HashSet<String>()
            (primary + secondary).forEach { book ->
                val key = normalizedKey(book.title, book.author)
                if (seenIds.add(book.id) && seenTitles.add(key)) {
                    out += book
                }
            }
            return out
        }

        private fun extractAuthorNames(arr: JSONArray?): String {
            if (arr == null || arr.length() == 0) return ""
            val names = mutableListOf<String>()
            for (i in 0 until minOf(arr.length(), 2)) {
                val n = arr.optString(i).trim()
                if (n.isNotBlank()) names += n
            }
            return names.joinToString(", ")
        }

        private fun extractFirstStringOrArray(raw: Any?): String = when (raw) {
            is String -> raw.trim()
            is JSONArray -> raw.optString(0).trim()
            else -> ""
        }

        private fun normalizedKey(title: String, author: String): String {
            val normTitle = title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            val firstAuthor = author.lowercase(Locale.ROOT)
                .substringBefore(',')
                .substringBefore('&')
                .replace(Regex("[^a-z0-9]"), "")
            return "$normTitle|$firstAuthor"
        }
    }
}
