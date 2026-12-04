package com.kissa.player.data.source

import com.kissa.player.data.model.AudiobookChapter
import com.kissa.player.data.model.BookEdition
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.DostoyCatalogFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Public-domain Audiobooks (LibriVox / Audio Books & Poetry) and E-Books (EPUB / UTF-8 Text)
 * provider powered directly by Internet Archive's open metadata and download APIs.
 */
class ArchiveBooksProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) : BookSourceProvider {

    override val sourceId: String = SOURCE_ID
    override val sourceName: String = SOURCE_NAME
    override val supportedMediaTypes: Set<BookMediaType> =
        setOf(BookMediaType.AUDIOBOOK, BookMediaType.EBOOK)

    data class BookSearchDoc(
        val identifier: String,
        val title: String,
        val author: String,
        val yearLabel: String,
        val language: String
    )

    private val audiobookCache = ConcurrentHashMap<String, BookSearchPage>()
    private val ebookCache = ConcurrentHashMap<String, BookSearchPage>()
    private val itemDetailCache = ConcurrentHashMap<String, BookItem>()

    suspend fun loadHotAudiobooks(
        topic: String? = null,
        prefersBengali: Boolean = false,
        maxItems: Int = 10
    ): List<BookItem> = withContext(Dispatchers.IO) {
        val cleanTopic = topic?.trim()?.takeIf { it.isNotBlank() }
        val key = "hot_ab|${cleanTopic.orEmpty().lowercase()}|$prefersBengali|$maxItems"
        audiobookCache[key]?.items?.let { return@withContext it }

        val langClause = if (prefersBengali) " AND language:(ben OR Bengali OR Bangla)" else ""
        val topicClause = cleanTopic?.let { " AND (${sanitizeLuceneQuery(it)})" }.orEmpty()
        val targetedQuery = """collection:librivoxaudio AND mediatype:audio -access-restricted-item:true$langClause$topicClause"""
        var loaded = searchAudiobooksWithQuery(targetedQuery, maxItems = maxItems, page = 1, eagerMetadataLimit = 3).items
        if (loaded.isEmpty() && (cleanTopic != null || prefersBengali)) {
            val broadQuery = """collection:librivoxaudio AND mediatype:audio AND -access-restricted-item:true"""
            loaded = searchAudiobooksWithQuery(broadQuery, maxItems = maxItems, page = 1, eagerMetadataLimit = 3).items
        }
        if (loaded.isNotEmpty()) {
            audiobookCache[key] = BookSearchPage(sourceId, sourceName, loaded)
        }
        loaded
    }

    suspend fun loadHotEbooks(
        topic: String? = null,
        prefersBengali: Boolean = false,
        maxItems: Int = 10
    ): List<BookItem> = withContext(Dispatchers.IO) {
        val cleanTopic = topic?.trim()?.takeIf { it.isNotBlank() }
        val key = "hot_eb|${cleanTopic.orEmpty().lowercase()}|$prefersBengali|$maxItems"
        ebookCache[key]?.items?.let { return@withContext it }

        val langClause = if (prefersBengali) {
            " AND language:(ben OR Bengali OR Bangla)"
        } else {
            " AND language:(eng OR English)"
        }
        val topicClause = cleanTopic?.let { " AND (${sanitizeLuceneQuery(it)})" }.orEmpty()
        val collections = if (prefersBengali) {
            "collection:(gutenberg OR standardebooks OR bengalipublicdomain)"
        } else {
            "collection:(gutenberg OR standardebooks)"
        }
        val targetedQuery = """$collections AND mediatype:texts AND format:"EPUB"$langClause$topicClause AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        var loaded = searchEbooksWithQuery(targetedQuery, maxItems = maxItems, page = 1, eagerMetadataLimit = 3).items
            .filterNot { it.author.equals("Archive Author", ignoreCase = true) }
        if (loaded.isEmpty() && (cleanTopic != null || prefersBengali)) {
            loaded = loadFeaturedEbooks()
        }
        if (loaded.isEmpty()) {
            loaded = curatedGenreShelf(OpenSourceBookGenre.NOVELS)
        }
        if (loaded.isNotEmpty()) {
            ebookCache[key] = BookSearchPage(sourceId, sourceName, loaded)
        }
        loaded
    }

    suspend fun loadFeaturedAudiobooks(): List<BookItem> = withContext(Dispatchers.IO) {
        audiobookCache[FEATURED_AUDIO_KEY]?.items?.let { return@withContext it }
        val query = """collection:librivoxaudio AND mediatype:audio AND -access-restricted-item:true"""
        val loaded = searchAudiobooksWithQuery(query, maxItems = 10, page = 1, eagerMetadataLimit = 10).items
        if (loaded.isNotEmpty()) {
            audiobookCache[FEATURED_AUDIO_KEY] = BookSearchPage(sourceId, sourceName, loaded)
        }
        loaded
    }

    suspend fun loadFeaturedEbooks(): List<BookItem> = withContext(Dispatchers.IO) {
        ebookCache[FEATURED_EBOOK_KEY]?.items?.let { return@withContext it }
        val gutenbergClassicsQuery = """collection:gutenberg AND mediatype:texts AND format:"EPUB" AND language:(eng OR English) AND creator:(Dostoevsky OR Austen OR Dickens OR Tolstoy OR Melville OR Shelley OR Wilde OR Stevenson OR Hugo) AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        var loaded = searchEbooksWithQuery(gutenbergClassicsQuery, maxItems = 10, page = 1, eagerMetadataLimit = 10).items
        if (loaded.isEmpty()) {
            val fallbackQuery = """collection:gutenberg AND mediatype:texts AND format:"EPUB" AND language:(eng OR English) AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
            loaded = searchEbooksWithQuery(fallbackQuery, maxItems = 10, page = 1, eagerMetadataLimit = 10).items
        }
        if (loaded.isNotEmpty()) {
            ebookCache[FEATURED_EBOOK_KEY] = BookSearchPage(sourceId, sourceName, loaded)
        }
        loaded
    }

    override suspend fun search(request: BookSearchRequest): BookSearchPage = withContext(Dispatchers.IO) {
        if (request.filter == DostoyCatalogFilter.MODERN) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val clean = request.query.trim()
        if (clean.isEmpty()) return@withContext BookSearchPage(sourceId, sourceName, emptyList())
        val escaped = sanitizeLuceneQuery(clean)
        val page = request.page.coerceAtLeast(1)
        val perStreamCount = when (request.filter) {
            DostoyCatalogFilter.ALL -> (request.pageSize.coerceAtLeast(20) / 2).coerceAtLeast(12)
            else -> request.pageSize.coerceAtLeast(20)
        }

        coroutineScope {
            val audioJob = if (request.filter == DostoyCatalogFilter.ALL || request.filter == DostoyCatalogFilter.AUDIOBOOK) {
                async { searchAudiobooks(escaped, request.language, page, perStreamCount) }
            } else null

            val ebookJob = if (request.filter == DostoyCatalogFilter.ALL || request.filter == DostoyCatalogFilter.EBOOK) {
                async { searchEbooks(escaped, request.language, page, perStreamCount) }
            } else null

            val audioPage = audioJob?.await()
            val ebookPage = ebookJob?.await()
            val combined = interleave(
                audioPage?.items.orEmpty(),
                ebookPage?.items.orEmpty()
            ).distinctBy { it.id }
            val hasMore = (audioPage?.hasMore == true) || (ebookPage?.hasMore == true)
            val err = if (combined.isEmpty()) audioPage?.errorMessage ?: ebookPage?.errorMessage else null
            BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                items = combined,
                hasMore = hasMore,
                nextPage = if (hasMore) page + 1 else null,
                errorMessage = err
            )
        }
    }

    suspend fun searchBooks(
        query: String,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL
    ): List<BookItem> = search(BookSearchRequest(query = query, filter = filter)).items

    private suspend fun searchAudiobooks(
        escapedQuery: String,
        language: BookLanguageFilter,
        page: Int,
        maxItems: Int
    ): BookSearchPage {
        val key = "${escapedQuery.lowercase(Locale.ROOT)}|${language.name}|$page|$maxItems"
        audiobookCache[key]?.let { return it }
        val langClause = archiveLanguageClause(language)
        val focusedQuery = """(title:($escapedQuery) OR creator:($escapedQuery)) AND mediatype:audio AND collection:(librivoxaudio OR audio_bookspoetry)$langClause AND -access-restricted-item:true"""
        val broadQuery = """($escapedQuery) AND mediatype:audio AND collection:(librivoxaudio OR audio_bookspoetry)$langClause AND -access-restricted-item:true"""
        var results = searchAudiobooksWithQuery(focusedQuery, maxItems = maxItems, page = page, eagerMetadataLimit = 4)
        if (page == 1 && results.errorMessage == null && results.items.isEmpty()) {
            val broad = searchAudiobooksWithQuery(broadQuery, maxItems = maxItems, page = 1, eagerMetadataLimit = 4)
            if (broad.items.size > results.items.size) {
                results = broad.copy(items = (results.items + broad.items).distinctBy { it.id })
            }
        }
        if (results.errorMessage == null && results.items.isNotEmpty()) audiobookCache[key] = results
        return results
    }

    private suspend fun searchEbooks(
        escapedQuery: String,
        language: BookLanguageFilter,
        page: Int,
        maxItems: Int
    ): BookSearchPage {
        val key = "${escapedQuery.lowercase(Locale.ROOT)}|${language.name}|$page|$maxItems"
        ebookCache[key]?.let { return it }
        val langClause = archiveLanguageClause(language)
        val focusedQuery = """(title:($escapedQuery) OR creator:($escapedQuery)) AND mediatype:texts AND format:("EPUB" OR "DjVuTXT" OR "Text")$langClause AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        val broadQuery = """($escapedQuery) AND mediatype:texts AND format:("EPUB" OR "DjVuTXT" OR "Text")$langClause AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        var results = searchEbooksWithQuery(focusedQuery, maxItems = maxItems, page = page, eagerMetadataLimit = 4)
        if (page == 1 && results.errorMessage == null && results.items.isEmpty()) {
            val broad = searchEbooksWithQuery(broadQuery, maxItems = maxItems, page = 1, eagerMetadataLimit = 4)
            if (broad.items.size > results.items.size) {
                results = broad.copy(items = (results.items + broad.items).distinctBy { it.id })
            }
        }
        if (results.errorMessage == null && results.items.isNotEmpty()) ebookCache[key] = results
        return results
    }

    private suspend fun searchAudiobooksWithQuery(
        lucene: String,
        maxItems: Int,
        page: Int,
        eagerMetadataLimit: Int = 6
    ): BookSearchPage = coroutineScope {
        val docsRes = fetchSearchDocs(lucene, maxItems, page)
        val docs = docsRes.getOrNull()
        if (docs == null) {
            return@coroutineScope BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                errorMessage = docsRes.exceptionOrNull()?.message
            )
        }
        val gate = Semaphore(4)
        val items = docs.mapIndexed { idx, doc ->
            async(Dispatchers.IO) {
                val cached = itemDetailCache["ab_${doc.identifier}"]
                if (cached != null && cached.chapters.isNotEmpty()) return@async cached
                if (idx >= eagerMetadataLimit) {
                    return@async buildAudiobookStub(doc)
                }
                val root = gate.withPermit { fetchMetadataJson(doc.identifier) }
                val parsed = root?.let { parseAudiobookMetadataJson(doc, it) }
                parsed?.also { itemDetailCache["ab_${doc.identifier}"] = it }
                    ?: buildAudiobookStub(doc)
            }
        }.mapNotNull { it.await() }
        val hasMore = docs.size >= maxItems
        BookSearchPage(sourceId, sourceName, items, hasMore = hasMore, nextPage = if (hasMore) page + 1 else null)
    }

    private suspend fun searchEbooksWithQuery(
        lucene: String,
        maxItems: Int,
        page: Int,
        eagerMetadataLimit: Int = 6
    ): BookSearchPage = coroutineScope {
        val docsRes = fetchSearchDocs(lucene, maxItems, page)
        val docs = docsRes.getOrNull()
        if (docs == null) {
            return@coroutineScope BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                errorMessage = docsRes.exceptionOrNull()?.message
            )
        }
        val gate = Semaphore(4)
        val items = docs.mapIndexed { idx, doc ->
            async(Dispatchers.IO) {
                val cached = itemDetailCache["eb_${doc.identifier}"]
                if (cached != null && !cached.downloadUrl.isNullOrBlank()) return@async cached
                if (idx >= eagerMetadataLimit) {
                    return@async buildEbookStub(doc)
                }
                val root = gate.withPermit { fetchMetadataJson(doc.identifier) }
                val parsed = root?.let { parseEbookMetadataJson(doc, it) }
                parsed?.also { itemDetailCache["eb_${doc.identifier}"] = it }
                    ?: if (root == null) buildEbookStub(doc) else null
            }
        }.mapNotNull { it.await() }
        val hasMore = docs.size >= maxItems
        BookSearchPage(sourceId, sourceName, items, hasMore = hasMore, nextPage = if (hasMore) page + 1 else null)
    }

    override suspend fun loadDetails(book: BookItem): BookDetailsResult = withContext(Dispatchers.IO) {
        val archiveId = book.archiveId
            ?: book.id.removePrefix("ab_").takeIf { book.id.startsWith("ab_") }
            ?: book.id.removePrefix("eb_").takeIf { book.id.startsWith("eb_") }
            ?: return@withContext BookDetailsResult(book)
        val cacheKey = "${if (book.mediaType == BookMediaType.AUDIOBOOK) "ab" else "eb"}_$archiveId"
        itemDetailCache[cacheKey]?.let {
            if ((book.mediaType == BookMediaType.EBOOK && !it.downloadUrl.isNullOrBlank()) ||
                (book.mediaType == BookMediaType.AUDIOBOOK && it.chapters.isNotEmpty())
            ) {
                return@withContext BookDetailsResult(it)
            }
        }
        val metaRes = executePoliteHttpGet(
            httpClient = httpClient,
            url = "https://archive.org/metadata/$archiveId",
            sourceName = sourceName,
            callTimeoutSec = 6L
        )
        val body = metaRes.getOrNull()
            ?: return@withContext BookDetailsResult(book, errorMessage = metaRes.exceptionOrNull()?.message)
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext BookDetailsResult(book, errorMessage = "Invalid Archive metadata JSON")
        val doc = BookSearchDoc(
            identifier = archiveId,
            title = book.title,
            author = book.author,
            yearLabel = book.yearLabel,
            language = book.language
        )
        val parsed = if (book.mediaType == BookMediaType.AUDIOBOOK) {
            parseAudiobookMetadataJson(doc, root)
        } else {
            parseEbookMetadataJson(doc, root)
        }
        val finalBook = parsed?.also { itemDetailCache[cacheKey] = it } ?: book
        BookDetailsResult(finalBook)
    }

    suspend fun loadItemDetails(book: BookItem): BookItem = loadDetails(book).book

    private suspend fun fetchSearchDocs(
        lucene: String,
        maxItems: Int,
        page: Int
    ): Result<List<BookSearchDoc>> {
        val encoded = URLEncoder.encode(lucene, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl[]=identifier,title,creator,year,date,language,downloads" +
            "&sort[]=downloads+desc&rows=$maxItems&page=$page&output=json"
        return executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L).mapCatching { body ->
            parseBookSearchDocs(JSONObject(body))
        }
    }

    private suspend fun fetchMetadataJson(identifier: String): JSONObject? {
        val body = executePoliteHttpGet(
            httpClient = httpClient,
            url = "https://archive.org/metadata/$identifier",
            sourceName = sourceName,
            callTimeoutSec = 8L
        ).getOrNull() ?: return null
        return runCatching { JSONObject(body) }.getOrNull()
    }

    companion object {
        const val SOURCE_ID = "archive"
        const val SOURCE_NAME = "Archive.org"
        private const val FEATURED_AUDIO_KEY = "__featured_audiobooks__"
        private const val FEATURED_EBOOK_KEY = "__featured_ebooks__"

        enum class OpenSourceBookGenre(
            val title: String,
            val searchQuery: String,
            val catalogFilter: DostoyCatalogFilter = DostoyCatalogFilter.EBOOK
        ) {
            POETRY("Poetry", "poetry"),
            NOVELS("Novels", "Dostoevsky Dickens Austen classic", DostoyCatalogFilter.EBOOK),
            SHORT_STORIES("Short Stories", "short stories Chekhov Joyce"),
            PHILOSOPHY_ESSAYS("Philosophy & Essays", "philosophy Marcus Aurelius Thoreau")
        }

        fun curatedGenreShelf(genre: OpenSourceBookGenre): List<BookItem> {
            val specs = when (genre) {
                OpenSourceBookGenre.POETRY -> CURATED_POETRY
                OpenSourceBookGenre.NOVELS -> CURATED_NOVELS
                OpenSourceBookGenre.SHORT_STORIES -> CURATED_SHORT_STORIES
                OpenSourceBookGenre.PHILOSOPHY_ESSAYS -> CURATED_PHILOSOPHY
            }
            return specs.map { spec ->
                buildEbookStub(
                    BookSearchDoc(
                        identifier = spec.archiveId,
                        title = spec.title,
                        author = spec.author,
                        yearLabel = spec.yearLabel,
                        language = spec.language
                    )
                )
            }
        }

        private data class CuratedOpenSourceBook(
            val archiveId: String,
            val title: String,
            val author: String,
            val yearLabel: String,
            val language: String = "English"
        )

        private val CURATED_POETRY = listOf(
            CuratedOpenSourceBook("gitanjalisongoff00tagouoft", "Gitanjali (Song Offerings)", "Rabindranath Tagore", "1913"),
            CuratedOpenSourceBook("walt-whitman_leaves-of-grass", "Leaves of Grass", "Walt Whitman", "1855"),
            CuratedOpenSourceBook("poemsofwilliambl00blak", "Poems of William Blake", "William Blake", "1789"),
            CuratedOpenSourceBook("poemsbyjohnkeats00keat", "Poems of John Keats", "John Keats", "1820"),
            CuratedOpenSourceBook("TheCollectedPoemsOfWBYeats", "Collected Poems", "W. B. Yeats", "1910"),
            CuratedOpenSourceBook("theravenillustra45484gut", "The Raven Illustrated", "Edgar Allan Poe", "1845"),
            CuratedOpenSourceBook("shakespearessonn00shakrich", "Shakespeare's Sonnets", "William Shakespeare", "1609"),
            CuratedOpenSourceBook("achildsgardenofv25608gut", "A Child's Garden of Verses", "Robert Louis Stevenson", "1885")
        )

        private val CURATED_NOVELS = listOf(
            CuratedOpenSourceBook("jane-austen_pride-and-prejudice", "Pride and Prejudice", "Jane Austen", "1813"),
            CuratedOpenSourceBook("bram-stoker_dracula", "Dracula", "Bram Stoker", "1897"),
            CuratedOpenSourceBook("mary-shelley_frankenstein", "Frankenstein", "Mary Shelley", "1818"),
            CuratedOpenSourceBook("oscar-wilde_the-picture-of-dorian-gray", "The Picture of Dorian Gray", "Oscar Wilde", "1890"),
            CuratedOpenSourceBook("joseph-conrad_heart-of-darkness", "Heart of Darkness", "Joseph Conrad", "1899"),
            CuratedOpenSourceBook("h-g-wells_the-time-machine", "The Time Machine", "H. G. Wells", "1895"),
            CuratedOpenSourceBook("robert-louis-stevenson_treasure-island", "Treasure Island", "Robert Louis Stevenson", "1883"),
            CuratedOpenSourceBook("thebrotherskaram28054gut", "The Brothers Karamazov", "Fyodor Dostoevsky", "1880")
        )

        private val CURATED_SHORT_STORIES = listOf(
            CuratedOpenSourceBook("anton-chekhov_short-fiction_constance-garnett", "Short Fiction", "Anton Chekhov", "1886"),
            CuratedOpenSourceBook("james-joyce_dubliners", "Dubliners", "James Joyce", "1914"),
            CuratedOpenSourceBook("arthur-conan-doyle_the-memoirs-of-sherlock-holmes", "The Memoirs of Sherlock Holmes", "Arthur Conan Doyle", "1893"),
            CuratedOpenSourceBook("the-metamorphosis", "The Metamorphosis", "Franz Kafka", "1915"),
            CuratedOpenSourceBook("storiesfromtagor00tago", "Stories from Tagore", "Rabindranath Tagore", "1918"),
            CuratedOpenSourceBook("henry-james_the-turn-of-the-screw", "The Turn of the Screw", "Henry James", "1898"),
            CuratedOpenSourceBook("philip-k-dick_short-fiction", "Short Fiction", "Philip K. Dick", "1953"),
            CuratedOpenSourceBook("arthur-machen_short-fiction", "Short Fiction", "Arthur Machen", "1895")
        )

        private val CURATED_PHILOSOPHY = listOf(
            CuratedOpenSourceBook("marcus-aurelius_meditations_george-long", "Meditations", "Marcus Aurelius", "180"),
            CuratedOpenSourceBook("seneca-dialogues-aubrey-stewart", "Dialogues", "Seneca", "65"),
            CuratedOpenSourceBook("epictetus_the-enchiridion_elizabeth-carter", "The Enchiridion", "Epictetus", "125"),
            CuratedOpenSourceBook("laozi_tao-te-ching", "Tao Te Ching", "Laozi", "Classic"),
            CuratedOpenSourceBook("henry-david-thoreau_walden", "Walden", "Henry David Thoreau", "1854"),
            CuratedOpenSourceBook("friedrich-nietzsche_beyond-good-and-evil_helen-zimmern", "Beyond Good and Evil", "Friedrich Nietzsche", "1886")
        )

        private fun archiveLanguageClause(language: BookLanguageFilter): String = when (language) {
            BookLanguageFilter.ALL -> ""
            BookLanguageFilter.ENGLISH -> " AND language:(eng OR English OR en)"
            BookLanguageFilter.BENGALI -> " AND language:(ben OR Bengali OR Bangla OR bn)"
            BookLanguageFilter.HINDI -> " AND language:(hin OR Hindi OR hi)"
            BookLanguageFilter.RUSSIAN -> " AND language:(rus OR Russian OR ru)"
            BookLanguageFilter.FRENCH -> " AND language:(fre OR fra OR French OR fr)"
            BookLanguageFilter.SPANISH -> " AND language:(spa OR Spanish OR es)"
            BookLanguageFilter.GERMAN -> " AND language:(ger OR deu OR German OR de)"
        }

        private fun sanitizeLuceneQuery(raw: String): String = raw
            .replace("\"", " ")
            .replace("(", " ")
            .replace(")", " ")
            .replace(":", " ")
            .trim()

        private fun interleave(a: List<BookItem>, b: List<BookItem>): List<BookItem> {
            val out = mutableListOf<BookItem>()
            val max = maxOf(a.size, b.size)
            for (i in 0 until max) {
                if (i < a.size) out += a[i]
                if (i < b.size) out += b[i]
            }
            return out
        }

        fun parseBookSearchDocs(root: JSONObject): List<BookSearchDoc> {
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
            val out = mutableListOf<BookSearchDoc>()
            for (i in 0 until docs.length()) {
                val obj = docs.optJSONObject(i) ?: continue
                val id = obj.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: id
                val creator = extractFirstString(obj.opt("creator")).ifBlank { "Archive Author" }
                val language = extractFirstString(obj.opt("language")).ifBlank { "English" }
                val year = obj.optString("year").takeIf { it.isNotBlank() }
                    ?: obj.optString("date").takeIf { it.length >= 4 }?.take(4)
                    ?: "ARCHIVE"
                out += BookSearchDoc(id, title, creator, year, language)
            }
            return out
        }

        fun parseAudiobookMetadataJson(doc: BookSearchDoc, root: JSONObject): BookItem? {
            val server = root.optString("server").takeIf { it.isNotBlank() } ?: "archive.org"
            val dir = root.optString("dir").takeIf { it.isNotBlank() } ?: "/download/${doc.identifier}"
            val files = root.optJSONArray("files") ?: return null
            val meta = root.optJSONObject("metadata")

            val title = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: doc.title
            val author = extractFirstString(meta?.opt("creator")).ifBlank { doc.author }
            val description = cleanDescription(meta?.optString("description").orEmpty())
            val language = extractFirstString(meta?.opt("language")).ifBlank { doc.language }
            val narrator = extractReaderFromMeta(meta)

            // Collect audio files; deduplicate derivatives by filename stem prioritizing higher-quality MP3/Ogg
            val rawCandidates = mutableListOf<Pair<Int, JSONObject>>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("private").equals("true", ignoreCase = true)) continue
                val fmt = f.optString("format")
                val name = f.optString("name")
                if (name.isBlank() || name.endsWith(".m3u", true) || name.endsWith("_vbr.m3u", true)) continue
                val priority = when {
                    fmt.equals("M4B", true) -> 4
                    fmt.equals("VBR MP3", true) -> 4
                    fmt.equals("128Kbps MP3", true) -> 3
                    fmt.equals("AAC", true) -> 3
                    fmt.equals("Ogg Vorbis", true) -> 2
                    fmt.equals("64Kbps MP3", true) -> 1
                    name.endsWith(".mp3", true) ||
                        name.endsWith(".ogg", true) ||
                        name.endsWith(".m4b", true) ||
                        name.endsWith(".m4a", true) -> 2
                    else -> 0
                }
                if (priority > 0) {
                    rawCandidates += priority to f
                }
            }
            if (rawCandidates.isEmpty()) return null

            val byStem = LinkedHashMap<String, Pair<Int, JSONObject>>()
            rawCandidates.forEach { pair ->
                val name = pair.second.optString("name")
                val stem = canonicalAudioStem(name)
                val existing = byStem[stem]
                if (existing == null || pair.first > existing.first) {
                    byStem[stem] = pair
                }
            }

            val sortedFiles = byStem.values.map { it.second }.sortedWith(
                compareBy(
                    { parseTrackNumber(it.optString("track")) ?: Int.MAX_VALUE },
                    { it.optString("name").lowercase() }
                )
            )

            val chapters = sortedFiles.mapIndexed { idx, f ->
                val fileName = f.optString("name")
                val encodedPath = encodeArchivePath(fileName)
                val streamUrl = "https://$server$dir/$encodedPath"
                val durMs = parseLengthMs(f.optString("length")) ?: 300_000L
                val sizeBytes = f.optString("size").toLongOrNull() ?: 0L
                val chTitle = f.optString("title").takeIf { it.isNotBlank() }
                    ?: fileName.substringAfterLast('/').substringBeforeLast('.')
                        .replace('_', ' ')
                        .trim()
                AudiobookChapter(
                    index = idx,
                    title = chTitle,
                    streamUrl = streamUrl,
                    durationMs = durMs,
                    sizeBytes = sizeBytes
                )
            }
            if (chapters.isEmpty()) return null

            val normalizedLang = BookMergeEngine.normalizeLanguage(language)
            val abDownload = chapters.first().streamUrl
            val totalSize = chapters.sumOf { it.sizeBytes }
            val totalDurMs = chapters.sumOf { it.durationMs }
            val finalDesc = description.ifBlank { "LibriVox / Internet Archive public-domain audiobook." }
            val coverUrl = "https://archive.org/services/img/${doc.identifier}"
            val bookId = "ab_${doc.identifier}"
            return BookItem(
                id = bookId,
                archiveId = doc.identifier,
                title = title,
                author = author,
                mediaType = BookMediaType.AUDIOBOOK,
                description = finalDesc,
                coverUri = coverUrl,
                yearLabel = doc.yearLabel,
                language = normalizedLang,
                sourceFormat = "MP3",
                downloadUrl = abDownload,
                chapterCount = chapters.size,
                totalDurationMs = totalDurMs,
                fileSizeBytes = totalSize,
                narrator = narrator,
                chapters = chapters,
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = listOf(
                    BookEdition(
                        id = bookId,
                        sourceId = SOURCE_ID,
                        sourceName = SOURCE_NAME,
                        mediaType = BookMediaType.AUDIOBOOK,
                        format = "MP3",
                        downloadUrl = abDownload,
                        language = normalizedLang,
                        fileSizeBytes = totalSize,
                        archiveId = doc.identifier,
                        bookId = bookId,
                        description = finalDesc,
                        coverUri = coverUrl,
                        yearLabel = doc.yearLabel,
                        chapterCount = chapters.size,
                        totalDurationMs = totalDurMs,
                        narrator = narrator,
                        chapters = chapters
                    )
                )
            )
        }

        fun parseEbookMetadataJson(doc: BookSearchDoc, root: JSONObject): BookItem? {
            val server = root.optString("server").takeIf { it.isNotBlank() } ?: "archive.org"
            val dir = root.optString("dir").takeIf { it.isNotBlank() } ?: "/download/${doc.identifier}"
            val files = root.optJSONArray("files") ?: return null
            val meta = root.optJSONObject("metadata")

            data class EbookCandidate(val priority: Int, val format: String, val url: String, val sizeBytes: Long)
            val candidates = mutableListOf<EbookCandidate>()

            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("private").equals("true", ignoreCase = true)) continue
                val name = f.optString("name").takeIf { it.isNotBlank() } ?: continue
                val fmt = f.optString("format")
                val lower = name.lowercase()
                if (lower.endsWith("_meta.txt") || lower.endsWith("_files.xml") || lower.endsWith("_scandata.xml")) continue

                val (priority, fmtLabel) = when {
                    fmt.equals("EPUB", true) || lower.endsWith(".epub") -> 5 to "EPUB"
                    fmt.equals("DjVuTXT", true) || lower.endsWith("_djvu.txt") -> 3 to "TXT"
                    fmt.equals("Text", true) || lower.endsWith(".txt") -> 2 to "TXT"
                    else -> -1 to ""
                }
                if (priority > 0) {
                    val encodedPath = encodeArchivePath(fileName = name)
                    val dlUrl = "https://$server$dir/$encodedPath"
                    val sz = f.optString("size").toLongOrNull() ?: 0L
                    candidates += EbookCandidate(priority, fmtLabel, dlUrl, sz)
                }
            }

            if (candidates.isEmpty()) return null
            val sortedCandidates = candidates.sortedWith(
                compareByDescending<EbookCandidate> { it.priority }.thenByDescending { it.sizeBytes }
            )
            val chosen = sortedCandidates.first()
            val title = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: doc.title
            val author = extractFirstString(meta?.opt("creator")).ifBlank { doc.author }
            val description = cleanDescription(meta?.optString("description").orEmpty())
            val language = BookMergeEngine.normalizeLanguage(
                extractFirstString(meta?.opt("language")).ifBlank { doc.language }
            )
            val ebookBookId = "eb_${doc.identifier}"
            val ebookCover = "https://archive.org/services/img/${doc.identifier}"
            val ebookDesc = description.ifBlank { "Open public-domain digital edition from Internet Archive (${chosen.format})." }
            val editions = sortedCandidates.distinctBy { it.format }.map { cand ->
                BookEdition(
                    id = "eb_${doc.identifier}_${cand.format}",
                    sourceId = SOURCE_ID,
                    sourceName = SOURCE_NAME,
                    mediaType = BookMediaType.EBOOK,
                    format = cand.format,
                    downloadUrl = cand.url,
                    language = language,
                    fileSizeBytes = cand.sizeBytes,
                    archiveId = doc.identifier,
                    bookId = ebookBookId,
                    description = ebookDesc,
                    coverUri = ebookCover,
                    yearLabel = doc.yearLabel
                )
            }

            return BookItem(
                id = ebookBookId,
                archiveId = doc.identifier,
                title = title,
                author = author,
                mediaType = BookMediaType.EBOOK,
                description = ebookDesc,
                coverUri = ebookCover,
                yearLabel = doc.yearLabel,
                language = language,
                sourceFormat = chosen.format,
                downloadUrl = chosen.url,
                chapterCount = 1,
                fileSizeBytes = chosen.sizeBytes,
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = editions
            )
        }

        fun buildAudiobookStub(doc: BookSearchDoc): BookItem {
            val lang = BookMergeEngine.normalizeLanguage(doc.language)
            val bookId = "ab_${doc.identifier}"
            val coverUrl = "https://archive.org/services/img/${doc.identifier}"
            val desc = "LibriVox / Internet Archive public-domain audiobook."
            return BookItem(
                id = bookId,
                archiveId = doc.identifier,
                title = doc.title,
                author = doc.author,
                mediaType = BookMediaType.AUDIOBOOK,
                description = desc,
                coverUri = coverUrl,
                yearLabel = doc.yearLabel,
                language = lang,
                sourceFormat = "MP3",
                chapterCount = 1,
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = listOf(
                    BookEdition(
                        id = bookId,
                        sourceId = SOURCE_ID,
                        sourceName = SOURCE_NAME,
                        mediaType = BookMediaType.AUDIOBOOK,
                        format = "MP3",
                        language = lang,
                        archiveId = doc.identifier,
                        bookId = bookId,
                        description = desc,
                        coverUri = coverUrl,
                        yearLabel = doc.yearLabel
                    )
                )
            )
        }

        fun buildEbookStub(doc: BookSearchDoc): BookItem {
            val lang = BookMergeEngine.normalizeLanguage(doc.language)
            val bookId = "eb_${doc.identifier}"
            val coverUrl = "https://archive.org/services/img/${doc.identifier}"
            val desc = "Internet Archive public-domain digital edition — tap to resolve EPUB/TXT."
            return BookItem(
                id = bookId,
                archiveId = doc.identifier,
                title = doc.title,
                author = doc.author,
                mediaType = BookMediaType.EBOOK,
                description = desc,
                coverUri = coverUrl,
                yearLabel = doc.yearLabel,
                language = lang,
                sourceFormat = "EPUB",
                chapterCount = 1,
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = listOf(
                    BookEdition(
                        id = "${bookId}_EPUB",
                        sourceId = SOURCE_ID,
                        sourceName = SOURCE_NAME,
                        mediaType = BookMediaType.EBOOK,
                        format = "EPUB",
                        language = lang,
                        archiveId = doc.identifier,
                        bookId = bookId,
                        description = desc,
                        coverUri = coverUrl,
                        yearLabel = doc.yearLabel
                    )
                )
            )
        }

        fun canonicalPermalinkUrl(archiveId: String, streamUrl: String): String? {
            if (archiveId.isBlank() || streamUrl.isBlank()) return null
            val cleanId = archiveId.trim()
            val filePart = when {
                streamUrl.contains("/items/$cleanId/") -> streamUrl.substringAfter("/items/$cleanId/")
                streamUrl.contains("/download/$cleanId/") -> streamUrl.substringAfter("/download/$cleanId/")
                else -> streamUrl.substringAfterLast('/')
            }.substringBefore('?').trimStart('/')
            if (filePart.isBlank()) return null
            return "https://archive.org/download/$cleanId/$filePart"
        }

        private fun encodeArchivePath(fileName: String): String =
            fileName.split("/").joinToString("/") { seg ->
                URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
            }

        private fun canonicalAudioStem(name: String): String {
            val base = name.substringAfterLast('/').substringBeforeLast('.')
            return base
                .replace(Regex("(_64kb|_128kb|_vbr)$", RegexOption.IGNORE_CASE), "")
                .lowercase()
        }

        private fun parseTrackNumber(raw: String?): Int? {
            if (raw.isNullOrBlank()) return null
            return raw.substringBefore('/').trim().toIntOrNull()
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

        private fun extractFirstString(raw: Any?): String = when (raw) {
            is org.json.JSONArray -> raw.optString(0).trim()
            is String -> raw.trim()
            else -> ""
        }

        private fun extractReaderFromMeta(meta: JSONObject?): String {
            if (meta == null) return ""
            val direct = extractFirstString(meta.opt("reader"))
                .ifBlank { extractFirstString(meta.opt("narrator")) }
            if (direct.isNotBlank()) return direct
            val desc = meta.optString("description")
            val match = Regex("""Read(?:\s+in\s+\w+)?\s+by\s+([^.<\n(]{2,50})""", RegexOption.IGNORE_CASE).find(desc)
            return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        internal fun cleanDescription(raw: String): String {
            if (raw.isBlank()) return ""
            return raw
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<[^>]+>"), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }
    }
}
