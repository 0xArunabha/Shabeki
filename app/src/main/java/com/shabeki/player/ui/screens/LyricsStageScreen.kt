package com.shabeki.player.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.lyrics.AutoSyncStatus
import com.shabeki.player.data.lyrics.LyricsParsers
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.lyrics.LyricSweepText
import com.shabeki.player.ui.components.lyrics.LyricsFocusView
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.components.lyrics.prewarmLyricSweepShader
import com.shabeki.player.ui.components.lyrics.rememberStageBackdropPhase
import com.shabeki.player.ui.components.lyrics.stageGlow
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

/** Non-active lines are laid out at the active size and scaled down, so activating a line never re-wraps text. */
private const val STAGE_INACTIVE_SCALE = 0.82f

/** Depth blur on lines around the active one (Android 12+, SMOOTH style only). dp per line of distance. */
private const val STAGE_BLUR_STEP_DP = 1.3f
private const val STAGE_BLUR_MAX_DP = 3.9f

/** How much of the cover colour bleeds into idle lines (SMOOTH style only). */
private const val STAGE_TINT_MIX = 0.24f

/** Spring stiffness of the follow-scroll, critically damped. Higher is snappier. */
private const val STAGE_SCROLL_STIFFNESS = 120f

@Composable
fun LyricsStageScreen(
    playback: PlaybackSnapshot,
    lyrics: List<LyricLine>,
    lyricsSynced: Boolean,
    lyricsSourceLabel: String,
    isLoadingLyrics: Boolean,
    lyricOffsetMs: Long,
    motionStyle: LyricsMotionStyle,
    albumSeedColor: Color?,
    positionMsFlow: StateFlow<Long>?,
    resolveCoverResId: (String?) -> Int,
    onSelectMotionStyle: (LyricsMotionStyle) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onNudgeLyrics: (Long) -> Unit,
    onResetLyricOffset: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onSaveEditedLyrics: (List<LyricLine>, Long) -> Unit,
    onResetEditedLyrics: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onShareLyricLines: ((List<String>) -> Unit)? = null,
    floatingLyricsEnabled: Boolean = false,
    onToggleFloatingLyrics: ((Boolean) -> Unit)? = null,
    autoSyncStatus: AutoSyncStatus = AutoSyncStatus.Idle,
    onAutoSync: (() -> Unit)? = null,
    isFocusMode: Boolean = false,
    romanizationEnabled: Boolean = true,
    albumBackdropPalette: AlbumBackdropPalette? = null,
    isFavorite: Boolean = false,
    onToggleFocusMode: ((Boolean) -> Unit)? = null,
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val track = playback.currentTrack
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reduceMotion = rememberReduceMotion()
    val smoothMotion = !reduceMotion && motionStyle == LyricsMotionStyle.SMOOTH

    // Compile the AGSL sweep once, off the main thread, before the first line goes active.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { prewarmLyricSweepShader() }
    }

    val posFlowState = positionMsFlow?.collectAsStateWithLifecycle()
    val latestFallbackPosMs by rememberUpdatedState(playback.positionMs)
    val latestOffsetMs by rememberUpdatedState(lyricOffsetMs)
    val readRawPosMs: () -> Long = remember(posFlowState) {
        { posFlowState?.value ?: latestFallbackPosMs }
    }
    val readEffectivePosMs: () -> Long = remember(posFlowState) {
        { (posFlowState?.value ?: latestFallbackPosMs) + latestOffsetMs }
    }
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)

    var isSyncEditorOpen by remember(track?.id) { mutableStateOf(false) }
    var isShareSelectionMode by remember(track?.id) { mutableStateOf(false) }
    var selectedIndices by remember(track?.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRawTextEditor by remember(track?.id) { mutableStateOf(false) }

    val hasRealTimestamps = remember(lyricsSynced, lyrics) {
        lyricsSynced && lyrics.any { it.timeMs >= 0L }
    }
    val activeIdx by remember(lyrics, hasRealTimestamps, readEffectivePosMs) {
        derivedStateOf {
            if (hasRealTimestamps) LyricsTimingEngine.findActiveLineIndex(lyrics, readEffectivePosMs()) else -1
        }
    }

    val optionsMenuContent: @Composable () -> Unit = {
        DropdownMenu(
            expanded = showMoreMenu,
            onDismissRequest = { showMoreMenu = false }
        ) {
            if (onToggleFocusMode != null) {
                DropdownMenuItem(
                    text = { Text(if (isFocusMode) "Layout: Scrolling stage" else "Layout: Focus poster") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        isShareSelectionMode = false
                        isSyncEditorOpen = false
                        onToggleFocusMode(!isFocusMode)
                        showMoreMenu = false
                    }
                )
            }
            if (onToggleRomanization != null) {
                DropdownMenuItem(
                    text = { Text("Romanized captions") },
                    trailingIcon = if (romanizationEnabled) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onToggleRomanization(!romanizationEnabled)
                        showMoreMenu = false
                    }
                )
            }
            if (onToggleFocusMode != null || onToggleRomanization != null) {
                HorizontalDivider()
            }
            LyricsMotionStyle.entries.forEach { preset ->
                DropdownMenuItem(
                    text = { Text("Style: ${preset.label}") },
                    trailingIcon = if (preset == motionStyle) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onSelectMotionStyle(preset)
                        showMoreMenu = false
                    }
                )
            }
            HorizontalDivider()
            if (isFocusMode && track != null) {
                DropdownMenuItem(
                    text = { Text("Timing & sync") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        isShareSelectionMode = false
                        isSyncEditorOpen = true
                        showMoreMenu = false
                    }
                )
            }
            if (onShareLyricLines != null && lyrics.isNotEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(if (isShareSelectionMode) "Cancel share selection" else "Share lines")
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        if (isFocusMode) onToggleFocusMode?.invoke(false)
                        isSyncEditorOpen = false
                        isShareSelectionMode = !isShareSelectionMode
                        selectedIndices = emptySet()
                        showMoreMenu = false
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Edit text and timestamps") },
                leadingIcon = {
                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    showRawTextEditor = true
                    showMoreMenu = false
                }
            )
            DropdownMenuItem(
                text = { Text("Search lyrics again") },
                leadingIcon = {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    onRefreshLyrics()
                    showMoreMenu = false
                }
            )
            if (onToggleFloatingLyrics != null) {
                DropdownMenuItem(
                    text = { Text("Floating lyrics") },
                    leadingIcon = {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = if (floatingLyricsEnabled) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onToggleFloatingLyrics(!floatingLyricsEnabled)
                        showMoreMenu = false
                    }
                )
            }
        }
    }

    val ambientSeed = albumSeedColor ?: colors.primary
    val stageWash = lerp(colors.primary, ambientSeed, 0.56f)
    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            stageWash.copy(alpha = if (colors.isDark) 0.24f else 0.14f),
            colors.surface,
            stageWash.copy(alpha = if (colors.isDark) 0.12f else 0.06f)
        )
    )

    val glowPhaseState = rememberStageBackdropPhase(running = smoothMotion && playback.isPlaying)
    val glowSecondary = remember(colors.primary, ambientSeed) { lerp(colors.primary, ambientSeed, 0.3f) }

    val dismissThresholdPx = remember(density) { with(density) { 76.dp.toPx() } }
    var pullY by remember { mutableFloatStateOf(0f) }
    val animatedPullY by animateFloatAsState(
        targetValue = pullY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "lyricsStagePull"
    )

    if (isFocusMode && !isSyncEditorOpen && !isShareSelectionMode && !showRawTextEditor) {
        LyricsFocusView(
            track = track,
            lyrics = lyrics,
            activeIdx = activeIdx,
            hasRealTimestamps = hasRealTimestamps,
            isPlaying = playback.isPlaying,
            isFavorite = isFavorite,
            isLoadingLyrics = isLoadingLyrics,
            romanizationEnabled = romanizationEnabled,
            smoothMotion = smoothMotion,
            motionStyle = motionStyle,
            durationMs = safeDuration,
            positionProvider = readRawPosMs,
            effectivePositionProvider = readEffectivePosMs,
            backdropPalette = albumBackdropPalette,
            albumSeedColor = albumSeedColor,
            resolveCoverResId = resolveCoverResId,
            onToggleFavorite = onToggleFavorite,
            onSkipPrevious = onSkipPrevious,
            onTogglePlayPause = onTogglePlayPause,
            onSkipNext = onSkipNext,
            onSeekToMs = onSeekToMs,
            onRefreshLyrics = onRefreshLyrics,
            onSwitchToStageList = { onToggleFocusMode?.invoke(false) },
            onOpenOptionsMenu = { showMoreMenu = true },
            optionsMenuContent = optionsMenuContent,
            onClose = onClose,
            onToggleRomanization = onToggleRomanization,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = animatedPullY }
            .background(colors.surface)
            .background(backdropBrush)
            .then(
                if (smoothMotion) {
                    Modifier.stageGlow(
                        primary = ambientSeed,
                        secondary = glowSecondary,
                        isDark = colors.isDark,
                        phase = { glowPhaseState.value }
                    )
                } else {
                    Modifier
                }
            )
            .clickable(enabled = false, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header with pull-down-to-close handle zone
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(onClose) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (pullY > dismissThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClose()
                            }
                            pullY = 0f
                        },
                        onDragCancel = { pullY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            pullY = (pullY + dragAmount).coerceIn(0f, dismissThresholdPx * 2f)
                        }
                    )
                }
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.outlineVariant.copy(alpha = 0.65f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shabekiTactilePress(pressedScale = 0.90f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceContainer.copy(alpha = 0.85f))
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClickLabel = "Close lyrics", onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close lyrics",
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    ) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track?.album ?: "Cover"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val titleStr = track?.title ?: "Nothing playing"
                        Text(
                            text = stylizeScriptText(titleStr, useSerif = true),
                            style = typo.editorialSubhead.copy(
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontStyle = FontStyle.Italic
                            ).forScript(titleStr, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val artistSub = buildString {
                            append(track?.artist.orEmpty().ifBlank { "Shabeki" })
                            if (lyricsSourceLabel.isNotBlank()) {
                                append(", ")
                                append(lyricsSourceLabel)
                            }
                        }
                        Text(
                            text = stylizeScriptText(artistSub),
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Focus stage switch pill + Sync editor toggle pill
                if (onToggleFocusMode != null && !isSyncEditorOpen && !isShareSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .shabekiTactilePress(pressedScale = 0.90f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClickLabel = "Focus lyrics view") {
                                onToggleFocusMode(true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = "Focus poster mode",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Sync editor toggle pill
                val syncLabel = when {
                    isSyncEditorOpen -> "Done"
                    lyricOffsetMs != 0L -> "${if (lyricOffsetMs > 0) "+" else ""}${"%.1f".format(lyricOffsetMs / 1000f)}s"
                    else -> "Sync"
                }
                Row(
                    modifier = Modifier
                        .shabekiTactilePress(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSyncEditorOpen || lyricOffsetMs != 0L) colors.primaryContainer
                            else colors.surfaceContainer.copy(alpha = 0.85f)
                        )
                        .border(
                            1.dp,
                            if (isSyncEditorOpen || lyricOffsetMs != 0L) colors.primary.copy(alpha = 0.45f)
                            else colors.outlineVariant.copy(alpha = 0.45f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            isShareSelectionMode = false
                            selectedIndices = emptySet()
                            isSyncEditorOpen = !isSyncEditorOpen
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isSyncEditorOpen) Icons.Rounded.Check else Icons.Rounded.Tune,
                        contentDescription = "Timing sync",
                        tint = if (isSyncEditorOpen || lyricOffsetMs != 0L) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = syncLabel,
                        style = typo.uiMicro,
                        color = if (isSyncEditorOpen || lyricOffsetMs != 0L) colors.primary else colors.onSurfaceVariant
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .shabekiTactilePress(pressedScale = 0.90f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { showMoreMenu = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Lyrics options",
                            tint = colors.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    optionsMenuContent()
                }
            }
        }

        // Main Stage Body (Normal / Share / Sync Editor)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoadingLyrics -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Loading lyrics…",
                            style = typo.editorialSubhead,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                isSyncEditorOpen && track != null -> {
                    LyricsSyncEditorPane(
                        track = track,
                        initialLines = lyrics,
                        lyricsSynced = lyricsSynced,
                        lyricOffsetMs = lyricOffsetMs,
                        sourceLabel = lyricsSourceLabel,
                        positionProvider = readRawPosMs,
                        autoSyncStatus = autoSyncStatus,
                        onAutoSync = onAutoSync,
                        onSeekToMs = onSeekToMs,
                        onNudgeOffset = onNudgeLyrics,
                        onResetOffset = onResetLyricOffset,
                        onOpenRawText = { showRawTextEditor = true },
                        onSave = { editedLines, editedOffset ->
                            onSaveEditedLyrics(editedLines, editedOffset)
                            isSyncEditorOpen = false
                        },
                        onResetToFetched = {
                            onResetEditedLyrics()
                            isSyncEditorOpen = false
                        },
                        onCancel = { isSyncEditorOpen = false }
                    )
                }

                lyrics.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No lyrics found",
                            style = typo.trackHeadline,
                            color = colors.onSurface
                        )
                        Text(
                            text = "No lyrics were found for this song.",
                            style = typo.body,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StageActionChip("Search again", onClick = onRefreshLyrics)
                            StageActionChip("Add lyrics") { showRawTextEditor = true }
                        }
                    }
                }

                else -> {
                    val listState = rememberLazyListState()
                    var isUserDragging by remember { mutableStateOf(false) }
                    var userBrowsing by remember(track?.id) { mutableStateOf(false) }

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
                    // Velocity lives outside the effect so a new line mid-scroll continues the motion instead of
                    // restarting from rest (the old animateScrollToItem lost its velocity on every cancel).
                    val scrollVelocity = remember(track?.id) { FloatArray(1) }
                    LaunchedEffect(activeIdx, userBrowsing, hasRealTimestamps, isShareSelectionMode, track?.id, reduceMotion) {
                        if (!hasRealTimestamps || activeIdx < 0 || userBrowsing || isShareSelectionMode) {
                            return@LaunchedEffect
                        }
                        val target = activeIdx
                        val initialInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                        if (initialInfo == null) {
                            // Off screen (seek, or first open): bring it in, then let the spring finish the job.
                            scrollVelocity[0] = 0f
                            if (abs(target - listState.firstVisibleItemIndex) > 12) {
                                listState.scrollToItem((target - 4).coerceAtLeast(0))
                            }
                            listState.animateScrollToItem(target)
                            return@LaunchedEffect
                        }
                        if (reduceMotion) {
                            scrollVelocity[0] = 0f
                            listState.scrollBy(initialInfo.offset.toFloat())
                            return@LaunchedEffect
                        }

                        // Spring-follow: each frame, pull the active line towards the top anchor with a
                        // critically damped spring. The target is re-read every frame, so row heights
                        // changing underneath us can't leave the scroll aiming at a stale position.
                        val damping = 2f * sqrt(STAGE_SCROLL_STIFFNESS)
                        var lastNanos = 0L
                        var stalled = 0
                        while (true) {
                            val now = withFrameNanos { it }
                            val remaining = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == target }
                                ?.offset?.toFloat() ?: break
                            val v = scrollVelocity[0]
                            if (abs(remaining) < 0.6f && abs(v) < 8f) break
                            val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.034f)
                            lastNanos = now
                            val nv = v + (STAGE_SCROLL_STIFFNESS * remaining - damping * v) * dt
                            scrollVelocity[0] = nv
                            val step = nv * dt
                            val consumed = listState.scrollBy(step)
                            if (abs(step) > 0.05f && abs(consumed) < 0.01f) {
                                stalled++
                                if (stalled > 3) break
                            } else {
                                stalled = 0
                            }
                        }
                        scrollVelocity[0] = 0f
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val topPad = (maxHeight * 0.28f).coerceAtLeast(72.dp)
                        val bottomPad = (maxHeight * 0.44f).coerceAtLeast(160.dp)

                        val litColor = remember(colors.onSurface, colors.primary) {
                            lerp(colors.onSurface, colors.primary, 0.28f)
                        }
                        val unlitActiveColor = colors.onSurface.copy(alpha = 0.34f)
                        // Idle lines pick up a little of the cover colour in SMOOTH style.
                        val pastColor = remember(colors.onSurfaceVariant, ambientSeed, smoothMotion) {
                            val base = colors.onSurfaceVariant.copy(alpha = 0.45f)
                            if (smoothMotion) lerp(base, ambientSeed.copy(alpha = 0.45f), STAGE_TINT_MIX) else base
                        }
                        val futureColor = remember(colors.onSurfaceVariant, ambientSeed, smoothMotion) {
                            val base = colors.onSurfaceVariant.copy(alpha = 0.72f)
                            if (smoothMotion) lerp(base, ambientSeed.copy(alpha = 0.72f), STAGE_TINT_MIX) else base
                        }

                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 22.dp, end = 22.dp),
                            // Idle lines are laid out at the active size and drawn smaller, so synced lyrics need
                            // less gap between rows than the old per-state font sizes did.
                            verticalArrangement = Arrangement.spacedBy(if (hasRealTimestamps) 8.dp else 18.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (isShareSelectionMode) {
                                item(key = "shareHint") {
                                    Text(
                                        text = "Tap up to 5 lines to share a quote card.",
                                        style = typo.uiLabel,
                                        color = colors.primary,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            } else if (!hasRealTimestamps) {
                                item(key = "unsyncedHeader") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Unsynced lyrics",
                                            style = typo.uiMicro,
                                            color = colors.primary
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StageActionChip("Tap to sync") { isSyncEditorOpen = true }
                                            StageActionChip("Retry sync", onClick = onRefreshLyrics)
                                        }
                                    }
                                }
                            }

                            itemsIndexed(
                                items = lyrics,
                                key = { idx, line -> "${idx}_${line.timeMs}_${line.text.hashCode()}" }
                            ) { idx, line ->
                                val isActive = hasRealTimestamps && idx == activeIdx
                                val isPast = hasRealTimestamps && idx < activeIdx
                                val isSelected = idx in selectedIndices
                                val nextStart = remember(lyrics, idx) {
                                    LyricsTimingEngine.resolveNextLineStartMs(lyrics, idx)
                                }
                                val distance = if (hasRealTimestamps && activeIdx >= 0) abs(idx - activeIdx) else 0
                                val motionOn = !reduceMotion && motionStyle != LyricsMotionStyle.STATIC
                                val targetScale = when {
                                    !hasRealTimestamps || isActive -> 1f
                                    else -> STAGE_INACTIVE_SCALE
                                }
                                val animScaleState = animateFloatAsState(
                                    targetValue = targetScale,
                                    animationSpec = if (motionOn) {
                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)
                                    } else {
                                        snap()
                                    },
                                    label = "stageLineScale"
                                )
                                val targetAlpha = when {
                                    isShareSelectionMode || !hasRealTimestamps -> 1f
                                    isActive -> 1f
                                    userBrowsing || !smoothMotion -> 0.86f
                                    distance >= 3 -> 0.44f
                                    distance == 2 -> 0.62f
                                    else -> 0.80f
                                }
                                val animAlphaState = animateFloatAsState(
                                    targetValue = targetAlpha,
                                    animationSpec = if (motionOn) tween(220) else snap(),
                                    label = "stageLineAlpha"
                                )
                                // Depth blur: grows with distance from the active line. Off while the user
                                // browses (so they can read), in share mode, on Plain/Classic, and below Android 12.
                                val targetBlurDp = when {
                                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> 0f
                                    !smoothMotion || userBrowsing || isShareSelectionMode -> 0f
                                    !hasRealTimestamps || isActive -> 0f
                                    else -> (distance * STAGE_BLUR_STEP_DP).coerceAtMost(STAGE_BLUR_MAX_DP)
                                }
                                val animBlurState = animateFloatAsState(
                                    targetValue = targetBlurDp,
                                    animationSpec = if (motionOn) tween(260) else snap(),
                                    label = "stageLineBlur"
                                )

                                val isSecondaryAgent = line.agent == "v2"
                                val textAlign = if (isSecondaryAgent) TextAlign.End else TextAlign.Start
                                // One fixed style per line, independent of whether it is active. The size
                                // hierarchy comes from the graphicsLayer scale above, so going active never
                                // re-measures or re-wraps the text and never shifts the lines below it.
                                val lineStyle = remember(typo, line.isBackground, hasRealTimestamps) {
                                    typo.editorialSubhead.copy(
                                        fontSize = when {
                                            line.isBackground -> 19.sp
                                            hasRealTimestamps -> 26.sp
                                            else -> 19.sp
                                        },
                                        lineHeight = when {
                                            line.isBackground -> 25.sp
                                            hasRealTimestamps -> 35.sp
                                            else -> 29.sp
                                        },
                                        fontStyle = if (line.isBackground) FontStyle.Italic else FontStyle.Normal,
                                        fontWeight = if (line.isBackground) FontWeight.Medium else FontWeight.SemiBold
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val s = animScaleState.value
                                            scaleX = s
                                            scaleY = s
                                            alpha = animAlphaState.value
                                            transformOrigin = TransformOrigin(
                                                if (isSecondaryAgent) 1f else 0f,
                                                0.5f
                                            )
                                            // `this.density`: the screen also has a local `density`, which would win otherwise.
                                            val blurPx = animBlurState.value * this.density
                                            renderEffect = if (blurPx > 0.5f) {
                                                BlurEffect(blurPx, blurPx, TileMode.Decal)
                                            } else {
                                                null
                                            }
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (isSelected) {
                                                Modifier
                                                    .background(colors.primaryContainer.copy(alpha = 0.72f))
                                                    .border(1.dp, colors.primary, RoundedCornerShape(10.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            if (isShareSelectionMode) {
                                                selectedIndices = if (idx in selectedIndices) {
                                                    selectedIndices - idx
                                                } else if (selectedIndices.size < 5) {
                                                    selectedIndices + idx
                                                } else {
                                                    selectedIndices
                                                }
                                            } else if (hasRealTimestamps && line.timeMs >= 0L) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSeekToMs((line.timeMs - lyricOffsetMs).coerceAtLeast(0L))
                                                userBrowsing = false
                                            }
                                        }
                                        .padding(
                                            horizontal = if (isSelected) 12.dp else if (line.isBackground) 10.dp else 4.dp,
                                            vertical = 6.dp
                                        ),
                                    horizontalAlignment = if (isSecondaryAgent) Alignment.End else Alignment.Start
                                ) {
                                    val speakerColor = if (isSecondaryAgent) colors.secondary else colors.onSurfaceVariant
                                    LyricSweepText(
                                        line = line,
                                        nextLineStartMs = nextStart,
                                        positionProvider = readEffectivePosMs,
                                        isActive = isActive && !isShareSelectionMode,
                                        isPast = isPast && !isShareSelectionMode,
                                        motionStyle = motionStyle,
                                        reduceMotion = reduceMotion,
                                        baseStyle = lineStyle,
                                        litColor = if (line.isBackground) litColor.copy(alpha = 0.88f) else litColor,
                                        unlitActiveColor = unlitActiveColor,
                                        inactiveColor = if (isSecondaryAgent) speakerColor.copy(alpha = 0.78f) else futureColor,
                                        pastColor = pastColor,
                                        textAlign = textAlign,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Subtle instrumental breather when a >= 6s gap opens after the current line
                                    val lineEnd = if (line.endTimeMs > line.timeMs) line.endTimeMs else line.timeMs + 4000L
                                    if (
                                        isActive &&
                                        !isShareSelectionMode &&
                                        nextStart > lineEnd &&
                                        (nextStart - lineEnd) >= 6000L
                                    ) {
                                        InstrumentalInterludeDots(
                                            lineEndMs = lineEnd,
                                            nextStartMs = nextStart,
                                            positionProvider = readEffectivePosMs,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }

                        // Jump back to active line chip when scrolled away
                        androidx.compose.animation.AnimatedVisibility(
                            visible = hasRealTimestamps && userBrowsing && !isShareSelectionMode && activeIdx >= 0,
                            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                            exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                        ) {
                            StageActionChip(label = "Current line") {
                                // Clearing userBrowsing re-runs the follow-scroll effect above.
                                userBrowsing = false
                            }
                        }
                    }
                }
            }
        }

        // Bottom Transport Bar OR Share Quote Action Bar
        if (isShareSelectionMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceContainerLow.copy(alpha = 0.94f))
            ) {
                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIndices.size} selected",
                        style = typo.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StageActionChip("Cancel") {
                            isShareSelectionMode = false
                            selectedIndices = emptySet()
                        }
                        val canShare = selectedIndices.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (canShare) colors.primary else colors.surfaceContainerHigh)
                                .clickable(enabled = canShare) {
                                    val chosen = selectedIndices.sorted().mapNotNull { lyrics.getOrNull(it)?.text }
                                    if (chosen.isNotEmpty()) {
                                        onShareLyricLines?.invoke(chosen)
                                    }
                                    isShareSelectionMode = false
                                    selectedIndices = emptySet()
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "Share card",
                                style = typo.uiLabel,
                                color = if (canShare) colors.onPrimary else colors.outline
                            )
                        }
                    }
                }
            }
        } else if (!isSyncEditorOpen) {
            StageMiniTransport(
                isPlaying = playback.isPlaying,
                positionProvider = readRawPosMs,
                durationMs = safeDuration,
                onSkipPrevious = onSkipPrevious,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext
            )
        }
    }

    if (showRawTextEditor && track != null) {
        RawLyricsEditorDialog(
            initialText = remember(lyrics) {
                lyrics.joinToString("\n") { line ->
                    if (line.timeMs >= 0L) "[${formatStageTimeTag(line.timeMs)}]${line.text}"
                    else line.text
                }
            },
            onDismiss = { showRawTextEditor = false },
            onSave = { rawInput ->
                val parsed = LyricsParsers.parseMixedLrcOrPlain(rawInput)
                if (parsed.isNotEmpty()) {
                    onSaveEditedLyrics(parsed, lyricOffsetMs)
                }
                showRawTextEditor = false
            }
        )
    }
}

@Composable
private fun StageMiniTransport(
    isPlaying: Boolean,
    positionProvider: () -> Long,
    durationMs: Long,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    // The clock only needs to change once a second; the bar reads the raw position in the layer phase.
    // Neither forces this composable to recompose on every position tick.
    val clockSecond by remember(positionProvider) { derivedStateOf { positionProvider() / 1000L } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(colors.outlineVariant.copy(alpha = 0.45f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .graphicsLayer {
                        scaleX = (positionProvider().toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(colors.primary)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatStageClock(clockSecond * 1000L),
                style = typo.monoMicro,
                color = colors.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = colors.onSurface,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipPrevious)
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shabekiTactilePress(pressedScale = 0.90f)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = colors.onSurface,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipNext)
                )
            }
            Text(
                text = formatStageClock(durationMs),
                style = typo.monoMicro,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LyricsSyncEditorPane(
    track: Track,
    initialLines: List<LyricLine>,
    lyricsSynced: Boolean,
    lyricOffsetMs: Long,
    sourceLabel: String,
    positionProvider: () -> Long,
    autoSyncStatus: AutoSyncStatus,
    onAutoSync: (() -> Unit)?,
    onSeekToMs: (Long) -> Unit,
    onNudgeOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onOpenRawText: () -> Unit,
    onSave: (List<LyricLine>, Long) -> Unit,
    onResetToFetched: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val currentPlaybackMs = positionProvider()
    var draftLines by remember(track.id, initialLines) { mutableStateOf(initialLines) }
    var focusedIdx by remember(track.id) { mutableIntStateOf(0) }
    val editorListState = rememberLazyListState()

    LaunchedEffect(focusedIdx) {
        if (focusedIdx in draftLines.indices) {
            editorListState.animateScrollToItem((focusedIdx - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Audio-DSP Auto Sync bar (analyzes 16 kHz vocal envelope and fits offset/drift)
        if (onAutoSync != null) {
            val isAnalyzing = autoSyncStatus is AutoSyncStatus.Analyzing
            val canAutoSync = lyricsSynced && initialLines.count { it.timeMs >= 0L } >= 3 && !isAnalyzing
            val statusLine = when (autoSyncStatus) {
                AutoSyncStatus.Idle -> "Matches synced lines to vocal onsets."
                AutoSyncStatus.Analyzing -> "Analyzing vocal onsets…"
                is AutoSyncStatus.Applied -> {
                    if (autoSyncStatus.driftCorrected) {
                        "Matched ${autoSyncStatus.matchedLines} lines, drift adjusted."
                    } else {
                        val s = "${if (autoSyncStatus.offsetMs >= 0) "+" else ""}${"%.1f".format(autoSyncStatus.offsetMs / 1000f)}s"
                        "Matched ${autoSyncStatus.matchedLines} lines ($s)."
                    }
                }
                is AutoSyncStatus.Failed -> autoSyncStatus.message
            }
            val statusColor = when (autoSyncStatus) {
                is AutoSyncStatus.Applied -> colors.primary
                is AutoSyncStatus.Failed -> colors.error
                else -> colors.onSurfaceVariant
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = "Auto sync", style = typo.uiLabel, color = colors.onSurface)
                    Text(
                        text = statusLine,
                        style = typo.monoMicro,
                        color = statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .shabekiTactilePress(pressedScale = 0.94f, enabled = canAutoSync)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (canAutoSync) colors.primaryContainer else colors.surfaceContainerHigh)
                        .border(
                            1.dp,
                            if (canAutoSync) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.35f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled = canAutoSync) { onAutoSync() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (canAutoSync) colors.primary else colors.outline,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isAnalyzing) "Working…" else "Run",
                        style = typo.monoMicro,
                        color = if (canAutoSync) colors.primary else colors.outline
                    )
                }
            }
        }

        // Global timing nudge bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = "Global offset", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = "Shift every line together.",
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StageActionChip("-0.5s") { onNudgeOffset(-500L) }
                StageActionChip("-0.1s") { onNudgeOffset(-100L) }
                val offText = "${if (lyricOffsetMs >= 0) "+" else ""}${"%.1f".format(lyricOffsetMs / 1000f)}s"
                StageActionChip(offText, highlighted = lyricOffsetMs != 0L, onClick = onResetOffset)
                StageActionChip("+0.1s") { onNudgeOffset(100L) }
                StageActionChip("+0.5s") { onNudgeOffset(500L) }
            }
        }

        // Tap-to-sync primary action strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val targetLine = draftLines.getOrNull(focusedIdx)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .shabekiTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary)
                    .clickable(enabled = targetLine != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val stamped = LyricsTimingEngine.stampLineTimestamp(
                            draftLines,
                            focusedIdx,
                            currentPlaybackMs
                        )
                        draftLines = stamped
                        if (focusedIdx < draftLines.lastIndex) {
                            focusedIdx += 1
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stamp line ${focusedIdx + 1} at ${formatStageClock(currentPlaybackMs)}",
                        style = typo.uiLabel,
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (targetLine != null) {
                        Text(
                            text = targetLine.text,
                            style = typo.monoMicro,
                            color = colors.onPrimary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            StageActionChip("Edit text", onClick = onOpenRawText)
        }

        LazyColumn(
            state = editorListState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            itemsIndexed(draftLines) { idx, line ->
                val isFocused = idx == focusedIdx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isFocused) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceContainerLow)
                        .border(
                            1.dp,
                            if (isFocused) colors.primary.copy(alpha = 0.65f) else colors.outlineVariant.copy(alpha = 0.3f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            focusedIdx = idx
                            if (line.timeMs >= 0L) onSeekToMs(line.timeMs)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (line.timeMs >= 0L) formatStageTimeTag(line.timeMs) else "--:--",
                        style = typo.monoMicro,
                        color = if (isFocused) colors.primary else colors.onSurfaceVariant
                    )
                    Text(
                        text = stylizeScriptText(line.text, useSerif = true),
                        style = typo.body.forScript(line.text, useSerif = true),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (line.timeMs >= 0L) {
                        StageActionChip("-0.2s") {
                            val newTs = (line.timeMs - 200L).coerceAtLeast(0L)
                            draftLines = LyricsTimingEngine.stampLineTimestamp(draftLines, idx, newTs)
                        }
                        StageActionChip("+0.2s") {
                            val newTs = line.timeMs + 200L
                            draftLines = LyricsTimingEngine.stampLineTimestamp(draftLines, idx, newTs)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StageActionChip("Cancel", onClick = onCancel)
                if (sourceLabel == "Edited") {
                    StageActionChip("Reset", onClick = onResetToFetched)
                }
            }
            Box(
                modifier = Modifier
                    .shabekiTactilePress(pressedScale = 0.96f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary)
                    .clickable { onSave(draftLines, if (draftLines != initialLines) 0L else lyricOffsetMs) }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Save",
                    style = typo.uiLabel,
                    color = colors.onPrimary
                )
            }
        }
    }
}

@Composable
private fun RawLyricsEditorDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit lyrics") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("LRC or plain lines") },
                minLines = 8,
                maxLines = 14,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun InstrumentalInterludeDots(
    lineEndMs: Long,
    nextStartMs: Long,
    positionProvider: () -> Long,
    color: Color
) {
    val effectivePosMs = positionProvider()
    if (effectivePosMs <= lineEndMs + 600L) return
    val progress = ((effectivePosMs - lineEndMs).toFloat() / (nextStartMs - lineEndMs).coerceAtLeast(1L).toFloat())
        .coerceIn(0f, 1f)
    val infinite = rememberInfiniteTransition(label = "interludeDots")
    val pulse by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "interludeDotPulse"
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        val thresholds = listOf(0.0f, 0.33f, 0.66f)
        thresholds.forEach { t ->
            val lit = progress >= t
            Box(
                modifier = Modifier
                    .size(if (lit) 8.dp else 6.dp)
                    .alpha(if (lit) pulse else 0.25f)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun StageActionChip(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Box(
        modifier = Modifier
            .shabekiTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) colors.primaryContainer else colors.surfaceContainerHigh)
            .border(
                1.dp,
                if (highlighted) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = typo.monoMicro,
            color = if (highlighted) colors.primary else colors.onSurfaceVariant
        )
    }
}

private fun formatStageClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

private fun formatStageTimeTag(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val min = clamped / 60_000L
    val sec = (clamped % 60_000L) / 1000L
    val cs = (clamped % 1000L) / 10L
    return "%02d:%02d.%02d".format(min, sec, cs)
}
