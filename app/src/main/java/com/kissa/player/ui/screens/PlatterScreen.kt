package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.RulerSeekbar
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.TurntableDeck
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
fun PlatterScreen(
    playback: PlaybackSnapshot,
    deckMode: PlatterDeckMode,
    lyrics: List<LyricLine>,
    lyricOffsetMs: Long,
    speedMultiplier: Float,
    isDarkSurface: Boolean,
    statusBanner: String?,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onToggleDeckMode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onOpenCrates: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenLinerNotes: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    onClosePlatter: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleOffline: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val track = playback.currentTrack
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)
    val progress = (playback.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Single calibrated studio sub-header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(0.9f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onClosePlatter != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainerHigh)
                            .clickable(onClick = onClosePlatter),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse platter",
                            tint = colors.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (playback.isPlaying) colors.primary else colors.outline)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = track?.catalogNumber ?: "SHABEKI · NO. 04",
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Tap center layout badge to swap between Turntable & Monolith Sleeve view
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerHigh)
                    .clickable(onClick = onToggleDeckMode)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (deckMode == PlatterDeckMode.TURNTABLE) {
                        Icons.Outlined.Album
                    } else {
                        Icons.Outlined.PhotoLibrary
                    },
                    contentDescription = "Switch platter layout",
                    tint = colors.primary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = deckMode.label,
                    style = typo.monoMicro,
                    color = colors.secondary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Row(
                modifier = Modifier.weight(1.1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
                val compactCodec = (track?.codecLabel ?: "WAV 16/22").replace(" KHZ", "k", ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerLowest.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = compactCodec,
                        style = typo.monoMicro,
                        color = colors.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .clickable(onClick = onToggleSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDarkSurface) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                        contentDescription = "Toggle Stoneware / Kiln Surface",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Optional status / error toast strip
        AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.primaryContainer)
                    .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusBanner.orEmpty(),
                    style = typo.monoMicro,
                    color = colors.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable(onClick = onDismissBanner)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Swappable Centerpiece: Tactile Turntable OR Monolith Gatefold Sleeve
        AnimatedContent(
            targetState = deckMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "deckMode"
        ) { mode ->
            when (mode) {
                PlatterDeckMode.TURNTABLE -> TurntableDeck(
                    track = track,
                    isPlaying = playback.isPlaying,
                    progressFraction = progress,
                    speedMultiplier = speedMultiplier,
                    resolveCoverResId = resolveCoverResId,
                    onTogglePlayPause = onTogglePlayPause,
                    onScrubDeltaFraction = { deltaFrac ->
                        val targetMs = (playback.positionMs + (deltaFrac * safeDuration).toLong())
                            .coerceIn(0L, safeDuration)
                        onSeekToMs(targetMs)
                    }
                )

                PlatterDeckMode.SLEEVE -> MonolithSleeveDeck(
                    track = track,
                    lyrics = lyrics,
                    positionMs = playback.positionMs + lyricOffsetMs,
                    resolveCoverResId = resolveCoverResId,
                    onOpenLinerNotes = onOpenLinerNotes
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Editorial Metadata Section + Quick Actions (Favorite · Add Playlist · Offline Cache)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = when {
                            track?.sourceType == SourceType.YTM && isCachedOffline -> "OFFLINE CACHE"
                            track?.isLiveStream == true -> "LIVE"
                            else -> track?.sourceType?.badge ?: "SHABEKI MASTER"
                        },
                        style = typo.monoBold,
                        color = colors.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                val metaDetail = when {
                    track == null -> "1976 · TRIO"
                    track.isLiveStream -> track.yearLabel.ifBlank { track.catalogNumber.ifBlank { track.album } }
                    track.sourceType == SourceType.ARCHIVE_ORG -> track.catalogNumber.ifBlank { "ARCHIVE.ORG" }
                    track.sourceType == SourceType.YTM -> track.catalogNumber.ifBlank { "YT MUSIC STREAM" }
                    track.yearLabel.isNotBlank() && !track.yearLabel.equals(track.sourceType.badge, ignoreCase = true) -> track.yearLabel
                    else -> track.catalogNumber
                }
                if (metaDetail.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = metaDetail,
                        style = typo.monoMicro,
                        color = colors.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                AnimatedVisibility(
                    visible = playback.isBuffering && (
                        (track?.sourceType == SourceType.YTM && !isCachedOffline) ||
                            track?.sourceType == SourceType.ARCHIVE_ORG ||
                            track?.sourceType == SourceType.RADIO
                        )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "· BUFFERING",
                            style = typo.monoMicro,
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (track != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (track.sourceType == SourceType.YTM && onToggleOffline != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCachedOffline || isDownloadingOffline) colors.primaryContainer else colors.surfaceContainer)
                                .clickable(
                                    onClickLabel = if (isDownloadingOffline) "Stop download" else "Toggle offline cache",
                                    onClick = onToggleOffline
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDownloadingOffline) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = colors.primary, strokeWidth = 1.6.dp, modifier = Modifier.size(17.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(colors.primary)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                    contentDescription = if (isCachedOffline) "Cached offline" else "Download offline",
                                    tint = if (isCachedOffline) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isFavorite) colors.primaryContainer else colors.surfaceContainer)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Unfavorite" else "Favorite",
                            tint = if (isFavorite) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(onClick = onAddToPlaylist),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = track?.title ?: "No Track Loaded",
            style = typo.trackHeadline,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = if (track != null) {
                listOf(track.artist, track.album).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            } else "Shabeki Quartet · Scenery",
            style = typo.body,
            color = colors.secondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Calibrated Millimeter-Ruler Seekbar
        RulerSeekbar(
            positionMs = playback.positionMs,
            durationMs = safeDuration,
            isLiveStream = track?.isLiveStream == true,
            onSeekToMs = onSeekToMs
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Tactile Ceramic Transport Cluster (5 balanced controls — never squished on narrow phones)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (playback.shuffleEnabled) colors.primaryContainer else colors.surfaceContainer)
                    .border(
                        1.dp,
                        if (playback.shuffleEnabled) colors.primary.copy(alpha = 0.55f) else colors.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleShuffle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (playback.shuffleEnabled) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(onClick = onSkipPrevious),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .border(1.5.dp, colors.outlineVariant.copy(alpha = 0.7f), CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = colors.primary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(onClick = onSkipNext),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }

            val isRepeatActive = playback.repeatMode != 0 || playback.repeatOne
            val isRepeatOne = playback.repeatMode == 1 || (playback.repeatMode == 0 && playback.repeatOne)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isRepeatActive) colors.primaryContainer else colors.surfaceContainer)
                    .border(
                        1.dp,
                        if (isRepeatActive) colors.primary.copy(alpha = 0.55f) else colors.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleRepeatOne),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRepeatOne) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                    contentDescription = when {
                        isRepeatOne -> "Repeat one"
                        isRepeatActive -> "Repeat all"
                        else -> "Repeat off"
                    },
                    tint = if (isRepeatActive) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Studio Utility Bar: Crate · Liner Notes & Lyrics · Pitch / EQ (wide pills, never cramped)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroHardwarePill(
                label = "CRATE",
                icon = Icons.Outlined.Inventory2,
                active = false,
                onClick = onOpenCrates
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenLinerNotes)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LYRICS & NOTES",
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "Open liner notes",
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            MicroHardwarePill(
                label = "EQ",
                icon = Icons.Outlined.GraphicEq,
                active = kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f,
                onClick = onOpenAcoustics
            )
        }
    }
}

@Composable
private fun MonolithSleeveDeck(
    track: Track?,
    lyrics: List<LyricLine>,
    positionMs: Long,
    resolveCoverResId: (String?) -> Int,
    onOpenLinerNotes: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val activeLine = remember(lyrics, positionMs) {
        if (lyrics.isEmpty()) null
        else lyrics.lastOrNull { it.timeMs <= positionMs } ?: lyrics.first()
    }

    Column(
        modifier = Modifier
            .widthIn(max = 352.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            // Subtle vinyl peeking out right side of gatefold sleeve
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .size(196.dp)
            ) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f
                drawCircle(color = colors.vinylBody, radius = r, center = c)
                for (g in 1..6) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = r * (0.45f + g * 0.08f),
                        center = c,
                        style = Stroke(width = 1f)
                    )
                }
            }

            // Heavyweight Cardstock Sleeve with Japanese Obi Strip
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .shadow(6.dp, RoundedCornerShape(4.dp))
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            ) {
                TrackCoverImage(
                    track = track,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = track?.album ?: "Album Sleeve"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f))
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(24.dp)
                        .background(colors.primary)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "L\nT\nD",
                        style = typo.monoBold.copy(fontSize = 10.sp, lineHeight = 12.sp),
                        color = colors.onPrimary
                    )
                    Text(
                        text = track?.sideCode ?: "A1",
                        style = typo.monoMicro,
                        color = colors.onPrimary
                    )
                }
            }
        }

        // Inline Synced Lyric Strip at bottom of Monolith Sleeve
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenLinerNotes)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = "SLEEVE LYRICS",
                style = typo.monoMicro,
                color = colors.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = activeLine?.text ?: (track?.linerNote?.ifBlank { "Pure instrumental pressing" } ?: "Tap to open liner notes"),
                style = typo.editorialSubhead.copy(fontSize = 14.sp, fontStyle = FontStyle.Italic),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MicroHardwarePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) colors.primaryContainer else colors.surfaceContainer)
            .border(
                1.dp,
                if (active) colors.primary.copy(alpha = 0.55f) else colors.outlineVariant.copy(alpha = 0.55f),
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) colors.primary else colors.secondary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = typo.monoBold,
            color = if (active) colors.primary else colors.secondary,
            maxLines = 1
        )
    }
}

private val previewTrack = Track(
    id = "preview_1",
    title = "Sample Track",
    artist = "Shabeki Player",
    album = "Preview Album",
    catalogNumber = "CAT. S-001",
    sideCode = "A1",
    durationMs = 348_000L,
    sourceType = SourceType.LOCAL,
    mediaUri = "",
    codecLabel = "FLAC 24/96",
    yearLabel = "2026"
)

@Preview(showBackground = true, widthDp = 390, heightDp = 820, name = "Platter — Stoneware Daylight")
@Composable
private fun PlatterDaylightPreview() {
    KissaTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalKissaColors.current.surface)) {
            PlatterScreen(
                playback = PlaybackSnapshot(
                    currentTrack = previewTrack,
                    isPlaying = true,
                    positionMs = 134_000L,
                    durationMs = 348_000L
                ),
                deckMode = PlatterDeckMode.TURNTABLE,
                lyrics = emptyList(),
                lyricOffsetMs = 0L,
                speedMultiplier = 1.0f,
                isDarkSurface = false,
                statusBanner = null,
                resolveCoverResId = { 0 },
                onToggleSurface = {},
                onToggleDeckMode = {},
                onTogglePlayPause = {},
                onSeekToMs = {},
                onSkipPrevious = {},
                onSkipNext = {},
                onToggleShuffle = {},
                onToggleRepeatOne = {},
                onOpenCrates = {},
                onOpenAcoustics = {},
                onOpenLinerNotes = {},
                onDismissBanner = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 820, name = "Platter — Monolith Sleeve")
@Composable
private fun PlatterSleevePreview() {
    KissaTheme(surfaceMode = SurfaceMode.KILN_CHARCOAL) {
        Box(modifier = Modifier.background(LocalKissaColors.current.surface)) {
            PlatterScreen(
                playback = PlaybackSnapshot(
                    currentTrack = previewTrack,
                    isPlaying = false,
                    positionMs = 134_000L,
                    durationMs = 348_000L
                ),
                deckMode = PlatterDeckMode.SLEEVE,
                lyrics = listOf(LyricLine(0L, "Sample lyric line for preview")),
                lyricOffsetMs = 0L,
                speedMultiplier = 1.0f,
                isDarkSurface = true,
                statusBanner = null,
                resolveCoverResId = { 0 },
                onToggleSurface = {},
                onToggleDeckMode = {},
                onTogglePlayPause = {},
                onSeekToMs = {},
                onSkipPrevious = {},
                onSkipNext = {},
                onToggleShuffle = {},
                onToggleRepeatOne = {},
                onOpenCrates = {},
                onOpenAcoustics = {},
                onOpenLinerNotes = {},
                onDismissBanner = {}
            )
        }
    }
}
