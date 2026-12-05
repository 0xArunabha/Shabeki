package com.shabeki.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    progressLabel: String = "Played",
    centerMetaText: String? = null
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
    val haloRadius by animateDpAsState(
        targetValue = if (!isLiveStream && isScrubbing) 14.dp else 9.dp,
        animationSpec = tween(160),
        label = "rulerThumbHalo"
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
            val trackY = size.height - 8.dp.toPx()
            val tickCount = 32
            val activeX = (w * displayedFraction).coerceIn(0f, w)

            // Vernier ticks sitting above the track
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val x = w * frac
                val isMajor = i % 4 == 0
                val proximity = if (scrubFocus > 0.01f && w > 0f) {
                    (1f - (abs(x - activeX) / (w * 0.14f))).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val tickHeight = (if (isMajor) 12.dp.toPx() else 6.dp.toPx()) +
                    (2.dp * proximity * scrubFocus).toPx()
                val isPassed = frac <= displayedFraction
                val baseColor = if (isPassed) {
                    colors.primary.copy(alpha = if (isMajor) 0.65f else 0.35f)
                } else {
                    colors.outlineVariant.copy(alpha = if (isMajor) 0.72f else 0.40f)
                }
                val tickColor = lerp(baseColor, colors.primary, proximity * 0.4f * scrubFocus)
                drawLine(
                    color = tickColor,
                    start = Offset(x, trackY - 3.dp.toPx()),
                    end = Offset(x, trackY - 3.dp.toPx() - tickHeight),
                    strokeWidth = (if (isMajor) 1.25.dp else 1.dp).toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Inactive track
            val trackStroke = (2.5f + 0.8f * scrubFocus).dp.toPx()
            drawLine(
                color = colors.outlineVariant.copy(alpha = 0.42f),
                start = Offset(0f, trackY),
                end = Offset(w, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            // Active played track
            drawLine(
                color = colors.primary,
                start = Offset(0f, trackY),
                end = Offset(activeX, trackY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round
            )

            // Precision dial thumb + animated halo
            val thumbCenter = Offset(activeX.coerceIn(4.dp.toPx(), (w - 4.dp.toPx()).coerceAtLeast(4.dp.toPx())), trackY)
            drawCircle(
                color = colors.primary.copy(alpha = if (isScrubbing) 0.26f else 0.16f),
                radius = haloRadius.toPx(),
                center = thumbCenter
            )
            drawCircle(
                color = colors.surfaceContainerLowest,
                radius = 5.5.dp.toPx(),
                center = thumbCenter
            )
            drawCircle(
                color = colors.primary,
                radius = (3f + 0.6f * scrubFocus).dp.toPx(),
                center = thumbCenter
            )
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
                    val s = 1f + 0.10f * scrubFocus
                    scaleX = s
                    scaleY = s
                }
            )
            val middleText = centerMetaText?.takeIf { it.isNotBlank() }
                ?: if (isLiveStream) "LIVE" else "$progressLabel $groovePercent%"
            Text(
                text = middleText,
                style = typo.monoMicro.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                color = colors.outline,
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
