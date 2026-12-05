package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlatterSleepTimerSheet(
    sleepTimerOption: SleepTimerOption,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Sleep timer", style = typo.editorialSubhead, color = colors.onSurface)
                Text("Stops music or audiobooks after this time.", style = typo.body, color = colors.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.take(3).forEach { opt ->
                        PlatterSheetChoiceChip(
                            label = opt.label,
                            selected = opt == sleepTimerOption,
                            onClick = { onSetSleepTimer(opt); onDismiss() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.drop(3).forEach { opt ->
                        PlatterSheetChoiceChip(
                            label = opt.label,
                            selected = opt == sleepTimerOption,
                            onClick = { onSetSleepTimer(opt); onDismiss() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlatterSpeedTrackSheet(
    track: Track?,
    speedMultiplier: Float,
    isCachedOffline: Boolean,
    isDownloadingOffline: Boolean,
    onSetPlaybackSpeed: (Float) -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleOffline: (() -> Unit)?,
    onShareTrackCard: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Playback speed", style = typo.editorialSubhead, color = colors.onSurface)
                val speeds = listOf(0.75f, 0.85f, 1.0f, 1.15f, 1.25f, 1.5f)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    speeds.forEach { sp ->
                        val active = kotlin.math.abs(speedMultiplier - sp) < 0.03f
                        PlatterSheetChoiceChip(
                            label = "${sp}×",
                            selected = active,
                            onClick = { onSetPlaybackSpeed(sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (track != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .shabekiTactilePress(pressedScale = 0.94f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Add to playlist") {
                                    onDismiss()
                                    onAddToPlaylist()
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to playlist", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.onSurface)
                        }
                        if (onToggleOffline != null && track.offlineCacheKey != null) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCachedOffline) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Toggle offline cache") {
                                        onToggleOffline()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isCachedOffline) "Saved offline" else if (isDownloadingOffline) "Downloading" else "Save offline",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp),
                                    color = colors.onSurface
                                )
                            }
                        }
                        if (onShareTrackCard != null) {
                            Row(
                                modifier = Modifier
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Share track card") {
                                        onDismiss()
                                        onShareTrackCard()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Share", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.onSurface)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

}

@Composable
internal fun PlatterMoreButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bgColor by animateColorAsState(
        targetValue = if (active) colors.primaryContainer.copy(alpha = 0.7f) else Color.Transparent,
        animationSpec = tween(200),
        label = "platterMoreBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(200),
        label = "platterMoreFg"
    )
    Column(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.92f)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = typo.bodyMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun PlatterSheetChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "sheetChoiceBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "sheetChoiceFg"
    )
    Box(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
internal fun MonolithSleeveDeck(
    track: Track?,
    lyrics: List<LyricLine>,
    positionMs: Long,
    resolveCoverResId: (String?) -> Int,
    onOpenLinerNotes: () -> Unit,
    positionMsFlow: StateFlow<Long>? = null,
    lyricOffsetMs: Long = 0L,
    isPlaying: Boolean = false,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }

    var swipeDragOffset by remember { mutableFloatStateOf(0f) }
    val animatedSwipeOffset by animateFloatAsState(
        targetValue = swipeDragOffset,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 420f
        ),
        label = "sleeveSwipeOffset"
    )

    // Smooth peeking vinyl disc emergence + inertial rotation while playing
    val peekingDiscOffset by animateDpAsState(
        targetValue = if (isPlaying) 0.dp else (-18).dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = 320f
        ),
        label = "sleeveDiscPeek"
    )
    var vinylAngle by remember { mutableFloatStateOf(0f) }
    var vinylVel by remember { mutableFloatStateOf(if (isPlaying) 54f else 0f) }
    LaunchedEffect(isPlaying) {
        var last = 0L
        while (isPlaying || vinylVel > 0.1f) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    if (isPlaying) {
                        vinylVel += (54f - vinylVel) * (dt * 6f).coerceIn(0f, 1f)
                    } else {
                        vinylVel = (vinylVel - 120f * dt).coerceAtLeast(0f)
                    }
                    vinylAngle = (vinylAngle + vinylVel * dt) % 360f
                }
                last = now
            }
            if (!isPlaying && vinylVel <= 0.1f) break
        }
    }

    val isUnsyncedOnly = remember(lyrics) {
        lyrics.isNotEmpty() && lyrics.none { it.timeMs >= 0L }
    }
    val posFlowState = if (!isUnsyncedOnly && lyrics.isNotEmpty()) {
        positionMsFlow?.collectAsStateWithLifecycle()
    } else {
        null
    }
    val latestFallback by rememberUpdatedState(positionMs)
    val latestOffset by rememberUpdatedState(lyricOffsetMs)
    val readLivePositionMs: () -> Long = remember(posFlowState) {
        { posFlowState?.value?.plus(latestOffset) ?: latestFallback }
    }
    val activeLine by remember(lyrics, isUnsyncedOnly, readLivePositionMs) {
        derivedStateOf {
            when {
                lyrics.isEmpty() -> null
                isUnsyncedOnly -> lyrics.firstOrNull()
                else -> {
                    val idx = LyricsTimingEngine.findActiveLineIndex(lyrics, readLivePositionMs())
                    lyrics.getOrNull(idx) ?: lyrics.first()
                }
            }
        }
    }

    val hasRealLyrics = activeLine != null
    Column(
        modifier = Modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .then(
                if (hasRealLyrics) Modifier else Modifier.padding(horizontal = 4.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.58f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (hasRealLyrics) 1.24f else 1.12f)
                .pointerInput(track?.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeDragOffset <= -swipeThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipNext()
                            } else if (swipeDragOffset >= swipeThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipPrevious()
                            }
                            swipeDragOffset = 0f
                        },
                        onDragCancel = { swipeDragOffset = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            swipeDragOffset = (swipeDragOffset + dragAmount * 0.72f)
                                .coerceIn(-swipeThresholdPx * 1.45f, swipeThresholdPx * 1.45f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Subtle vinyl peeking out right side of gatefold sleeve, spinning gently when active
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { androidx.compose.ui.unit.IntOffset(peekingDiscOffset.roundToPx(), 0) }
                    .padding(end = 6.dp)
                    .size(204.dp)
                    .graphicsLayer { rotationZ = vinylAngle }
            ) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f
                drawCircle(color = colors.vinylBody, radius = r, center = c)
                for (g in 1..6) {
                    drawCircle(
                        color = Color.White.copy(alpha = if (g % 2 == 0) 0.11f else 0.06f),
                        radius = r * (0.45f + g * 0.08f),
                        center = c,
                        style = Stroke(width = 1f)
                    )
                }
                // Warm specular sheen arc that turns visibly with disc angle
                drawArc(
                    color = Color.White.copy(alpha = 0.12f),
                    startAngle = -28f,
                    sweepAngle = 52f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * 0.78f, c.y - r * 0.78f),
                    size = androidx.compose.ui.geometry.Size(r * 1.56f, r * 1.56f),
                    style = Stroke(width = 16f)
                )
            }

            // Heavyweight Cardstock Sleeve with side Japanese OBI band beside art (never covering cover text)
            AnimatedContent(
                targetState = track,
                contentKey = { it?.id ?: "" },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = animatedSwipeOffset
                        rotationZ = (animatedSwipeOffset / swipeThresholdPx) * 2.5f
                    },
                transitionSpec = {
                    (slideInHorizontally(tween(240)) { it / 5 } +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(240)) +
                        fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(180)) { -it / 6 } + fadeOut(tween(160)))
                },
                label = "sleeveArtworkSwap"
            ) { renderedTrack ->
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .shadow(6.dp, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(20.dp)
                            .background(colors.primaryContainer)
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "L\nT\nD",
                            style = typo.monoBold.copy(fontSize = 10.sp, lineHeight = 11.sp),
                            color = colors.onPrimaryContainer
                        )
                        Text(
                            text = renderedTrack?.sideCode ?: "A1",
                            style = typo.monoMicro.copy(fontSize = 10.sp),
                            color = colors.onPrimaryContainer
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                    ) {
                        TrackCoverImage(
                            track = renderedTrack,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = renderedTrack?.album ?: "Cover",
                            targetSizePx = 1024
                        )
                    }
                }
            }
        }

        // Only surface live lyrics bar on the sleeve when actual synced/unsynced lyrics are present.
        if (hasRealLyrics) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shabekiTactilePress(pressedScale = 0.98f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenLinerNotes)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lyrics",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.primary
                    )
                    if (isPlaying) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.primary,
                            barCount = 3,
                            modifier = Modifier.size(width = 13.dp, height = 10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val sleeveLine = activeLine!!
                AnimatedContent(
                    targetState = sleeveLine,
                    contentKey = { "${it.timeMs}:${it.text}" },
                    transitionSpec = {
                        (slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(150)))
                    },
                    label = "sleeveLyricLine"
                ) { line ->
                    if (line.words.isNotEmpty() && !isUnsyncedOnly) {
                        val livePositionMs = readLivePositionMs()
                        val wordText = buildAnnotatedString {
                            line.words.forEach { w ->
                                val spoken = livePositionMs >= w.startMs
                                withStyle(
                                    SpanStyle(
                                        color = if (spoken) colors.primary else colors.onSurface.copy(alpha = 0.72f),
                                        fontWeight = if (spoken) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                ) {
                                    append(w.text)
                                }
                            }
                        }
                        Text(
                            text = wordText,
                            style = typo.editorialSubhead.copy(
                                fontSize = 14.sp,
                                fontStyle = FontStyle.Italic,
                                fontFeatureSettings = "liga 0, clig 0"
                            ).forScript(line.text, useSerif = true),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = stylizeScriptText(line.text, useSerif = true),
                            style = typo.editorialSubhead.copy(
                                fontSize = 14.sp,
                                fontStyle = FontStyle.Italic,
                                fontFeatureSettings = "liga 0, clig 0"
                            ).forScript(line.text, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private val previewTrack = Track(
    id = "preview_1",
    title = "Sample Track",
    artist = "Shabeki Player",
    album = "Preview Album",
    catalogNumber = "CAT. S-001",
    sideCode = "A1",
    durationMs = 348_000L,
    sourceType = SourceType.LOCAL,
    mediaUri = "",
    codecLabel = "FLAC 24/96",
    yearLabel = "2026"
)

@Preview(showBackground = true, widthDp = 390, heightDp = 820, name = "Platter — Stoneware Daylight")
@Composable
private fun PlatterDaylightPreview() {
    ShabekiTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalShabekiColors.current.surface)) {
            PlatterScreen(
                playback = PlaybackSnapshot(
                    currentTrack = previewTrack,
                    isPlaying = true,
                    positionMs = 134_000L,
                    durationMs = 348_000L
                ),
                deckMode = PlatterDeckMode.TURNTABLE,
                lyrics = emptyList(),
                lyricOffsetMs = 0L,
                speedMultiplier = 1.0f,
                isDarkSurface = false,
                statusBanner = null,
                resolveCoverResId = { 0 },
                onToggleSurface = {},
                onToggleDeckMode = {},
                onTogglePlayPause = {},
                onSeekToMs = {},
                onSkipPrevious = {},
                onSkipNext = {},
                onToggleShuffle = {},
                onToggleRepeatOne = {},
                onOpenCrates = {},
                onOpenAcoustics = {},
                onOpenLinerNotes = {},
                onDismissBanner = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 820, name = "Platter — Monolith Sleeve")
@Composable
private fun PlatterSleevePreview() {
    ShabekiTheme(surfaceMode = SurfaceMode.KILN_CHARCOAL) {
        Box(modifier = Modifier.background(LocalShabekiColors.current.surface)) {
            PlatterScreen(
                playback = PlaybackSnapshot(
                    currentTrack = previewTrack,
                    isPlaying = false,
                    positionMs = 134_000L,
                    durationMs = 348_000L
                ),
                deckMode = PlatterDeckMode.SLEEVE,
                lyrics = listOf(LyricLine(0L, "Sample lyric line for preview")),
                lyricOffsetMs = 0L,
                speedMultiplier = 1.0f,
                isDarkSurface = true,
                statusBanner = null,
                resolveCoverResId = { 0 },
                onToggleSurface = {},
                onToggleDeckMode = {},
                onTogglePlayPause = {},
                onSeekToMs = {},
                onSkipPrevious = {},
                onSkipNext = {},
                onToggleShuffle = {},
                onToggleRepeatOne = {},
                onOpenCrates = {},
                onOpenAcoustics = {},
                onOpenLinerNotes = {},
                onDismissBanner = {}
            )
        }
    }
}
