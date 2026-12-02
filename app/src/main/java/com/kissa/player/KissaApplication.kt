package com.kissa.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.kissa.player.audio.AcousticsEngine
import com.kissa.player.audio.KissaController
import com.kissa.player.audio.ReadAloudEngine
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.db.KissaDatabase
import com.kissa.player.data.lyrics.LyricsRepository
import com.kissa.player.data.source.ArchiveBooksProvider
import com.kissa.player.data.source.ArchiveOrgProvider
import com.kissa.player.data.source.BookCacheManager
import com.kissa.player.data.source.DictionaryProvider
import com.kissa.player.data.source.LocalAudioCoverFetcher
import com.kissa.player.data.source.LocalMediaProvider
import com.kissa.player.data.source.LosslessRadioProvider
import com.kissa.player.data.source.ModernBooksProvider
import com.kissa.player.data.source.YouTubeMusicProvider
import com.kissa.player.data.source.YtmCacheManager
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KissaApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.httpClient)
            .components {
                add(LocalAudioCoverFetcher.Factory(this@KissaApplication))
            }
            .crossfade(true)
            .build()
    }
}

class AppContainer(app: Application) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        })
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val localProvider = LocalMediaProvider(app)
    val ytmProvider = YouTubeMusicProvider(httpClient)
    val archiveOrgProvider = ArchiveOrgProvider(httpClient)
    val archiveBooksProvider = ArchiveBooksProvider(httpClient)
    val modernBooksProvider = ModernBooksProvider(httpClient)
    val dictionaryProvider = DictionaryProvider(httpClient)
    val radioProvider = LosslessRadioProvider(httpClient)
    val database = KissaDatabase.get(app)
    val ytmCacheManager = YtmCacheManager(app, ytmProvider, httpClient, database.cachedYtmAudioDao())
    val bookCacheManager = BookCacheManager(app, httpClient)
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
}
