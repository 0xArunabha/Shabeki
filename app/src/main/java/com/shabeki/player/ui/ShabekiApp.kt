package com.shabeki.player.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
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
import com.shabeki.player.ui.components.Top50PlaylistSheet
import com.shabeki.player.ui.components.VintagePlaylistCover
import com.shabeki.player.ui.components.rememberTopChromeCollapseState
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.screens.AudiobookDeckSheet
import com.shabeki.player.ui.screens.BookDetailPage
import com.shabeki.player.ui.screens.BookReaderScreen
import com.shabeki.player.ui.screens.CrateScreen
import com.shabeki.player.ui.screens.DostoyRoomShell
import com.shabeki.player.ui.screens.LoungeScreen
import com.shabeki.player.ui.screens.LyricsStageScreen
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
            uiState.isPlatterExpanded && uiState.isLyricsStageOpen && uiState.lyricsFocusMode -> true
            uiState.isPlatterExpanded && uiState.deckMode == PlatterDeckMode.LYRICS && !uiState.isLyricsStageOpen -> true
            uiState.isPlatterExpanded -> colors.isDark
            uiState.isAudiobookDeckExpanded -> colors.isDark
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

        BackHandler(
            enabled = uiState.selectedBookForDetail != null &&
                uiState.activeReadingBook == null &&
                !uiState.isSettingsOpen &&
                !uiState.isPlatterExpanded &&
                !uiState.isAudiobookDeckExpanded &&
                !uiState.showWelcomeOnboarding
        ) {
            viewModel.dismissBookDetail()
        }

        BackHandler(
            enabled = uiState.activeReadingBook != null &&
                !uiState.isSettingsOpen &&
                !uiState.isPlatterExpanded &&
                !uiState.isAudiobookDeckExpanded &&
                !uiState.showWelcomeOnboarding
        ) {
            viewModel.closeEbookReader()
        }

        BackHandler(
            enabled = uiState.isSettingsOpen &&
                !uiState.isPlatterExpanded &&
                !uiState.isAudiobookDeckExpanded &&
                !uiState.showWelcomeOnboarding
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
                !uiState.isAudiobookDeckExpanded &&
                !uiState.showWelcomeOnboarding
        ) {
            viewModel.closePlatter()
        }

        BackHandler(
            enabled = uiState.isPlatterExpanded &&
                uiState.isLyricsStageOpen &&
                !uiState.isAudiobookDeckExpanded &&
                !uiState.showWelcomeOnboarding
        ) {
            viewModel.closeLyricsStage()
        }

        BackHandler(
            enabled = uiState.isAudiobookDeckExpanded &&
                uiState.activeAudiobook != null &&
                !uiState.showWelcomeOnboarding
        ) {
            viewModel.closeAudiobookDeck()
        }

        // Every full-screen layer except Now Playing, which drives the room's depth itself
        // from its own drag progress so the two always move together.
        val hasOtherFullScreenOverlay = uiState.isSettingsOpen ||
            uiState.isLyricsStageOpen ||
            uiState.activeReadingBook != null ||
            uiState.isAudiobookDeckExpanded ||
            uiState.selectedBookForDetail != null ||
            uiState.showWelcomeOnboarding
        val nowPlayingSheet = rememberNowPlayingSheetState(
            expanded = uiState.isPlatterExpanded,
            heroSuppressed = hasOtherFullScreenOverlay,
            onOpen = viewModel::openPlatter,
            onClose = viewModel::closePlatter
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
                .nowPlayingSheetContainer(nowPlayingSheet)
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
                        // Under a fully open sheet the room is out of sight, so it is not drawn at
                        // all. Its dimming while the sheet rises is the scrim after this column.
                        alpha = if (nowPlayingSheet.coversRoom) 0f else shellAlpha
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
                    .then(if (hasFullScreenOverlay) Modifier.clearAndSetSemantics {} else Modifier)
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isOnSearch) {
                        val savedById = remember(savedBooks) { savedBooks.associateBy { it.id } }
                        UnifiedSearchScreen(
                            activeSearchScope = uiState.activeSearchScope,
                            onSelectSearchScope = viewModel::setSearchScope,
                            onOpenSourcesSettings = { viewModel.openSettings(SettingsSection.SOURCES) },
                            hotCatalog = uiState.hotCatalog,
                            activeTrackId = playback.currentTrack?.id,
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
                    } else {
                        AnimatedContent(
                            targetState = uiState.activeRoom,
                            transitionSpec = {
                                val toDostoy = targetState == ShabekiRoom.DOSTOY
                                val enter = slideInHorizontally(tween(260)) { if (toDostoy) it / 8 else -it / 8 } +
                                    scaleIn(initialScale = 0.97f, animationSpec = tween(260)) +
                                    fadeIn(tween(240))
                                val exit = slideOutHorizontally(tween(200)) { if (toDostoy) -it / 10 else it / 10 } +
                                    fadeOut(tween(180))
                                enter togetherWith exit
                            },
                            label = "shabekiRoomTransition"
                        ) { room ->
                            if (room == ShabekiRoom.DOSTOY) {
                                DostoyRoomShell(
                                    destination = uiState.dostoyTab,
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
                                    onOpenHotSeeAll = viewModel::openHotSeeAll
                                )
                            } else {
                                AnimatedContent(
                                    targetState = uiState.currentTab,
                                    transitionSpec = {
                                        val forward = targetState.ordinal > initialState.ordinal
                                        val enter = slideInHorizontally(tween(240)) { if (forward) it / 10 else -it / 10 } +
                                            scaleIn(initialScale = 0.98f, animationSpec = tween(240)) +
                                            fadeIn(tween(220))
                                        val exit = slideOutHorizontally(tween(180)) { if (forward) -it / 12 else it / 12 } +
                                            fadeOut(tween(160))
                                        enter togetherWith exit
                                    },
                                    label = "musicTabTransition"
                                ) { activeTab ->
                                    when (activeTab) {
                            MainDestination.LOUNGE -> LoungeScreen(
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
                                    viewModel.playTrack(station, uiState.radioStations, openPlatterAfter = false)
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

                            MainDestination.SEARCH -> Box(Modifier.fillMaxSize())

                            MainDestination.CRATE -> CrateScreen(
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
                            collapseState = topChromeCollapseState
                        )
                                    }
                                }
                            }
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

            // The room dims as Now Playing rises over it. Painting the room's own colour over it
            // at the same strength looks the same as fading it, without an offscreen copy, and it
            // only needs to cover the strip the sheet hasn't reached yet.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val dim = nowPlayingSheet.roomDimAlpha()
                        if (dim > 0.001f) {
                            val bottom = nowPlayingSheet.roomVisibleBottomPx(size.height, this)
                            drawRect(colors.surface, size = Size(size.width, bottom), alpha = dim)
                        }
                    }
            )

            uiState.selectedBookForDetail?.let { detailBook ->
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
                    onBack = viewModel::dismissBookDetail
                )
            }

            // Full-screen Editorial E-Book Reader (Shabeki music stays playing undisturbed!)
            AnimatedVisibility(
                visible = uiState.activeReadingBook != null,
                enter = slideInVertically { it / 3 } + fadeIn(),
                exit = slideOutVertically { it / 3 } + fadeOut()
            ) {
                val readingBook = uiState.activeReadingBook
                if (readingBook != null) {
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
                        onCloseReader = viewModel::closeEbookReader
                    )
                }
            }

            // Unified Settings Overlay (Backup, Acoustics, Reader Defaults, Downloads, Logbook, About)
            AnimatedVisibility(
                visible = uiState.isSettingsOpen,
                enter = slideInVertically { it / 3 } + fadeIn(),
                exit = slideOutVertically { it / 3 } + fadeOut()
            ) {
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
                    onShareMonthlyLedger = { summary -> viewModel.shareMonthlyLedgerCard(context, summary) },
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
                    liveLyricsPillEnabled = uiState.liveLyricsPillEnabled,
                    floatingLyricsEnabled = uiState.floatingLyricsEnabled,
                    hasOverlayPermission = hasOverlayPermission,
                    canPostPromotedNotifications = canPostPromotedNotifications && hasPostNotificationPermission,
                    onToggleLiveLyricsPill = handleToggleLiveLyricsPill,
                    onToggleFloatingLyrics = handleToggleFloatingLyrics
                )
            }

            // Now Playing sheet. It rises out of the mini player and follows the finger both
            // ways; it is only composed (and only collects position ticks) while visible.
            val reduceMotion = rememberReduceMotion()
            val isPlatterExpanded = uiState.isPlatterExpanded
            val isNowPlayingVisible by remember(isPlatterExpanded) {
                derivedStateOf { isPlatterExpanded || nowPlayingSheet.progress > 0f }
            }
            if (isNowPlayingVisible) NowPlayingSheetHost(
                state = nowPlayingSheet,
                nestedScrollEnabled = uiState.deckMode != PlatterDeckMode.LYRICS
            ) {
                val activeTrack = playback.currentTrack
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
                    onOpenLyrics = {
                        if (uiState.deckMode == PlatterDeckMode.LYRICS && uiState.lyricsFocusMode) {
                            viewModel.setLyricsFocusMode(false)
                        }
                        viewModel.openLyricsStage()
                    },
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
                    romanizationEnabled = uiState.lyricsRomanizationEnabled,
                    smoothMotion = !reduceMotion && uiState.lyricsMotionStyle == LyricsMotionStyle.SMOOTH,
                    onToggleRomanization = viewModel::setLyricsRomanizationEnabled,
                    onRefreshLyrics = viewModel::refreshActiveLyrics,
                    surround3DActive = acoustics.surround3D.isActive && !acoustics.usbBitPerfectActive,
                    onToggleSurround3D = viewModel::toggleSurround3D
                )
            }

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
                    isFocusMode = uiState.lyricsFocusMode,
                    romanizationEnabled = uiState.lyricsRomanizationEnabled,
                    albumBackdropPalette = uiState.albumBackdropPalette,
                    isFavorite = activeTrack != null && activeTrack.id in uiState.favoriteIds,
                    onToggleFocusMode = viewModel::setLyricsFocusMode,
                    onToggleRomanization = viewModel::setLyricsRomanizationEnabled,
                    onToggleFavorite = activeTrack?.id?.let { id -> { viewModel.toggleFavorite(id) } },
                    onClose = viewModel::closeLyricsStage
                )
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
                val selectedPlaylist = uiState.hotCatalog.topChartsPlaylists.firstOrNull { it.id == playlistId }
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
            androidx.compose.animation.AnimatedVisibility(
                visible = !banner.isNullOrBlank() && !uiState.isPlatterExpanded,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = if (hasFullScreenOverlay) 12.dp else 76.dp),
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
                        imageVector = Icons.Rounded.Close,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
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
                    OutlinedTextField(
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
                            imageVector = Icons.Rounded.Add,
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
                                                imageVector = Icons.Rounded.Check,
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
            TextButton(onClick = onDismiss) {
                Text("Close", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurfaceVariant)
            }
        }
    )
}
