package com.shabeki.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumDetailState
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiHeaderIconButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.ShabekiTrackOverflowMenu
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.formatTimecode
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.ledgerRow
import com.shabeki.player.ui.components.ledgerSection
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.stableRowKeys
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

/**
 * Full-screen Album Detail overlay matching Shabeki's paper-and-walnut craft.
 */
@Composable
fun AlbumDetailScreen(
    state: AlbumDetailState,
    activeTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    resolveCoverResId: (String?) -> Int,
    onBack: () -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenArtist: (artistName: String, artistBrowseId: String?) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayInHalves: ((List<Track>) -> Unit)? = null,
    onSaveAlbumOffline: ((List<Track>) -> Unit)? = null,
    onAddAlbumToPlaylist: ((List<Track>) -> Unit)? = null,
    onToggleFavorite: ((String) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onToggleTrackOffline: ((Track) -> Unit)? = null,
    onShareTrackCard: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    bottomContentPadding: Dp = 24.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    val heroSeedTrack = remember(
        state.key,
        state.title,
        state.artist,
        state.artworkUri,
        state.localCoverRes,
        state.sourceType,
        state.tracks
    ) {
        val first = state.tracks.firstOrNull()
        if (first != null) {
            first.copy(
                artworkUri = first.artworkUri ?: state.artworkUri,
                localCoverRes = first.localCoverRes ?: state.localCoverRes
            )
        } else {
            Track(
                id = state.key,
                title = state.title,
                artist = state.artist,
                album = state.title,
                catalogNumber = "",
                sideCode = "",
                durationMs = 0L,
                sourceType = state.sourceType,
                mediaUri = "",
                artworkUri = state.artworkUri,
                localCoverRes = state.localCoverRes,
                yearLabel = state.yearLabel
            )
        }
    }

    val totalDurationMs = remember(state.tracks) {
        state.tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
    }
    val metaLine = remember(state.yearLabel, state.tracks.size, totalDurationMs) {
        buildList {
            state.yearLabel.trim().takeIf { it.isNotEmpty() }?.let(::add)
            if (state.tracks.isNotEmpty()) add(catalogSongCountLabel(state.tracks.size))
            val dur = formatCompactDuration(totalDurationMs)
            if (dur.isNotEmpty()) add(dur)
        }.joinToString(", ")
    }
    val sourceLine = remember(state.sourceType) {
        catalogSourceLabel(state.sourceType)
    }

    val downloadableTracks = remember(state.tracks) {
        state.tracks.filter { it.offlineCacheKey != null }
    }
    val allCached = downloadableTracks.isNotEmpty() &&
        downloadableTracks.all { it.offlineCacheKey in cachedVideoIds }
    val anyDownloading = downloadableTracks.any { it.offlineCacheKey in downloadingVideoIds }

    val hasOverflowActions = onToggleFavorite != null ||
        onAddTrackToPlaylist != null ||
        onPlayNext != null ||
        onAddToQueue != null ||
        onShareTrackCard != null ||
        onToggleTrackOffline != null ||
        onStartRadio != null

    val hasSecondaryActions = (onPlayInHalves != null && state.tracks.size >= 4) ||
        (onSaveAlbumOffline != null && downloadableTracks.isNotEmpty()) ||
        (onAddAlbumToPlaylist != null && state.tracks.isNotEmpty())

    val entrance = rememberPageEntrance()
    val trackKeys = remember(state.tracks) { stableRowKeys("alb_trk_", state.tracks.map { it.id }) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ShabekiHeaderIconButton(
                icon = ShabekiIcons.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
                onClick = onBack
            )
            Text(
                text = "Album",
                style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ShabekiLedgerDivider()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 20.dp,
                bottom = bottomContentPadding
            )
        ) {
            item(key = "album_hero") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .pageEntrance(entrance, 0)
                            .size(204.dp)
                            .shadow(10.dp, RoundedCornerShape(4.dp))
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(
                                width = 0.75.dp,
                                color = colors.outlineVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(4.dp)
                            )
                    ) {
                        TrackCoverImage(
                            track = heroSeedTrack,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = state.title,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 640,
                            richFallback = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    val titleText = state.title.ifBlank { "Album" }
                    Text(
                        text = stylizeScriptText(titleText, useSerif = true),
                        style = typo.crateDisplay.copy(
                            fontSize = 28.sp,
                            lineHeight = 34.sp
                        ).forScript(titleText, useSerif = true),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.pageEntrance(entrance, 1)
                    )

                    if (state.artist.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stylizeScriptText(state.artist, useSerif = true),
                            style = typo.editorialSubhead.copy(
                                fontSize = 16.sp,
                                lineHeight = 22.sp
                            ).forScript(state.artist, useSerif = true),
                            color = colors.primary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .pageEntrance(entrance, 2)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Open ${state.artist}"
                                ) {
                                    onOpenArtist(state.artist, state.artistBrowseId)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    if (metaLine.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = metaLine,
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.pageEntrance(entrance, 2)
                        )
                    }
                    if (sourceLine.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = sourceLine,
                            style = typo.monoMicro.copy(fontSize = 12.sp),
                            color = colors.outline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.pageEntrance(entrance, 2)
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier
                            .pageEntrance(entrance, 3)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShabekiKey(
                            onClick = { onPlayAll(state.tracks) },
                            enabled = state.tracks.isNotEmpty(),
                            finish = KeyFinish.Ivory,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Play", maxLines = 1)
                        }
                        ShabekiKey(
                            onClick = { onShuffleAll(state.tracks) },
                            enabled = state.tracks.isNotEmpty(),
                            finish = KeyFinish.Cap,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(text = "Shuffle", maxLines = 1)
                        }
                    }

                    if (hasSecondaryActions) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .pageEntrance(entrance, 4)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onPlayInHalves != null && state.tracks.size >= 4) {
                                ShabekiKey(
                                    onClick = { onPlayInHalves(state.tracks) },
                                    finish = KeyFinish.Cap,
                                    depth = 3.dp,
                                    minFaceHeight = 36.dp,
                                    contentPadding = KeyDefaults.CompactPadding
                                ) {
                                    Icon(
                                        imageVector = ShabekiIcons.Flip,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(text = "Play in halves", maxLines = 1)
                                }
                            }
                            if (onSaveAlbumOffline != null && downloadableTracks.isNotEmpty()) {
                                val offlineLabel = when {
                                    anyDownloading -> "Saving…"
                                    allCached -> "Saved offline"
                                    else -> "Save offline"
                                }
                                ShabekiKey(
                                    onClick = { onSaveAlbumOffline(downloadableTracks) },
                                    finish = KeyFinish.Cap,
                                    latched = allCached,
                                    depth = 3.dp,
                                    minFaceHeight = 36.dp,
                                    contentPadding = KeyDefaults.CompactPadding
                                ) {
                                    if (anyDownloading) {
                                        ShabekiBusy(
                                            strokeWidth = 1.6.dp,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (allCached) {
                                                ShabekiIcons.DownloadDone
                                            } else {
                                                ShabekiIcons.DownloadForOffline
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(text = offlineLabel, maxLines = 1)
                                }
                            }
                            if (onAddAlbumToPlaylist != null && state.tracks.isNotEmpty()) {
                                ShabekiKey(
                                    onClick = { onAddAlbumToPlaylist(state.tracks) },
                                    finish = KeyFinish.Cap,
                                    depth = 3.dp,
                                    minFaceHeight = 36.dp,
                                    contentPadding = KeyDefaults.CompactPadding
                                ) {
                                    Icon(
                                        imageVector = ShabekiIcons.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(text = "Add to playlist", maxLines = 1)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))
                }
            }

            if (state.isLoading && state.tracks.isEmpty()) {
                item(key = "album_loading") {
                    Column(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 5)
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShabekiBusy(
                            color = colors.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Loading songs…",
                            style = typo.body,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            } else if (state.errorMessage != null && state.tracks.isEmpty()) {
                item(key = "album_error") {
                    CatalogErrorPanel(
                        message = state.errorMessage,
                        onRetry = onRetry,
                        modifier = glidingRow()
                    )
                }
            } else if (state.tracks.isEmpty()) {
                item(key = "album_empty") {
                    CatalogErrorPanel(
                        message = "No songs found for this album.",
                        onRetry = onRetry,
                        modifier = glidingRow()
                    )
                }
            } else {
                if (state.isLoading) {
                    item(key = "album_updating") {
                        Row(
                            modifier = glidingRow()
                                .pageEntrance(entrance, 5)
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShabekiBusy(
                                color = colors.primary,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Updating songs…",
                                style = typo.body.copy(fontSize = 12.5.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                if (state.errorMessage != null) {
                    item(key = "album_error_inline") {
                        CatalogInlineRetryBanner(
                            message = state.errorMessage,
                            onRetry = onRetry,
                            modifier = glidingRow()
                        )
                    }
                }

                item(key = "album_songs_header") {
                    Column(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 5)
                            .fillMaxWidth()
                            .ledgerSection(colors)
                            .padding(top = 10.dp, bottom = 8.dp)
                    ) {
                        Text(
                            text = "Songs",
                            style = typo.uiLabel,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                itemsIndexed(
                    items = state.tracks,
                    key = { index, _ -> trackKeys[index] }
                ) { index, track ->
                    val isActive = activeTrackId != null && track.id == activeTrackId
                    val isTrackPlaying = isActive && isPlaying
                    val showSubArtist = track.artist.isNotBlank() &&
                        !track.artist.equals(state.artist, ignoreCase = true)

                    Box(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 6 + index)
                    ) {
                        CatalogNumberedSongRow(
                            index = index,
                            track = track,
                            subtitle = if (showSubArtist) track.artist else "",
                            isActive = isActive,
                            isTrackPlaying = isTrackPlaying,
                            isFavorite = track.id in favoriteIds,
                            offlineActionLabel = trackOfflineActionLabel(
                                track = track,
                                cachedVideoIds = cachedVideoIds,
                                downloadingVideoIds = downloadingVideoIds
                            ),
                            showOverflow = hasOverflowActions,
                            onClick = { onPlayTrack(track, state.tracks) },
                            onToggleFavorite = onToggleFavorite?.let { cb -> { cb(track.id) } },
                            onAddToPlaylist = onAddTrackToPlaylist?.let { cb -> { cb(track) } },
                            onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                            onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                            onToggleOffline = onToggleTrackOffline?.takeIf { track.offlineCacheKey != null }
                                ?.let { cb -> { cb(track) } },
                            onShareCard = onShareTrackCard?.let { cb -> { cb(track) } },
                            onStartRadio = onStartRadio?.let { cb -> { cb(track) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogNumberedSongRow(
    index: Int,
    track: Track,
    subtitle: String,
    isActive: Boolean,
    isTrackPlaying: Boolean,
    isFavorite: Boolean,
    offlineActionLabel: String?,
    showOverflow: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onToggleOffline: (() -> Unit)?,
    onShareCard: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    leadingCover: (@Composable () -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shabekiTactilePress(pressedScale = 0.985f)
            .ledgerRow(colors, lit = isActive)
            .clickable(role = Role.Button, onClickLabel = "Play ${track.title}", onClick = onClick)
            .padding(
                start = 2.dp,
                end = if (showOverflow) 0.dp else 4.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(30.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isActive) {
                AnimatedEqualizerBars(
                    isPlaying = isTrackPlaying,
                    color = colors.primary,
                    barCount = 3,
                    modifier = Modifier.size(width = 14.dp, height = 12.dp)
                )
            } else {
                Text(
                    text = (index + 1).toString().padStart(2, '0'),
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        if (leadingCover != null) {
            Spacer(Modifier.width(6.dp))
            leadingCover()
            Spacer(Modifier.width(10.dp))
        } else {
            Spacer(Modifier.width(6.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stylizeScriptText(track.title),
                style = typo.ledgerTitle.forScript(track.title),
                color = if (isActive) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = stylizeScriptText(subtitle),
                    style = typo.body.copy(fontSize = 12.5.sp).forScript(subtitle),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val durText = when {
            track.isLiveStream -> "Live"
            track.durationMs > 0L -> formatTimecode(track.durationMs)
            else -> ""
        }
        if (durText.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = durText,
                style = typo.monoMicro,
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
        }

        if (showOverflow) {
            ShabekiTrackOverflowMenu(
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onShareCard = onShareCard,
                offlineActionLabel = offlineActionLabel,
                onToggleOffline = onToggleOffline,
                onStartRadio = onStartRadio
            )
        }
    }
}

@Composable
internal fun CatalogErrorPanel(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .ledgerSection(colors)
            .padding(horizontal = 4.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message,
            style = typo.body,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        ShabekiKey(
            onClick = onRetry,
            finish = KeyFinish.Cap,
            depth = 3.dp,
            minFaceHeight = 36.dp,
            contentPadding = KeyDefaults.CompactPadding
        ) {
            Icon(
                imageVector = ShabekiIcons.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(text = "Retry")
        }
    }
}

@Composable
internal fun CatalogInlineRetryBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .ledgerRow(colors),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = message,
            style = typo.body.copy(fontSize = 12.5.sp),
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        PrintedButton(onClick = onRetry) {
            Text(text = "Retry", color = colors.primary)
        }
    }
}

internal fun catalogSongCountLabel(count: Int): String =
    "$count ${if (count == 1) "song" else "songs"}"

internal fun catalogSourceLabel(sourceType: SourceType): String = when (sourceType) {
    SourceType.LOCAL -> "On this phone"
    SourceType.YTM -> "YouTube Music"
    SourceType.ARCHIVE_ORG -> "Hi-res archive"
    SourceType.NAVIDROME -> "Navidrome"
    SourceType.RADIO -> "Radio"
    SourceType.AUDIOBOOK -> "Audiobook"
}

internal fun trackOfflineActionLabel(
    track: Track,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>
): String? {
    val key = track.offlineCacheKey ?: return null
    return when {
        key in downloadingVideoIds -> "Stop saving"
        key in cachedVideoIds -> "Remove offline"
        else -> "Save offline"
    }
}
