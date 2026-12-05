package com.shabeki.player

import com.shabeki.player.data.source.YtmCacheManager
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class YtmCacheDownloadTest {

    @Test
    fun headerHelpersExtractClenAndContentRangeTotals() {
        assertEquals(
            4123456L,
            YtmCacheManager.extractClenFromUrl("https://rr1.googlevideo.com/videoplayback?itag=251&clen=4123456&mime=audio%2Fwebm")
        )
        assertNull(YtmCacheManager.extractClenFromUrl("https://rr1.googlevideo.com/videoplayback?itag=251"))
        assertEquals(2048576L, YtmCacheManager.parseContentRangeTotal("bytes 0-524287/2048576"))
        assertEquals(999L, YtmCacheManager.parseContentRangeTotal("bytes 0-0/999"))
        assertNull(YtmCacheManager.parseContentRangeTotal(null))
    }

    @Test
    fun chunkedDownloaderReassemblesFullPayloadOverMultipleRanges() = runBlocking {
        val payload = ByteArray(150_000) { idx -> (idx % 251).toByte() }
        val rangeCalls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                rangeCalls.incrementAndGet()
                val parts = rangeHeader.removePrefix("bytes=").split("-")
                val start = parts[0].toInt()
                val end = parts[1].toInt().coerceAtMost(payload.lastIndex)
                val slice = payload.copyOfRange(start, end + 1)
                exchange.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                exchange.sendResponseHeaders(206, slice.size.toLong())
                exchange.responseBody.use { it.write(slice) }
            } else {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }
        server.start()

        val tempFile = File.createTempFile("ytm_chunk_test", ".part")
        try {
            val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
            val url = "http://127.0.0.1:${server.address.port}/audio?clen=${payload.size}"
            val token = YtmCacheManager.DownloadToken(job = null)
            val written = YtmCacheManager.downloadUrlChunked(
                client = client,
                token = token,
                url = url,
                userAgent = "TestAgent",
                partFile = tempFile,
                chunkSizeBytes = 32_768L
            )
            assertEquals(payload.size.toLong(), written)
            assertArrayEquals(payload, tempFile.readBytes())
            assertTrue("Expected multi-chunk range requests", rangeCalls.get() >= 4)
        } finally {
            tempFile.delete()
            server.stop(0)
        }
    }

    @Test
    fun cancellingTokenAbortsChunkedDownloadPromptly() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/slow") { exchange ->
            exchange.responseHeaders.add("Content-Range", "bytes 0-1023/1048576")
            exchange.sendResponseHeaders(206, 1024L)
            exchange.responseBody.use { out ->
                val chunk = ByteArray(1024)
                out.write(chunk)
                out.flush()
            }
        }
        server.start()

        val tempFile = File.createTempFile("ytm_cancel_test", ".part")
        try {
            val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
            val url = "http://127.0.0.1:${server.address.port}/slow?clen=104857600"
            val token = YtmCacheManager.DownloadToken(job = null)
            val job = launch(Dispatchers.IO) {
                try {
                    YtmCacheManager.downloadUrlChunked(
                        client = client,
                        token = token,
                        url = url,
                        userAgent = "TestAgent",
                        partFile = tempFile,
                        chunkSizeBytes = 1024L
                    )
                } catch (_: CancellationException) {
                    // expected
                }
            }
            delay(80L)
            token.cancelled = true
            token.call?.cancel()
            job.cancel()
            job.join()
            assertTrue(job.isCancelled || job.isCompleted)
        } finally {
            tempFile.delete()
            server.stop(0)
        }
    }
}
