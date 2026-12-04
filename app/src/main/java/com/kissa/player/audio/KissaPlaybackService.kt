package com.kissa.player.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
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
import com.kissa.player.KissaApplication
import com.kissa.player.MainActivity
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.ReplayGainInfo
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.LosslessRadioProvider
import com.kissa.player.data.source.SHABEKI_USER_AGENT
import com.kissa.player.widget.ShabekiWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class KissaPlaybackService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ytmTrackMeta = ConcurrentHashMap<String, Pair<String, String>>()
    private val ytmSearchResolved = ConcurrentHashMap<String, Track>()
    private val offlineKeyByMediaUri = ConcurrentHashMap<String, String>()
    private var mediaSession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private var latestFavoriteIds: Set<String> = emptySet()
    private var audioDeviceCallback: AudioDeviceCallback? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val appContainer = (application as KissaApplication).container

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
                    val songId = com.kissa.player.data.source.NavidromeProvider.parseSongIdFromSymbolicUri(uri.toString())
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
                    val legacySongId = com.kissa.player.data.source.NavidromeProvider.extractLegacyQueryId(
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
                            mediaUri = com.kissa.player.data.source.NavidromeProvider.buildSymbolicStreamUri(legacySongId)
                        )
                        val resigned = runBlocking { appContainer.navidromeProvider.resolveStreamUri(stub) }
                        if (resigned != null) {
                            return@Factory dataSpec.buildUpon().setUri(Uri.parse(resigned)).build()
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
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            appContainer.acousticsEngine.replayGainProcessor,
                            appContainer.acousticsEngine.vinylCrackleProcessor
                        )
                    )
                    .build()
            }
        }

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
                reportActiveAudioFormat(tracks, appContainer.acousticsEngine)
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
                    ShabekiWidgetProvider.updateTrackState(this@KissaPlaybackService, stub, player.isPlaying)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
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
                    ShabekiWidgetProvider.updateTrackState(this@KissaPlaybackService, stub, isPlaying)
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                updateCustomLayout()
            }

            override fun onPlayerError(error: PlaybackException) {
                val uri = player.currentMediaItem?.localConfiguration?.uri
                if (uri?.scheme == "ytm") {
                    val vid = uri.host ?: uri.schemeSpecificPart.trimStart('/')
                    if (vid.isNotBlank()) {
                        appContainer.ytmProvider.invalidateCachedStream(vid)
                    }
                }
            }
        })

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            appContainer.acousticsEngine.attachAudioSession(player.audioSessionId)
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
                                resolved += KissaController.trackToMediaItem(it)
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
                                resolved += KissaController.trackToMediaItem(t)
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
                                resolved += KissaController.trackToMediaItem(tr)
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
    private fun reportActiveAudioFormat(tracks: Tracks, acousticsEngine: AcousticsEngine) {
        val selectedAudio = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?: tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
        val fmt = selectedAudio?.let { group ->
            (0 until group.length).firstOrNull { idx -> group.isTrackSelected(idx) }
                ?.let { idx -> group.getTrackFormat(idx) }
                ?: group.getTrackFormat(0)
        } ?: return

        val sampleRate = fmt.sampleRate.takeIf { it > 0 }
        val bits = when (fmt.pcmEncoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
            C.ENCODING_PCM_16BIT -> 16
            else -> null
        }
        val mime = fmt.sampleMimeType.orEmpty().lowercase()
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
        acousticsEngine.updateActiveAudioTelemetry(sampleRate, bits, codec)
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
        appContainer: com.kissa.player.AppContainer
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
        appContainer: com.kissa.player.AppContainer,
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

    private fun preloadNextTrackIfNeeded(appContainer: com.kissa.player.AppContainer) {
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
        val playlists: List<KissaPlaylist>,
        val radios: List<Track>,
        val audiobooks: List<BookItem>
    )

    private suspend fun loadBrowseSnapshot(appContainer: com.kissa.player.AppContainer): BrowseSnapshot {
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
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioDeviceCallback?.let { cb -> am?.unregisterAudioDeviceCallback(cb) }
        audioDeviceCallback = null
        val appContainer = (application as KissaApplication).container
        appContainer.acousticsEngine.releaseEffects()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CMD_TOGGLE_FAVORITE = "com.sabeki.player.CMD_TOGGLE_FAVORITE"
        const val CMD_CYCLE_REPEAT = "com.sabeki.player.CMD_CYCLE_REPEAT"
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
