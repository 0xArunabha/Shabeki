package com.kissa.player.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.KissaHeaderIconButton
import com.kissa.player.ui.components.PlaylistCoverStyleStore
import com.kissa.player.ui.components.VintageCoverStyle
import com.kissa.player.ui.components.VintagePlaylistCover
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

@Composable
internal fun PlaylistsLibrarySection(
    playlists: List<KissaPlaylist>,
    activePlaylist: KissaPlaylist?,
    queryLower: String,
    activeTrackId: String?,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    playlistSyncProgress: Map<String, Pair<Int, Int>>,
    resolveCoverResId: (String?) -> Int,
    onSelectPlaylist: (KissaPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onRequestRename: (KissaPlaylist) -> Unit,
    onDeletePlaylist: (KissaPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleOffline: (Track) -> Unit,
    onTogglePlaylistOffline: (KissaPlaylist) -> Unit,
    onRemoveTrack: (String, String) -> Unit,
    onMoveTrack: (String, Int, Int) -> Unit,
    onPlayWithSides: (List<Track>) -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onShareTrackCard: ((Track) -> Unit)? = null,
    onSharePlaylist: (KissaPlaylist) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coverStyles by PlaylistCoverStyleStore.observe(context).collectAsState()

    if (activePlaylist != null) {
        val displayedTracks = remember(activePlaylist.tracks, queryLower) {
            if (queryLower.isBlank()) activePlaylist.tracks
            else activePlaylist.tracks.filter { trackMatchesLibraryQuery(it, queryLower) }
        }
        val activeCoverChoice = coverStyles[activePlaylist.id] ?: VintageCoverStyle.AUTO
        val resolvedCoverLabel = if (activeCoverChoice == VintageCoverStyle.AUTO) {
            "${VintageCoverStyle.defaultFor(activePlaylist.id, activePlaylist.name).label} (Auto)"
        } else {
            activeCoverChoice.label
        }

        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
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
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VintagePlaylistCover(
                            playlist = activePlaylist,
                            resolveCoverResId = resolveCoverResId,
                            cornerRadius = 8.dp,
                            modifier = Modifier
                                .size(76.dp)
                                .shadow(4.dp, RoundedCornerShape(8.dp))
                                .kissaTactilePress(pressedScale = 0.93f)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Cycle vintage sleeve artwork"
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    PlaylistCoverStyleStore.cycleStyle(context, activePlaylist)
                                }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "CUSTOM TAPE",
                                    style = typo.monoMicro,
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
                                        text = label.uppercase(),
                                        style = typo.monoMicro,
                                        color = colors.outline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stylizeScriptText(activePlaylist.name, useSerif = true),
                                style = typo.editorialSubhead.copy(fontSize = 19.sp).forScript(activePlaylist.name, useSerif = true),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activePlaylist.note.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stylizeScriptText(activePlaylist.note),
                                    style = typo.body.forScript(activePlaylist.note),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "Tap sleeve to switch vintage cover style",
                                    style = typo.body.copy(fontSize = 12.sp),
                                    color = colors.outline,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KissaHeaderIconButton(
                                icon = Icons.Outlined.Share,
                                contentDescription = "Share playlist file",
                                onClick = { onSharePlaylist(activePlaylist) }
                            )
                            KissaHeaderIconButton(
                                icon = Icons.Outlined.Edit,
                                contentDescription = "Rename playlist",
                                onClick = { onRequestRename(activePlaylist) }
                            )
                            KissaHeaderIconButton(
                                icon = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete playlist",
                                onClick = { onDeletePlaylist(activePlaylist) }
                            )
                        }
                    }
                    if (activePlaylist.tracks.isNotEmpty()) {
                        val hasYtm = activePlaylist.tracks.any { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .kissaTactilePress(pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.primary)
                                    .clickable { onPlayTrack(activePlaylist.tracks.first(), activePlaylist.tracks) }
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "SPIN TAPE (${activePlaylist.tracks.size})",
                                    style = typo.uiMicro,
                                    color = colors.onPrimary
                                )
                            }
                            if (activePlaylist.tracks.size >= 2) {
                                Row(
                                    modifier = Modifier
                                        .kissaTactilePress(pressedScale = 0.95f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.primaryContainer)
                                        .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Play as Side A and Side B") {
                                            onPlayWithSides(activePlaylist.tracks)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SIDE A·B",
                                        style = typo.uiMicro,
                                        color = colors.primary
                                    )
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

            if (displayedTracks.isEmpty()) {
                item(key = "pl_empty_tracks") {
                    CrateEmptyCard(
                        title = "This playlist tape is empty",
                        subtitle = "Tap the + Playlist icon on any song in Songs or Search to dub it onto this tape.",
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
                                            .kissaTactilePress(pressedScale = 0.93f)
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
                                        Text("UP", style = typo.uiMicro, color = colors.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                if (idx < activePlaylist.tracks.lastIndex) {
                                    Row(
                                        modifier = Modifier
                                            .kissaTactilePress(pressedScale = 0.93f)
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
                                        Text("DOWN", style = typo.uiMicro, color = colors.onSurfaceVariant)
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

    val filteredPlaylists = remember(playlists, queryLower) {
        if (queryLower.isBlank()) playlists
        else playlists.filter {
            it.name.lowercase().contains(queryLower) || it.note.lowercase().contains(queryLower)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (filteredPlaylists.isEmpty()) {
            item(key = "pl_empty") {
                CrateEmptyCard(
                    title = if (queryLower.isNotBlank()) "No playlists match your filter" else "No custom playlists yet",
                    subtitle = "Save custom mixed-source vinyl & tape playlists locally in Room — combine local FLAC/MP3 cuts with YT Music saves.",
                    primaryLabel = "CREATE PLAYLIST",
                    onPrimary = onCreatePlaylist
                )
            }
        } else {
            items(
                items = filteredPlaylists,
                key = { "pl_card_${it.id}" }
            ) { playlist ->
                val containsActiveTrack = activeTrackId != null && playlist.tracks.any { it.id == activeTrackId }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .kissaTactilePress(pressedScale = 0.98f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (containsActiveTrack) colors.primaryContainer.copy(alpha = 0.25f) else colors.surfaceContainerLowest)
                        .border(
                            1.dp,
                            if (containsActiveTrack) colors.primary.copy(alpha = 0.5f) else colors.outlineVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPlaylist(playlist) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VintagePlaylistCover(
                        playlist = playlist,
                        resolveCoverResId = resolveCoverResId,
                        cornerRadius = 8.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(2.dp, RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stylizeScriptText(playlist.name, useSerif = true),
                            style = typo.editorialSubhead.copy(fontSize = 17.sp).forScript(playlist.name, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        val ytmIds = playlist.tracks.mapNotNull { t ->
                            t.ytmVideoId?.takeIf { t.sourceType == SourceType.YTM }
                        }.distinct()
                        val cachedCount = ytmIds.count { it in cachedVideoIds }
                        val progress = playlistSyncProgress[playlist.id]
                        Text(
                            text = buildString {
                                append("${playlist.tracks.size} CUTS")
                                if (progress != null) {
                                    append(" · SYNCING ${progress.first}/${progress.second}")
                                } else if (ytmIds.isNotEmpty()) {
                                    append(" · $cachedCount/${ytmIds.size} OFFLINE")
                                }
                                if (playlist.note.isNotBlank()) {
                                    append(" · ${playlist.note}")
                                }
                            },
                            style = typo.monoMicro,
                            color = if (progress != null || (ytmIds.isNotEmpty() && cachedCount == ytmIds.size)) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    if (playlist.tracks.any { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }) {
                        OfflineCollectionSyncButton(
                            tracks = playlist.tracks,
                            cachedVideoIds = cachedVideoIds,
                            syncProgress = playlistSyncProgress[playlist.id],
                            compactIconOnly = true,
                            onClick = { onTogglePlaylistOffline(playlist) }
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    if (playlist.tracks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                                .clickable { onPlayTrack(playlist.tracks.first(), playlist.tracks) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceContainer)
                            .clickable(role = Role.Button, onClickLabel = "Share playlist ${playlist.name}") {
                                onSharePlaylist(playlist)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share playlist", tint = colors.primary, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceContainer)
                            .clickable { onRequestRename(playlist) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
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
                .background(if (allCached || isSyncing) colors.primaryContainer else colors.surfaceContainer)
                .border(
                    1.dp,
                    if (allCached || isSyncing) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(6.dp)
                )
                .clickable(enabled = !isSyncing, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Icon(
                    imageVector = if (allCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    contentDescription = if (allCached) "Remove offline playlist cache" else "Download playlist offline",
                    tint = if (allCached) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (allCached || isSyncing) colors.primaryContainer else colors.surfaceContainer)
                .border(
                    1.dp,
                    if (allCached || isSyncing) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.6f),
                    RoundedCornerShape(8.dp)
                )
                .clickable(enabled = !isSyncing, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (syncProgress != null) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${syncProgress.first}/${syncProgress.second}",
                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary,
                    maxLines = 1
                )
            } else {
                Icon(
                    imageVector = if (allCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    contentDescription = if (allCached) "Remove offline copies" else "Download offline",
                    tint = if (allCached) colors.primary else colors.onSurface,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (allCached) "OFFLINE ✓" else "OFFLINE ($cachedCount/${ytmIds.size})",
                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                    color = if (allCached) colors.primary else colors.onSurface,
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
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
                        KissaPlaylist(
                            id = playlistId,
                            name = name.ifBlank { initialName.ifBlank { "Tape" } },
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
                            Text("SLEEVE PRESSING", style = typo.uiMicro, color = colors.primary)
                            Text(
                                text = selectedStyle.label,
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
                                    .kissaTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) colors.primary else colors.surfaceContainer)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedStyle = style
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = style.label.uppercase(),
                                    style = typo.uiMicro,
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
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Sleeve Note (optional)") },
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
                Text(confirmLabel, style = typo.uiMicro, color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", style = typo.uiMicro, color = colors.onSurfaceVariant)
            }
        }
    )
}

