package com.kissa.player.ui.screens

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SourceType
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.AnimatedHeartIcon
import com.kissa.player.ui.components.RulerSeekbar
import com.kissa.player.ui.components.TurntableDeck
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.components.paperGrainBackground
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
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
    albumSeedColor: Color? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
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
    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            ambientWashColor.copy(alpha = (if (isDarkSurface) 0.19f else 0.11f) * ambientGlow),
            colors.surface,
            colors.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = animatedPullY }
            .background(colors.surface)
            .background(backdropBrush)
            .paperGrainBackground(alpha = 0.055f)
            .clickable(
                enabled = false,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Tactile handle bar + header row (pull down on header zone to collapse)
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
            if (onClosePlatter != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 4.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.outlineVariant.copy(alpha = 0.65f))
                )
            }

            // Balanced Platter Header (Collapse · NOW PLAYING · intrinsic View toggle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onClosePlatter != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .kissaTactilePress(pressedScale = 0.90f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer)
                            .paperGrainBackground(alpha = 0.045f)
                            .border(
                                1.dp,
                                colors.outlineVariant.copy(alpha = 0.50f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Collapse Now Playing",
                                onClick = onClosePlatter
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse Now Playing",
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    AnimatedContent(
                        targetState = playback.isPlaying,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "platterHeaderEq"
                    ) { playing ->
                        if (playing) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 13.dp, height = 11.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.outline)
                            )
                        }
                    }
                    Text(
                        text = "NOW PLAYING",
                        style = typo.uiMicro,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }

                val toggleLabel = if (deckMode == PlatterDeckMode.SLEEVE) "Turntable" else "Sleeve"
                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .paperGrainBackground(alpha = 0.045f)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Switch to $toggleLabel view",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleDeckMode()
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AnimatedContent(
                        targetState = deckMode,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.84f, animationSpec = tween(180)) + fadeIn(tween(180))) togetherWith
                                (scaleOut(targetScale = 0.84f, animationSpec = tween(120)) + fadeOut(tween(120)))
                        },
                        label = "deckToggleChip"
                    ) { currentMode ->
                        val chipLabel = if (currentMode == PlatterDeckMode.SLEEVE) "Turntable" else "Sleeve"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (currentMode == PlatterDeckMode.SLEEVE) Icons.Outlined.Album else Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = chipLabel,
                                style = typo.bodyMedium.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Optional status / flip-record / error toast strip
        val displayBanner = playback.flipPauseMessage ?: statusBanner
        AnimatedVisibility(visible = !displayBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(2.dp))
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
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable(onClick = onDismissBanner)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Swappable Centerpiece: Tactile Turntable OR Monolith Gatefold Sleeve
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

                PlatterDeckMode.SLEEVE -> MonolithSleeveDeck(
                    track = track,
                    lyrics = lyrics,
                    positionMs = playback.positionMs + lyricOffsetMs,
                    resolveCoverResId = resolveCoverResId,
                    onOpenLinerNotes = onOpenLinerNotes,
                    positionMsFlow = positionMsFlow,
                    lyricOffsetMs = lyricOffsetMs,
                    isPlaying = playback.isPlaying,
                    onSkipPrevious = onSkipPrevious,
                    onSkipNext = onSkipNext
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Clean Metadata + Heart/Menu row, with full-width telemetry below so "SIDE ..." never truncates
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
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
                        val trackTitle = renderedTrack?.title ?: "No Track Loaded"
                        Text(
                            text = stylizeScriptText(trackTitle, useSerif = true),
                            style = typo.trackHeadline.forScript(trackTitle, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val artistLine = if (renderedTrack != null) {
                            listOf(renderedTrack.artist, renderedTrack.album.takeIf { it.isNotBlank() && it != renderedTrack.artist })
                                .filterNotNull()
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                        } else {
                            "Shabeki Quartet"
                        }
                        val fullArtistLine = artistLine + if (playback.isBuffering && renderedTrack?.sourceType != SourceType.LOCAL) " · Buffering" else ""
                        Text(
                            text = stylizeScriptText(fullArtistLine),
                            style = typo.body.forScript(fullArtistLine),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (track != null) {
                    Spacer(Modifier.width(10.dp))
                    val heartBg by animateColorAsState(
                        targetValue = if (isFavorite) colors.primaryContainer else colors.surfaceContainer,
                        animationSpec = tween(220),
                        label = "platterHeartBg"
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .kissaTactilePress(pressedScale = 0.88f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(heartBg)
                            .border(
                                1.dp,
                                if (isFavorite) colors.primary.copy(alpha = 0.35f) else colors.outlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (isFavorite) "Remove from favorites" else "Save to favorites",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavorite()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedHeartIcon(
                            isFavorite = isFavorite,
                            activeTint = colors.primary,
                            inactiveTint = colors.onSurfaceVariant,
                            size = 20.dp
                        )
                    }
                    if (onStartRadio != null || onNotRecommended != null) {
                        Spacer(Modifier.width(4.dp))
                        com.kissa.player.ui.components.KissaTrackOverflowMenu(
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
            if (track != null) {
                val queueIdx = playback.queue.indexOfFirst { it.id == track.id }
                val trackNumberText = if (playback.queue.size > 1 && queueIdx >= 0) {
                    "NO. ${(queueIdx + 1).toString().padStart(2, '0')}/${playback.queue.size.toString().padStart(2, '0')}"
                } else {
                    null
                }
                val streamCodec = track.codecLabel
                    .takeIf { it.isNotBlank() }
                    ?: track.sideCode.takeIf { it.isNotBlank() }
                val formatTag = if (track.isLiveStream) {
                    if (streamCodec != null && !streamCodec.equals("AUDIO", ignoreCase = true)) {
                        "LIVE ${streamCodec.uppercase()}"
                    } else {
                        "LIVE RADIO"
                    }
                } else {
                    track.codecLabel.ifBlank { track.formatShort.ifBlank { "AUDIO" } }
                }
                val sideText = track.sideCode
                    .takeIf {
                        it.isNotBlank() && (!track.isLiveStream || !formatTag.endsWith(it, ignoreCase = true))
                    }
                    ?.let { "SIDE $it" }
                PlatterSpecLedger(
                    trackNumberText = trackNumberText,
                    formatTag = formatTag,
                    isLiveStream = track.isLiveStream,
                    sideText = sideText
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Calibrated Millimeter-Ruler Seekbar
        RulerSeekbar(
            positionMs = playback.positionMs,
            durationMs = safeDuration,
            onSeekToMs = onSeekToMs,
            positionMsFlow = positionMsFlow,
            isLiveStream = track?.isLiveStream == true
        )

        Spacer(modifier = Modifier.height(18.dp))

        // 5-Control Precision Transport Console: Shuffle · Previous · Play/Pause · Next · Repeat
        val playButtonCorner by animateDpAsState(
            targetValue = if (playback.isPlaying) 16.dp else 26.dp,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 420f
            ),
            label = "platterPlayCorner"
        )
        val shuffleBg by animateColorAsState(
            targetValue = if (playback.shuffleEnabled) colors.primaryContainer else colors.surfaceContainer,
            animationSpec = tween(180),
            label = "platterShuffleBg"
        )
        val shuffleTint by animateColorAsState(
            targetValue = if (playback.shuffleEnabled) colors.primary else colors.onSurfaceVariant,
            animationSpec = tween(180),
            label = "platterShuffleTint"
        )
        val repeatActive = playback.repeatOne || playback.repeatMode != 0
        val repeatBg by animateColorAsState(
            targetValue = if (repeatActive) colors.primaryContainer else colors.surfaceContainer,
            animationSpec = tween(180),
            label = "platterRepeatBg"
        )
        val repeatTint by animateColorAsState(
            targetValue = if (repeatActive) colors.primary else colors.onSurfaceVariant,
            animationSpec = tween(180),
            label = "platterRepeatTint"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .kissaTactilePress(pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(shuffleBg)
                    .border(
                        1.dp,
                        if (playback.shuffleEnabled) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                        CircleShape
                    )
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (playback.shuffleEnabled) "Disable shuffle" else "Enable shuffle",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShuffle()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = if (playback.shuffleEnabled) "Shuffle on" else "Shuffle off",
                    tint = shuffleTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .kissaTactilePress(pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Previous track",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(54.dp)
                    .kissaTactilePress(pressedScale = 0.92f)
                    .shadow(4.dp, RoundedCornerShape(playButtonCorner))
                    .clip(RoundedCornerShape(playButtonCorner))
                    .background(colors.primary)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (playback.isPlaying) "Pause" else "Play",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlayPause()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = playback.isPlaying,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.72f, animationSpec = tween(160)) + fadeIn(tween(160))) togetherWith
                            (scaleOut(targetScale = 0.72f, animationSpec = tween(110)) + fadeOut(tween(110)))
                    },
                    label = "platterPlayPauseMorph"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .kissaTactilePress(pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Next track",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .kissaTactilePress(pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(repeatBg)
                    .border(
                        1.dp,
                        if (repeatActive) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                        CircleShape
                    )
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Cycle repeat mode",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleRepeatOne()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playback.repeatOne || playback.repeatMode == 1) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = when {
                        playback.repeatOne || playback.repeatMode == 1 -> "Repeat one"
                        playback.repeatMode != 0 -> "Repeat queue"
                        else -> "Repeat off"
                    },
                    tint = repeatTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ONE "More" row holding Equaliser · Sleep · Speed · Lyrics · Queue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLow)
                .paperGrainBackground(alpha = 0.05f)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MORE",
                style = typo.uiMicro,
                color = colors.outline,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    label = "EQ",
                    icon = Icons.Outlined.GraphicEq,
                    active = false,
                    onClick = onOpenAcoustics,
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = sleepLabel,
                    icon = Icons.Outlined.Timer,
                    active = sleepTimerOption != SleepTimerOption.OFF,
                    onClick = { showSleepSheet = true },
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = speedLabel,
                    icon = Icons.Rounded.Speed,
                    active = kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f,
                    onClick = { showSpeedSheet = true },
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = "Lyrics",
                    icon = Icons.Outlined.Lyrics,
                    active = false,
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = "Queue",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    active = false,
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f)
                )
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
private fun PlatterSpecLedger(
    trackNumberText: String?,
    formatTag: String,
    isLiveStream: Boolean,
    sideText: String?
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (trackNumberText != null) {
            Text(
                text = trackNumberText,
                style = typo.monoBold,
                color = colors.primary,
                maxLines = 1,
                softWrap = false
            )
            PlatterSpecDivider()
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLiveStream) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                )
            }
            Text(
                text = formatTag,
                style = typo.monoLabel,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
        if (sideText != null) {
            PlatterSpecDivider()
            Text(
                text = sideText,
                style = typo.monoLabel,
                color = colors.outline,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlatterSpecDivider() {
    val colors = LocalKissaColors.current
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(10.dp)
            .background(colors.outlineVariant.copy(alpha = 0.75f))
    )
}
