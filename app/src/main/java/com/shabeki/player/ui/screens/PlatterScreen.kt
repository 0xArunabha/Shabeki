package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import com.shabeki.player.R
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.AnimatedHeartIcon
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.RulerSeekbar
import com.shabeki.player.ui.components.TurntableDeck
import com.shabeki.player.ui.components.lyrics.LyricsFocusView
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.components.shabekiBufferingAura
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatterScreen(
    playback: PlaybackSnapshot,
    deckMode: PlatterDeckMode,
    lyrics: List<LyricLine>,
    lyricOffsetMs: Long,
    speedMultiplier: Float,
    isDarkSurface: Boolean,
    statusBanner: String?,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onToggleDeckMode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onOpenCrates: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenLinerNotes: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    onClosePlatter: (() -> Unit)? = null,
    positionMsFlow: StateFlow<Long>? = null,
    isFavorite: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepRemainingSec: Int? = null,
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onOpenLyrics: () -> Unit = onOpenLinerNotes,
    onOpenQueue: () -> Unit = onOpenLinerNotes,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleOffline: (() -> Unit)? = null,
    onShareTrackCard: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onNotRecommended: (() -> Unit)? = null,
    albumSeedColor: Color? = null,
    onSelectDeckMode: (PlatterDeckMode) -> Unit = { onToggleDeckMode() },
    albumBackdropPalette: AlbumBackdropPalette? = null,
    lyricsSynced: Boolean = true,
    isLoadingLyrics: Boolean = false,
    romanizationEnabled: Boolean = true,
    smoothMotion: Boolean = true,
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    onRefreshLyrics: () -> Unit = onOpenLyrics
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val track = playback.currentTrack
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)
    val fallbackFraction = (playback.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 72.dp.toPx() } }
    var sheetPullY by remember { mutableFloatStateOf(0f) }
    val animatedPullY by animateFloatAsState(
        targetValue = sheetPullY,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 420f
        ),
        label = "platterPullDown"
    )
    val ambientGlow by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1f else 0.45f,
        animationSpec = tween(500),
        label = "platterAmbientGlow"
    )
    val animatedSeedColor by animateColorAsState(
        targetValue = albumSeedColor ?: colors.primary,
        animationSpec = tween(480),
        label = "platterSeedTint"
    )
    val ambientWashColor = remember(colors.primary, animatedSeedColor) {
        lerp(colors.primary, animatedSeedColor, 0.58f)
    }
    val bottomEdgeColor = if (isDarkSurface) Color(0xFF0D1312) else colors.surfaceContainerLow
    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to lerp(colors.surface, ambientWashColor, (if (isDarkSurface) 0.24f else 0.14f) * ambientGlow),
            0.55f to colors.surface,
            1.0f to bottomEdgeColor
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = animatedPullY }
            .clickable(enabled = false, onClick = {})
    ) {
        AnimatedContent(
            targetState = deckMode == PlatterDeckMode.LYRICS,
            transitionSpec = {
                if (smoothMotion) {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                } else {
                    fadeIn(tween(100)) togetherWith fadeOut(tween(90))
                }
            },
            label = "platterDeckSurfaceSwitch",
            modifier = Modifier.fillMaxSize()
        ) { isLyricsDeck ->
            if (isLyricsDeck) {
                val posFlowState = positionMsFlow?.collectAsStateWithLifecycle()
                val latestFallbackPosMs by rememberUpdatedState(playback.positionMs)
                val latestOffsetMs by rememberUpdatedState(lyricOffsetMs)
                val readRawPosMs: () -> Long = remember(posFlowState) {
                    { posFlowState?.value ?: latestFallbackPosMs }
                }
                val readEffectivePosMs: () -> Long = remember(posFlowState) {
                    { (posFlowState?.value ?: latestFallbackPosMs) + latestOffsetMs }
                }
                val hasRealTimestamps = remember(lyricsSynced, lyrics) {
                    lyricsSynced && lyrics.any { it.timeMs >= 0L }
                }
                val activeLyricIdx by remember(lyrics, hasRealTimestamps, readEffectivePosMs) {
                    derivedStateOf {
                        if (hasRealTimestamps) LyricsTimingEngine.findActiveLineIndex(lyrics, readEffectivePosMs()) else -1
                    }
                }

                LyricsFocusView(
                    track = track,
                    lyrics = lyrics,
                    activeIdx = activeLyricIdx,
                    hasRealTimestamps = hasRealTimestamps,
                    isPlaying = playback.isPlaying,
                    isFavorite = isFavorite,
                    isLoadingLyrics = isLoadingLyrics,
                    romanizationEnabled = romanizationEnabled,
                    smoothMotion = smoothMotion,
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
                    onSwitchToStageList = onOpenLyrics,
                    onOpenOptionsMenu = null,
                    optionsMenuContent = {},
                    onClose = { onClosePlatter?.invoke() },
                    onToggleRomanization = onToggleRomanization,
                    deckModeSwitcherContent = {
                        PlatterDeckModePill(
                            deckMode = deckMode,
                            onSelectMode = onSelectDeckMode,
                            darkOverlay = true
                        )
                    },
                    showCollapseOnStart = onClosePlatter != null
                )
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surface)
                        .background(backdropBrush)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    val extraSpace = (maxHeight - 680.dp).coerceAtLeast(0.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Pull-down collapse zone + Borderless Top Bar
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (onClosePlatter != null) {
                                        Modifier.pointerInput(onClosePlatter) {
                                            detectVerticalDragGestures(
                                                onDragEnd = {
                                                    if (sheetPullY > dismissThresholdPx) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onClosePlatter()
                                                    }
                                                    sheetPullY = 0f
                                                },
                                                onDragCancel = { sheetPullY = 0f },
                                                onVerticalDrag = { _, dragAmount ->
                                                    sheetPullY = (sheetPullY + dragAmount)
                                                        .coerceIn(0f, dismissThresholdPx * 2f)
                                                }
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (onClosePlatter != null) {
                        IconButton(
                            onClick = onClosePlatter,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Collapse Now Playing",
                                tint = colors.onSurface,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(44.dp))
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AnimatedEqualizerBars(
                            isPlaying = playback.isPlaying,
                            color = colors.primary,
                            barCount = 3,
                            modifier = Modifier.size(width = 14.dp, height = 13.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "Now playing",
                            color = colors.primary,
                            style = typo.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.2.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    }

                    PlatterDeckModePill(
                        deckMode = deckMode,
                        onSelectMode = onSelectDeckMode
                    )
                }
            }

            // Optional status / flip-record / error toast strip
            val displayBanner = playback.flipPauseMessage ?: statusBanner
            AnimatedVisibility(visible = !displayBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(14.dp)
                            .background(colors.primary)
                    )
                    Text(
                        text = displayBanner.orEmpty(),
                        style = typo.uiMicro,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onDismissBanner)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp + extraSpace * 0.44f))

            // Swappable Centerpiece: Tactile Turntable OR Frameless Sleeve + Lit Peeking Vinyl + Inline Lyrics
            AnimatedContent(
                targetState = deckMode,
                transitionSpec = {
                    (scaleIn(
                        initialScale = 0.94f,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 400f)
                    ) + fadeIn(tween(240))) togetherWith
                        (scaleOut(targetScale = 0.96f, animationSpec = tween(160)) + fadeOut(tween(160)))
                },
                label = "deckMode"
            ) { mode ->
                when (mode) {
                    PlatterDeckMode.TURNTABLE -> TurntableDeck(
                        track = track,
                        isPlaying = playback.isPlaying,
                        progressFraction = fallbackFraction,
                        positionMsFlow = positionMsFlow,
                        durationMs = safeDuration,
                        speedMultiplier = speedMultiplier,
                        resolveCoverResId = resolveCoverResId,
                        onTogglePlayPause = onTogglePlayPause,
                        onScrubDeltaFraction = { deltaFrac ->
                            val curPos = positionMsFlow?.value ?: playback.positionMs
                            val targetMs = (curPos + (deltaFrac * safeDuration).toLong())
                                .coerceIn(0L, safeDuration)
                            onSeekToMs(targetMs)
                        },
                        albumSeedColor = albumSeedColor
                    )

                    PlatterDeckMode.SLEEVE, PlatterDeckMode.LYRICS -> MonolithSleeveDeck(
                        track = track,
                        lyrics = lyrics,
                        positionMs = playback.positionMs + lyricOffsetMs,
                        resolveCoverResId = resolveCoverResId,
                        onOpenLinerNotes = onOpenLyrics,
                        positionMsFlow = positionMsFlow,
                        lyricOffsetMs = lyricOffsetMs,
                        isPlaying = playback.isPlaying,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp + extraSpace * 0.56f))

            // Track Title + Subtitle + Balanced Borderless Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = track,
                    contentKey = { it?.id ?: "" },
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        (slideInVertically(tween(220)) { it / 5 } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(150)) { -it / 6 } + fadeOut(tween(150)))
                    },
                    label = "platterMetadataTransition"
                ) { renderedTrack ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val trackTitle = renderedTrack?.title ?: "Nothing playing"
                        Text(
                            text = stylizeScriptText(trackTitle, useSerif = true),
                            style = typo.trackHeadline.copy(
                                fontSize = 26.sp,
                                lineHeight = 32.sp,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal
                            ).forScript(trackTitle, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val artistLine = if (renderedTrack != null) {
                            listOfNotNull(
                                renderedTrack.artist.takeIf { it.isNotBlank() },
                                renderedTrack.album.takeIf { it.isNotBlank() && it != renderedTrack.artist }
                            ).joinToString(" · ")
                        } else {
                            "Shabeki"
                        }
                        val fullArtistLine = artistLine + if (playback.isBuffering && renderedTrack?.sourceType != SourceType.LOCAL) ", buffering" else ""
                        Text(
                            text = stylizeScriptText(fullArtistLine),
                            style = typo.body.copy(fontSize = 14.sp).forScript(fullArtistLine),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (track != null) {
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite()
                        }
                    ) {
                        AnimatedHeartIcon(
                            isFavorite = isFavorite,
                            activeTint = colors.primary,
                            inactiveTint = colors.onSurfaceVariant,
                            size = 23.dp
                        )
                    }
                    if (onStartRadio != null || onNotRecommended != null) {
                        com.shabeki.player.ui.components.ShabekiTrackOverflowMenu(
                            isFavorite = isFavorite,
                            onToggleFavorite = onToggleFavorite,
                            onAddToPlaylist = onAddToPlaylist,
                            onShareCard = onShareTrackCard,
                            offlineActionLabel = if (onToggleOffline != null) {
                                when {
                                    isDownloadingOffline -> "Stop download"
                                    isCachedOffline -> "Remove offline file"
                                    else -> "Download offline"
                                }
                            } else null,
                            onToggleOffline = onToggleOffline,
                            onStartRadio = if (!track.isLiveStream && track.sourceType != SourceType.AUDIOBOOK) onStartRadio else null,
                            onNotRecommended = if (track.sourceType != SourceType.AUDIOBOOK) onNotRecommended else null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Tactile Vernier Ruler Scrubber + Unified Center Track/Source Metadata
            val centerMetaText = remember(track?.id, playback.queue, track?.isLiveStream, track?.sourceType) {
                if (track == null) {
                    null
                } else {
                    val queueIdx = playback.queue.indexOfFirst { it.id == track.id }
                    val posPart = if (playback.queue.size > 1 && queueIdx >= 0) {
                        "${queueIdx + 1} OF ${playback.queue.size}"
                    } else {
                        null
                    }
                    val srcPart = if (track.isLiveStream) "LIVE" else track.sourceType.badge.uppercase()
                    listOfNotNull(posPart, srcPart).joinToString(" · ")
                }
            }
            RulerSeekbar(
                positionMs = playback.positionMs,
                durationMs = safeDuration,
                onSeekToMs = onSeekToMs,
                positionMsFlow = positionMsFlow,
                isLiveStream = track?.isLiveStream == true,
                centerMetaText = centerMetaText,
                isPlaying = playback.isPlaying,
                waveformSeed = track?.id?.hashCode() ?: 0
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 5-Control Transport Row: Bare Shuffle + Dot · Prev · Play/Pause Squircle · Next · Bare Repeat + Dot
            val playButtonCorner by animateDpAsState(
                targetValue = when {
                    playback.isPlaying -> 20.dp
                    playback.isBuffering -> 24.dp
                    else -> 26.dp
                },
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 420f
                ),
                label = "platterPlayCorner"
            )
            val repeatActive = playback.repeatOne || playback.repeatMode != 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlatterModeToggleIcon(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = if (playback.shuffleEnabled) "Disable shuffle" else "Enable shuffle",
                    isActive = playback.shuffleEnabled,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleShuffle()
                    }
                )

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    },
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = colors.onSurface,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(82.dp)
                        .height(64.dp)
                        .shabekiTactilePress(pressedScale = 0.92f)
                        .shabekiBufferingAura(
                            isBuffering = playback.isBuffering,
                            color = colors.primary,
                            cornerRadius = playButtonCorner
                        )
                        .clip(RoundedCornerShape(playButtonCorner))
                        .background(colors.primary)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = when {
                                playback.isPlaying -> "Pause"
                                playback.isBuffering -> "Pause buffering"
                                else -> "Play"
                            },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlayPause()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ShabekiPlayPauseIcon(
                        isPlaying = playback.isPlaying,
                        isBuffering = playback.isBuffering,
                        tint = colors.onPrimary,
                        size = 32.dp,
                        labelPrefix = "platterPlayPauseMorph"
                    )
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    },
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = colors.onSurface,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                PlatterModeToggleIcon(
                    icon = if (playback.repeatOne || playback.repeatMode == 1) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Cycle repeat mode",
                    isActive = repeatActive,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleRepeatOne()
                    }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Simplified Borderless 4-Icon Utility Dock (Sound · Sleep · Speed · Queue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sleepLabel = when {
                    sleepRemainingSec != null && sleepRemainingSec > 0 ->
                        "${sleepRemainingSec / 60}m"
                    sleepTimerOption != SleepTimerOption.OFF -> sleepTimerOption.label
                    else -> "Sleep"
                }
                val speedLabel = if (kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f) {
                    "${String.format(java.util.Locale.US, "%.2g", speedMultiplier)}×"
                } else "Speed"
                PlatterMoreButton(
                    label = "Sound",
                    icon = Icons.Rounded.GraphicEq,
                    active = false,
                    onClick = onOpenAcoustics
                )
                PlatterMoreButton(
                    label = sleepLabel,
                    icon = Icons.Rounded.Bedtime,
                    active = sleepTimerOption != SleepTimerOption.OFF,
                    onClick = { showSleepSheet = true }
                )
                PlatterMoreButton(
                    label = speedLabel,
                    icon = Icons.Rounded.Speed,
                    active = kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f,
                    onClick = { showSpeedSheet = true }
                )
                PlatterMoreButton(
                    label = "Queue",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    active = false,
                    onClick = onOpenQueue
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }


    if (showSleepSheet) {
        PlatterSleepTimerSheet(
            sleepTimerOption = sleepTimerOption,
            onSetSleepTimer = onSetSleepTimer,
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showSpeedSheet) {
        PlatterSpeedTrackSheet(
            track = track,
            speedMultiplier = speedMultiplier,
            isCachedOffline = isCachedOffline,
            isDownloadingOffline = isDownloadingOffline,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onAddToPlaylist = onAddToPlaylist,
            onToggleOffline = onToggleOffline,
            onShareTrackCard = onShareTrackCard,
            onDismiss = { showSpeedSheet = false }
        )
    }
}

@Composable
private fun PlatterModeToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) colors.primary else colors.outline,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (isActive) colors.primary else Color.Transparent)
        )
    }
}

@Composable
internal fun PlatterDeckModePill(
    deckMode: PlatterDeckMode,
    onSelectMode: (PlatterDeckMode) -> Unit,
    modifier: Modifier = Modifier,
    darkOverlay: Boolean = false
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val modes = remember {
        listOf(
            PlatterDeckMode.SLEEVE,
            PlatterDeckMode.TURNTABLE,
            PlatterDeckMode.LYRICS
        )
    }
    val containerBg = if (darkOverlay) {
        Color.Black.copy(alpha = 0.36f)
    } else {
        colors.surfaceContainerHigh.copy(alpha = 0.82f)
    }
    val containerBorder = if (darkOverlay) {
        Color.White.copy(alpha = 0.22f)
    } else {
        colors.outlineVariant.copy(alpha = 0.24f)
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(containerBg)
            .border(0.8.dp, containerBorder, CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        modes.forEach { mode ->
            val selected = deckMode == mode
            val icon = when (mode) {
                PlatterDeckMode.SLEEVE -> Icons.Rounded.PhotoLibrary
                PlatterDeckMode.TURNTABLE -> Icons.Rounded.Album
                PlatterDeckMode.LYRICS -> Icons.Rounded.Lyrics
            }
            val shortLabel = when (mode) {
                PlatterDeckMode.SLEEVE -> "Cover"
                PlatterDeckMode.TURNTABLE -> "Disc"
                PlatterDeckMode.LYRICS -> "Lyrics"
            }
            val pillBg = when {
                selected && darkOverlay -> Color.White.copy(alpha = 0.22f)
                selected -> colors.primary.copy(alpha = 0.16f)
                else -> Color.Transparent
            }
            val fg = when {
                selected && darkOverlay -> Color.White
                selected -> colors.primary
                darkOverlay -> Color.White.copy(alpha = 0.72f)
                else -> colors.onSurfaceVariant
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .clickable(
                        role = Role.Tab,
                        onClickLabel = mode.label
                    ) {
                        if (!selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(mode)
                        }
                    }
                    .padding(horizontal = if (selected) 9.dp else 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.label,
                    tint = fg,
                    modifier = Modifier.size(15.dp)
                )
                AnimatedVisibility(visible = selected) {
                    Text(
                        text = shortLabel,
                        color = fg,
                        style = typo.bodyMedium.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
