package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.RulerSeekbar
import com.kissa.player.ui.components.TurntableDeck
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
    onToggleOffline: (() -> Unit)? = null,
    onShareTrackCard: (() -> Unit)? = null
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

        // Optional status / flip-record / error toast strip
        val displayBanner = playback.flipPauseMessage ?: statusBanner
        AnimatedVisibility(visible = !displayBanner.isNullOrBlank()) {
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
                    text = displayBanner.orEmpty(),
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
        PlatterSleepTimerSheet(
            sleepTimerOption = sleepTimerOption,
            onSetSleepTimer = onSetSleepTimer,
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showSpeedSheet) {
        PlatterSpeedTrackSheet(
            track = track,
            speedMultiplier = speedMultiplier,
            isCachedOffline = isCachedOffline,
            isDownloadingOffline = isDownloadingOffline,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onAddToPlaylist = onAddToPlaylist,
            onToggleOffline = onToggleOffline,
            onShareTrackCard = onShareTrackCard,
            onDismiss = { showSpeedSheet = false }
        )
    }
}
