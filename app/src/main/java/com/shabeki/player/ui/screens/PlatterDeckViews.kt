package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.LivingCoverDeck
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow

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
        ModalBottomSheet(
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
        ModalBottomSheet(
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
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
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
                                    imageVector = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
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
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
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
internal fun PlatterMoreButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val iconColor by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "platterMoreIcon"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) colors.primary else colors.outline,
        animationSpec = tween(180),
        label = "platterMoreLabel"
    )
    Column(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.92f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = typo.bodyMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun PlatterSheetChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "sheetChoiceBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "sheetChoiceFg"
    )
    Box(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
internal fun MonolithSleeveDeck(
    track: Track?,
    lyrics: List<LyricLine>,
    positionMs: Long,
    resolveCoverResId: (String?) -> Int,
    onOpenLinerNotes: () -> Unit,
    positionMsFlow: StateFlow<Long>? = null,
    lyricOffsetMs: Long = 0L,
    isPlaying: Boolean = false,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    queue: List<Track> = emptyList(),
    albumSeedColor: Color? = null,
    onOpenQueue: () -> Unit = onOpenLinerNotes
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    val isUnsyncedOnly = remember(lyrics) {
        lyrics.isNotEmpty() && lyrics.none { it.timeMs >= 0L }
    }
    val posFlowState = if (!isUnsyncedOnly && lyrics.isNotEmpty()) {
        positionMsFlow?.collectAsStateWithLifecycle()
    } else {
        null
    }
    val latestFallback by rememberUpdatedState(positionMs)
    val latestOffset by rememberUpdatedState(lyricOffsetMs)
    val readLivePositionMs: () -> Long = remember(posFlowState) {
        { posFlowState?.value?.plus(latestOffset) ?: latestFallback }
    }
    val activeLine by remember(lyrics, isUnsyncedOnly, readLivePositionMs) {
        derivedStateOf {
            when {
                lyrics.isEmpty() -> null
                isUnsyncedOnly -> lyrics.firstOrNull()
                else -> {
                    val idx = LyricsTimingEngine.findActiveLineIndex(lyrics, readLivePositionMs())
                    lyrics.getOrNull(idx) ?: lyrics.first()
                }
            }
        }
    }

    val hasRealLyrics = activeLine != null

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Living cover: tilting jacket that turns over to its back, with the record sliding out.
        LivingCoverDeck(
            track = track,
            queue = queue,
            isPlaying = isPlaying,
            resolveCoverResId = resolveCoverResId,
            albumSeedColor = albumSeedColor,
            onSkipPrevious = onSkipPrevious,
            onSkipNext = onSkipNext,
            onOpenQueue = onOpenQueue
        )

        // Clean inline synced lyrics pill (single subtle line below sleeve, opens full Lyrics)
        val allowLyricsEntry = track != null && !track.isLiveStream && track.sourceType != SourceType.AUDIOBOOK
        if (hasRealLyrics || allowLyricsEntry) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shabekiTactilePress(pressedScale = 0.985f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        colors.surfaceContainer.copy(alpha = if (colors.isDark) 0.46f else 0.72f)
                    )
                    .clickable(onClick = onOpenLinerNotes)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (hasRealLyrics) {
                    val sleeveLine = activeLine!!
                    AnimatedContent(
                        targetState = sleeveLine,
                        contentKey = { "${it.timeMs}:${it.text}" },
                        transitionSpec = {
                            (slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(220))) togetherWith
                                (slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(150)))
                        },
                        label = "sleeveLyricLine"
                    ) { line ->
                        if (line.words.isNotEmpty() && !isUnsyncedOnly) {
                            val livePositionMs = readLivePositionMs()
                            val wordText = buildAnnotatedString {
                                line.words.forEach { w ->
                                    val spoken = livePositionMs >= w.startMs
                                    withStyle(
                                        SpanStyle(
                                            color = if (spoken) colors.primary else colors.onSurface.copy(alpha = 0.76f),
                                            fontWeight = if (spoken) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    ) {
                                        append(w.text)
                                    }
                                }
                            }
                            Text(
                                text = wordText,
                                style = typo.editorialSubhead.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontFeatureSettings = "liga 0, clig 0"
                                ).forScript(line.text, useSerif = true),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = stylizeScriptText(line.text, useSerif = true),
                                style = typo.editorialSubhead.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontFeatureSettings = "liga 0, clig 0"
                                ).forScript(line.text, useSerif = true),
                                color = colors.primary.copy(alpha = 0.94f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Text(
                        text = "View lyrics",
                        style = typo.editorialSubhead.copy(
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontStyle = FontStyle.Italic
                        ),
                        color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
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
