package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest

// The band is an obi printed in the record's ink; the sleeve stands in it and rises above its top.
private val MiniBandHeight = 60.dp
private val MiniSleeveSize = 62.dp
private val MiniSleeveOverhang = 10.dp
private val MiniBedTop = Color(0x8C080E18)
private val MiniBedBottom = Color(0xB3080E18)
private val MiniBedLip = Color(0x1AFFFFFF)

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
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    nowPlayingSheet: NowPlayingSheetState? = null
) {
    if (track == null) return
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 30.dp.toPx() } }
    val axisLockSlopPx = remember(density) { with(density) { 6.dp.toPx() } }
    val safeDur = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val latestSkipPrevious by rememberUpdatedState(onSkipPrevious)

    var dragAxis by remember { mutableIntStateOf(0) } // 0=undecided, 1=horiz, 2=vert
    var accumDragX by remember { mutableFloatStateOf(0f) }
    var accumDragY by remember { mutableFloatStateOf(0f) }
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var swipeOffsetY by remember { mutableFloatStateOf(0f) }
    // When a sheet is attached, pulling up moves Now Playing with the finger instead of
    // nudging the strip and waiting for a threshold.
    val velocityTracker = remember { VelocityTracker() }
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
    // The band is printed in the artwork's ink, easing from one record to the next.
    val obiInk = animateColorAsState(
        targetValue = colors.obiInk,
        animationSpec = tween(480),
        label = "miniObiInk"
    )
    val obiRule = colors.onObi.copy(alpha = 0.38f)
    val bandShadow = parts.shadow

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniBandHeight + MiniSleeveOverhang)
            .graphicsLayer {
                if (nowPlayingSheet != null) {
                    alpha = nowPlayingSheet.miniStripAlpha()
                } else {
                    translationY = animatedSwipeY
                }
            }
            .pointerInput(track.id, nowPlayingSheet) {
                detectDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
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
                                if (nowPlayingSheet != null) {
                                    nowPlayingSheet.release(velocityTracker.calculateVelocity().y)
                                } else if (swipeOffsetY <= -expandThresholdPx) {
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
                        if (dragAxis == 2) nowPlayingSheet?.release(0f)
                        dragAxis = 0
                        accumDragX = 0f
                        accumDragY = 0f
                        swipeOffsetX = 0f
                        swipeOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPointerInputChange(change)
                        if (dragAxis == 0) {
                            accumDragX += dragAmount.x
                            accumDragY += dragAmount.y
                            val ax = kotlin.math.abs(accumDragX)
                            val ay = kotlin.math.abs(accumDragY)
                            if (maxOf(ax, ay) >= axisLockSlopPx) {
                                dragAxis = if (ay >= ax && accumDragY < 0f) {
                                    if (nowPlayingSheet != null) {
                                        nowPlayingSheet.dragBy(accumDragY)
                                    } else {
                                        swipeOffsetY = (accumDragY * 0.65f).coerceIn(-expandThresholdPx * 1.6f, 0f)
                                    }
                                    2
                                } else {
                                    swipeOffsetX = (accumDragX * 0.55f).coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                                    1
                                }
                            }
                        } else if (dragAxis == 2) {
                            if (nowPlayingSheet != null) {
                                nowPlayingSheet.dragBy(dragAmount.y)
                            } else {
                                swipeOffsetY = (swipeOffsetY + dragAmount.y * 0.65f)
                                    .coerceIn(-expandThresholdPx * 1.6f, 0f)
                            }
                        } else {
                            swipeOffsetX = (swipeOffsetX + dragAmount.x * 0.55f)
                                .coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                        }
                    }
                )
            }
            // The band has no key for the previous track (a swipe right does it), so it is
            // offered to TalkBack as an action instead.
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Previous track") {
                        latestSkipPrevious()
                        true
                    }
                )
            }
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = "Open Now Playing"
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenPlatter()
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(MiniBandHeight)
                .nowPlayingMiniStrip(nowPlayingSheet)
                .drawBehind {
                    // The band throws a soft shadow up onto the room above it.
                    val lift = MiniSleeveOverhang.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, bandShadow),
                            startY = -lift,
                            endY = 0f
                        ),
                        topLeft = Offset(0f, -lift),
                        size = Size(size.width, lift)
                    )
                    drawRect(obiInk.value)
                    // The band's printed top rule.
                    drawRect(obiRule, topLeft = Offset(0f, 4.dp.toPx()), size = Size(size.width, 1.dp.toPx()))
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp + MiniSleeveSize + 12.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = track,
                    contentKey = { it.id },
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { translationX = animatedSwipeX },
                    transitionSpec = {
                        (slideInHorizontally(tween(200)) { it / 6 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(140)) { -it / 8 } + fadeOut(tween(140)))
                    },
                    label = "miniTrackInfoSwap"
                ) { renderedTrack ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stylizeScriptText(renderedTrack.title, useSerif = true),
                            style = typo.trackHeadline.copy(
                                fontFamily = NewsreaderFamily,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                                fontSize = 19.sp,
                                lineHeight = 22.sp
                            ).forScript(renderedTrack.title, useSerif = true),
                            color = colors.onObi,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(renderedTrack.artist),
                            style = typo.body.copy(fontSize = 12.5.sp, lineHeight = 16.sp)
                                .forScript(renderedTrack.artist),
                            color = colors.onObiMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                MiniKeyBed(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipNext = onSkipNext
                )
            }

            // The band's printed bottom rule doubles as the progress line; ticks never recompose the strip.
            MiniProgressHairline(
                positionMsFlow = positionMsFlow,
                durationMs = safeDur,
                isLiveStream = track.isLiveStream,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }

        // The sleeve stands in the band and rises out of its top edge.
        AnimatedContent(
            targetState = track,
            contentKey = { it.id },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp)
                .nowPlayingHeroSource(nowPlayingSheet)
                .graphicsLayer { translationX = animatedSwipeX },
            transitionSpec = {
                (scaleIn(initialScale = 0.88f, animationSpec = tween(200)) + fadeIn(tween(200))) togetherWith
                    (scaleOut(targetScale = 0.88f, animationSpec = tween(140)) + fadeOut(tween(140)))
            },
            label = "miniCoverSwap"
        ) { renderedTrack ->
            MiniSleeve(
                track = renderedTrack,
                resolveCoverResId = resolveCoverResId
            )
        }
    }
}

/** Play and next: two ivory keys set into a dark recess in the band. */
@Composable
private fun MiniKeyBed(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    Row(
        modifier = Modifier
            .keyBed(parts, cornerRadius = 5.dp, top = MiniBedTop, bottom = MiniBedBottom, lip = MiniBedLip)
            .padding(start = 3.dp, end = 3.dp, top = 3.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShabekiKey(
            onClick = onTogglePlayPause,
            modifier = Modifier
                .width(42.dp)
                .shabekiBufferingAura(
                    isBuffering = isBuffering,
                    color = colors.onObi,
                    cornerRadius = 3.dp
                ),
            depth = 3.dp,
            cornerRadius = 3.dp,
            minFaceHeight = 34.dp,
            contentPadding = PaddingValues(0.dp),
            onClickLabel = if (isPlaying) "Pause" else "Play"
        ) {
            ShabekiPlayPauseIcon(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                tint = LocalContentColor.current,
                size = 17.dp,
                labelPrefix = "miniPlayMorph"
            )
        }
        ShabekiKey(
            onClick = onSkipNext,
            modifier = Modifier.width(42.dp),
            depth = 3.dp,
            cornerRadius = 3.dp,
            minFaceHeight = 34.dp,
            contentPadding = PaddingValues(0.dp),
            onClickLabel = "Next track"
        ) {
            Icon(
                imageVector = ShabekiIcons.SkipNext,
                contentDescription = "Next track",
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun MiniProgressHairline(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isLiveStream: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val trackColor = colors.onObi.copy(alpha = 0.26f)
    val fillColor = colors.onObi
    val pos = positionMsFlow.collectAsStateWithLifecycle()
    val fractionNow = {
        if (isLiveStream) 1f else (pos.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val fill = remember { Animatable(fractionNow()) }
    // Under a page that covers it the line stands still: following the song it would draw every frame.
    val covered = LocalScreenParked.current
    LaunchedEffect(durationMs, isLiveStream, covered) {
        if (!covered) snapshotFlow(fractionNow).collectLatest { fill.animateTo(it, tween(240)) }
    }

    // The fill is read while drawing, in a layer of its own: each tick (and each frame of its
    // easing) redraws two thin rectangles instead of recomposing and re-measuring the strip.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .height(1.dp)
            .graphicsLayer()
            .drawBehind {
                drawRect(trackColor)
                drawRect(fillColor, size = Size(size.width * fill.value, size.height))
            }
    )
}

@Composable
private fun MiniSleeve(
    track: Track,
    resolveCoverResId: (String?) -> Int
) {
    val colors = LocalShabekiColors.current
    Box(
        modifier = Modifier
            .size(MiniSleeveSize)
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(2.dp))
            .background(colors.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        TrackCoverImage(
            track = track,
            resolveCoverResId = resolveCoverResId,
            contentDescription = track.album,
            targetSizePx = 200
        )
    }
}
