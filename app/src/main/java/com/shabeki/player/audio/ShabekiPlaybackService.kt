package com.shabeki.player.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.shabeki.player.ShabekiApplication
import com.shabeki.player.MainActivity
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.FlacHeaderProber
import com.shabeki.player.data.source.FlacStreamSpec
import com.shabeki.player.data.source.LosslessRadioProvider
import com.shabeki.player.data.source.SHABEKI_USER_AGENT
import com.shabeki.player.widget.ShabekiWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

class ShabekiPlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ytmTrackMeta = ConcurrentHashMap<String, Pair<String, String>>()
    private val ytmSearchResolved = ConcurrentHashMap<String, Track>()
    private val offlineKeyByMediaUri = ConcurrentHashMap<String, String>()
    private var mediaSession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private var latestFavoriteIds: Set<String> = emptySet()
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var flacProbeJob: Job? = null
    private lateinit var liveLyricsNotificationManager: LiveLyricsNotificationManager
    private lateinit var floatingLyricsOverlayManager: FloatingLyricsOverlayManager
    private var liveLyricsPillEnabled = false
    private var floatingLyricsEnabled = false
    private var floatingSuppressedByStage = false
    private var activeSurfaceTrack: Track? = null
    private var activeSurfaceLyrics: LyricsResult? = null
    private var lastRetriedYtmMediaId: String? = null
    private var surfaceLyricsLoadJob: Job? = null
    private var surfaceTickerJob: Job? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        val appContainer = (application as ShabekiApplication).container
        liveLyricsNotificationManager = LiveLyricsNotificationManager(this)
        floatingLyricsOverlayManager = FloatingLyricsOverlayManager(this) {
            serviceScope.launch { appContainer.repository.setFloatingLyricsEnabled(false) }
        }

        val httpFactory = OkHttpDataSource.Factory(appContainer.httpClient)
            .setUserAgent(SHABEKI_USER_AGENT)

        val directFactory = DefaultDataSource.Factory(this, httpFactory)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(appContainer.streamCache)
            .setUpstreamDataSourceFactory(directFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val routingFactory = DataSource.Factory {
            RoutingStreamDataSource(
                direct = directFactory.createDataSource(),
                cached = cacheDataSourceFactory.createDataSource()
            )
        }

        val resolvingFactory = ResolvingDataSource.Factory(routingFactory) { dataSpec ->
            val uri = dataSpec.uri
            when (uri.scheme) {
                "ytm" -> {
                    val videoId = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                    val cachedFile = runBlocking { appContainer.ytmCacheManager.getCachedFile(videoId) }
                    if (cachedFile != null) {
                        return@Factory dataSpec.buildUpon()
                            .setUri(Uri.fromFile(cachedFile))
                            .build()
                    }
                    val meta = ytmTrackMeta[videoId]
                    val stub = Track(
                        id = "ytm_$videoId",
                        title = meta?.first?.ifBlank { "YouTube Music" } ?: "YouTube Music",
                        artist = meta?.second ?: "",
                        album = "",
                        catalogNumber = "",
                        sideCode = "",
                        durationMs = 0L,
                        sourceType = SourceType.YTM,
                        mediaUri = uri.toString(),
                        ytmVideoId = videoId
                    )
                    val resolved = runBlocking { appContainer.ytmProvider.resolveStream(stub) }
                    if (resolved != null) {
                        dataSpec.buildUpon()
                            .setUri(Uri.parse(resolved.url))
                            .setHttpRequestHeaders(mapOf("User-Agent" to resolved.userAgent))
                            .build()
                    } else {
                        throw IOException("YouTube Music stream blocked or unavailable ($videoId)")
                    }
                }
                "ytmsearch" -> {
                    val matched = runBlocking { resolveYtmSearchTrack(appContainer, uri) }
                        ?: throw IOException("Couldn't match chart track on YouTube Music")
                    val vid = matched.ytmVideoId
                        ?: throw IOException("Missing YouTube Music video id for '${matched.title}'")
                    ytmTrackMeta[vid] = matched.title to matched.artist
                    val cachedFile = runBlocking { appContainer.ytmCacheManager.getCachedFile(vid) }
                    if (cachedFile != null) {
                        return@Factory dataSpec.buildUpon()
                            .setUri(Uri.fromFile(cachedFile))
                            .build()
                    }
                    val resolved = runBlocking { appContainer.ytmProvider.resolveStream(matched) }
                    if (resolved != null) {
                        dataSpec.buildUpon()
                            .setUri(Uri.parse(resolved.url))
                            .setHttpRequestHeaders(mapOf("User-Agent" to resolved.userAgent))
                            .build()
                    } else {
                        throw IOException("YouTube Music stream unavailable for '${matched.title}'")
                    }
                }
                "rpradio" -> {
                    val channelId = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                    val block = runBlocking { appContainer.radioProvider.resolveRadioBlock(channelId) }
                    if (block != null) {
                        dataSpec.buildUpon()
                            .setUri(Uri.parse(block.streamUrl))
                            .build()
                    } else {
                        throw IOException("Lossless radio block unavailable (chan $channelId)")
                    }
                }
                "nd" -> {
                    val songId = com.shabeki.player.data.source.NavidromeProvider.parseSongIdFromSymbolicUri(uri.toString())
                        ?: throw IOException("Invalid Navidrome stream URI")
                    val offlineKey = offlineKeyByMediaUri[uri.toString()] ?: "nd_$songId"
                    val cachedFile = runBlocking { appContainer.ytmCacheManager.getCachedFile(offlineKey) }
                    if (cachedFile != null) {
                        return@Factory dataSpec.buildUpon()
                            .setUri(Uri.fromFile(cachedFile))
                            .build()
                    }
                    val stub = Track(
                        id = "nd_$songId",
                        title = "Navidrome",
                        artist = "",
                        album = "",
                        catalogNumber = "",
                        sideCode = "",
                        durationMs = 0L,
                        sourceType = SourceType.NAVIDROME,
                        mediaUri = uri.toString()
                    )
                    val resolvedUrl = runBlocking { appContainer.navidromeProvider.resolveStreamUri(stub) }
                    if (resolvedUrl != null) {
                        dataSpec.buildUpon()
                            .setUri(Uri.parse(resolvedUrl))
                            .setKey(offlineKey)
                            .build()
                    } else {
                        throw IOException("Navidrome stream unavailable ($songId)")
                    }
                }
                else -> {
                    val offlineKey = offlineKeyByMediaUri[uri.toString()]
                    if (offlineKey != null) {
                        val cachedFile = runBlocking { appContainer.ytmCacheManager.getCachedFile(offlineKey) }
                        if (cachedFile != null) {
                            return@Factory dataSpec.buildUpon()
                                .setUri(Uri.fromFile(cachedFile))
                                .build()
                        }
                    }
                    val legacySongId = com.shabeki.player.data.source.NavidromeProvider.extractLegacyQueryId(
                        uri.toString(),
                        "/rest/stream.view"
                    )
                    if (legacySongId != null) {
                        val stub = Track(
                            id = "nd_$legacySongId",
                            title = "Navidrome",
                            artist = "",
                            album = "",
                            catalogNumber = "",
                            sideCode = "",
                            durationMs = 0L,
                            sourceType = SourceType.NAVIDROME,
                            mediaUri = com.shabeki.player.data.source.NavidromeProvider.buildSymbolicStreamUri(legacySongId)
                        )
                        val resigned = runBlocking { appContainer.navidromeProvider.resolveStreamUri(stub) }
                        if (resigned != null) {
                            return@Factory dataSpec.buildUpon()
                                .setUri(Uri.parse(resigned))
                                .setKey("nd_$legacySongId")
                                .build()
                        }
                    }
                    dataSpec
                }
            }
        }

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return ShabekiDspAudioSink(
                    context = context,
                    acousticsEngine = appContainer.acousticsEngine,
                    enableFloatOutput = enableFloatOutput,
                    enableAudioTrackPlaybackParams = enableAudioTrackPlaybackParams
                )
            }
        }
            .setEnableAudioFloatOutput(true)
            .setEnableAudioTrackPlaybackParams(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
            .setBackBuffer(15_000, true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                pauseAtEndOfMediaItems = false
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
            }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                appContainer.acousticsEngine.attachAudioSession(audioSessionId)
            }

            override fun onTracksChanged(tracks: Tracks) {
                reportActiveAudioFormat(tracks, appContainer.acousticsEngine, appContainer.httpClient)
            }

            override fun onMetadata(metadata: Metadata) {
                val parsed = ReplayGainTagParser.parseFromMedia3Metadata(metadata)
                if (parsed != null) {
                    appContainer.acousticsEngine.updateActiveTrackReplayGain(parsed)
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                indexYtmMetadata()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                logWhatPlays(appContainer)
                flacProbeJob?.cancel()
                val sourceTypeName = mediaItem?.mediaMetadata?.extras?.getString("source_type")
                val isAudiobook = sourceTypeName == SourceType.AUDIOBOOK.name ||
                    mediaItem?.mediaId?.startsWith("ab_") == true
                appContainer.acousticsEngine.setAudiobookPlaybackActive(isAudiobook)

                val mediaUri = mediaItem?.localConfiguration?.uri?.toString().orEmpty()
                val cachedFlacSpec = if (mediaUri.isNotBlank()) FlacHeaderProber.getCached(mediaUri) else null
                if (cachedFlacSpec != null) {
                    applyResolvedFlacSpec(
                        trackId = mediaItem?.mediaId,
                        mediaUri = mediaUri,
                        spec = cachedFlacSpec,
                        acousticsEngine = appContainer.acousticsEngine
                    )
                } else {
                    appContainer.acousticsEngine.beginTrackTelemetry(mediaItem?.mediaId)
                }

                indexYtmMetadata()
                resolveReplayGainForMediaItem(mediaItem, appContainer)
                preloadNextTrackIfNeeded(appContainer)
                updateCustomLayout()
                val title = mediaItem?.mediaMetadata?.title?.toString()
                if (!title.isNullOrBlank()) {
                    val stub = Track(
                        id = mediaItem.mediaId,
                        title = title,
                        artist = mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                        album = mediaItem.mediaMetadata.albumTitle?.toString().orEmpty(),
                        catalogNumber = "",
                        sideCode = "",
                        durationMs = 0L,
                        sourceType = SourceType.LOCAL,
                        mediaUri = mediaItem.localConfiguration?.uri?.toString().orEmpty(),
                        artworkUri = mediaItem.mediaMetadata.artworkUri?.toString()
                    )
                    ShabekiWidgetProvider.updateTrackState(this@ShabekiPlaybackService, stub, player.isPlaying)
                }
                refreshSurfaceLyricsForCurrentItem(appContainer)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                logWhatPlays(appContainer)
                val item = player.currentMediaItem
                val title = item?.mediaMetadata?.title?.toString()
                if (!title.isNullOrBlank()) {
                    val stub = Track(
                        id = item.mediaId,
                        title = title,
                        artist = item.mediaMetadata.artist?.toString().orEmpty(),
                        album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                        catalogNumber = "",
                        sideCode = "",
                        durationMs = 0L,
                        sourceType = SourceType.LOCAL,
                        mediaUri = item.localConfiguration?.uri?.toString().orEmpty(),
                        artworkUri = item.mediaMetadata.artworkUri?.toString()
                    )
                    ShabekiWidgetProvider.updateTrackState(this@ShabekiPlaybackService, stub, isPlaying)
                }
                syncSurfaceTicker(appContainer)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                updateCustomLayout()
            }

            override fun onPlayerError(error: PlaybackException) {
                val item = player.currentMediaItem ?: return
                val uri = item.localConfiguration?.uri
                if (uri?.scheme == "ytm") {
                    val vid = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                    if (vid.isNotBlank()) {
                        appContainer.ytmProvider.invalidateCachedStream(vid)
                        if (lastRetriedYtmMediaId != item.mediaId) {
                            lastRetriedYtmMediaId = item.mediaId
                            val resumePos = player.currentPosition.coerceAtLeast(0L)
                            serviceScope.launch {
                                appContainer.ytmProvider.invalidateCachedStream(vid)
                                player.seekTo(player.currentMediaItemIndex, resumePos)
                                player.prepare()
                                player.playWhenReady = true
                            }
                        }
                    }
                }
            }
        })

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            appContainer.acousticsEngine.attachAudioSession(player.audioSessionId)
        }

        serviceScope.launch {
            appContainer.repository.liveLyricsPillEnabledFlow.collect { enabled ->
                liveLyricsPillEnabled = enabled
                if (enabled) refreshSurfaceLyricsForCurrentItem(appContainer)
                else syncSurfaceTicker(appContainer)
            }
        }
        serviceScope.launch {
            appContainer.repository.floatingLyricsEnabledFlow.collect { enabled ->
                floatingLyricsEnabled = enabled
                if (enabled) refreshSurfaceLyricsForCurrentItem(appContainer)
                else syncSurfaceTicker(appContainer)
            }
        }
        serviceScope.launch {
            appContainer.floatingLyricsSuppressed.collect { suppressed ->
                floatingSuppressedByStage = suppressed
                renderSystemLyricsSurfaces()
                syncSurfaceTicker(appContainer)
            }
        }
        serviceScope.launch {
            appContainer.lyricsRepository.lyricsRevision.collect { updatedTrackId ->
                if (player.currentMediaItem?.mediaId == updatedTrackId) {
                    refreshSurfaceLyricsForCurrentItem(appContainer, reloadFromRepo = true)
                }
            }
        }

        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val devCb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                appContainer.acousticsEngine.refreshOutputDevice()
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                appContainer.acousticsEngine.refreshOutputDevice()
            }
        }
        audioDeviceCallback = devCb
        am?.registerAudioDeviceCallback(devCb, null)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val libraryCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val trustedCaller = controller.uid == Process.myUid() ||
                    controller.packageName == packageName ||
                    controller.isTrusted ||
                    session.isMediaNotificationController(controller) ||
                    session.isAutomotiveController(controller) ||
                    session.isAutoCompanionController(controller) ||
                    controller.packageName == ANDROID_AUTO_PACKAGE
                if (!trustedCaller) {
                    return MediaSession.ConnectionResult.reject()
                }
                val baseCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(baseCommands)
                    .setCustomLayout(buildCustomButtons())
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_TOGGLE_FAVORITE -> {
                        val currentId = player.currentMediaItem?.mediaId
                        if (!currentId.isNullOrBlank()) {
                            serviceScope.launch(Dispatchers.IO) {
                                appContainer.repository.toggleFavorite(currentId)
                            }
                        }
                    }
                    CMD_CYCLE_REPEAT -> {
                        player.repeatMode = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        updateCustomLayout()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaBrowseTree.browsableFolder(MediaBrowseTree.ROOT_ID, "Shabeki")
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future(Dispatchers.IO) {
                val snap = loadBrowseSnapshot(appContainer)
                val all = MediaBrowseTree.getChildren(
                    parentId = parentId,
                    libraryTracks = snap.tracks,
                    playlists = snap.playlists,
                    radioStations = snap.radios,
                    audiobooks = snap.audiobooks
                )
                val paged = paginateList(all, page, pageSize)
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future(Dispatchers.IO) {
                val snap = loadBrowseSnapshot(appContainer)
                val track = MediaBrowseTree.resolveTrackByMediaId(
                    mediaId = mediaId,
                    libraryTracks = snap.tracks,
                    playlists = snap.playlists,
                    radioStations = snap.radios,
                    audiobooks = snap.audiobooks
                )
                if (track != null) {
                    LibraryResult.ofItem(MediaBrowseTree.playableMediaItem(track, mediaId), null)
                } else {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> = serviceScope.future(Dispatchers.IO) {
                val snap = loadBrowseSnapshot(appContainer)
                val hits = MediaBrowseTree.searchTracks(query, snap.tracks, snap.radios, snap.playlists)
                session.notifySearchResultChanged(browser, query, hits.size, params)
                LibraryResult.ofVoid(params)
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future(Dispatchers.IO) {
                val snap = loadBrowseSnapshot(appContainer)
                val hits = MediaBrowseTree.searchTracks(query, snap.tracks, snap.radios, snap.playlists)
                LibraryResult.ofItemList(ImmutableList.copyOf(paginateList(hits, page, pageSize)), params)
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future(Dispatchers.IO) {
                val snap = loadBrowseSnapshot(appContainer)
                val resolved = mutableListOf<MediaItem>()
                mediaItems.forEach { req ->
                    val id = req.mediaId
                    when {
                        id.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                            val plId = id.removePrefix(MediaBrowseTree.PREFIX_PLAYLIST)
                            snap.playlists.firstOrNull { it.id == plId }?.tracks.orEmpty().forEach {
                                resolved += ShabekiController.trackToMediaItem(it)
                            }
                        }
                        id.startsWith(MediaBrowseTree.PREFIX_AUDIOBOOK) -> {
                            val bookId = id.removePrefix(MediaBrowseTree.PREFIX_AUDIOBOOK)
                            val book = snap.audiobooks.firstOrNull { it.id == bookId }
                            book?.chapters.orEmpty().forEach { ch ->
                                val t = Track(
                                    id = "ab_${bookId}_ch_${ch.index}",
                                    title = ch.title,
                                    artist = book?.author.orEmpty(),
                                    album = book?.title.orEmpty(),
                                    catalogNumber = bookId,
                                    sideCode = "C${ch.index + 1}",
                                    durationMs = ch.durationMs,
                                    sourceType = SourceType.AUDIOBOOK,
                                    mediaUri = ch.streamUrl,
                                    artworkUri = book?.coverUri,
                                    codecLabel = "AUDIOBOOK"
                                )
                                resolved += ShabekiController.trackToMediaItem(t)
                            }
                        }
                        else -> {
                            val tr = MediaBrowseTree.resolveTrackByMediaId(
                                mediaId = id,
                                libraryTracks = snap.tracks,
                                playlists = snap.playlists,
                                radioStations = snap.radios,
                                audiobooks = snap.audiobooks
                            )
                            if (tr != null) {
                                resolved += ShabekiController.trackToMediaItem(tr)
                            } else if (req.localConfiguration != null) {
                                resolved += req
                            }
                        }
                    }
                }
                resolved
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(sessionActivity)
            .build()

        serviceScope.launch {
            appContainer.repository.favoriteTrackIdsFlow.collect { ids ->
                latestFavoriteIds = ids
                updateCustomLayout()
            }
        }
        updateCustomLayout()
    }

    @OptIn(UnstableApi::class)
    private fun reportActiveAudioFormat(
        tracks: Tracks,
        acousticsEngine: AcousticsEngine,
        httpClient: OkHttpClient
    ) {
        val selectedAudio = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?: tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
        val fmt = selectedAudio?.let { group ->
            (0 until group.length).firstOrNull { idx -> group.isTrackSelected(idx) }
                ?.let { idx -> group.getTrackFormat(idx) }
                ?: group.getTrackFormat(0)
        } ?: return

        val currentItem = player.currentMediaItem
        val targetMediaId = currentItem?.mediaId
        val mediaUri = currentItem?.localConfiguration?.uri?.toString().orEmpty()
        val sourceTypeName = currentItem?.mediaMetadata?.extras?.getString("source_type")
        val mime = fmt.sampleMimeType.orEmpty().lowercase()
        val isFlac = "flac" in mime || mediaUri.endsWith(".flac", ignoreCase = true)

        val initSpec = if (isFlac) FlacHeaderProber.parseInitializationData(fmt.initializationData) else null
        if (initSpec != null) {
            if (mediaUri.startsWith("http", ignoreCase = true)) {
                FlacHeaderProber.cacheSpec(mediaUri, initSpec)
            }
            val sr = fmt.sampleRate.takeIf { it > 0 } ?: initSpec.sampleRateHz
            applyResolvedFlacSpec(targetMediaId, mediaUri, initSpec.copy(sampleRateHz = sr), acousticsEngine)
            return
        }

        val sampleRate = fmt.sampleRate.takeIf { it > 0 }
        val bits = when (fmt.pcmEncoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
            C.ENCODING_PCM_16BIT -> 16
            else -> null
        }
        val codec = when {
            "flac" in mime -> "FLAC"
            "alac" in mime -> "ALAC"
            "opus" in mime -> "OPUS"
            "mp4a" in mime || "aac" in mime -> "AAC"
            "vorbis" in mime -> "OGG"
            "raw" in mime || "wav" in mime -> "PCM"
            "mpeg" in mime -> "MP3"
            else -> fmt.codecs?.uppercase()?.substringBefore(".") ?: "AUDIO"
        }

        if (isFlac && bits == null) {
            val cached = FlacHeaderProber.getCached(mediaUri)
            if (cached != null) {
                val sr = sampleRate ?: cached.sampleRateHz
                applyResolvedFlacSpec(targetMediaId, mediaUri, cached.copy(sampleRateHz = sr), acousticsEngine)
                return
            }
            acousticsEngine.updateActiveAudioTelemetry(sampleRate, null, codec, trackId = targetMediaId)
            val isLiveRadio = sourceTypeName == SourceType.RADIO.name
            if (!isLiveRadio && mediaUri.startsWith("http", ignoreCase = true)) {
                flacProbeJob?.cancel()
                flacProbeJob = serviceScope.launch {
                    val probed = FlacHeaderProber.probeUrl(mediaUri, httpClient) ?: return@launch
                    if (player.currentMediaItem?.mediaId == targetMediaId) {
                        val resolvedSr = sampleRate ?: probed.sampleRateHz
                        applyResolvedFlacSpec(
                            targetMediaId,
                            mediaUri,
                            probed.copy(sampleRateHz = resolvedSr),
                            acousticsEngine
                        )
                    }
                }
            }
        } else {
            acousticsEngine.updateActiveAudioTelemetry(sampleRate, bits, codec, trackId = targetMediaId)
        }
    }

    private fun applyResolvedFlacSpec(
        trackId: String?,
        mediaUri: String,
        spec: FlacStreamSpec,
        acousticsEngine: AcousticsEngine
    ) {
        acousticsEngine.updateActiveAudioTelemetry(
            sampleRateHz = spec.sampleRateHz,
            bitDepthBits = spec.bitDepth,
            codecLabel = "FLAC",
            trackId = trackId
        )
        acousticsEngine.publishResolvedTrackSpec(
            ResolvedTrackAudioSpec(
                trackId = trackId,
                mediaUri = mediaUri,
                sampleRateHz = spec.sampleRateHz,
                bitDepth = spec.bitDepth,
                codecLabel = spec.formatCodecLabel(),
                formatShort = spec.formatBitAndRateBadge()
            )
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildCustomButtons(): List<CommandButton> {
        val currentId = if (::player.isInitialized) player.currentMediaItem?.mediaId else null
        val isFav = currentId != null && latestFavoriteIds.contains(currentId)
        val favButton = CommandButton.Builder(
            if (isFav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isFav) "Unfavorite" else "Favorite")
            .setSessionCommand(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
            .build()

        val repeatMode = if (::player.isInitialized) player.repeatMode else Player.REPEAT_MODE_OFF
        val (repeatIcon, repeatLabel) = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Loop One"
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Loop All"
            else -> CommandButton.ICON_REPEAT_OFF to "Loop Off"
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setDisplayName(repeatLabel)
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        return listOf(favButton, repeatButton)
    }

    @OptIn(UnstableApi::class)
    private fun updateCustomLayout() {
        mediaSession?.setCustomLayout(buildCustomButtons())
    }

    private fun indexYtmMetadata() {
        val count = player.mediaItemCount
        for (i in 0 until count) {
            val item = player.getMediaItemAt(i)
            val uri = item.localConfiguration?.uri ?: continue
            val extras = item.mediaMetadata.extras
            extras?.getString("offline_cache_key")?.takeIf { it.isNotBlank() }?.let { key ->
                offlineKeyByMediaUri[uri.toString()] = key
            }
            if (uri.scheme == "ytm") {
                val vid = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                val title = extras?.getString("track_title")
                    ?: item.mediaMetadata.title?.toString()
                    ?: ""
                val artist = extras?.getString("track_artist")
                    ?: item.mediaMetadata.artist?.toString()
                    ?: ""
                if (vid.isNotBlank()) {
                    ytmTrackMeta[vid] = title to artist
                }
            }
        }
    }

    private fun resolveReplayGainForMediaItem(
        mediaItem: MediaItem?,
        appContainer: com.shabeki.player.AppContainer
    ) {
        if (mediaItem == null) {
            appContainer.acousticsEngine.updateActiveTrackReplayGain(null)
            return
        }
        val extras = mediaItem.mediaMetadata.extras
        val trackDb = if (extras?.containsKey("rg_track_db") == true) extras.getFloat("rg_track_db") else null
        val albumDb = if (extras?.containsKey("rg_album_db") == true) extras.getFloat("rg_album_db") else null
        if (trackDb != null || albumDb != null) {
            val tPeak = extras?.getFloat("rg_track_peak", 1f)?.takeIf { it > 0f } ?: 1f
            val aPeak = extras?.getFloat("rg_album_peak", 1f)?.takeIf { it > 0f } ?: 1f
            appContainer.acousticsEngine.updateActiveTrackReplayGain(
                ReplayGainInfo(trackDb, albumDb, tPeak, aPeak)
            )
            return
        }

        val uri = mediaItem.localConfiguration?.uri
        val localPath = extras?.getString("local_file_path")?.takeIf { it.isNotBlank() }
        val offlineKey = extras?.getString("offline_cache_key")?.takeIf { it.isNotBlank() }
        val targetMediaId = mediaItem.mediaId

        appContainer.acousticsEngine.updateActiveTrackReplayGain(null)
        serviceScope.launch(Dispatchers.IO) {
            val parsed: ReplayGainInfo? = when {
                localPath != null && File(localPath).exists() ->
                    ReplayGainTagParser.parseFromFile(File(localPath))
                uri?.scheme == "content" ->
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { ReplayGainTagParser.parseFromStream(it) }
                    }.getOrNull()
                uri?.scheme == "file" && uri.path != null ->
                    ReplayGainTagParser.parseFromFile(File(uri.path!!))
                offlineKey != null ->
                    appContainer.ytmCacheManager.getCachedFile(offlineKey)?.let {
                        ReplayGainTagParser.parseFromFile(it)
                    }
                else -> null
            }
            if (parsed != null) {
                serviceScope.launch(Dispatchers.Main.immediate) {
                    if (player.currentMediaItem?.mediaId == targetMediaId) {
                        appContainer.acousticsEngine.updateActiveTrackReplayGain(parsed)
                    }
                }
            }
        }
    }

    private suspend fun resolveYtmSearchTrack(
        appContainer: com.shabeki.player.AppContainer,
        uri: Uri
    ): Track? {
        val query = uri.getQueryParameter("q")?.trim().orEmpty()
        if (query.isBlank()) return null
        ytmSearchResolved[query]?.let { return it }
        val found = runCatching { appContainer.ytmProvider.search(query).firstOrNull() }.getOrNull()
        if (found != null) {
            ytmSearchResolved[query] = found
        }
        return found
    }

    private fun preloadNextTrackIfNeeded(appContainer: com.shabeki.player.AppContainer) {
        val nextIdx = player.nextMediaItemIndex
        if (nextIdx == C.INDEX_UNSET || nextIdx !in 0 until player.mediaItemCount) return
        val nextItem = player.getMediaItemAt(nextIdx)
        val uri = nextItem.localConfiguration?.uri ?: return
        when (uri.scheme) {
            "ytm" -> {
                val vid = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                if (vid.isBlank()) return
                serviceScope.launch(Dispatchers.IO) {
                    if (appContainer.ytmCacheManager.getCachedFile(vid) == null) {
                        val meta = ytmTrackMeta[vid]
                        val stub = Track(
                            id = "ytm_$vid",
                            title = meta?.first.orEmpty(),
                            artist = meta?.second.orEmpty(),
                            album = "",
                            catalogNumber = "",
                            sideCode = "",
                            durationMs = 0L,
                            sourceType = SourceType.YTM,
                            mediaUri = uri.toString(),
                            ytmVideoId = vid
                        )
                        appContainer.ytmProvider.resolveStream(stub)
                    }
                }
            }
            "ytmsearch" -> {
                serviceScope.launch(Dispatchers.IO) {
                    val matched = resolveYtmSearchTrack(appContainer, uri) ?: return@launch
                    val vid = matched.ytmVideoId ?: return@launch
                    ytmTrackMeta[vid] = matched.title to matched.artist
                    if (appContainer.ytmCacheManager.getCachedFile(vid) == null) {
                        appContainer.ytmProvider.resolveStream(matched)
                    }
                }
            }
        }
    }

    private data class BrowseSnapshot(
        val tracks: List<Track>,
        val playlists: List<ShabekiPlaylist>,
        val radios: List<Track>,
        val audiobooks: List<BookItem>
    )

    private suspend fun loadBrowseSnapshot(appContainer: com.shabeki.player.AppContainer): BrowseSnapshot {
        val savedYtm = runCatching { appContainer.repository.savedYtmTracksFlow.first() }.getOrDefault(emptyList())
        val savedHiRes = runCatching { appContainer.repository.savedHiResTracksFlow.first() }.getOrDefault(emptyList())
        val crates = runCatching { appContainer.repository.loadLocalAndSampleCrates(savedYtm, savedHiRes) }.getOrDefault(emptyList())
        val playlists = runCatching { appContainer.repository.playlistsFlow.first() }.getOrDefault(emptyList())
        val books = runCatching { appContainer.repository.savedBooksFlow.first() }.getOrDefault(emptyList())
        return BrowseSnapshot(
            tracks = crates.flatMap { it.tracks }.distinctBy { it.id },
            playlists = playlists,
            radios = LosslessRadioProvider.BUILTIN_STATIONS,
            audiobooks = books
        )
    }

    private fun <T> paginateList(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (items.isEmpty()) return emptyList()
        val safePage = page.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(1, 200)
        val from = safePage * safeSize
        if (from >= items.size) return emptyList()
        return items.subList(from, minOf(from + safeSize, items.size))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isServiceRunning = false
        surfaceTickerJob?.cancel()
        surfaceLyricsLoadJob?.cancel()
        floatingLyricsOverlayManager.hide()
        liveLyricsNotificationManager.cancel()
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioDeviceCallback?.let { cb -> am?.unregisterAudioDeviceCallback(cb) }
        audioDeviceCallback = null
        val appContainer = (application as ShabekiApplication).container
        appContainer.playLog.nowPlaying(null)
        appContainer.acousticsEngine.releaseEffects()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun logWhatPlays(appContainer: com.shabeki.player.AppContainer) {
        val item = player.currentMediaItem?.takeIf { player.isPlaying }
        appContainer.playLog.nowPlaying(
            item?.let {
                // The queue knows more about a song than the player does, but a car can play without one.
                appContainer.controller.snapshot.value.queue.firstOrNull { track -> track.id == it.mediaId }
                    ?: buildTrackFromMediaItem(it)
            }
        )
    }

    private fun buildTrackFromMediaItem(item: MediaItem?): Track? {
        item ?: return null
        val extras = item.mediaMetadata.extras
        val sourceName = extras?.getString("source_type")
        val sourceType = SourceType.entries.firstOrNull { it.name == sourceName } ?: SourceType.LOCAL
        if (sourceType == SourceType.AUDIOBOOK || item.mediaId.startsWith("ab_")) return null
        val title = item.mediaMetadata.title?.toString().orEmpty()
            .ifBlank { extras?.getString("track_title").orEmpty() }
        if (title.isBlank()) return null
        val artist = item.mediaMetadata.artist?.toString().orEmpty()
            .ifBlank { extras?.getString("track_artist").orEmpty() }
        val mediaUri = item.localConfiguration?.uri?.toString().orEmpty()
        val ytmVid = extras?.getString("ytm_video_id")
            ?: mediaUri.takeIf { it.startsWith("ytm://") }?.removePrefix("ytm://")?.trim('/')
        val duration = extras?.getLong("track_duration_ms", 0L)?.takeIf { it > 0L }
            ?: player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        return Track(
            id = item.mediaId,
            title = title,
            artist = artist,
            album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
            catalogNumber = extras?.getString("catalog_number").orEmpty(),
            sideCode = "",
            durationMs = duration,
            sourceType = sourceType,
            mediaUri = mediaUri,
            artworkUri = item.mediaMetadata.artworkUri?.toString(),
            ytmVideoId = ytmVid,
            localFilePath = extras?.getString("local_file_path")
        )
    }

    private fun refreshSurfaceLyricsForCurrentItem(
        appContainer: com.shabeki.player.AppContainer,
        reloadFromRepo: Boolean = false
    ) {
        val track = buildTrackFromMediaItem(player.currentMediaItem)
        activeSurfaceTrack = track
        if (track == null || (!liveLyricsPillEnabled && !floatingLyricsEnabled)) {
            if (track == null) activeSurfaceLyrics = null
            renderSystemLyricsSurfaces()
            syncSurfaceTicker(appContainer)
            return
        }

        val cached = appContainer.lyricsRepository.getCachedLyrics(track.id)
        if (cached != null) {
            activeSurfaceLyrics = cached
            renderSystemLyricsSurfaces()
            syncSurfaceTicker(appContainer)
            if (!reloadFromRepo) return
        } else {
            activeSurfaceLyrics = null
            renderSystemLyricsSurfaces()
        }

        surfaceLyricsLoadJob?.cancel()
        surfaceLyricsLoadJob = serviceScope.launch {
            val loaded = runCatching { appContainer.lyricsRepository.getLyricsResultForTrack(track) }.getOrNull()
            if (player.currentMediaItem?.mediaId != track.id) return@launch
            activeSurfaceLyrics = loaded
            renderSystemLyricsSurfaces()
            syncSurfaceTicker(appContainer)
        }
    }

    private fun syncSurfaceTicker(appContainer: com.shabeki.player.AppContainer) {
        val pillNeedsTick = liveLyricsPillEnabled && LiveLyricsNotificationManager.isSupported()
        val floatingNeedsTick = floatingLyricsEnabled && !floatingSuppressedByStage
        val shouldTick = player.isPlaying && activeSurfaceTrack != null && (pillNeedsTick || floatingNeedsTick)
        if (!shouldTick) {
            surfaceTickerJob?.cancel()
            surfaceTickerJob = null
            renderSystemLyricsSurfaces()
            return
        }
        if (surfaceTickerJob?.isActive == true) return
        surfaceTickerJob = serviceScope.launch {
            while (isActive && player.isPlaying && activeSurfaceTrack != null) {
                renderSystemLyricsSurfaces()
                delay(300L)
            }
        }
    }

    private fun renderSystemLyricsSurfaces() {
        val track = activeSurfaceTrack
        val playing = runCatching { player.isPlaying }.getOrDefault(false)
        val posMs = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
        val snapshot = if (track != null && playing) {
            LiveLyricsFormatter.resolveSnapshot(activeSurfaceLyrics, posMs, track.title, track.artist)
        } else null

        if (liveLyricsPillEnabled && track != null && playing && snapshot != null && snapshot.chipText.isNotBlank()) {
            liveLyricsNotificationManager.update(snapshot, track.title)
        } else {
            liveLyricsNotificationManager.cancel()
        }

        if (floatingLyricsEnabled && !floatingSuppressedByStage && track != null && playing && snapshot != null) {
            floatingLyricsOverlayManager.showOrUpdate(snapshot, track.title, track.artist)
        } else {
            floatingLyricsOverlayManager.hide()
        }
    }

    companion object {
        @Volatile
        var isServiceRunning: Boolean = false
            private set
        const val CMD_TOGGLE_FAVORITE = "com.sabeki.player.CMD_TOGGLE_FAVORITE"
        const val CMD_CYCLE_REPEAT = "com.sabeki.player.CMD_CYCLE_REPEAT"
        private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"
    }
}

@OptIn(UnstableApi::class)
private class RoutingStreamDataSource(
    private val direct: DataSource,
    private val cached: DataSource
) : DataSource {
    private var active: DataSource = direct

    override fun addTransferListener(transferListener: TransferListener) {
        direct.addTransferListener(transferListener)
        cached.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val isHttp = scheme == "http" || scheme == "https"
        val isLiveKey = dataSpec.key?.startsWith("live_") == true
        active = if (isHttp && !isLiveKey) cached else direct
        return active.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active.read(buffer, offset, length)

    override fun getUri(): Uri? = active.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

    override fun close() {
        active.close()
    }
}

/**
 * Converts 16/24/32-bit integer PCM into 32-bit float PCM (`C.ENCODING_PCM_FLOAT`) before the DSP chain,
 * and passes already-float streams straight through untouched (`NOT_SET`).
 */
@OptIn(UnstableApi::class)
private class ToFloat32AudioProcessor : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.sampleRate < 1000) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_FLOAT -> AudioProcessor.AudioFormat.NOT_SET
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> AudioProcessor.AudioFormat(
                inputAudioFormat.sampleRate,
                inputAudioFormat.channelCount,
                C.ENCODING_PCM_FLOAT
            )
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val sampleCount: Int
        val out: ByteBuffer
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                sampleCount = remaining / 2
                if (sampleCount <= 0) return
                out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    out.putFloat(inputBuffer.getShort().toFloat() / 32768f)
                }
            }
            C.ENCODING_PCM_24BIT -> {
                sampleCount = remaining / 3
                if (sampleCount <= 0) return
                out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    val b0 = inputBuffer.get().toInt() and 0xFF
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt()
                    val sample24 = (b2 shl 16) or (b1 shl 8) or b0
                    out.putFloat(sample24 / 8388608f)
                }
            }
            C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                sampleCount = remaining / 3
                if (sampleCount <= 0) return
                out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    val b0 = inputBuffer.get().toInt()
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt() and 0xFF
                    val sample24 = (b0 shl 16) or (b1 shl 8) or b2
                    out.putFloat(sample24 / 8388608f)
                }
            }
            C.ENCODING_PCM_32BIT -> {
                sampleCount = remaining / 4
                if (sampleCount <= 0) return
                out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    out.putFloat((inputBuffer.getInt().toDouble() / 2147483648.0).toFloat())
                }
            }
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                sampleCount = remaining / 4
                if (sampleCount <= 0) return
                out = replaceOutputBuffer(sampleCount * 4)
                for (i in 0 until sampleCount) {
                    val b0 = inputBuffer.get().toInt()
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt() and 0xFF
                    val b3 = inputBuffer.get().toInt() and 0xFF
                    val sample32 = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
                    out.putFloat((sample32.toDouble() / 2147483648.0).toFloat())
                }
            }
            else -> return
        }
        out.flip()
    }

    companion object {
        fun supportsEncoding(encoding: Int): Boolean = when (encoding) {
            C.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> true
            else -> false
        }
    }
}

/**
 * Wraps Media3 [DefaultAudioSink] so that:
 * 1) When float DSP output is active, all PCM (16/24/32-bit & float) executes through the full ordered
 *    32-bit float AudioProcessor chain before reaching the float AudioTrack (avoiding Media3's stock
 *    `shouldUseFloatOutput` skip of `audioProcessorChain` on 24/32-bit tracks).
 * 2) When USB bit-perfect integer mode is negotiated, integer PCM negotiation is respected without
 *    forcing float output, while all processors still receive `bitPerfectBypass = true`.
 */
@OptIn(UnstableApi::class)
private class ShabekiDspAudioSink(
    context: Context,
    private val acousticsEngine: AcousticsEngine,
    private val enableFloatOutput: Boolean,
    enableAudioTrackPlaybackParams: Boolean
) : AudioSink {

    private val orderedProcessors = acousticsEngine.buildOrderedAudioProcessors()

    private val intSink: DefaultAudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(false)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioProcessors(orderedProcessors)
        .build()

    private val floatSink: DefaultAudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(true)
        .build()

    private val toFloat32Processor = ToFloat32AudioProcessor()
    private val floatPipeline = AudioProcessingPipeline(
        ImmutableList.builder<AudioProcessor>()
            .add(toFloat32Processor)
            .add(*orderedProcessors)
            .build()
    )

    private var useFloatPipeline: Boolean = enableFloatOutput
    private var floatPipelineConfigured: Boolean = false
    private var pendingPipelineOutput: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var pendingOutputPresentationTimeUs: Long = C.TIME_UNSET
    private var lastPresentationTimeUs: Long = 0L
    private var eosQueuedOnPipeline: Boolean = false

    private fun activeSink(): DefaultAudioSink = if (useFloatPipeline) floatSink else intSink

    override fun setListener(listener: AudioSink.Listener) {
        intSink.setListener(listener)
        floatSink.setListener(listener)
    }

    override fun setPlayerId(playerId: PlayerId?) {
        intSink.setPlayerId(playerId)
        floatSink.setPlayerId(playerId)
    }

    override fun setClock(clock: androidx.media3.common.util.Clock) {
        intSink.setClock(clock)
        floatSink.setClock(clock)
    }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatSupport(format: Format): Int {
        val preferInteger = !enableFloatOutput ||
            acousticsEngine.shouldPreferIntegerOutputForBitPerfect(format.sampleRate)
        if (preferInteger) {
            return intSink.getFormatSupport(format)
        }
        if (format.sampleMimeType == MimeTypes.AUDIO_RAW &&
            ToFloat32AudioProcessor.supportsEncoding(format.pcmEncoding) &&
            format.channelCount > 0 &&
            format.sampleRate > 0
        ) {
            val floatProbe = Util.getPcmFormat(C.ENCODING_PCM_FLOAT, format.channelCount, format.sampleRate)
            return floatSink.getFormatSupport(floatProbe)
        }
        return floatSink.getFormatSupport(format)
    }

    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport =
        activeSink().getFormatOffloadSupport(format)

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        activeSink().getCurrentPositionUs(sourceEnded)

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val canUseFloatPipeline = enableFloatOutput &&
            inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            ToFloat32AudioProcessor.supportsEncoding(inputFormat.pcmEncoding) &&
            !acousticsEngine.shouldPreferIntegerOutputForBitPerfect(inputFormat.sampleRate)

        if (useFloatPipeline != canUseFloatPipeline) {
            activeSink().reset()
            useFloatPipeline = canUseFloatPipeline
        }

        pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
        pendingOutputPresentationTimeUs = C.TIME_UNSET
        lastPresentationTimeUs = 0L
        eosQueuedOnPipeline = false

        if (useFloatPipeline) {
            val inFmt = AudioProcessor.AudioFormat(
                inputFormat.sampleRate,
                inputFormat.channelCount,
                inputFormat.pcmEncoding
            )
            val outFmt = try {
                floatPipeline.configure(inFmt)
            } catch (e: AudioProcessor.UnhandledAudioFormatException) {
                throw AudioSink.ConfigurationException(e, inputFormat)
            }
            floatPipeline.flush()
            floatPipelineConfigured = true
            val downstreamFormat = inputFormat.buildUpon()
                .setPcmEncoding(outFmt.encoding)
                .setChannelCount(outFmt.channelCount)
                .setSampleRate(outFmt.sampleRate)
                .build()
            floatSink.configure(downstreamFormat, 0, outputChannels)
        } else {
            if (floatPipelineConfigured) {
                floatPipeline.reset()
                floatPipelineConfigured = false
            }
            intSink.configure(inputFormat, specifiedBufferSize, outputChannels)
        }
    }

    override fun play() = activeSink().play()

    override fun handleDiscontinuity() = activeSink().handleDiscontinuity()

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (!useFloatPipeline) {
            return intSink.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        lastPresentationTimeUs = presentationTimeUs

        if (pendingPipelineOutput.hasRemaining()) {
            val written = floatSink.handleBuffer(pendingPipelineOutput, pendingOutputPresentationTimeUs, 1)
            if (!written || pendingPipelineOutput.hasRemaining()) {
                return false
            }
            pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
            if (!buffer.hasRemaining()) {
                return true
            }
        }

        if (!buffer.hasRemaining()) {
            return true
        }

        floatPipeline.queueInput(buffer)
        val outBuf = floatPipeline.getOutput()
        if (!outBuf.hasRemaining()) {
            return !buffer.hasRemaining()
        }
        val written = floatSink.handleBuffer(outBuf, presentationTimeUs, 1)
        if (!written || outBuf.hasRemaining()) {
            pendingPipelineOutput = outBuf
            pendingOutputPresentationTimeUs = presentationTimeUs
            return false
        }
        return true
    }

    override fun playToEndOfStream() {
        if (!useFloatPipeline) {
            intSink.playToEndOfStream()
            return
        }
        if (pendingPipelineOutput.hasRemaining()) {
            val written = floatSink.handleBuffer(pendingPipelineOutput, pendingOutputPresentationTimeUs, 1)
            if (!written || pendingPipelineOutput.hasRemaining()) {
                return
            }
            pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
        }
        if (!eosQueuedOnPipeline) {
            floatPipeline.queueEndOfStream()
            eosQueuedOnPipeline = true
        }
        while (true) {
            val tail = floatPipeline.getOutput()
            if (!tail.hasRemaining()) break
            val written = floatSink.handleBuffer(tail, lastPresentationTimeUs, 1)
            if (!written || tail.hasRemaining()) {
                pendingPipelineOutput = tail
                pendingOutputPresentationTimeUs = lastPresentationTimeUs
                return
            }
        }
        if (floatPipeline.isEnded && !pendingPipelineOutput.hasRemaining()) {
            floatSink.playToEndOfStream()
        }
    }

    override fun isEnded(): Boolean = if (useFloatPipeline) {
        !pendingPipelineOutput.hasRemaining() && floatPipeline.isEnded && floatSink.isEnded
    } else {
        intSink.isEnded
    }

    override fun hasPendingData(): Boolean = if (useFloatPipeline) {
        pendingPipelineOutput.hasRemaining() || floatSink.hasPendingData()
    } else {
        intSink.hasPendingData()
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        intSink.playbackParameters = playbackParameters
        floatSink.playbackParameters = playbackParameters
    }

    override fun getPlaybackParameters(): PlaybackParameters = activeSink().playbackParameters

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        intSink.skipSilenceEnabled = skipSilenceEnabled
        floatSink.skipSilenceEnabled = skipSilenceEnabled
    }

    override fun getSkipSilenceEnabled(): Boolean = activeSink().skipSilenceEnabled

    override fun setAudioAttributes(audioAttributes: AudioAttributes) {
        intSink.setAudioAttributes(audioAttributes)
        floatSink.setAudioAttributes(audioAttributes)
    }

    override fun getAudioAttributes(): AudioAttributes? = activeSink().audioAttributes

    override fun setAudioSessionId(audioSessionId: Int) {
        intSink.setAudioSessionId(audioSessionId)
        floatSink.setAudioSessionId(audioSessionId)
    }

    override fun setAuxEffectInfo(auxEffectInfo: androidx.media3.common.AuxEffectInfo) {
        intSink.setAuxEffectInfo(auxEffectInfo)
        floatSink.setAuxEffectInfo(auxEffectInfo)
    }

    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) {
        intSink.setPreferredDevice(audioDeviceInfo)
        floatSink.setPreferredDevice(audioDeviceInfo)
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        intSink.setOutputStreamOffsetUs(outputStreamOffsetUs)
        floatSink.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    override fun enableTunnelingV21() {
        intSink.enableTunnelingV21()
        floatSink.enableTunnelingV21()
    }

    override fun disableTunneling() {
        intSink.disableTunneling()
        floatSink.disableTunneling()
    }

    override fun setOffloadMode(offloadMode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intSink.setOffloadMode(offloadMode)
            floatSink.setOffloadMode(offloadMode)
        }
    }

    override fun setOffloadDelayPadding(delayInFrames: Int, paddingInFrames: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intSink.setOffloadDelayPadding(delayInFrames, paddingInFrames)
            floatSink.setOffloadDelayPadding(delayInFrames, paddingInFrames)
        }
    }

    override fun setVolume(volume: Float) {
        intSink.setVolume(volume)
        floatSink.setVolume(volume)
    }

    override fun pause() = activeSink().pause()

    override fun flush() {
        pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
        pendingOutputPresentationTimeUs = C.TIME_UNSET
        eosQueuedOnPipeline = false
        if (floatPipelineConfigured) {
            floatPipeline.flush()
        }
        activeSink().flush()
    }

    override fun reset() {
        pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
        pendingOutputPresentationTimeUs = C.TIME_UNSET
        eosQueuedOnPipeline = false
        if (floatPipelineConfigured) {
            floatPipeline.reset()
            floatPipelineConfigured = false
        }
        floatSink.reset()
        intSink.reset()
    }

    override fun release() {
        pendingPipelineOutput = AudioProcessor.EMPTY_BUFFER
        if (floatPipelineConfigured) {
            floatPipeline.reset()
            floatPipelineConfigured = false
        }
        floatSink.release()
        intSink.release()
    }
}
