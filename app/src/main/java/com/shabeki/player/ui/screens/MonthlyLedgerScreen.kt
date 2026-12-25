package com.shabeki.player.ui.screens

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.FinishedBook
import com.shabeki.player.data.source.LedgerMonthLogs
import com.shabeki.player.data.source.MonthArtist
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.data.source.MonthRecordCopy
import com.shabeki.player.data.source.MonthRecordEngine
import com.shabeki.player.data.source.MonthSongs
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.NotePart
import com.shabeki.player.data.source.RecordPick
import com.shabeki.player.data.source.RecordSession
import com.shabeki.player.data.source.SongFinder
import com.shabeki.player.data.source.SongSheet
import com.shabeki.player.ui.components.FadeSwap
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.MonthDial
import com.shabeki.player.ui.components.MonthTableState
import com.shabeki.player.ui.components.MonthTurntable
import com.shabeki.player.ui.components.PressedRecord
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.SharedAxisSwap
import com.shabeki.player.ui.components.TableLayout
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.hash01
import com.shabeki.player.ui.components.keyBed
import com.shabeki.player.ui.components.labelInkFor
import com.shabeki.player.ui.components.lampPool
import com.shabeki.player.ui.components.paperGrainBackground
import com.shabeki.player.ui.components.pressRecord
import com.shabeki.player.ui.components.rememberForward
import com.shabeki.player.ui.components.rememberMonthTable
import com.shabeki.player.ui.theme.KissaNightColors
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.MidnightDostoyColors
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.NewsreaderMastheadFamily
import com.shabeki.player.ui.theme.ShabekiMotion
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.hasHue
import com.shabeki.player.ui.theme.obiInkFor
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth
import java.time.format.TextStyle as MonthNameStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The reading side is lit by the green lamp of the reading room. */
private val ReadingNight = MidnightDostoyColors.copy(lamp = Color(0xFF8FD9BD))

private val PageMargin = 20.dp
private val PageWidth = 560.dp

/**
 * A month, pressed as a record. One turn of the groove is a day, and it stands up wherever music was
 * playing; the other side holds the month's reading as shelves of spines. The page is a listening bar
 * with the lights down at any hour, so it brings its own night colours.
 *
 * The record can be played: the month's songs, or those of a day or an artist picked out on it. [session]
 * is what was last started here, [playing] the song that is on, wherever it was started.
 */
@Composable
fun MonthlyLedgerScreen(
    yearMonth: String,
    monthLogs: StateFlow<LedgerMonthLogs?>,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    dailyReadingStats: List<DailyReadingStat>,
    tracks: List<Track>,
    resolveCoverResId: (String?) -> Int,
    coverSeed: suspend (Track) -> Color?,
    onBack: () -> Unit,
    onShiftMonth: (Long) -> Unit,
    onShare: (MonthRecord, Boolean) -> Unit,
    listenerProfile: ListenerProfile,
    onEditProfile: () -> Unit,
    onToggleGuestMode: (Boolean) -> Unit,
    session: RecordSession?,
    playing: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlay: (RecordSession, List<Track>, Int) -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var reading by rememberSaveable { mutableStateOf(false) }
    val table = rememberMonthTable(reading)
    val shownMonth = rememberShownMonth(
        yearMonth, monthLogs, savedBooks, bookProgressMap, dailyReadingStats, tracks, table
    )
    val shown by shownMonth
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    // Where on this record the song that is on was found, if it is being played off it.
    val at = session
        ?.takeIf { it.yearMonth == yearMonth && it.yearMonth == shown?.record?.yearMonth }
        ?.let { played -> playing?.let { played.places[it.id] } }
    LaunchedEffect(table, at, isPlaying) { table.follow(at, sounding = at != null && isPlaying) }

    fun play(sheet: SongSheet, from: Track? = null) {
        val songs = sheet.songs
        if (songs.isEmpty()) return
        table.expectTouch()
        onPlay(sheet.session, songs, songs.indexOfFirst { it.id == from?.id }.coerceAtLeast(0))
    }

    CompositionLocalProvider(LocalShabekiColors provides (if (table.reading) ReadingNight else KissaNightColors)) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .drawBehind { drawRect(roomColor(table)) }
                .paperGrainBackground(forceDarkContrast = true)
                // This also keeps touches on the page's blank parts from reaching what lies under it.
                .pointerInput(table) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        table.hurry()
                    }
                }
        ) {
            val layout = remember(maxWidth) { TableLayout(maxWidth) }
            val statusBar = WindowInsets.statusBars
            val measurer = rememberTextMeasurer()
            val lineWidth = with(LocalDensity.current) { (minOf(maxWidth, PageWidth) - PageMargin * 2).roundToPx() - 2 }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PageKeys(
                    yearMonth = yearMonth,
                    shown = shown,
                    onBack = onBack,
                    onShiftMonth = onShiftMonth,
                    onShare = { shown?.let { onShare(it.record, table.reading) } }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lampPool(
                            color = {
                                lerp(Color(0xFFFFB761), Color(0xFF74C2A6), table.flip.value)
                                    .copy(alpha = 0.11f * table.lamp.value)
                            },
                            radius = layout.radius * 1.9f,
                            centerY = layout.centerY
                        )
                ) {
                    Masthead(yearMonth, layout, table)
                    MonthTurntable(table, layout, scrolled = { scroll.value.toFloat() })
                }
                shown?.let { on ->
                    val record = on.record
                    val told = MonthRecordCopy.unbroken(lineFor(record, table))
                    val pick = RecordPick(table.day, table.artist)
                    val sung = playing?.takeIf { !table.reading && (pick.isWholeMonth || pick == session?.pick) }
                    val line = if (at != null && sung != null) {
                        // Songs follow each other by themselves, and the dial is not to move when they do.
                        remember(record, sung.title, sung.artist, at, lineWidth, measurer) {
                            fun set(line: String) = measurer.measure(
                                text = stylizeScriptText(line, useSerif = true),
                                style = LineStyle.forScript(line),
                                constraints = Constraints(maxWidth = lineWidth)
                            )
                            MonthRecordCopy.unbroken(
                                MonthRecordCopy.playingLine(record, sung.title, sung.artist, at) {
                                    set(MonthRecordCopy.unbroken(it)).lineCount <= 2
                                }
                            )
                        }
                    } else {
                        told
                    }
                    Column(
                        modifier = Modifier
                            .widthIn(max = PageWidth)
                            .padding(horizontal = PageMargin)
                            .graphicsLayer { alpha = table.words.value }
                    ) {
                        // There is always room for two lines, so that the dial keeps its place under a
                        // finger; a single one stands close to the dial it speaks for.
                        val twoLines = with(LocalDensity.current) { LineStyle.lineHeight.toDp() * 2 }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp, bottom = 12.dp)
                                .heightIn(min = twoLines),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                text = stylizeScriptText(line, useSerif = true),
                                style = LineStyle.forScript(line),
                                color = LocalShabekiColors.current.onSurface,
                                maxLines = if (line == told) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    MonthDial(
                        table = table,
                        pressed = on.pressed,
                        spoken = told,
                        modifier = Modifier
                            .widthIn(max = PageWidth)
                            .padding(horizontal = PageMargin)
                            .graphicsLayer { alpha = table.lamp.value }
                    )
                    Spacer(Modifier.height(14.dp))
                    DeckKeys(
                        reading = table.reading,
                        onChoose = {
                            reading = it
                            table.show(it)
                        },
                        modifier = Modifier
                            .widthIn(max = PageWidth)
                            .padding(horizontal = PageMargin)
                            .graphicsLayer { alpha = table.lamp.value }
                    ) { width ->
                        StartKey(
                            on = on,
                            table = table,
                            current = session?.pick?.takeIf { at != null },
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            onStart = { pick ->
                                // The songs are on the first side.
                                reading = false
                                table.show(false)
                                scope.launch {
                                    // Those of what was picked out a moment ago may still be on their way.
                                    withTimeoutOrNull(1_000L) {
                                        snapshotFlow { shownMonth.value?.sheet }.filterNotNull()
                                            .first { it.yearMonth == yearMonth && it.pick == pick }
                                    }?.let { play(it) }
                                }
                            },
                            onToggle = onTogglePlay,
                            modifier = Modifier.width(width)
                        )
                    }
                    val face = Face(on, table.reading)
                    SharedAxisSwap(
                        targetState = face,
                        forward = rememberForward(face.place),
                        label = "ledgerFace",
                        contentKey = { it.place },
                        modifier = Modifier
                            .widthIn(max = PageWidth)
                            .fillMaxWidth()
                    ) { (month, readingSide) ->
                        val pressed = month.pressed
                        Column(modifier = Modifier.padding(horizontal = PageMargin)) {
                            if (readingSide) {
                                BookPile(
                                    record = pressed.record,
                                    onPick = { day ->
                                        table.tick(HapticFeedbackType.VirtualKey)
                                        table.pick(day - 1)
                                        scope.launch { scroll.animateScrollTo(0, ShabekiMotion.unhurried()) }
                                    }
                                )
                                Notes(
                                    parts = remember(pressed) { MonthRecordCopy.readingNotes(pressed.record) },
                                    key = if (pressed.record.hasReading) {
                                        MonthRecordCopy.readingKey(pressed.shelves.minutesPerSpine)
                                    } else {
                                        null
                                    }
                                )
                            } else {
                                SongSleeve(
                                    on = month,
                                    tracks = tracks,
                                    coverSeed = coverSeed,
                                    playing = playing?.id?.takeIf { at != null },
                                    running = isPlaying || isBuffering,
                                    onPlay = { track ->
                                        table.tick(HapticFeedbackType.VirtualKey)
                                        if (at != null && track.id == playing?.id) onTogglePlay() else play(month.sheet, track)
                                    }
                                )
                                SleevePile(
                                    record = pressed.record,
                                    tracks = tracks,
                                    resolveCoverResId = resolveCoverResId,
                                    coverSeed = coverSeed,
                                    lit = table.artist,
                                    onPick = { name ->
                                        val out = name == table.artist
                                        table.tick(HapticFeedbackType.VirtualKey)
                                        table.light(if (out) null else name)
                                        // The answer is up on the record: that is where the artist's month lights up.
                                        if (!out) scope.launch { scroll.animateScrollTo(0, tween(620, easing = ShabekiMotion.Emphasized)) }
                                    }
                                )
                                Notes(
                                    parts = remember(pressed) { MonthRecordCopy.listeningNotes(pressed.record) },
                                    key = if (pressed.record.hasListening) MonthRecordCopy.listeningKey(pressed.record) else null
                                )
                            }
                        }
                    }
                    BelongsTo(
                        profile = listenerProfile,
                        ink = Color(labelInkFor(record)).copy(alpha = 1f),
                        onEdit = onEditProfile,
                        onEndGuestMode = { onToggleGuestMode(false) },
                        modifier = Modifier
                            .widthIn(max = PageWidth)
                            .padding(horizontal = PageMargin)
                    )
                    Spacer(Modifier.height(32.dp))
                }
            }
            // What scrolls up goes dark before it meets the clock and the battery.
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(LocalDensity.current) { statusBar.getTop(this).toDp() } + 10.dp)
                    .drawBehind {
                        if (scroll.value <= 0) return@drawBehind
                        val room = roomColor(table)
                        drawRect(Brush.verticalGradient(0f to room, 0.7f to room.copy(alpha = 0.86f), 1f to room.copy(alpha = 0f)))
                    }
            )
        }
    }
}

private fun roomColor(table: MonthTableState): Color =
    lerp(KissaNightColors.surface, ReadingNight.surface, table.flip.value)

/** What lies on the table, and the songs of whatever is picked out on it. */
@Immutable
private data class ShownMonth(val pressed: PressedRecord, val sheet: SongSheet) {
    val record: MonthRecord get() = pressed.record
}

/** What the lower half of the page shows: which month, and which side of it. */
@Immutable
private data class Face(val month: ShownMonth, val reading: Boolean) {
    /** Later months and the second side both lie further on. */
    val place: String get() = "${month.record.yearMonth}${if (reading) "b" else "a"}"
}

/**
 * Presses the month's record away from the main thread, and lays it on the table: the old one is
 * lifted off as soon as another month is asked for. Its songs come with it, and change with what is
 * picked out on the table.
 */
@Composable
private fun rememberShownMonth(
    yearMonth: String,
    monthLogs: StateFlow<LedgerMonthLogs?>,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    dailyReadingStats: List<DailyReadingStat>,
    tracks: List<Track>,
    table: MonthTableState
): State<ShownMonth?> {
    val context = LocalContext.current
    val logs by monthLogs.collectAsStateWithLifecycle()
    val pressed by produceState<PressedRecord?>(null, logs, savedBooks, bookProgressMap, dailyReadingStats) {
        val month = logs ?: return@produceState
        value = withContext(Dispatchers.Default) {
            pressRecord(
                context,
                MonthRecordEngine.build(
                    yearMonth = month.yearMonth,
                    logs = month.logs,
                    previousListeningMs = month.previousListeningMs,
                    savedBooks = savedBooks,
                    bookProgressMap = bookProgressMap,
                    dailyReadingStats = dailyReadingStats
                )
            )
        }
    }
    val finder by produceState<SongFinder?>(null, tracks) {
        value = withContext(Dispatchers.Default) { SongFinder(tracks) }
    }
    val shown = remember { mutableStateOf<ShownMonth?>(null) }
    var later by remember { mutableStateOf(true) }
    LaunchedEffect(table, yearMonth) {
        val on = table.month
        if (on != null && on != yearMonth) {
            later = yearMonth > on
            table.takeOff(later)
        }
    }
    LaunchedEffect(table, pressed, yearMonth) {
        val next = pressed ?: return@LaunchedEffect
        if (next.record.yearMonth != yearMonth) return@LaunchedEffect
        val on = shown.value
        shown.value = if (on?.record?.yearMonth == yearMonth) {
            on.copy(pressed = next)
        } else {
            val songs = snapshotFlow { finder }.filterNotNull().first()
            ShownMonth(next, withContext(Dispatchers.Default) { MonthSongs.sheet(next.record, RecordPick(), songs) })
        }
        table.putOn(next, later)
    }
    LaunchedEffect(table, shown.value?.pressed, finder, yearMonth) {
        val on = shown.value ?: return@LaunchedEffect
        val songs = finder ?: return@LaunchedEffect
        // Once another month has been asked for, this one stays as it is until it is gone.
        if (on.record.yearMonth != yearMonth) return@LaunchedEffect
        snapshotFlow { if (table.reading) RecordPick() else RecordPick(table.day, table.artist) }.collectLatest { pick ->
            // The dial runs over many days on its way to one.
            if (shown.value?.sheet?.pick != pick) delay(140)
            val sheet = withContext(Dispatchers.Default) { MonthSongs.sheet(on.record, pick, songs) }
            shown.value = shown.value?.copy(sheet = sheet)
        }
    }
    return shown
}

private fun lineFor(record: MonthRecord, table: MonthTableState): String {
    val day = table.day
    val artist = table.artist?.takeIf { !table.reading }
        ?.let { name -> record.artists.firstOrNull { it.stat.artist == name } }
    return when {
        day != null && table.reading -> MonthRecordCopy.readingDay(record, day)
        day != null -> MonthRecordCopy.listeningDay(record, day)
        artist != null -> MonthRecordCopy.artistLine(artist)
        table.reading -> MonthRecordCopy.readingLine(record)
        else -> MonthRecordCopy.listeningLine(record)
    }
}

private val LineStyle = TextStyle(
    fontFamily = NewsreaderFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 23.sp,
    lineHeight = 29.sp,
    letterSpacing = (-0.15).sp,
    // Two lines of a length, never one word left over.
    lineBreak = LineBreak.Heading
)

// The top of the page

@Composable
private fun PageKeys(
    yearMonth: String,
    shown: ShownMonth?,
    onBack: () -> Unit,
    onShiftMonth: (Long) -> Unit,
    onShare: () -> Unit
) {
    val colors = LocalShabekiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PageMargin, end = PageMargin, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PageKey(ShabekiIcons.ArrowBack, "Back to settings", onBack)
        Text(
            text = yearMonth.substringBefore('-'),
            style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 21.sp),
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
                // The month's name says the year too.
                .clearAndSetSemantics { }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            PageKey(ShabekiIcons.ChevronLeft, "Earlier month", { onShiftMonth(-1L) })
            PageKey(
                ShabekiIcons.ChevronRight,
                "Later month",
                { onShiftMonth(1L) },
                enabled = yearMonth < MonthlyLedgerEngine.currentYearMonth()
            )
        }
        Spacer(Modifier.width(12.dp))
        PageKey(ShabekiIcons.Share, "Share this month", onShare, enabled = shown != null)
    }
}

@Composable
private fun PageKey(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    ShabekiKey(
        onClick = onClick,
        enabled = enabled,
        finish = KeyFinish.Cap,
        contentPadding = PaddingValues(0.dp),
        onClickLabel = label,
        modifier = Modifier.width(48.dp)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

/** The month's name, as wide as the page allows, standing on the far side of the record. */
@Composable
private fun Masthead(yearMonth: String, layout: TableLayout, table: MonthTableState) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    SharedAxisSwap(
        targetState = yearMonth,
        forward = rememberForward(yearMonth),
        label = "ledgerMonth",
        modifier = Modifier
            .fillMaxWidth()
            .height(layout.baseline + 32.dp)
            .graphicsLayer { alpha = table.lamp.value }
    ) { month ->
        val name = remember(month) { monthNameOf(month) }
        val style = remember(name, layout, density) {
            val base = TextStyle(
                fontFamily = NewsreaderMastheadFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.035).em
            )
            // Set at a size of 100 first, to see how wide it runs. The size is the page's, not the
            // reader's: larger text would only push the name off the screen.
            val trial = measurer.measure(
                name, base.copy(fontSize = with(density) { 100.dp.toSp() }), softWrap = false, maxLines = 1
            )
            val wide = with(density) { trial.size.width.toDp() }
            val size = min(layout.nameSize.value, 100f * layout.nameWidth.value / wide.value.coerceAtLeast(1f)).dp
            base.copy(fontSize = with(density) { size.toSp() })
        }
        Box(modifier = Modifier.fillMaxSize()) {
            Text(
                text = name,
                style = style,
                color = LocalShabekiColors.current.onSurface,
                textAlign = TextAlign.Center,
                softWrap = false,
                maxLines = 1,
                overflow = TextOverflow.Visible,
                modifier = Modifier
                    .fillMaxWidth()
                    .baselineAt(layout.baseline)
                    .semantics {
                        heading()
                        contentDescription = "$name ${month.substringBefore('-')}"
                    }
            )
        }
    }
}

private fun monthNameOf(yearMonth: String): String = runCatching {
    YearMonth.parse(yearMonth).month.getDisplayName(MonthNameStyle.FULL, Locale.US)
}.getOrDefault(yearMonth)

/** Places a line of text so that its letters stand on [y], whatever the font's own spacing. */
private fun Modifier.baselineAt(y: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    val baseline = placeable[FirstBaseline]
    layout(placeable.width, 0) { placeable.place(0, y.roundToPx() - baseline) }
}

/**
 * The key beside those for the two sides. It plays the month, or whatever is picked out on the record, and
 * stops it again. [current] is what is being played off this record, if anything is.
 */
@Composable
private fun StartKey(
    on: ShownMonth,
    table: MonthTableState,
    current: RecordPick?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onStart: (RecordPick) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pick = if (table.reading) RecordPick() else RecordPick(table.day, table.artist)
    // What there is on a day is only known once the pointer has come to rest there.
    val something = on.record.songs.isNotEmpty() && (on.sheet.pick != pick || on.sheet.songs.isNotEmpty())
    val own = current != null && (pick.isWholeMonth || pick == current || !something)
    val running = own && (isPlaying || isBuffering)
    val label = if (running) "Pause" else "Play ${nameOf(pick, on.record)}"
    ShabekiKey(
        onClick = { if (own) onToggle() else onStart(pick) },
        enabled = own || something,
        finish = KeyFinish.Ivory,
        lamp = running,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
    ) {
        Box(modifier = Modifier.clearAndSetSemantics { contentDescription = label }) {
            ShabekiPlayPauseIcon(
                isPlaying = running,
                isBuffering = own && isBuffering,
                tint = LocalContentColor.current,
                size = 22.dp
            )
        }
    }
}

private fun nameOf(pick: RecordPick, record: MonthRecord): String =
    pick.day?.let { record.days.getOrNull(it) }?.let(MonthRecordCopy::dayName) ?: pick.artist ?: record.monthName

/** The keys of the deck in their bed: the record's two sides, and [start], which is given its width. */
@Composable
private fun DeckKeys(
    reading: Boolean,
    onChoose: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    start: @Composable (Dp) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val startWidth = (maxWidth * 0.17f).coerceIn(52.dp, 88.dp)
        // "Side A, listening" runs just under eight times as wide as its letters are high.
        val roomy = with(LocalDensity.current) { SideKeySize.toDp() } * 7.9f <= (maxWidth - startWidth - 20.dp) / 2 - 12.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .keyBed(currentPartColors(), cornerRadius = 8.dp)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            for (side in listOf(false, true)) {
                val label = when {
                    roomy -> if (side) "Side B, reading" else "Side A, listening"
                    else -> if (side) "Reading" else "Listening"
                }
                ShabekiKey(
                    onClick = { onChoose(side) },
                    finish = KeyFinish.Cap,
                    latched = reading == side,
                    lamp = reading == side,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    role = Role.Tab,
                    onClickLabel = label,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { selected = reading == side }
                ) {
                    Text(label, fontSize = SideKeySize, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            start(startWidth)
        }
    }
}

private val SideKeySize = 13.5.sp

// The songs

/** How many songs are printed on the sleeve before the rest is asked for. */
private const val FIRST_SONGS = 5

/**
 * The sleeve the record came in, stood on its ledge with the songs printed on the back: the month's, or
 * those of the day or the artist picked out. It is made of the board the pile's spines are made of.
 */
@Composable
private fun SongSleeve(
    on: ShownMonth,
    tracks: List<Track>,
    coverSeed: suspend (Track) -> Color?,
    playing: String?,
    running: Boolean,
    onPlay: (Track) -> Unit
) {
    val record = on.record
    if (record.songs.isEmpty()) return
    val place = record.artists.indexOfFirst { it.stat.artist == on.sheet.pick.artist }
    val print = if (place < 0) {
        Color(labelInkFor(record)).copy(alpha = 1f)
    } else {
        val artist = record.artists[place]
        val cover = remember(artist, tracks) { coverTrackFor(artist.cover, tracks) }
        rememberSleeveInk(cover, artist.stat.artist, coverSeed, coverShows = place == 0)
    }
    val ink = animateColorAsState(print, tween(420), label = "songSleeveInk")
    // As tall as the month's own list, so that nothing below it moves while the pointer runs over the days.
    var least by remember(record.yearMonth) { mutableIntStateOf(0) }
    Column(modifier = Modifier.padding(top = 24.dp)) {
        FadeSwap(
            targetState = on.sheet,
            contentKey = { it.pick },
            label = "songSheet",
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .fillMaxWidth()
                .printedBoard(ink)
                .paperGrainBackground(alpha = 0.08f, forceDarkContrast = true)
        ) { sheet ->
            SongList(sheet, record, playing, running, least, onHeight = { least = it }, onPlay = onPlay)
        }
        Ledge()
    }
}

@Composable
private fun SongList(
    sheet: SongSheet,
    record: MonthRecord,
    playing: String?,
    running: Boolean,
    least: Int,
    onHeight: (Int) -> Unit,
    onPlay: (Track) -> Unit
) {
    val typo = LocalShabekiTypography.current
    val scope = rememberCoroutineScope()
    val twentyFour = DateFormat.is24HourFormat(LocalContext.current)
    val day = sheet.pick.day?.let { record.days.getOrNull(it) }
    val artist = sheet.pick.artist
    val count = sheet.lines.size
    var all by remember { mutableStateOf(false) }
    var listed by remember { mutableIntStateOf(FIRST_SONGS) }
    LaunchedEffect(all, count) {
        if (!all) listed = FIRST_SONGS
        // A few more with every frame: a hundred at once would hold the page up.
        while (all && listed < count) {
            withFrameNanos { }
            listed += 3
        }
    }
    val head = remember { BringIntoViewRequester() }
    // The page runs on under the clock and the battery, where a title cannot be read.
    val covered = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this) + 36.dp.toPx() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { if (!all && sheet.pick.isWholeMonth) onHeight(it.height) }
            .heightIn(min = with(LocalDensity.current) { least.toDp() })
            .padding(top = 15.dp, bottom = 9.dp)
    ) {
        Row(
            modifier = Modifier
                .bringIntoViewRequester(head)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 16.dp)
        ) {
            val title = if (sheet.pick.isWholeMonth) "Most played songs" else nameOf(sheet.pick, record)
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = TextStyle(
                    fontFamily = NewsreaderFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    letterSpacing = (-0.2).sp
                ).forScript(title),
                color = SpinePaper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .alignByBaseline()
                    .semantics { heading() }
            )
            val time = day?.listeningMs ?: record.artists.firstOrNull { it.stat.artist == artist }?.stat?.totalMs ?: 0L
            if (time > 0L) {
                Text(
                    text = MonthRecordCopy.span(time),
                    style = typo.monoLabel.copy(fontSize = 13.sp),
                    color = SpinePaper.copy(alpha = 0.88f),
                    maxLines = 1,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = 12.dp)
                )
            }
        }
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 16.dp, top = 9.dp, bottom = 5.dp)
                .height(1.dp)
                .background(SpinePaper.copy(alpha = 0.3f))
        )
        if (count == 0) {
            Text(
                text = if ((day?.plays ?: 0) > 0) "Only the radio was on." else "No music that day.",
                style = SongStyle,
                color = SpinePaper.copy(alpha = 0.84f),
                modifier = Modifier.padding(start = 18.dp, end = 16.dp, top = 9.dp, bottom = 9.dp)
            )
        }
        for (index in 0 until minOf(count, if (all) listed else FIRST_SONGS)) {
            val line = sheet.lines[index]
            val track = sheet.tracks[index]
            key(line.song.title, line.song.artist) {
                val here = track != null && track.id == playing
                SongRow(
                    title = line.song.title,
                    // Under an artist's name the album says more than the name once again.
                    by = if (artist == null) line.song.artist else line.song.album,
                    aside = if (day == null) MonthRecordCopy.plays(line.times) else MonthRecordCopy.clock(line.first, twentyFour),
                    playable = track != null,
                    here = here,
                    running = here && running,
                    onClick = { track?.let(onPlay) }
                )
            }
        }
        if (count > FIRST_SONGS) {
            val label = if (all) "Show fewer" else "All $count songs"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button
                    ) {
                        all = !all
                        // Folded up again, the list is looked at from its top.
                        if (!all) scope.launch {
                            withFrameNanos { }
                            head.bringIntoView(Rect(0f, -covered, 1f, covered))
                        }
                    }
                    .padding(start = 18.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = label, style = typo.body.copy(fontWeight = FontWeight.Medium), color = SpinePaper)
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (all) ShabekiIcons.ExpandLess else ShabekiIcons.ExpandMore,
                    contentDescription = null,
                    tint = SpinePaper.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private val SongStyle = TextStyle(
    fontFamily = NewsreaderFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 18.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.1).sp
)

/** A song on the sleeve. A lamp stands by the one that is on; one that cannot be played any more is faded print. */
@Composable
private fun SongRow(
    title: String,
    by: String?,
    aside: String,
    playable: Boolean,
    here: Boolean,
    running: Boolean,
    onClick: () -> Unit
) {
    val touch = remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    // Set large, a title needs the whole line, and what stands beside it goes underneath.
    val large = LocalDensity.current.fontScale > 1.3f
    val small = LocalShabekiTypography.current.monoLabel.copy(fontSize = 13.sp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .drawBehind { if (held) drawRect(Color.Black.copy(alpha = 0.2f)) }
            .clickable(
                interactionSource = touch,
                indication = null,
                enabled = playable,
                role = Role.Button,
                onClickLabel = if (running) "Pause" else "Play",
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                if (here) selected = true
                if (!playable) stateDescription = "No longer in your library"
            }
            .padding(start = 18.dp, end = 16.dp, top = 5.dp, bottom = 5.dp)
            .alpha(if (playable) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = SongStyle.forScript(title),
                color = SpinePaper,
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (by != null) {
                Text(
                    text = stylizeScriptText(by, useSerif = true),
                    style = SongStyle.copy(fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 18.sp).forScript(by),
                    color = SpinePaper.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (large) Text(text = aside, style = small, color = SpinePaper.copy(alpha = 0.88f))
        }
        if (here) {
            Spacer(Modifier.width(12.dp))
            LampDot(on = running, size = 7.dp)
        }
        if (!large) {
            Text(
                text = aside,
                style = small,
                color = SpinePaper.copy(alpha = 0.88f),
                maxLines = 1,
                modifier = Modifier.padding(start = if (here) 9.dp else 12.dp)
            )
        }
    }
}

/** Board printed in one colour, lit from above and worn dark towards its two ends like the spines in the pile. */
private fun Modifier.printedBoard(ink: State<Color>): Modifier = drawWithCache {
    val print = lerp(ink.value, Color.Black, 0.12f)
    val corner = CornerRadius(1.5.dp.toPx())
    val hair = 1.dp.toPx()
    val worn = (7.dp.toPx() / size.width).coerceAtMost(0.4f)
    val board = Brush.verticalGradient(0f to lerp(print, Color.White, 0.06f), 1f to lerp(print, Color.Black, 0.18f))
    val ends = Brush.horizontalGradient(
        0f to Color.Black.copy(alpha = 0.34f),
        worn to Color.Transparent,
        1f - worn to Color.Transparent,
        1f to Color.Black.copy(alpha = 0.4f)
    )
    onDrawBehind {
        drawRoundRect(board, cornerRadius = corner)
        drawRoundRect(ends, cornerRadius = corner)
        drawRect(Color.White.copy(alpha = 0.2f), Offset(corner.x, 0f), Size(size.width - 2 * corner.x, hair))
    }
}

/** A brass rail for the sleeve to stand on, and what it throws on the wall below. */
@Composable
private fun Ledge() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .drawWithCache {
                val rail = 4.5.dp.toPx()
                val hair = 1.dp.toPx()
                val brass = Brush.verticalGradient(
                    0f to Color(0xFFB98F47), 0.55f to Color(0xFF8C6B2A), 1f to Color(0xFF4F3A17), endY = rail
                )
                val ends = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.45f),
                    0.12f to Color.Transparent,
                    0.88f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.5f)
                )
                val fall = Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent), startY = rail, endY = size.height
                )
                onDrawBehind {
                    drawRect(fall, Offset(hair * 6, rail), Size(size.width - 12 * hair, size.height - rail))
                    val shape = Size(size.width, rail)
                    drawRoundRect(brass, size = shape, cornerRadius = CornerRadius(hair))
                    drawRect(Color(0xFFEBD28F).copy(alpha = 0.75f), Offset(hair, 0f), Size(size.width - 2 * hair, hair * 0.8f))
                    drawRoundRect(ends, size = shape, cornerRadius = CornerRadius(hair))
                }
            }
    )
}

// The piles

/** Sleeves lie a little out of line with each other, the way a pile grows over a month. */
private val PileStart = intArrayOf(6, 10, 1, 7, 3)
private val PileEnd = intArrayOf(6, 2, 9, 0, 5)

private const val COVER_LEAN = 56f
private const val COVER_DISTANCE = 560f

/** How tall a square of [side] stands on screen once it is laid down with its near edge towards the viewer. */
private fun laidDownHeight(side: Dp, depth: Dp = side): Dp {
    val lean = COVER_LEAN / 180f * PI.toFloat()
    return (depth.value * cos(lean) * COVER_DISTANCE / (COVER_DISTANCE + depth.value * sin(lean))).dp
}

/** Something flat seen lying on top of a pile, [wide] across and [deep] going away from the viewer. */
@Composable
private fun LaidOnTop(modifier: Modifier = Modifier, depthOf: (Dp) -> Dp = { it }, content: @Composable (Dp, Dp) -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val wide = maxWidth
        val deep = depthOf(wide)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(laidDownHeight(wide, deep)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                    .size(wide, deep)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        rotationX = COVER_LEAN
                        cameraDistance = COVER_DISTANCE * density / 72f
                    }
            ) {
                content(wide, deep)
            }
        }
    }
}

@Composable
private fun PileTitle(text: String) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = NewsreaderFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.2).sp
        ),
        color = LocalShabekiColors.current.onSurface,
        modifier = Modifier
            .padding(top = 34.dp, bottom = 12.dp)
            .semantics { heading() }
    )
}

@Composable
private fun SleevePile(
    record: MonthRecord,
    tracks: List<Track>,
    resolveCoverResId: (String?) -> Int,
    coverSeed: suspend (Track) -> Color?,
    lit: String?,
    onPick: (String) -> Unit
) {
    if (record.artists.isEmpty()) return
    val covers = remember(record, tracks) { record.artists.map { coverTrackFor(it.cover, tracks) } }
    PileTitle("Most played artists")
    Column {
        LaidOnTop(
            modifier = Modifier
                .padding(start = PileStart[0].dp, end = PileEnd[0].dp)
                .clearAndSetSemantics { }
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    onPick(record.artists.first().stat.artist)
                }
        ) { _, _ ->
            TrackCoverImage(
                track = covers.first(),
                resolveCoverResId = resolveCoverResId,
                contentDescription = null,
                targetSizePx = 900,
                richFallback = true
            )
        }
        val most = record.artists.first().stat.totalMs.coerceAtLeast(1L).toFloat()
        record.artists.forEachIndexed { index, artist ->
            Sleeve(
                artist = artist,
                thickness = (46f + 34f * (artist.stat.totalMs / most).pow(0.7f)).dp,
                ink = rememberSleeveInk(covers[index], artist.stat.artist, coverSeed, coverShows = index == 0),
                index = index,
                pulled = lit == artist.stat.artist,
                dimmed = lit != null && lit != artist.stat.artist,
                onClick = { onPick(artist.stat.artist) }
            )
        }
        PileShadow()
    }
}

/** The library's own track for a play, or enough of one to show its cover when it has left the library. */
private fun coverTrackFor(entry: ListeningLogEntry, tracks: List<Track>): Track =
    tracks.firstOrNull { it.id == entry.trackId }
        ?: tracks.firstOrNull { it.artist == entry.artist && it.album == entry.album && entry.album.isNotBlank() }
        ?: run {
            val videoId = entry.trackId.removePrefix("ytm_").takeIf { it != entry.trackId && it.isNotBlank() }
            Track(
                id = entry.trackId,
                title = entry.title,
                artist = entry.artist,
                album = entry.album,
                catalogNumber = entry.catalogNumber,
                sideCode = "",
                durationMs = entry.durationPlayedMs,
                sourceType = entry.sourceType,
                mediaUri = "",
                artworkUri = videoId?.let { "https://i.ytimg.com/vi/$it/hq720.jpg" },
                ytmVideoId = videoId
            )
        }

/**
 * The colour a sleeve's spine is printed in: its cover's own, or a cloth picked for the artist where
 * that is not known. A cover in black and white would leave a pile of grey spines, so it only counts
 * for the sleeve whose cover is seen.
 */
@Composable
private fun rememberSleeveInk(
    track: Track,
    artist: String,
    coverSeed: suspend (Track) -> Color?,
    coverShows: Boolean
): Color {
    val cloth = remember(artist) { SpineCloths[(hash01(artist.hashCode()) * SpineCloths.size).toInt()] }
    val latest by rememberUpdatedState(coverSeed)
    val seed by produceState<Color?>(null, track.id, track.artworkUri) { value = latest(track) }
    val own = seed?.takeIf { coverShows || hasHue(it) }?.let { obiInkFor(it) }
    val ink by animateColorAsState(own ?: cloth, tween(420), label = "sleeveInk")
    return ink
}

private val SpineCloths = listOf(
    Color(0xFF2B4A5E), Color(0xFF7A2B2A), Color(0xFF5C6B4A), Color(0xFF7D5A2C),
    Color(0xFF3E3A52), Color(0xFF2F5E52), Color(0xFF6A3B4A), Color(0xFF45403A)
)

@Composable
private fun Sleeve(
    artist: MonthArtist,
    thickness: Dp,
    ink: Color,
    index: Int,
    pulled: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit
) {
    val time = MonthRecordCopy.span(artist.stat.totalMs)
    Spine(
        title = artist.stat.artist,
        thickness = thickness,
        ink = ink,
        index = index,
        pulled = pulled,
        dimmed = dimmed,
        clickLabel = if (pulled) "Show everyone's plays again" else "Show these plays on the record",
        spoken = "${artist.stat.artist}, $time",
        onClick = onClick
    ) {
        if (pulled) {
            LampDot(on = true, size = 7.dp)
            Spacer(Modifier.width(9.dp))
        }
        Text(
            text = time,
            style = LocalShabekiTypography.current.monoLabel.copy(fontSize = 13.sp),
            color = SpinePaper.copy(alpha = 0.88f),
            maxLines = 1
        )
    }
}

private val SpinePaper = Color(0xFFF5EDDD)

/** The side of a sleeve or a book in a pile, its name printed along it. A [pulled] one is slid out sideways. */
@Composable
private fun Spine(
    title: String,
    thickness: Dp,
    ink: Color,
    index: Int,
    pulled: Boolean,
    dimmed: Boolean,
    clickLabel: String,
    spoken: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val out = animateFloatAsState(
        targetValue = if (pulled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "spinePulled"
    )
    val shade = animateFloatAsState(if (dimmed) 0.46f else 0f, tween(320), label = "spineShade")
    val direction = if (index % 2 == 0) 1f else -1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PileStart[index % PileStart.size].dp, end = PileEnd[index % PileEnd.size].dp)
            .graphicsLayer { translationX = out.value * direction * 13.dp.toPx() }
            .heightIn(min = thickness)
            .drawWithCache {
                val corner = CornerRadius(1.5.dp.toPx())
                val hair = 1.dp.toPx()
                // Board is lit along its upper edge and worn dark towards its two ends.
                val board = Brush.verticalGradient(
                    0f to lerp(ink, Color.White, 0.13f),
                    0.1f to ink,
                    0.82f to ink,
                    1f to lerp(ink, Color.Black, 0.34f)
                )
                val ends = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.34f),
                    0.018f to Color.Transparent,
                    0.982f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.4f)
                )
                onDrawBehind {
                    drawRoundRect(board, cornerRadius = corner)
                    drawRoundRect(ends, cornerRadius = corner)
                    drawRect(Color.White.copy(alpha = 0.16f), Offset(corner.x, 0f), Size(size.width - 2 * corner.x, hair))
                    drawRect(Color.Black.copy(alpha = 0.42f), Offset(0f, size.height - hair), Size(size.width, hair))
                    if (shade.value > 0f) drawRoundRect(Color.Black.copy(alpha = shade.value), cornerRadius = corner)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) { selected = pulled }
            .padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Set large, a name needs the whole length of the spine, and what follows it goes underneath.
        val large = LocalDensity.current.fontScale > 1.3f
        val size = if (large) 19.sp else (thickness.value * 0.17f + 13f).sp
        val style = TextStyle(
            fontFamily = NewsreaderFamily,
            fontWeight = FontWeight.Medium,
            fontSize = size,
            lineHeight = size,
            letterSpacing = (-0.2).sp
        )
        val name: @Composable (Modifier) -> Unit = { place ->
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = style.forScript(title),
                color = SpinePaper.copy(alpha = if (dimmed) 0.62f else 1f),
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = place.semantics { contentDescription = spoken }
            )
        }
        val aside: @Composable () -> Unit = {
            Row(modifier = Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
        if (large) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 9.dp)) {
                name(Modifier)
                Spacer(Modifier.height(3.dp))
                aside()
            }
        } else {
            name(Modifier.weight(1f).padding(end = 12.dp))
            aside()
        }
    }
}

/** What the pile throws on the counter. */
@Composable
private fun PileShadow() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
            .drawWithCache {
                val fall = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
                val inset = 8.dp.toPx()
                onDrawBehind { drawRect(fall, Offset(inset, 0f), Size(size.width - 2 * inset, size.height)) }
            }
    )
}

private val BookCloths = listOf(
    Color(0xFF2C5748), Color(0xFF5E2D29), Color(0xFF6E522A), Color(0xFF2A3E55), Color(0xFF4B2F3C), Color(0xFF3C4E3B)
)

@Composable
private fun BookPile(record: MonthRecord, onPick: (Int) -> Unit) {
    // The one finished last lies on top.
    val books = remember(record) { record.finishedBooks.asReversed().take(6) }
    if (books.isEmpty()) return
    PileTitle("Finished")
    Column {
        books.first().book?.let { book ->
            LaidOnTop(
                modifier = Modifier
                    .padding(start = PileStart[0].dp, end = PileEnd[0].dp)
                    .clearAndSetSemantics { },
                depthOf = { it * (2f / 3f) }
            ) { wide, deep ->
                // A book lying with its spine to the viewer: the cover is turned on its side.
                Box(modifier = Modifier.size(wide, deep), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .requiredSize(deep, wide)
                            .graphicsLayer { rotationZ = -90f }
                    ) {
                        BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        books.forEachIndexed { index, finished -> FinishedSpine(finished, index, onPick) }
        PileShadow()
    }
}

@Composable
private fun FinishedSpine(finished: FinishedBook, index: Int, onPick: (Int) -> Unit) {
    val chance = remember(finished.bookId) { hash01(finished.bookId.hashCode()) }
    val on = "Finished on the ${MonthRecordCopy.ordinal(finished.dayOfMonth)}"
    Spine(
        title = finished.title,
        thickness = (50f + 16f * chance).dp,
        ink = BookCloths[(chance * BookCloths.size).toInt().coerceIn(0, BookCloths.size - 1)],
        index = index,
        pulled = false,
        dimmed = false,
        clickLabel = "Show that day on the record",
        spoken = "${finished.title}. $on",
        onClick = { onPick(finished.dayOfMonth) }
    ) {
        Text(
            text = MonthRecordCopy.ordinal(finished.dayOfMonth),
            style = LocalShabekiTypography.current.monoLabel.copy(fontSize = 13.sp),
            color = SpinePaper.copy(alpha = 0.88f),
            maxLines = 1
        )
    }
}

// The notes

@Composable
private fun Notes(parts: List<NotePart>, key: String?) {
    val colors = LocalShabekiColors.current
    if (parts.isNotEmpty()) {
        val text = remember(parts, colors) {
            buildAnnotatedString {
                parts.forEach { part ->
                    if (part.strong) {
                        withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Medium)) {
                            append(stylizeScriptText(MonthRecordCopy.unbroken(part.text), useSerif = true))
                        }
                    } else {
                        append(part.text)
                    }
                }
            }
        }
        Text(
            text = text,
            style = TextStyle(
                fontFamily = NewsreaderFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                lineHeight = 29.sp,
                lineBreak = LineBreak.Paragraph
            ),
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 26.dp)
        )
    }
    if (key != null) {
        Text(
            text = key,
            style = LocalShabekiTypography.current.body.copy(lineHeight = 21.sp, lineBreak = LineBreak.Paragraph),
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 18.dp)
        )
    }
}

// The foot of the page

/** Whose record it is, the way people used to write their name on a sleeve. */
@Composable
private fun BelongsTo(
    profile: ListenerProfile,
    ink: Color,
    onEdit: () -> Unit,
    onEndGuestMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val guest = profile.guestModePauseHistory
    val name = profile.displayName.trim().takeUnless { it.isEmpty() || it == ListenerProfile().displayName }
    val portrait = profile.avatarUri?.takeIf { it.isNotBlank() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 38.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!guest && (portrait != null || name != null)) {
            Portrait(portrait, initial = (name ?: "S").take(1).uppercase(), ink = ink)
            Spacer(Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp)
                .semantics(mergeDescendants = true) { }
        ) {
            Text(
                text = if (guest) "History is paused" else "This record belongs to",
                style = LocalShabekiTypography.current.body,
                color = colors.onSurfaceVariant
            )
            val title = if (guest) "Guest mode is on" else name ?: "No name yet"
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = TextStyle(
                    fontFamily = NewsreaderFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 21.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.2).sp
                ).forScript(title),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        ShabekiKey(
            onClick = if (guest) onEndGuestMode else onEdit,
            finish = KeyFinish.Cap,
            contentPadding = PaddingValues(horizontal = 16.dp),
            onClickLabel = if (guest) "Turn off guest mode" else "Edit your profile"
        ) {
            Text(
                text = if (guest) "Turn off" else if (name == null) "Add name" else "Edit",
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Portrait(uri: String?, initial: String, ink: Color) {
    var failed by remember(uri) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(ink)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        if (uri != null && !failed) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(uri).size(200).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 24.sp)
            Text(stylizeScriptText(initial, useSerif = true), style = style.forScript(initial), color = SpinePaper)
        }
    }
}
