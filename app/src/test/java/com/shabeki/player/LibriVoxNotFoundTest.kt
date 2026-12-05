package com.shabeki.player

import com.shabeki.player.data.source.BookSearchRequest
import com.shabeki.player.data.source.LibriVoxProvider
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * LibriVox answers HTTP 404 with {"error":"Audiobooks could not be found"} when a search matches
 * nothing. That is an empty result, not a failure. These tests use a fake client, never the internet.
 */
class LibriVoxNotFoundTest {

    private val notFoundBody = """{"error":"Audiobooks could not be found"}"""

    private val oneBook = """
        {
          "books": [
            {
              "id": "52",
              "title": "Pride and Prejudice",
              "url_rss": "https://librivox.org/rss/52",
              "url_iarchive": "https://archive.org/details/pride_prejudice_librivox",
              "language": "English",
              "num_sections": "1",
              "authors": [{"first_name": "Jane", "last_name": "Austen"}],
              "sections": [
                {
                  "title": "Chapter 1",
                  "listen_url": "https://www.archive.org/download/pride/pride_01.mp3",
                  "playtime": "600"
                }
              ]
            }
          ]
        }
    """.trimIndent()

    private fun reply(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Not Found")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private fun provider(handler: (Request) -> Response): LibriVoxProvider =
        LibriVoxProvider(
            httpClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain -> handler(chain.request()) })
                .build()
        )

    @Test
    fun titleNotFoundStillShowsTheAuthorsBooks() {
        val seen = CopyOnWriteArrayList<String>()
        val page = runBlocking {
            provider { req ->
                val url = req.url.toString()
                seen += url
                if (url.contains("author=")) reply(req, 200, oneBook) else reply(req, 404, notFoundBody)
            }.search(BookSearchRequest(query = "jane austen"))
        }
        assertTrue("title search ran", seen.any { it.contains("title=jane+austen") })
        assertTrue("author search ran", seen.any { it.contains("author=austen") })
        assertEquals(1, page.items.size)
        assertEquals("lv_52", page.items.first().id)
        assertNull(page.errorMessage)
    }

    @Test
    fun noMatchAnywhereIsAnEmptyPageNotAnError() {
        val page = runBlocking {
            provider { req -> reply(req, 404, notFoundBody) }
                .search(BookSearchRequest(query = "zzzzqqqq"))
        }
        assertTrue(page.items.isEmpty())
        assertNull(page.errorMessage)
        assertFalse(page.hasMore)
        assertNull(page.nextPage)
    }

    @Test
    fun loadMorePastTheEndIsNotAnError() {
        val page = runBlocking {
            provider { req -> reply(req, 404, notFoundBody) }
                .search(BookSearchRequest(query = "pride", page = 3))
        }
        assertTrue(page.items.isEmpty())
        assertNull(page.errorMessage)
        assertFalse(page.hasMore)
    }

    @Test
    fun realServerErrorsAreStillReported() {
        val page = runBlocking {
            provider { req -> reply(req, 503, "busy") }
                .search(BookSearchRequest(query = "pride"))
        }
        assertTrue(page.items.isEmpty())
        assertTrue(page.errorMessage?.contains("503") == true)
    }

    @Test
    fun aRealErrorIsShownEvenWhenTheOtherSearchFoundNothing() {
        val page = runBlocking {
            provider { req ->
                if (req.url.toString().contains("author=")) reply(req, 503, "busy") else reply(req, 404, notFoundBody)
            }.search(BookSearchRequest(query = "jane austen"))
        }
        assertTrue(page.items.isEmpty())
        assertTrue(page.errorMessage?.contains("503") == true)
    }

    @Test
    fun missingChapterListGetsAFriendlyMessage() {
        val book = LibriVoxProvider.parseSearchJson(JSONObject(oneBook)).first().copy(
            chapters = emptyList(),
            externalUrl = "https://librivox.org/rss/52"
        )
        val result = runBlocking {
            provider { req -> reply(req, 404, "not found") }.loadDetails(book)
        }
        assertEquals(
            "LibriVox could not find the chapter list for this audiobook",
            result.errorMessage
        )
    }
}
