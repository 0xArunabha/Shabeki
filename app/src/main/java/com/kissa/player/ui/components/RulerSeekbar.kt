package com.kissa.player.ui.components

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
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
    isLiveStream: Boolean = false,
    progressLabel: String = "GROOVE",
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = if (isLiveStream) 1f else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(liveFraction) }

    val displayedFraction = if (!isLiveStream && isScrubbing) scrubFraction else liveFraction
    val displayedPositionMs = if (!isLiveStream && isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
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
                        onSeekToMs((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration, isLiveStream) {
                    if (isLiveStream) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isScrubbing = true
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

            // Calibrated millimeter tick marks
            for (i in 0..tickCount) {
                val x = (i / tickCount.toFloat()) * w
                val tickHeight = when {
                    i % 8 == 0 -> 13.dp.toPx()
                    i % 4 == 0 -> 9.dp.toPx()
                    else -> 5.dp.toPx()
                }
                val tickColor = if (i % 4 == 0) {
                    colors.outline.copy(alpha = 0.72f)
                } else {
                    colors.outlineVariant.copy(alpha = 0.58f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(x, centerY - tickHeight),
                    end = Offset(x, centerY - 2.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Recessed groove track
            val trackHeight = 4.dp.toPx()
            val trackTop = centerY - trackHeight / 2f
            drawRoundRect(
                color = colors.surfaceContainerHighest,
                topLeft = Offset(0f, trackTop),
                size = Size(w, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )

            // Active terracotta groove fill
            val fillWidth = (w * displayedFraction).coerceIn(0f, w)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(0f, trackTop),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )
            }

            // Floating stylus needle head marker
            val markerX = fillWidth.coerceIn(7.dp.toPx(), w - 7.dp.toPx())
            drawCircle(
                color = Color.Black.copy(alpha = 0.16f),
                radius = 7.5.dp.toPx(),
                center = Offset(markerX, centerY + 1.dp.toPx())
            )
            drawCircle(
                color = colors.surfaceBright,
                radius = 7.dp.toPx(),
                center = Offset(markerX, centerY)
            )
            drawCircle(
                color = colors.primary.copy(alpha = 0.35f),
                radius = 7.dp.toPx(),
                center = Offset(markerX, centerY),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = colors.primary,
                radius = 2.8.dp.toPx(),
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
                color = colors.primary
            )
            Text(
                text = if (isLiveStream) "CONTINUOUS STREAM" else "$progressLabel $groovePercent%",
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
