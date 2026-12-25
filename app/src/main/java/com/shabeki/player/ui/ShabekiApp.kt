package com.shabeki.player.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.ui.components.findCratePlaylist
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shabeki.player.IncomingAudioPlayback
import com.shabeki.player.IncomingBookImport
import com.shabeki.player.audio.FloatingLyricsOverlayManager
import com.shabeki.player.audio.LiveLyricsNotificationManager
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.AppUpdateOverlay
import com.shabeki.player.ui.components.HotSeeAllSheet
import com.shabeki.player.ui.components.ShabekiBottomBar
import com.shabeki.player.ui.components.LinerNotesSheet
import com.shabeki.player.ui.components.ListenerPassEditorSheet
import com.shabeki.player.ui.components.ManageImportsSheet
import com.shabeki.player.ui.components.MiniPlatterStrip
import com.shabeki.player.ui.components.NowPlayingHeroOverlay
import com.shabeki.player.ui.components.NowPlayingSheetHost
import com.shabeki.player.ui.components.nowPlayingSheetContainer
import com.shabeki.player.ui.components.RoomWindowShape
import com.shabeki.player.ui.components.nowPlayingShell
import com.shabeki.player.ui.components.rememberNowPlayingSheetState
import com.shabeki.player.ui.components.PlaylistImportSheet
import com.shabeki.player.ui.components.ShabekiMasthead
import com.shabeki.player.ui.components.TasteEditorModalSheet
import com.shabeki.player.ui.components.SleeveFlightHost
import com.shabeki.player.ui.components.Top50PlaylistSheet
import com.shabeki.player.ui.components.VintagePlaylistCover
import com.shabeki.player.ui.components.rememberTopChromeCollapseState
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.screens.AlbumDetailScreen
import com.shabeki.player.ui.screens.ArtistProfileScreen
import com.shabeki.player.ui.screens.AudiobookDeckSheet
import com.shabeki.player.ui.screens.AuthorProfileScreen
import com.shabeki.player.ui.screens.BookDetailPage
import com.shabeki.player.ui.screens.BookReaderScreen
import com.shabeki.player.ui.screens.BookShelfDetailPage
import com.shabeki.player.ui.screens.BookShelfPickerDialog
import com.shabeki.player.ui.screens.CrateScreen
import com.shabeki.player.ui.screens.DostoyRoomShell
import com.shabeki.player.ui.screens.LoungeScreen
import com.shabeki.player.ui.screens.LyricsStageScreen
import com.shabeki.player.ui.screens.NotesNotebookScreen
import com.shabeki.player.ui.screens.PlatterScreen
import com.shabeki.player.ui.screens.SettingsScreen
import com.shabeki.player.ui.screens.UnifiedSearchScreen
import com.shabeki.player.ui.screens.WelcomeOnboardingOverlay
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.NowPlayingObiOverlay
import androidx.compose.ui.graphics.CompositingStrategy
import com.shabeki.player.ui.components.KeptScreens
import com.shabeki.player.ui.components.LocalScreenParked
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import com.shabeki.player.ui.components.overlayRiseMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShabekiApp(
    viewModel: ShabekiViewModel = viewModel(),
    incomingBookImport: IncomingBookImport? = null,
    onConsumeIncomingBookImport: () -> Unit = {},
    incomingAudioPlayback: IncomingAudioPlayback? = null,
    onConsumeIncomingAudioPlayback: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val acoustics by viewModel.acoustics.collectAsStateWithLifecycle()
    val surfaceMode by viewModel.surfaceMode.collectAsStateWithLifecycle()
    val logs by viewModel.listeningLogs.collectAsStateWithLifecycle()
    val savedBooks by viewModel.savedBooks.collectAsStateWithLifecycle()
    val bookProgressMap by viewModel.bookProgressMap.collectAsStateWithLifecycle()
    val offlineBookIds by viewModel.offlineBookIds.collectAsStateWithLifecycle()
    val downloadingBookIds by viewModel.downloadingBookIds.collectAsStateWithLifecycle()
    val readerTheme by viewModel.readerTheme.collectAsStateWithLifecycle()
    val readerFontSizeSp by viewModel.readerFontSizeSp.collectAsStateWithLifecycle()
    val readerPrefs by viewModel.readerPrefs.collectAsStateWithLifecycle()
    val audiobookSpeed by viewModel.audiobookSpeed.collectAsStateWithLifecycle()
    val activeBookBookmarks by viewModel.activeBookBookmarks.collectAsStateWithLifecycle()
    val activeBookHighlights by viewModel.activeBookHighlights.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
    val allHighlights by viewModel.allHighlights.collectAsStateWithLifecycle()
    val bookShelves by viewModel.bookShelves.collectAsStateWithLifecycle()
    val measuredWpm by viewModel.measuredWpm.collectAsStateWithLifecycle()
    val dailyReadingStats by viewModel.dailyReadingStats.collectAsStateWithLifecycle()
    val readAloudState by viewModel.readAloudState.collectAsStateWithLifecycle()
    val sleepTimerOption by viewModel.sleepTimerOption.collectAsStateWithLifecycle()
    val sleepRemainingSec by viewModel.sleepRemainingSec.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionUpdated(granted)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
            }.onSuccess {
                viewModel.showStatusMessage("Saved backup file")
            }.onFailure { err ->
                viewModel.showStatusMessage("Could not save backup")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to open backup file")
                }
            }.onSuccess { rawJson ->
                viewModel.importBackupJson(rawJson)
            }.onFailure { err ->
                viewModel.showStatusMessage("Could not read backup file")
            }
        }
    }

    var requestedPlaylistId by remember { mutableStateOf<String?>(null) }

    val importPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val displayName = withContext(Dispatchers.IO) { resolveUriDisplayName(context, uri) } ?: "playlist"
                val rawText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to open playlist file")
                }
                displayName to rawText
            }.onSuccess { (displayName, rawText) ->
                viewModel.readPlaylistFileForImport(rawText, displayName)
            }.onFailure { err ->
                viewModel.showStatusMessage("Could not read playlist file")
            }
        }
    }

    var pendingAttachBook by remember { mutableStateOf<BookItem?>(null) }
    var showListenerPassSheet by remember { mutableStateOf(false) }
    var pendingPassAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPassRemoveAvatar by remember { mutableStateOf(false) }

    val pickListenerAvatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPassAvatarUri = uri
            pendingPassRemoveAvatar = false
        }
    }

    val importAutoEqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val displayName = withContext(Dispatchers.IO) { resolveUriDisplayName(context, uri) }
                val rawText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to open AutoEQ file")
                }
                displayName to rawText
            }.onSuccess { (displayName, rawText) ->
                viewModel.importAutoEqText(rawText, displayName)
            }.onFailure { err ->
                viewModel.showStatusMessage("Could not read AutoEQ file")
            }
        }
    }

    val importLocalBookLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val pairs = uris.map { u -> u to resolveUriDisplayName(context, u) }
        viewModel.importLocalBooks(pairs, openFirstIfSingle = false)
    }

    LaunchedEffect(incomingBookImport?.token) {
        val req = incomingBookImport ?: return@LaunchedEffect
        viewModel.completeWelcomeOnboarding()
        val pairs = req.uris.map { u -> u to resolveUriDisplayName(context, u) }
        viewModel.importLocalBooks(pairs, openFirstIfSingle = req.openSingleImmediately)
        onConsumeIncomingBookImport()
    }

    LaunchedEffect(incomingAudioPlayback?.token) {
        val req = incomingAudioPlayback ?: return@LaunchedEffect
        viewModel.completeWelcomeOnboarding()
        viewModel.playExternalAudioUris(req.uris)
        onConsumeIncomingAudioPlayback()
    }

    val attachBookEbookLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingAttachBook ?: uiState.selectedBookForDetail
        pendingAttachBook = null
        if (uri != null && target != null) {
            viewModel.attachLocalEbookToBook(target, uri, resolveUriDisplayName(context, uri))
        }
    }

    val attachBookAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = pendingAttachBook ?: uiState.selectedBookForDetail
        pendingAttachBook = null
        if (uris.isNotEmpty() && target != null) {
            val pairs = uris.map { u -> u to resolveUriDisplayName(context, u) }
            viewModel.attachLocalAudioToBook(target, pairs)
        }
    }

    val exportNotesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val book = uiState.activeReadingBook ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        val text = com.shabeki.player.ui.reader.formatBookNotesText(book.title, book.author, activeBookHighlights)
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
            }.onSuccess {
                viewModel.showStatusMessage("Exported notes for '${book.title}'")
            }.onFailure { err ->
                viewModel.showStatusMessage("Export failed: ${err.message ?: "Write error"}")
            }
        }
    }

    var pendingAllNotesExportText by remember { mutableStateOf<String?>(null) }
    val exportAllNotesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val text = pendingAllNotesExportText
        pendingAllNotesExportText = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
            }.onSuccess {
                viewModel.showStatusMessage("Exported notes")
            }.onFailure {
                viewModel.showStatusMessage("Could not export notes")
            }
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner ?: return@LaunchedEffect
        val isPersistentError = msg.contains("403", ignoreCase = true) ||
            msg.contains("error", ignoreCase = true) ||
            msg.contains("blocked", ignoreCase = true)
        if (!isPersistentError) {
            delay(4_000L)
            viewModel.dismissBanner()
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionUpdated(granted)
    }

    val currentHasPermission by rememberUpdatedState(uiState.hasAudioPermission)
    var hasOverlayPermission by remember {
        mutableStateOf(FloatingLyricsOverlayManager.canDrawOverlays(context))
    }
    var hasPostNotificationPermission by remember {
        mutableStateOf(LiveLyricsNotificationManager.hasPostNotificationPermission(context))
    }
    var canPostPromotedNotifications by remember {
        mutableStateOf(LiveLyricsNotificationManager.canPostPromoted(context))
    }
    var pendingEnableFloatingAfterSettings by remember { mutableStateOf(false) }
    var pendingEnableLivePillAfterSettings by remember { mutableStateOf(false) }

    val postNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPostNotificationPermission = granted
        val promotedNow = LiveLyricsNotificationManager.canPostPromoted(context)
        canPostPromotedNotifications = promotedNow
        if (granted) {
            if (promotedNow) {
                viewModel.setLiveLyricsPillEnabled(true)
            } else {
                pendingEnableLivePillAfterSettings = true
                LiveLyricsNotificationManager.openPromotionSettings(context)
            }
        }
    }

    val handleToggleFloatingLyrics: (Boolean) -> Unit = { enable ->
        if (!enable) {
            pendingEnableFloatingAfterSettings = false
            viewModel.setFloatingLyricsEnabled(false)
        } else if (FloatingLyricsOverlayManager.canDrawOverlays(context)) {
            hasOverlayPermission = true
            viewModel.setFloatingLyricsEnabled(true)
        } else {
            pendingEnableFloatingAfterSettings = true
            FloatingLyricsOverlayManager.openOverlaySettings(context)
        }
    }

    val handleToggleLiveLyricsPill: (Boolean) -> Unit = { enable ->
        if (!enable) {
            pendingEnableLivePillAfterSettings = false
            viewModel.setLiveLyricsPillEnabled(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LiveLyricsNotificationManager.hasPostNotificationPermission(context)
        ) {
            postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (LiveLyricsNotificationManager.canPostPromoted(context)) {
            hasPostNotificationPermission = true
            canPostPromotedNotifications = true
            viewModel.setLiveLyricsPillEnabled(true)
        } else {
            pendingEnableLivePillAfterSettings = true
            LiveLyricsNotificationManager.openPromotionSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner, audioPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted && !currentHasPermission) {
                    viewModel.onPermissionUpdated(true)
                }
                val overlayNow = FloatingLyricsOverlayManager.canDrawOverlays(context)
                hasOverlayPermission = overlayNow
                if (pendingEnableFloatingAfterSettings && overlayNow) {
                    pendingEnableFloatingAfterSettings = false
                    viewModel.setFloatingLyricsEnabled(true)
                }
                val notifNow = LiveLyricsNotificationManager.hasPostNotificationPermission(context)
                val promotedNow = LiveLyricsNotificationManager.canPostPromoted(context)
                hasPostNotificationPermission = notifNow
                canPostPromotedNotifications = promotedNow
                if (pendingEnableLivePillAfterSettings && notifNow && promotedNow) {
                    pendingEnableLivePillAfterSettings = false
                    viewModel.setLiveLyricsPillEnabled(true)
                }
                viewModel.onAppResumedForUpdate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val appContainer = (context.applicationContext as com.shabeki.player.ShabekiApplication).container

    ShabekiTheme(
        surfaceMode = surfaceMode,
        activeRoom = uiState.activeRoom,
        albumSeedColor = uiState.albumSeedColor
    ) {
        val colors = LocalShabekiColors.current
        val view = LocalView.current
        val effectiveDarkChrome = when {
            uiState.albumDetailState != null || uiState.artistProfileState != null -> colors.isDark
            uiState.isAudiobookDeckExpanded -> colors.isDark
            // The lyric stage plays with the lights down, so it takes light-on-dark chrome at any hour; the
            // cover deck and the lyrics page follow the room.
            uiState.isPlatterExpanded ->
                colors.isDark || (uiState.deckMode == PlatterDeckMode.LYRICS && !uiState.isLyricsStageOpen)
            // So does the monthly summary, over the rest of the settings.
            uiState.isSettingsOpen -> colors.isDark || uiState.settingsSection == SettingsSection.MONTHLY_LEDGER
            uiState.activeReadingBook != null -> readerTheme == ReaderSurfaceTheme.NIGHT_INK
            else -> colors.isDark
        }
        if (!view.isInEditMode) {
            LaunchedEffect(effectiveDarkChrome, colors.surface) {
                val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
                window.setBackgroundDrawable(ColorDrawable(colors.surface.toArgb()))
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !effectiveDarkChrome
                controller.isAppearanceLightNavigationBars = !effectiveDarkChrome
            }
        }

        if (!uiState.isStartupStateReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.surface)
            )
            return@ShabekiTheme
        }

        val hasOverlayAboveNowPlaying = uiState.albumDetailState != null ||
            uiState.artistProfileState != null ||
            uiState.isAudiobookDeckExpanded ||
            uiState.showWelcomeOnboarding

        val hasOverlayAboveSettings = hasOverlayAboveNowPlaying || uiState.isPlatterExpanded

        val hasOverlayAboveBookLayers = uiState.isSettingsOpen ||
            uiState.isPlatterExpanded ||
            hasOverlayAboveNowPlaying

        var readerBarHeightPx by remember { mutableIntStateOf(0) }

        BackHandler(
            enabled = uiState.isSettingsOpen &&
                !hasOverlayAboveSettings
        ) {
            if (uiState.settingsSection != SettingsSection.OVERVIEW) {
                viewModel.setSettingsSection(SettingsSection.OVERVIEW)
            } else {
                viewModel.closeSettings()
            }
        }

        BackHandler(
            enabled = uiState.isPlatterExpanded &&
                !uiState.isLyricsStageOpen &&
                !hasOverlayAboveNowPlaying
        ) {
            viewModel.closePlatter()
        }

        BackHandler(
            enabled = uiState.isPlatterExpanded &&
                uiState.isLyricsStageOpen &&
                !hasOverlayAboveNowPlaying
        ) {
            viewModel.closeLyricsStage()
        }

        // Every full-screen layer except Now Playing, which drives the room's depth itself
        // from its own drag progress so the two always move together.
        val hasOtherFullScreenOverlay = uiState.isSettingsOpen ||
            uiState.isLyricsStageOpen ||
            uiState.activeReadingBook != null ||
            uiState.selectedBookForDetail != null ||
            uiState.authorProfileState != null ||
            uiState.selectedBookShelfId != null ||
            uiState.isNotesNotebookOpen ||
            hasOverlayAboveNowPlaying
        // A playlist sheet stands in this window, over the room: the room is kept as one picture under it, its loops
        // stop, and a screen reader is not sent into it.
        val playlistSheetOpen = uiState.selectedTopChartPlaylistId != null
        val nowPlayingSheet = rememberNowPlayingSheetState(
            expanded = uiState.isPlatterExpanded,
            heroSuppressed = hasOtherFullScreenOverlay,
            onOpen = viewModel::openPlatter,
            onClose = viewModel::closePlatter
        )

        // When the screen was last touched, so building ahead (Now Playing) waits for a quiet moment.
        val lastTouchMs = remember { longArrayOf(SystemClock.uptimeMillis()) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Not painted under the opaque Now Playing sheet: nothing there is ever seen.
                .roomSurface(visibleBottomPx = { height -> nowPlayingSheet.roomVisibleBottomPx(height, this) })
                .nowPlayingSheetContainer(nowPlayingSheet)
                .pointerInput(Unit) {
                    // Only watches for touches; consumes nothing.
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            lastTouchMs[0] = SystemClock.uptimeMillis()
                        }
                    }
                }
        ) {
            val hasFullScreenOverlay = hasOtherFullScreenOverlay || uiState.isPlatterExpanded
            val shellScale by animateFloatAsState(
                targetValue = if (hasOtherFullScreenOverlay) 0.945f else 1f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 380f
                ),
                label = "shellOverlayDepthScale"
            )
            // Settings and the book reader are opaque: once one has fully arrived, the room under it
            // is not drawn at all (see the shell's layer below).
            val settingsVisibility = remember { MutableTransitionState(uiState.isSettingsOpen) }
            settingsVisibility.targetState = uiState.isSettingsOpen
            val readerVisibility = remember { MutableTransitionState(uiState.activeReadingBook != null) }
            readerVisibility.targetState = uiState.activeReadingBook != null
            val shellAlpha by animateFloatAsState(
                targetValue = if (hasOtherFullScreenOverlay) 0.78f else 1f,
                animationSpec = tween(220),
                label = "shellOverlayDepthAlpha"
            )
            val topChromeCollapseState = rememberTopChromeCollapseState()
            val isOnSearch = (uiState.activeRoom == ShabekiRoom.DOSTOY && uiState.dostoyTab == DostoyDestination.CATALOG) ||
                (uiState.activeRoom == ShabekiRoom.MUSIC && uiState.currentTab == MainDestination.SEARCH)
            val isViewingMusicLibrary = uiState.activeRoom == ShabekiRoom.MUSIC &&
                !isOnSearch &&
                uiState.currentTab == MainDestination.CRATE
            // Which screen the room shows, and whether the latest move went right (to a later tab, or
            // into the reading room) or left.
            val shellScreen = when {
                isOnSearch -> ShellScreen.SEARCH
                uiState.activeRoom == ShabekiRoom.DOSTOY ->
                    if (uiState.dostoyTab == DostoyDestination.SHELF) ShellScreen.SHELF else ShellScreen.DESK
                uiState.currentTab == MainDestination.CRATE -> ShellScreen.LIBRARY
                else -> ShellScreen.HOME
            }
            val shellOrder = (if (uiState.activeRoom == ShabekiRoom.DOSTOY) 10 else 0) + when (shellScreen) {
                ShellScreen.HOME -> 0
                ShellScreen.SEARCH -> 1
                ShellScreen.LIBRARY -> 2
                ShellScreen.DESK -> 0
                ShellScreen.SHELF -> 2
            }
            var shellForward by remember { mutableStateOf(true) }
            val lastShellOrder = remember { intArrayOf(shellOrder) }
            SideEffect {
                if (shellOrder != lastShellOrder[0]) {
                    shellForward = shellOrder > lastShellOrder[0]
                    lastShellOrder[0] = shellOrder
                }
            }
            LaunchedEffect(isViewingMusicLibrary) {
                if (!isViewingMusicLibrary) {
                    topChromeCollapseState.expandSmoothly()
                }
            }

            // Dual-room Shabeki shell: Masthead Switch -> Active Room Canvas -> MiniPlatterStrip -> BottomBar
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = minOf(shellScale, nowPlayingSheet.shellScale())
                        scaleX = scale
                        scaleY = scale
                        // While Now Playing is up or on its way, the room is kept as one finished
                        // picture: each frame of the slide then only moves, clips and fades that
                        // picture, instead of repainting every card, lamp and the grain behind the
                        // sheet. Under a fully open sheet it is not drawn at all, but stays ready for
                        // the way back down. The room dims as the sheet rises by the picture's own
                        // transparency over the room colour beneath it, which costs nothing extra.
                        // The same holds while Settings, the book reader or another full-screen overlay
                        // is over the room: it is one cached picture, shrunk back and dimmed, and once
                        // an opaque overlay has fully arrived it is not drawn at all.
                        val overlayCovers = (settingsVisibility.isIdle && settingsVisibility.currentState) ||
                            (readerVisibility.isIdle && readerVisibility.currentState)
                        val layered = nowPlayingSheet.roomLayered || shellAlpha < 1f || shellScale < 1f || playlistSheetOpen
                        compositingStrategy =
                            if (layered) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        alpha = when {
                            nowPlayingSheet.coversRoom || overlayCovers -> 0f
                            layered -> shellAlpha * (1f - nowPlayingSheet.roomDimAlpha())
                            else -> shellAlpha
                        }
                        // The room rounds off its corners as Now Playing slides over it, and is only
                        // drawn down to where the opaque sheet starts: below that is hidden anyway.
                        val corner = nowPlayingSheet.shellCornerRadius().toPx()
                        val bottom = nowPlayingSheet.roomWindowBottomPx(size.height, scale, this)
                        if (corner > 0.5f || bottom < size.height) {
                            shape = RoomWindowShape(bottom = bottom + corner, corner = corner)
                            clip = true
                        }
                    }
                    .nowPlayingShell(nowPlayingSheet)
                    .then(if (hasFullScreenOverlay || playlistSheetOpen) Modifier.clearAndSetSemantics {} else Modifier)
            ) {
                ShabekiMasthead(
                    activeRoom = uiState.activeRoom,
                    isAudioPlaying = playback.isPlaying,
                    activeAudioLabel = playback.currentTrack?.title,
                    onSelectRoom = viewModel::selectRoom,
                    onJumpToMusic = viewModel::openActiveDeck,
                    onOpenSettings = { viewModel.openSettings() },
                    isDarkSurface = colors.isDark,
                    onToggleSurface = viewModel::cycleSurfaceMode,
                    listenerProfile = uiState.listenerProfile,
                    onOpenListenerPass = null,
                    collapseState = topChromeCollapseState
                )

                // Once Now Playing covers the room, what loops on the screen beneath it (the crate's
                // page turns and tilt light, say) stops until the sheet comes down, instead of drawing
                // frames nobody sees under the sheet.
                val nowPlayingCoversRoom by remember { derivedStateOf { nowPlayingSheet.coversRoom } }
                // The same under any other full-screen page. It stops a moment after the page opened and
                // starts again a moment after it left, so neither happens while the page is still moving.
                var pageCoversRoom by remember { mutableStateOf(hasOtherFullScreenOverlay) }
                LaunchedEffect(hasOtherFullScreenOverlay) {
                    delay(600L)
                    pageCoversRoom = hasOtherFullScreenOverlay
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    // Read out here so Home's radio callback does not change with every UI update,
                    // which would rebuild Home even while it is out of sight.
                    val homeRadioStations = uiState.radioStations
                    // Every screen stays built after its first visit (Library and Search are built
                    // ahead of time while the app sits idle), so moving between them never rebuilds a
                    // screen mid-move and each keeps its place. Search is shared by both rooms.
                    KeptScreens(
                        current = shellScreen,
                        forward = { shellForward },
                        modifier = Modifier.fillMaxSize(),
                        prewarm = listOf(ShellScreen.LIBRARY, ShellScreen.SEARCH),
                        prewarmAllowed = { !hasFullScreenOverlay && !playlistSheetOpen },
                        covered = playlistSheetOpen || nowPlayingCoversRoom || pageCoversRoom
                    ) { screen ->
                    when (screen) {
                    ShellScreen.SEARCH -> {
                        val savedById = remember(savedBooks) { savedBooks.associateBy { it.id } }
                        UnifiedSearchScreen(
                            activeSearchScope = uiState.activeSearchScope,
                            onSelectSearchScope = viewModel::setSearchScope,
                            onOpenSourcesSettings = { viewModel.openSettings(SettingsSection.SOURCES) },
                            hotCatalog = uiState.hotCatalog,
                            activeTrackId = playback.currentTrack?.id,
                            isPlaying = playback.isPlaying,
                            resolvingHotTrackId = uiState.resolvingHotTrackId,
                            tastePreferences = uiState.tastePreferences,
                            resolveCoverResId = viewModel::resolveCoverResId,
                            onPlayHotTrack = { t, q -> viewModel.playHotTrack(t, q, openPlatterAfter = false) },
                            onOpenHotSeeAll = viewModel::openHotSeeAll,
                            // Music & Radio
                            discoverQuery = uiState.discoverQuery,
                            allTracks = uiState.allTracks,
                            ytmResults = uiState.ytmResults,
                            isSearchingYtm = uiState.isSearchingYtm,
                            searchSourceTab = uiState.searchSourceTab,
                            archiveOrgResults = uiState.archiveOrgResults,
                            isSearchingArchiveOrg = uiState.isSearchingArchiveOrg,
                            radioStations = uiState.radioStations,
                            radioBrowserResults = uiState.radioBrowserResults,
                            navidromeResults = uiState.navidromeResults,
                            isSearchingRadio = uiState.isSearchingRadio,
                            isSearchingNavidrome = uiState.isSearchingNavidrome,
                            radioSearchError = uiState.radioSearchError,
                            navidromeError = uiState.navidromeError,
                            navidromeConfigured = uiState.navidromeConfig.isConfigured && uiState.navidromeConfig.enabled,
                            favoriteIds = uiState.favoriteIds,
                            cachedVideoIds = uiState.cachedVideoIds,
                            downloadingVideoIds = uiState.downloadingVideoIds,
                            recentMusicSearches = uiState.recentMusicSearches,
                            onMusicQueryChange = viewModel::updateDiscoverQuery,
                            onSubmitMusicSearch = { viewModel.searchYouTubeMusic(recordHistory = true) },
                            onSelectQuickMusicQuery = { q -> viewModel.searchYouTubeMusic(q, recordHistory = true) },
                            onSelectSourceTab = viewModel::setSearchSourceTab,
                            onPlayLibraryTrack = { track, _ ->
                                viewModel.playTrack(
                                    track = track,
                                    queueContext = listOf(track),
                                    openPlatterAfter = false,
                                    searchQueryHint = uiState.discoverQuery
                                )
                            },
                            onPlayYtmTrack = { track ->
                                viewModel.playAndSaveYtmTrack(
                                    track = track,
                                    openPlatterAfter = false,
                                    searchQueryHint = uiState.discoverQuery
                                )
                            },
                            onSaveYtmTrack = viewModel::saveYtmTrackOnly,
                            onRemoveSavedYtmTrack = viewModel::removeSavedYtmTrack,
                            onPlayHiResTrack = { track, list ->
                                viewModel.playAndSaveHiResTrack(
                                    track = track,
                                    queueContext = list,
                                    openPlatterAfter = false,
                                    searchQueryHint = if (list.size <= 1) uiState.discoverQuery else null
                                )
                            },
                            onSaveHiResTrack = viewModel::saveHiResTrackOnly,
                            onRemoveSavedHiResTrack = viewModel::removeSavedHiResTrack,
                            onDownloadAlbum = { syncKey, tracks, label ->
                                viewModel.toggleOfflineCollection(syncKey, tracks, label)
                            },
                            onPlayRadioStation = { station ->
                                viewModel.playTrack(
                                    station,
                                    (uiState.radioStations + uiState.radioBrowserResults).distinctBy { it.id },
                                    openPlatterAfter = false
                                )
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToPlaylist = viewModel::requestAddToPlaylist,
                            onToggleOfflineYtm = viewModel::toggleOfflineYtmTrack,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onShareTrackCard = { t -> viewModel.shareTrackCard(context, t) },
                            onPlayWithVinylSides = { tracks ->
                                viewModel.playWithVinylSides(tracks)
                                viewModel.openPlatter()
                            },
                            onRemoveRecentMusicSearch = viewModel::removeRecentMusicSearch,
                            onClearRecentMusicSearches = viewModel::clearRecentMusicSearches,
                            // Books & Audiobooks
                            bookSearchQuery = uiState.bookSearchQuery,
                            bookSearchFilter = uiState.bookSearchFilter,
                            bookSearchLanguage = uiState.bookSearchLanguage,
                            modernBooks = remember(uiState.modernEssentialBooks, savedById) {
                                uiState.modernEssentialBooks.map { savedById[it.id] ?: it }
                            },
                            bookSearchResults = remember(uiState.bookSearchResults, savedById) {
                                uiState.bookSearchResults.map { savedById[it.id] ?: it }
                            },
                            modernSearchResults = remember(uiState.modernSearchResults, savedById) {
                                uiState.modernSearchResults.map { savedById[it.id] ?: it }
                            },
                            isSearchingBooks = uiState.isSearchingBooks,
                            bookSearchHasMore = uiState.bookSearchHasMore,
                            isLoadingMoreBooks = uiState.isLoadingMoreBooks,
                            bookSearchErrors = uiState.bookSearchErrors,
                            savedBooks = savedBooks,
                            savedBookIds = remember(savedBooks) { savedBooks.mapTo(HashSet()) { it.id } },
                            bookProgressMap = bookProgressMap,
                            offlineBookIds = offlineBookIds,
                            downloadingBookIds = downloadingBookIds,
                            measuredWpm = measuredWpm,
                            recentBookSearches = uiState.recentBookSearches,
                            onBookQueryChange = viewModel::updateBookSearchQuery,
                            onSelectBookFilter = viewModel::setBookSearchFilter,
                            onSelectBookLanguage = viewModel::setBookSearchLanguage,
                            onSubmitBookSearch = { viewModel.searchBooks(recordHistory = true) },
                            onLoadMoreBooks = viewModel::loadMoreBooks,
                            onSelectBookTopic = { q, filter -> viewModel.searchBooksQuickTopic(q, filter) },
                            onOpenBookDetail = viewModel::openBookDetail,
                            onToggleSaveBook = viewModel::toggleSaveBook,
                            onToggleOfflineBook = viewModel::toggleOfflineBook,
                            onRemoveRecentBookSearch = viewModel::removeRecentBookSearch,
                            onClearRecentBookSearches = viewModel::clearRecentBookSearches,
                            allowBackHandling = !hasFullScreenOverlay,
                            onStartRadio = { t -> viewModel.startRadio(t) },
                            onNotRecommended = viewModel::markNotRecommended
                        )
                    }
                    ShellScreen.DESK, ShellScreen.SHELF -> {
                                // Each of the reading room's screens is kept on its own, so the move
                                // between them is the same as everywhere else.
                                DostoyRoomShell(
                                    destination = if (screen == ShellScreen.SHELF) DostoyDestination.SHELF else DostoyDestination.DESK,
                                    modernBooks = uiState.modernEssentialBooks,
                                    featuredAudiobooks = uiState.featuredAudiobooks,
                                    featuredEbooks = uiState.featuredEbooks,
                                    isLoadingFeaturedBooks = uiState.isLoadingFeaturedBooks,
                                    bookSearchQuery = uiState.bookSearchQuery,
                                    bookSearchFilter = uiState.bookSearchFilter,
                                    bookSearchLanguage = uiState.bookSearchLanguage,
                                    bookSearchResults = uiState.bookSearchResults,
                                    modernSearchResults = uiState.modernSearchResults,
                                    isSearchingBooks = uiState.isSearchingBooks,
                                    bookSearchHasMore = uiState.bookSearchHasMore,
                                    isLoadingMoreBooks = uiState.isLoadingMoreBooks,
                                    bookSearchErrors = uiState.bookSearchErrors,
                                    savedBooks = savedBooks,
                                    bookProgressMap = bookProgressMap,
                                    offlineBookIds = offlineBookIds,
                                    downloadingBookIds = downloadingBookIds,
                                    measuredWpm = measuredWpm,
                                    tastePreferences = uiState.tastePreferences,
                                    hotCatalog = uiState.hotCatalog,
                                    activeSearchScope = uiState.activeSearchScope,
                                    activeTrackId = playback.currentTrack?.id,
                                    resolvingHotTrackId = uiState.resolvingHotTrackId,
                                    resolveCoverResId = viewModel::resolveCoverResId,
                                    onSelectDestination = viewModel::selectDostoyTab,
                                    onQueryChange = viewModel::updateBookSearchQuery,
                                    onSelectCatalogFilter = viewModel::setBookSearchFilter,
                                    onSelectCatalogLanguage = viewModel::setBookSearchLanguage,
                                    onSubmitBookSearch = { viewModel.searchBooks() },
                                    onLoadMoreBooks = viewModel::loadMoreBooks,
                                    onSelectQuickTopic = viewModel::searchBooksQuickTopic,
                                    onImportLocalBook = {
                                        importLocalBookLauncher.launch(
                                            arrayOf(
                                                "application/epub+zip",
                                                "application/x-epub+zip",
                                                "text/plain",
                                                "application/octet-stream"
                                            )
                                        )
                                    },
                                    onOpenBookDetail = viewModel::openBookDetail,
                                    onResumeBook = viewModel::resumeBook,
                                    onToggleSaveBook = viewModel::toggleSaveBook,
                                    onToggleOfflineBook = viewModel::toggleOfflineBook,
                                    onOpenSourcesSettings = { viewModel.openSettings(SettingsSection.SOURCES) },
                                    onSelectBookTasteChip = viewModel::selectBookTasteChip,
                                    onEditInterests = { viewModel.setTasteEditorVisible(true) },
                                    onSelectSearchScope = viewModel::setSearchScope,
                                    onPlayHotTrack = { t, q -> viewModel.playHotTrack(t, q, openPlatterAfter = false) },
                                    onOpenHotSeeAll = viewModel::openHotSeeAll,
                                    shelves = bookShelves,
                                    notesCount = allHighlights.size + allBookmarks.size,
                                    onOpenNotesNotebook = viewModel::openNotesNotebook,
                                    onOpenBookShelf = viewModel::openBookShelf,
                                    onCreateBookShelf = { name, note -> viewModel.createBookShelf(name, note) }
                                )
                    }
                    ShellScreen.HOME -> LoungeScreen(
                                playback = playback,
                                positionMsFlow = viewModel.playbackPositionMs,
                                crates = uiState.crates,
                                allTracks = uiState.allTracks,
                                logs = logs,
                                radioStations = uiState.radioStations,
                                featuredHiResTracks = uiState.featuredHiResTracks,
                                isLoadingFeaturedHiRes = uiState.isLoadingFeaturedHiRes,
                                hasAudioPermission = uiState.hasAudioPermission,
                                isDarkSurface = colors.isDark,
                                resolveCoverResId = viewModel::resolveCoverResId,
                                onToggleSurface = viewModel::cycleSurfaceMode,
                                onRequestAudioPermission = { permLauncher.launch(audioPermission) },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onOpenPlatter = viewModel::openPlatter,
                                onOpenSearch = { viewModel.selectTab(MainDestination.SEARCH) },
                                onOpenMoodSearch = viewModel::openMoodInSearch,
                                onOpenCrateSection = viewModel::openCrateWith,
                                onOpenLogbook = { viewModel.openSettings(SettingsSection.LOGBOOK) },
                                onPlayTrack = { track, list ->
                                    viewModel.playTrack(track, list, openPlatterAfter = false)
                                },
                                onPlayHiResTrack = { track, list ->
                                    viewModel.playAndSaveHiResTrack(track, list, openPlatterAfter = false)
                                },
                                onPlayRadioStation = { station ->
                                    viewModel.playTrack(station, homeRadioStations, openPlatterAfter = false)
                                },
                                onPlayCrate = { crate ->
                                    viewModel.playCrate(crate, 0, openPlatterAfter = true)
                                },
                                tastePreferences = uiState.tastePreferences,
                                hotCatalog = uiState.hotCatalog,
                                resolvingHotTrackId = uiState.resolvingHotTrackId,
                                onSelectMusicTasteChip = viewModel::selectMusicTasteChip,
                                onEditInterests = { viewModel.setTasteEditorVisible(true) },
                                onPlayHotTrack = { t, q -> viewModel.playHotTrack(t, q, openPlatterAfter = false) },
                                onOpenHotSeeAll = viewModel::openHotSeeAll,
                                onOpenTopChartPlaylist = viewModel::openTopChartPlaylist
                            )

                    ShellScreen.LIBRARY -> CrateScreen(
                            allowBackHandling = !hasFullScreenOverlay,
                            crates = uiState.crates,
                            allTracks = uiState.allTracks,
                            localTrackCount = uiState.localTrackCount,
                            ytmTrackCount = uiState.ytmTrackCount,
                            hiResTrackCount = uiState.hiResTrackCount,
                            logs = logs,
                            selectedCrateId = uiState.selectedCrateId,
                            crateFilter = uiState.crateFilter,
                            crateSort = uiState.crateSort,
                            crateViewMode = uiState.crateViewMode,
                            librarySearchQuery = uiState.librarySearchQuery,
                            activeTrackId = playback.currentTrack?.id,
                            isPlaying = playback.isPlaying,
                            hasAudioPermission = uiState.hasAudioPermission,
                            isDarkSurface = colors.isDark,
                            resolveCoverResId = viewModel::resolveCoverResId,
                            onToggleSurface = viewModel::cycleSurfaceMode,
                            onRequestAudioPermission = { permLauncher.launch(audioPermission) },
                            onSelectFilter = viewModel::setCrateFilter,
                            onSelectSort = viewModel::setCrateSort,
                            onCycleSort = viewModel::cycleCrateSort,
                            onSelectViewMode = viewModel::setCrateViewMode,
                            onUpdateLibraryQuery = viewModel::updateLibrarySearchQuery,
                            onSelectCrate = viewModel::selectCrate,
                            onLoadCrateOnPlatter = { crate ->
                                viewModel.playCrate(crate, 0, openPlatterAfter = true)
                            },
                            onPlayTrack = { track, list ->
                                viewModel.playTrack(track, list, openPlatterAfter = false)
                            },
                            onRemoveSavedYtmTrack = viewModel::removeSavedYtmTrack,
                            onRemoveSavedHiResTrack = viewModel::removeSavedHiResTrack,
                            onRescanLocal = viewModel::rescanLocalLibrary,
                            onOpenSearch = { viewModel.selectTab(MainDestination.SEARCH) },
                            favoriteIds = uiState.favoriteIds,
                            playlists = uiState.playlists,
                            cachedVideoIds = uiState.cachedVideoIds,
                            downloadingVideoIds = uiState.downloadingVideoIds,
                            playlistSyncProgress = uiState.playlistSyncProgress,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onRequestAddToPlaylist = viewModel::requestAddToPlaylist,
                            onToggleOfflineYtm = viewModel::toggleOfflineYtmTrack,
                            onToggleOfflineCollection = viewModel::toggleOfflineCollection,
                            onCreatePlaylist = { name, note -> viewModel.createPlaylist(name, note) },
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                            onMovePlaylistTrack = viewModel::movePlaylistTrack,
                            onPlayWithVinylSides = { tracks ->
                                viewModel.playWithVinylSides(tracks)
                                viewModel.openPlatter()
                            },
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onShareTrackCard = { t -> viewModel.shareTrackCard(context, t) },
                            onSharePlaylist = { pl -> viewModel.sharePlaylist(context, pl) },
                            onImportPlaylist = { viewModel.openImportPlaylistSheet() },
                            layoutMode = uiState.libraryLayoutMode,
                            quickHub = uiState.libraryQuickHub,
                            importBatchCount = uiState.importBatches.size,
                            resyncingPlaylistId = uiState.resyncingPlaylistId,
                            requestedPlaylistId = requestedPlaylistId,
                            onSelectLayoutMode = viewModel::setLibraryLayoutMode,
                            onSelectQuickHub = viewModel::selectLibraryQuickHub,
                            onOpenManageImports = viewModel::openManageImports,
                            onResyncPlaylist = viewModel::resyncImportedPlaylist,
                            onExportPlaylistCsv = { pl -> viewModel.exportPlaylistCsv(context, pl) },
                            onConsumeRequestedPlaylistId = { requestedPlaylistId = null },
                            collapseState = topChromeCollapseState,
                            onOpenAlbumDetail = { crate -> viewModel.openAlbumDetail(crate) },
                            onOpenArtistProfile = { name, browseId, seed ->
                                viewModel.openArtistProfile(name, browseId, seed)
                            }
                        )
                    }
                    }
                }

                // Classic full-width hairline ceramic mini-strip anchored directly above ShabekiBottomBar
                var lastActiveTrack by remember { mutableStateOf(playback.currentTrack) }
                LaunchedEffect(playback.currentTrack) {
                    playback.currentTrack?.let { lastActiveTrack = it }
                }
                AnimatedVisibility(
                    visible = playback.currentTrack != null,
                    enter = expandVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                    ) + slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f)
                    ) { it / 2 } + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(200)) +
                        slideOutVertically(tween(180)) { it / 2 } +
                        fadeOut(tween(150))
                ) {
                    CompositionLocalProvider(LocalScreenParked provides (nowPlayingCoversRoom || pageCoversRoom)) {
                        MiniPlatterStrip(
                            track = playback.currentTrack ?: lastActiveTrack,
                            isPlaying = playback.isPlaying,
                            isBuffering = playback.isBuffering,
                            durationMs = playback.durationMs,
                            positionMsFlow = viewModel.playbackPositionMs,
                            resolveCoverResId = viewModel::resolveCoverResId,
                            onOpenPlatter = viewModel::openActiveDeck,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipPrevious = viewModel::skipPrevious,
                            onSkipNext = viewModel::skipNext,
                            // Audiobooks open their own deck, so only music drags Now Playing up.
                            nowPlayingSheet = nowPlayingSheet.takeIf {
                                playback.currentTrack?.sourceType != SourceType.AUDIOBOOK ||
                                    uiState.activeAudiobook == null
                            }
                        )
                    }
                }

                val isImeVisible = WindowInsets.isImeVisible
                AnimatedVisibility(
                    visible = !(isOnSearch && isImeVisible),
                    enter = expandVertically(tween(160)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(90))
                ) {
                    ShabekiBottomBar(
                        selectedTab = uiState.currentTab,
                        onSelectTab = viewModel::selectTab,
                        activeRoom = uiState.activeRoom,
                        selectedDostoyTab = uiState.dostoyTab,
                        onSelectDostoyTab = viewModel::selectDostoyTab
                    )
                }
            }

            // Reading room overlays sit below Settings, Now Playing, Lyrics, Album/Artist, and Audiobook Deck
            // so tapping the ambient music pill inside BookReaderScreen opens Now Playing cleanly on top.

            // Cross-book Notes & Highlights Notebook
            AnimatedVisibility(
                visible = uiState.isNotesNotebookOpen,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                val notebookBooksById = remember(
                    savedBooks,
                    uiState.featuredEbooks,
                    uiState.featuredAudiobooks,
                    uiState.modernEssentialBooks,
                    uiState.bookSearchResults,
                    uiState.modernSearchResults,
                    bookShelves
                ) {
                    buildMap {
                        bookShelves.flatMap { it.books }.forEach { put(it.id, it) }
                        uiState.modernSearchResults.forEach { put(it.id, it) }
                        uiState.bookSearchResults.forEach { put(it.id, it) }
                        uiState.modernEssentialBooks.forEach { put(it.id, it) }
                        uiState.featuredAudiobooks.forEach { put(it.id, it) }
                        uiState.featuredEbooks.forEach { put(it.id, it) }
                        savedBooks.forEach { put(it.id, it) }
                    }
                }
                BackHandler(
                    enabled = uiState.isNotesNotebookOpen &&
                        uiState.selectedBookShelfId == null &&
                        uiState.authorProfileState == null &&
                        uiState.selectedBookForDetail == null &&
                        uiState.activeReadingBook == null &&
                        !hasOverlayAboveBookLayers
                ) { viewModel.dismissNotesNotebook() }
                Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                    NotesNotebookScreen(
                        highlights = allHighlights,
                        bookmarks = allBookmarks,
                        booksById = notebookBooksById,
                        onOpenHighlight = viewModel::openNotebookHighlight,
                        onOpenBookmark = viewModel::openNotebookBookmark,
                        onUpdateHighlightNote = viewModel::updateHighlightNote,
                        onUpdateHighlightColor = viewModel::updateHighlightColor,
                        onDeleteHighlight = { viewModel.deleteHighlight(it.id) },
                        onDeleteBookmark = viewModel::deleteBookmark,
                        onExportText = { text ->
                            pendingAllNotesExportText = text
                            exportAllNotesLauncher.launch("shabeki-notes.txt")
                        },
                        onBack = viewModel::dismissNotesNotebook
                    )
                }
            }

            // Custom Book Shelf Detail Page (already registers internal BackHandler)
            val activeBookShelf = uiState.selectedBookShelfId?.let { shelfId ->
                bookShelves.firstOrNull { it.id == shelfId }
            }
            AnimatedVisibility(
                visible = activeBookShelf != null,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                if (activeBookShelf != null) {
                    Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                        BookShelfDetailPage(
                            shelf = activeBookShelf,
                            onBack = viewModel::dismissBookShelf,
                            onOpenBook = viewModel::openBookDetail,
                            onRenameShelf = { name, note -> viewModel.renameBookShelf(activeBookShelf.id, name, note) },
                            onDeleteShelf = { viewModel.deleteBookShelf(activeBookShelf.id) },
                            onRemoveBook = { bookId -> viewModel.removeBookFromShelf(activeBookShelf.id, bookId) },
                            onMoveBook = { from, to -> viewModel.moveBookInShelf(activeBookShelf.id, from, to) }
                        )
                    }
                }
            }

            // Author Profile Overlay
            var lastAuthorProfileState by remember { mutableStateOf(uiState.authorProfileState) }
            if (uiState.authorProfileState != null) lastAuthorProfileState = uiState.authorProfileState
            AnimatedVisibility(
                visible = uiState.authorProfileState != null,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                val authorState = uiState.authorProfileState ?: lastAuthorProfileState
                if (authorState != null) {
                    BackHandler(
                        enabled = uiState.authorProfileState != null &&
                            uiState.selectedBookForDetail == null &&
                            uiState.activeReadingBook == null &&
                            !hasOverlayAboveBookLayers
                    ) { viewModel.dismissAuthorProfile() }
                    Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                        AuthorProfileScreen(
                            state = authorState,
                            onOpenBook = viewModel::openBookDetail,
                            onRetry = viewModel::retryAuthorProfile,
                            onBack = viewModel::dismissAuthorProfile
                        )
                    }
                }
            }

            // Book Detail Page (above AuthorProfile, BookShelfDetail, NotesNotebook)
            var lastBookForDetail by remember { mutableStateOf(uiState.selectedBookForDetail) }
            if (uiState.selectedBookForDetail != null) lastBookForDetail = uiState.selectedBookForDetail
            AnimatedVisibility(
                visible = uiState.selectedBookForDetail != null,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                val detailBook = uiState.selectedBookForDetail ?: lastBookForDetail
                if (detailBook != null) {
                    BackHandler(
                        enabled = uiState.selectedBookForDetail != null &&
                            uiState.activeReadingBook == null &&
                            !hasOverlayAboveBookLayers
                    ) { viewModel.dismissBookDetail() }
                    Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                        BookDetailPage(
                            book = detailBook,
                            progress = bookProgressMap[detailBook.id],
                            isSaved = savedBooks.any { it.id == detailBook.id },
                            isOffline = detailBook.id in offlineBookIds,
                            isDownloading = detailBook.id in downloadingBookIds,
                            isLoadingBook = uiState.isLoadingBookForDetail,
                            measuredWpm = measuredWpm,
                            onSelectEdition = { edition ->
                                viewModel.selectBookEdition(detailBook, edition)
                            },
                            onReadEbook = { book ->
                                viewModel.openEbookInReader(book)
                            },
                            onListenAudiobook = { book, chIdx, posMs ->
                                viewModel.listenToAudiobook(book, chIdx, posMs, openDeckAfter = true)
                            },
                            onOpenExternalSample = { book ->
                                val url = book.externalUrl
                                if (url.isNullOrBlank()) {
                                    viewModel.showStatusMessage("No preview link for '${book.title}'")
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure {
                                        viewModel.showStatusMessage("Could not open browser for preview")
                                    }
                                }
                            },
                            onAttachLocalEbook = { book ->
                                pendingAttachBook = book
                                attachBookEbookLauncher.launch(
                                    arrayOf(
                                        "application/epub+zip",
                                        "text/plain",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            onAttachLocalAudio = { book ->
                                pendingAttachBook = book
                                attachBookAudioLauncher.launch(arrayOf("audio/*"))
                            },
                            playlists = uiState.playlists,
                            pairedPlaylistId = uiState.bookMusicPairings[detailBook.id],
                            onToggleSave = viewModel::toggleSaveBook,
                            onToggleOffline = viewModel::toggleOfflineBook,
                            onToggleFinished = viewModel::setBookFinished,
                            onPairPlaylist = { plId -> viewModel.setBookPlaylistPairing(detailBook.id, plId) },
                            onShareBookCard = {
                                viewModel.shareBookCard(context, detailBook, bookProgressMap[detailBook.id])
                            },
                            onOpenAuthor = { author -> viewModel.openAuthorProfile(author, detailBook) },
                            onOpenShelfPicker = viewModel::openBookShelfPicker,
                            onBack = viewModel::dismissBookDetail
                        )
                    }
                }
            }

            // Full-screen Editorial E-Book Reader (Shabeki music stays playing undisturbed!)
            AnimatedVisibility(
                visibleState = readerVisibility,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                val readingBook = uiState.activeReadingBook
                if (readingBook != null) {
                    BackHandler(
                        enabled = !hasOverlayAboveBookLayers
                    ) { viewModel.closeEbookReader() }
                    val ambientTrack = playback.currentTrack?.takeIf { it.sourceType != SourceType.AUDIOBOOK }
                    BookReaderScreen(
                        book = readingBook,
                        chapters = uiState.activeReaderChapters,
                        position = ReadingPosition(
                            uiState.activeReaderChapterIndex,
                            uiState.activeReaderScrollOffset,
                            uiState.activeReaderCharOffset
                        ),
                        isLoadingContent = uiState.isLoadingBookContent,
                        errorMessage = uiState.readerError,
                        readerTheme = readerTheme,
                        fontSizeSp = readerFontSizeSp,
                        bookmarks = activeBookBookmarks,
                        highlights = activeBookHighlights,
                        measuredWpm = measuredWpm,
                        isBookFinished = bookProgressMap[readingBook.id]?.isFinished == true,
                        dictionaryWord = uiState.dictionaryWord,
                        dictionaryResult = uiState.dictionaryResult,
                        isLoadingDictionary = uiState.isLoadingDictionary,
                        readAloudState = readAloudState,
                        sleepTimerOption = sleepTimerOption,
                        sleepRemainingSec = sleepRemainingSec,
                        ambientMusicTrack = ambientTrack,
                        isAmbientMusicPlaying = playback.isPlaying && ambientTrack != null,
                        showCoverTitlePage = uiState.showCoverTitlePage,
                        onDismissCoverTitlePage = viewModel::dismissCoverTitlePage,
                        onToggleBookFinished = { finished -> viewModel.setBookFinished(readingBook, finished) },
                        onRecordReadingSeconds = viewModel::recordActiveReadingSeconds,
                        prefs = readerPrefs,
                        onChangePosition = viewModel::saveReaderProgress,
                        onChangePrefs = viewModel::setReaderPrefs,
                        onToggleBookmark = { chIdx, offset, chTitle, excerpt, exists ->
                            viewModel.toggleBookBookmark(
                                bookId = readingBook.id,
                                chapterIndex = chIdx,
                                scrollOffset = offset,
                                chapterTitle = chTitle,
                                excerpt = excerpt,
                                exists = exists
                            )
                        },
                        onSaveHighlight = viewModel::saveHighlight,
                        onUpdateHighlight = viewModel::updateHighlight,
                        onDeleteHighlight = viewModel::deleteHighlight,
                        onExportNotes = {
                            val slug = readingBook.title
                                .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                                .trim('_')
                                .ifBlank { "book" }
                            exportNotesLauncher.launch("${slug}-notes.txt")
                        },
                        onLookupWord = viewModel::lookupDictionaryWord,
                        onDismissDictionary = viewModel::dismissDictionaryLookup,
                        onStartReadAloud = viewModel::startReadAloudFromPage,
                        onToggleReadAloud = viewModel::toggleReadAloudPlayPause,
                        onPrevSentence = viewModel::previousReadAloudSentence,
                        onNextSentence = viewModel::nextReadAloudSentence,
                        onChangeReadAloudSpeed = viewModel::setReadAloudSpeed,
                        onStopReadAloud = viewModel::stopReadAloud,
                        onSelectSleepTimer = viewModel::setSleepTimer,
                        onRecordReadingPace = viewModel::recordReadingPaceSample,
                        onResetReadingPace = viewModel::resetMeasuredReadingPace,
                        onCopyMessage = viewModel::showStatusMessage,
                        onSelectReaderTheme = viewModel::setReaderTheme,
                        onChangeFontSize = viewModel::changeReaderFontSize,
                        onRetryLoad = { viewModel.openEbookInReader(readingBook) },
                        onToggleAmbientMusic = viewModel::togglePlayPause,
                        onSkipNextAmbientMusic = viewModel::skipNext,
                        onOpenMusicPlatter = viewModel::openPlatter,
                        onCloseReader = viewModel::closeEbookReader,
                        onBottomBarHeightChanged = { readerBarHeightPx = it }
                    )
                }
                }
            }

            // Unified Settings Overlay (Backup, Acoustics, Reader Defaults, Downloads, Logbook, About)
            AnimatedVisibility(
                visibleState = settingsVisibility,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                SettingsScreen(
                    section = uiState.settingsSection,
                    acoustics = acoustics,
                    presets = appContainer.acousticsEngine.presets.keys.toList(),
                    logs = logs,
                    surfaceMode = surfaceMode,
                    totalLibraryCount = uiState.allTracks.size,
                    localCount = uiState.localTrackCount,
                    ytmCount = uiState.ytmTrackCount,
                    hiResCount = uiState.hiResTrackCount,
                    hasAudioPermission = uiState.hasAudioPermission,
                    cacheSummary = uiState.cacheSummary,
                    cachedTracks = uiState.cachedTracks,
                    cachedBooksBytes = uiState.cachedBooksBytes,
                    playlistCount = uiState.playlists.size,
                    favoriteCount = uiState.favoriteIds.size,
                    crossfadeSeconds = uiState.crossfadeSeconds,
                    sleepTimerOption = sleepTimerOption,
                    sleepRemainingSec = sleepRemainingSec,
                    readerTheme = readerTheme,
                    readerFontSizeSp = readerFontSizeSp,
                    measuredWpm = measuredWpm,
                    dailyReadingStats = dailyReadingStats,
                    audiobookSpeed = audiobookSpeed,
                    savedBookCount = savedBooks.size,
                    opdsFeeds = uiState.opdsFeeds,
                    navidromeConfig = uiState.navidromeConfig,
                    navidromeStatusMessage = uiState.navidromeStatusMessage,
                    streamCacheLimitMb = uiState.streamCacheLimitMb,
                    streamCacheUsedBytes = uiState.streamCacheUsedBytes,
                    onSelectSection = viewModel::setSettingsSection,
                    onClose = viewModel::closeSettings,
                    onSelectSurfaceMode = viewModel::setSurfaceMode,
                    onToggleEq = viewModel::setEqEnabled,
                    onToggleUsbBitPerfect = viewModel::setUsbBitPerfectEnabled,
                    onSelectReplayGainMode = viewModel::setReplayGainMode,
                    onBandLevelChange = viewModel::setBandLevel,
                    onApplyPreset = viewModel::applyEqPreset,
                    onBassBoostChange = viewModel::setBassBoost,
                    onSpeedAndPitchChange = viewModel::setSpeedAndPitch,
                    onRefreshDevices = viewModel::refreshAudioDevices,
                    onCrossfadeChange = viewModel::setCrossfadeSeconds,
                    onSetSleepTimer = viewModel::setSleepTimer,
                    onUpdateLogNote = viewModel::updateLogNote,
                    onRescanLocal = viewModel::rescanLocalLibrary,
                    onRemoveCachedTrack = viewModel::removeCachedYtmTrack,
                    onClearYtmCache = viewModel::clearYtmCache,
                    onClearBookCache = viewModel::clearBookCache,
                    onSetStreamCacheLimitMb = viewModel::setStreamCacheLimitMb,
                    onClearStreamCache = viewModel::clearStreamCache,
                    onAddOpdsFeed = viewModel::addOpdsFeed,
                    onToggleOpdsFeed = viewModel::toggleOpdsFeed,
                    onRemoveOpdsFeed = viewModel::removeOpdsFeed,
                    onSaveNavidrome = viewModel::saveNavidromeConfig,
                    onTestNavidrome = viewModel::testNavidromeConnection,
                    onExportBackup = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportBackupLauncher.launch("shabeki-backup-$stamp.json")
                    },
                    onImportBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/*"))
                    },
                    onSelectReaderTheme = viewModel::setReaderTheme,
                    onChangeReaderFontSize = viewModel::changeReaderFontSize,
                    onResetReadingPace = viewModel::resetMeasuredReadingPace,
                    onSelectAudiobookSpeed = viewModel::setAudiobookSpeed,
                    savedBooks = savedBooks,
                    bookProgressMap = bookProgressMap,
                    selectedLedgerMonth = uiState.selectedLedgerMonth,
                    scrobbleConfig = uiState.scrobbleConfig,
                    scrobbleStatusMessage = uiState.scrobbleStatusMessage,
                    pendingScrobbleCount = uiState.pendingScrobbleCount,
                    onVinylCrackleChange = viewModel::setVinylCrackle,
                    onSaveScrobble = viewModel::saveScrobbleConfig,
                    onTestScrobble = viewModel::testScrobbleConnection,
                    onFlushScrobbles = viewModel::flushPendingScrobbles,
                    onShiftLedgerMonth = viewModel::shiftLedgerMonth,
                    ledgerMonthLogs = viewModel.ledgerMonthLogs,
                    ledgerTracks = uiState.allTracks,
                    resolveCoverResId = viewModel::resolveCoverResId,
                    coverSeed = viewModel::coverSeedColor,
                    onShareMonth = { record, reading -> viewModel.shareMonthRecord(context, record, reading) },
                    recordSession = uiState.recordSession,
                    playingTrack = playback.currentTrack,
                    isAudioBuffering = playback.isBuffering,
                    onPlayFromRecord = viewModel::playFromRecord,
                    onTogglePlayback = viewModel::togglePlayPause,
                    wifiOnlyDownloads = uiState.wifiOnlyDownloads,
                    crashReportSummary = uiState.crashReportSummary,
                    onToggleWifiOnlyDownloads = viewModel::setWifiOnlyDownloads,
                    onClearAllCaches = viewModel::clearAllCaches,
                    onShareCrashReport = { viewModel.shareLastCrashReport(context) },
                    onClearCrashReport = { viewModel.clearLastCrashReport(context) },
                    onReplayWelcome = viewModel::replayWelcomeOnboarding,
                    tasteCount = uiState.tastePreferences.selectedIds.size,
                    onEditInterests = {
                        viewModel.closeSettings()
                        viewModel.setTasteEditorVisible(true)
                    },
                    appUpdate = uiState.appUpdate,
                    onCheckForUpdates = viewModel::checkForAppUpdate,
                    onOpenUpdateSheet = viewModel::openAppUpdateSheet,
                    listenerProfile = uiState.listenerProfile,
                    audioGearProfiles = uiState.audioGearProfiles,
                    isAudioPlaying = playback.isPlaying,
                    isVoiceClarityAutoActive = uiState.isVoiceClarityAutoActive,
                    onOpenListenerPassEditor = {
                        pendingPassAvatarUri = null
                        pendingPassRemoveAvatar = false
                        showListenerPassSheet = true
                    },
                    onToggleGuestMode = viewModel::setGuestModePauseHistory,
                    onSaveGearProfile = viewModel::saveAudioGearProfile,
                    onApplyGearProfile = viewModel::applyAudioGearProfile,
                    onToggleGearAutoApply = viewModel::toggleAudioGearAutoApply,
                    onDeleteGearProfile = viewModel::deleteAudioGearProfile,
                    onLaunchAutoEqPicker = {
                        importAutoEqLauncher.launch(arrayOf("text/plain", "text/*"))
                    },
                    onClearAutoEq = viewModel::clearAutoEq,
                    sampleEqResponseDb = { freqs ->
                        appContainer.acousticsEngine.parametricEqProcessor.sampleFrequencyResponseDb(freqs)
                    },
                    onSetCrossfeed = viewModel::setCrossfeed,
                    onSetVoiceClarity = viewModel::setVoiceClarity,
                    onSetStage3DEnabled = viewModel::setStage3DEnabled,
                    onSelectStage3DPreset = viewModel::selectStage3DPreset,
                    onSelectStage3DWallMaterial = viewModel::setStage3DWallMaterial,
                    onUpdateStage3DParams = viewModel::updateStage3DParams,
                    onSetMonoBass = viewModel::setMonoBass,
                    onSetTapeWarmth = viewModel::setTapeWarmth,
                    onSetEightD = viewModel::setEightD,
                    onSetSurround3D = viewModel::setSurround3D,
                    onSetLoudnessBoostDb = viewModel::setLoudnessBoostDb,
                    onCompareOriginal = viewModel::setCompareOriginal,
                    liveLyricsPillEnabled = uiState.liveLyricsPillEnabled,
                    floatingLyricsEnabled = uiState.floatingLyricsEnabled,
                    hasOverlayPermission = hasOverlayPermission,
                    canPostPromotedNotifications = canPostPromotedNotifications && hasPostNotificationPermission,
                    onToggleLiveLyricsPill = handleToggleLiveLyricsPill,
                    onToggleFloatingLyrics = handleToggleFloatingLyrics
                )
                }
            }

            // Now Playing sheet. It rises out of the mini player and follows the finger both
            // ways. Once built it stays built between opens, parked out of sight (its per-frame
            // animations wait meanwhile, the lyric stage's playhead included), so opens don't spend
            // their first frames building the whole screen.
            val reduceMotion = rememberReduceMotion()
            val isPlatterExpanded = uiState.isPlatterExpanded
            val isNowPlayingVisible by remember(isPlatterExpanded) {
                derivedStateOf { isPlatterExpanded || nowPlayingSheet.progress > 0f }
            }
            var nowPlayingBuilt by remember { mutableStateOf(false) }
            // It is built ahead of the first open too: once a record is loaded and the screen has been
            // left alone for a moment, the deck is built parked, so even the first open slides up a
            // finished screen instead of building it under the finger (a few hundred ms right after an
            // install, while nothing is compiled yet).
            val hasTrack = playback.currentTrack != null
            LaunchedEffect(hasTrack) {
                if (!hasTrack) return@LaunchedEffect
                while (!nowPlayingBuilt) {
                    delay(400)
                    val idleMs = SystemClock.uptimeMillis() - lastTouchMs[0]
                    if (idleMs > 1_200L && nowPlayingSheet.progress == 0f && !nowPlayingSheet.isDragging) {
                        nowPlayingBuilt = true
                    }
                }
            }
            // The player connects once Now Playing has risen, not in the tap that opens it: on a cold
            // start the connection builds the playback service on the main thread, which used to hold
            // up the first rising frame by about 55 ms.
            val nowPlayingRisen by remember { derivedStateOf { nowPlayingSheet.coversRoom } }
            LaunchedEffect(nowPlayingRisen) {
                if (nowPlayingRisen) viewModel.connectPlayer()
            }
            val keepNowPlayingBuilt = nowPlayingBuilt && hasTrack
            // With the deck kept, opening it is not read here, so an open doesn't recompose this screen.
            if (keepNowPlayingBuilt || isNowPlayingVisible) NowPlayingSheetHost(
                state = nowPlayingSheet,
                nestedScrollEnabled = uiState.deckMode != PlatterDeckMode.LYRICS,
                parked = { !isNowPlayingVisible }
            ) {
                SideEffect { nowPlayingBuilt = true }
                val activeTrack = playback.currentTrack
                SideEffect { nowPlayingSheet.noteDeckTrack(activeTrack?.id) }
                val activeCacheKey = activeTrack?.offlineCacheKey
                PlatterScreen(
                    playback = playback,
                    deckMode = uiState.deckMode,
                    lyrics = uiState.lyrics,
                    lyricOffsetMs = uiState.lyricOffsetMs,
                    speedMultiplier = acoustics.speedMultiplier,
                    isDarkSurface = colors.isDark,
                    albumSeedColor = uiState.albumSeedColor,
                    statusBanner = uiState.statusBanner,
                    resolveCoverResId = viewModel::resolveCoverResId,
                    onToggleSurface = viewModel::cycleSurfaceMode,
                    onToggleDeckMode = viewModel::toggleDeckMode,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekToMs = viewModel::seekTo,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSkipNext = viewModel::skipNext,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onToggleRepeatOne = viewModel::toggleRepeatOne,
                    onOpenCrates = { viewModel.openCrateWith(CrateFilter.ALL, CrateViewMode.SONGS) },
                    onOpenAcoustics = viewModel::openAcousticsInSettings,
                    onOpenLinerNotes = { viewModel.setLinerNotesVisible(true, initialTab = 0) },
                    onDismissBanner = viewModel::dismissBanner,
                    onClosePlatter = viewModel::closePlatter,
                    positionMsFlow = viewModel.playbackPositionMs,
                    isFavorite = activeTrack != null && activeTrack.id in uiState.favoriteIds,
                    isCachedOffline = activeCacheKey != null && activeCacheKey in uiState.cachedVideoIds,
                    isDownloadingOffline = activeCacheKey != null && activeCacheKey in uiState.downloadingVideoIds,
                    sleepTimerOption = sleepTimerOption,
                    sleepRemainingSec = sleepRemainingSec,
                    onSetSleepTimer = viewModel::setSleepTimer,
                    onSetPlaybackSpeed = { sp -> viewModel.setSpeedAndPitch(sp, acoustics.pitchMultiplier) },
                    onOpenLyrics = viewModel::openLyricsStage,
                    onOpenQueue = { viewModel.setLinerNotesVisible(true, initialTab = 2) },
                    onToggleFavorite = { activeTrack?.id?.let(viewModel::toggleFavorite) },
                    onAddToPlaylist = { activeTrack?.let(viewModel::requestAddToPlaylist) },
                    onToggleOffline = activeTrack?.takeIf { it.offlineCacheKey != null && it.sourceType != SourceType.RADIO }?.let { t ->
                        { viewModel.toggleOfflineYtmTrack(t) }
                    },
                    onShareTrackCard = activeTrack?.let { t -> { viewModel.shareTrackCard(context, t) } },
                    onStartRadio = activeTrack?.let { t -> { viewModel.startRadio(t) } },
                    onNotRecommended = activeTrack?.let { t -> { viewModel.markNotRecommended(t) } },
                    onSelectDeckMode = viewModel::setDeckMode,
                    albumBackdropPalette = uiState.albumBackdropPalette,
                    lyricsSynced = uiState.lyricsSynced,
                    isLoadingLyrics = uiState.isLoadingLyrics,
                    lyricsSourceLabel = uiState.lyricsSourceLabel,
                    romanizationEnabled = uiState.lyricsRomanizationEnabled,
                    smoothMotion = !reduceMotion && uiState.lyricsMotionStyle == LyricsMotionStyle.SMOOTH,
                    onToggleRomanization = viewModel::setLyricsRomanizationEnabled,
                    onRefreshLyrics = viewModel::refreshActiveLyrics,
                    surround3DActive = acoustics.surround3D.isActive && !acoustics.usbBitPerfectActive,
                    onToggleSurround3D = viewModel::toggleSurround3D,
                    onOpenArtist = { artistName, artistBrowseId ->
                        viewModel.openArtistProfile(artistName, artistBrowseId, activeTrack)
                    },
                    onOpenAlbum = { seedTrack ->
                        viewModel.openAlbumDetail(seedTrack)
                    }
                )
            }

            // The mini player's obi band, rising to become the deck's obi under the flying cover.
            NowPlayingObiOverlay(state = nowPlayingSheet)

            // The cover that flies between the mini player and the Now Playing deck.
            NowPlayingHeroOverlay(
                state = nowPlayingSheet,
                track = playback.currentTrack,
                resolveCoverResId = viewModel::resolveCoverResId
            )

            // Fullscreen Karaoke Lyrics Stage (above Now Playing)
            AnimatedVisibility(
                visible = uiState.isPlatterExpanded && uiState.isLyricsStageOpen,
                enter = if (reduceMotion) {
                    fadeIn(tween(140))
                } else {
                    slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(220))
                },
                exit = if (reduceMotion) {
                    fadeOut(tween(110))
                } else {
                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(180))
                }
            ) {
                val activeTrack = playback.currentTrack
                LyricsStageScreen(
                    playback = playback,
                    lyrics = uiState.lyrics,
                    lyricsSynced = uiState.lyricsSynced,
                    lyricsSourceLabel = uiState.lyricsSourceLabel,
                    isLoadingLyrics = uiState.isLoadingLyrics,
                    lyricOffsetMs = uiState.lyricOffsetMs,
                    motionStyle = uiState.lyricsMotionStyle,
                    albumSeedColor = uiState.albumSeedColor,
                    positionMsFlow = viewModel.playbackPositionMs,
                    resolveCoverResId = viewModel::resolveCoverResId,
                    onSelectMotionStyle = viewModel::setLyricsMotionStyle,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekToMs = viewModel::seekTo,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSkipNext = viewModel::skipNext,
                    onNudgeLyrics = viewModel::nudgeLyrics,
                    onResetLyricOffset = viewModel::resetLyricOffset,
                    onRefreshLyrics = viewModel::refreshActiveLyrics,
                    onSaveEditedLyrics = viewModel::saveEditedLyrics,
                    onResetEditedLyrics = viewModel::resetEditedLyrics,
                    onShareLyricLines = activeTrack?.let { t ->
                        { lines -> viewModel.shareLyricQuoteCard(context, t, lines) }
                    },
                    floatingLyricsEnabled = uiState.floatingLyricsEnabled && hasOverlayPermission,
                    onToggleFloatingLyrics = handleToggleFloatingLyrics,
                    autoSyncStatus = uiState.autoSyncStatus,
                    onAutoSync = viewModel::autoSyncActiveLyrics,
                    // The old focus poster is retired: the lyric card in Now Playing is the focus view now,
                    // so the page always opens as its scrolling stage and offers no poster layout.
                    isFocusMode = false,
                    romanizationEnabled = uiState.lyricsRomanizationEnabled,
                    albumBackdropPalette = uiState.albumBackdropPalette,
                    isFavorite = activeTrack != null && activeTrack.id in uiState.favoriteIds,
                    onToggleRomanization = viewModel::setLyricsRomanizationEnabled,
                    onToggleFavorite = activeTrack?.id?.let { id -> { viewModel.toggleFavorite(id) } },
                    onClose = viewModel::closeLyricsStage
                )
            }

            // Album Detail & Artist Profile (above Now Playing & Settings so tapping from Platter opens on top)
            var lastAlbumDetailState by remember { mutableStateOf(uiState.albumDetailState) }
            if (uiState.albumDetailState != null) lastAlbumDetailState = uiState.albumDetailState
            AnimatedVisibility(
                visible = uiState.albumDetailState != null,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                val albumState = uiState.albumDetailState ?: lastAlbumDetailState
                if (albumState != null) {
                    BackHandler(
                        enabled = uiState.albumDetailState != null &&
                            !uiState.isAudiobookDeckExpanded &&
                            !uiState.showWelcomeOnboarding
                    ) { viewModel.dismissAlbumDetail() }
                    Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                        AlbumDetailScreen(
                            state = albumState,
                            activeTrackId = playback.currentTrack?.id,
                            isPlaying = playback.isPlaying,
                            favoriteIds = uiState.favoriteIds,
                            cachedVideoIds = uiState.cachedVideoIds,
                            downloadingVideoIds = uiState.downloadingVideoIds,
                            resolveCoverResId = viewModel::resolveCoverResId,
                            onBack = viewModel::dismissAlbumDetail,
                            onPlayAll = { tracks ->
                                tracks.firstOrNull()?.let { viewModel.playTrack(it, tracks, openPlatterAfter = false) }
                            },
                            onShuffleAll = { tracks ->
                                val shuffled = tracks.shuffled()
                                shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled, openPlatterAfter = false) }
                            },
                            onPlayTrack = { track, queue ->
                                viewModel.playTrack(track, queue, openPlatterAfter = false)
                            },
                            onOpenArtist = { artistName, artistBrowseId ->
                                viewModel.openArtistProfile(artistName, artistBrowseId, albumState.tracks.firstOrNull())
                            },
                            onRetry = viewModel::retryAlbumDetail,
                            onPlayInHalves = { tracks -> viewModel.playWithVinylSides(tracks) },
                            onSaveAlbumOffline = { tracks ->
                                viewModel.toggleOfflineCollection("album_${albumState.key}", tracks, albumState.title)
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddTrackToPlaylist = viewModel::requestAddToPlaylist,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onToggleTrackOffline = viewModel::toggleOfflineYtmTrack,
                            onShareTrackCard = { t -> viewModel.shareTrackCard(context, t) },
                            onStartRadio = { t -> viewModel.startRadio(t, openPlatterAfter = false) }
                        )
                    }
                }
            }

            var lastArtistProfileState by remember { mutableStateOf(uiState.artistProfileState) }
            if (uiState.artistProfileState != null) lastArtistProfileState = uiState.artistProfileState
            AnimatedVisibility(
                visible = uiState.artistProfileState != null,
                enter = EnterTransition.None,
                exit = ExitTransition.None
            ) {
                val artistState = uiState.artistProfileState ?: lastArtistProfileState
                if (artistState != null) {
                    BackHandler(
                        enabled = uiState.artistProfileState != null &&
                            !uiState.isAudiobookDeckExpanded &&
                            !uiState.showWelcomeOnboarding
                    ) { viewModel.dismissArtistProfile() }
                    Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                        ArtistProfileScreen(
                            state = artistState,
                            activeTrackId = playback.currentTrack?.id,
                            isPlaying = playback.isPlaying,
                            favoriteIds = uiState.favoriteIds,
                            cachedVideoIds = uiState.cachedVideoIds,
                            downloadingVideoIds = uiState.downloadingVideoIds,
                            resolveCoverResId = viewModel::resolveCoverResId,
                            onBack = viewModel::dismissArtistProfile,
                            onPlayAll = { tracks ->
                                tracks.firstOrNull()?.let { viewModel.playTrack(it, tracks, openPlatterAfter = false) }
                            },
                            onShuffleAll = { tracks ->
                                val shuffled = tracks.shuffled()
                                shuffled.firstOrNull()?.let { viewModel.playTrack(it, shuffled, openPlatterAfter = false) }
                            },
                            onPlayTrack = { track, queue ->
                                viewModel.playTrack(track, queue, openPlatterAfter = false)
                            },
                            onOpenAlbum = { summary -> viewModel.openAlbumDetail(summary) },
                            onOpenArtist = { related -> viewModel.openArtistProfile(related.name, related.browseId) },
                            onRetry = viewModel::retryArtistProfile,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddTrackToPlaylist = viewModel::requestAddToPlaylist,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onToggleTrackOffline = viewModel::toggleOfflineYtmTrack,
                            onShareTrackCard = { t -> viewModel.shareTrackCard(context, t) },
                            onStartRadio = { t -> viewModel.startRadio(t, openPlatterAfter = false) },
                            bottomContentPadding = if (playback.currentTrack != null || !uiState.statusBanner.isNullOrBlank()) {
                                88.dp
                            } else {
                                32.dp
                            }
                        )
                    }
                }
            }

            // Full-screen Audiobook Chapter Player Deck
            AnimatedVisibility(
                visible = uiState.isAudiobookDeckExpanded && uiState.activeAudiobook != null,
                enter = slideInVertically(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f)
                ) { it } + fadeIn(tween(220)),
                exit = slideOutVertically(
                    animationSpec = tween(240)
                ) { it } + fadeOut(tween(180))
            ) {
                val activeBook = uiState.activeAudiobook
                if (activeBook != null) {
                    BackHandler(enabled = !uiState.showWelcomeOnboarding) { viewModel.closeAudiobookDeck() }
                    val sleepTimerOpt by viewModel.sleepTimerOption.collectAsStateWithLifecycle()
                    val sleepRemSec by viewModel.sleepRemainingSec.collectAsStateWithLifecycle()
                    AudiobookDeckSheet(
                        book = activeBook,
                        playback = playback,
                        positionMs = 0L,
                        positionMsFlow = viewModel.playbackPositionMs,
                        audiobookSpeed = audiobookSpeed,
                        sleepTimerOption = sleepTimerOpt,
                        sleepRemainingSec = sleepRemSec,
                        isOffline = activeBook.id in offlineBookIds,
                        isDownloading = activeBook.id in downloadingBookIds,
                        bookmarks = activeBookBookmarks,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekToMs = viewModel::seekTo,
                        onSeekRelativeMs = viewModel::seekAudiobookRelative,
                        onSkipPreviousChapter = viewModel::skipPrevious,
                        onSkipNextChapter = viewModel::skipNext,
                        onSelectChapter = viewModel::selectAudiobookChapter,
                        onSelectSpeed = viewModel::setAudiobookSpeed,
                        onSelectSleepTimer = viewModel::setSleepTimer,
                        onToggleOffline = { viewModel.toggleOfflineBook(activeBook) },
                        onToggleBookmark = { chIdx, offsetSec, chTitle, excerpt, exists ->
                            viewModel.toggleBookBookmark(
                                bookId = activeBook.id,
                                chapterIndex = chIdx,
                                scrollOffset = offsetSec,
                                chapterTitle = chTitle,
                                excerpt = excerpt,
                                exists = exists
                            )
                        },
                        onJumpToBookmark = { chIdx, posMs ->
                            viewModel.listenToAudiobook(
                                book = activeBook,
                                chapterIndex = chIdx,
                                positionMs = posMs,
                                openDeckAfter = true
                            )
                        },
                        onClose = viewModel::closeAudiobookDeck,
                        voiceClarityConfig = acoustics.voiceClarity,
                        isVoiceClarityAutoActive = uiState.isVoiceClarityAutoActive,
                        onToggleVoiceClarity = {
                            viewModel.setVoiceClarity(
                                acoustics.voiceClarity.copy(enabled = !acoustics.voiceClarity.enabled)
                            )
                        },
                        onOpenAcoustics = viewModel::openAcousticsInSettings
                    )
                }
            }

            if (uiState.showLinerNotesSheet) {
                val activeTrack = playback.currentTrack
                val activeCacheKey = activeTrack?.offlineCacheKey
                LinerNotesSheet(
                    track = activeTrack,
                    lyrics = uiState.lyrics,
                    lyricsSynced = uiState.lyricsSynced,
                    lyricsSourceLabel = uiState.lyricsSourceLabel,
                    isLoadingLyrics = uiState.isLoadingLyrics,
                    positionMs = playback.positionMs,
                    lyricOffsetMs = uiState.lyricOffsetMs,
                    queue = playback.queue,
                    initialTab = uiState.linerNotesTab,
                    shuffleEnabled = playback.shuffleEnabled,
                    repeatMode = playback.repeatMode,
                    repeatOne = playback.repeatOne,
                    isCachedOffline = activeCacheKey != null && activeCacheKey in uiState.cachedVideoIds,
                    isDownloadingOffline = activeCacheKey != null && activeCacheKey in uiState.downloadingVideoIds,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onToggleRepeatOne = viewModel::toggleRepeatOne,
                    onAddToPlaylist = activeTrack?.let { t -> { viewModel.requestAddToPlaylist(t) } },
                    onToggleOffline = activeTrack?.takeIf { it.offlineCacheKey != null && it.sourceType != SourceType.RADIO }?.let { t ->
                        { viewModel.toggleOfflineYtmTrack(t) }
                    },
                    onSeekToMs = viewModel::seekTo,
                    onNudgeLyrics = viewModel::nudgeLyrics,
                    onResetLyricOffset = viewModel::resetLyricOffset,
                    onSelectQueueTrack = { track ->
                        viewModel.playTrack(track, playback.queue, openPlatterAfter = false)
                    },
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onRemoveQueueItem = viewModel::removeQueueItem,
                    onClearQueue = viewModel::clearQueue,
                    onSaveQueueAsPlaylist = { name -> viewModel.saveQueueAsPlaylist(name) },
                    onPlayVinylSides = { viewModel.playWithVinylSides(playback.queue) },
                    onShareTrackCard = activeTrack?.let { t -> { viewModel.shareTrackCard(context, t) } },
                    autoplayEnabled = uiState.autoplayEnabled,
                    onToggleAutoplay = viewModel::toggleAutoplay,
                    onStartRadio = activeTrack?.takeIf { !it.isLiveStream && it.sourceType != SourceType.AUDIOBOOK }?.let { t ->
                        { viewModel.startRadio(t) }
                    },
                    onRefreshLyrics = viewModel::refreshActiveLyrics,
                    onOpenFullLyrics = viewModel::openLyricsStage,
                    onDismiss = { viewModel.setLinerNotesVisible(false) },
                    positionMsFlow = viewModel.playbackPositionMs
                )
            }

            uiState.playlistPickerTrack?.let { pickerTrack ->
                PlaylistPickerDialog(
                    track = pickerTrack,
                    playlists = uiState.playlists,
                    onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, pickerTrack) },
                    onCreateAndAdd = { name -> viewModel.createPlaylist(name, "", pickerTrack) },
                    onDismiss = viewModel::dismissPlaylistPicker
                )
            }

            uiState.bookShelfPickerBook?.let { pickerBook ->
                BookShelfPickerDialog(
                    book = pickerBook,
                    shelves = bookShelves,
                    onToggleShelf = { shelfId -> viewModel.toggleBookInShelf(shelfId, pickerBook) },
                    onCreateAndAdd = { name -> viewModel.createShelfAndAddBook(name, pickerBook) },
                    onDismiss = viewModel::dismissBookShelfPicker
                )
            }

            AnimatedVisibility(
                visible = uiState.showWelcomeOnboarding,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                BackHandler(enabled = uiState.showWelcomeOnboarding) {
                    viewModel.completeWelcomeOnboarding()
                }
                WelcomeOnboardingOverlay(
                    hasAudioPermission = uiState.hasAudioPermission,
                    initialSelectedIds = uiState.tastePreferences.selectedIds,
                    onRequestAudioPermission = { permLauncher.launch(audioPermission) },
                    onImportBooks = {
                        viewModel.completeWelcomeOnboarding()
                        viewModel.selectRoom(ShabekiRoom.DOSTOY)
                        importLocalBookLauncher.launch(
                            arrayOf(
                                "application/epub+zip",
                                "text/plain",
                                "application/octet-stream"
                            )
                        )
                    },
                    onOpenBackupSettings = {
                        viewModel.openSettings(SettingsSection.BACKUP)
                    },
                    onSaveTastePreferences = viewModel::saveTastePreferences,
                    onFinish = viewModel::completeWelcomeOnboarding
                )
            }

            if (uiState.showTasteEditorSheet) {
                TasteEditorModalSheet(
                    initialSelectedIds = uiState.tastePreferences.selectedIds,
                    onSave = viewModel::saveTastePreferences,
                    onDismiss = { viewModel.setTasteEditorVisible(false) }
                )
            }

            if (showListenerPassSheet) {
                val activeGearName = remember(
                    uiState.audioGearProfiles,
                    acoustics.activeGearProfileId,
                    acoustics.outputDeviceName
                ) {
                    uiState.audioGearProfiles.firstOrNull { it.id == acoustics.activeGearProfileId }?.name
                        ?: acoustics.outputDeviceName
                }
                val passListenSummary = remember(logs, savedBooks.size) {
                    val mins = logs.sumOf { it.durationPlayedMs } / 60_000L
                    val hrs = String.format(Locale.US, "%.1f", mins / 60f)
                    "$hrs hrs, ${logs.size} plays, ${savedBooks.size} books"
                }
                ListenerPassEditorSheet(
                    profile = uiState.listenerProfile,
                    pendingAvatarUri = pendingPassAvatarUri,
                    pendingRemoveAvatar = pendingPassRemoveAvatar,
                    activeGearName = activeGearName,
                    outputDeviceType = acoustics.outputDeviceType,
                    listeningSummary = passListenSummary,
                    onPickAvatar = {
                        pickListenerAvatarLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearAvatar = {
                        pendingPassAvatarUri = null
                        pendingPassRemoveAvatar = true
                    },
                    onSave = { updatedProfile, pickedUri, removeAvatar ->
                        viewModel.saveListenerProfile(
                            profile = updatedProfile,
                            pickedAvatarUri = pickedUri,
                            removeAvatar = removeAvatar
                        )
                    },
                    onDismiss = {
                        pendingPassAvatarUri = null
                        pendingPassRemoveAvatar = false
                        showListenerPassSheet = false
                    }
                )
            }

            uiState.hotSeeAllShelfKey?.let { shelfKey ->
                val cat = uiState.hotCatalog
                val trackShelf = cat.findTrackShelf(shelfKey)
                val bookShelf = when (shelfKey) {
                    cat.booksEbooks.key -> cat.booksEbooks
                    cat.booksAudiobooks.key -> cat.booksAudiobooks
                    cat.booksPersonal.key -> cat.booksPersonal
                    else -> null
                }
                if (trackShelf != null || bookShelf != null) {
                    HotSeeAllSheet(
                        shelfTitle = trackShelf?.title ?: bookShelf?.title.orEmpty(),
                        sourceLine = trackShelf?.sourceLine ?: bookShelf?.sourceLine.orEmpty(),
                        trackItems = trackShelf?.items.orEmpty(),
                        bookItems = bookShelf?.items.orEmpty(),
                        activeTrackId = playback.currentTrack?.id,
                        resolvingHotTrackId = uiState.resolvingHotTrackId,
                        resolveCoverResId = viewModel::resolveCoverResId,
                        onPlayTrack = { track, queue ->
                            viewModel.playHotTrack(track, queue, openPlatterAfter = false)
                        },
                        onOpenBook = viewModel::openBookDetail,
                        onDismiss = { viewModel.openHotSeeAll(null) },
                        onStartRadio = { t -> viewModel.startRadio(t) },
                        onNotRecommended = viewModel::markNotRecommended
                    )
                }
            }

            uiState.selectedTopChartPlaylistId?.let { playlistId ->
                val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
                val madeForCrate = remember(playlistId) { mutableStateOf<TopChartPlaylist?>(null) }
                val found = remember(playlistId, uiState.hotCatalog, uiState.tastePreferences, hour) {
                    uiState.hotCatalog.topChartsPlaylists.firstOrNull { it.id == playlistId }
                        ?: uiState.hotCatalog.findCratePlaylist(
                            id = playlistId,
                            tastes = uiState.tastePreferences,
                            hour = hour
                        )
                }
                // A crate playlist is built from shelves that can refresh while its sheet is open: keep the last one found.
                if (found != null) madeForCrate.value = found
                val selectedPlaylist = found ?: madeForCrate.value?.takeIf { it.id == playlistId }
                if (selectedPlaylist != null) {
                    Top50PlaylistSheet(
                        playlist = selectedPlaylist,
                        activeTrackId = playback.currentTrack?.id,
                        resolvingHotTrackId = uiState.resolvingHotTrackId,
                        resolveCoverResId = viewModel::resolveCoverResId,
                        onDismiss = { viewModel.openTopChartPlaylist(null) },
                        onPlayPlaylist = { pl, idx, shuffle ->
                            viewModel.playTopChartPlaylist(
                                playlist = pl,
                                startIndex = idx,
                                shuffle = shuffle,
                                openPlatterAfter = false
                            )
                        },
                        onPlayNext = viewModel::playNext,
                        onAddToQueue = viewModel::addToQueue,
                        onStartRadio = { t -> viewModel.startRadio(t, openPlatterAfter = false) },
                        onNotRecommended = viewModel::markNotRecommended
                    )
                    // A sleeve opened from the Home crate flies into the sheet's cover (drawn above the sheet).
                    SleeveFlightHost(playlistId)
                }
            }

            if (uiState.playlistMigration.isSheetOpen) {
                PlaylistImportSheet(
                    state = uiState.playlistMigration,
                    onDismiss = viewModel::closeImportPlaylistSheet,
                    onReadLink = viewModel::readPlaylistLinkForImport,
                    onPickFile = {
                        importPlaylistLauncher.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "application/json",
                                "audio/x-mpegurl",
                                "text/*",
                                "*/*"
                            )
                        )
                    },
                    onReadPlainText = viewModel::readPlainTextForImport,
                    onUpdateEditableName = viewModel::updateImportPlaylistName,
                    onConfirmImport = viewModel::confirmPlaylistMigration,
                    onCancelImport = viewModel::cancelPlaylistMigration,
                    onResetToInput = viewModel::resetImportPlaylistState,
                    onOpenImportedPlaylist = { playlistId ->
                        viewModel.closeImportPlaylistSheet()
                        viewModel.selectTab(MainDestination.CRATE)
                        viewModel.setCrateViewMode(CrateViewMode.PLAYLISTS)
                        requestedPlaylistId = playlistId
                    }
                )
            }

            if (uiState.isManageImportsOpen) {
                ManageImportsSheet(
                    playlists = uiState.playlists,
                    batches = uiState.importBatches,
                    resyncingPlaylistId = uiState.resyncingPlaylistId,
                    onDismiss = viewModel::closeManageImports,
                    onResyncPlaylist = viewModel::resyncImportedPlaylist,
                    onResyncAll = viewModel::resyncAllImportedPlaylists,
                    onUndoLastImport = viewModel::undoLastImport,
                    onDeletePlatformImports = viewModel::deleteImportsByPlatform,
                    onDeleteAllImports = viewModel::deleteAllImports,
                    onOpenImportSheet = {
                        viewModel.closeManageImports()
                        viewModel.openImportPlaylistSheet()
                    }
                )
            }

            AppUpdateOverlay(
                state = uiState.appUpdate,
                onStartDownload = { viewModel.startAppUpdateDownload(context) },
                onCancelDownload = viewModel::cancelAppUpdateDownload,
                onInstallNow = { viewModel.installDownloadedUpdate(context) },
                onRetry = { viewModel.retryAppUpdate(context) },
                onDismiss = viewModel::dismissAppUpdateSheet,
                onOpenInBrowser = { viewModel.openUpdateReleaseInBrowser(context) }
            )

            val banner = uiState.statusBanner
            // Over the reader the message stands on top of its bottom bar, never over its buttons.
            val density = LocalDensity.current
            val readerBarAboveNavigation = if (uiState.activeReadingBook != null && !hasOverlayAboveBookLayers) {
                with(density) {
                    (readerBarHeightPx - WindowInsets.navigationBars.getBottom(this)).coerceAtLeast(0).toDp()
                }
            } else {
                0.dp
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !banner.isNullOrBlank() &&
                    (!uiState.isPlatterExpanded || uiState.albumDetailState != null || uiState.artistProfileState != null),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(
                        bottom = when {
                            readerBarAboveNavigation > 0.dp -> readerBarAboveNavigation
                            hasFullScreenOverlay -> 12.dp
                            else -> 76.dp
                        }
                    ),
                enter = slideInVertically(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                ) { it / 2 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(150))
            ) {
                val visibleBanner = banner.orEmpty()
                val hasUndo = uiState.undoNotRecommendedTrackId != null
                val typo = LocalShabekiTypography.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.inverseSurface)
                        .clickable { viewModel.dismissBanner() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stylizeScriptText(visibleBanner),
                        style = typo.uiMicro.forScript(visibleBanner),
                        color = colors.surfaceContainerLowest,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasUndo) {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.primary)
                                .clickable { viewModel.undoNotRecommended() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Undo",
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.onPrimary
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = ShabekiIcons.Close,
                        contentDescription = "Dismiss",
                        tint = colors.surfaceContainerLowest,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun resolveUriDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

@Composable
private fun PlaylistPickerDialog(
    track: Track,
    playlists: List<ShabekiPlaylist>,
    onSelectPlaylist: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var newName by remember { mutableStateOf("") }

    PaperDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Add to playlist", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                Text(
                    text = stylizeScriptText(track.title, useSerif = true),
                    style = typo.editorialSubhead.forScript(track.title, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LedgerTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (newName.isNotBlank()) colors.primary else colors.surfaceContainer)
                            .clickable(enabled = newName.isNotBlank()) { onCreateAndAdd(newName) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.Add,
                            contentDescription = "Create and add",
                            tint = if (newName.isNotBlank()) colors.onPrimary else colors.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet. Type a name above to make one.",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            val alreadyIn = pl.tracks.any { it.id == track.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shabekiTactilePress(pressedScale = 0.97f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (alreadyIn) colors.surfaceContainerHigh else colors.surfaceContainer)
                                    .clickable { onSelectPlaylist(pl.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    VintagePlaylistCover(
                                        playlist = pl,
                                        resolveCoverResId = { 0 },
                                        cornerRadius = 6.dp,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    if (alreadyIn) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.primary.copy(alpha = 0.72f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ShabekiIcons.Check,
                                                contentDescription = null,
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stylizeScriptText(pl.name),
                                        style = typo.ledgerTitle.forScript(pl.name),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.tracks.size} songs",
                                        style = typo.body.copy(fontSize = 11.5.sp),
                                        color = colors.outline
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrintedButton(onClick = onDismiss) {
                Text("Close", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}

/** The screens the room's content area moves between (see [KeptScreens]). */
private enum class ShellScreen { HOME, SEARCH, LIBRARY, DESK, SHELF }
