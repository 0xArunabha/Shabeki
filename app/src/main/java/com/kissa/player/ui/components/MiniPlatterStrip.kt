package com.kissa.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
    val safeDur = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLow)
            .clickable(onClick = onOpenPlatter)
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.55f))

        // Scoped progress bar so playback ticks never recompose surrounding UI
        MiniProgressHairline(
            positionMsFlow = positionMsFlow,
            durationMs = safeDur,
            isLiveStream = track.isLiveStream
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpinningMiniDisc(
                track = track,
                isPlaying = isPlaying,
                resolveCoverResId = resolveCoverResId
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.forScript(track.title),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stylizeScriptText(track.artist),
                        style = typo.body.copy(fontSize = 12.sp).forScript(track.artist),
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    MiniTimecodeText(
                        positionMsFlow = positionMsFlow,
                        durationMs = safeDur,
                        isLiveStream = track.isLiveStream
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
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
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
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
    val fraction = if (isLiveStream) 1f else (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(colors.surfaceContainerHighest)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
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
private fun SpinningMiniDisc(
    track: Track,
    isPlaying: Boolean,
    resolveCoverResId: (String?) -> Int
) {
    val colors = LocalKissaColors.current
    var spinAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        var last = 0L
        while (isPlaying) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1_000_000_000f
                    spinAngle = (spinAngle + 85f * dt) % 360f
                }
                last = now
            }
        }
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer { rotationZ = if (isPlaying) spinAngle else 0f }
            .clip(CircleShape)
            .background(colors.vinylBody)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        TrackCoverImage(
            track = track,
            resolveCoverResId = resolveCoverResId,
            contentDescription = track.album,
            targetSizePx = 140
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.vinylBody, CircleShape)
        )
    }
}
