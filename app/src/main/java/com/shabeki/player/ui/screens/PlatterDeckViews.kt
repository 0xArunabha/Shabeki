package com.shabeki.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.LivingCoverDeck
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.components.PaperSheet
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.shabeki.player.ui.components.BrassRail
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.ShabekiKey
import androidx.compose.ui.unit.Dp
import com.shabeki.player.ui.components.nowPlayingGrow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlatterSleepTimerSheet(
    sleepTimerOption: SleepTimerOption,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        PaperSheet(
            onDismissRequest = onDismiss,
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
                Text("Sleep timer", style = typo.editorialSubhead, color = colors.onSurface)
                Text("Stops music or audiobooks after this time.", style = typo.body, color = colors.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.take(3).forEach { opt ->
                        PlatterSheetChoiceChip(
                            label = opt.label,
                            selected = opt == sleepTimerOption,
                            onClick = { onSetSleepTimer(opt); onDismiss() },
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
                            onClick = { onSetSleepTimer(opt); onDismiss() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlatterSpeedTrackSheet(
    track: Track?,
    speedMultiplier: Float,
    isCachedOffline: Boolean,
    isDownloadingOffline: Boolean,
    onSetPlaybackSpeed: (Float) -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleOffline: (() -> Unit)?,
    onShareTrackCard: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        PaperSheet(
            onDismissRequest = onDismiss,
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
                Text("Playback speed", style = typo.editorialSubhead, color = colors.onSurface)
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
                                .shabekiTactilePress(pressedScale = 0.94f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Add to playlist") {
                                    onDismiss()
                                    onAddToPlaylist()
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(ShabekiIcons.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to playlist", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.onSurface)
                        }
                        if (onToggleOffline != null && track.offlineCacheKey != null) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .shabekiTactilePress(pressedScale = 0.94f)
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
                                    imageVector = if (isCachedOffline) ShabekiIcons.DownloadDone else ShabekiIcons.DownloadForOffline,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isCachedOffline) "Saved offline" else if (isDownloadingOffline) "Downloading" else "Save offline",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp),
                                    color = colors.onSurface
                                )
                            }
                        }
                        if (onShareTrackCard != null) {
                            Row(
                                modifier = Modifier
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Share track card") {
                                        onDismiss()
                                        onShareTrackCard()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(ShabekiIcons.Share, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Share", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.onSurface)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

}

@Composable
internal fun PlatterSheetChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ShabekiKey(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        finish = KeyFinish.Cap,
        latched = selected,
        lamp = selected,
        depth = 3.dp,
        minFaceHeight = 38.dp,
        contentPadding = PaddingValues(horizontal = 6.dp),
        onClickLabel = label
    ) {
        Text(
            text = label,
            style = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * The Cover view: the Living Cover jacket standing on its brass rail. [maxJacketSize] caps the jacket so
 * the view fits the height Now Playing has left for it.
 */
@Composable
internal fun MonolithSleeveDeck(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    isPlaying: Boolean = false,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    queue: List<Track> = emptyList(),
    albumSeedColor: Color? = null,
    onOpenQueue: () -> Unit = {},
    maxJacketSize: Dp = 292.dp
) {
    // Living cover: tilting jacket that turns over to its back, with the record sliding out.
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LivingCoverDeck(
            track = track,
            queue = queue,
            isPlaying = isPlaying,
            resolveCoverResId = resolveCoverResId,
            albumSeedColor = albumSeedColor,
            onSkipPrevious = onSkipPrevious,
            onSkipNext = onSkipNext,
            onOpenQueue = onOpenQueue,
            maxJacketSize = maxJacketSize
        )
        // The jacket stands on a brass rail, which meets its bottom edge. As the deck opens the rail
        // draws itself out from the middle, ready for the jacket to land on.
        BrassRail(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .offset(y = (-7).dp)
                .nowPlayingGrow(start = 0.26f, end = 0.74f, fromScaleX = 0.4f)
        )
    }
}

/** Height the Cover view needs beyond its jacket: the jacket's lean room and the rail under it. */
internal val SleeveDeckRailAllowance = 21.dp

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
    ShabekiTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalShabekiColors.current.surface)) {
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
    ShabekiTheme(surfaceMode = SurfaceMode.KILN_CHARCOAL) {
        Box(modifier = Modifier.background(LocalShabekiColors.current.surface)) {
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
