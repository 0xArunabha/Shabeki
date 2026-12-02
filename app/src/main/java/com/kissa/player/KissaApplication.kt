package com.kissa.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.kissa.player.audio.AcousticsEngine
import com.kissa.player.audio.KissaController
import com.kissa.player.audio.ReadAloudEngine
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.db.KissaDatabase
import com.kissa.player.data.lyrics.LyricsRepository
import com.kissa.player.data.model.NavidromeConfig
import com.kissa.player.data.model.OpdsFeedConfig
import com.kissa.player.data.source.ArchiveBooksProvider
import com.kissa.player.data.source.ArchiveOrgProvider
import com.kissa.player.data.source.BookCacheManager
import com.kissa.player.data.source.CacheCategory
import com.kissa.player.data.source.CacheEntryRecord
import com.kissa.player.data.source.CrashReporter
import com.kissa.player.data.source.DictionaryProvider
import com.kissa.player.data.source.DownloadNetworkPolicy
import com.kissa.player.data.source.GutendexProvider
import com.kissa.player.data.source.LibriVoxProvider
import com.kissa.player.data.source.LocalAudioCoverFetcher
import com.kissa.player.data.source.LocalMediaProvider
import com.kissa.player.data.source.LosslessRadioProvider
import com.kissa.player.data.source.ModernBooksProvider
import com.kissa.player.data.source.NavidromeCoverFetcher
import com.kissa.player.data.source.NavidromeProvider
import com.kissa.player.data.source.OpdsBooksProvider
import com.kissa.player.data.source.RadioBrowserProvider
import com.kissa.player.data.source.ScrobbleClient
import com.kissa.player.data.source.UnifiedCacheManager
import com.kissa.player.data.source.YouTubeMusicProvider
import com.kissa.player.data.source.YtmCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class KissaApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.httpClient)
            .components {
                add(LocalAudioCoverFetcher.Factory(this@KissaApplication))
                add(NavidromeCoverFetcher.UriFactory(container.httpClient, container.navidromeProvider))
                add(NavidromeCoverFetcher.StringFactory(container.httpClient, container.navidromeProvider))
            }
            .crossfade(true)
            .build()
    }
}

class AppContainer(private val app: Application) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        })
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheTrimMutex = Mutex()

    @Volatile
    var currentOpdsFeeds: List<OpdsFeedConfig> = OpdsBooksProvider.DEFAULT_PRESET_FEEDS
        private set

    @Volatile
    var currentNavidromeConfig: NavidromeConfig = NavidromeConfig()
        private set

    @Volatile
    var currentStreamCacheLimitMb: Int = 512
        private set

    @Volatile
    var currentWifiOnlyDownloads: Boolean = true
        private set

    private val downloadGate: () -> String? = {
        DownloadNetworkPolicy.checkContextAllowance(app, currentWifiOnlyDownloads).blockReason
    }

    val localProvider = LocalMediaProvider(app)
    val ytmProvider = YouTubeMusicProvider(httpClient)
    val archiveOrgProvider = ArchiveOrgProvider(httpClient)
    val archiveBooksProvider = ArchiveBooksProvider(httpClient)
    val modernBooksProvider = ModernBooksProvider(httpClient)
    val gutendexProvider = GutendexProvider(httpClient)
    val librivoxProvider = LibriVoxProvider(httpClient)
    val opdsProvider = OpdsBooksProvider(httpClient) { currentOpdsFeeds }
    val radioBrowserProvider = RadioBrowserProvider(httpClient)
    val navidromeProvider = NavidromeProvider(httpClient) { currentNavidromeConfig }
    val dictionaryProvider = DictionaryProvider(httpClient)
    val radioProvider = LosslessRadioProvider(httpClient)
    val scrobbleClient = ScrobbleClient(httpClient)
    val database = KissaDatabase.get(app)
    val ytmCacheManager: YtmCacheManager = YtmCacheManager(
        context = app,
        ytmProvider = ytmProvider,
        httpClient = httpClient,
        dao = database.cachedYtmAudioDao(),
        canDownloadNow = downloadGate,
        onCacheMutated = { protectedKey ->
            enforceUnifiedCacheLimit(currentStreamCacheLimitMb, protectedKey = protectedKey)
        },
        resolveRemoteStreamUrl = { track ->
            if (track.sourceType == com.kissa.player.data.model.SourceType.NAVIDROME ||
                track.mediaUri.startsWith("${NavidromeProvider.SYMBOLIC_STREAM_SCHEME}://")
            ) {
                navidromeProvider.resolveStreamUri(track)
            } else {
                track.mediaUri.takeIf { it.startsWith("http", true) }
            }
        }
    )
    val bookCacheManager: BookCacheManager = BookCacheManager(
        context = app,
        httpClient = httpClient,
        canDownloadNow = downloadGate,
        onCacheMutated = { protectedKey ->
            enforceUnifiedCacheLimit(currentStreamCacheLimitMb, protectedKey = protectedKey)
        }
    )
    val repository = KissaRepository(
        app,
        localProvider,
        ytmProvider,
        archiveOrgProvider,
        archiveBooksProvider,
        radioProvider,
        database
    )
    val lyricsRepository = LyricsRepository(httpClient)
    val acousticsEngine = AcousticsEngine(app)
    val controller = KissaController(app, acousticsEngine, radioProvider)
    val readAloudEngine = ReadAloudEngine(app, repository, controller).also { engine ->
        controller.onSleepTimerExpired = { engine.pause() }
        controller.onPlaybackResumed = { engine.pause() }
    }

    val streamCacheDir = File(app.cacheDir, "shabeki_stream_cache")

    @get:OptIn(UnstableApi::class)
    val streamCache: SimpleCache by lazy {
        val initialMb = runCatching { runBlocking { repository.streamCacheLimitMbFlow.first() } }
            .getOrDefault(512)
        currentStreamCacheLimitMb = initialMb
        streamCacheDir.mkdirs()
        SimpleCache(
            streamCacheDir,
            LeastRecentlyUsedCacheEvictor(initialMb.toLong() * 1024L * 1024L),
            StandaloneDatabaseProvider(app)
        )
    }

    init {
        appScope.launch {
            repository.migrateSensitiveCredentialsToDeviceOnlyStore()
        }
        appScope.launch {
            repository.opdsFeedsFlow.collect { feeds -> currentOpdsFeeds = feeds }
        }
        appScope.launch {
            repository.navidromeConfigFlow.collect { cfg -> currentNavidromeConfig = cfg }
        }
        appScope.launch {
            repository.replayGainModeFlow.collect { mode -> acousticsEngine.setReplayGainMode(mode) }
        }
        appScope.launch {
            repository.streamCacheLimitMbFlow.collect { limitMb ->
                currentStreamCacheLimitMb = limitMb
                ytmCacheManager.updateLimitBytes(limitMb.toLong() * 1024L * 1024L)
                enforceUnifiedCacheLimit(limitMb)
            }
        }
        appScope.launch {
            repository.wifiOnlyDownloadsFlow.collect { enabled ->
                currentWifiOnlyDownloads = enabled
            }
        }
        appScope.launch {
            kotlinx.coroutines.flow.combine(
                repository.vinylCrackleEnabledFlow,
                repository.vinylCrackleVolumeFlow
            ) { en, vol -> en to vol }.collect { (en, vol) ->
                acousticsEngine.setVinylCrackle(en, vol)
            }
        }
    }

    fun currentStreamCacheUsedBytes(): Long =
        streamCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    @OptIn(UnstableApi::class)
    suspend fun enforceUnifiedCacheLimit(
        limitMb: Int = currentStreamCacheLimitMb,
        protectedKey: String? = null
    ): Unit = withContext(Dispatchers.IO) {
        cacheTrimMutex.withLock {
            val capBytes = limitMb.coerceIn(64, 4096).toLong() * 1024L * 1024L
            val allEntries = mutableListOf<CacheEntryRecord>()

            runCatching {
                val cache = streamCache
                cache.keys.toList().forEach { key ->
                    val spans = cache.getCachedSpans(key)
                    val bytes = spans.sumOf { it.length.coerceAtLeast(0L) }
                    val lastUsed = spans.maxOfOrNull { it.lastTouchTimestamp } ?: 0L
                    if (bytes > 0L) {
                        allEntries += CacheEntryRecord(
                            key = key,
                            category = CacheCategory.STREAM,
                            sizeBytes = bytes,
                            lastUsedMs = lastUsed
                        )
                    }
                }
            }
            allEntries += ytmCacheManager.getOldestFirstCacheRecords()
            allEntries += UnifiedCacheManager.collectBookCacheRecords(bookCacheManager.cacheDirectory)

            val protectedSet = protectedKey?.let { setOf(it) } ?: emptySet()
            val plan = UnifiedCacheManager.planOldestFirstEviction(allEntries, capBytes, protectedSet)
            plan.evictEntries.forEach { target ->
                when (target.category) {
                    CacheCategory.STREAM -> runCatching { streamCache.removeResource(target.key) }
                    CacheCategory.TRACK -> ytmCacheManager.removeCachedTrack(target.key)
                    CacheCategory.BOOK -> bookCacheManager.removeOfflineBook(target.key)
                }
            }
        }
    }

    fun clearStreamCache() {
        runCatching {
            val cache = streamCache
            cache.keys.toList().forEach { key ->
                cache.removeResource(key)
            }
        }
    }

    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        clearStreamCache()
        ytmCacheManager.clearCache()
        bookCacheManager.clearAllCachedBooks()
    }
}
