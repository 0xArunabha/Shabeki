package com.shabeki.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Calibrated millimeter-ruler audio seekbar matching the Stitch Platter Deck craft:
 * - Precision alternating tick marks above/around the recessed groove
 * - Terracotta active groove fill
 * - Floating stylus needle marker dot
 * - Space Mono elapsed, groove percentage, and remaining timecodes
 */
@Composable
fun RulerSeekbar(
    positionMs: Long,
    durationMs: Long,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
    isLiveStream: Boolean = false,
    progressLabel: String = "Played"
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val livePositionMs = positionMsFlow?.collectAsStateWithLifecycle()?.value ?: positionMs

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = if (isLiveStream) 1f else (livePositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(liveFraction) }
    val scrubFocus by animateFloatAsState(
        targetValue = if (!isLiveStream && isScrubbing) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 480f
        ),
        label = "rulerScrubFocus"
    )

    val displayedFraction = if (!isLiveStream && isScrubbing) scrubFraction else liveFraction
    val displayedPositionMs = if (!isLiveStream && isScrubbing) (scrubFraction * safeDuration).toLong() else livePositionMs
    val remainingMs = (safeDuration - displayedPositionMs).coerceAtLeast(0L)
    val groovePercent = (displayedFraction * 100f).roundToInt().coerceIn(0, 100)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(safeDuration, isLiveStream) {
                    if (isLiveStream) return@pointerInput
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekToMs((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration, isLiveStream) {
                    if (isLiveStream) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isScrubbing = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scrubFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeekToMs((scrubFraction * safeDuration).toLong())
                            isScrubbing = false
                        },
                        onDragCancel = { isScrubbing = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            scrubFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    )
                }
        ) {
            val w = size.width
            val centerY = size.height * 0.56f
            val tickCount = 32
            val fillWidth = (w * displayedFraction).coerceIn(0f, w)
            val markerRadius = (7f + 3f * scrubFocus).dp.toPx()
            val markerX = fillWidth.coerceIn(markerRadius, (w - markerRadius).coerceAtLeast(markerRadius))

            // Calibrated millimeter tick marks (nearby ticks illuminate & lift while scrubbing)
            for (i in 0..tickCount) {
                val x = (i / tickCount.toFloat()) * w
                val proximity = if (scrubFocus > 0.01f && w > 0f) {
                    (1f - (abs(x - markerX) / (w * 0.14f))).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val baseTickHeight = when {
                    i % 8 == 0 -> 13.dp.toPx()
                    i % 4 == 0 -> 9.dp.toPx()
                    else -> 5.dp.toPx()
                }
                val tickHeight = baseTickHeight + (2.5f * proximity * scrubFocus).dp.toPx()
                val baseColor = if (i % 4 == 0) {
                    colors.outline.copy(alpha = 0.72f)
                } else {
                    colors.outlineVariant.copy(alpha = 0.58f)
                }
                val tickColor = lerp(baseColor, colors.primary, proximity * 0.85f * scrubFocus)
                drawLine(
                    color = tickColor,
                    start = Offset(x, centerY - tickHeight),
                    end = Offset(x, centerY - 2.dp.toPx()),
                    strokeWidth = (1f + 0.5f * proximity * scrubFocus).dp.toPx()
                )
            }

            // Recessed groove track (expands subtly under fingertip during scrub)
            val trackHeight = (4f + 2f * scrubFocus).dp.toPx()
            val trackTop = centerY - trackHeight / 2f
            drawRoundRect(
                color = colors.surfaceContainerHighest,
                topLeft = Offset(0f, trackTop),
                size = Size(w, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )

            // Active terracotta groove fill
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(0f, trackTop),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )
            }

            // Tactile scrub halo around needle head
            if (scrubFocus > 0.01f) {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.16f * scrubFocus),
                    radius = (8f + 9f * scrubFocus).dp.toPx(),
                    center = Offset(markerX, centerY)
                )
            }

            // Floating stylus needle head marker
            drawCircle(
                color = Color.Black.copy(alpha = 0.16f + 0.06f * scrubFocus),
                radius = markerRadius + 0.5.dp.toPx(),
                center = Offset(markerX, centerY + (1f + 1.4f * scrubFocus).dp.toPx())
            )
            drawCircle(
                color = colors.surfaceBright,
                radius = markerRadius,
                center = Offset(markerX, centerY)
            )
            drawCircle(
                color = colors.primary.copy(alpha = 0.35f + 0.35f * scrubFocus),
                radius = markerRadius,
                center = Offset(markerX, centerY),
                style = Stroke(width = (1f + 0.4f * scrubFocus).dp.toPx())
            )
            drawCircle(
                color = colors.primary,
                radius = (2.8f + 1.0f * scrubFocus).dp.toPx(),
                center = Offset(markerX, centerY)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTimecode(displayedPositionMs),
                style = typo.monoBold,
                color = colors.primary,
                modifier = Modifier.graphicsLayer {
                    val s = 1f + 0.12f * scrubFocus
                    scaleX = s
                    scaleY = s
                }
            )
            Text(
                text = if (isLiveStream) "Live" else "$progressLabel $groovePercent%",
                style = typo.monoMicro,
                color = colors.outline
            )
            Text(
                text = if (isLiveStream) "--:--" else "-${formatTimecode(remainingMs)}",
                style = typo.monoLabel,
                color = colors.secondary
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
