package com.shabeki.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.shabeki.player.audio.AcousticsEngine
import com.shabeki.player.audio.ShabekiController
import com.shabeki.player.audio.ReadAloudEngine
import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.db.ShabekiDatabase
import com.shabeki.player.data.lyrics.AudioPcmDecoder
import com.shabeki.player.data.lyrics.LyricsAutoSyncEngine
import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.source.AppUpdateManager
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.BookCacheManager
import com.shabeki.player.data.source.CacheCategory
import com.shabeki.player.data.source.CacheEntryRecord
import com.shabeki.player.data.source.CrashReporter
import com.shabeki.player.data.source.DictionaryProvider
import com.shabeki.player.data.source.DownloadNetworkPolicy
import com.shabeki.player.data.source.GutendexProvider
import com.shabeki.player.data.source.HotChartsProvider
import com.shabeki.player.data.source.LibriVoxProvider
import com.shabeki.player.data.source.LocalAudioCoverFetcher
import com.shabeki.player.data.source.LocalMediaProvider
import com.shabeki.player.data.source.LosslessRadioProvider
import com.shabeki.player.data.source.ModernBooksProvider
import com.shabeki.player.data.source.NavidromeCoverFetcher
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.PlaylistMigrationEngine
import com.shabeki.player.data.source.RadioBrowserProvider
import com.shabeki.player.data.source.ScrobbleClient
import com.shabeki.player.data.source.UnifiedCacheManager
import com.shabeki.player.data.source.YouTubeMusicProvider
import com.shabeki.player.data.source.YtmCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class ShabekiApplication : Application(), ImageLoaderFactory {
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
                add(LocalAudioCoverFetcher.Factory(this@ShabekiApplication))
                add(NavidromeCoverFetcher.UriFactory(container.httpClient, container.navidromeProvider))
                add(NavidromeCoverFetcher.StringFactory(container.httpClient, container.navidromeProvider))
            }
            .crossfade(true)
            .build()
    }
}

@OptIn(UnstableApi::class)
class AppContainer(private val app: Application) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        })
        .cache(okhttp3.Cache(File(app.cacheDir, "shabeki_http_cache"), 16L * 1024L * 1024L))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheTrimMutex = Mutex()
    private val _floatingLyricsSuppressed = MutableStateFlow(false)
    val floatingLyricsSuppressed: StateFlow<Boolean> = _floatingLyricsSuppressed.asStateFlow()

    fun setFloatingLyricsSuppressed(suppressed: Boolean) {
        _floatingLyricsSuppressed.value = suppressed
    }

    @Volatile
    var currentOpdsFeeds: List<OpdsFeedConfig> = OpdsBooksProvider.DEFAULT_PRESET_FEEDS
        private set

    @Volatile
    var currentNavidromeConfig: NavidromeConfig = NavidromeConfig()
        private set

    @Volatile
    var currentStreamCacheLimitMb: Int = com.shabeki.player.data.source.CacheLimitPolicy.DEFAULT_LIMIT_MB
        private set

    @Volatile
    var currentWifiOnlyDownloads: Boolean = true
        private set

    private val downloadGate: () -> String? = {
        DownloadNetworkPolicy.checkContextAllowance(app, currentWifiOnlyDownloads).blockReason
    }

    val localProvider = LocalMediaProvider(app)
    val ytmProvider = YouTubeMusicProvider(httpClient)
    val playlistMigrationEngine = PlaylistMigrationEngine(httpClient, ytmProvider)
    val archiveOrgProvider = ArchiveOrgProvider(httpClient)
    val archiveBooksProvider = ArchiveBooksProvider(httpClient)
    val modernBooksProvider = ModernBooksProvider(httpClient)
    val gutendexProvider = GutendexProvider(httpClient)
    val librivoxProvider = LibriVoxProvider(httpClient)
    val opdsProvider = OpdsBooksProvider(httpClient) { currentOpdsFeeds }
    val radioBrowserProvider = RadioBrowserProvider(httpClient)
    val navidromeProvider = NavidromeProvider(httpClient) { currentNavidromeConfig }
    val hotChartsProvider = HotChartsProvider(
        context = app,
        httpClient = httpClient,
        ytmProvider = ytmProvider,
        radioBrowserProvider = radioBrowserProvider,
        archiveOrgProvider = archiveOrgProvider,
        archiveBooksProvider = archiveBooksProvider,
        modernBooksProvider = modernBooksProvider,
        gutendexProvider = gutendexProvider
    )
    val dictionaryProvider = DictionaryProvider(httpClient)
    val radioProvider = LosslessRadioProvider(httpClient)
    val scrobbleClient = ScrobbleClient(httpClient)
    val appUpdateManager = AppUpdateManager(app, httpClient)
    val database = ShabekiDatabase.get(app)
    val ytmCacheManager: YtmCacheManager = YtmCacheManager(
        context = app,
        ytmProvider = ytmProvider,
        httpClient = httpClient,
        dao = database.cachedYtmAudioDao(),
        canDownloadNow = downloadGate,
        onCacheMutated = { protectedKey ->
            enforceUnifiedCacheLimit(currentStreamCacheLimitMb, protectedKey = protectedKey)
        },
        evictionLock = cacheTrimMutex,
        resolveRemoteStreamUrl = { track ->
            if (track.sourceType == com.shabeki.player.data.model.SourceType.NAVIDROME ||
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
    val repository = ShabekiRepository(
        app,
        localProvider,
        ytmProvider,
        archiveOrgProvider,
        archiveBooksProvider,
        radioProvider,
        database
    )
    val lyricsRepository = LyricsRepository(
        httpClient = httpClient,
        ytmProvider = ytmProvider,
        trackLyricsDao = database.trackLyricsDao(),
        cachedYtmAudioDao = database.cachedYtmAudioDao()
    )
    val audioPcmDecoder = AudioPcmDecoder(
        context = app,
        cachedYtmAudioDao = database.cachedYtmAudioDao(),
        ytmProvider = ytmProvider,
        navidromeProvider = navidromeProvider
    )
    val lyricsAutoSyncEngine = LyricsAutoSyncEngine(
        decoder = audioPcmDecoder,
        lyricsRepository = lyricsRepository
    )
    val acousticsEngine = AcousticsEngine(app)
    val controller = ShabekiController(app, acousticsEngine, radioProvider)
    val readAloudEngine = ReadAloudEngine(app, repository, controller).also { engine ->
        controller.onSleepTimerExpired = { engine.pause() }
        controller.onPlaybackResumed = { engine.pause() }
    }

    val streamCacheDir = File(app.cacheDir, "shabeki_stream_cache")

    val streamCache: SimpleCache by lazy {
        streamCacheDir.mkdirs()
        SimpleCache(
            streamCacheDir,
            // Unified eviction is managed dynamically by enforceUnifiedCacheLimit so raising
            // the cap (or choosing Unlimited) applies immediately without an app restart.
            LeastRecentlyUsedCacheEvictor(com.shabeki.player.data.source.CacheLimitPolicy.UNLIMITED_SENTINEL_BYTES),
            StandaloneDatabaseProvider(app)
        )
    }

    init {
        acousticsEngine.onGearProfileAutoApplied = { _ ->
            appScope.launch {
                repository.saveAcousticsSnapshot(acousticsEngine.state.value.toSnapshot())
            }
        }
        appScope.launch {
            val initialAcoustics = runCatching { repository.acousticsSnapshotFlow.first() }.getOrNull()
            if (initialAcoustics != null) {
                acousticsEngine.applyBackupSnapshot(initialAcoustics)
            } else {
                acousticsEngine.refreshOutputDevice()
            }
        }
        appScope.launch {
            repository.audioGearProfilesFlow.collect { profiles ->
                acousticsEngine.setAvailableGearProfiles(profiles)
            }
        }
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
            repository.replayGainModeFlow.distinctUntilChanged().collect { mode ->
                if (acousticsEngine.state.value.replayGainMode != mode) {
                    acousticsEngine.setReplayGainMode(mode)
                }
            }
        }
        appScope.launch {
            repository.streamCacheLimitMbFlow.collect { limitMb ->
                val normalized = com.shabeki.player.data.source.CacheLimitPolicy.normalizeLimitMb(limitMb)
                currentStreamCacheLimitMb = normalized
                ytmCacheManager.updateLimitBytes(com.shabeki.player.data.source.CacheLimitPolicy.toLimitBytes(normalized))
                enforceUnifiedCacheLimit(normalized)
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
            ) { en, vol -> en to vol }.distinctUntilChanged().collect { (en, vol) ->
                val cur = acousticsEngine.state.value
                if (cur.vinylCrackleEnabled != en || kotlin.math.abs(cur.vinylCrackleVolume - vol) > 0.001f) {
                    acousticsEngine.setVinylCrackle(en, vol)
                }
            }
        }
    }

    suspend fun currentStreamCacheUsedBytes(): Long = withContext(Dispatchers.IO) {
        streamCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun enforceUnifiedCacheLimit(
        limitMb: Int = currentStreamCacheLimitMb,
        protectedKey: String? = null
    ): Unit = withContext(Dispatchers.IO) {
        cacheTrimMutex.withLock {
            if (com.shabeki.player.data.source.CacheLimitPolicy.isUnlimited(limitMb)) return@withLock
            val capBytes = com.shabeki.player.data.source.CacheLimitPolicy.toLimitBytes(limitMb)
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

            val protectedSet = protectedKey?.let {
                setOf(it, com.shabeki.player.data.source.BookCacheManager.safeFileKey(it))
            } ?: emptySet()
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

    suspend fun clearStreamCache() = withContext(Dispatchers.IO) {
        runCatching {
            val cache = streamCache
            cache.keys.toList().forEach { key ->
                cache.removeResource(key)
            }
        }
        Unit
    }

    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        clearStreamCache()
        ytmCacheManager.clearCache()
        bookCacheManager.clearAllCachedBooks()
        hotChartsProvider.clearCache()
    }
}
