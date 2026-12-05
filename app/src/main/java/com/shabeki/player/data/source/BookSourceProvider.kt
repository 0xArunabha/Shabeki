package com.shabeki.player.data.source

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal const val SHABEKI_USER_AGENT =
    "ShabekiPlayer/1.0.0 (Android; offline-reader-audio; +https://github.com/0xArunabha/Shabeki)"

data class BookSearchRequest(
    val query: String,
    val filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
    val language: BookLanguageFilter = BookLanguageFilter.ALL,
    val page: Int = 1,
    val pageSize: Int = 24
)

data class BookSearchPage(
    val sourceId: String,
    val sourceName: String,
    val items: List<BookItem> = emptyList(),
    val hasMore: Boolean = false,
    val nextPage: Int? = null,
    val errorMessage: String? = null
)

data class BookDetailsResult(
    val book: BookItem,
    val errorMessage: String? = null
)

/**
 * Shared modular contract for all book & audiobook catalog sources
 * (Open Library, Internet Archive, Gutendex, LibriVox, and OPDS feeds).
 */
interface BookSourceProvider {
    val sourceId: String
    val sourceName: String
    val supportedMediaTypes: Set<BookMediaType>

    suspend fun search(request: BookSearchRequest): BookSearchPage

    suspend fun loadDetails(book: BookItem): BookDetailsResult = BookDetailsResult(book)
}

internal suspend fun executePoliteHttpGet(
    httpClient: OkHttpClient,
    url: String,
    sourceName: String,
    extraHeaders: Map<String, String> = emptyMap(),
    callTimeoutSec: Long? = null
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", SHABEKI_USER_AGENT)
            .header("Accept", "application/json, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
        if (url.contains("/rest/", ignoreCase = true) ||
            (url.contains("u=") && url.contains("t=") && url.contains("s="))
        ) {
            builder.cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
        }
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        val client = if (callTimeoutSec != null && callTimeoutSec > 0L) {
            httpClient.newBuilder()
                .callTimeout(callTimeoutSec, TimeUnit.SECONDS)
                .build()
        } else {
            httpClient
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                return@withContext Result.failure(
                    HttpStatusException(resp.code, "$sourceName returned HTTP ${resp.code}")
                )
            }
            val body = resp.body?.string()
            if (body.isNullOrBlank()) {
                return@withContext Result.failure(
                    IOException("$sourceName returned an empty response")
                )
            }
            Result.success(body)
        }
    } catch (_: UnknownHostException) {
        Result.failure(IOException("Can't reach $sourceName. Check your internet."))
    } catch (_: SocketTimeoutException) {
        Result.failure(IOException("$sourceName took too long. Try again."))
    } catch (t: Throwable) {
        Result.failure(IOException("$sourceName failed: ${t.message ?: t.javaClass.simpleName}", t))
    }
}

internal class HttpStatusException(val code: Int, message: String) : IOException(message)

/** True when the server said "404 not found", which some catalogues use for "no results". */
internal fun Result<String>.isHttpNotFound(): Boolean =
    (exceptionOrNull() as? HttpStatusException)?.code == 404
