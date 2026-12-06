package com.shabeki.player.ui.components.lyrics

import android.graphics.PathMeasure
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.lyrics.LyricsTransliterator
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * Defines the asymmetric S-curve separating the hero cover art from the lower lyrics curtain.
 * Both the hero clip shape and the cached PathMeasure progress arc read these normalized control points
 * so the track line follows the photo edge cleanly at every screen density.
 */
private fun curvedHeroRightEndY(h: Float): Float = h * 0.58f
private fun curvedHeroLeftStartY(h: Float): Float = h * 0.94f
private fun curvedHeroCtrl1X(w: Float): Float = w * 0.36f
private fun curvedHeroCtrl1Y(h: Float): Float = h * 1.00f
private fun curvedHeroCtrl2X(w: Float): Float = w * 0.74f
private fun curvedHeroCtrl2Y(h: Float): Float = h * 0.87f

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

@Immutable
private data class FocusWordToken(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

private fun buildFocusWordTokens(
    line: LyricLine,
    nextLineStartMs: Long
): List<FocusWordToken> {
    val lineStart = line.timeMs.coerceAtLeast(0L)
    val lineEnd = when {
        line.endTimeMs > lineStart -> line.endTimeMs
        nextLineStartMs > lineStart -> nextLineStartMs
        else -> lineStart + 3500L
    }

    // Preserve multi-codepoint word boundaries (critical for Devanagari / Bengali ligatures).
    if (line.words.isNotEmpty()) {
        val grouped = ArrayList<FocusWordToken>()
        val buf = StringBuilder()
        var grpStart = -1L
        var grpEnd = -1L

        fun flush() {
            val cleaned = buf.toString().trim()
            if (cleaned.isNotEmpty() && grpStart >= 0L) {
                grouped.add(FocusWordToken(cleaned, grpStart, grpEnd.coerceAtLeast(grpStart + 1L)))
            }
            buf.setLength(0)
            grpStart = -1L
            grpEnd = -1L
        }

        for ((idx, w) in line.words.withIndex()) {
            val wEnd = if (w.endMs > w.startMs) {
                w.endMs
            } else {
                line.words.getOrNull(idx + 1)?.startMs?.takeIf { it > w.startMs } ?: lineEnd
            }
            val raw = w.text
            if (raw.isBlank()) {
                flush()
                continue
            }
            val startsWithSpace = raw.first().isWhitespace()
            val endsWithSpace = raw.last().isWhitespace()
            if (startsWithSpace) flush()
            if (grpStart < 0L) grpStart = w.startMs
            buf.append(raw.trimStart())
            grpEnd = max(grpEnd, wEnd)
            if (endsWithSpace) flush()
        }
        flush()
        if (grouped.isNotEmpty()) return grouped
    }

    // Evenly weight whitespace words across line duration for standard line-synced LRC.
    val rawWords = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (rawWords.isEmpty()) return emptyList()
    val weights = rawWords.map { word -> word.length.coerceAtLeast(2).toFloat() }
    val totalWeight = weights.sum().coerceAtLeast(1f)
    val span = (lineEnd - lineStart).coerceAtLeast(1L)
    var cursorWeight = 0f
    return rawWords.mapIndexed { idx, word ->
        val start = lineStart + ((cursorWeight / totalWeight) * span).toLong()
        cursorWeight += weights[idx]
        val end = lineStart + ((cursorWeight / totalWeight) * span).toLong()
        FocusWordToken(
            text = word,
            startMs = start,
            endMs = end.coerceAtLeast(start + 1L)
        )
    }
}

/**
 * Clean-room focused poster lyrics view optimized for 120fps:
 * - Zero-allocation `drawWithCache` Bezier progress arc with glowing playhead bead & seam bloom
 * - Single cached ambient backdrop gradient set with lightweight breathing spotlight alpha
 * - Interactive hero artwork (breathing zoom while playing, swipe horizontally to skip, double-tap to play/pause)
 * - Discrete `derivedStateOf` word-by-word elastic highlight + 3-layer spatial lyric flow + transliteration
 * - Pluggable top deck switcher slot so this view lives seamlessly inside Now Playing & Lyrics Stage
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
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    deckModeSwitcherContent: (@Composable () -> Unit)? = null,
    showCollapseOnStart: Boolean = false
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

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

    // Lightweight single breathing scalar (0f..1f): modulates spotlight alpha, cover zoom, and bead glow.
    val ambientTransition = rememberInfiniteTransition(label = "focusBreathTransition")
    val rawBreath by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "focusBreath"
    )
    val breathWeight by animateFloatAsState(
        targetValue = if (isPlaying && smoothMotion) 1f else 0f,
        animationSpec = tween(420, easing = LinearEasing),
        label = "focusBreathWeight"
    )
    val currentBreath: () -> Float = remember {
        { 0.35f + 0.65f * rawBreath * breathWeight }
    }

    val heroClipShape = remember { buildCurvedHeroClipShape() }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val scrubFocus by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "focusCurveScrub"
    )

    // Cover gesture states: horizontal artwork swipe to skip & double-tap play/pause feedback
    val swipeDragPx = remember { Animatable(0f) }
    var coverGestureBadgePlaying by remember { mutableStateOf<Boolean?>(null) }
    val latestSkipPrevious by rememberUpdatedState(onSkipPrevious)
    val latestSkipNext by rememberUpdatedState(onSkipNext)
    val latestTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
    val latestSeekToMs by rememberUpdatedState(onSeekToMs)

    val swipeSkipThresholdPx = remember(density) { with(density) { 68.dp.toPx() } }

    LaunchedEffect(track?.id) {
        swipeDragPx.snapTo(0f)
        coverGestureBadgePlaying = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090B0B))
            // Single cached ambient shader set (zero per-frame gradient allocations)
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
                        colors = listOf(accentGlow.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(w * 0.40f, h * 0.70f),
                        radius = w * 0.72f
                    )
                    onDrawBehind {
                        drawRect(baseBrush)
                        drawRect(leftBrush)
                        drawRect(rightBrush)
                        drawRect(lyricSpotlightBrush, alpha = 0.45f + 0.55f * currentBreath())
                    }
                }
            }
    ) {
        val heroHeight = (maxHeight * 0.54f).coerceIn(288.dp, 460.dp)
        val seamBandHeight = 52.dp
        val safeDuration = durationMs.coerceAtLeast(1L)
        val featherMistColor = remember(glowSecondary) { lerp(glowSecondary, Color(0xFF090B0B), 0.74f) }

        // 1. Curved Hero Cover Artwork (double-tap play/pause + horizontal swipe to skip)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clip(heroClipShape)
                .pointerInput(track?.id) {
                    val seamZoneTop = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            if (offset.y >= seamZoneTop) return@detectTapGestures
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            coverGestureBadgePlaying = !isPlaying
                            latestTogglePlayPause()
                            scope.launch {
                                delay(750L)
                                coverGestureBadgePlaying = null
                            }
                        }
                    )
                }
                .pointerInput(track?.id, swipeSkipThresholdPx) {
                    val seamZoneTop = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    var activeCoverDrag = false
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            activeCoverDrag = startOffset.y < seamZoneTop
                        },
                        onDragEnd = {
                            if (activeCoverDrag) {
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
                            activeCoverDrag = false
                        },
                        onDragCancel = {
                            activeCoverDrag = false
                            scope.launch { swipeDragPx.animateTo(0f, spring(stiffness = 420f)) }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!activeCoverDrag) return@detectHorizontalDragGestures
                            change.consume()
                            val clamped = (swipeDragPx.value + dragAmount).coerceIn(-swipeSkipThresholdPx * 1.6f, swipeSkipThresholdPx * 1.6f)
                            scope.launch { swipeDragPx.snapTo(clamped) }
                        }
                    )
                }
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track?.album ?: "Cover artwork",
                targetSizePx = 720,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val zoom = 1.0f + 0.026f * currentBreath()
                        val swipeRatio = (abs(swipeDragPx.value) / swipeSkipThresholdPx).coerceIn(0f, 1f)
                        scaleX = zoom - 0.03f * swipeRatio
                        scaleY = zoom - 0.03f * swipeRatio
                        translationX = swipeDragPx.value * 0.45f
                        alpha = 1f - 0.24f * swipeRatio
                    }
            )

            // Top contrast scrim (for system bar icons & header controls) + lower optical feather into seam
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

            // Brief Play/Pause Feedback Pill on Double-Tap Artwork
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .pointerInput(safeDuration) {
                    val minHitY = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    detectTapGestures { offset ->
                        if (offset.y < minHitY) return@detectTapGestures
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestSeekToMs((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    val minHitY = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (offset.y < minHitY) return@detectHorizontalDragGestures
                            isScrubbing = true
                            scrubFraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDragEnd = {
                            if (isScrubbing) {
                                latestSeekToMs((scrubFraction * safeDuration).toLong())
                                isScrubbing = false
                            }
                        },
                        onDragCancel = { isScrubbing = false },
                        onHorizontalDrag = { change, _ ->
                            if (!isScrubbing) return@detectHorizontalDragGestures
                            change.consume()
                            scrubFraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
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
                            val liveFrac = (positionProvider().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                            val frac = if (isScrubbing) scrubFraction else liveFrac
                            val pulse = currentBreath()

                            // Recessed full Bezier track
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
                                    // Soft album-tinted seam bloom along played arc
                                    drawPath(
                                        path = segComposePath,
                                        color = accentGlow.copy(alpha = (0.28f + 0.20f * scrubFocus) * (0.72f + 0.28f * pulse)),
                                        style = Stroke(
                                            width = (7.2f + 3.2f * scrubFocus).dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                    // Crisp silk core progress arc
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

                            // Living optical playhead bead gliding along curve
                            if (measure.getPosTan(totalLen * frac, tipPos, null)) {
                                val tip = Offset(tipPos[0], tipPos[1])
                                val haloRadius = (7.5f + 5.5f * scrubFocus + 2.2f * pulse).dp.toPx()
                                val coreRadius = (3.4f + 2.2f * scrubFocus).dp.toPx()
                                drawCircle(
                                    color = accentGlow.copy(alpha = 0.28f + 0.22f * scrubFocus),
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

        // 3. Minimal Header Controls (Collapse + Deck Switcher + Romanization Toggle + Stage List + Options)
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

        // Floating Scrubbing Clock Pill (Centered over upper hero)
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

        // 4. Lower Expressive 3-Layer Lyrics Stage (keeps right gutter clear for vertical buttons)
        val lowerTopPad = (heroHeight - 10.dp).coerceAtLeast(216.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(top = lowerTopPad, bottom = 76.dp, start = 24.dp, end = 84.dp),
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

                !hasRealTimestamps -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(lyrics, key = { idx, line -> "focus_plain_${idx}_${line.timeMs}" }) { _, line ->
                            val cleanText = remember(line.text) { stylizeScriptText(line.text, useSerif = false) }
                            val romanized = remember(line.text, line.transliteration, romanizationEnabled) {
                                if (!romanizationEnabled) null
                                else line.transliteration ?: LyricsTransliterator.transliterateLine(line.text)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = cleanText,
                                    style = typo.editorialSubhead.copy(
                                        fontSize = 21.sp,
                                        lineHeight = 29.sp,
                                        fontWeight = FontWeight.Bold
                                    ).forScript(line.text, useSerif = false),
                                    color = Color.White.copy(alpha = 0.90f)
                                )
                                if (!romanized.isNullOrBlank()) {
                                    Text(
                                        text = romanized,
                                        style = typo.body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                        color = Color.White.copy(alpha = 0.62f)
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    val safeIdx = activeIdx.coerceIn(0, lyrics.lastIndex)
                    AnimatedContent(
                        targetState = safeIdx,
                        transitionSpec = {
                            if (smoothMotion) {
                                (fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 7 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutVertically(tween(170)) { -it / 9 })
                            } else {
                                fadeIn(tween(110)) togetherWith fadeOut(tween(90))
                            }
                        },
                        label = "focusLyricLineSwap"
                    ) { lineIdx ->
                        val clampedIdx = lineIdx.coerceIn(0, lyrics.lastIndex)
                        val linePrev = lyrics.getOrNull(clampedIdx - 1)
                        val line = lyrics[clampedIdx]
                        val lineNext = lyrics.getOrNull(clampedIdx + 1)
                        val lineNextStart = remember(lyrics, clampedIdx) {
                            LyricsTimingEngine.resolveNextLineStartMs(lyrics, clampedIdx)
                        }
                        val lineTokens = remember(line, lineNextStart) {
                            buildFocusWordTokens(line, lineNextStart)
                        }
                        val romanized = remember(line.text, line.transliteration, romanizationEnabled) {
                            if (!romanizationEnabled) null
                            else line.transliteration ?: LyricsTransliterator.transliterateLine(line.text)
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Subtle ghosted previous line for vertical spatial flow
                            if (linePrev != null && linePrev.text.isNotBlank()) {
                                val prevDisplay = remember(linePrev.text) {
                                    stylizeScriptText(linePrev.text, useSerif = false)
                                }
                                Text(
                                    text = prevDisplay,
                                    style = typo.editorialSubhead.copy(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Medium
                                    ).forScript(linePrev.text, useSerif = false),
                                    color = Color.White.copy(alpha = 0.24f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = linePrev.timeMs >= 0L) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekToMs(linePrev.timeMs)
                                    }
                                )
                            }

                            // Hero active line with discrete word-by-word elastic highlight
                            FocusWordPopLine(
                                fallbackText = line.text,
                                tokens = lineTokens,
                                positionProvider = effectivePositionProvider,
                                smoothMotion = smoothMotion,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = line.timeMs >= 0L) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekToMs(line.timeMs)
                                    }
                            )

                            // Romanized reading directly under active line for effortless sing-along
                            if (!romanized.isNullOrBlank()) {
                                Text(
                                    text = romanized,
                                    style = typo.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontStyle = FontStyle.Italic
                                    ),
                                    color = accentGlow.copy(alpha = 0.86f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Upcoming line teaser (tap to skip forward)
                            if (lineNext != null && lineNext.text.isNotBlank()) {
                                val nextDisplay = remember(lineNext.text) {
                                    stylizeScriptText(lineNext.text, useSerif = false)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = nextDisplay,
                                    style = typo.editorialSubhead.copy(
                                        fontSize = 21.sp,
                                        lineHeight = 28.sp,
                                        fontWeight = FontWeight.Bold
                                    ).forScript(lineNext.text, useSerif = false),
                                    color = Color.White.copy(alpha = 0.34f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = lineNext.timeMs >= 0L) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekToMs(lineNext.timeMs)
                                    }
                                )
                            }
                        }
                    }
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
private fun FocusTrackFooter(
    track: Track?,
    safeDuration: Long,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier
) {
    val typo = LocalShabekiTypography.current
    // Derived whole-second counter limits recomposition strictly to ~1Hz and isolates it to this footer.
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusWordPopLine(
    fallbackText: String,
    tokens: List<FocusWordToken>,
    positionProvider: () -> Long,
    smoothMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val typo = LocalShabekiTypography.current
    if (tokens.isEmpty()) {
        val display = remember(fallbackText) { stylizeScriptText(fallbackText, useSerif = false) }
        Text(
            text = display,
            style = typo.editorialSubhead.copy(
                fontSize = 27.sp,
                lineHeight = 35.sp,
                fontWeight = FontWeight.ExtraBold
            ).forScript(fallbackText, useSerif = false),
            color = Color.White,
            modifier = modifier
        )
        return
    }

    // Discrete word-index observer: prevents 60Hz graphicsLayer invalidation across every word.
    val activeWordIdx by remember(tokens, positionProvider) {
        derivedStateOf {
            val posMs = positionProvider()
            when {
                posMs < tokens.first().startMs -> -1
                posMs > tokens.last().endMs -> tokens.size
                else -> {
                    var resolved = tokens.indexOfFirst { posMs in it.startMs..it.endMs }
                    if (resolved < 0) {
                        resolved = tokens.indexOfLast { posMs >= it.startMs }
                    }
                    resolved
                }
            }
        }
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tokens.forEachIndexed { idx, token ->
            val wordText = remember(token.text) { stylizeScriptText(token.text, useSerif = false) }
            val isActive = idx == activeWordIdx
            val isPassed = idx < activeWordIdx
            val popProgress by animateFloatAsState(
                targetValue = if (isActive) 1f else 0f,
                animationSpec = if (smoothMotion) {
                    spring(dampingRatio = 0.70f, stiffness = 380f)
                } else {
                    tween(90)
                },
                label = "focusWordPop_$idx"
            )
            val wordAlpha = when {
                isActive -> 1f
                isPassed -> 0.90f
                else -> 0.44f
            }

            Text(
                text = wordText,
                style = typo.editorialSubhead.copy(
                    fontSize = 27.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.ExtraBold
                ).forScript(token.text, useSerif = false),
                color = Color.White.copy(alpha = wordAlpha),
                modifier = Modifier.graphicsLayer {
                    val scale = 1f + (if (smoothMotion) 0.12f else 0.06f) * popProgress
                    scaleX = scale
                    scaleY = scale
                    translationY = -2.dp.toPx() * popProgress
                    transformOrigin = TransformOrigin(0.5f, 0.76f)
                }
            )
        }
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
