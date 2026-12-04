package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.SideSplitEngine
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.KissaOfflineActionButton
import com.kissa.player.ui.components.KissaTrackOverflowMenu
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaShimmer
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

internal data class DiscoverCategoryTile(
    val title: String,
    val query: String,
    val tag: String,
    val tint: Color
)

@Composable
internal fun CategoryMosaicCard(
    tile: DiscoverCategoryTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .background(tile.tint.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tile.tint)
            )
            Text(
                text = tile.tag,
                style = typo.uiMicro,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        KissaLedgerDivider()
        Text(
            text = tile.title,
            style = typo.ledgerTitle,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SearchLibraryRow(
    track: Track,
    isActive: Boolean,
    isFavorite: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onShareCard: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onNotRecommended: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .kissaTactilePress(pressedScale = 0.98f)
                .then(
                    if (isActive) Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.32f))
                    else Modifier
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
            ) {
                TrackCoverImage(
                    track = track,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = track.album,
                    modifier = Modifier.fillMaxSize()
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.inverseSurface.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.primaryContainer,
                            barCount = 3,
                            modifier = Modifier.size(width = 16.dp, height = 14.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.forScript(track.title),
                    color = if (isActive) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val artistAlbum = "${track.artist} · ${track.album}"
                Text(
                    text = stylizeScriptText(artistAlbum),
                    style = typo.body.copy(fontSize = 12.sp).forScript(artistAlbum),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            val liveStreamLabel = track.codecLabel.ifBlank { track.sideCode }
                .takeIf { it.isNotBlank() && !it.equals("AUDIO", ignoreCase = true) }
                ?.let { "LIVE ${it.uppercase()}" }
                ?: "LIVE RADIO"
            Text(
                text = if (track.isLiveStream) liveStreamLabel else formatTimecode(track.durationMs),
                style = typo.monoMicro,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.width(2.dp))
            KissaTrackOverflowMenu(
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onShareCard = onShareCard,
                onStartRadio = onStartRadio,
                onNotRecommended = onNotRecommended
            )
        }
        KissaLedgerDivider()
    }
}

@Composable
internal fun SearchLoadingCard(message: String) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = message,
            style = typo.body.copy(fontSize = 12.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .kissaShimmer(cornerRadius = 8.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.66f)
                            .height(13.dp)
                            .kissaShimmer(cornerRadius = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp)
                            .kissaShimmer(cornerRadius = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchPromptCard(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = typo.body,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.primary)
                .clickable(onClick = onAction)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = actionLabel,
                style = typo.uiMicro,
                color = colors.onPrimary
            )
        }
    }
}

@Composable
internal fun SearchRadioResultRow(
    track: Track,
    isActive: Boolean,
    resolveCoverResId: (String?) -> Int,
    onSpin: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isActive) Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.32f))
                    else Modifier
                )
                .clickable(onClick = onSpin)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
            ) {
                TrackCoverImage(
                    track = track,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.forScript(track.title),
                    color = if (isActive) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val radioSub = "${track.artist} · ${track.album}"
                Text(
                    text = stylizeScriptText(radioSub),
                    style = typo.body.copy(fontSize = 12.sp).forScript(radioSub),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            val radioBadge = if (track.catalogNumber.startsWith("RB-")) {
                "LIVE · ${track.codecLabel.ifBlank { "RADIO" }}"
            } else {
                "LIVE · FLAC"
            }
            Text(
                text = radioBadge,
                style = typo.monoMicro,
                color = colors.primary,
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f))
                    .clickable(role = Role.Button, onClickLabel = "Tune ${track.title}", onClick = onSpin),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Tune radio station",
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        KissaLedgerDivider()
    }
}

@Composable
internal fun SearchCatalogResultRow(
    track: Track,
    metaLabel: String,
    isSaved: Boolean,
    isActive: Boolean,
    showOfflineAction: Boolean,
    isCachedOffline: Boolean,
    isDownloadingOffline: Boolean,
    resolveCoverResId: (String?) -> Int,
    onSaveToggle: () -> Unit,
    onOfflineToggle: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSpin: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onShareCard: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onNotRecommended: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isActive) Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.32f))
                    else Modifier
                )
                .kissaTactilePress(pressedScale = 0.98f)
                .clickable(onClick = onSpin)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
            ) {
                TrackCoverImage(
                    track = track,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = track.album,
                    modifier = Modifier.fillMaxSize()
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.inverseSurface.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.primaryContainer,
                            barCount = 3,
                            modifier = Modifier.size(width = 16.dp, height = 14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.forScript(track.title),
                    color = if (isActive) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val artistAlbum = "${track.artist} · ${track.album}"
                Text(
                    text = stylizeScriptText(artistAlbum),
                    style = typo.body.copy(fontSize = 12.sp).forScript(artistAlbum),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLabel,
                    style = typo.monoMicro,
                    color = if (isCachedOffline || track.sourceType == SourceType.ARCHIVE_ORG) colors.primary else colors.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(2.dp))

            if (showOfflineAction) {
                KissaOfflineActionButton(
                    isCachedOffline = isCachedOffline,
                    isDownloadingOffline = isDownloadingOffline,
                    onClick = onOfflineToggle
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSaved) colors.primaryContainer.copy(alpha = 0.8f) else Color.Transparent)
                        .clickable(onClick = onSaveToggle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        contentDescription = if (isSaved) "Remove from crate" else "Save to crate",
                        tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            KissaTrackOverflowMenu(
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist,
                isSavedToCrate = isSaved,
                onToggleSaveToCrate = onSaveToggle,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onShareCard = onShareCard,
                offlineActionLabel = if (showOfflineAction) {
                    when {
                        isDownloadingOffline -> "Stop download"
                        isCachedOffline -> "Remove offline file"
                        else -> "Download offline"
                    }
                } else null,
                onToggleOffline = if (showOfflineAction) onOfflineToggle else null,
                onStartRadio = onStartRadio,
                onNotRecommended = onNotRecommended
            )
        }
        KissaLedgerDivider()
    }
}

@Composable
internal fun SearchArchiveAlbumCard(
    albumTitle: String,
    albumArtist: String,
    tracks: List<Track>,
    activeTrackId: String?,
    savedTrackIds: Set<String>,
    cachedKeys: Set<String>,
    downloadingKeys: Set<String>,
    resolveCoverResId: (String?) -> Int,
    onPlayAlbum: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onDownloadAlbum: () -> Unit,
    onSaveTrack: (Track) -> Unit,
    onRemoveSavedTrack: (String) -> Unit,
    onToggleOfflineTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    modifier: Modifier = Modifier,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: ((String) -> Unit)? = null,
    onPlayWithVinylSides: (() -> Unit)? = null,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onShareTrackCard: ((Track) -> Unit)? = null,
    initiallyExpanded: Boolean = false
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var expanded by remember(albumTitle, tracks.size) { mutableStateOf(initiallyExpanded) }
    val leadTrack = tracks.firstOrNull() ?: return
    val totalDurationMs = tracks.sumOf { it.durationMs }
    val codec = leadTrack.codecLabel.ifBlank { "HI-RES FLAC" }
    val allOffline = tracks.all { it.offlineCacheKey != null && it.offlineCacheKey in cachedKeys }
    val anyDownloading = tracks.any { it.offlineCacheKey != null && it.offlineCacheKey in downloadingKeys }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Collapse $albumTitle tracks" else "Expand $albumTitle tracks"
                ) { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
            ) {
                TrackCoverImage(
                    track = leadTrack,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = albumTitle,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stylizeScriptText(albumTitle),
                    style = typo.ledgerTitle.forScript(albumTitle),
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val artistLine = buildString {
                    append(albumArtist)
                    append(" · ")
                    append("${tracks.size} tracks")
                    if (totalDurationMs > 0L) {
                        append(" · ")
                        append(formatTimecode(totalDurationMs))
                    }
                }
                Text(
                    text = stylizeScriptText(artistLine),
                    style = typo.body.copy(fontSize = 12.sp).forScript(artistLine),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = codec,
                    style = typo.monoMicro,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Hide track list" else "Show track list",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primary)
                    .clickable(role = Role.Button, onClickLabel = "Play album $albumTitle", onClick = onPlayAlbum)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "PLAY ALBUM",
                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                    color = colors.onPrimary
                )
            }

            Row(
                modifier = Modifier
                    .kissaTactilePress(pressedScale = 0.95f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (allOffline) colors.primaryContainer else colors.surfaceContainer)
                    .border(
                        1.dp,
                        if (allOffline) colors.primary else colors.outlineVariant.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(role = Role.Button, onClickLabel = "Download album $albumTitle offline", onClick = onDownloadAlbum)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (anyDownloading) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (allOffline) Icons.Rounded.CheckCircle else Icons.Outlined.DownloadForOffline,
                        contentDescription = null,
                        tint = if (allOffline) colors.primary else colors.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = when {
                        anyDownloading -> "DOWNLOADING..."
                        allOffline -> "ALBUM OFFLINE"
                        else -> "DOWNLOAD ALBUM"
                    },
                    style = typo.uiMicro,
                    color = if (allOffline) colors.primary else colors.onSurface
                )
            }

            if (onPlayWithVinylSides != null && SideSplitEngine.shouldOfferSplit(tracks)) {
                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.95f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Play $albumTitle as Side A and Side B", onClick = onPlayWithVinylSides)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Album,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "SIDE A·B",
                        style = typo.uiMicro,
                        color = colors.onSurface
                    )
                }
            }
        }

        if (expanded) {
            KissaLedgerDivider()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                tracks.forEachIndexed { index, track ->
                    val isSaved = savedTrackIds.contains(track.id)
                    val cacheKey = track.offlineCacheKey
                    val isCached = cacheKey != null && cacheKey in cachedKeys
                    val isDownloading = cacheKey != null && cacheKey in downloadingKeys
                    SearchCatalogResultRow(
                        track = track,
                        metaLabel = buildString {
                            append("${index + 1}. ")
                            if (track.durationMs > 0L) {
                                append(formatTimecode(track.durationMs))
                                append(" · ")
                            }
                            append(track.codecLabel.ifBlank { "HI-RES FLAC" })
                            if (isCached) append(" · OFFLINE")
                        },
                        isSaved = isSaved,
                        isActive = track.id == activeTrackId,
                        showOfflineAction = cacheKey != null,
                        isCachedOffline = isCached,
                        isDownloadingOffline = isDownloading,
                        resolveCoverResId = resolveCoverResId,
                        onSaveToggle = {
                            if (isSaved) onRemoveSavedTrack(track.id) else onSaveTrack(track)
                        },
                        onOfflineToggle = { onToggleOfflineTrack(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        isFavorite = track.id in favoriteIds,
                        onToggleFavorite = onToggleFavorite?.let { cb -> { cb(track.id) } },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onShareCard = onShareTrackCard?.let { cb -> { cb(track) } },
                        onSpin = { onPlayTrack(track) }
                    )
                }
            }
        }
    }
}
