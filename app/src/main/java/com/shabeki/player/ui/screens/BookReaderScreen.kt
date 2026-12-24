package com.shabeki.player.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import com.shabeki.player.MainActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.shabeki.player.ui.components.ShabekiIcons
import kotlinx.coroutines.delay
import com.shabeki.player.audio.ReadAloudState
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BlockKind
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.ReaderLayout
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.DictionaryResult
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.reader.DictionaryLookupSheet
import com.shabeki.player.ui.reader.HighlightColor
import com.shabeki.player.ui.reader.NoteEditorDialog
import com.shabeki.player.ui.reader.PagedChapter
import com.shabeki.player.ui.reader.ReaderContentsSheet
import com.shabeki.player.ui.reader.ReaderPalette
import com.shabeki.player.ui.reader.ReaderSelection
import com.shabeki.player.ui.reader.ReaderSettingsSheet
import com.shabeki.player.ui.reader.ReaderViewState
import com.shabeki.player.ui.reader.ScrollingChapter
import com.shabeki.player.ui.reader.containsBengaliScript
import com.shabeki.player.ui.reader.highlightSwatchColor
import com.shabeki.player.ui.reader.paletteFor
import com.shabeki.player.ui.theme.HindSiliguriFamily
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NotoSerifBengaliFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.luminance
import com.shabeki.player.ui.components.Fader
import com.shabeki.player.ui.components.partColorsFor
import com.shabeki.player.ui.components.ShabekiBusy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LocalPartColors
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.theme.NewsreaderFamily

@Composable
private fun BarButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun BookReaderScreen(
    book: BookItem,
    chapters: List<BookChapter>,
    position: ReadingPosition,
    isLoadingContent: Boolean,
    errorMessage: String?,
    readerTheme: ReaderSurfaceTheme,
    fontSizeSp: Int,
    prefs: ReaderPrefs,
    bookmarks: List<BookBookmarkEntity>,
    ambientMusicTrack: Track?,
    isAmbientMusicPlaying: Boolean,
    onChangePosition: (ReadingPosition) -> Unit,
    onToggleBookmark: (Int, Int, String, String, Boolean) -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onChangePrefs: (ReaderPrefs) -> Unit,
    onRetryLoad: () -> Unit,
    onToggleAmbientMusic: () -> Unit,
    onSkipNextAmbientMusic: () -> Unit,
    onOpenMusicPlatter: () -> Unit,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier,
    highlights: List<BookHighlightEntity> = emptyList(),
    measuredWpm: Int = 220,
    isBookFinished: Boolean = false,
    dictionaryWord: String? = null,
    dictionaryResult: DictionaryResult? = null,
    isLoadingDictionary: Boolean = false,
    readAloudState: ReadAloudState = ReadAloudState(),
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepRemainingSec: Int? = null,
    showCoverTitlePage: Boolean = false,
    onDismissCoverTitlePage: () -> Unit = {},
    onToggleBookFinished: (Boolean) -> Unit = {},
    onRecordReadingSeconds: (Long) -> Unit = {},
    onSaveHighlight: (ReaderSelection, String, String, String) -> Unit = { _, _, _, _ -> },
    onUpdateHighlight: (Long, String, String) -> Unit = { _, _, _ -> },
    onDeleteHighlight: (Long) -> Unit = {},
    onExportNotes: () -> Unit = {},
    onLookupWord: (String) -> Unit = {},
    onDismissDictionary: () -> Unit = {},
    onStartReadAloud: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onToggleReadAloud: () -> Unit = {},
    onPrevSentence: () -> Unit = {},
    onNextSentence: () -> Unit = {},
    onChangeReadAloudSpeed: (Float) -> Unit = {},
    onStopReadAloud: () -> Unit = {},
    onSelectSleepTimer: (SleepTimerOption) -> Unit = {},
    onRecordReadingPace: (Int) -> Unit = {},
    onResetReadingPace: () -> Unit = {},
    onCopyMessage: (String) -> Unit = {},
    /** The height in px the bottom bar takes from the bottom edge of the screen, 0 while it is hidden. */
    onBottomBarHeightChanged: (Int) -> Unit = {}
) {
    val typo = LocalShabekiTypography.current
    val target = paletteFor(readerTheme)

    val pageBg by animateColorAsState(target.pageBg, tween(280), label = "readerPageBg")
    val barBg by animateColorAsState(target.barBg, tween(280), label = "readerBarBg")
    val chipBg by animateColorAsState(target.chipBg, tween(280), label = "readerChipBg")
    val inkPrimary by animateColorAsState(target.inkPrimary, tween(280), label = "readerInkPrimary")
    val inkMuted by animateColorAsState(target.inkMuted, tween(280), label = "readerInkMuted")
    val accent by animateColorAsState(target.accent, tween(280), label = "readerAccent")
    val onAccent by animateColorAsState(target.onAccent, tween(280), label = "readerOnAccent")
    val rule by animateColorAsState(target.rule, tween(280), label = "readerRule")
    val palette = target.copy(
        pageBg = pageBg,
        barBg = barBg,
        chipBg = chipBg,
        inkPrimary = inkPrimary,
        inkMuted = inkMuted,
        accent = accent,
        onAccent = onAccent,
        rule = rule
    )

    val context = LocalContext.current
    var hudVisible by remember { mutableStateOf(true) }
    var bottomBarHeight by remember { mutableIntStateOf(0) }
    val reportBottomBarHeight by rememberUpdatedState(onBottomBarHeightChanged)
    LaunchedEffect(hudVisible, bottomBarHeight) {
        reportBottomBarHeight(if (hudVisible) bottomBarHeight else 0)
    }
    DisposableEffect(Unit) {
        onDispose { reportBottomBarHeight(0) }
    }
    var showSettings by remember { mutableStateOf(false) }
    var contentsTab by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSelection by remember { mutableStateOf<ReaderSelection?>(null) }
    var editingSelectionNote by remember { mutableStateOf<ReaderSelection?>(null) }
    var inspectedHighlight by remember { mutableStateOf<BookHighlightEntity?>(null) }
    var editingHighlight by remember { mutableStateOf<BookHighlightEntity?>(null) }
    val viewState = remember { ReaderViewState() }

    val view = LocalView.current
    DisposableEffect(prefs.keepScreenOn) {
        view.keepScreenOn = prefs.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val hostActivity = remember(context) { context.findMainActivity() }
    DisposableEffect(hostActivity, prefs.brightness) {
        val window = hostActivity?.window
        if (window != null) {
            window.attributes = window.attributes.apply {
                screenBrightness = if (prefs.brightness < 0f) {
                    WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                } else {
                    prefs.brightness.coerceIn(0.03f, 1f)
                }
            }
        }
        onDispose {
            if (window != null) {
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    val safeChapterIndex = if (chapters.isNotEmpty()) position.chapter.coerceIn(0, chapters.lastIndex) else 0
    val activeChapter = chapters.getOrNull(safeChapterIndex)
    val safePosition = position.copy(chapter = safeChapterIndex)
    val hasMusicBar = ambientMusicTrack != null && ambientMusicTrack.sourceType != SourceType.AUDIOBOOK
    val isThisBookReadAloud = readAloudState.isActive && readAloudState.bookId == book.id

    // Record active foreground reading seconds every 30s and on pause/exit.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE -> isLifecycleResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val latestRecordReadingSeconds by rememberUpdatedState(onRecordReadingSeconds)
    val shouldTrackReadingTime = isLifecycleResumed && activeChapter != null && !isLoadingContent && !showCoverTitlePage
    val lastReadingFlushMs = remember { longArrayOf(0L) }
    DisposableEffect(shouldTrackReadingTime) {
        if (shouldTrackReadingTime) {
            lastReadingFlushMs[0] = System.currentTimeMillis()
        }
        onDispose {
            val prev = lastReadingFlushMs[0]
            if (prev > 0L) {
                val deltaSec = (System.currentTimeMillis() - prev) / 1000L
                if (deltaSec >= 1L) latestRecordReadingSeconds(deltaSec)
                lastReadingFlushMs[0] = 0L
            }
        }
    }
    LaunchedEffect(shouldTrackReadingTime) {
        if (!shouldTrackReadingTime) return@LaunchedEffect
        while (true) {
            delay(30_000L)
            val now = System.currentTimeMillis()
            val prev = lastReadingFlushMs[0]
            if (prev > 0L) {
                val deltaSec = (now - prev) / 1000L
                if (deltaSec >= 1L) {
                    latestRecordReadingSeconds(deltaSec)
                    lastReadingFlushMs[0] = now
                }
            }
        }
    }

    DisposableEffect(hostActivity, prefs.volumeKeysTurnPages, prefs.layout, showCoverTitlePage, readAloudState.isSpeaking, activeChapter) {
        val active = prefs.volumeKeysTurnPages &&
            prefs.layout == ReaderLayout.PAGES &&
            !showCoverTitlePage &&
            !readAloudState.isSpeaking &&
            activeChapter != null &&
            !showSettings &&
            contentsTab == null &&
            dictionaryWord == null
        if (hostActivity != null && active) {
            hostActivity.onVolumeKeyPageTurn = { step ->
                if (step != 0) viewState.requestedTurnDelta = step
                true
            }
        }
        onDispose {
            if (hostActivity?.onVolumeKeyPageTurn != null) {
                hostActivity.onVolumeKeyPageTurn = null
            }
        }
    }
    val speechHighlight = if (isThisBookReadAloud) {
        readAloudState.currentSentence?.let { s ->
            ReaderSelection(s.chapterIndex, s.itemIndex, s.startChar, s.itemIndex, s.endChar, s.text)
        }
    } else null

    // The title page only waits for the reader to begin: picking a chapter or starting to read aloud
    // begins too, so the page being read is the one on screen.
    fun leaveTitlePage() {
        if (showCoverTitlePage) onDismissCoverTitlePage()
    }
    fun goTo(target: ReadingPosition) {
        leaveTitlePage()
        onChangePosition(target)
    }
    fun startReadAloudHere() {
        leaveTitlePage()
        onStartReadAloud(safeChapterIndex, viewState.anchorItem, viewState.anchorCharOffset)
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        startReadAloudHere()
    }
    fun requestAndStartReadAloud() {
        if (isThisBookReadAloud) {
            onToggleReadAloud()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startReadAloudHere()
        }
    }

    val pageBookmark = bookmarks.firstOrNull {
        it.chapterIndex == safeChapterIndex && it.scrollOffset in viewState.visibleItems
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        when {
            isLoadingContent -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ShabekiBusy(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stylizeScriptText(book.title, useSerif = true),
                        style = typo.trackHeadline.copy(fontSize = 20.sp).forScript(book.title, useSerif = true),
                        color = inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Loading book…",
                        style = typo.uiMicro,
                        color = inkMuted
                    )
                }
            }

            errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Could not open book", style = typo.uiMicro, color = accent)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        style = typo.body,
                        color = inkMuted
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent)
                                .clickable(role = Role.Button, onClickLabel = "Retry loading book", onClick = onRetryLoad)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Try again", style = typo.uiMicro, color = onAccent)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(chipBg)
                                .clickable(role = Role.Button, onClickLabel = "Close reader", onClick = onCloseReader)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Close", style = typo.uiMicro, color = inkPrimary)
                        }
                    }
                }
            }

            showCoverTitlePage && !book.coverUri.isNullOrBlank() -> {
                CoverTitlePage(
                    book = book,
                    palette = palette,
                    onBeginReading = {
                        hudVisible = false
                        onDismissCoverTitlePage()
                    }
                )
            }

            activeChapter != null -> {
                if (prefs.layout == ReaderLayout.PAGES) {
                    PagedChapter(
                        bookTitle = book.title,
                        chapters = chapters,
                        position = safePosition,
                        prefs = prefs,
                        fontSizeSp = fontSizeSp,
                        palette = palette,
                        state = viewState,
                        highlights = highlights,
                        activeSelection = activeSelection,
                        speechHighlight = speechHighlight,
                        wordsPerMinute = measuredWpm,
                        leftHandedTapZones = prefs.leftHandedTapZones,
                        onUpdateSelection = {
                            activeSelection = it
                            if (it != null) {
                                inspectedHighlight = null
                                hudVisible = false
                            }
                        },
                        onTapHighlight = { hl ->
                            inspectedHighlight = hl
                            hudVisible = false
                        },
                        onRecordReadingPace = onRecordReadingPace,
                        onPositionChange = onChangePosition,
                        onChangeChapter = onChangePosition,
                        onToggleControls = {
                            if (inspectedHighlight != null) inspectedHighlight = null
                            else hudVisible = !hudVisible
                        },
                        onReadingStarted = {
                            inspectedHighlight = null
                            hudVisible = false
                        }
                    )
                } else {
                    ScrollingChapter(
                        chapters = chapters,
                        position = safePosition,
                        prefs = prefs,
                        fontSizeSp = fontSizeSp,
                        palette = palette,
                        state = viewState,
                        bottomPadding = if (hasMusicBar || isThisBookReadAloud) 220 else 132,
                        highlights = highlights,
                        activeSelection = activeSelection,
                        speechHighlight = speechHighlight,
                        onUpdateSelection = {
                            activeSelection = it
                            if (it != null) {
                                inspectedHighlight = null
                                hudVisible = false
                            }
                        },
                        onTapHighlight = { hl ->
                            inspectedHighlight = hl
                            hudVisible = false
                        },
                        onPositionChange = onChangePosition,
                        onChangeChapter = onChangePosition,
                        onToggleControls = {
                            if (inspectedHighlight != null) inspectedHighlight = null
                            else hudVisible = !hudVisible
                        },
                        onReadingStarted = {
                            inspectedHighlight = null
                            hudVisible = false
                        }
                    )
                }
            }
        }

        // Top bar
        AnimatedVisibility(
            visible = hudVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    // Taps on the bar must not fall through and turn the page underneath.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BarButton(ShabekiIcons.Close, "Close book", inkPrimary, onCloseReader)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stylizeScriptText(book.title),
                            style = typo.ledgerTitle.copy(
                                fontFamily = NewsreaderFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 17.sp
                            ).forScript(book.title),
                            color = inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = activeChapter?.title ?: book.author
                        Text(
                            text = stylizeScriptText(subtitle),
                            style = typo.body.copy(fontSize = 12.sp).forScript(subtitle),
                            color = inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeChapter != null) {
                        CompositionLocalProvider(LocalPartColors provides partColorsFor(dark = barBg.luminance() < 0.4f)) {
                            val keyParts = currentPartColors()
                            ShabekiKey(
                                onClick = { showSettings = true },
                                finish = KeyFinish.Cap,
                                minFaceHeight = 36.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                onClickLabel = "Display and voice options"
                            ) {
                                Text(
                                    text = "Aa",
                                    style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 17.sp),
                                    color = keyParts.capInk
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = rule)
            }
        }

        // Bottom bar: music and progress
        AnimatedVisibility(
            visible = hudVisible,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { bottomBarHeight = it.height }
                    .background(barBg)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 1.dp, color = rule)

                if (isThisBookReadAloud) {
                    ReadAloudBar(
                        state = readAloudState,
                        sleepTimerOption = sleepTimerOption,
                        sleepRemainingSec = sleepRemainingSec,
                        inkPrimary = inkPrimary,
                        inkMuted = inkMuted,
                        accent = accent,
                        onAccent = onAccent,
                        chipBg = chipBg,
                        onTogglePlay = onToggleReadAloud,
                        onPrev = onPrevSentence,
                        onNext = onNextSentence,
                        onCycleSpeed = {
                            val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                            val curIdx = speeds.indexOfFirst { kotlin.math.abs(it - readAloudState.speed) < 0.08f }
                            val next = speeds[(curIdx + 1) % speeds.size]
                            onChangeReadAloudSpeed(next)
                        },
                        onCycleSleep = {
                            val opts = SleepTimerOption.entries
                            val next = opts[(opts.indexOf(sleepTimerOption) + 1) % opts.size]
                            onSelectSleepTimer(next)
                        },
                        onOpenTtsSettings = {
                            runCatching {
                                context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                            }
                        },
                        onStop = onStopReadAloud
                    )
                    HorizontalDivider(thickness = 1.dp, color = rule)
                }

                // Ambient Shabeki music bar when music track is active or queued (never shown for audiobooks)
                if (ambientMusicTrack != null && ambientMusicTrack.sourceType != SourceType.AUDIOBOOK) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shabekiTactilePress(pressedScale = 0.98f)
                            .background(chipBg.copy(alpha = 0.72f))
                            .clickable(onClick = onOpenMusicPlatter)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isAmbientMusicPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = accent,
                                barCount = 3,
                                modifier = Modifier.size(width = 14.dp, height = 12.dp)
                            )
                        } else {
                            Icon(
                                imageVector = ShabekiIcons.Album,
                                contentDescription = "Shabeki music",
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playing: ${ambientMusicTrack.title}",
                                style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ambientMusicTrack.artist,
                                style = typo.body.copy(fontSize = 12.sp),
                                color = inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .clickable(onClick = onToggleAmbientMusic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isAmbientMusicPlaying) ShabekiIcons.Pause else ShabekiIcons.PlayArrow,
                                contentDescription = if (isAmbientMusicPlaying) "Pause music" else "Play music",
                                tint = onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onSkipNextAmbientMusic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.SkipNext,
                                contentDescription = "Next track",
                                tint = inkMuted,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = rule)
                }

                if (chapters.isNotEmpty() && activeChapter != null) {
                    val paraCount = activeChapter.bodyParagraphs.size.coerceAtLeast(1)
                    val withinCh = (viewState.anchorItem.toFloat() / (paraCount + 1)).coerceIn(0f, 1f)
                    val progress = ((safeChapterIndex + withinCh) / chapters.size).coerceIn(0f, 1f)
                    val pct = (progress * 100f).roundToInt()

                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        if (prefs.layout == ReaderLayout.PAGES && viewState.pageCount > 1) {
                            var dragged by remember { mutableStateOf<Float?>(null) }
                            Fader(
                                value = dragged ?: viewState.page.toFloat(),
                                onValueChange = { dragged = it },
                                onValueChangeFinished = {
                                    dragged?.let { viewState.requestedPage = it.roundToInt() }
                                    dragged = null
                                },
                                valueRange = 0f..(viewState.pageCount - 1).toFloat(),
                                ink = inkPrimary,
                                parts = partColorsFor(dark = barBg.luminance() < 0.4f)
                            )
                        }
                        // The book's fore-edge: pages read are darker and the ribbon marks your place.
                        val edgeRiffle = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            edgeRiffle.animateTo(1f, tween(700, delayMillis = 120, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PageEdgeProgress(
                                fraction = if (isBookFinished) 1f else progress,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { contentDescription = "$pct% of the book read" },
                                height = 7.dp,
                                ribbonLength = 15.dp,
                                reveal = { edgeRiffle.value }
                            )
                            Text(
                                text = "$pct%",
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = inkPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipBg.copy(alpha = 0.72f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canGoBack = safeChapterIndex > 0
                            val canGoOn = safeChapterIndex < chapters.lastIndex
                            BarButton(
                                if (pageBookmark != null) ShabekiIcons.BookmarkAdded else ShabekiIcons.BookmarkAdd,
                                if (pageBookmark != null) "Remove bookmark" else "Bookmark this page",
                                if (pageBookmark != null) accent else inkPrimary
                            ) {
                                val item = pageBookmark?.scrollOffset ?: viewState.anchorItem
                                val from = (item - 1).coerceAtLeast(0)
                                val excerpt = (from until activeChapter.bodyParagraphs.size)
                                    .firstOrNull { activeChapter.kinds[it] != BlockKind.TITLE_ECHO }
                                    ?.let { activeChapter.bodyParagraphs[it] }
                                    ?: activeChapter.title
                                onToggleBookmark(safeChapterIndex, item, activeChapter.title, excerpt, pageBookmark != null)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                BarButton(
                                    ShabekiIcons.ChevronLeft,
                                    "Previous chapter",
                                    if (canGoBack) inkPrimary else inkMuted.copy(alpha = 0.35f)
                                ) { if (canGoBack) goTo(ReadingPosition(safeChapterIndex - 1, 0)) }
                                Text(
                                    text = "Ch. ${safeChapterIndex + 1} of ${chapters.size}",
                                    style = typo.bodyMedium.copy(fontSize = 13.sp),
                                    color = accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Open table of contents") {
                                            contentsTab = 0
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                BarButton(
                                    ShabekiIcons.ChevronRight,
                                    "Next chapter",
                                    if (canGoOn) inkPrimary else inkMuted.copy(alpha = 0.35f)
                                ) { if (canGoOn) goTo(ReadingPosition(safeChapterIndex + 1, 0)) }
                            }
                            CompositionLocalProvider(LocalPartColors provides partColorsFor(dark = barBg.luminance() < 0.4f)) {
                                val keyParts = currentPartColors()
                                ShabekiKey(
                                    onClick = ::requestAndStartReadAloud,
                                    finish = KeyFinish.Cap,
                                    latched = isThisBookReadAloud,
                                    lamp = isThisBookReadAloud && readAloudState.isSpeaking,
                                    minFaceHeight = 36.dp,
                                    contentPadding = PaddingValues(start = 10.dp, end = 12.dp),
                                    onClickLabel = if (isThisBookReadAloud) "Pause or resume reading aloud" else "Read aloud from this page"
                                ) {
                                    Icon(
                                        imageVector = ShabekiIcons.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = keyParts.capInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Read aloud",
                                        style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = keyParts.capInk,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        if (safeChapterIndex == chapters.lastIndex) {
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isBookFinished) accent else chipBg)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isBookFinished) "Mark book unfinished" else "Mark book finished"
                                    ) { onToggleBookFinished(!isBookFinished) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isBookFinished) "Finished" else "Mark finished",
                                    style = typo.uiMicro,
                                    color = if (isBookFinished) onAccent else accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            prefs = prefs,
            theme = readerTheme,
            fontSizeSp = fontSizeSp,
            measuredWpm = measuredWpm,
            isBookmarked = pageBookmark != null,
            isReadingAloud = isThisBookReadAloud && readAloudState.isSpeaking,
            palette = palette,
            onOpenContents = { tab -> contentsTab = tab },
            onToggleReadAloud = ::requestAndStartReadAloud,
            onChangePrefs = onChangePrefs,
            onSelectTheme = onSelectReaderTheme,
            onChangeFontSize = onChangeFontSize,
            onResetMeasuredWpm = onResetReadingPace,
            onDismiss = { showSettings = false }
        )
    }

    contentsTab?.let { tab ->
        ReaderContentsSheet(
            bookTitle = book.title,
            chapters = chapters,
            currentChapter = safeChapterIndex,
            bookmarks = bookmarks,
            initialTab = tab,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            palette = palette,
            onJump = {
                contentsTab = null
                goTo(it)
            },
            onRemoveBookmark = {
                onToggleBookmark(it.chapterIndex, it.scrollOffset, it.chapterTitle, it.excerpt, true)
            },
            highlights = highlights,
            onEditHighlightNote = { hl ->
                editingHighlight = hl
            },
            onDeleteHighlight = { hl ->
                onDeleteHighlight(hl.id)
            },
            onExportNotes = onExportNotes,
            onDismiss = { contentsTab = null }
        )
    }

    // Floating menu for newly selected passage (4 highlight colors, Note, Copy, Look up)
    val selBar = activeSelection
    if (selBar != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(barBg)
                    .border(1.dp, rule, RoundedCornerShape(14.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        HighlightColor.entries.forEach { hlColor ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(highlightSwatchColor(hlColor))
                                    .semantics { contentDescription = hlColor.label }
                                    .clickable(role = Role.Button, onClickLabel = hlColor.label) {
                                        onSaveHighlight(selBar, hlColor.id, "", activeChapter?.title.orEmpty())
                                        activeSelection = null
                                    }
                            )
                        }
                    }
                    BarButton(ShabekiIcons.Close, "Dismiss text selection", inkMuted) {
                        activeSelection = null
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = rule)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionActionChip(
                        icon = ShabekiIcons.EditNote,
                        label = "Note",
                        ink = inkPrimary,
                        chipBg = chipBg
                    ) {
                        editingSelectionNote = selBar
                    }
                    SelectionActionChip(
                        icon = ShabekiIcons.ContentCopy,
                        label = "Copy",
                        ink = inkPrimary,
                        chipBg = chipBg
                    ) {
                        copyTextToClipboard(context, selBar.selectedText)
                        onCopyMessage("Copied to clipboard")
                        activeSelection = null
                    }
                    SelectionActionChip(
                        icon = ShabekiIcons.MenuBook,
                        label = "Look up",
                        ink = accent,
                        chipBg = chipBg
                    ) {
                        onLookupWord(selBar.selectedText)
                        activeSelection = null
                    }
                }
            }
        }
    }

    // Floating inspection bar when tapping an existing saved highlight
    val hlBar = inspectedHighlight
    if (hlBar != null && selBar == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(barBg)
                    .border(1.dp, rule, RoundedCornerShape(14.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hlBar.note.isNotBlank()) {
                    Text(
                        text = stylizeScriptText(hlBar.note),
                        style = typo.body.forScript(hlBar.note),
                        color = inkPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        HighlightColor.entries.forEach { hlColor ->
                            val isSelected = hlColor.id.equals(hlBar.colorId, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 30.dp else 26.dp)
                                    .clip(CircleShape)
                                    .background(highlightSwatchColor(hlColor))
                                    .semantics { contentDescription = "Change to ${hlColor.label}" }
                                    .clickable(role = Role.Button, onClickLabel = "Change to ${hlColor.label}") {
                                        onUpdateHighlight(hlBar.id, hlBar.note, hlColor.id)
                                        inspectedHighlight = hlBar.copy(colorId = hlColor.id)
                                    }
                            )
                        }
                    }
                    BarButton(ShabekiIcons.Close, "Close highlight actions", inkMuted) {
                        inspectedHighlight = null
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = rule)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SelectionActionChip(ShabekiIcons.EditNote, if (hlBar.note.isBlank()) "Add note" else "Edit note", inkPrimary, chipBg) {
                        editingHighlight = hlBar
                        inspectedHighlight = null
                    }
                    SelectionActionChip(ShabekiIcons.ContentCopy, "Copy", inkPrimary, chipBg) {
                        copyTextToClipboard(context, hlBar.selectedText)
                        onCopyMessage("Copied to clipboard")
                        inspectedHighlight = null
                    }
                    SelectionActionChip(ShabekiIcons.MenuBook, "Look up", accent, chipBg) {
                        onLookupWord(hlBar.selectedText)
                        inspectedHighlight = null
                    }
                    SelectionActionChip(ShabekiIcons.DeleteOutline, "Remove", inkMuted, chipBg) {
                        onDeleteHighlight(hlBar.id)
                        inspectedHighlight = null
                    }
                }
            }
        }
    }

    editingSelectionNote?.let { targetSel ->
        NoteEditorDialog(
            selectedQuote = targetSel.selectedText,
            initialNote = "",
            initialColor = HighlightColor.YELLOW,
            palette = palette,
            onSave = { noteText, chosenColor ->
                onSaveHighlight(targetSel, chosenColor.id, noteText, activeChapter?.title.orEmpty())
                editingSelectionNote = null
                activeSelection = null
            },
            onDismiss = { editingSelectionNote = null }
        )
    }

    editingHighlight?.let { targetHl ->
        NoteEditorDialog(
            selectedQuote = targetHl.selectedText,
            initialNote = targetHl.note,
            initialColor = HighlightColor.fromId(targetHl.colorId),
            palette = palette,
            onSave = { noteText, chosenColor ->
                onUpdateHighlight(targetHl.id, noteText, chosenColor.id)
                editingHighlight = null
            },
            onDelete = {
                onDeleteHighlight(targetHl.id)
                editingHighlight = null
            },
            onDismiss = { editingHighlight = null }
        )
    }

    if (dictionaryWord != null) {
        DictionaryLookupSheet(
            queryWord = dictionaryWord,
            isLoading = isLoadingDictionary,
            result = dictionaryResult,
            palette = palette,
            onRetry = { onLookupWord(dictionaryWord) },
            onDismiss = onDismissDictionary
        )
    }

    // Non-intercepting warm amber night tone filter applied cleanly over the whole reader
    if (prefs.warmth > 0.01f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFF9330).copy(alpha = prefs.warmth.coerceIn(0f, 1f) * 0.28f))
        )
    }
}

private tailrec fun Context.findMainActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findMainActivity()
    else -> null
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Shabeki", text))
}

@Composable
private fun ReadAloudBar(
    state: ReadAloudState,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    inkPrimary: Color,
    inkMuted: Color,
    accent: Color,
    onAccent: Color,
    chipBg: Color,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleSleep: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onStop: () -> Unit
) {
    val typo = LocalShabekiTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(chipBg.copy(alpha = 0.85f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (state.missingBengaliVoice) {
            Text(
                text = state.statusMessage
                    ?: "No Bengali voice is installed on your phone. Install Bengali speech data in Text-to-speech settings.",
                style = typo.body.copy(fontSize = 12.sp),
                color = inkPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent)
                        .semantics { contentDescription = "Open Text-to-speech settings" }
                        .clickable(role = Role.Button, onClickLabel = "Open TTS settings", onClick = onOpenTtsSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Voice settings", style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = onAccent)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipBg)
                        .semantics { contentDescription = "Dismiss read aloud" }
                        .clickable(role = Role.Button, onClickLabel = "Dismiss read aloud", onClick = onStop)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Close", style = typo.body.copy(fontSize = 12.sp), color = inkMuted)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = ShabekiIcons.RecordVoiceOver,
                    contentDescription = "Read aloud active",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                val voiceText = state.statusMessage
                    ?: state.currentSentence?.text?.take(48)
                    ?: state.currentChapterTitle.ifBlank { "Read aloud" }
                Text(
                    text = stylizeScriptText(voiceText),
                    style = typo.body.copy(fontSize = 12.sp).forScript(voiceText),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                BarButton(ShabekiIcons.SkipPrevious, "Previous sentence", inkPrimary, onPrev)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .semantics { contentDescription = if (state.isSpeaking) "Pause read aloud" else "Resume read aloud" }
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (state.isSpeaking) "Pause read aloud" else "Play read aloud",
                            onClick = onTogglePlay
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isSpeaking) ShabekiIcons.Pause else ShabekiIcons.PlayArrow,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                BarButton(ShabekiIcons.SkipNext, "Next sentence", inkPrimary, onNext)
                BarButton(ShabekiIcons.Close, "Stop read aloud", inkMuted, onStop)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val speedText = "${String.format(java.util.Locale.US, "%.2g", state.speed)}× speed"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(inkPrimary.copy(alpha = 0.08f))
                        .semantics { contentDescription = "Read aloud speed $speedText" }
                        .clickable(role = Role.Button, onClickLabel = "Change read aloud speed", onClick = onCycleSpeed)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(speedText, style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = accent)
                }
                val sleepText = when {
                    sleepRemainingSec != null && sleepRemainingSec > 0 ->
                        "Sleep ${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}"
                    sleepTimerOption != SleepTimerOption.OFF ->
                        "Sleep ${sleepTimerOption.label}"
                    else -> "Sleep timer"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(inkPrimary.copy(alpha = 0.08f))
                        .semantics { contentDescription = "Shared $sleepText" }
                        .clickable(role = Role.Button, onClickLabel = "Cycle shared sleep timer", onClick = onCycleSleep)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(sleepText, style = typo.body.copy(fontSize = 12.sp), color = inkPrimary)
                }
            }
        }
    }
}

@Composable
private fun SelectionActionChip(
    icon: ImageVector,
    label: String,
    ink: Color,
    chipBg: Color,
    onClick: () -> Unit
) {
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(chipBg)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(label, style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = ink)
    }
}

@Composable
private fun CoverTitlePage(
    book: BookItem,
    palette: ReaderPalette,
    onBeginReading: () -> Unit
) {
    val context = LocalContext.current
    val typo = LocalShabekiTypography.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragAccum < -60f) onBeginReading()
                        dragAccum = 0f
                    }
                ) { _, dragAmount ->
                    dragAccum += dragAmount
                }
            }
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AsyncImage(
            model = remember(book.coverUri) {
                ImageRequest.Builder(context)
                    .data(book.coverUri)
                    .size(720)
                    .crossfade(false)
                    .build()
            },
            contentDescription = "Book cover: ${book.title}",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .shadow(6.dp, RoundedCornerShape(6.dp))
                .clip(RoundedCornerShape(6.dp))
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stylizeScriptText(book.title, useSerif = true),
            style = typo.trackHeadline.copy(fontSize = 24.sp, lineHeight = 30.sp).forScript(book.title, useSerif = true),
            color = palette.inkPrimary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(book.author),
            style = typo.body.copy(fontSize = 15.sp).forScript(book.author),
            color = palette.inkMuted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accent)
                .semantics { contentDescription = "Begin reading ${book.title}" }
                .clickable(role = Role.Button, onClickLabel = "Begin reading", onClick = onBeginReading)
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Start reading",
                style = typo.uiMicro,
                color = palette.onAccent
            )
        }
    }
}
