package com.shabeki.player.data.source

import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Free public-domain catalog source powered by Gutendex (Project Gutenberg API).
 * Returns EPUB and plain-text editions with 30+ items per page and full language filters.
 */
class GutendexProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) : BookSourceProvider {

    override val sourceId: String = SOURCE_ID
    override val sourceName: String = SOURCE_NAME
    override val supportedMediaTypes: Set<BookMediaType> = setOf(BookMediaType.EBOOK)

    private val searchCache = ConcurrentHashMap<String, BookSearchPage>()

    suspend fun loadPopularBooks(
        topic: String? = null,
        language: BookLanguageFilter = BookLanguageFilter.ALL,
        limit: Int = 12
    ): List<BookItem> = withContext(Dispatchers.IO) {
        val cleanTopic = topic?.trim()?.takeIf { it.isNotBlank() }
        val cacheKey = "hot_pop|${cleanTopic.orEmpty().lowercase(Locale.ROOT)}|${language.name}"
        searchCache[cacheKey]?.let { return@withContext it.items.take(limit) }

        val topicParam = cleanTopic?.let { "&topic=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val langParam = gutendexLanguageParam(language)
        val url = "https://gutendex.com/books?sort=popular$topicParam$langParam"
        val res = executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L)
        val body = res.getOrNull() ?: return@withContext emptyList()
        val parsed = runCatching { parseSearchJson(JSONObject(body), currentPage = 1) }.getOrNull()
        val items = parsed?.items.orEmpty()
        if (items.isNotEmpty() && parsed != null) {
            searchCache[cacheKey] = parsed
        }
        items.take(limit)
    }

    override suspend fun search(request: BookSearchRequest): BookSearchPage = withContext(Dispatchers.IO) {
        if (request.filter == DostoyCatalogFilter.AUDIOBOOK || request.filter == DostoyCatalogFilter.MODERN) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val clean = request.query.trim()
        if (clean.isEmpty()) return@withContext BookSearchPage(sourceId, sourceName, emptyList())

        val page = request.page.coerceAtLeast(1)
        val cacheKey = "${clean.lowercase(Locale.ROOT)}|${request.language.name}|$page"
        searchCache[cacheKey]?.let { return@withContext it }

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val langParam = gutendexLanguageParam(request.language)
        val url = "https://gutendex.com/books?search=$encoded$langParam&page=$page"

        val res = executePoliteHttpGet(httpClient, url, sourceName, callTimeoutSec = 6L)
        val body = res.getOrNull()
        if (body == null) {
            return@withContext BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                errorMessage = res.exceptionOrNull()?.message ?: "Gutendex search failed"
            )
        }

        val parsed = runCatching { parseSearchJson(JSONObject(body), currentPage = page) }
        val pageResult = parsed.getOrElse { err ->
            BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                errorMessage = "Could not parse Gutendex response: ${err.message}"
            )
        }
        if (pageResult.errorMessage == null && pageResult.items.isNotEmpty()) {
            searchCache[cacheKey] = pageResult
        }
        pageResult
    }

    companion object {
        const val SOURCE_ID = "gutendex"
        const val SOURCE_NAME = "Gutendex"

        private fun gutendexLanguageParam(language: BookLanguageFilter): String {
            val code = when (language) {
                BookLanguageFilter.ALL -> null
                BookLanguageFilter.ENGLISH -> "en"
                BookLanguageFilter.BENGALI -> "bn"
                BookLanguageFilter.HINDI -> "hi"
                BookLanguageFilter.RUSSIAN -> "ru"
                BookLanguageFilter.FRENCH -> "fr"
                BookLanguageFilter.SPANISH -> "es"
                BookLanguageFilter.GERMAN -> "de"
            } ?: return ""
            return "&languages=$code"
        }

        fun parseSearchJson(root: JSONObject, currentPage: Int = 1): BookSearchPage {
            val results = root.optJSONArray("results")
                ?: return BookSearchPage(SOURCE_ID, SOURCE_NAME, emptyList(), hasMore = false)
            val nextUrl = root.optString("next").takeIf { it.isNotBlank() && it != "null" }
            val items = mutableListOf<BookItem>()

            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val idNum = obj.optInt("id", -1)
                if (idNum <= 0) continue
                val title = obj.optString("title").trim().takeIf { it.isNotBlank() } ?: continue

                val authorsArr = obj.optJSONArray("authors")
                val authors = buildString {
                    if (authorsArr != null) {
                        for (a in 0 until minOf(authorsArr.length(), 2)) {
                            val authorObj = authorsArr.optJSONObject(a) ?: continue
                            val name = normalizeAuthorOrder(authorObj.optString("name"))
                            if (name.isNotBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(name)
                            }
                        }
                    }
                }.ifBlank { "Project Gutenberg" }

                val firstBirth = authorsArr?.optJSONObject(0)?.optInt("birth_year", 0) ?: 0
                val firstDeath = authorsArr?.optJSONObject(0)?.optInt("death_year", 0) ?: 0
                val yearLabel = when {
                    firstDeath in 1..2025 -> firstDeath.toString()
                    firstBirth in 1..2025 -> "$firstBirth–"
                    else -> "GUTENBERG"
                }

                val langsArr = obj.optJSONArray("languages")
                val rawLang = langsArr?.optString(0).orEmpty()
                val language = BookMergeEngine.normalizeLanguage(rawLang)

                val formats = obj.optJSONObject("formats") ?: continue
                val epubUrl = findBestFormatUrl(
                    formats,
                    listOf("application/epub+zip")
                )
                val txtUrl = findBestFormatUrl(
                    formats,
                    listOf("text/plain; charset=utf-8", "text/plain; charset=us-ascii", "text/plain")
                )
                val coverUrl = findBestFormatUrl(
                    formats,
                    listOf("image/jpeg", "image/png")
                )
                if (epubUrl == null && txtUrl == null) continue

                val summaryArr = obj.optJSONArray("summaries")
                val rawSummary = summaryArr?.optString(0)?.takeIf { it.isNotBlank() }
                val subjects = buildList {
                    val subjArr = obj.optJSONArray("subjects")
                    if (subjArr != null) {
                        for (s in 0 until minOf(subjArr.length(), 4)) {
                            val sub = subjArr.optString(s).trim()
                            if (sub.isNotBlank()) add(sub)
                        }
                    }
                }
                val fallbackFmt = if (epubUrl != null) "EPUB" else "TXT"
                val rawDesc = rawSummary ?: if (subjects.isNotEmpty()) {
                    "Project Gutenberg edition ($fallbackFmt). Subjects: ${subjects.joinToString(" · ")}."
                } else {
                    "Free public-domain Project Gutenberg edition ($fallbackFmt)."
                }
                val cleanDesc = ArchiveBooksProvider.cleanDescription(rawDesc)
                val bookId = "gut_$idNum"
                val extUrl = "https://www.gutenberg.org/ebooks/$idNum"

                val editions = buildList {
                    if (epubUrl != null) {
                        add(
                            BookEdition(
                                id = "gut_${idNum}_epub",
                                sourceId = SOURCE_ID,
                                sourceName = SOURCE_NAME,
                                mediaType = BookMediaType.EBOOK,
                                format = "EPUB",
                                downloadUrl = epubUrl,
                                externalUrl = extUrl,
                                language = language,
                                bookId = bookId,
                                description = cleanDesc,
                                coverUri = coverUrl,
                                yearLabel = yearLabel
                            )
                        )
                    }
                    if (txtUrl != null) {
                        add(
                            BookEdition(
                                id = "gut_${idNum}_txt",
                                sourceId = SOURCE_ID,
                                sourceName = SOURCE_NAME,
                                mediaType = BookMediaType.EBOOK,
                                format = "TXT",
                                downloadUrl = txtUrl,
                                externalUrl = extUrl,
                                language = language,
                                bookId = bookId,
                                description = cleanDesc,
                                coverUri = coverUrl,
                                yearLabel = yearLabel
                            )
                        )
                    }
                }
                val primaryEdition = editions.first()

                items += BookItem(
                    id = bookId,
                    title = title,
                    author = authors,
                    mediaType = BookMediaType.EBOOK,
                    description = cleanDesc,
                    coverUri = coverUrl,
                    yearLabel = yearLabel,
                    language = language,
                    sourceFormat = primaryEdition.format,
                    downloadUrl = primaryEdition.downloadUrl,
                    externalUrl = extUrl,
                    chapterCount = 1,
                    sourceId = SOURCE_ID,
                    sourceName = SOURCE_NAME,
                    editions = editions
                )
            }

            return BookSearchPage(
                sourceId = SOURCE_ID,
                sourceName = SOURCE_NAME,
                items = items,
                hasMore = nextUrl != null,
                nextPage = if (nextUrl != null) currentPage + 1 else null
            )
        }

        private fun findBestFormatUrl(formats: JSONObject, mimePrefixes: List<String>): String? {
            for (prefix in mimePrefixes) {
                val keys = formats.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.equals(prefix, ignoreCase = true) || key.startsWith(prefix, ignoreCase = true)) {
                        val value = formats.optString(key).trim()
                        if (value.startsWith("http")) return value
                    }
                }
            }
            return null
        }

        private fun normalizeAuthorOrder(raw: String): String {
            val clean = raw.trim()
            if (!clean.contains(',')) return clean
            val parts = clean.split(',').map { it.trim() }.filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[1]} ${parts[0]}" else clean
        }
    }
}
