package com.shabeki.player.data.source

import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.OpdsFeedConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Open Publication Distribution System (OPDS 1.2 Atom XML & OPDS 2.0 JSON) provider.
 * Supports built-in presets (Standard Ebooks) and user-configured OPDS catalog feeds.
 */
class OpdsBooksProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    @Volatile var feedsProvider: () -> List<OpdsFeedConfig> = { DEFAULT_PRESET_FEEDS }
) : BookSourceProvider {

    override val sourceId: String = SOURCE_ID
    override val sourceName: String = SOURCE_NAME
    override val supportedMediaTypes: Set<BookMediaType> = setOf(BookMediaType.EBOOK)

    data class ParsedOpdsFeed(
        val feedTitle: String,
        val entries: List<BookItem>,
        val nextUrl: String? = null,
        val searchTemplateUrl: String? = null,
        val opdsSearchDescUrl: String? = null,
        val subsectionUrls: List<String> = emptyList()
    )

    private val searchTemplateCache = ConcurrentHashMap<String, String>()
    private val searchCache = ConcurrentHashMap<String, CachedOpdsSearch>()

    private data class CachedOpdsSearch(
        val page: BookSearchPage,
        val cachedAtMs: Long
    )

    suspend fun warmUpFeeds() = withContext(Dispatchers.IO) {
        val enabled = feedsProvider().filter { it.enabled && it.url.isNotBlank() }
        if (enabled.isEmpty()) return@withContext
        coroutineScope {
            enabled.map { feed ->
                async {
                    if (searchTemplateCache.containsKey(feed.url)) return@async
                    val feedLabel = feed.title.ifBlank { SOURCE_NAME }
                    val rootBody = executePoliteHttpGet(httpClient, feed.url, feedLabel, callTimeoutSec = 6L).getOrNull()
                        ?: return@async
                    val parsed = parseFeedResponse(rootBody, feed.url, feedLabel) ?: return@async
                    var resolvedTemplate = parsed.searchTemplateUrl
                    val descUrl = parsed.opdsSearchDescUrl
                    if (resolvedTemplate == null && !descUrl.isNullOrBlank()) {
                        val osBody = executePoliteHttpGet(
                            httpClient,
                            descUrl,
                            feedLabel,
                            callTimeoutSec = 6L
                        ).getOrNull()
                        if (!osBody.isNullOrBlank()) {
                            resolvedTemplate = parseOpenSearchTemplate(osBody, descUrl)
                        }
                    }
                    resolvedTemplate?.takeIf { it.isNotBlank() }?.let { tmpl ->
                        searchTemplateCache[feed.url] = tmpl
                    }
                }
            }.awaitAll()
        }
    }
    private val pageNextUrls = ConcurrentHashMap<String, Map<String, String>>()

    override suspend fun search(request: BookSearchRequest): BookSearchPage = withContext(Dispatchers.IO) {
        if (request.filter == DostoyCatalogFilter.AUDIOBOOK || request.filter == DostoyCatalogFilter.MODERN) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val clean = request.query.trim()
        val enabledFeeds = feedsProvider().filter { it.enabled && it.url.startsWith("http", ignoreCase = true) }
        if (enabledFeeds.isEmpty()) {
            return@withContext BookSearchPage(sourceId, sourceName, emptyList(), hasMore = false)
        }
        val page = request.page.coerceAtLeast(1)
        val cacheKey = "${clean.lowercase(Locale.ROOT)}|${request.language.name}|$page|${enabledFeeds.joinToString(",") { it.url }}"
        val nowMs = System.currentTimeMillis()
        searchCache[cacheKey]?.let { cached ->
            if (nowMs - cached.cachedAtMs <= OPDS_SEARCH_CACHE_TTL_MS) {
                return@withContext cached.page
            }
            searchCache.remove(cacheKey)
        }

        val resultPage = coroutineScope {
            val perFeed = enabledFeeds.map { feed ->
                async {
                    querySingleFeed(
                        feed = feed,
                        query = clean,
                        page = page,
                        pageCacheKey = cacheKey
                    )
                }
            }.awaitAll()

            val items = perFeed.flatMap { it.items }
                .filter { BookMergeEngine.matchesLanguageFilter(it, request.language) }
                .distinctBy { it.id }
            val hasMore = perFeed.any { it.hasMore }
            val errors = perFeed.mapNotNull { it.errorMessage }.distinct()
            val errorMsg = if (items.isEmpty() && errors.isNotEmpty()) errors.joinToString("; ") else null

            BookSearchPage(
                sourceId = sourceId,
                sourceName = sourceName,
                items = items,
                hasMore = hasMore,
                nextPage = if (hasMore) page + 1 else null,
                errorMessage = errorMsg
            )
        }
        if (resultPage.errorMessage == null && (resultPage.items.isNotEmpty() || clean.isNotBlank())) {
            if (searchCache.size >= MAX_OPDS_SEARCH_CACHE_ENTRIES) {
                val oldestKey = searchCache.entries.minByOrNull { it.value.cachedAtMs }?.key
                if (oldestKey != null) searchCache.remove(oldestKey)
            }
            searchCache[cacheKey] = CachedOpdsSearch(page = resultPage, cachedAtMs = nowMs)
        }
        resultPage
    }

    /** Loads initial catalog entries from one enabled OPDS feed for quick verification or browsing. */
    suspend fun loadFeedCatalog(feed: OpdsFeedConfig): BookSearchPage = withContext(Dispatchers.IO) {
        querySingleFeed(feed = feed, query = "", page = 1, pageCacheKey = "browse_${feed.id}")
    }

    private suspend fun querySingleFeed(
        feed: OpdsFeedConfig,
        query: String,
        page: Int,
        pageCacheKey: String
    ): BookSearchPage {
        val feedLabel = feed.title.ifBlank { feed.url.substringAfter("://").substringBefore('/') }

        // If requesting page > 1, follow stored rel="next" link when present
        val nextMap = if (page > 1) pageNextUrls["${pageCacheKey}|$page"].orEmpty() else emptyMap()
        if (page > 1) {
            val nextTarget = nextMap[feed.id]
                ?: return BookSearchPage(sourceId, feedLabel, emptyList(), hasMore = false)
            val bodyRes = executePoliteHttpGet(httpClient, nextTarget, feedLabel, callTimeoutSec = 6L)
            val body = bodyRes.getOrNull()
                ?: return BookSearchPage(
                    sourceId = sourceId,
                    sourceName = feedLabel,
                    errorMessage = formatFeedError(feed, feedLabel, bodyRes.exceptionOrNull(), query.isNotBlank())
                )
            val parsed = parseFeedResponse(body, nextTarget, feedLabel)
                ?: return BookSearchPage(sourceId, feedLabel, errorMessage = "Invalid OPDS feed format from $feedLabel")
            if (!parsed.nextUrl.isNullOrBlank()) {
                storeNextUrl(pageCacheKey, page + 1, feed.id, parsed.nextUrl)
            }
            return BookSearchPage(
                sourceId = sourceId,
                sourceName = feedLabel,
                items = parsed.entries,
                hasMore = !parsed.nextUrl.isNullOrBlank(),
                nextPage = if (!parsed.nextUrl.isNullOrBlank()) page + 1 else null
            )
        }

        // Page 1: Resolve OpenSearch template if searching with a non-empty query
        if (query.isNotBlank()) {
            val cachedTemplate = searchTemplateCache[feed.url]
            if (cachedTemplate != null) {
                val searchUrl = expandSearchTemplate(cachedTemplate, query)
                return fetchAndFilterFeedUrl(searchUrl, feed, feedLabel, query, pageCacheKey, page)
            }
        }

        val rootRes = executePoliteHttpGet(httpClient, feed.url, feedLabel, callTimeoutSec = 6L)
        val rootBody = rootRes.getOrNull()
            ?: return BookSearchPage(
                sourceId = sourceId,
                sourceName = feedLabel,
                errorMessage = formatFeedError(feed, feedLabel, rootRes.exceptionOrNull(), query.isNotBlank())
            )
        val rootParsed = parseFeedResponse(rootBody, feed.url, feedLabel)
            ?: return BookSearchPage(sourceId, feedLabel, errorMessage = "Unrecognized OPDS XML/JSON response from $feedLabel")

        var resolvedTemplate = rootParsed.searchTemplateUrl
        if (resolvedTemplate == null && !rootParsed.opdsSearchDescUrl.isNullOrBlank()) {
            val osBody = executePoliteHttpGet(httpClient, rootParsed.opdsSearchDescUrl, feedLabel, callTimeoutSec = 6L).getOrNull()
            if (osBody != null) {
                resolvedTemplate = parseOpenSearchTemplate(osBody, rootParsed.opdsSearchDescUrl)
            }
        }
        if (resolvedTemplate != null) {
            searchTemplateCache[feed.url] = resolvedTemplate
            if (query.isNotBlank()) {
                val searchUrl = expandSearchTemplate(resolvedTemplate, query)
                return fetchAndFilterFeedUrl(searchUrl, feed, feedLabel, query, pageCacheKey, page)
            }
        }

        if (rootParsed.entries.isNotEmpty()) {
            val filtered = if (query.isBlank()) rootParsed.entries else filterEntriesLocally(rootParsed.entries, query)
            if (!rootParsed.nextUrl.isNullOrBlank()) {
                storeNextUrl(pageCacheKey, page + 1, feed.id, rootParsed.nextUrl)
            }
            return BookSearchPage(
                sourceId = sourceId,
                sourceName = feedLabel,
                items = filtered,
                hasMore = !rootParsed.nextUrl.isNullOrBlank(),
                nextPage = if (!rootParsed.nextUrl.isNullOrBlank()) page + 1 else null
            )
        }

        // Navigation-only root feed (e.g. Standard Ebooks root): inspect first subsection catalog ("All Ebooks" / "Newest")
        val preferredSub = rootParsed.subsectionUrls.firstOrNull {
            it.contains("/all", ignoreCase = true) || it.contains("all", ignoreCase = true)
        } ?: rootParsed.subsectionUrls.firstOrNull()
            ?: return BookSearchPage(sourceId, feedLabel, emptyList(), hasMore = false)

        val fallbackSearchUrl = if (query.isNotBlank() && preferredSub.contains("standardebooks.org", ignoreCase = true)) {
            val base = preferredSub.substringBefore('?')
            "$base?query=${URLEncoder.encode(query, "UTF-8")}"
        } else {
            preferredSub
        }
        return fetchAndFilterFeedUrl(fallbackSearchUrl, feed, feedLabel, query, pageCacheKey, page)
    }

    private suspend fun fetchAndFilterFeedUrl(
        targetUrl: String,
        feed: OpdsFeedConfig,
        feedLabel: String,
        query: String,
        pageCacheKey: String,
        page: Int
    ): BookSearchPage {
        val bodyRes = executePoliteHttpGet(httpClient, targetUrl, feedLabel, callTimeoutSec = 6L)
        val body = bodyRes.getOrNull()
            ?: return BookSearchPage(
                sourceId = sourceId,
                sourceName = feedLabel,
                errorMessage = formatFeedError(feed, feedLabel, bodyRes.exceptionOrNull(), query.isNotBlank())
            )
        val parsed = parseFeedResponse(body, targetUrl, feedLabel)
            ?: return BookSearchPage(sourceId, feedLabel, errorMessage = "Invalid OPDS response from $feedLabel")
        val items = if (query.isBlank() || parsed.entries.size >= 3) {
            parsed.entries
        } else {
            // If server already filtered via OpenSearch / query parameter keep all results; otherwise soft match
            val matched = filterEntriesLocally(parsed.entries, query)
            matched.ifEmpty { parsed.entries }
        }
        if (!parsed.nextUrl.isNullOrBlank()) {
            storeNextUrl(pageCacheKey, page + 1, feed.id, parsed.nextUrl)
        }
        return BookSearchPage(
            sourceId = sourceId,
            sourceName = feedLabel,
            items = items,
            hasMore = !parsed.nextUrl.isNullOrBlank(),
            nextPage = if (!parsed.nextUrl.isNullOrBlank()) page + 1 else null
        )
    }

    private fun storeNextUrl(pageCacheKey: String, targetPage: Int, feedId: String, nextUrl: String) {
        val key = "$pageCacheKey|$targetPage"
        val current = pageNextUrls[key].orEmpty().toMutableMap()
        current[feedId] = nextUrl
        pageNextUrls[key] = current
    }

    private fun formatFeedError(
        feed: OpdsFeedConfig,
        feedLabel: String,
        err: Throwable?,
        suppressPresetAuthNoise: Boolean
    ): String? {
        if (err is HttpStatusException && (err.code == 401 || err.code == 403)) {
            if (feed.isPreset && suppressPresetAuthNoise) return null
            return "$feedLabel OPDS now requires authentication (HTTP ${err.code})."
        }
        return err?.message
    }

    companion object {
        const val SOURCE_ID = "opds"
        const val SOURCE_NAME = "OPDS Catalog"
        private const val OPDS_SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L
        private const val MAX_OPDS_SEARCH_CACHE_ENTRIES = 48

        val DEFAULT_PRESET_FEEDS: List<OpdsFeedConfig> = listOf(
            OpdsFeedConfig(
                id = "opds_standard_ebooks",
                title = "Standard Ebooks",
                url = "https://standardebooks.org/feeds/opds",
                enabled = true,
                isPreset = true
            )
        )

        fun parseFeedResponse(body: String, baseUrl: String, feedLabel: String = SOURCE_NAME): ParsedOpdsFeed? {
            val trimmed = body.trimStart()
            return if (trimmed.startsWith("{")) {
                runCatching { parseOpds2Json(JSONObject(trimmed), baseUrl, feedLabel) }.getOrNull()
            } else {
                runCatching { parseAtomFeedXml(trimmed, baseUrl, feedLabel) }.getOrNull()
            }
        }

        fun parseAtomFeedXml(xml: String, baseUrl: String, feedLabel: String = SOURCE_NAME): ParsedOpdsFeed {
            val factory = newSecureXmlDocumentBuilderFactory(namespaceAware = true, disallowDoctype = true)
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val rootEl = doc.documentElement
            val feedTitle = directChildText(rootEl, "title")?.takeIf { it.isNotBlank() } ?: feedLabel
            var nextUrl: String? = null
            var searchTemplateUrl: String? = null
            var opdsSearchDescUrl: String? = null
            val subsectionUrls = mutableListOf<String>()

            val childNodes = rootEl.childNodes
            val entries = mutableListOf<BookItem>()
            for (i in 0 until childNodes.length) {
                val el = childNodes.item(i) as? Element ?: continue
                val local = el.localName ?: el.tagName.substringAfter(':')
                when (local) {
                    "link" -> {
                        val rel = el.getAttribute("rel").lowercase(Locale.ROOT)
                        val type = el.getAttribute("type").lowercase(Locale.ROOT)
                        val href = resolveRelativeUrl(baseUrl, el.getAttribute("href")) ?: continue
                        when {
                            rel == "next" -> nextUrl = href
                            rel == "search" && (type.contains("opensearch") || href.endsWith(".xml", true)) ->
                                opdsSearchDescUrl = href
                            rel == "search" && type.contains("atom") ->
                                searchTemplateUrl = if (href.contains("{searchTerms}")) href else "$href?query={searchTerms}"
                            type.contains("opds-catalog") &&
                                !rel.contains("self") && !rel.contains("start") && !rel.contains("up") ->
                                subsectionUrls += href
                        }
                    }
                    "entry" -> {
                        parseAtomEntry(el, baseUrl, feedLabel)?.let(entries::add)
                    }
                }
            }

            return ParsedOpdsFeed(
                feedTitle = feedTitle,
                entries = entries,
                nextUrl = nextUrl,
                searchTemplateUrl = searchTemplateUrl,
                opdsSearchDescUrl = opdsSearchDescUrl,
                subsectionUrls = subsectionUrls.distinct()
            )
        }

        private fun parseAtomEntry(entry: Element, baseUrl: String, feedLabel: String): BookItem? {
            val rawId = directChildText(entry, "id").orEmpty().trim()
            val title = directChildText(entry, "title")?.trim()?.takeIf { it.isNotBlank() } ?: return null

            val authors = buildList {
                val kids = entry.childNodes
                for (i in 0 until kids.length) {
                    val el = kids.item(i) as? Element ?: continue
                    val local = el.localName ?: el.tagName.substringAfter(':')
                    if (local == "author") {
                        val name = directChildText(el, "name")?.trim().orEmpty()
                        if (name.isNotBlank()) add(name)
                    }
                }
            }.joinToString(", ").ifBlank { feedLabel }

            val summaryRaw = directChildText(entry, "summary").orEmpty()
                .ifBlank { directChildText(entry, "content").orEmpty() }
            val description = ArchiveBooksProvider.cleanDescription(summaryRaw)
            val langRaw = firstDescendantTextByLocalName(entry, "language").orEmpty()
            val language = BookMergeEngine.normalizeLanguage(langRaw)
            val year = firstDescendantTextByLocalName(entry, "issued")
                ?.take(4)
                ?: directChildText(entry, "updated")?.take(4)
                ?: "OPDS"

            data class AcquisitionLink(val priority: Int, val format: String, val url: String)
            val acqLinks = mutableListOf<AcquisitionLink>()
            var coverUri: String? = null
            var alternateUrl: String? = null

            val kids = entry.childNodes
            for (i in 0 until kids.length) {
                val el = kids.item(i) as? Element ?: continue
                val local = el.localName ?: el.tagName.substringAfter(':')
                if (local != "link") continue
                val rel = el.getAttribute("rel").lowercase(Locale.ROOT)
                val type = el.getAttribute("type").lowercase(Locale.ROOT)
                val href = resolveRelativeUrl(baseUrl, el.getAttribute("href")) ?: continue

                when {
                    rel.contains("opds-spec.org/image") || type.startsWith("image/") -> {
                        if (coverUri == null || !rel.contains("thumbnail")) {
                            coverUri = href
                        }
                    }
                    rel == "alternate" && type.contains("html") -> {
                        if (alternateUrl == null) alternateUrl = href
                    }
                    rel.contains("acquisition") ||
                        type.contains("epub") ||
                        type.startsWith("text/plain") -> {
                        val (priority, fmt) = when {
                            type.contains("epub") || href.endsWith(".epub", true) -> 5 to "EPUB"
                            type.startsWith("text/plain") || href.endsWith(".txt", true) -> 3 to "TXT"
                            else -> -1 to ""
                        }
                        if (priority > 0) {
                            acqLinks += AcquisitionLink(priority, fmt, href)
                        }
                    }
                }
            }

            if (acqLinks.isEmpty()) return null
            val sortedAcq = acqLinks.sortedByDescending { it.priority }
            val primary = sortedAcq.first()
            val stableHash = (rawId.ifBlank { "$title|$authors|${primary.url}" }).hashCode().toUInt()
            val id = "opds_$stableHash"

            val finalDesc = description.ifBlank { "$feedLabel OPDS catalog edition (${primary.format})." }
            val editions = sortedAcq.distinctBy { it.format }.map { link ->
                BookEdition(
                    id = "${id}_${link.format}",
                    sourceId = SOURCE_ID,
                    sourceName = feedLabel,
                    mediaType = BookMediaType.EBOOK,
                    format = link.format,
                    downloadUrl = link.url,
                    externalUrl = alternateUrl,
                    language = language,
                    bookId = id,
                    description = finalDesc,
                    coverUri = coverUri,
                    yearLabel = year
                )
            }

            return BookItem(
                id = id,
                title = title,
                author = authors,
                mediaType = BookMediaType.EBOOK,
                description = finalDesc,
                coverUri = coverUri,
                yearLabel = year,
                language = language,
                sourceFormat = primary.format,
                downloadUrl = primary.url,
                externalUrl = alternateUrl,
                chapterCount = 1,
                sourceId = SOURCE_ID,
                sourceName = feedLabel,
                editions = editions
            )
        }

        fun parseOpds2Json(root: JSONObject, baseUrl: String, feedLabel: String = SOURCE_NAME): ParsedOpdsFeed {
            val metadata = root.optJSONObject("metadata")
            val feedTitle = metadata?.optString("title")?.takeIf { it.isNotBlank() } ?: feedLabel
            var nextUrl: String? = null
            var searchUrl: String? = null

            val rootLinks = root.optJSONArray("links")
            if (rootLinks != null) {
                for (i in 0 until rootLinks.length()) {
                    val link = rootLinks.optJSONObject(i) ?: continue
                    val rel = link.optString("rel").lowercase(Locale.ROOT)
                    val href = resolveRelativeUrl(baseUrl, link.optString("href")) ?: continue
                    if (rel == "next") nextUrl = href
                    if (rel == "search") {
                        searchUrl = if (link.optBoolean("templated", false) || href.contains("{")) href else null
                    }
                }
            }

            val pubs = root.optJSONArray("publications")
            val entries = mutableListOf<BookItem>()
            if (pubs != null) {
                for (i in 0 until pubs.length()) {
                    val pub = pubs.optJSONObject(i) ?: continue
                    val meta = pub.optJSONObject("metadata") ?: continue
                    val title = meta.optString("title").trim().takeIf { it.isNotBlank() } ?: continue
                    val authorRaw = meta.opt("author")
                    val author = when (authorRaw) {
                        is JSONObject -> authorRaw.optString("name")
                        is org.json.JSONArray -> authorRaw.optJSONObject(0)?.optString("name")
                            ?: authorRaw.optString(0)
                        is String -> authorRaw
                        else -> feedLabel
                    }.ifBlank { feedLabel }
                    val language = BookMergeEngine.normalizeLanguage(meta.optString("language"))
                    val desc = ArchiveBooksProvider.cleanDescription(meta.optString("description"))
                    val images = pub.optJSONArray("images")
                    val coverUri = images?.optJSONObject(0)?.optString("href")
                        ?.let { resolveRelativeUrl(baseUrl, it) }

                    val links = pub.optJSONArray("links") ?: continue
                    var bestUrl: String? = null
                    var bestFmt = ""
                    for (j in 0 until links.length()) {
                        val l = links.optJSONObject(j) ?: continue
                        val type = l.optString("type").lowercase(Locale.ROOT)
                        val href = resolveRelativeUrl(baseUrl, l.optString("href")) ?: continue
                        if (type.contains("epub") || href.endsWith(".epub", true)) {
                            bestUrl = href
                            bestFmt = "EPUB"
                            break
                        } else if (bestUrl == null && (type.startsWith("text/plain") || href.endsWith(".txt", true))) {
                            bestUrl = href
                            bestFmt = "TXT"
                        }
                    }
                    if (bestUrl == null) continue

                    val stableHash = (meta.optString("identifier").ifBlank { "$title|$author|$bestUrl" }).hashCode().toUInt()
                    val id = "opds_$stableHash"
                    val finalDesc = desc.ifBlank { "$feedLabel OPDS 2.0 edition ($bestFmt)." }
                    val year = meta.optString("published").take(4).ifBlank { "OPDS" }
                    entries += BookItem(
                        id = id,
                        title = title,
                        author = author,
                        mediaType = BookMediaType.EBOOK,
                        description = finalDesc,
                        coverUri = coverUri,
                        yearLabel = year,
                        language = language,
                        sourceFormat = bestFmt,
                        downloadUrl = bestUrl,
                        sourceId = SOURCE_ID,
                        sourceName = feedLabel,
                        editions = listOf(
                            BookEdition(
                                id = "${id}_$bestFmt",
                                sourceId = SOURCE_ID,
                                sourceName = feedLabel,
                                mediaType = BookMediaType.EBOOK,
                                format = bestFmt,
                                downloadUrl = bestUrl,
                                language = language,
                                bookId = id,
                                description = finalDesc,
                                coverUri = coverUri,
                                yearLabel = year
                            )
                        )
                    )
                }
            }

            return ParsedOpdsFeed(
                feedTitle = feedTitle,
                entries = entries,
                nextUrl = nextUrl,
                searchTemplateUrl = searchUrl
            )
        }

        fun parseOpenSearchTemplate(xml: String, baseUrl: String): String? = runCatching {
            val factory = newSecureXmlDocumentBuilderFactory(namespaceAware = true, disallowDoctype = true)
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val urls = doc.getElementsByTagNameNS("*", "Url")
            val candidates = (0 until urls.length).mapNotNull { urls.item(it) as? Element } +
                (0 until doc.getElementsByTagName("Url").length).mapNotNull {
                    doc.getElementsByTagName("Url").item(it) as? Element
                }
            val chosen = candidates.firstOrNull {
                val type = it.getAttribute("type").lowercase(Locale.ROOT)
                type.contains("atom") || type.contains("opds")
            } ?: candidates.firstOrNull()
            chosen?.getAttribute("template")?.let { resolveRelativeUrl(baseUrl, it) }
        }.getOrNull()

        private fun expandSearchTemplate(template: String, query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return template
                .replace("{searchTerms}", encoded)
                .replace("{searchTerms?}", encoded)
        }

        private fun filterEntriesLocally(entries: List<BookItem>, query: String): List<BookItem> {
            val tokens = query.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 2 }
            if (tokens.isEmpty()) return entries
            return entries.filter { item ->
                val hay = "${item.title} ${item.author} ${item.description}".lowercase(Locale.ROOT)
                tokens.all { hay.contains(it) }
            }
        }

        internal fun resolveRelativeUrl(baseUrl: String, href: String?): String? {
            val clean = href?.trim()?.takeIf { it.isNotBlank() } ?: return null
            if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
            val encodedBraces = clean.replace("{", "%7B").replace("}", "%7D")
            return runCatching {
                URI(baseUrl).resolve(encodedBraces).toString()
                    .replace("%7B", "{")
                    .replace("%7D", "}")
            }.getOrDefault(clean)
        }

        private fun directChildText(parent: Element, localName: String): String? {
            val kids = parent.childNodes
            for (i in 0 until kids.length) {
                val el = kids.item(i) as? Element ?: continue
                val name = el.localName ?: el.tagName.substringAfter(':')
                if (name == localName) {
                    return el.textContent
                }
            }
            return null
        }

        private fun firstDescendantTextByLocalName(parent: Element, localName: String): String? {
            val nsNodes = parent.getElementsByTagNameNS("*", localName)
            if (nsNodes.length > 0) return nsNodes.item(0)?.textContent?.trim()
            val plain = parent.getElementsByTagName(localName)
            return if (plain.length > 0) plain.item(0)?.textContent?.trim() else null
        }
    }
}
