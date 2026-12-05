package com.shabeki.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Acoustic harmonic waveform scrubber & capsule playhead:
 * - Organic studio waveform contour centered cleanly over a subtle track spine
 * - Subtle living shimmer near the playhead while playing
 * - Proximity lens magnification + floating timecode bubble while scrubbing
 * - Optimistic seek-hold prevents 1-frame snapback between seek dispatch & player sync
 */
@Composable
fun RulerSeekbar(
    positionMs: Long,
    durationMs: Long,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
    isLiveStream: Boolean = false,
    progressLabel: String = "Played",
    centerMetaText: String? = null,
    isPlaying: Boolean = false,
    waveformSeed: Int = 0
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val livePositionMs = positionMsFlow?.collectAsStateWithLifecycle()?.value ?: positionMs

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = if (isLiveStream) 1f else (livePositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(liveFraction) }
    var pendingSeekFraction by remember { mutableStateOf<Float?>(null) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }
    var pillWidthPx by remember { mutableIntStateOf(0) }

    // Clear optimistic seek hold once player catches up or after short timeout
    LaunchedEffect(pendingSeekFraction, liveFraction) {
        val target = pendingSeekFraction ?: return@LaunchedEffect
        if (abs(liveFraction - target) < 0.025f) {
            pendingSeekFraction = null
        } else {
            delay(450L)
            pendingSeekFraction = null
        }
    }

    val scrubFocus by animateFloatAsState(
        targetValue = if (!isLiveStream && isScrubbing) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 440f
        ),
        label = "waveformScrubFocus"
    )

    val playBreathPhase = if (isPlaying && !isLiveStream) {
        val inf = rememberInfiniteTransition(label = "waveformBreath")
        val phase by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveformBreathPhase"
        )
        phase
    } else {
        0f
    }

    val effectiveFraction = when {
        isLiveStream -> 1f
        isScrubbing -> scrubFraction
        pendingSeekFraction != null -> pendingSeekFraction!!
        else -> liveFraction
    }
    val displayedPositionMs = when {
        isLiveStream -> livePositionMs
        isScrubbing -> (scrubFraction * safeDuration).toLong()
        pendingSeekFraction != null -> (pendingSeekFraction!! * safeDuration).toLong()
        else -> livePositionMs
    }
    val remainingMs = (safeDuration - displayedPositionMs).coerceAtLeast(0L)
    val groovePercent = (effectiveFraction * 100f).roundToInt().coerceIn(0, 100)

    // Precompute 46 smoothed musical contour amplitudes seeded per track
    val barCount = 46
    val waveformAmps = remember(waveformSeed, safeDuration) {
        val seed = waveformSeed xor (safeDuration / 1000L).toInt()
        val p1 = (abs(seed) % 100) * 0.0628f
        val p2 = (abs(seed * 31 + 7) % 100) * 0.0628f
        val p3 = (abs(seed * 73 + 13) % 100) * 0.0628f
        FloatArray(barCount) { idx ->
            val t = idx.toFloat() / (barCount - 1).coerceAtLeast(1)
            val edgeEnvelope = (0.38f + 0.62f * sin(t * PI).toFloat()).coerceIn(0.35f, 1f)
            val h1 = 0.5f + 0.5f * sin(t * 9.5f + p1)
            val h2 = 0.5f + 0.5f * sin(t * 21.0f + p2)
            val h3 = 0.5f + 0.5f * sin(t * 39.0f + p3)
            val combined = 0.45f * h1 + 0.35f * h2 + 0.20f * h3
            (0.24f + 0.76f * combined * edgeEnvelope).coerceIn(0.20f, 1f)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val activeX = (containerWidthPx * effectiveFraction).coerceIn(0f, containerWidthPx)

            // Floating live seek timestamp bubble when dragging
            if (scrubFocus > 0.02f && !isLiveStream) {
                val pillHalf = pillWidthPx / 2f
                val maxCenter = (containerWidthPx - pillHalf).coerceAtLeast(pillHalf)
                val pillCenter = activeX.coerceIn(pillHalf, maxCenter)
                val xInt = (pillCenter - pillHalf).roundToInt().coerceAtLeast(0)
                val yLiftPx = with(density) { (-28.dp - 4.dp * scrubFocus).roundToPx() }
                Box(
                    modifier = Modifier
                        .zIndex(2f)
                        .onSizeChanged { pillWidthPx = it.width }
                        .offset { IntOffset(xInt, yLiftPx) }
                        .graphicsLayer {
                            alpha = scrubFocus
                            val s = 0.84f + 0.16f * scrubFocus
                            scaleX = s
                            scaleY = s
                        }
                        .shadow(4.dp, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.inverseSurface)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = formatTimecode(displayedPositionMs),
                        style = typo.monoBold.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = colors.surfaceContainerLowest,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(safeDuration, isLiveStream) {
                        if (isLiveStream) return@pointerInput
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            pendingSeekFraction = frac
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSeekToMs((frac * safeDuration).toLong())
                        }
                    }
                    .pointerInput(safeDuration, isLiveStream) {
                        if (isLiveStream) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isScrubbing = true
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                scrubFraction = frac
                                lastHapticBucket = (frac * 10f).toInt()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                val targetFrac = scrubFraction
                                pendingSeekFraction = targetFrac
                                onSeekToMs((targetFrac * safeDuration).toLong())
                                isScrubbing = false
                                lastHapticBucket = -1
                            },
                            onDragCancel = {
                                isScrubbing = false
                                lastHapticBucket = -1
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                scrubFraction = frac
                                val bucket = (frac * 10f).toInt()
                                if (bucket != lastHapticBucket) {
                                    lastHapticBucket = bucket
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val midY = size.height * 0.56f
                val headX = (w * effectiveFraction).coerceIn(0f, w)
                val barSlot = w / barCount.toFloat()
                val barStrokePx = (barSlot * 0.44f).coerceIn(2.dp.toPx(), 3.2.dp.toPx())
                val minHalfH = 2.5.dp.toPx()
                val maxHalfH = (10.5f + 2.5f * scrubFocus).dp.toPx()

                // Subtle continuous baseline spine so quiet passages stay grounded
                drawLine(
                    color = colors.outlineVariant.copy(alpha = 0.25f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = colors.primary.copy(alpha = 0.42f),
                    start = Offset(0f, midY),
                    end = Offset(headX, midY),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Symmetric harmonic waveform pills
                for (i in 0 until barCount) {
                    val frac = (i + 0.5f) / barCount.toFloat()
                    val bx = w * frac
                    val distPx = abs(bx - headX)
                    val normDist = if (w > 0f) distPx / w else 1f

                    // Proximity Gaussian lens swell when scrubbing
                    val lensBoost = if (scrubFocus > 0.01f) {
                        val sigma = 0.085f
                        scrubFocus * 0.48f * exp(-((normDist * normDist) / (2f * sigma * sigma)))
                    } else 0f

                    // Gentle living harmonic ripple near playhead during playback
                    val liveRipple = if (isPlaying && !isLiveStream && normDist < 0.18f) {
                        val atten = (1f - normDist / 0.18f)
                        0.12f * atten * (0.5f + 0.5f * sin(playBreathPhase - i * 0.55f))
                    } else 0f

                    val amp = (waveformAmps[i] + lensBoost + liveRipple).coerceIn(0.18f, 1.35f)
                    val halfH = minHalfH + (maxHalfH - minHalfH) * amp

                    val passed = frac <= effectiveFraction
                    val edgeMix = if (w > 0f) {
                        (1f - (distPx / (barSlot * 0.9f))).coerceIn(0f, 1f)
                    } else 0f

                    val barColor = when {
                        isLiveStream -> lerp(
                            colors.primary.copy(alpha = 0.65f),
                            colors.primary,
                            0.5f + 0.5f * sin(playBreathPhase - i * 0.45f)
                        )
                        passed -> colors.primary.copy(alpha = 0.92f)
                        edgeMix > 0f -> lerp(
                            colors.outlineVariant.copy(alpha = 0.45f),
                            colors.primary.copy(alpha = 0.85f),
                            edgeMix * 0.65f
                        )
                        else -> colors.outlineVariant.copy(alpha = 0.45f)
                    }

                    drawLine(
                        color = barColor,
                        start = Offset(bx, midY - halfH),
                        end = Offset(bx, midY + halfH),
                        strokeWidth = barStrokePx,
                        cap = StrokeCap.Round
                    )
                }

                // Sculpted vertical capsule playhead needle + clean surface outline
                if (!isLiveStream) {
                    val needleW = (3.5f + 0.8f * scrubFocus).dp.toPx()
                    val needleH = (20f + 7f * scrubFocus).dp.toPx()
                    val safeHeadX = headX.coerceIn(needleW, (w - needleW).coerceAtLeast(needleW))

                    drawRoundRect(
                        color = colors.surfaceContainerLowest,
                        topLeft = Offset(safeHeadX - needleW * 0.72f, midY - needleH * 0.5f - 1.5.dp.toPx()),
                        size = Size(needleW * 1.44f, needleH + 3.dp.toPx()),
                        cornerRadius = CornerRadius(needleW, needleW)
                    )
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(safeHeadX - needleW * 0.5f, midY - needleH * 0.5f),
                        size = Size(needleW, needleH),
                        cornerRadius = CornerRadius(needleW, needleW)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTimecode(displayedPositionMs),
                style = typo.monoBold.copy(fontSize = 11.sp),
                color = colors.primary,
                modifier = Modifier.graphicsLayer {
                    val s = 1f + 0.08f * scrubFocus
                    scaleX = s
                    scaleY = s
                }
            )
            val middleText = centerMetaText?.takeIf { it.isNotBlank() }
                ?: if (isLiveStream) "LIVE" else "$progressLabel $groovePercent%"
            Text(
                text = middleText,
                style = typo.monoMicro.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(
                text = if (isLiveStream) "--:--" else "-${formatTimecode(remainingMs)}",
                style = typo.monoLabel.copy(fontSize = 11.sp),
                color = colors.onSurfaceVariant
            )
        }
    }
}

fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
