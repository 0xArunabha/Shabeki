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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.RulerSeekbar
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.TurntableDeck
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

@OptIn(ExperimentalMaterial3Api::class)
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
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepRemainingSec: Int? = null,
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onOpenLyrics: () -> Unit = onOpenLinerNotes,
    onOpenQueue: () -> Unit = onOpenLinerNotes,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleOffline: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val track = playback.currentTrack
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)
    val progress = (playback.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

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
        // Minimal Option B Platter Header (Collapse · PLATTER · NOW PLAYING · View toggle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (onClosePlatter != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Collapse Now Playing",
                                onClick = onClosePlatter
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse Now Playing",
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (playback.isPlaying) colors.primary else colors.outline)
                )
                Text(
                    text = "PLATTER · NOW PLAYING",
                    style = typo.uiMicro,
                    color = colors.primary,
                    maxLines = 1
                )
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                val toggleLabel = if (deckMode == PlatterDeckMode.SLEEVE) "Turntable" else "Sleeve"
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(colors.surfaceContainer)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(99.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Switch to $toggleLabel view",
                            onClick = onToggleDeckMode
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (deckMode == PlatterDeckMode.SLEEVE) Icons.Outlined.Album else Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = toggleLabel,
                        style = typo.bodyMedium.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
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
                    style = typo.uiMicro,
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

        // Clean Metadata + Heart row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val trackTitle = track?.title ?: "No Track Loaded"
                Text(
                    text = stylizeScriptText(trackTitle, useSerif = true),
                    style = typo.trackHeadline.forScript(trackTitle, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val artistLine = if (track != null) {
                    listOf(track.artist, track.codecLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                } else {
                    "Shabeki Quartet · FLAC"
                }
                val fullArtistLine = artistLine + if (playback.isBuffering && track?.sourceType != SourceType.LOCAL) " · Buffering" else ""
                Text(
                    text = stylizeScriptText(fullArtistLine),
                    style = typo.body.forScript(fullArtistLine),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (track != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isFavorite) colors.primaryContainer else colors.surfaceContainer)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (isFavorite) "Remove from favorites" else "Save to favorites",
                            onClick = onToggleFavorite
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from favorites" else "Favorite",
                        tint = if (isFavorite) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Calibrated Millimeter-Ruler Seekbar
        RulerSeekbar(
            positionMs = playback.positionMs,
            durationMs = safeDuration,
            isLiveStream = track?.isLiveStream == true,
            onSeekToMs = onSeekToMs
        )

        Spacer(modifier = Modifier.height(18.dp))

        // ONE main transport group: Previous · Play/Pause · Next
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Previous track", onClick = onSkipPrevious),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(52.dp)
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.primary)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (playback.isPlaying) "Pause" else "Play",
                        onClick = onTogglePlayPause
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Next track", onClick = onSkipNext),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = colors.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ONE "More" row holding Equaliser · Sleep · Speed · Lyrics · Queue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MORE",
                style = typo.uiMicro,
                color = colors.outline,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sleepLabel = when {
                    sleepRemainingSec != null && sleepRemainingSec > 0 ->
                        "${sleepRemainingSec / 60}m"
                    sleepTimerOption != SleepTimerOption.OFF -> sleepTimerOption.label
                    else -> "Sleep"
                }
                val speedLabel = if (kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f) {
                    "${String.format(java.util.Locale.US, "%.2g", speedMultiplier)}×"
                } else "Speed"
                PlatterMoreButton(
                    label = "EQ",
                    icon = Icons.Outlined.GraphicEq,
                    active = false,
                    onClick = onOpenAcoustics,
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = sleepLabel,
                    icon = Icons.Outlined.Timer,
                    active = sleepTimerOption != SleepTimerOption.OFF,
                    onClick = { showSleepSheet = true },
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = speedLabel,
                    icon = Icons.Rounded.Speed,
                    active = kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f,
                    onClick = { showSpeedSheet = true },
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = "Lyrics",
                    icon = Icons.Outlined.Lyrics,
                    active = false,
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f)
                )
                PlatterMoreButton(
                    label = "Queue",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    active = false,
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showSleepSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Sleep Timer", style = typo.editorialSubhead, color = colors.onSurface)
                Text("Shared with Read Aloud and audiobooks", style = typo.body, color = colors.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.take(3).forEach { opt ->
                        PlatterSheetChoiceChip(
                            label = opt.label,
                            selected = opt == sleepTimerOption,
                            onClick = { onSetSleepTimer(opt); showSleepSheet = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.drop(3).forEach { opt ->
                        PlatterSheetChoiceChip(
                            label = opt.label,
                            selected = opt == sleepTimerOption,
                            onClick = { onSetSleepTimer(opt); showSleepSheet = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showSpeedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Playback Speed & Track", style = typo.editorialSubhead, color = colors.onSurface)
                val speeds = listOf(0.75f, 0.85f, 1.0f, 1.15f, 1.25f, 1.5f)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    speeds.forEach { sp ->
                        val active = kotlin.math.abs(speedMultiplier - sp) < 0.03f
                        PlatterSheetChoiceChip(
                            label = "${sp}×",
                            selected = active,
                            onClick = { onSetPlaybackSpeed(sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (track != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Add to playlist") {
                                    showSpeedSheet = false
                                    onAddToPlaylist()
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to Playlist", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.onSurface)
                        }
                        if (track.sourceType == SourceType.YTM && onToggleOffline != null) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCachedOffline) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Toggle offline cache") {
                                        onToggleOffline()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isCachedOffline) "Offline Saved" else if (isDownloadingOffline) "Downloading" else "Save Offline",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp),
                                    color = colors.onSurface
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PlatterMoreButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colors.primaryContainer.copy(alpha = 0.7f) else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = typo.bodyMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (active) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PlatterSheetChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.primary else colors.surfaceContainer)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            maxLines = 1
        )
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
                        style = typo.monoBold.copy(fontSize = 12.sp, lineHeight = 13.sp),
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
                style = typo.uiMicro,
                color = colors.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            val sleeveLine = activeLine?.text ?: (track?.linerNote?.ifBlank { "Pure instrumental pressing" } ?: "Tap to open liner notes")
            Text(
                text = stylizeScriptText(sleeveLine, useSerif = true),
                style = typo.editorialSubhead.copy(fontSize = 15.sp, fontStyle = FontStyle.Italic).forScript(sleeveLine, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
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
