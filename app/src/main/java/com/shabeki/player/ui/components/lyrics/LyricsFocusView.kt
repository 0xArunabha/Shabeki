package com.shabeki.player.ui.components.lyrics

import android.graphics.PathMeasure
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Defines the asymmetric S-curve separating the hero cover art from the lower lyrics curtain.
 * Both the hero clip shape and the PathMeasure progress arc read these normalized control points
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

private fun buildCurvedProgressAndroidPath(w: Float, h: Float): android.graphics.Path =
    Path().apply {
        moveTo(0f, curvedHeroLeftStartY(h))
        cubicTo(
            curvedHeroCtrl1X(w),
            curvedHeroCtrl1Y(h),
            curvedHeroCtrl2X(w),
            curvedHeroCtrl2Y(h),
            w,
            curvedHeroRightEndY(h)
        )
    }.asAndroidPath()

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
 * Clean-room focused poster lyrics view combining:
 * - Full-bleed top hero cover clipped along an asymmetric Bezier curve
 * - Path-following scrubbable progress arc traced via PathMeasure
 * - Two-zone artwork-sampled ambient backdrop
 * - Per-word spring emphasis typography with optional on-device romanization
 * - One-handed bottom-right circular frosted transport stack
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
    onOpenOptionsMenu: () -> Unit,
    optionsMenuContent: @Composable () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val fallbackSeed = albumSeedColor ?: colors.primary
    val targetLeftTone = lerp(backdropPalette?.bottomLeft ?: fallbackSeed, Color(0xFF1A1410), 0.36f)
    val targetRightTone = lerp(backdropPalette?.bottomRight ?: fallbackSeed, Color(0xFF0D1716), 0.36f)

    val leftTone by animateColorAsState(
        targetValue = targetLeftTone,
        animationSpec = tween(650),
        label = "focusLeftTone"
    )
    val rightTone by animateColorAsState(
        targetValue = targetRightTone,
        animationSpec = tween(650),
        label = "focusRightTone"
    )
    val glowSecondary = remember(leftTone, rightTone) { lerp(leftTone, rightTone, 0.5f) }
    val glowPhaseState = rememberStageBackdropPhase(running = smoothMotion && isPlaying)

    val heroClipShape = remember { buildCurvedHeroClipShape() }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val scrubFocus by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "focusCurveScrub"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E0D))
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind
                val darkBase = lerp(glowSecondary, Color(0xFF080A0A), 0.70f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(darkBase, darkBase.copy(alpha = 0.96f), Color(0xFF090B0B))
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(leftTone.copy(alpha = 0.88f), Color.Transparent),
                        center = Offset(w * 0.14f, h * 0.68f),
                        radius = max(w, h) * 0.72f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(rightTone.copy(alpha = 0.88f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.79f),
                        radius = max(w, h) * 0.68f
                    )
                )
            }
            .then(
                if (smoothMotion) {
                    Modifier.stageGlow(
                        primary = leftTone,
                        secondary = rightTone,
                        isDark = true,
                        phase = { glowPhaseState.value }
                    )
                } else {
                    Modifier
                }
            )
    ) {
        val heroHeight = (maxHeight * 0.54f).coerceIn(290.dp, 460.dp)
        val seamBandHeight = 46.dp
        val safeDuration = durationMs.coerceAtLeast(1L)

        // 1. Top Curved Hero Cover + Top Status Scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clip(heroClipShape)
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track?.album ?: "Cover artwork",
                targetSizePx = 1080,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        // 2. Scrubbable Curved Progress Arc following exact Bezier cover boundary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .pointerInput(safeDuration) {
                    val minHitY = curvedHeroRightEndY(size.height.toFloat()) - with(density) { seamBandHeight.toPx() }
                    detectTapGestures { offset ->
                        if (offset.y < minHitY) return@detectTapGestures
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekToMs((frac * safeDuration).toLong())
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
                                onSeekToMs((scrubFraction * safeDuration).toLong())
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
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val seamAndroidPath = buildCurvedProgressAndroidPath(w, h)
            val measure = PathMeasure(seamAndroidPath, false)
            val totalLen = measure.length
            if (totalLen <= 0f) return@Canvas

            val liveFrac = (positionProvider().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            val frac = if (isScrubbing) scrubFraction else liveFrac

            // Recessed full curve track
            drawPath(
                path = seamAndroidPath.asComposePath(),
                color = Color.White.copy(alpha = 0.22f),
                style = Stroke(
                    width = (2.4f + 0.8f * scrubFocus).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Played curved segment
            val segPath = android.graphics.Path()
            if (frac > 0.002f && measure.getSegment(0f, totalLen * frac, segPath, true)) {
                drawPath(
                    path = segPath.asComposePath(),
                    color = Color.White.copy(alpha = 0.78f + 0.20f * scrubFocus),
                    style = Stroke(
                        width = (3.0f + 1.4f * scrubFocus).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Luminous thumb bead along the curve during drag
            if (scrubFocus > 0.04f) {
                val pos = FloatArray(2)
                if (measure.getPosTan(totalLen * frac, pos, null)) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.28f * scrubFocus),
                        radius = (11.dp * scrubFocus).toPx(),
                        center = Offset(pos[0], pos[1])
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = scrubFocus),
                        radius = (5.dp * scrubFocus).toPx(),
                        center = Offset(pos[0], pos[1])
                    )
                }
            }
        }

        // 3. Minimal Top-Right Controls (Switch to List Stage / Options / Collapse)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusFrostedIconCircle(
                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = "Full scrolling stage",
                size = 34.dp,
                iconSize = 18.dp,
                alpha = 0.22f,
                onClick = onSwitchToStageList
            )
            Box {
                FocusFrostedIconCircle(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "Lyrics options",
                    size = 34.dp,
                    iconSize = 18.dp,
                    alpha = 0.22f,
                    onClick = onOpenOptionsMenu
                )
                optionsMenuContent()
            }
            FocusFrostedIconCircle(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Close lyrics",
                size = 34.dp,
                iconSize = 20.dp,
                alpha = 0.26f,
                onClick = onClose
            )
        }

        // Scrubbing timestamp readout over curve
        if (isScrubbing) {
            val scrubMs = (scrubFraction * safeDuration).toLong()
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${formatFocusClock(scrubMs)} / ${formatFocusClock(safeDuration)}",
                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    color = Color.White
                )
            }
        }

        // 4. Lower Expressive Lyrics Stage (keeps right gutter clear for vertical buttons)
        val lowerTopPad = (heroHeight - 8.dp).coerceAtLeast(220.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(top = lowerTopPad, bottom = 78.dp, start = 24.dp, end = 86.dp),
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
                                    color = Color.White.copy(alpha = 0.88f)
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
                                (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 6 }) togetherWith
                                    (fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 8 })
                            } else {
                                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                            }
                        },
                        label = "focusLyricLineSwap"
                    ) { lineIdx ->
                        val clampedIdx = lineIdx.coerceIn(0, lyrics.lastIndex)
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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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

                            if (lineNext != null && lineNext.text.isNotBlank()) {
                                val nextDisplay = remember(lineNext.text) {
                                    stylizeScriptText(lineNext.text, useSerif = false)
                                }
                                Text(
                                    text = nextDisplay,
                                    style = typo.editorialSubhead.copy(
                                        fontSize = 23.sp,
                                        lineHeight = 30.sp,
                                        fontWeight = FontWeight.Bold
                                    ).forScript(lineNext.text, useSerif = false),
                                    color = Color.White.copy(alpha = 0.36f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = lineNext.timeMs >= 0L) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekToMs(lineNext.timeMs)
                                    }
                                )
                            }

                            if (!romanized.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = romanized,
                                    style = typo.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Bottom-Left Minimal Track Metadata
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 92.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val artistStr = track?.artist.orEmpty().ifBlank { "Shabeki" }
            val titleStr = track?.title.orEmpty().ifBlank { "Nothing playing" }
            Text(
                text = stylizeScriptText(artistStr, useSerif = false),
                style = typo.body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    .forScript(artistStr, useSerif = false),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stylizeScriptText(titleStr, useSerif = false),
                style = typo.editorialSubhead.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    .forScript(titleStr, useSerif = false),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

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
                alpha = 0.24f,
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
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold
            ).forScript(fallbackText, useSerif = false),
            color = Color.White,
            modifier = modifier
        )
        return
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tokens.forEach { token ->
            val wordText = remember(token.text) { stylizeScriptText(token.text, useSerif = false) }
            Text(
                text = wordText,
                style = typo.editorialSubhead.copy(
                    fontSize = 27.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                ).forScript(token.text, useSerif = false),
                color = Color.White,
                modifier = Modifier.graphicsLayer {
                    val posMs = positionProvider()
                    val span = (token.endMs - token.startMs).coerceAtLeast(1L).toFloat()
                    when {
                        posMs in token.startMs..token.endMs -> {
                            val progress = ((posMs - token.startMs).toFloat() / span).coerceIn(0f, 1f)
                            val curve = if (smoothMotion) sin(progress * PI).toFloat() else 0.7f
                            val scale = 1f + 0.16f * curve
                            scaleX = scale
                            scaleY = scale
                            translationY = -2.dp.toPx() * curve
                            alpha = 1f
                        }
                        posMs > token.endMs -> {
                            alpha = 0.94f
                        }
                        else -> {
                            alpha = 0.64f
                            scaleX = 0.98f
                            scaleY = 0.98f
                        }
                    }
                    transformOrigin = TransformOrigin(0.5f, 0.78f)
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
    size: androidx.compose.ui.unit.Dp = 46.dp,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp,
    alpha: Float = 0.16f,
    tint: Color = Color.White
) {
    Box(
        modifier = modifier
            .size(size)
            .shabekiTactilePress(pressedScale = 0.90f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = alpha))
            .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape)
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
