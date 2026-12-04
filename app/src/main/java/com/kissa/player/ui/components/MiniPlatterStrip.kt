package com.kissa.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kissa.player.data.model.Track
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow

@Composable
fun MiniPlatterStrip(
    track: Track?,
    isPlaying: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    resolveCoverResId: (String?) -> Int,
    onOpenPlatter: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (track == null) return
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 30.dp.toPx() } }
    val axisLockSlopPx = remember(density) { with(density) { 6.dp.toPx() } }
    val safeDur = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)

    var dragAxis by remember { mutableIntStateOf(0) } // 0=undecided, 1=horiz, 2=vert
    var accumDragX by remember { mutableFloatStateOf(0f) }
    var accumDragY by remember { mutableFloatStateOf(0f) }
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var swipeOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedSwipeX by animateFloatAsState(
        targetValue = swipeOffsetX,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 440f
        ),
        label = "miniStripSwipeX"
    )
    val animatedSwipeY by animateFloatAsState(
        targetValue = swipeOffsetY,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 440f
        ),
        label = "miniStripSwipeY"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = animatedSwipeY }
            .background(colors.surfaceContainerLow)
            .paperGrainBackground(alpha = 0.045f)
            .pointerInput(track.id) {
                detectDragGestures(
                    onDragStart = {
                        dragAxis = 0
                        accumDragX = 0f
                        accumDragY = 0f
                        swipeOffsetX = 0f
                        swipeOffsetY = 0f
                    },
                    onDragEnd = {
                        when (dragAxis) {
                            1 -> {
                                if (swipeOffsetX <= -swipeThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipNext()
                                } else if (swipeOffsetX >= swipeThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipPrevious()
                                }
                            }
                            2 -> {
                                if (swipeOffsetY <= -expandThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPlatter()
                                }
                            }
                        }
                        dragAxis = 0
                        accumDragX = 0f
                        accumDragY = 0f
                        swipeOffsetX = 0f
                        swipeOffsetY = 0f
                    },
                    onDragCancel = {
                        dragAxis = 0
                        accumDragX = 0f
                        accumDragY = 0f
                        swipeOffsetX = 0f
                        swipeOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (dragAxis == 0) {
                            accumDragX += dragAmount.x
                            accumDragY += dragAmount.y
                            val ax = kotlin.math.abs(accumDragX)
                            val ay = kotlin.math.abs(accumDragY)
                            if (maxOf(ax, ay) >= axisLockSlopPx) {
                                dragAxis = if (ay >= ax && accumDragY < 0f) {
                                    swipeOffsetY = (accumDragY * 0.65f).coerceIn(-expandThresholdPx * 1.6f, 0f)
                                    2
                                } else {
                                    swipeOffsetX = (accumDragX * 0.55f).coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                                    1
                                }
                            }
                        } else if (dragAxis == 2) {
                            swipeOffsetY = (swipeOffsetY + dragAmount.y * 0.65f)
                                .coerceIn(-expandThresholdPx * 1.6f, 0f)
                        } else {
                            swipeOffsetX = (swipeOffsetX + dragAmount.x * 0.55f)
                                .coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                        }
                    }
                )
            }
            .clickable(onClick = onOpenPlatter)
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.7f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = animatedSwipeX }
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = track,
                contentKey = { it.id },
                transitionSpec = {
                    (scaleIn(initialScale = 0.88f, animationSpec = tween(200)) + fadeIn(tween(200))) togetherWith
                        (scaleOut(targetScale = 0.88f, animationSpec = tween(140)) + fadeOut(tween(140)))
                },
                label = "miniCoverSwap"
            ) { renderedTrack ->
                MiniArtworkThumb(
                    track = renderedTrack,
                    resolveCoverResId = resolveCoverResId
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            AnimatedContent(
                targetState = track,
                contentKey = { it.id },
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (slideInHorizontally(tween(200)) { it / 6 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(140)) { -it / 8 } + fadeOut(tween(140)))
                },
                label = "miniTrackInfoSwap"
            ) { renderedTrack ->
                val renderedDur = durationMs.coerceAtLeast(renderedTrack.durationMs).coerceAtLeast(1L)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stylizeScriptText(renderedTrack.title),
                        style = typo.ledgerTitle.forScript(renderedTrack.title),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier
                                    .padding(end = 5.dp)
                                    .size(width = 11.dp, height = 10.dp)
                            )
                        }
                        Text(
                            text = stylizeScriptText(renderedTrack.artist),
                            style = typo.body.copy(fontSize = 12.sp).forScript(renderedTrack.artist),
                            color = colors.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        MiniTimecodeText(
                            positionMsFlow = positionMsFlow,
                            durationMs = renderedDur,
                            isLiveStream = renderedTrack.isLiveStream
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .kissaTactilePress(pressedScale = 0.90f, enableHaptic = true)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .kissaTactilePress(pressedScale = 0.92f, enableHaptic = true)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.72f, animationSpec = tween(150)) + fadeIn(tween(150))) togetherWith
                                (scaleOut(targetScale = 0.72f, animationSpec = tween(100)) + fadeOut(tween(100)))
                        },
                        label = "miniPlayMorph"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .kissaTactilePress(pressedScale = 0.90f, enableHaptic = true)
                        .clip(CircleShape)
                        .clickable(onClick = onSkipNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Scoped bottom 2dp accent progress bar so playback ticks never recompose surrounding UI
        MiniProgressHairline(
            positionMsFlow = positionMsFlow,
            durationMs = safeDur,
            isLiveStream = track.isLiveStream
        )
    }
}

@Composable
private fun MiniProgressHairline(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isLiveStream: Boolean
) {
    val colors = LocalKissaColors.current
    val pos by positionMsFlow.collectAsStateWithLifecycle()
    val rawFraction = if (isLiveStream) 1f else (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(240),
        label = "miniProgressFill"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(colors.surfaceContainerHighest)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(smoothFraction)
                .height(2.dp)
                .background(colors.primary)
        )
    }
}

@Composable
private fun MiniTimecodeText(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isLiveStream: Boolean
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val pos by positionMsFlow.collectAsStateWithLifecycle()
    Text(
        text = if (isLiveStream) " · LIVE FLAC" else " · ${formatTimecode(pos)}/${formatTimecode(durationMs)}",
        style = typo.monoMicro,
        color = colors.primary,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
private fun MiniArtworkThumb(
    track: Track,
    resolveCoverResId: (String?) -> Int
) {
    val colors = LocalKissaColors.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), shape),
        contentAlignment = Alignment.Center
    ) {
        TrackCoverImage(
            track = track,
            resolveCoverResId = resolveCoverResId,
            contentDescription = track.album,
            targetSizePx = 160
        )
    }
}
