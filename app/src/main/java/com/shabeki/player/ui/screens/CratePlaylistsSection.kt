package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.shabeki.player.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.MigrationSource
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.PlaylistCoverStyleStore
import com.shabeki.player.ui.components.VintageCoverStyle
import com.shabeki.player.ui.components.VintagePlaylistCover
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

private fun coverStyleDisplayLabel(style: VintageCoverStyle): String =
    if (style == VintageCoverStyle.AUTO) "Auto" else style.label

private fun songCountLabel(count: Int): String =
    "$count ${if (count == 1) "song" else "songs"}"

private fun playlistMetaSummary(playlist: ShabekiPlaylist): String = buildString {
    append(songCountLabel(playlist.tracks.size))
    if (playlist.totalDurationMs > 0L) {
        append(", ")
        append(formatCompactDuration(playlist.totalDurationMs))
    }
}

private fun sourceBadgeLabel(sourcePlatform: String?): String? {
    val clean = sourcePlatform?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return MigrationSource.labelFor(clean)
}

internal enum class PlaylistSortOrder(val label: String) {
    FILED("Order"),
    NAME("A–Z"),
    TRACKS("Most songs")
}

@Composable
internal fun PlaylistsLibrarySection(
    playlists: List<ShabekiPlaylist>,
    activePlaylist: ShabekiPlaylist?,
    queryLower: String,
    activeTrackId: String?,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    playlistSyncProgress: Map<String, Pair<Int, Int>>,
    resolveCoverResId: (String?) -> Int,
    onSelectPlaylist: (ShabekiPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onRequestRename: (ShabekiPlaylist) -> Unit,
    onDeletePlaylist: (ShabekiPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleOffline: (Track) -> Unit,
    onTogglePlaylistOffline: (ShabekiPlaylist) -> Unit,
    onRemoveTrack: (String, String) -> Unit,
    onMoveTrack: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    onPlayWithSides: (List<Track>) -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onShareTrackCard: ((Track) -> Unit)? = null,
    onSharePlaylist: (ShabekiPlaylist) -> Unit = {},
    layoutMode: LibraryLayoutMode = LibraryLayoutMode.LIST,
    resyncingPlaylistId: String? = null,
    showOnlyImported: Boolean = false,
    showOnlyCustom: Boolean = false,
    sortOrder: PlaylistSortOrder = PlaylistSortOrder.FILED,
    onResyncPlaylist: (ShabekiPlaylist) -> Unit = {},
    onExportPlaylistCsv: (ShabekiPlaylist) -> Unit = {},
    onImportPlaylist: () -> Unit = {},
    onScrollableChanged: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coverStyles by PlaylistCoverStyleStore.observe(context).collectAsState()

    if (activePlaylist != null) {
        val displayedTracks = remember(activePlaylist.tracks, queryLower) {
            if (queryLower.isBlank()) activePlaylist.tracks
            else activePlaylist.tracks.filter { trackMatchesLibraryQuery(it, queryLower) }
        }
        val activeCoverChoice = coverStyles[activePlaylist.id] ?: VintageCoverStyle.AUTO
        val resolvedCoverLabel = coverStyleDisplayLabel(activeCoverChoice)
        val originLabel = sourceBadgeLabel(activePlaylist.sourcePlatform)
        val isResyncing = resyncingPlaylistId == activePlaylist.id
        var menuOpen by remember(activePlaylist.id) { mutableStateOf(false) }
        val detailListState = rememberLazyListState()
        ReportListScrollCapability(detailListState, onScrollableChanged)

        LazyColumn(
            state = detailListState,
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "pl_header_${activePlaylist.id}") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.padding(top = 4.dp)) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(horizontal = 5.dp)
                                    .offset(y = (-4).dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .border(
                                        0.8.dp,
                                        colors.outlineVariant.copy(alpha = 0.45f),
                                        RoundedCornerShape(8.dp)
                                    )
                            )
                            VintagePlaylistCover(
                                playlist = activePlaylist,
                                resolveCoverResId = resolveCoverResId,
                                cornerRadius = 8.dp,
                                modifier = Modifier
                                    .size(76.dp)
                                    .shadow(4.dp, RoundedCornerShape(8.dp))
                                    .shabekiTactilePress(pressedScale = 0.93f)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Change playlist cover"
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        PlaylistCoverStyleStore.cycleStyle(context, activePlaylist)
                                    }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = originLabel ?: "Playlist",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.primary,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Text(
                                    text = "·",
                                    style = typo.monoMicro,
                                    color = colors.outline,
                                    modifier = Modifier.alignByBaseline()
                                )
                                AnimatedContent(
                                    targetState = resolvedCoverLabel,
                                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                                    label = "playlistCoverStyleTag",
                                    modifier = Modifier.alignByBaseline()
                                ) { label ->
                                    Text(
                                        text = label,
                                        style = typo.body.copy(fontSize = 12.sp),
                                        color = colors.outline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stylizeScriptText(activePlaylist.name, useSerif = true),
                                style = typo.editorialSubhead.copy(fontSize = 20.sp).forScript(activePlaylist.name, useSerif = true),
                                color = colors.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = playlistMetaSummary(activePlaylist),
                                style = typo.monoMicro,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activePlaylist.note.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stylizeScriptText(activePlaylist.note),
                                    style = typo.body.copy(fontSize = 12.sp).forScript(activePlaylist.note),
                                    color = colors.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Playlist options") {
                                        menuOpen = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            PlaylistActionsDropdown(
                                expanded = menuOpen,
                                playlist = activePlaylist,
                                isResyncing = isResyncing,
                                onDismiss = { menuOpen = false },
                                onResync = { onResyncPlaylist(activePlaylist) },
                                onExportCsv = { onExportPlaylistCsv(activePlaylist) },
                                onShareJson = { onSharePlaylist(activePlaylist) },
                                onPlaySides = if (activePlaylist.tracks.size >= 2) {
                                    { onPlayWithSides(activePlaylist.tracks) }
                                } else null,
                                onRename = { onRequestRename(activePlaylist) },
                                onDelete = { onDeletePlaylist(activePlaylist) }
                            )
                        }
                    }

                    val hasYtm = activePlaylist.tracks.any { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
                    if (activePlaylist.tracks.isNotEmpty() || activePlaylist.canResync || hasYtm) {
                        Spacer(Modifier.height(12.dp))
                        if (activePlaylist.tracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .shabekiTactilePress(pressedScale = 0.96f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.primary)
                                        .clickable { onPlayTrack(activePlaylist.tracks.first(), activePlaylist.tracks) }
                                        .padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Play",
                                        style = typo.uiMicro,
                                        color = colors.onPrimary
                                    )
                                }
                                if (activePlaylist.tracks.size >= 2) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .shabekiTactilePress(pressedScale = 0.96f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surfaceContainerHigh)
                                            .clickable(role = Role.Button, onClickLabel = "Shuffle playlist") {
                                                val shuffled = activePlaylist.tracks.shuffled()
                                                onPlayTrack(shuffled.first(), shuffled)
                                            }
                                            .padding(vertical = 9.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Shuffle",
                                            style = typo.uiMicro,
                                            color = colors.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        if (activePlaylist.canResync || hasYtm) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activePlaylist.canResync) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .shabekiTactilePress(pressedScale = 0.96f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surfaceContainer)
                                            .clickable(enabled = !isResyncing) {
                                                onResyncPlaylist(activePlaylist)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isResyncing) {
                                            CircularProgressIndicator(
                                                color = colors.primary,
                                                strokeWidth = 1.8.dp,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Syncing", style = typo.uiMicro, color = colors.primary)
                                        } else {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Re-sync", style = typo.uiMicro, color = colors.primary)
                                        }
                                    }
                                }
                                if (hasYtm) {
                                    OfflineCollectionSyncButton(
                                        tracks = activePlaylist.tracks,
                                        cachedVideoIds = cachedVideoIds,
                                        syncProgress = playlistSyncProgress[activePlaylist.id],
                                        compactIconOnly = false,
                                        onClick = { onTogglePlaylistOffline(activePlaylist) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (displayedTracks.isEmpty()) {
                item(key = "pl_empty_tracks") {
                    CrateEmptyCard(
                        title = "No songs in this playlist",
                        subtitle = "Add songs from Library or Search to build this playlist.",
                        primaryLabel = null,
                        onPrimary = {}
                    )
                }
            } else {
                itemsIndexed(
                    items = displayedTracks,
                    key = { idx, t -> "pl_t_${activePlaylist.id}_${t.id}_$idx" }
                ) { idx, track ->
                    val vid = track.ytmVideoId
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LibraryTrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            indexLabel = (idx + 1).toString().padStart(2, '0'),
                            isFavorite = track.id in favoriteIds,
                            isCachedOffline = vid != null && vid in cachedVideoIds,
                            isDownloadingOffline = vid != null && vid in downloadingVideoIds,
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = onPlayNext?.let { fn -> { fn(track) } },
                            onAddToQueue = onAddToQueue?.let { fn -> { fn(track) } },
                            onShareCard = onShareTrackCard?.let { fn -> { fn(track) } },
                            onToggleOffline = if (track.sourceType == SourceType.YTM && vid != null) {
                                { onToggleOffline(track) }
                            } else null,
                            trailingDelete = { onRemoveTrack(activePlaylist.id, track.id) },
                            onClick = { onPlayTrack(track, activePlaylist.tracks) }
                        )
                        if (queryLower.isBlank() && activePlaylist.tracks.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (idx > 0) {
                                    Row(
                                        modifier = Modifier
                                            .shabekiTactilePress(pressedScale = 0.93f)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(colors.surfaceContainer)
                                            .clickable(role = Role.Button, onClickLabel = "Move track up") {
                                                onMoveTrack(activePlaylist.id, idx, idx - 1)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Up", style = typo.uiMicro, color = colors.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                if (idx < activePlaylist.tracks.lastIndex) {
                                    Row(
                                        modifier = Modifier
                                            .shabekiTactilePress(pressedScale = 0.93f)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(colors.surfaceContainer)
                                            .clickable(role = Role.Button, onClickLabel = "Move track down") {
                                                onMoveTrack(activePlaylist.id, idx, idx + 1)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Down", style = typo.uiMicro, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val filteredPlaylists = remember(playlists, queryLower, showOnlyImported, showOnlyCustom, sortOrder) {
        val base = playlists.filter { pl ->
            (!showOnlyImported || pl.isImported) &&
                (!showOnlyCustom || !pl.isImported) &&
                (queryLower.isBlank() ||
                    pl.name.lowercase().contains(queryLower) ||
                    pl.note.lowercase().contains(queryLower) ||
                    (pl.sourcePlatform?.lowercase()?.contains(queryLower) == true))
        }
        when (sortOrder) {
            PlaylistSortOrder.FILED -> base
            PlaylistSortOrder.NAME -> base.sortedBy { it.name.lowercase() }
            PlaylistSortOrder.TRACKS -> base.sortedByDescending { it.tracks.size }
        }
    }

    val listState = rememberLazyListState()
    ReportListScrollCapability(listState, onScrollableChanged)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (filteredPlaylists.isEmpty()) {
            item(key = "pl_empty") {
                CrateEmptyCard(
                    title = when {
                        queryLower.isNotBlank() -> "No matching playlists"
                        showOnlyImported -> "No imported playlists"
                        showOnlyCustom -> "No custom playlists yet"
                        else -> "No playlists yet"
                    },
                    subtitle = when {
                        queryLower.isNotBlank() -> "Try another search term."
                        showOnlyImported -> "Import playlists from Spotify, Apple Music, YouTube, CSV, or text."
                        showOnlyCustom -> "Create your own playlist or switch to All to browse imported ones."
                        else -> "Create a playlist or import one from Spotify, Apple Music, YouTube, CSV, or text."
                    },
                    primaryLabel = when {
                        queryLower.isNotBlank() -> null
                        showOnlyImported -> "Import playlist"
                        else -> "New playlist"
                    },
                    onPrimary = if (showOnlyImported) onImportPlaylist else onCreatePlaylist
                )
            }
        } else if (layoutMode == LibraryLayoutMode.GRID) {
            items(
                items = filteredPlaylists.chunked(2),
                key = { pair -> "pl_grid_${pair.joinToString("_") { it.id }}" }
            ) { rowPlaylists ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowPlaylists.forEach { playlist ->
                        PlaylistStackedGridCard(
                            playlist = playlist,
                            containsActiveTrack = activeTrackId != null && playlist.tracks.any { it.id == activeTrackId },
                            isResyncing = resyncingPlaylistId == playlist.id,
                            resolveCoverResId = resolveCoverResId,
                            onSelect = { onSelectPlaylist(playlist) },
                            onPlay = {
                                if (playlist.tracks.isNotEmpty()) {
                                    onPlayTrack(playlist.tracks.first(), playlist.tracks)
                                }
                            },
                            onResync = { onResyncPlaylist(playlist) },
                            onExportCsv = { onExportPlaylistCsv(playlist) },
                            onShareJson = { onSharePlaylist(playlist) },
                            onRename = { onRequestRename(playlist) },
                            onDelete = { onDeletePlaylist(playlist) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowPlaylists.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(
                items = filteredPlaylists,
                key = { "pl_card_${it.id}" }
            ) { playlist ->
                PlaylistPaperRow(
                    playlist = playlist,
                    containsActiveTrack = activeTrackId != null && playlist.tracks.any { it.id == activeTrackId },
                    isResyncing = resyncingPlaylistId == playlist.id,
                    cachedVideoIds = cachedVideoIds,
                    syncProgress = playlistSyncProgress[playlist.id],
                    resolveCoverResId = resolveCoverResId,
                    onSelect = { onSelectPlaylist(playlist) },
                    onPlay = {
                        if (playlist.tracks.isNotEmpty()) {
                            onPlayTrack(playlist.tracks.first(), playlist.tracks)
                        }
                    },
                    onToggleOffline = { onTogglePlaylistOffline(playlist) },
                    onResync = { onResyncPlaylist(playlist) },
                    onExportCsv = { onExportPlaylistCsv(playlist) },
                    onShareJson = { onSharePlaylist(playlist) },
                    onRename = { onRequestRename(playlist) },
                    onDelete = { onDeletePlaylist(playlist) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun PlaylistStackedGridCard(
    playlist: ShabekiPlaylist,
    containsActiveTrack: Boolean,
    isResyncing: Boolean,
    resolveCoverResId: (String?) -> Int,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onResync: () -> Unit,
    onExportCsv: () -> Unit,
    onShareJson: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val badge = sourceBadgeLabel(playlist.sourcePlatform)
    var menuOpen by remember(playlist.id) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (containsActiveTrack) colors.surfaceContainerLow else colors.surfaceContainerLowest)
            .border(
                width = if (containsActiveTrack) 1.4.dp else 1.dp,
                color = if (containsActiveTrack) colors.primary.copy(alpha = 0.5f) else colors.outlineVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(role = Role.Button, onClickLabel = "Open ${playlist.name}") { onSelect() }
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(horizontal = 8.dp)
                    .offset(y = (-5).dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .shadow(4.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            ) {
                VintagePlaylistCover(
                    playlist = playlist,
                    resolveCoverResId = resolveCoverResId,
                    cornerRadius = 10.dp,
                    modifier = Modifier.fillMaxSize()
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        style = typo.monoMicro.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = Color(0xFFF3F6F4),
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xC4111716))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xBA111716))
                            .clickable(role = Role.Button, onClickLabel = "Playlist options") {
                                menuOpen = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Options",
                            tint = Color(0xFFF3F6F4),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    PlaylistActionsDropdown(
                        expanded = menuOpen,
                        playlist = playlist,
                        isResyncing = isResyncing,
                        onDismiss = { menuOpen = false },
                        onResync = onResync,
                        onExportCsv = onExportCsv,
                        onShareJson = onShareJson,
                        onPlaySides = null,
                        onRename = onRename,
                        onDelete = onDelete
                    )
                }
                if (playlist.tracks.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp)
                            .size(36.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable(role = Role.Button, onClickLabel = "Play ${playlist.name}") { onPlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stylizeScriptText(playlist.name, useSerif = true),
            style = typo.editorialSubhead.copy(fontSize = 16.sp, lineHeight = 20.sp).forScript(playlist.name, useSerif = true),
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = playlistMetaSummary(playlist),
            style = typo.monoMicro.copy(fontSize = 11.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlaylistPaperRow(
    playlist: ShabekiPlaylist,
    containsActiveTrack: Boolean,
    isResyncing: Boolean,
    cachedVideoIds: Set<String>,
    syncProgress: Pair<Int, Int>?,
    resolveCoverResId: (String?) -> Int,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onToggleOffline: () -> Unit,
    onResync: () -> Unit,
    onExportCsv: () -> Unit,
    onShareJson: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val badge = sourceBadgeLabel(playlist.sourcePlatform)
    var menuOpen by remember(playlist.id) { mutableStateOf(false) }

    val ytmIds = playlist.tracks.mapNotNull { t ->
        t.ytmVideoId?.takeIf { t.sourceType == SourceType.YTM }
    }.distinct()
    val cachedCount = ytmIds.count { it in cachedVideoIds }
    val syncLabel = when {
        isResyncing -> "Syncing…"
        syncProgress != null -> "Offline ${syncProgress.first}/${syncProgress.second}"
        ytmIds.isNotEmpty() && cachedCount > 0 -> "$cachedCount/${ytmIds.size} offline"
        else -> null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shabekiTactilePress(pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (containsActiveTrack) colors.surfaceContainerLow else colors.surfaceContainerLowest)
            .border(
                width = if (containsActiveTrack) 1.5.dp else 1.dp,
                color = if (containsActiveTrack) colors.primary.copy(alpha = 0.5f) else colors.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(role = Role.Button, onClickLabel = "Open ${playlist.name}") { onSelect() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp, end = 7.dp)
                .size(100.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .align(Alignment.CenterEnd)
                    .offset(x = 7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF131716))
                    .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.35f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 7.dp)
                    .offset(y = (-5).dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.48f), RoundedCornerShape(10.dp))
            )
            VintagePlaylistCover(
                playlist = playlist,
                resolveCoverResId = resolveCoverResId,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(4.dp, RoundedCornerShape(12.dp))
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 104.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stylizeScriptText(playlist.name, useSerif = true),
                        style = typo.editorialSubhead.copy(
                            fontSize = 19.sp,
                            lineHeight = 23.sp
                        ).forScript(playlist.name, useSerif = true),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (playlist.note.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = playlist.note,
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer.copy(alpha = 0.72f))
                            .clickable(role = Role.Button, onClickLabel = "More options") {
                                menuOpen = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    PlaylistActionsDropdown(
                        expanded = menuOpen,
                        playlist = playlist,
                        isResyncing = isResyncing,
                        onDismiss = { menuOpen = false },
                        onResync = onResync,
                        onExportCsv = onExportCsv,
                        onShareJson = onShareJson,
                        onPlaySides = null,
                        onRename = onRename,
                        onDelete = onDelete
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (badge != null) {
                            Text(
                                text = badge,
                                style = typo.monoMicro.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = playlistMetaSummary(playlist),
                            style = typo.monoMicro.copy(fontSize = 11.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (syncLabel != null) {
                        Text(
                            text = syncLabel,
                            style = typo.monoMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (ytmIds.isNotEmpty()) {
                        OfflineCollectionSyncButton(
                            tracks = playlist.tracks,
                            cachedVideoIds = cachedVideoIds,
                            syncProgress = syncProgress,
                            compactIconOnly = true,
                            onClick = onToggleOffline
                        )
                    }
                    if (playlist.tracks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .shadow(2.dp, CircleShape)
                                .clip(CircleShape)
                                .background(colors.primary)
                                .clickable(role = Role.Button, onClickLabel = "Play playlist") { onPlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play playlist",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistActionsDropdown(
    expanded: Boolean,
    playlist: ShabekiPlaylist,
    isResyncing: Boolean,
    onDismiss: () -> Unit,
    onResync: () -> Unit,
    onExportCsv: () -> Unit,
    onShareJson: () -> Unit,
    onPlaySides: (() -> Unit)?,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalShabekiColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest
    ) {
        if (playlist.canResync) {
            DropdownMenuItem(
                text = { Text(if (isResyncing) "Syncing…" else "Re-sync") },
                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                enabled = !isResyncing,
                onClick = {
                    onDismiss()
                    onResync()
                }
            )
        }
        DropdownMenuItem(
            text = { Text("Export CSV") },
            leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
            onClick = {
                onDismiss()
                onExportCsv()
            }
        )
        DropdownMenuItem(
            text = { Text("Share JSON") },
            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
            onClick = {
                onDismiss()
                onShareJson()
            }
        )
        if (onPlaySides != null) {
            DropdownMenuItem(
                text = { Text("Play in halves") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onPlaySides()
                }
            )
        }
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            onClick = {
                onDismiss()
                onRename()
            }
        )
        DropdownMenuItem(
            text = { Text("Delete", color = colors.error) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error) },
            onClick = {
                onDismiss()
                onDelete()
            }
        )
    }
}

@Composable
internal fun OfflineCollectionSyncButton(
    tracks: List<Track>,
    cachedVideoIds: Set<String>,
    syncProgress: Pair<Int, Int>?,
    compactIconOnly: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val ytmIds = tracks.mapNotNull { t -> t.ytmVideoId?.takeIf { t.sourceType == SourceType.YTM } }.distinct()
    if (ytmIds.isEmpty()) return

    val cachedCount = ytmIds.count { it in cachedVideoIds }
    val allCached = cachedCount == ytmIds.size
    val isSyncing = syncProgress != null

    if (compactIconOnly) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (allCached || isSyncing) colors.inverseSurface else colors.surfaceContainer)
                .clickable(enabled = !isSyncing, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    color = colors.surfaceContainerLowest,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Icon(
                    imageVector = if (allCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    contentDescription = if (allCached) "Remove offline cache" else "Save offline",
                    tint = if (allCached) colors.surfaceContainerLowest else colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (allCached || isSyncing) colors.inverseSurface else colors.surfaceContainer)
                .clickable(enabled = !isSyncing, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (syncProgress != null) {
                CircularProgressIndicator(
                    color = colors.surfaceContainerLowest,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${syncProgress.first}/${syncProgress.second}",
                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                    color = colors.surfaceContainerLowest,
                    maxLines = 1
                )
            } else {
                Icon(
                    imageVector = if (allCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    contentDescription = if (allCached) "Remove offline copies" else "Save offline",
                    tint = if (allCached) colors.surfaceContainerLowest else colors.onSurface,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (allCached) stringResource(R.string.playlist_offline) else "Offline ($cachedCount/${ytmIds.size})",
                    style = typo.uiMicro,
                    color = if (allCached) colors.surfaceContainerLowest else colors.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun PlaylistEditDialog(
    title: String,
    initialName: String,
    initialNote: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    playlistId: String? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val storedStyles by PlaylistCoverStyleStore.observe(context).collectAsState()
    var name by remember { mutableStateOf(initialName) }
    var note by remember { mutableStateOf(initialNote) }
    var selectedStyle by remember(playlistId) {
        mutableStateOf(
            playlistId?.let { storedStyles[it] } ?: VintageCoverStyle.AUTO
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
        title = {
            Text(title, style = typo.editorialSubhead, color = colors.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (playlistId != null) {
                    val previewPlaylist = remember(playlistId, name, note) {
                        ShabekiPlaylist(
                            id = playlistId,
                            name = name.ifBlank { initialName.ifBlank { "Playlist" } },
                            note = note
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        VintagePlaylistCover(
                            playlist = previewPlaylist,
                            resolveCoverResId = { 0 },
                            styleOverride = selectedStyle,
                            cornerRadius = 8.dp,
                            modifier = Modifier.size(64.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Cover style", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                            Text(
                                text = coverStyleDisplayLabel(selectedStyle),
                                style = typo.bodyMedium.copy(fontSize = 13.sp),
                                color = colors.onSurface
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VintageCoverStyle.entries.forEach { style ->
                            val isSelected = style == selectedStyle
                            Box(
                                modifier = Modifier
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) colors.primary else colors.surfaceContainer)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedStyle = style
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = coverStyleDisplayLabel(style),
                                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        if (playlistId != null) {
                            PlaylistCoverStyleStore.setStyle(context, playlistId, selectedStyle)
                        }
                        onConfirm(name, note)
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel, style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = typo.bodyMedium.copy(fontSize = 13.sp), color = colors.onSurfaceVariant)
            }
        }
    )
}

