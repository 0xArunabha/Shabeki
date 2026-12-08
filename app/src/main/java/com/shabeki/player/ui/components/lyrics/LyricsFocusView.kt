package com.shabeki.player.ui.components.lyrics

import com.shabeki.player.ui.components.nowPlayingBackdrop
import com.shabeki.player.ui.components.nowPlayingSheetDrag
import com.shabeki.player.ui.components.nowPlayingHeroTarget
import com.shabeki.player.ui.components.rememberNowPlayingHeroImageReady
import android.graphics.PathMeasure
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.lyrics.LyricsTransliterator
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Asymmetric S-curve separating the top curved hero cover from the lower lyrics curtain.
 * Both the hero clip shape and the cached PathMeasure progress arc read these normalized control points.
 */
private fun curvedHeroRightEndY(h: Float): Float = h * 0.58f
private fun curvedHeroLeftStartY(h: Float): Float = h * 0.94f
private fun curvedHeroCtrl1X(w: Float): Float = w * 0.36f
private fun curvedHeroCtrl1Y(h: Float): Float = h * 1.00f
private fun curvedHeroCtrl2X(w: Float): Float = w * 0.74f
private fun curvedHeroCtrl2Y(h: Float): Float = h * 0.87f

private const val FOCUS_SCROLL_STIFFNESS = 195f
private const val FOCUS_INACTIVE_SCALE = 0.84f

private fun buildCurvedHeroClipShape(): GenericShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, curvedHeroRightEndY(h))
    cubicTo(
        curvedHeroCtrl2X(w),
        curvedHeroCtrl2Y(h),
        curvedHeroCtrl1X(w),
        curvedHeroCtrl1Y(h),
        0f,
        curvedHeroLeftStartY(h)
    )
    close()
}

/**
 * Clean-room focused poster lyrics view engineered for locked 60/120fps motion:
 * - Zero idle VSync GPU mask re-rasterization on the curved cover hero
 * - Zero-allocation `drawWithCache` Bezier progress arc with glowing playhead bead & seam bloom
 * - Interactive hero artwork (horizontal swipe to skip prev/next, double-tap to play/pause)
 * - Continuous spring-followed `LazyColumn` + unified `LyricSweepText` (zero layout jump or word-box jitter)
 * - Pluggable top deck switcher slot for seamless use inside Now Playing and Lyrics Stage
 */
@Composable
fun LyricsFocusView(
    track: Track?,
    lyrics: List<LyricLine>,
    activeIdx: Int,
    hasRealTimestamps: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isLoadingLyrics: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    durationMs: Long,
    positionProvider: () -> Long,
    effectivePositionProvider: () -> Long,
    backdropPalette: AlbumBackdropPalette?,
    albumSeedColor: Color?,
    resolveCoverResId: (String?) -> Int,
    onToggleFavorite: (() -> Unit)?,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onRefreshLyrics: () -> Unit,
    onSwitchToStageList: () -> Unit,
    onOpenOptionsMenu: (() -> Unit)?,
    optionsMenuContent: @Composable () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    motionStyle: LyricsMotionStyle = if (smoothMotion) LyricsMotionStyle.SMOOTH else LyricsMotionStyle.STATIC,
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    deckModeSwitcherContent: (@Composable () -> Unit)? = null,
    showCollapseOnStart: Boolean = false
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Ensure the AGSL sweep shader is prewarmed off the main thread when entering via Platter deck mode.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { prewarmLyricSweepShader() }
    }

    val fallbackSeed = albumSeedColor ?: colors.primary
    val targetLeftTone = lerp(backdropPalette?.bottomLeft ?: fallbackSeed, Color(0xFF1A1410), 0.36f)
    val targetRightTone = lerp(backdropPalette?.bottomRight ?: fallbackSeed, Color(0xFF0D1716), 0.36f)
    val targetAccentTone = lerp(backdropPalette?.seed ?: fallbackSeed, Color.White, 0.28f)

    val leftTone by animateColorAsState(
        targetValue = targetLeftTone,
        animationSpec = tween(550),
        label = "focusLeftTone"
    )
    val rightTone by animateColorAsState(
        targetValue = targetRightTone,
        animationSpec = tween(550),
        label = "focusRightTone"
    )
    val accentGlow by animateColorAsState(
        targetValue = targetAccentTone,
        animationSpec = tween(550),
        label = "focusAccentGlow"
    )
    val glowSecondary = remember(leftTone, rightTone) { lerp(leftTone, rightTone, 0.5f) }

    // Continuous 60/120fps playhead clock extrapolated cleanly between 300ms engine ticks.
    val smoothRawPositionProvider = rememberSmoothPlayheadProvider(
        trackKey = track?.id,
        isPlaying = isPlaying,
        smoothMotion = smoothMotion,
        rawPositionProvider = positionProvider
    )
    val smoothEffectivePositionProvider: () -> Long = remember(
        smoothRawPositionProvider,
        positionProvider,
        effectivePositionProvider
    ) {
        {
            val offsetMs = effectivePositionProvider() - positionProvider()
            smoothRawPositionProvider() + offsetMs
        }
    }

    val heroClipShape = remember { buildCurvedHeroClipShape() }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val scrubFocus by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "focusCurveScrub"
    )

    // Cover gesture states: horizontal artwork swipe to skip & double-tap play/pause feedback.
    val swipeDragPx = remember { Animatable(0f) }
    var coverGestureBadgePlaying by remember { mutableStateOf<Boolean?>(null) }
    val latestSkipPrevious by rememberUpdatedState(onSkipPrevious)
    val latestSkipNext by rememberUpdatedState(onSkipNext)
    val latestTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestSeekToMs by rememberUpdatedState(onSeekToMs)

    val swipeSkipThresholdPx = remember(density) { with(density) { 68.dp.toPx() } }

    LaunchedEffect(track?.id) {
        swipeDragPx.snapTo(0f)
        coverGestureBadgePlaying = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // Rounded at the top while Now Playing is still rising; a plain fill otherwise.
            .nowPlayingBackdrop(SolidColor(Color(0xFF090B0B)))
            // Single cached ambient shader set (zero idle per-frame gradient allocations)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind {}
                } else {
                    val darkBase = lerp(glowSecondary, Color(0xFF070909), 0.72f)
                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(darkBase, darkBase.copy(alpha = 0.96f), Color(0xFF080A0A))
                    )
                    val leftBrush = Brush.radialGradient(
                        colors = listOf(leftTone.copy(alpha = 0.88f), Color.Transparent),
                        center = Offset(w * 0.14f, h * 0.68f),
                        radius = max(w, h) * 0.74f
                    )
                    val rightBrush = Brush.radialGradient(
                        colors = listOf(rightTone.copy(alpha = 0.88f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.80f),
                        radius = max(w, h) * 0.68f
                    )
                    val lyricSpotlightBrush = Brush.radialGradient(
                        colors = listOf(accentGlow.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(w * 0.40f, h * 0.70f),
                        radius = w * 0.72f
                    )
                    onDrawBehind {
                        drawRect(baseBrush)
                        drawRect(leftBrush)
                        drawRect(rightBrush)
                        drawRect(lyricSpotlightBrush)
                    }
                }
            }
    ) {
        val heroHeight = (maxHeight * 0.52f).coerceIn(276.dp, 440.dp)
        val seamBandHeight = 52.dp
        val safeDuration = durationMs.coerceAtLeast(1L)
        val featherMistColor = remember(glowSecondary) { lerp(glowSecondary, Color(0xFF090B0B), 0.74f) }

        // 1. Curved Hero Cover Artwork (zero continuous re-rasterization; responds only on user touch)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .nowPlayingHeroTarget(cornerRadius = 0.dp, targetSizePx = 720)
                .clip(heroClipShape)
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track?.album ?: "Cover artwork",
                targetSizePx = 720,
                onImageReady = rememberNowPlayingHeroImageReady(),
                richFallback = true,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val drag = swipeDragPx.value
                        if (drag != 0f) {
                            val swipeRatio = (abs(drag) / swipeSkipThresholdPx).coerceIn(0f, 1f)
                            val scale = 1f - 0.03f * swipeRatio
                            scaleX = scale
                            scaleY = scale
                            translationX = drag * 0.45f
                            alpha = 1f - 0.24f * swipeRatio
                        }
                    }
            )

            // Top contrast scrim (status bar icons & header) + lower optical feather into curved seam
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topScrim = Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.46f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.26f
                        )
                        val lowerMist = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, featherMistColor.copy(alpha = 0.62f)),
                            startY = size.height * 0.56f,
                            endY = size.height
                        )
                        onDrawBehind {
                            drawRect(topScrim)
                            drawRect(lowerMist)
                        }
                    }
            )

            AnimatedVisibility(
                visible = coverGestureBadgePlaying != null,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
                exit = fadeOut(tween(240)) + scaleOut(targetScale = 1.08f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val showPause = coverGestureBadgePlaying == false
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // 2. Zero-Allocation Cached Bezier Seam Progress Arc + Optical Playhead Bead
        // This layer sits above the cover with the same bounds, so it takes every touch on the
        // hero and handles all of them. Above the seam band: double-tap toggles play/pause and a
        // horizontal swipe skips. Inside the band: tap seeks and a horizontal drag scrubs.
        // Vertical drags pull the Now Playing sheet down.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .nowPlayingSheetDrag()
                .pointerInput(track?.id, safeDuration) {
                    val seamZoneTop = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    fun seekToX(x: Float) {
                        val frac = (x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestSeekToMs((frac * safeDuration).toLong())
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        if (down.position.y >= seamZoneTop) {
                            // Seam taps seek immediately, without waiting out the double-tap window.
                            up.consume()
                            seekToX(up.position.x)
                            return@awaitEachGesture
                        }
                        val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                            awaitFirstDown()
                        } ?: return@awaitEachGesture
                        val secondUp = waitForUpOrCancellation() ?: return@awaitEachGesture
                        secondUp.consume()
                        if (secondDown.position.y >= seamZoneTop) {
                            seekToX(secondUp.position.x)
                            return@awaitEachGesture
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        coverGestureBadgePlaying = !latestIsPlaying
                        latestTogglePlayPause()
                        scope.launch {
                            delay(750L)
                            coverGestureBadgePlaying = null
                        }
                    }
                }
                .pointerInput(track?.id, safeDuration, swipeSkipThresholdPx) {
                    val seamZoneTop = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    var coverSwipe = false
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (offset.y >= seamZoneTop) {
                                isScrubbing = true
                                scrubFraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                coverSwipe = true
                            }
                        },
                        onDragEnd = {
                            if (isScrubbing) {
                                latestSeekToMs((scrubFraction * safeDuration).toLong())
                                isScrubbing = false
                            }
                            if (coverSwipe) {
                                val dist = swipeDragPx.value
                                if (dist <= -swipeSkipThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestSkipNext()
                                } else if (dist >= swipeSkipThresholdPx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestSkipPrevious()
                                }
                                scope.launch {
                                    swipeDragPx.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.78f, stiffness = 420f)
                                    )
                                }
                            }
                            coverSwipe = false
                        },
                        onDragCancel = {
                            isScrubbing = false
                            if (coverSwipe) {
                                scope.launch { swipeDragPx.animateTo(0f, spring(stiffness = 420f)) }
                            }
                            coverSwipe = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (isScrubbing) {
                                change.consume()
                                scrubFraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            } else if (coverSwipe) {
                                change.consume()
                                val clamped = (swipeDragPx.value + dragAmount).coerceIn(-swipeSkipThresholdPx * 1.6f, swipeSkipThresholdPx * 1.6f)
                                scope.launch { swipeDragPx.snapTo(clamped) }
                            }
                        }
                    )
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) {
                        onDrawBehind {}
                    } else {
                        val seamComposePath = Path().apply {
                            moveTo(0f, curvedHeroLeftStartY(h))
                            cubicTo(
                                curvedHeroCtrl1X(w),
                                curvedHeroCtrl1Y(h),
                                curvedHeroCtrl2X(w),
                                curvedHeroCtrl2Y(h),
                                w,
                                curvedHeroRightEndY(h)
                            )
                        }
                        val seamAndroidPath = seamComposePath.asAndroidPath()
                        val measure = PathMeasure(seamAndroidPath, false)
                        val totalLen = measure.length
                        val segAndroidPath = android.graphics.Path()
                        val segComposePath = segAndroidPath.asComposePath()
                        val tipPos = FloatArray(2)

                        onDrawBehind {
                            if (totalLen <= 0f) return@onDrawBehind
                            val liveFrac = (smoothRawPositionProvider().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                            val frac = if (isScrubbing) scrubFraction else liveFrac

                            drawPath(
                                path = seamComposePath,
                                color = Color.White.copy(alpha = 0.20f),
                                style = Stroke(
                                    width = (2.2f + 0.8f * scrubFocus).dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            if (frac > 0.002f) {
                                segAndroidPath.rewind()
                                if (measure.getSegment(0f, totalLen * frac, segAndroidPath, true)) {
                                    drawPath(
                                        path = segComposePath,
                                        color = accentGlow.copy(alpha = 0.28f + 0.20f * scrubFocus),
                                        style = Stroke(
                                            width = (7.0f + 3.2f * scrubFocus).dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                    drawPath(
                                        path = segComposePath,
                                        color = Color.White.copy(alpha = 0.86f + 0.14f * scrubFocus),
                                        style = Stroke(
                                            width = (2.8f + 1.5f * scrubFocus).dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }

                            if (measure.getPosTan(totalLen * frac, tipPos, null)) {
                                val tip = Offset(tipPos[0], tipPos[1])
                                val haloRadius = (8.0f + 5.5f * scrubFocus).dp.toPx()
                                val coreRadius = (3.4f + 2.2f * scrubFocus).dp.toPx()
                                drawCircle(
                                    color = accentGlow.copy(alpha = 0.30f + 0.22f * scrubFocus),
                                    radius = haloRadius,
                                    center = tip
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.92f + 0.08f * scrubFocus),
                                    radius = coreRadius,
                                    center = tip
                                )
                            }
                        }
                    }
                }
        )

        // 3. Minimal Header Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 14.dp, end = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCollapseOnStart) {
                FocusFrostedIconCircle(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse Now Playing",
                    size = 36.dp,
                    iconSize = 20.dp,
                    alpha = 0.24f,
                    onClick = onClose
                )
            } else {
                Spacer(modifier = Modifier.size(36.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (deckModeSwitcherContent != null) {
                    deckModeSwitcherContent()
                }
                if (onToggleRomanization != null) {
                    FocusFrostedIconCircle(
                        icon = Icons.Rounded.Translate,
                        contentDescription = if (romanizationEnabled) "Hide romanized captions" else "Show romanized captions",
                        size = 34.dp,
                        iconSize = 17.dp,
                        alpha = if (romanizationEnabled) 0.30f else 0.16f,
                        tint = if (romanizationEnabled) Color.White else Color.White.copy(alpha = 0.72f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleRomanization(!romanizationEnabled)
                        }
                    )
                }
                FocusFrostedIconCircle(
                    icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    contentDescription = "Full scrolling lyrics",
                    size = 34.dp,
                    iconSize = 18.dp,
                    alpha = 0.20f,
                    onClick = onSwitchToStageList
                )
                if (onOpenOptionsMenu != null) {
                    Box {
                        FocusFrostedIconCircle(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Lyrics options",
                            size = 34.dp,
                            iconSize = 18.dp,
                            alpha = 0.20f,
                            onClick = onOpenOptionsMenu
                        )
                        optionsMenuContent()
                    }
                }
                if (!showCollapseOnStart) {
                    FocusFrostedIconCircle(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close lyrics",
                        size = 34.dp,
                        iconSize = 20.dp,
                        alpha = 0.26f,
                        onClick = onClose
                    )
                }
            }
        }

        // Floating Scrubbing Clock Pill
        if (isScrubbing) {
            val scrubMs = (scrubFraction * safeDuration).toLong()
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                    .padding(horizontal = 13.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${formatFocusClock(scrubMs)} / ${formatFocusClock(safeDuration)}",
                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    color = Color.White
                )
            }
        }

        // 4. Lower Expressive Lyrics Stage — Continuous Spring Scroll + Unified LyricSweepText
        val lowerTopPad = (heroHeight - 12.dp).coerceAtLeast(212.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(top = lowerTopPad, bottom = 74.dp, start = 24.dp, end = 82.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            when {
                isLoadingLyrics -> {
                    Text(
                        text = "Loading lyrics…",
                        style = typo.editorialSubhead.copy(fontSize = 22.sp),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                lyrics.isEmpty() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "No lyrics yet",
                            style = typo.editorialSubhead.copy(fontSize = 24.sp),
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Row(
                            modifier = Modifier
                                .shabekiTactilePress(pressedScale = 0.94f)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClick = onRefreshLyrics)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Search lyrics",
                                style = typo.uiMicro,
                                color = Color.White
                            )
                        }
                    }
                }

                else -> {
                    FocusSyncedLyricStage(
                        trackId = track?.id,
                        lyrics = lyrics,
                        activeIdx = activeIdx,
                        hasRealTimestamps = hasRealTimestamps,
                        romanizationEnabled = romanizationEnabled,
                        smoothMotion = smoothMotion,
                        motionStyle = motionStyle,
                        accentGlow = accentGlow,
                        positionProvider = smoothEffectivePositionProvider,
                        onSeekToMs = onSeekToMs,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // 5. Bottom-Left Minimal Track Metadata + Scoped 1Hz Clock
        FocusTrackFooter(
            track = track,
            safeDuration = safeDuration,
            positionProvider = positionProvider,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 92.dp, bottom = 22.dp)
        )

        // 6. Bottom-Right One-Handed Vertical Frosted Transport Stack
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (onToggleFavorite != null) {
                FocusFrostedIconCircle(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                    tint = if (isFavorite) Color(0xFFFF7A8A) else Color.White,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFavorite()
                    }
                )
            }
            FocusFrostedIconCircle(
                icon = Icons.Rounded.FastRewind,
                contentDescription = "Previous track",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkipPrevious()
                }
            )
            FocusFrostedIconCircle(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                alpha = if (isPlaying) 0.28f else 0.22f,
                iconSize = 24.dp,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePlayPause()
                }
            )
            FocusFrostedIconCircle(
                icon = Icons.Rounded.FastForward,
                contentDescription = "Next track",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkipNext()
                }
            )
        }
    }
}

@Composable
private fun FocusSyncedLyricStage(
    trackId: String?,
    lyrics: List<LyricLine>,
    activeIdx: Int,
    hasRealTimestamps: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    motionStyle: LyricsMotionStyle,
    accentGlow: Color,
    positionProvider: () -> Long,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var userBrowsing by remember(trackId) { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            userBrowsing = true
        } else if (userBrowsing) {
            delay(2400L)
            userBrowsing = false
        }
    }

    val scrollVelocity = remember(trackId) { FloatArray(1) }
    LaunchedEffect(activeIdx, userBrowsing, hasRealTimestamps, trackId, smoothMotion) {
        if (!hasRealTimestamps || activeIdx < 0 || userBrowsing) return@LaunchedEffect
        val target = activeIdx.coerceIn(0, lyrics.lastIndex)
        val initialInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (initialInfo == null) {
            scrollVelocity[0] = 0f
            if (abs(target - listState.firstVisibleItemIndex) > 8) {
                listState.scrollToItem((target - 2).coerceAtLeast(0))
            }
            listState.animateScrollToItem(target)
            return@LaunchedEffect
        }
        if (!smoothMotion) {
            scrollVelocity[0] = 0f
            listState.scrollBy(initialInfo.offset.toFloat())
            return@LaunchedEffect
        }

        // Critically damped spring pull anchoring active line neatly into the top spotlight band.
        val damping = 2f * sqrt(FOCUS_SCROLL_STIFFNESS)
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
            val nv = v + (FOCUS_SCROLL_STIFFNESS * remaining - damping * v) * dt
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

    val litColor = Color.White
    val unlitActiveColor = Color.White.copy(alpha = 0.36f)
    val pastColor = Color.White.copy(alpha = 0.32f)
    val futureColor = Color.White.copy(alpha = 0.46f)
    val activeLineStyle = remember(typo, hasRealTimestamps) {
        typo.editorialSubhead.copy(
            fontSize = if (hasRealTimestamps) 26.sp else 20.sp,
            lineHeight = if (hasRealTimestamps) 34.sp else 28.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = if (hasRealTimestamps) 44.dp else 14.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(if (hasRealTimestamps) 12.dp else 14.dp),
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val topFadePx = 28.dp.toPx().coerceAtMost(size.height * 0.22f)
                val bottomFadePx = 36.dp.toPx().coerceAtMost(size.height * 0.28f)
                val topMask = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = topFadePx
                )
                val bottomMask = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = (size.height - bottomFadePx).coerceAtLeast(0f),
                    endY = size.height
                )
                onDrawWithContent {
                    drawContent()
                    if (topFadePx > 0f) {
                        drawRect(
                            brush = topMask,
                            topLeft = Offset.Zero,
                            size = Size(size.width, topFadePx),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    if (bottomFadePx > 0f) {
                        drawRect(
                            brush = bottomMask,
                            topLeft = Offset(0f, size.height - bottomFadePx),
                            size = Size(size.width, bottomFadePx),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
            }
    ) {
        itemsIndexed(
            items = lyrics,
            key = { idx, line -> "focus_row_${idx}_${line.timeMs}_${line.text.hashCode()}" }
        ) { idx, line ->
            val isActive = hasRealTimestamps && idx == activeIdx
            val isPast = hasRealTimestamps && idx < activeIdx
            val nextStart = remember(lyrics, idx) {
                LyricsTimingEngine.resolveNextLineStartMs(lyrics, idx)
            }
            val romanized = remember(line.text, line.transliteration, romanizationEnabled) {
                if (!romanizationEnabled) null
                else line.transliteration ?: LyricsTransliterator.transliterateLine(line.text)
            }

            val animScaleState = animateFloatAsState(
                targetValue = if (!hasRealTimestamps || isActive) 1f else FOCUS_INACTIVE_SCALE,
                animationSpec = if (smoothMotion) {
                    spring(dampingRatio = 0.72f, stiffness = 340f)
                } else {
                    snap()
                },
                label = "focusRowScale"
            )
            val animAlphaState = animateFloatAsState(
                targetValue = when {
                    !hasRealTimestamps -> 0.92f
                    isActive -> 1f
                    else -> 0.92f
                },
                animationSpec = if (smoothMotion) tween(220) else snap(),
                label = "focusRowAlpha"
            )
            val romanAlphaState = animateFloatAsState(
                targetValue = if (isActive || !hasRealTimestamps) 0.86f else 0.36f,
                animationSpec = if (smoothMotion) tween(220) else snap(),
                label = "focusRomanAlpha"
            )

            val isSecondaryAgent = line.agent == "v2"
            val textAlign = if (isSecondaryAgent) TextAlign.End else TextAlign.Start

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = animScaleState.value
                        scaleX = s
                        scaleY = s
                        alpha = animAlphaState.value
                        transformOrigin = TransformOrigin(if (isSecondaryAgent) 1f else 0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = hasRealTimestamps && line.timeMs >= 0L) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        userBrowsing = false
                        onSeekToMs(line.timeMs)
                    }
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (line.text.isNotBlank()) {
                    LyricSweepText(
                        line = line,
                        nextLineStartMs = nextStart,
                        positionProvider = positionProvider,
                        isActive = isActive,
                        isPast = isPast,
                        motionStyle = motionStyle,
                        reduceMotion = !smoothMotion,
                        baseStyle = activeLineStyle,
                        litColor = litColor,
                        unlitActiveColor = unlitActiveColor,
                        inactiveColor = futureColor,
                        pastColor = pastColor,
                        textAlign = textAlign,
                        useSerif = false,
                        sweepAllSyncedLines = true,
                        expressiveWave = true,
                        spotlightColor = accentGlow,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!romanized.isNullOrBlank()) {
                    Text(
                        text = romanized,
                        style = typo.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            fontStyle = FontStyle.Italic
                        ),
                        color = accentGlow,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = textAlign,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = romanAlphaState.value }
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusTrackFooter(
    track: Track?,
    safeDuration: Long,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier
) {
    val typo = LocalShabekiTypography.current
    val wholeSecond by remember(positionProvider, safeDuration) {
        derivedStateOf { (positionProvider().coerceIn(0L, safeDuration) / 1000L) }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val artistStr = track?.artist.orEmpty().ifBlank { "Shabeki" }
        val titleStr = track?.title.orEmpty().ifBlank { "Nothing playing" }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stylizeScriptText(artistStr, useSerif = false),
                style = typo.body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    .forScript(artistStr, useSerif = false),
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(
                text = "· ${formatFocusClock(wholeSecond * 1000L)} / ${formatFocusClock(safeDuration)}",
                style = typo.monoMicro.copy(fontSize = 10.5.sp),
                color = Color.White.copy(alpha = 0.46f),
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = stylizeScriptText(titleStr, useSerif = false),
            style = typo.editorialSubhead.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold)
                .forScript(titleStr, useSerif = false),
            color = Color.White.copy(alpha = 0.96f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FocusFrostedIconCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    alpha: Float = 0.16f,
    tint: Color = Color.White
) {
    Box(
        modifier = modifier
            .size(size)
            .shabekiTactilePress(pressedScale = 0.90f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = alpha))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

private fun formatFocusClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}

/**
 * Smooths discrete ~300ms playback position updates onto the display's VSync cadence
 * without triggering Compose recomposition, so letter-by-letter sweep and curve playheads
 * advance seamlessly at 60/120fps.
 */
@Composable
private fun rememberSmoothPlayheadProvider(
    trackKey: String?,
    isPlaying: Boolean,
    smoothMotion: Boolean,
    rawPositionProvider: () -> Long
): () -> Long {
    val latestRaw by rememberUpdatedState(rawPositionProvider)
    val smoothPosState = remember(trackKey) { mutableLongStateOf(latestRaw()) }

    LaunchedEffect(trackKey, isPlaying, smoothMotion) {
        var lastReportedMs = latestRaw()
        var anchorPosMs = lastReportedMs
        var anchorFrameNs = 0L
        smoothPosState.longValue = anchorPosMs
        if (!isPlaying || !smoothMotion) {
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { frameNs ->
                val reported = latestRaw()
                if (anchorFrameNs == 0L) {
                    lastReportedMs = reported
                    anchorPosMs = reported
                    anchorFrameNs = frameNs
                    smoothPosState.longValue = reported
                    return@withFrameNanos
                }

                val elapsedMs = ((frameNs - anchorFrameNs) / 1_000_000L).coerceAtLeast(0L)
                val predicted = anchorPosMs + elapsedMs

                if (reported != lastReportedMs) {
                    lastReportedMs = reported
                    val isSeekJump = reported < predicted - 140L || abs(reported - predicted) > 420L
                    val nextAnchor = if (isSeekJump) {
                        reported
                    } else {
                        maxOf(reported, predicted.coerceAtMost(reported + 90L))
                    }
                    anchorPosMs = nextAnchor
                    anchorFrameNs = frameNs
                    smoothPosState.longValue = nextAnchor
                } else {
                    smoothPosState.longValue = predicted.coerceAtMost(lastReportedMs + 480L)
                }
            }
        }
    }

    return remember(smoothPosState, isPlaying, smoothMotion) {
        if (isPlaying && smoothMotion) {
            { smoothPosState.longValue }
        } else {
            rawPositionProvider
        }
    }
}
