package com.shabeki.player.data.source

import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.StringReader
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import org.xml.sax.InputSource

/**
 * Direct LibriVox audiobook catalog source using the public LibriVox REST & RSS APIs.
 * Supports title/author search, inline extended chapters, RSS chapter fallback, and streaming/download.
 */
class LibriVoxProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) : BookSourceProvider {

    override val sourceId: String = SOURCE_ID
    override val sourceName: String = SOURCE_NAME
    override val supportedMediaTypes: Set<BookMediaType> = setOf(BookMediaType.AUDIOBOOK)

    private val searchCache = ConcurrentHashMap<String, BookSearchPage>()
    private val detailCache = ConcurrentHashMap<String, BookItem>()

    override suspend fun search(request: BookSearchRequest): BookSearchPage = withContext(Dispatchers.IO) {
        if (request.filter == DostoyCatalogFilter.EBOOK || request.filter == DostoyCatalogFilter.MODERN) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val clean = request.query.trim()
        if (clean.isEmpty()) return@withContext BookSearchPage(sourceId, sourceName, emptyList())

        val page = request.page.coerceAtLeast(1)
        val pageSize = request.pageSize.coerceAtLeast(20)
        val offset = (page - 1) * pageSize
        val cacheKey = "${clean.lowercase(Locale.ROOT)}|${request.language.name}|$page|$pageSize"
        searchCache[cacheKey]?.let { return@withContext it }

        // LibriVox matches `^prefix` for prefix search; without `^` it returns broader title matches
        val encodedTitle = URLEncoder.encode(clean, "UTF-8")
        val titleUrl = "https://librivox.org/api/feed/audiobooks" +
            "?title=$encodedTitle&extended=1&format=json&limit=$pageSize&offset=$offset"

        var items: List<BookItem>
        var firstError: String?

        if (page == 1 && clean.length >= 3) {
            val authorToken = clean.substringAfterLast(' ').ifBlank { clean }
            val encodedAuthor = URLEncoder.encode(authorToken, "UTF-8")
            val authorUrl = "https://librivox.org/api/feed/audiobooks" +
                "?author=$encodedAuthor&extended=1&format=json&limit=$pageSize&offset=0"

            val pair = coroutineScope {
                val titleDeferred = async { executePoliteHttpGet(httpClient, titleUrl, sourceName, callTimeoutSec = 6L) }
                val authorDeferred = async { executePoliteHttpGet(httpClient, authorUrl, sourceName, callTimeoutSec = 6L) }
                titleDeferred.await() to authorDeferred.await()
            }
            val titleRes = pair.first
            val authorRes = pair.second
            val titleItems = titleRes.getOrNull()?.let { body ->
                runCatching { parseSearchJson(JSONObject(body)) }.getOrDefault(emptyList())
            }.orEmpty()
            val authorItems = authorRes.getOrNull()?.let { body ->
                runCatching { parseSearchJson(JSONObject(body)) }.getOrDefault(emptyList())
            }.orEmpty()
            items = (titleItems + authorItems).distinctBy { it.id }
            // LibriVox answers HTTP 404 when a search matches nothing (or a page is past the end).
            // That means "no results", so only other failures are shown as an error.
            firstError = if (items.isEmpty()) {
                listOf(titleRes, authorRes)
                    .firstOrNull { it.isFailure && !it.isHttpNotFound() }
                    ?.exceptionOrNull()?.message
            } else {
                null
            }
        } else {
            val titleRes = executePoliteHttpGet(httpClient, titleUrl, sourceName, callTimeoutSec = 6L)
            items = titleRes.getOrNull()?.let { body ->
                runCatching { parseSearchJson(JSONObject(body)) }.getOrDefault(emptyList())
            }.orEmpty()
            firstError = if (items.isEmpty() && !titleRes.isHttpNotFound()) {
                titleRes.exceptionOrNull()?.message
            } else {
                null
            }
        }

        val filtered = if (request.language == BookLanguageFilter.ALL) {
            items
        } else {
            items.filter { BookMergeEngine.matchesLanguageFilter(it, request.language) }
        }
        val hasMore = items.size >= pageSize
        val pageResult = BookSearchPage(
            sourceId = sourceId,
            sourceName = sourceName,
            items = filtered,
            hasMore = hasMore,
            nextPage = if (hasMore) page + 1 else null,
            errorMessage = if (filtered.isEmpty()) firstError else null
        )
        if (pageResult.errorMessage == null && pageResult.items.isNotEmpty()) {
            searchCache[cacheKey] = pageResult
        }
        pageResult
    }

    override suspend fun loadDetails(book: BookItem): BookDetailsResult = withContext(Dispatchers.IO) {
        if (book.chapters.isNotEmpty()) return@withContext BookDetailsResult(book)
        detailCache[book.id]?.let { return@withContext BookDetailsResult(it) }

        val rssUrl = book.externalUrl?.takeIf { it.contains("librivox.org/rss/", ignoreCase = true) }
        if (rssUrl != null) {
            val rssRes = executePoliteHttpGet(httpClient, rssUrl, sourceName)
            val rssBody = rssRes.getOrNull()
            if (rssBody != null) {
                val parsed = runCatching { parseRssFeedXml(rssBody, book) }.getOrNull()
                if (parsed != null && parsed.chapters.isNotEmpty()) {
                    detailCache[book.id] = parsed
                    return@withContext BookDetailsResult(parsed)
                }
            } else {
                val message = if (rssRes.isHttpNotFound()) {
                    "LibriVox could not find the chapter list for this audiobook"
                } else {
                    rssRes.exceptionOrNull()?.message
                }
                return@withContext BookDetailsResult(book, errorMessage = message)
            }
        }
        BookDetailsResult(book)
    }

    companion object {
        const val SOURCE_ID = "librivox"
        const val SOURCE_NAME = "LibriVox"

        fun parseSearchJson(root: JSONObject): List<BookItem> {
            val booksRaw = root.opt("books") ?: return emptyList()
            val objects = mutableListOf<JSONObject>()
            when (booksRaw) {
                is JSONArray -> {
                    for (i in 0 until booksRaw.length()) {
                        booksRaw.optJSONObject(i)?.let(objects::add)
                    }
                }
                is JSONObject -> {
                    val keys = booksRaw.keys()
                    while (keys.hasNext()) {
                        booksRaw.optJSONObject(keys.next())?.let(objects::add)
                    }
                }
            }
            return objects.mapNotNull(::parseBookObject)
        }

        private fun parseBookObject(obj: JSONObject): BookItem? {
            val rawId = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (rawId.isBlank() || title.isBlank()) return null

            val authors = extractAuthors(obj.optJSONArray("authors"))
            val desc = ArchiveBooksProvider.cleanDescription(obj.optString("description"))
            val lang = BookMergeEngine.normalizeLanguage(obj.optString("language"))
            val year = obj.optString("copyright_year").trim().takeIf { it.isNotBlank() && it != "0" } ?: "LIBRIVOX"
            val rssUrl = obj.optString("url_rss").trim().takeIf { it.startsWith("http") }
            val iarchiveUrl = obj.optString("url_iarchive").trim()
            val archiveId = extractArchiveIdentifier(iarchiveUrl)
            val coverUri = archiveId?.let { "https://archive.org/services/img/$it" }

            val sectionsArr = obj.optJSONArray("sections")
            val chapters = mutableListOf<AudiobookChapter>()
            var narrator = ""
            if (sectionsArr != null) {
                for (i in 0 until sectionsArr.length()) {
                    val s = sectionsArr.optJSONObject(i) ?: continue
                    val streamUrl = s.optString("listen_url").trim()
                    if (!streamUrl.startsWith("http")) continue
                    val chTitle = s.optString("title").trim().ifBlank { "Section ${chapters.size + 1}" }
                    val durMs = parsePlaytimeMs(s.optString("playtime")) ?: 300_000L
                    if (narrator.isBlank()) {
                        val readers = s.optJSONArray("readers")
                        narrator = readers?.optJSONObject(0)?.optString("display_name")?.trim().orEmpty()
                    }
                    chapters += AudiobookChapter(
                        index = chapters.size,
                        title = chTitle,
                        streamUrl = streamUrl,
                        durationMs = durMs
                    )
                }
            }

            val totalSecs = obj.optLong("totaltimesecs", 0L)
            val totalDurationMs = if (totalSecs > 0L) totalSecs * 1000L else chapters.sumOf { it.durationMs }
            val sectionCount = obj.optInt("num_sections", chapters.size).coerceAtLeast(chapters.size).coerceAtLeast(1)
            val primaryDownload = chapters.firstOrNull()?.streamUrl
                ?: obj.optString("url_zip_file").takeIf { it.startsWith("http") }

            if (primaryDownload == null && archiveId == null && rssUrl == null) return null

            val id = "lv_$rawId"
            val external = rssUrl ?: obj.optString("url_librivox").takeIf { it.startsWith("http") }
                ?: iarchiveUrl.takeIf { it.startsWith("http") }

            val finalDesc = desc.ifBlank { "LibriVox volunteer-recorded public-domain audiobook." }
            return BookItem(
                id = id,
                archiveId = archiveId,
                title = title,
                author = authors,
                mediaType = BookMediaType.AUDIOBOOK,
                description = finalDesc,
                coverUri = coverUri,
                yearLabel = year,
                language = lang,
                sourceFormat = "MP3",
                downloadUrl = primaryDownload,
                externalUrl = external,
                chapterCount = sectionCount,
                totalDurationMs = totalDurationMs,
                narrator = narrator,
                chapters = chapters,
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                editions = listOf(
                    BookEdition(
                        id = id,
                        sourceId = SOURCE_ID,
                        sourceName = SOURCE_NAME,
                        mediaType = BookMediaType.AUDIOBOOK,
                        format = "MP3",
                        downloadUrl = primaryDownload,
                        externalUrl = external,
                        language = lang,
                        archiveId = archiveId,
                        bookId = id,
                        description = finalDesc,
                        coverUri = coverUri,
                        yearLabel = year,
                        chapterCount = sectionCount,
                        totalDurationMs = totalDurationMs,
                        narrator = narrator,
                        chapters = chapters
                    )
                )
            )
        }

        fun parseRssFeedXml(xmlContent: String, baseBook: BookItem): BookItem {
            val factory = newSecureXmlDocumentBuilderFactory(namespaceAware = true, disallowDoctype = true)
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xmlContent)))
            val items = doc.getElementsByTagName("item")
            val chapters = mutableListOf<AudiobookChapter>()

            for (i in 0 until items.length) {
                val el = items.item(i) as? Element ?: continue
                val title = firstTagText(el, "title")?.ifBlank { null } ?: "Chapter ${chapters.size + 1}"
                val enclosures = el.getElementsByTagName("enclosure")
                val encEl = if (enclosures.length > 0) enclosures.item(0) as? Element else null
                val streamUrl = encEl?.getAttribute("url")?.trim().orEmpty()
                if (!streamUrl.startsWith("http")) continue
                val sizeBytes = encEl?.getAttribute("length")?.toLongOrNull() ?: 0L
                val rawDur = firstTagText(el, "duration")
                val durMs = parsePlaytimeMs(rawDur) ?: 300_000L

                chapters += AudiobookChapter(
                    index = chapters.size,
                    title = title.trim(),
                    streamUrl = streamUrl,
                    durationMs = durMs,
                    sizeBytes = sizeBytes
                )
            }
            if (chapters.isEmpty()) return baseBook
            val totalDur = chapters.sumOf { it.durationMs }
            val totalBytes = chapters.sumOf { it.sizeBytes }
            return baseBook.copy(
                downloadUrl = chapters.first().streamUrl,
                chapterCount = chapters.size,
                totalDurationMs = if (baseBook.totalDurationMs > 0L) baseBook.totalDurationMs else totalDur,
                fileSizeBytes = totalBytes,
                chapters = chapters
            )
        }

        private fun firstTagText(parent: Element, localName: String): String? {
            val nodes = parent.getElementsByTagNameNS("*", localName)
            if (nodes.length > 0) {
                return nodes.item(0)?.textContent?.trim()
            }
            val plain = parent.getElementsByTagName(localName)
            return if (plain.length > 0) plain.item(0)?.textContent?.trim() else null
        }

        private fun extractAuthors(arr: JSONArray?): String {
            if (arr == null || arr.length() == 0) return "LibriVox Community"
            val names = mutableListOf<String>()
            for (i in 0 until minOf(arr.length(), 2)) {
                val a = arr.optJSONObject(i) ?: continue
                val first = a.optString("first_name").trim()
                val last = a.optString("last_name").trim()
                val joined = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ")
                if (joined.isNotBlank()) names += joined
            }
            return names.joinToString(", ").ifBlank { "LibriVox Community" }
        }

        private fun extractArchiveIdentifier(url: String): String? {
            if (url.isBlank() || !url.contains("archive.org/details/")) return null
            return url.substringAfter("archive.org/details/")
                .substringBefore('/')
                .substringBefore('?')
                .trim()
                .takeIf { it.isNotBlank() }
        }

        internal fun parsePlaytimeMs(raw: String?): Long? {
            val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (clean.contains(':')) {
                val parts = clean.split(':').mapNotNull { it.trim().toLongOrNull() }
                return when (parts.size) {
                    2 -> (parts[0] * 60L + parts[1]) * 1000L
                    3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                    else -> null
                }?.takeIf { it > 0L }
            }
            return clean.toDoubleOrNull()?.let { (it * 1000.0).toLong().takeIf { ms -> ms > 0L } }
        }
    }
}
