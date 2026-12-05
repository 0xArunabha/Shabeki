package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinerNotesSheet(
    track: Track?,
    lyrics: List<LyricLine>,
    lyricsSynced: Boolean = true,
    lyricsSourceLabel: String = "",
    isLoadingLyrics: Boolean,
    positionMs: Long,
    lyricOffsetMs: Long,
    queue: List<Track>,
    initialTab: Int = 0,
    shuffleEnabled: Boolean = false,
    repeatMode: Int = 0,
    repeatOne: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    onToggleShuffle: () -> Unit = {},
    onToggleRepeatOne: () -> Unit = {},
    onAddToPlaylist: (() -> Unit)? = null,
    onToggleOffline: (() -> Unit)? = null,
    onSeekToMs: (Long) -> Unit,
    onNudgeLyrics: (Long) -> Unit,
    onResetLyricOffset: () -> Unit,
    onSelectQueueTrack: (Track) -> Unit,
    onDismiss: () -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit = {},
    onPlayVinylSides: () -> Unit = {},
    onShareTrackCard: (() -> Unit)? = null,
    autoplayEnabled: Boolean = true,
    onToggleAutoplay: () -> Unit = {},
    onStartRadio: (() -> Unit)? = null,
    positionMsFlow: StateFlow<Long>? = null,
    onRefreshLyrics: (() -> Unit)? = null,
    onOpenFullLyrics: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.outlineVariant)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Text(
                text = track?.sourceType?.badge ?: "Shabeki",
                style = typo.monoMicro,
                color = colors.primary
            )
            val titleText = track?.title ?: "Nothing playing"
            Text(
                text = stylizeScriptText(titleText, useSerif = true),
                style = typo.editorialSubhead.forScript(titleText, useSerif = true),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Editorial underline tab strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                val tabLabels = listOf(
                    "Lyrics",
                    "Notes",
                    "Queue (${queue.size})"
                )
                tabLabels.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    val tabFg by animateColorAsState(
                        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "linerTabFg"
                    )
                    Column(
                        modifier = Modifier
                            .shabekiTactilePress(pressedScale = 0.95f)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = label,
                            style = typo.uiMicro,
                            color = tabFg
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .background(if (active) colors.primary else Color.Transparent)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.55f))
            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(220)) { if (forward) it / 8 else -it / 8 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(150)) { if (forward) -it / 10 else it / 10 } + fadeOut(tween(150)))
                },
                label = "linerSheetTabTransition"
            ) { activeTab ->
                when (activeTab) {
                    0 -> LyricsTabContent(
                        lyrics = lyrics,
                        lyricsSynced = lyricsSynced,
                        lyricsSourceLabel = lyricsSourceLabel,
                        isLoading = isLoadingLyrics,
                        positionMs = positionMs + lyricOffsetMs,
                        positionMsFlow = positionMsFlow,
                        lyricOffsetMs = lyricOffsetMs,
                        onSeekToMs = onSeekToMs,
                        onNudgeLyrics = onNudgeLyrics,
                        onResetLyricOffset = onResetLyricOffset,
                        onRefreshLyrics = onRefreshLyrics,
                        onOpenFullLyrics = onOpenFullLyrics
                    )
                    1 -> LinerNotesTabContent(track = track)
                    2 -> QueueTabContent(
                        track = track,
                        queue = queue,
                        activeTrackId = track?.id,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        repeatOne = repeatOne,
                        isCachedOffline = isCachedOffline,
                        isDownloadingOffline = isDownloadingOffline,
                        autoplayEnabled = autoplayEnabled,
                        onToggleAutoplay = onToggleAutoplay,
                        onStartRadio = onStartRadio,
                        onToggleShuffle = onToggleShuffle,
                        onToggleRepeatOne = onToggleRepeatOne,
                        onAddToPlaylist = onAddToPlaylist,
                        onToggleOffline = onToggleOffline,
                        onSelectTrack = onSelectQueueTrack,
                        onMoveQueueItem = onMoveQueueItem,
                        onRemoveQueueItem = onRemoveQueueItem,
                        onClearQueue = onClearQueue,
                        onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                        onPlayVinylSides = onPlayVinylSides,
                        onShareTrackCard = onShareTrackCard
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    lyrics: List<LyricLine>,
    lyricsSynced: Boolean,
    lyricsSourceLabel: String,
    isLoading: Boolean,
    positionMs: Long,
    positionMsFlow: StateFlow<Long>? = null,
    lyricOffsetMs: Long,
    onSeekToMs: (Long) -> Unit,
    onNudgeLyrics: (Long) -> Unit,
    onResetLyricOffset: () -> Unit,
    onRefreshLyrics: (() -> Unit)? = null,
    onOpenFullLyrics: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    if (isLoading) {
        Text(
            text = "Loading lyrics…",
            style = typo.uiLabel,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp)
        )
        return
    }

    if (lyrics.isEmpty()) {
        Column(modifier = Modifier.padding(vertical = 18.dp)) {
            Text(
                text = "No lyrics found",
                style = typo.editorialSubhead,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "No lyrics were found for this song.",
                style = typo.body,
                color = colors.onSurfaceVariant
            )
            if (onRefreshLyrics != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OffsetBadge("Search again") { onRefreshLyrics() }
            }
        }
        return
    }

    val hasRealTimestamps = lyricsSynced && lyrics.any { it.timeMs >= 0L }
    if (!hasRealTimestamps) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Unsynced",
                    style = typo.uiMicro,
                    color = colors.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (lyricsSourceLabel.isNotBlank()) {
                        Text(
                            text = lyricsSourceLabel,
                            style = typo.monoMicro,
                            color = colors.outline
                        )
                    }
                    if (onRefreshLyrics != null) {
                        OffsetBadge("Retry sync") { onRefreshLyrics() }
                    }
                }
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = lyrics,
                    key = { idx, line -> "${idx}_${line.text.hashCode()}" }
                ) { _, line ->
                    val displayText = remember(line.text) { stylizeScriptText(line.text, useSerif = true) }
                    val lineStyle = remember(typo, line.text) {
                        typo.editorialSubhead.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal
                        ).forScript(line.text, useSerif = true)
                    }
                    Text(
                        text = displayText,
                        style = lineStyle,
                        color = colors.onSurface
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    val posFlowState = positionMsFlow?.collectAsStateWithLifecycle()
    val latestFallbackPos by rememberUpdatedState(positionMs)
    val latestOffsetMs by rememberUpdatedState(lyricOffsetMs)
    val readLivePosMs: () -> Long = remember(posFlowState) {
        { posFlowState?.value?.plus(latestOffsetMs) ?: latestFallbackPos }
    }
    val activeIdx by remember(lyrics, posFlowState) {
        derivedStateOf { LyricsTimingEngine.findActiveLineIndex(lyrics, readLivePosMs()) }
    }
    val listState = rememberLazyListState()
    var isUserDragging by remember { mutableStateOf(false) }
    var userBrowsing by remember(lyrics) { mutableStateOf(false) }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    isUserDragging = true
                    userBrowsing = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    isUserDragging = false
                }
            }
        }
    }
    LaunchedEffect(userBrowsing, isUserDragging) {
        if (userBrowsing && !isUserDragging) {
            snapshotFlow { listState.isScrollInProgress }.first { !it }
            delay(3200L)
            userBrowsing = false
        }
    }
    LaunchedEffect(activeIdx, userBrowsing, lyrics) {
        if (activeIdx >= 0 && !userBrowsing) {
            val targetIdx = (activeIdx - 1).coerceAtLeast(0)
            if (abs(targetIdx - listState.firstVisibleItemIndex) > 12) {
                listState.scrollToItem((targetIdx - 4).coerceAtLeast(0))
            }
            listState.animateScrollToItem(targetIdx)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Subtle timing offset nudge bar + source pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (lyricsSourceLabel.isNotBlank()) lyricsSourceLabel else "Timing offset",
                    style = typo.uiMicro,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (onRefreshLyrics != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRefreshLyrics)
                            .padding(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh lyrics",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (onOpenFullLyrics != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenFullLyrics)
                            .padding(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Fullscreen lyrics",
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OffsetBadge("-0.5s") { onNudgeLyrics(-500L) }
                val secText = "${if (lyricOffsetMs >= 0) "+" else ""}${"%.1f".format(lyricOffsetMs / 1000f)}s"
                OffsetBadge(secText, highlighted = lyricOffsetMs != 0L) { onResetLyricOffset() }
                OffsetBadge("+0.5s") { onNudgeLyrics(500L) }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = lyrics,
                    key = { idx, line -> "${idx}_${line.timeMs}_${line.text.hashCode()}" }
                ) { idx, line ->
                    val isActive = idx == activeIdx
                    val lineBgState = animateColorAsState(
                        targetValue = if (isActive) colors.primaryContainer.copy(alpha = 0.36f) else Color.Transparent,
                        animationSpec = tween(220),
                        label = "lyricRowBg"
                    )
                    val lineScaleState = animateFloatAsState(
                        targetValue = if (isActive) 1.015f else 0.985f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = 380f
                        ),
                        label = "lyricRowScale"
                    )
                    val isSecondaryAgent = line.agent == "v2"
                    val baseFontSize = when {
                        line.isBackground && isActive -> 15.sp
                        line.isBackground -> 13.5.sp
                        isActive -> 19.sp
                        else -> 16.sp
                    }
                    val textColor = when {
                        line.isBackground && isActive -> colors.onSurface.copy(alpha = 0.85f)
                        isActive -> colors.onSurface
                        else -> colors.onSurfaceVariant.copy(alpha = 0.68f)
                    }
                    val displayText = remember(line.text) { stylizeScriptText(line.text, useSerif = true) }
                    val rowStyle = remember(typo, baseFontSize, isActive, line.text) {
                        typo.editorialSubhead.copy(
                            fontSize = baseFontSize,
                            fontStyle = if (isActive) FontStyle.Italic else FontStyle.Normal,
                            fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                            fontFeatureSettings = "liga 0, clig 0"
                        ).forScript(line.text, useSerif = true)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val s = lineScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                            .shabekiTactilePress(pressedScale = 0.98f)
                            .clip(RoundedCornerShape(6.dp))
                            .drawBehind { drawRect(lineBgState.value) }
                            .clickable {
                                userBrowsing = false
                                onSeekToMs((line.timeMs - lyricOffsetMs).coerceAtLeast(0L))
                            }
                            .padding(
                                vertical = 6.dp,
                                horizontal = if (line.isBackground) 16.dp else 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isActive) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (isActive) colors.primary else colors.outlineVariant.copy(alpha = 0.3f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = if (isSecondaryAgent) Alignment.End else Alignment.Start
                        ) {
                            if (isActive && line.words.isNotEmpty()) {
                                WordTimedSheetLineText(
                                    line = line,
                                    positionProvider = readLivePosMs,
                                    style = rowStyle,
                                    litColor = colors.primary,
                                    unlitColor = colors.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            } else {
                                Text(
                                    text = displayText,
                                    style = rowStyle,
                                    color = textColor
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatTimecode(line.timeMs.coerceAtLeast(0L)),
                            style = typo.monoMicro,
                            color = if (isActive) colors.primary else colors.outline
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }

            if (userBrowsing && activeIdx >= 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primaryContainer)
                        .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable {
                            userBrowsing = false
                            scope.launch {
                                listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Current line",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun WordTimedSheetLineText(
    line: LyricLine,
    positionProvider: () -> Long,
    style: androidx.compose.ui.text.TextStyle,
    litColor: Color,
    unlitColor: Color
) {
    val livePosMs = positionProvider()
    val wordAnnotated = buildAnnotatedString {
        line.words.forEach { word ->
            val spoken = livePosMs >= word.startMs
            withStyle(
                SpanStyle(
                    color = if (spoken) litColor else unlitColor,
                    fontWeight = if (spoken) FontWeight.SemiBold else FontWeight.Normal
                )
            ) {
                append(word.text)
            }
        }
    }
    Text(text = wordAnnotated, style = style)
}

@Composable
private fun OffsetBadge(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) colors.primary else colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = typo.monoMicro,
            color = if (highlighted) colors.onPrimary else colors.onSurfaceVariant
        )
    }
}

@Composable
private fun LinerNotesTabContent(track: Track?) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    if (track == null) return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val cleanAudioDetail = remember(track.codecLabel) {
            track.codecLabel
                .replace(Regex("""\s*·?\s*\d+(\.\d+)?\s*k?hz""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*·?\s*\d+-bit""", RegexOption.IGNORE_CASE), "")
                .trim(' ', '·', ',')
                .ifBlank { track.formatShort.ifBlank { "Audio" } }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NoteBlock(label = "Artist", value = track.artist, modifier = Modifier.weight(1f))
            NoteBlock(label = "Album", value = track.album, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NoteBlock(label = "Audio details", value = cleanAudioDetail, modifier = Modifier.weight(1f))
            NoteBlock(label = "Source", value = track.sourceType.badge, modifier = Modifier.weight(1f))
        }
        if (track.linerNote.isNotBlank()) {
            NoteBlock(label = "Details", value = track.linerNote)
        }
    }
}

@Composable
private fun NoteBlock(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(12.dp)
    ) {
        Text(text = label, style = typo.uiMicro, color = colors.primary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = stylizeScriptText(value), style = typo.body.forScript(value), color = colors.onSurface)
    }
}

@Composable
private fun QueueTabContent(
    track: Track?,
    queue: List<Track>,
    activeTrackId: String?,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    repeatOne: Boolean,
    isCachedOffline: Boolean,
    isDownloadingOffline: Boolean,
    autoplayEnabled: Boolean,
    onToggleAutoplay: () -> Unit,
    onStartRadio: (() -> Unit)?,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    onToggleOffline: (() -> Unit)?,
    onSelectTrack: (Track) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSaveQueueAsPlaylist: (String) -> Unit,
    onPlayVinylSides: () -> Unit,
    onShareTrackCard: (() -> Unit)?
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val isRepeatActive = repeatMode != 0 || repeatOne
    val isRepeatSingle = repeatMode == 1 || (repeatMode == 0 && repeatOne)
    var showSaveDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save queue as playlist", style = typo.editorialSubhead) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = draftName.trim()
                        if (clean.isNotEmpty()) {
                            onSaveQueueAsPlaylist(clean)
                            draftName = ""
                            showSaveDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueModePill(
                label = if (shuffleEnabled) "Shuffle on" else "Shuffle",
                icon = Icons.Rounded.Shuffle,
                active = shuffleEnabled,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f)
            )
            QueueModePill(
                label = when {
                    isRepeatSingle -> "Repeat 1"
                    isRepeatActive -> "Repeat all"
                    else -> "Repeat"
                },
                icon = if (isRepeatSingle) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                active = isRepeatActive,
                onClick = onToggleRepeatOne,
                modifier = Modifier.weight(1f)
            )
            if (track != null && onAddToPlaylist != null) {
                QueueModePill(
                    label = "Playlist",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    active = false,
                    onClick = onAddToPlaylist,
                    modifier = Modifier.weight(1f)
                )
            }
            if (track != null && track.offlineCacheKey != null && onToggleOffline != null) {
                QueueModePill(
                    label = if (isCachedOffline) "Saved offline" else if (isDownloadingOffline) "Saving" else "Download",
                    icon = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    active = isCachedOffline || isDownloadingOffline,
                    onClick = onToggleOffline,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (queue.isNotEmpty()) {
                QueueModePill(
                    label = "Save list",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    active = false,
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.weight(1f)
                )
                QueueModePill(
                    label = "Clear",
                    icon = Icons.Rounded.DeleteSweep,
                    active = false,
                    onClick = onClearQueue,
                    modifier = Modifier.weight(1f)
                )
            }
            if (queue.size >= 4) {
                QueueModePill(
                    label = "Play in halves",
                    icon = Icons.Rounded.Album,
                    active = false,
                    onClick = onPlayVinylSides,
                    modifier = Modifier.weight(1f)
                )
            }
            if (onShareTrackCard != null) {
                QueueModePill(
                    label = "Share",
                    icon = Icons.Rounded.Share,
                    active = false,
                    onClick = onShareTrackCard,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueModePill(
                label = if (autoplayEnabled) "Autoplay on" else "Autoplay off",
                icon = Icons.Rounded.Repeat,
                active = autoplayEnabled,
                onClick = onToggleAutoplay,
                modifier = Modifier.weight(1f)
            )
            if (track != null && !track.isLiveStream && track.sourceType != SourceType.AUDIOBOOK && onStartRadio != null) {
                QueueModePill(
                    label = "Start radio",
                    icon = Icons.Rounded.Shuffle,
                    active = false,
                    onClick = onStartRadio,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        val haptic = LocalHapticFeedback.current
        val density = LocalDensity.current
        val swapStepPx = remember(density) { with(density) { 58.dp.toPx() } }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragTranslationY by remember { mutableFloatStateOf(0f) }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(
            items = queue,
            key = { idx, item ->
                val seenCount = queue.subList(0, idx).count { it.id == item.id }
                "${item.id}#$seenCount"
            }
        ) { idx, item ->
            val rowKey = remember(queue, idx, item.id) {
                val seenCount = queue.subList(0, idx).count { it.id == item.id }
                "${item.id}#$seenCount"
            }
            val isCurrent = item.id == activeTrackId
            val isDragging = draggingKey == rowKey
            val latestIdx by rememberUpdatedState(idx)
            val latestLastIdx by rememberUpdatedState(queue.lastIndex)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragTranslationY else 0f
                        val scale = if (isDragging) 1.02f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(if (isDragging) Modifier else Modifier.animateItem())
                    .shadow(if (isDragging) 6.dp else 0.dp, RoundedCornerShape(6.dp))
                    .shabekiTactilePress(pressedScale = 0.98f, enabled = !isDragging)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isCurrent) colors.surfaceContainerHigh else colors.surfaceContainer)
                    .then(
                        if (isDragging) Modifier.border(1.dp, colors.primary, RoundedCornerShape(6.dp))
                        else Modifier
                    )
                    .clickable { onSelectTrack(item) }
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(26.dp)
                            .background(colors.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = item.sideCode.ifBlank { "${idx + 1}" },
                    style = typo.monoBold,
                    color = if (isCurrent) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.width(34.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stylizeScriptText(item.title),
                        style = typo.ledgerTitle.forScript(item.title),
                        color = if (isCurrent) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = "${item.artist}, ${item.sourceType.badge}"
                    Text(
                        text = stylizeScriptText(metaLine),
                        style = typo.body.copy(fontSize = 12.sp).forScript(metaLine),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (item.isLiveStream) "Live" else formatTimecode(item.durationMs),
                    style = typo.monoLabel,
                    color = if (isCurrent) colors.primary else colors.onSurfaceVariant
                )
                if (queue.size > 1) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .pointerInput(rowKey) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        draggingKey = rowKey
                                        dragTranslationY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragTranslationY = 0f
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragTranslationY = 0f
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragTranslationY += dragAmount
                                        val cur = latestIdx
                                        val last = latestLastIdx
                                        if (dragTranslationY > swapStepPx * 0.65f && cur < last) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveQueueItem(cur, cur + 1)
                                            dragTranslationY -= swapStepPx
                                        } else if (dragTranslationY < -swapStepPx * 0.65f && cur > 0) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveQueueItem(cur, cur - 1)
                                            dragTranslationY += swapStepPx
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "Drag to reorder ${item.title}",
                            tint = if (isDragging) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClickLabel = "Remove ${item.title} from queue") {
                            onRemoveQueueItem(idx)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun QueueModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val pillBg by animateColorAsState(
        targetValue = if (active) colors.primary else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "queueModePillBg"
    )
    val pillFg by animateColorAsState(
        targetValue = if (active) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "queueModePillFg"
    )
    Row(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(8.dp))
            .background(pillBg)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = pillFg,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 12.sp),
            color = pillFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
