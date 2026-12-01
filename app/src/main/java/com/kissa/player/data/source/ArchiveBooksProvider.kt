package com.kissa.player.data.source

import com.kissa.player.data.model.AudiobookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.DostoyCatalogFilter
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
 * Public-domain Audiobooks (LibriVox / Audio Books & Poetry) and E-Books (EPUB / UTF-8 Text)
 * provider powered directly by Internet Archive's open metadata and download APIs.
 */
class ArchiveBooksProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {

    data class BookSearchDoc(
        val identifier: String,
        val title: String,
        val author: String,
        val yearLabel: String,
        val language: String
    )

    private val audiobookCache = ConcurrentHashMap<String, List<BookItem>>()
    private val ebookCache = ConcurrentHashMap<String, List<BookItem>>()
    private val itemDetailCache = ConcurrentHashMap<String, BookItem>()

    suspend fun loadFeaturedAudiobooks(): List<BookItem> = withContext(Dispatchers.IO) {
        audiobookCache[FEATURED_AUDIO_KEY]?.let { return@withContext it }
        val query = """collection:librivoxaudio AND mediatype:audio AND -access-restricted-item:true"""
        val loaded = searchAudiobooksWithQuery(query, maxItems = 8)
        if (loaded.isNotEmpty()) audiobookCache[FEATURED_AUDIO_KEY] = loaded
        loaded
    }

    suspend fun loadFeaturedEbooks(): List<BookItem> = withContext(Dispatchers.IO) {
        ebookCache[FEATURED_EBOOK_KEY]?.let { return@withContext it }
        val gutenbergClassicsQuery = """collection:gutenberg AND mediatype:texts AND format:"EPUB" AND language:(eng OR English) AND creator:(Dostoevsky OR Austen OR Dickens OR Tolstoy OR Melville OR Shelley OR Wilde OR Stevenson OR Hugo) AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        var loaded = searchEbooksWithQuery(gutenbergClassicsQuery, maxItems = 8)
        if (loaded.isEmpty()) {
            val fallbackQuery = """collection:gutenberg AND mediatype:texts AND format:"EPUB" AND language:(eng OR English) AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
            loaded = searchEbooksWithQuery(fallbackQuery, maxItems = 8)
        }
        if (loaded.isNotEmpty()) ebookCache[FEATURED_EBOOK_KEY] = loaded
        loaded
    }

    suspend fun searchBooks(
        query: String,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL
    ): List<BookItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val escaped = sanitizeLuceneQuery(clean)

        coroutineScope {
            val audioJob = if (filter == DostoyCatalogFilter.ALL || filter == DostoyCatalogFilter.AUDIOBOOK) {
                async { searchAudiobooks(escaped) }
            } else null

            val ebookJob = if (filter == DostoyCatalogFilter.ALL || filter == DostoyCatalogFilter.EBOOK) {
                async { searchEbooks(escaped) }
            } else null

            val audio = audioJob?.await().orEmpty()
            val ebooks = ebookJob?.await().orEmpty()
            interleave(audio, ebooks).distinctBy { it.id }
        }
    }

    private suspend fun searchAudiobooks(escapedQuery: String): List<BookItem> {
        val key = escapedQuery.lowercase()
        audiobookCache[key]?.let { return it }
        val lucene = """($escapedQuery) AND mediatype:audio AND collection:(librivoxaudio OR audio_bookspoetry) AND -access-restricted-item:true"""
        val results = searchAudiobooksWithQuery(lucene, maxItems = 8)
        if (results.isNotEmpty()) audiobookCache[key] = results
        return results
    }

    private suspend fun searchEbooks(escapedQuery: String): List<BookItem> {
        val key = escapedQuery.lowercase()
        ebookCache[key]?.let { return it }
        val lucene = """($escapedQuery) AND mediatype:texts AND format:("EPUB" OR "DjVuTXT" OR "Text") AND -collection:inlibrary AND -collection:printdisabled AND -access-restricted-item:true"""
        val results = searchEbooksWithQuery(lucene, maxItems = 8)
        if (results.isNotEmpty()) ebookCache[key] = results
        return results
    }

    private suspend fun searchAudiobooksWithQuery(lucene: String, maxItems: Int): List<BookItem> = coroutineScope {
        val docs = fetchSearchDocs(lucene, maxItems)
        docs.map { doc ->
            async(Dispatchers.IO) {
                val cached = itemDetailCache["ab_${doc.identifier}"]
                if (cached != null) return@async cached
                val root = fetchMetadataJson(doc.identifier) ?: return@async null
                parseAudiobookMetadataJson(doc, root)?.also {
                    itemDetailCache["ab_${doc.identifier}"] = it
                }
            }
        }.mapNotNull { it.await() }
    }

    private suspend fun searchEbooksWithQuery(lucene: String, maxItems: Int): List<BookItem> = coroutineScope {
        val docs = fetchSearchDocs(lucene, maxItems)
        docs.map { doc ->
            async(Dispatchers.IO) {
                val cached = itemDetailCache["eb_${doc.identifier}"]
                if (cached != null) return@async cached
                val root = fetchMetadataJson(doc.identifier) ?: return@async null
                parseEbookMetadataJson(doc, root)?.also {
                    itemDetailCache["eb_${doc.identifier}"] = it
                }
            }
        }.mapNotNull { it.await() }
    }

    suspend fun loadItemDetails(book: BookItem): BookItem = withContext(Dispatchers.IO) {
        val cacheKey = "${if (book.mediaType == BookMediaType.AUDIOBOOK) "ab" else "eb"}_${book.archiveId}"
        itemDetailCache[cacheKey]?.let { if (book.mediaType == BookMediaType.EBOOK || it.chapters.isNotEmpty()) return@withContext it }
        val archiveId = book.archiveId ?: return@withContext book
        val root = fetchMetadataJson(archiveId) ?: return@withContext book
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
        parsed?.also { itemDetailCache[cacheKey] = it } ?: book
    }

    private fun fetchSearchDocs(lucene: String, maxItems: Int): List<BookSearchDoc> = runCatching {
        val encoded = URLEncoder.encode(lucene, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl[]=identifier,title,creator,year,date,language,downloads" +
            "&sort[]=downloads+desc&rows=$maxItems&output=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string() ?: return@runCatching emptyList()
            parseBookSearchDocs(JSONObject(body))
        }
    }.getOrDefault(emptyList())

    private fun fetchMetadataJson(identifier: String): JSONObject? = runCatching {
        val req = Request.Builder()
            .url("https://archive.org/metadata/$identifier")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            JSONObject(body)
        }
    }.getOrNull()

    companion object {
        private const val USER_AGENT = "ShabekiPlayer/1.0.0"
        private const val FEATURED_AUDIO_KEY = "__featured_audiobooks__"
        private const val FEATURED_EBOOK_KEY = "__featured_ebooks__"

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
                    fmt.equals("VBR MP3", true) -> 4
                    fmt.equals("128Kbps MP3", true) -> 3
                    fmt.equals("Ogg Vorbis", true) -> 2
                    fmt.equals("64Kbps MP3", true) -> 1
                    name.endsWith(".mp3", true) || name.endsWith(".ogg", true) -> 2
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

            return BookItem(
                id = "ab_${doc.identifier}",
                archiveId = doc.identifier,
                title = title,
                author = author,
                mediaType = BookMediaType.AUDIOBOOK,
                description = description.ifBlank { "LibriVox / Internet Archive public-domain audiobook." },
                coverUri = "https://archive.org/services/img/${doc.identifier}",
                yearLabel = doc.yearLabel,
                language = language,
                sourceFormat = "MP3",
                downloadUrl = chapters.first().streamUrl,
                chapterCount = chapters.size,
                totalDurationMs = chapters.sumOf { it.durationMs },
                fileSizeBytes = chapters.sumOf { it.sizeBytes },
                narrator = narrator,
                chapters = chapters
            )
        }

        fun parseEbookMetadataJson(doc: BookSearchDoc, root: JSONObject): BookItem? {
            val server = root.optString("server").takeIf { it.isNotBlank() } ?: "archive.org"
            val dir = root.optString("dir").takeIf { it.isNotBlank() } ?: "/download/${doc.identifier}"
            val files = root.optJSONArray("files") ?: return null
            val meta = root.optJSONObject("metadata")

            var bestFile: JSONObject? = null
            var bestPriority = -1
            var bestFormat = ""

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
                if (priority > bestPriority) {
                    bestPriority = priority
                    bestFile = f
                    bestFormat = fmtLabel
                }
            }

            val chosen = bestFile ?: return null
            val fileName = chosen.optString("name")
            val sizeBytes = chosen.optString("size").toLongOrNull() ?: 0L
            val encodedPath = encodeArchivePath(fileName)
            val downloadUrl = "https://$server$dir/$encodedPath"
            val title = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: doc.title
            val author = extractFirstString(meta?.opt("creator")).ifBlank { doc.author }
            val description = cleanDescription(meta?.optString("description").orEmpty())
            val language = extractFirstString(meta?.opt("language")).ifBlank { doc.language }

            return BookItem(
                id = "eb_${doc.identifier}",
                archiveId = doc.identifier,
                title = title,
                author = author,
                mediaType = BookMediaType.EBOOK,
                description = description.ifBlank { "Open public-domain digital edition from Internet Archive ($bestFormat)." },
                coverUri = "https://archive.org/services/img/${doc.identifier}",
                yearLabel = doc.yearLabel,
                language = language,
                sourceFormat = bestFormat,
                downloadUrl = downloadUrl,
                chapterCount = 1,
                fileSizeBytes = sizeBytes
            )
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
