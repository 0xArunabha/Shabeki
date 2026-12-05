package com.shabeki.player.data.source

import android.content.Context
import com.shabeki.player.data.db.CachedYtmAudioDao
import com.shabeki.player.data.db.CachedYtmAudioEntity
import com.shabeki.player.data.model.CacheSummary
import com.shabeki.player.data.model.CachedTrackInfo
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Local offline audio cache for streamed YouTube Music tracks with a strict 500 MB LRU cap.
 * Cached files are stored inside app-private files (`sabeki_ytm_cache/`) so tracks continue
 * playing offline cleanly in Airplane Mode.
 */
class YtmCacheManager(
    context: Context,
    private val ytmProvider: YouTubeMusicProvider,
    private val httpClient: OkHttpClient,
    private val dao: CachedYtmAudioDao,
    private val canDownloadNow: () -> String? = { null },
    private val onCacheMutated: suspend (String?) -> Unit = {},
    private val evictionLock: Mutex? = null,
    private val resolveRemoteStreamUrl: suspend (Track) -> String? = { track ->
        track.mediaUri.takeIf { it.startsWith("http", true) }
    }
) {
    sealed interface DownloadResult {
        data object Success : DownloadResult
        data object Cancelled : DownloadResult
        data class Failed(val reason: String) : DownloadResult
    }

    private val downloadClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    internal class DownloadToken(
        val job: Job?,
        @Volatile var cancelled: Boolean = false,
        @Volatile var call: Call? = null
    )

    private val cacheDir = File(context.filesDir, "sabeki_ytm_cache").apply { mkdirs() }
    private val downloadMutex = Mutex()
    private val activeTokens = HashMap<String, DownloadToken>()

    @Volatile
    private var dynamicLimitBytes: Long = CACHE_LIMIT_BYTES

    fun updateLimitBytes(maxBytes: Long) {
        dynamicLimitBytes = if (maxBytes <= 0L || maxBytes >= CacheLimitPolicy.UNLIMITED_SENTINEL_BYTES) {
            CacheLimitPolicy.UNLIMITED_SENTINEL_BYTES
        } else {
            maxBytes.coerceAtLeast(32L * 1024L * 1024L)
        }
    }

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIds: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    val cachedVideoIdsFlow: Flow<Set<String>> = dao.observeAllCached().map { rows ->
        rows.mapTo(HashSet()) { row -> row.videoId }
    }

    val cacheSummaryFlow: Flow<CacheSummary> = dao.observeAllCached().map { rows ->
        CacheSummary(
            cachedCount = rows.size,
            usedBytes = rows.sumOf { it.fileSizeBytes }.coerceAtLeast(0L),
            limitBytes = dynamicLimitBytes
        )
    }

    val cachedTracksFlow: Flow<List<CachedTrackInfo>> = dao.observeAllCached().map { rows ->
        rows.map { row ->
            val file = File(row.localFilePath)
            val actualSize = if (file.exists()) file.length() else row.fileSizeBytes
            CachedTrackInfo(
                videoId = row.videoId,
                trackId = row.trackId,
                title = row.title,
                artist = row.artist,
                fileSizeBytes = actualSize.coerceAtLeast(0L),
                codecLabel = row.codecLabel,
                lastAccessedMs = row.lastAccessedMs
            )
        }
    }

    suspend fun getCachedFile(videoId: String): File? = withContext(Dispatchers.IO) {
        val entry = dao.getByVideoId(videoId) ?: return@withContext null
        val file = File(entry.localFilePath)
        if (file.exists() && file.length() > MIN_VALID_BYTES) {
            dao.touchLastAccessed(videoId, System.currentTimeMillis())
            file
        } else {
            dao.deleteByVideoId(videoId)
            null
        }
    }

    suspend fun isCached(videoId: String): Boolean = getCachedFile(videoId) != null

    fun isDownloading(videoId: String): Boolean = _downloadingIds.value.contains(videoId)

    /**
     * Immediately aborts an in-flight download for [videoId], closes its active HTTP call,
     * removes any partial temp file, and clears its loading badge.
     */
    suspend fun cancelDownload(videoId: String): Boolean = withContext(Dispatchers.IO) {
        val token = downloadMutex.withLock {
            val removed = activeTokens.remove(videoId)
            _downloadingIds.update { it - videoId }
            removed
        }
        if (token != null) {
            token.cancelled = true
            token.call?.cancel()
            token.job?.cancel()
            File(cacheDir, "$videoId.part").delete()
            File(cacheDir, "${safeFileKey(videoId)}.part").delete()
            true
        } else {
            false
        }
    }

    suspend fun downloadTrack(track: Track): Boolean =
        downloadTrackWithResult(track) is DownloadResult.Success

    suspend fun downloadTrackWithResult(track: Track): DownloadResult = withContext(Dispatchers.IO) {
        val cacheKey = track.offlineCacheKey ?: return@withContext DownloadResult.Failed("Missing download key")
        val isYtm = !track.ytmVideoId.isNullOrBlank()
        if (getCachedFile(cacheKey) != null) return@withContext DownloadResult.Success
        canDownloadNow()?.let { blockedReason ->
            return@withContext DownloadResult.Failed(blockedReason)
        }

        val myToken = DownloadToken(coroutineContext[Job])
        val shouldStart = downloadMutex.withLock {
            if (activeTokens.containsKey(cacheKey)) {
                false
            } else {
                activeTokens[cacheKey] = myToken
                _downloadingIds.update { it + cacheKey }
                true
            }
        }
        if (!shouldStart) return@withContext DownloadResult.Failed("Already downloading")

        val safeKey = safeFileKey(cacheKey)
        val partFile = File(cacheDir, "$safeKey.part")
        try {
            if (!isYtm) {
                val url = resolveRemoteStreamUrl(track)
                    ?.takeIf { it.startsWith("http", true) }
                    ?: return@withContext DownloadResult.Failed("Unsupported offline URI")
                val ext = url.substringAfterLast('.').substringBefore('?').lowercase()
                    .takeIf { it in setOf("flac", "mp3", "m4a", "ogg", "opus", "wav", "aac") }
                    ?: "audio"
                val finalFile = File(cacheDir, "$safeKey.$ext")
                partFile.delete()
                val written = downloadSingleGet(
                    client = downloadClient,
                    token = myToken,
                    url = url,
                    userAgent = SHABEKI_USER_AGENT,
                    partFile = partFile
                )
                if (myToken.cancelled) {
                    partFile.delete()
                    return@withContext DownloadResult.Cancelled
                }
                if (written <= MIN_VALID_BYTES) {
                    partFile.delete()
                    return@withContext DownloadResult.Failed("Incomplete audio download")
                }
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val now = System.currentTimeMillis()
                dao.upsertCached(
                    CachedYtmAudioEntity(
                        videoId = cacheKey,
                        trackId = track.id,
                        title = track.title.ifBlank { cacheKey },
                        artist = track.artist.ifBlank { track.sourceType.badge },
                        localFilePath = finalFile.absolutePath,
                        fileSizeBytes = finalFile.length(),
                        codecLabel = track.codecLabel.ifBlank { ext.uppercase() },
                        cachedAtMs = now,
                        lastAccessedMs = now
                    )
                )
                evictIfOverLimit(excludeVideoId = cacheKey)
                onCacheMutated(cacheKey)
                return@withContext DownloadResult.Success
            }

            val videoId = track.ytmVideoId!!
            var forceRefresh = false
            var attempts = 0
            while (true) {
                coroutineContext.ensureActive()
                if (myToken.cancelled) return@withContext DownloadResult.Cancelled

                val resolved = ytmProvider.resolveStream(track, forceRefresh = forceRefresh)
                    ?: return@withContext DownloadResult.Failed("Audio stream unavailable or blocked")

                if (myToken.cancelled) return@withContext DownloadResult.Cancelled

                val ext = if (resolved.isWebmContainer) "webm" else "m4a"
                val finalFile = File(cacheDir, "${safeFileKey(videoId)}.$ext")

                try {
                    partFile.delete()
                    val written = downloadUrlChunked(
                        client = downloadClient,
                        token = myToken,
                        url = resolved.url,
                        userAgent = resolved.userAgent,
                        partFile = partFile
                    )
                    if (myToken.cancelled) {
                        partFile.delete()
                        return@withContext DownloadResult.Cancelled
                    }
                    if (written <= MIN_VALID_BYTES) {
                        partFile.delete()
                        return@withContext DownloadResult.Failed("Incomplete audio response")
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    val now = System.currentTimeMillis()
                    dao.upsertCached(
                        CachedYtmAudioEntity(
                            videoId = videoId,
                            trackId = track.id,
                            title = track.title.ifBlank { videoId },
                            artist = track.artist.ifBlank { "YouTube Music" },
                            localFilePath = finalFile.absolutePath,
                            fileSizeBytes = finalFile.length(),
                            codecLabel = resolved.codecLabel,
                            cachedAtMs = now,
                            lastAccessedMs = now
                        )
                    )
                    evictIfOverLimit(excludeVideoId = videoId)
                    onCacheMutated(videoId)
                    return@withContext DownloadResult.Success
                } catch (httpErr: HttpExpiredStreamException) {
                    partFile.delete()
                    if (attempts++ == 0 && !myToken.cancelled) {
                        forceRefresh = true
                        ytmProvider.invalidateCachedStream(videoId)
                        continue
                    }
                    return@withContext DownloadResult.Failed("HTTP ${httpErr.code} from audio CDN")
                }
            }
            @Suppress("UNREACHABLE_CODE")
            DownloadResult.Failed("Unexpected download state")
        } catch (_: CancellationException) {
            DownloadResult.Cancelled
        } catch (err: Throwable) {
            if (myToken.cancelled) {
                DownloadResult.Cancelled
            } else {
                val msg = err.message?.take(60)?.takeIf { it.isNotBlank() } ?: "Network error"
                DownloadResult.Failed(msg)
            }
        } finally {
            withContext(NonCancellable) {
                myToken.call = null
                val stillOwnsOrIdle = downloadMutex.withLock {
                    val current = activeTokens[cacheKey]
                    if (current === myToken) {
                        activeTokens.remove(cacheKey)
                        _downloadingIds.update { it - cacheKey }
                        true
                    } else {
                        current == null
                    }
                }
                if (stillOwnsOrIdle) {
                    partFile.delete()
                }
            }
        }
    }

    suspend fun removeCachedTrack(videoId: String) = withContext(Dispatchers.IO) {
        dao.getByVideoId(videoId)?.let { File(it.localFilePath).delete() }
        val safeKey = safeFileKey(videoId)
        File(cacheDir, "$videoId.m4a").delete()
        File(cacheDir, "$videoId.webm").delete()
        File(cacheDir, "$videoId.part").delete()
        listOf("flac", "mp3", "m4a", "ogg", "opus", "wav", "aac", "audio", "part").forEach { ext ->
            File(cacheDir, "$safeKey.$ext").delete()
        }
        dao.deleteByVideoId(videoId)
    }

    internal fun safeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        cacheDir.listFiles()?.forEach { it.delete() }
        dao.clearAll()
    }

    suspend fun getOldestFirstCacheRecords(): List<CacheEntryRecord> = withContext(Dispatchers.IO) {
        dao.getAllOldestFirstOnce().mapNotNull { entry ->
            val f = File(entry.localFilePath)
            val bytes = if (f.exists()) f.length() else entry.fileSizeBytes
            if (bytes <= 0L) null
            else CacheEntryRecord(
                key = entry.videoId,
                category = CacheCategory.TRACK,
                sizeBytes = bytes,
                lastUsedMs = entry.lastAccessedMs
            )
        }
    }

    private suspend fun evictIfOverLimit(excludeVideoId: String) {
        val lock = evictionLock
        if (lock != null && !lock.holdsLock(Unit)) {
            lock.withLock { evictIfOverLimitLocked(excludeVideoId) }
        } else {
            evictIfOverLimitLocked(excludeVideoId)
        }
    }

    private suspend fun evictIfOverLimitLocked(excludeVideoId: String) {
        if (dynamicLimitBytes >= CacheLimitPolicy.UNLIMITED_SENTINEL_BYTES) return
        val entries = dao.getAllOldestFirstOnce().toMutableList()
        var total = entries.sumOf { it.fileSizeBytes }
        for (entry in entries) {
            if (total <= dynamicLimitBytes) break
            if (entry.videoId == excludeVideoId) continue
            val f = File(entry.localFilePath)
            val freed = if (f.exists()) f.length() else entry.fileSizeBytes
            f.delete()
            dao.deleteByVideoId(entry.videoId)
            total -= freed
        }
    }

    private class HttpExpiredStreamException(val code: Int) : IOException("HTTP $code")

    companion object {
        const val CACHE_LIMIT_BYTES = CacheLimitPolicy.DEFAULT_LIMIT_MB.toLong() * 1024L * 1024L
        private const val MIN_VALID_BYTES = 16_384L
        private const val CHUNK_SIZE_BYTES = 512L * 1024L
        private val CLEN_PARAM_REGEX = Regex("""[?&]clen=(\d+)""")
        private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

        fun extractClenFromUrl(url: String): Long? =
            CLEN_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }

        fun parseContentRangeTotal(header: String?): Long? {
            val raw = header ?: return null
            return CONTENT_RANGE_TOTAL_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
        }

        private inline fun <T> executeCancellable(
            client: OkHttpClient,
            token: DownloadToken,
            req: Request,
            throwOnHttpError: Boolean = true,
            block: (okhttp3.Response) -> T
        ): T {
            if (token.cancelled) throw CancellationException("Download cancelled")
            val call = client.newCall(req)
            token.call = call
            if (token.cancelled) {
                call.cancel()
                throw CancellationException("Download cancelled")
            }
            return try {
                call.execute().use { resp ->
                    if (resp.code == 403 || resp.code == 410) {
                        throw HttpExpiredStreamException(resp.code)
                    }
                    if (throwOnHttpError && !resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}")
                    }
                    block(resp)
                }
            } catch (io: IOException) {
                if (token.cancelled) throw CancellationException("Download cancelled", io)
                throw io
            } finally {
                if (token.call === call) token.call = null
            }
        }

        internal suspend fun downloadUrlChunked(
            client: OkHttpClient,
            token: DownloadToken,
            url: String,
            userAgent: String,
            partFile: File,
            chunkSizeBytes: Long = CHUNK_SIZE_BYTES
        ): Long {
            val totalBytes = resolveTotalBytes(client, token, url, userAgent)
            if (totalBytes <= 0L) {
                return downloadSingleGet(client, token, url, userAgent, partFile)
            }

            var offset = 0L
            while (offset < totalBytes) {
                coroutineContext.ensureActive()
                if (token.cancelled) return 0L

                val end = minOf(offset + chunkSizeBytes - 1L, totalBytes - 1L)
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Range", "bytes=$offset-$end")
                    .build()
                val (wrote, isFullBody) = executeCancellable(client, token, req) { resp ->
                    val body = resp.body ?: throw IOException("Empty response body")
                    val full = resp.code == 200 && offset == 0L
                    val written = writeStreamToFile(body.byteStream(), partFile, append = !full && offset > 0L) {
                        !token.cancelled
                    }
                    written to full
                }
                if (isFullBody) {
                    if (token.cancelled) throw CancellationException("Download cancelled")
                    return wrote
                }
                if (token.cancelled) throw CancellationException("Download cancelled")
                if (wrote <= 0L) throw IOException("Empty chunk at $offset")
                offset += wrote
            }

            return if (partFile.length() >= totalBytes) partFile.length() else 0L
        }

        private fun resolveTotalBytes(
            client: OkHttpClient,
            token: DownloadToken,
            url: String,
            userAgent: String
        ): Long {
            extractClenFromUrl(url)?.let { return it }
            val probeReq = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-0")
                .build()
            return executeCancellable(client, token, probeReq, throwOnHttpError = false) { resp ->
                parseContentRangeTotal(resp.header("Content-Range"))
                    ?: resp.header("Content-Length")?.toLongOrNull()?.takeIf { resp.code == 200 && it > 1L }
                    ?: -1L
            }
        }

        private suspend fun downloadSingleGet(
            client: OkHttpClient,
            token: DownloadToken,
            url: String,
            userAgent: String,
            partFile: File
        ): Long {
            coroutineContext.ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build()
            return executeCancellable(client, token, req) { resp ->
                val body = resp.body ?: throw IOException("Empty response body")
                val expected = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val written = writeStreamToFile(body.byteStream(), partFile, append = false) {
                    !token.cancelled
                }
                if (expected > 0L && written < expected) 0L else written
            }
        }

        private suspend fun writeStreamToFile(
            input: java.io.InputStream,
            target: File,
            append: Boolean,
            shouldContinue: () -> Boolean
        ): Long {
            var total = 0L
            input.use { stream ->
                FileOutputStream(target, append).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        if (!shouldContinue()) throw CancellationException("Download cancelled")
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    output.flush()
                }
            }
            return total
        }
    }
}
