package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateSort
import com.kissa.player.data.model.CrateViewMode
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.LibraryOrganization
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.KissaHeaderIconButton
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.KissaOfflineActionButton
import com.kissa.player.ui.components.KissaTrackOverflowMenu
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val FAVORITES_SYNC_KEY = "__favorites__"

private data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val tracks: List<Track>
)

private data class FolderGroup(
    val name: String,
    val tracks: List<Track>
)

@Composable
fun CrateScreen(
    crates: List<AlbumCrate>,
    allTracks: List<Track>,
    localTrackCount: Int,
    ytmTrackCount: Int,
    hiResTrackCount: Int = 0,
    logs: List<ListeningLogEntry>,
    selectedCrateId: String,
    crateFilter: CrateFilter,
    crateSort: CrateSort,
    crateViewMode: CrateViewMode,
    librarySearchQuery: String,
    activeTrackId: String?,
    hasAudioPermission: Boolean,
    isDarkSurface: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onSelectFilter: (CrateFilter) -> Unit,
    onSelectSort: (CrateSort) -> Unit = {},
    onCycleSort: () -> Unit,
    onSelectViewMode: (CrateViewMode) -> Unit,
    onUpdateLibraryQuery: (String) -> Unit,
    onSelectCrate: (String) -> Unit,
    onLoadCrateOnPlatter: (AlbumCrate) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    onRemoveSavedHiResTrack: (String) -> Unit = {},
    onRescanLocal: () -> Unit,
    onOpenSearch: () -> Unit,
    favoriteIds: Set<String> = emptySet(),
    playlists: List<KissaPlaylist> = emptyList(),
    cachedVideoIds: Set<String> = emptySet(),
    downloadingVideoIds: Set<String> = emptySet(),
    playlistSyncProgress: Map<String, Pair<Int, Int>> = emptyMap(),
    onToggleFavorite: (String) -> Unit = {},
    onRequestAddToPlaylist: (Track) -> Unit = {},
    onToggleOfflineYtm: (Track) -> Unit = {},
    onToggleOfflineCollection: (String, List<Track>, String) -> Unit = { _, _, _ -> },
    onCreatePlaylist: (String, String) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String, String) -> Unit = { _, _, _ -> },
    onDeletePlaylist: (String) -> Unit = {},
    onRemoveTrackFromPlaylist: (String, String) -> Unit = { _, _ -> },
    onMovePlaylistTrack: (String, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    var selectedArtistDrill by remember { mutableStateOf<String?>(null) }
    var selectedFolderDrill by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistDrill by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<KissaPlaylist?>(null) }
    var showLibrarySearch by remember(librarySearchQuery) { mutableStateOf(librarySearchQuery.isNotBlank()) }

    // Clear artist/folder/playlist drill-downs cleanly when switching filters or modes
    LaunchedEffect(crateFilter, crateViewMode) {
        if (crateViewMode != CrateViewMode.ARTISTS) selectedArtistDrill = null
        if (crateViewMode != CrateViewMode.FOLDERS) selectedFolderDrill = null
        if (crateViewMode != CrateViewMode.PLAYLISTS) selectedPlaylistDrill = null
    }

    val allTrackById = remember(allTracks) { allTracks.associateBy { it.id } }
    val historyTracks = remember(logs, allTrackById) {
        logs.mapNotNull { allTrackById[it.trackId] }.distinctBy { it.id }
    }

    val queryTrimmed = librarySearchQuery.trim()
    val queryLower = queryTrimmed.lowercase()

    // Base tracks & filtered/sorted tracks via LibraryOrganization
    val filteredTracks = remember(allTracks, historyTracks, favoriteIds, crateFilter, crateSort, queryLower) {
        LibraryOrganization.filterAndSortTracks(
            allTracks = allTracks,
            historyTracks = historyTracks,
            favoriteIds = favoriteIds,
            filter = crateFilter,
            sort = crateSort,
            query = queryLower
        )
    }

    val sourceTracks = remember(allTracks, historyTracks, favoriteIds, crateFilter) {
        LibraryOrganization.filterAndSortTracks(
            allTracks = allTracks,
            historyTracks = historyTracks,
            favoriteIds = favoriteIds,
            filter = crateFilter,
            sort = CrateSort.FILED,
            query = ""
        )
    }

    val sourceCrates = remember(crates, crateFilter, historyTracks, favoriteIds) {
        when (crateFilter) {
            CrateFilter.ALL, CrateFilter.PLAYLISTS -> crates
            CrateFilter.LOCAL -> filterCratesBySource(crates, SourceType.LOCAL)
            CrateFilter.YTM -> filterCratesBySource(crates, SourceType.YTM)
            CrateFilter.HI_RES -> filterCratesBySource(crates, SourceType.ARCHIVE_ORG)
            CrateFilter.FAVORITES -> crates.mapNotNull { crate ->
                val sub = crate.tracks.filter { it.id in favoriteIds }
                if (sub.isNotEmpty()) crate.copy(tracks = sub) else null
            }
            CrateFilter.HISTORY -> {
                val ids = historyTracks.mapTo(HashSet()) { it.id }
                crates.mapNotNull { crate ->
                    val sub = crate.tracks.filter { it.id in ids }
                    if (sub.isNotEmpty()) crate.copy(tracks = sub) else null
                }
            }
        }
    }

    val filteredCrates = remember(sourceCrates, crateSort, queryLower) {
        val matched = if (queryLower.isBlank()) {
            sourceCrates
        } else {
            sourceCrates.mapNotNull { crate ->
                val crateMatches = crate.title.lowercase().contains(queryLower) ||
                    crate.artist.lowercase().contains(queryLower) ||
                    crate.catalogNumber.lowercase().contains(queryLower) ||
                    crate.filedIn.lowercase().contains(queryLower)
                val matchingTracks = crate.tracks.filter { trackMatchesLibraryQuery(it, queryLower) }
                when {
                    matchingTracks.isNotEmpty() -> crate.copy(tracks = matchingTracks)
                    crateMatches -> crate
                    else -> null
                }
            }
        }
        when (crateSort) {
            CrateSort.FILED -> matched
            CrateSort.TITLE -> matched.sortedBy { it.title.lowercase() }
            CrateSort.ARTIST -> matched.sortedBy { it.artist.lowercase() }
        }
    }

    val artistGroups = remember(filteredTracks) {
        filteredTracks
            .groupBy { it.artist.ifBlank { "Unknown Artist" } }
            .map { (artist, tracks) ->
                ArtistGroup(
                    name = artist,
                    albumCount = tracks.map { it.album }.distinct().size,
                    tracks = tracks
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val folderGroups = remember(filteredTracks) {
        filteredTracks
            .groupBy { track ->
                when (track.sourceType) {
                    SourceType.LOCAL -> track.folderName.ifBlank { "Device Audio" }
                    SourceType.YTM -> "YT Music Saved"
                    SourceType.ARCHIVE_ORG -> "Hi-Res Archive FLAC"
                    SourceType.RADIO -> "Lossless FLAC Radio"
                    SourceType.AUDIOBOOK -> "Audiobooks"
                }
            }
            .map { (folder, tracks) -> FolderGroup(name = folder, tracks = tracks) }
            .sortedBy { it.name.lowercase() }
    }

    val activeCrateIndex = remember(filteredCrates, selectedCrateId) {
        filteredCrates.indexOfFirst { it.id == selectedCrateId }.takeIf { it >= 0 } ?: 0
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        var showSortMenu by remember { mutableStateOf(false) }

        // 1. Clean Title Header with plain subtitle + single library filter toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Crate",
                    style = typo.crateDisplay,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Saved songs, albums & playlists",
                    style = typo.body,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            KissaHeaderIconButton(
                icon = if (showLibrarySearch) Icons.Rounded.Close else Icons.Rounded.Search,
                contentDescription = if (showLibrarySearch) "Close library filter" else "Filter within library",
                tint = if (showLibrarySearch || librarySearchQuery.isNotBlank()) colors.primary else colors.onSurfaceVariant,
                onClick = {
                    if (showLibrarySearch) {
                        onUpdateLibraryQuery("")
                        showLibrarySearch = false
                    } else {
                        showLibrarySearch = true
                    }
                }
            )
        }

        // Expandable Library Search Bar
        AnimatedVisibility(visible = showLibrarySearch || librarySearchQuery.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerLowest)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (librarySearchQuery.isEmpty()) {
                        Text(
                            text = "Filter songs, artists, albums, folders...",
                            style = typo.body,
                            color = colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = librarySearchQuery,
                        onValueChange = onUpdateLibraryQuery,
                        singleLine = true,
                        textStyle = typo.body.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (librarySearchQuery.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear filter",
                        tint = colors.outline,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(role = Role.Button, onClickLabel = "Clear filter") { onUpdateLibraryQuery("") }
                    )
                }
            }
        }

        // 2. Simplified 4 Filter Pills (All · Local · Favorites · Playlists) + Sort & View Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryOrganization.cratePrimaryPills.forEach { filter ->
                    val selected = if (filter == CrateFilter.PLAYLISTS) {
                        crateViewMode == CrateViewMode.PLAYLISTS || crateFilter == CrateFilter.PLAYLISTS
                    } else {
                        crateFilter == filter && crateViewMode != CrateViewMode.PLAYLISTS
                    }
                    LibraryChip(
                        label = filter.label,
                        selected = selected,
                        accent = true,
                        onClick = {
                            if (filter == CrateFilter.PLAYLISTS) {
                                onSelectFilter(CrateFilter.PLAYLISTS)
                                onSelectViewMode(CrateViewMode.PLAYLISTS)
                            } else {
                                onSelectFilter(filter)
                                if (crateViewMode == CrateViewMode.PLAYLISTS) {
                                    onSelectViewMode(CrateViewMode.SONGS)
                                }
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Box {
                val activeSecondarySource = crateFilter.takeUnless { it.isPrimaryPill }
                val sortBadgeText = when {
                    activeSecondarySource != null -> "${activeSecondarySource.label} ▾"
                    crateViewMode != CrateViewMode.SONGS && crateViewMode != CrateViewMode.PLAYLISTS -> "${crateViewMode.label} ▾"
                    else -> "Sort ▾"
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (activeSecondarySource != null) colors.primaryContainer
                            else colors.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            colors.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(role = Role.Button, onClickLabel = "Open Sort, View, and Source menu") {
                            showSortMenu = true
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = sortBadgeText,
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = if (activeSecondarySource != null) colors.primary else colors.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = colors.surfaceContainerLow
                ) {
                    Text(
                        text = "SORT ORDER",
                        style = typo.monoBold.copy(fontSize = 12.sp),
                        color = colors.outline,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    CrateSort.entries.forEach { sortOpt ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sortOpt.label,
                                    style = typo.body,
                                    color = if (sortOpt == crateSort) colors.primary else colors.onSurface
                                )
                            },
                            trailingIcon = if (sortOpt == crateSort) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                onSelectSort(sortOpt)
                                showSortMenu = false
                            }
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = "GROUP / VIEW",
                        style = typo.monoBold.copy(fontSize = 12.sp),
                        color = colors.outline,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    listOf(
                        CrateViewMode.SONGS,
                        CrateViewMode.ALBUMS,
                        CrateViewMode.ARTISTS,
                        CrateViewMode.FOLDERS,
                        CrateViewMode.DECK
                    ).forEach { mode ->
                        val activeMode = mode == crateViewMode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    style = typo.body,
                                    color = if (activeMode) colors.primary else colors.onSurface
                                )
                            },
                            trailingIcon = if (activeMode) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                if (crateFilter == CrateFilter.PLAYLISTS) onSelectFilter(CrateFilter.ALL)
                                onSelectViewMode(mode)
                                showSortMenu = false
                            }
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = "OTHER SOURCES",
                        style = typo.uiMicro,
                        color = colors.outline,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    LibraryOrganization.crateExtraSourceFilters.forEach { src ->
                        val activeSrc = src == crateFilter
                        val countLabel = when (src) {
                            CrateFilter.YTM -> "$ytmTrackCount"
                            CrateFilter.HI_RES -> "$hiResTrackCount"
                            CrateFilter.HISTORY -> "${historyTracks.size}"
                            else -> ""
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${src.label} ($countLabel)",
                                    style = typo.body.copy(fontSize = 13.sp),
                                    color = if (activeSrc) colors.primary else colors.onSurface
                                )
                            },
                            trailingIcon = if (activeSrc) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                onSelectFilter(src)
                                if (crateViewMode == CrateViewMode.PLAYLISTS) onSelectViewMode(CrateViewMode.SONGS)
                                showSortMenu = false
                            }
                        )
                    }
                    if (hasAudioPermission) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Rescan device audio",
                                    style = typo.body,
                                    color = colors.primary
                                )
                            },
                            onClick = {
                                onRescanLocal()
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Permission callout if Local audio isn't connected yet
        if (!hasAudioPermission && (crateFilter == CrateFilter.ALL || crateFilter == CrateFilter.LOCAL)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primaryContainer.copy(alpha = 0.55f))
                    .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Grant audio access to browse local files",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurface
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.primary)
                        .clickable(onClick = onRequestAudioPermission)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "ALLOW",
                        style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.onPrimary
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // Utility Summary + Shuffle row (in list/grid views)
        val activePlaylistDrill = playlists.firstOrNull { it.id == selectedPlaylistDrill }
        val visibleTracksForSummary = when {
            crateViewMode == CrateViewMode.ARTISTS && selectedArtistDrill != null -> {
                artistGroups.firstOrNull { it.name == selectedArtistDrill }?.tracks.orEmpty()
            }
            crateViewMode == CrateViewMode.FOLDERS && selectedFolderDrill != null -> {
                folderGroups.firstOrNull { it.name == selectedFolderDrill }?.tracks.orEmpty()
            }
            crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill != null -> {
                activePlaylistDrill.tracks
            }
            else -> filteredTracks
        }

        if (crateViewMode != CrateViewMode.DECK) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeDrill = when {
                    crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill != null -> activePlaylistDrill.name
                    else -> selectedArtistDrill ?: selectedFolderDrill
                }
                if (activeDrill != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primaryContainer.copy(alpha = 0.7f))
                            .clickable {
                                selectedArtistDrill = null
                                selectedFolderDrill = null
                                selectedPlaylistDrill = null
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stylizeScriptText(activeDrill),
                            style = typo.uiMicro.forScript(activeDrill),
                            color = colors.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Back",
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                } else if (crateViewMode == CrateViewMode.PLAYLISTS) {
                    Text(
                        text = "${playlists.size} CUSTOM PLAYLISTS",
                        style = typo.uiMicro,
                        color = colors.outline
                    )
                } else {
                    Text(
                        text = "${filteredTracks.size} SONGS · ${filteredCrates.size} ALBUMS",
                        style = typo.uiMicro,
                        color = colors.outline
                    )
                }

                if (crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill == null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primary)
                            .clickable { showCreatePlaylistDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New playlist",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "NEW PLAYLIST",
                            style = typo.uiMicro,
                            color = colors.onPrimary,
                            maxLines = 1
                        )
                    }
                } else if (visibleTracksForSummary.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primary.copy(alpha = 0.12f))
                            .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .clickable {
                                onPlayTrack(visibleTracksForSummary.random(), visibleTracksForSummary)
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = colors.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "SHUFFLE",
                            style = typo.uiMicro,
                            color = colors.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Favorites One-Tap Offline Sync Bar when viewing Favorites
        val favYtmTracks = remember(sourceTracks, crateFilter) {
            if (crateFilter == CrateFilter.FAVORITES) {
                sourceTracks.filter { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
            } else emptyList()
        }
        if (crateFilter == CrateFilter.FAVORITES && favYtmTracks.isNotEmpty() && crateViewMode != CrateViewMode.PLAYLISTS) {
            val cachedFavCount = favYtmTracks.count { it.ytmVideoId in cachedVideoIds }
            val favSyncProgress = playlistSyncProgress[FAVORITES_SYNC_KEY]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerLowest)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("FAVORITES OFFLINE SYNC", style = typo.uiMicro, color = colors.primary)
                    Text(
                        text = if (favSyncProgress != null) {
                            "Caching ${favSyncProgress.first}/${favSyncProgress.second} YT Music cuts..."
                        } else {
                            "$cachedFavCount/${favYtmTracks.size} YT Music favorites cached offline"
                        },
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                OfflineCollectionSyncButton(
                    tracks = favYtmTracks,
                    cachedVideoIds = cachedVideoIds,
                    syncProgress = favSyncProgress,
                    compactIconOnly = false,
                    onClick = { onToggleOfflineCollection(FAVORITES_SYNC_KEY, favYtmTracks, "Favorites") }
                )
            }
        }

        // 4. Active Content Surface
        when (crateViewMode) {
            CrateViewMode.SONGS -> {
                SongsLibraryList(
                    tracks = filteredTracks,
                    crateFilter = crateFilter,
                    crateSort = crateSort,
                    queryTrimmed = queryTrimmed,
                    hasAudioPermission = hasAudioPermission,
                    activeTrackId = activeTrackId,
                    favoriteIds = favoriteIds,
                    cachedVideoIds = cachedVideoIds,
                    downloadingVideoIds = downloadingVideoIds,
                    resolveCoverResId = resolveCoverResId,
                    onPlayTrack = { t -> onPlayTrack(t, filteredTracks) },
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = onRequestAddToPlaylist,
                    onToggleOffline = onToggleOfflineYtm,
                    onRemoveYtm = onRemoveSavedYtmTrack,
                    onRemoveHiRes = onRemoveSavedHiResTrack,
                    onClearFilter = { onUpdateLibraryQuery("") },
                    onRescanLocal = onRescanLocal,
                    onOpenSearch = onOpenSearch,
                    modifier = Modifier.weight(1f)
                )
            }

            CrateViewMode.ALBUMS -> {
                AlbumsLibraryGrid(
                    crates = filteredCrates,
                    selectedCrateId = crates.getOrNull(activeCrateIndex)?.id,
                    activeTrackId = activeTrackId,
                    queryTrimmed = queryTrimmed,
                    resolveCoverResId = resolveCoverResId,
                    onOpenCrate = { crate ->
                        onSelectCrate(crate.id)
                        onSelectViewMode(CrateViewMode.DECK)
                    },
                    onPlayCrate = onLoadCrateOnPlatter,
                    onClearFilter = { onUpdateLibraryQuery("") },
                    modifier = Modifier.weight(1f)
                )
            }

            CrateViewMode.ARTISTS -> {
                val activeArtist = artistGroups.firstOrNull { it.name == selectedArtistDrill }
                if (activeArtist != null) {
                    SongsLibraryList(
                        tracks = activeArtist.tracks,
                        crateFilter = crateFilter,
                        crateSort = crateSort,
                        queryTrimmed = "",
                        hasAudioPermission = hasAudioPermission,
                        activeTrackId = activeTrackId,
                        favoriteIds = favoriteIds,
                        cachedVideoIds = cachedVideoIds,
                        downloadingVideoIds = downloadingVideoIds,
                        resolveCoverResId = resolveCoverResId,
                        onPlayTrack = { t -> onPlayTrack(t, activeArtist.tracks) },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = onRequestAddToPlaylist,
                        onToggleOffline = onToggleOfflineYtm,
                        onRemoveYtm = onRemoveSavedYtmTrack,
                        onRemoveHiRes = onRemoveSavedHiResTrack,
                        onClearFilter = { selectedArtistDrill = null },
                        onRescanLocal = onRescanLocal,
                        onOpenSearch = onOpenSearch,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ArtistsLibraryList(
                        groups = artistGroups,
                        resolveCoverResId = resolveCoverResId,
                        onSelectArtist = { selectedArtistDrill = it.name },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CrateViewMode.FOLDERS -> {
                val activeFolder = folderGroups.firstOrNull { it.name == selectedFolderDrill }
                if (activeFolder != null) {
                    SongsLibraryList(
                        tracks = activeFolder.tracks,
                        crateFilter = crateFilter,
                        crateSort = crateSort,
                        queryTrimmed = "",
                        hasAudioPermission = hasAudioPermission,
                        activeTrackId = activeTrackId,
                        favoriteIds = favoriteIds,
                        cachedVideoIds = cachedVideoIds,
                        downloadingVideoIds = downloadingVideoIds,
                        resolveCoverResId = resolveCoverResId,
                        onPlayTrack = { t -> onPlayTrack(t, activeFolder.tracks) },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = onRequestAddToPlaylist,
                        onToggleOffline = onToggleOfflineYtm,
                        onRemoveYtm = onRemoveSavedYtmTrack,
                        onRemoveHiRes = onRemoveSavedHiResTrack,
                        onClearFilter = { selectedFolderDrill = null },
                        onRescanLocal = onRescanLocal,
                        onOpenSearch = onOpenSearch,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    FoldersLibraryList(
                        groups = folderGroups,
                        onSelectFolder = { selectedFolderDrill = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CrateViewMode.PLAYLISTS -> {
                PlaylistsLibrarySection(
                    playlists = playlists,
                    activePlaylist = activePlaylistDrill,
                    queryLower = queryLower,
                    activeTrackId = activeTrackId,
                    favoriteIds = favoriteIds,
                    cachedVideoIds = cachedVideoIds,
                    downloadingVideoIds = downloadingVideoIds,
                    playlistSyncProgress = playlistSyncProgress,
                    resolveCoverResId = resolveCoverResId,
                    onSelectPlaylist = { selectedPlaylistDrill = it.id },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                    onRequestRename = { renamePlaylistTarget = it },
                    onDeletePlaylist = { pl ->
                        if (selectedPlaylistDrill == pl.id) selectedPlaylistDrill = null
                        onDeletePlaylist(pl.id)
                    },
                    onPlayTrack = onPlayTrack,
                    onToggleFavorite = onToggleFavorite,
                    onToggleOffline = onToggleOfflineYtm,
                    onTogglePlaylistOffline = { pl ->
                        onToggleOfflineCollection(pl.id, pl.tracks, pl.name)
                    },
                    onRemoveTrack = onRemoveTrackFromPlaylist,
                    onMoveTrack = onMovePlaylistTrack,
                    modifier = Modifier.weight(1f)
                )
            }

            CrateViewMode.DECK -> {
                PhysicalCrateDeckSection(
                    crates = filteredCrates,
                    activeCrateIndex = activeCrateIndex,
                    activeTrackId = activeTrackId,
                    queryTrimmed = queryTrimmed,
                    resolveCoverResId = resolveCoverResId,
                    onSelectCrate = onSelectCrate,
                    onLoadCrateOnPlatter = onLoadCrateOnPlatter,
                    onPlayTrack = onPlayTrack,
                    onClearFilter = { onUpdateLibraryQuery("") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        PlaylistEditDialog(
            title = "Create Custom Playlist",
            initialName = "",
            initialNote = "",
            confirmLabel = "CREATE",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name, note ->
                showCreatePlaylistDialog = false
                onCreatePlaylist(name, note)
            }
        )
    }

    renamePlaylistTarget?.let { target ->
        PlaylistEditDialog(
            title = "Rename Playlist",
            initialName = target.name,
            initialNote = target.note,
            confirmLabel = "SAVE",
            onDismiss = { renamePlaylistTarget = null },
            onConfirm = { name, note ->
                renamePlaylistTarget = null
                onRenamePlaylist(target.id, name, note)
            }
        )
    }
}

@Composable
private fun LibraryChip(
    label: String,
    selected: Boolean,
    accent: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val bg = when {
        selected && accent -> colors.primary
        selected -> colors.surfaceContainerLowest
        else -> colors.surfaceContainer
    }
    val fg = when {
        selected && accent -> colors.onPrimary
        selected -> colors.primary
        else -> colors.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .then(
                if (selected && !accent) Modifier.border(1.dp, colors.primary.copy(alpha = 0.5f), CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.uiMicro.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SongsLibraryList(
    tracks: List<Track>,
    crateFilter: CrateFilter,
    crateSort: CrateSort,
    queryTrimmed: String,
    hasAudioPermission: Boolean,
    activeTrackId: String?,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOffline: (Track) -> Unit,
    onRemoveYtm: (String) -> Unit,
    onRemoveHiRes: (String) -> Unit = {},
    onClearFilter: () -> Unit,
    onRescanLocal: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val showAzRail = tracks.size >= 20
    val azLetters = remember { listOf('#') + ('A'..'Z').toList() }
    val letterIndexMap = remember(tracks, crateSort) {
        val map = HashMap<Char, Int>(28)
        val sortByArtist = crateSort == CrateSort.ARTIST
        tracks.forEachIndexed { idx, track ->
            val raw = if (sortByArtist) track.artist else track.title
            val ch = raw.trimStart().firstOrNull()?.uppercaseChar()?.let {
                if (it in 'A'..'Z') it else '#'
            } ?: '#'
            if (!map.containsKey(ch)) {
                map[ch] = idx
            }
        }
        map
    }

    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var dragRatio by remember { mutableFloatStateOf(0f) }
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun jumpToLetter(letter: Char, ratio: Float) {
        activeLetter = letter
        dragRatio = ratio.coerceIn(0f, 1f)
        val direct = letterIndexMap[letter]
        val target = when {
            direct != null -> direct
            else -> {
                val letterPos = azLetters.indexOf(letter).coerceAtLeast(0)
                var nearest: Int? = null
                for (delta in 1 until azLetters.size) {
                    val prev = azLetters.getOrNull(letterPos - delta)?.let { letterIndexMap[it] }
                    if (prev != null) {
                        nearest = prev
                        break
                    }
                    val next = azLetters.getOrNull(letterPos + delta)?.let { letterIndexMap[it] }
                    if (next != null) {
                        nearest = next
                        break
                    }
                }
                nearest ?: (dragRatio * tracks.lastIndex.coerceAtLeast(0)).roundToInt()
            }
        }
        coroutineScope.launch {
            listState.scrollToItem(target.coerceIn(0, tracks.lastIndex.coerceAtLeast(0)))
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = if (showAzRail) 30.dp else 18.dp,
                top = 4.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (tracks.isEmpty()) {
                item(key = "lib_songs_empty") {
                    val title = when {
                        queryTrimmed.isNotBlank() -> "No library tracks match \"$queryTrimmed\""
                        crateFilter == CrateFilter.YTM -> "No saved YT Music tracks yet"
                        crateFilter == CrateFilter.HI_RES -> "No saved Hi-Res FLAC tracks yet"
                        crateFilter == CrateFilter.FAVORITES -> "No favorited cuts yet"
                        crateFilter == CrateFilter.HISTORY -> "No spins logged yet"
                        crateFilter == CrateFilter.LOCAL && !hasAudioPermission -> "Local audio access required"
                        else -> "No tracks in this view"
                    }
                    val subtitle = when {
                        queryTrimmed.isNotBlank() -> "Clear the library filter or head to Search to stream tracks from YT Music or Archive.org."
                        crateFilter == CrateFilter.YTM -> "Tap Search below to bookmark or spin tracks from YouTube Music."
                        crateFilter == CrateFilter.HI_RES -> "Explore Open Hi-Res Pressings in Lounge or Search to bookmark 24-bit Archive.org FLACs."
                        crateFilter == CrateFilter.FAVORITES -> "Tap Heart on any song row, platter, or lock screen to bookmark your favorites."
                        crateFilter == CrateFilter.HISTORY -> "Play any song to build your recent listening shelf here."
                        else -> "Rescan local folders after copying FLAC, MP3, or M4A music to this phone."
                    }
                    CrateEmptyCard(
                        title = title,
                        subtitle = subtitle,
                        primaryLabel = when {
                            queryTrimmed.isNotBlank() -> "CLEAR FILTER"
                            crateFilter == CrateFilter.YTM || crateFilter == CrateFilter.HI_RES -> "OPEN SEARCH"
                            hasAudioPermission && crateFilter == CrateFilter.LOCAL -> "RESCAN DEVICE"
                            else -> null
                        },
                        onPrimary = {
                            when {
                                queryTrimmed.isNotBlank() -> onClearFilter()
                                crateFilter == CrateFilter.YTM || crateFilter == CrateFilter.HI_RES -> onOpenSearch()
                                else -> onRescanLocal()
                            }
                        }
                    )
                }
            } else {
                items(
                    items = tracks,
                    key = { "lib_song_${it.id}" },
                    contentType = { "lib_song_row" }
                ) { track ->
                    val vid = track.ytmVideoId
                    LibraryTrackRow(
                        track = track,
                        isActive = track.id == activeTrackId,
                        resolveCoverResId = resolveCoverResId,
                        isFavorite = track.id in favoriteIds,
                        isCachedOffline = vid != null && vid in cachedVideoIds,
                        isDownloadingOffline = vid != null && vid in downloadingVideoIds,
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onToggleOffline = if (track.sourceType == SourceType.YTM && vid != null) {
                            { onToggleOffline(track) }
                        } else null,
                        trailingDelete = when {
                            track.sourceType == SourceType.YTM && crateFilter == CrateFilter.YTM -> {
                                { onRemoveYtm(track.id) }
                            }
                            track.sourceType == SourceType.ARCHIVE_ORG && crateFilter == CrateFilter.HI_RES -> {
                                { onRemoveHiRes(track.id) }
                            }
                            else -> null
                        },
                        onClick = { onPlayTrack(track) }
                    )
                }
            }
        }

        if (showAzRail) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 3.dp, top = 6.dp, bottom = 22.dp)
                    .width(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.72f))
                    .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
                    .pointerInput(azLetters, tracks, crateSort) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val ratio = (offset.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val ratio = (change.position.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                            },
                            onDragEnd = { activeLetter = null },
                            onDragCancel = { activeLetter = null }
                        )
                    }
                    .pointerInput(azLetters, tracks, crateSort) {
                        detectTapGestures(
                            onPress = { offset ->
                                val ratio = (offset.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                                tryAwaitRelease()
                                activeLetter = null
                            }
                        )
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                val maxRailLabels = with(androidx.compose.ui.platform.LocalDensity.current) {
                    (railHeightPx / 16.dp.toPx()).toInt().coerceIn(7, azLetters.size)
                }
                val visibleLetters = remember(azLetters, maxRailLabels) {
                    if (maxRailLabels >= azLetters.size) azLetters
                    else List(maxRailLabels) { slot ->
                        val srcIdx = (slot * azLetters.lastIndex) / (maxRailLabels - 1).coerceAtLeast(1)
                        azLetters[srcIdx]
                    }
                }
                visibleLetters.forEach { ch ->
                    val isSelected = activeLetter == ch
                    val hasItems = letterIndexMap.containsKey(ch)
                    Text(
                        text = ch.toString(),
                        style = typo.uiMicro.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            lineHeight = 14.sp,
                            letterSpacing = 0.sp
                        ),
                        color = when {
                            isSelected -> colors.primary
                            hasItems -> colors.onSurfaceVariant
                            else -> colors.outline.copy(alpha = 0.45f)
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }

            activeLetter?.let { ch ->
                val yOffset = ((dragRatio * (railHeightPx - 140).coerceAtLeast(0))).roundToInt()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 36.dp)
                        .offset { IntOffset(0, yOffset) }
                        .size(52.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.toString(),
                        style = typo.crateDisplay.copy(fontSize = 24.sp),
                        color = colors.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistsLibrarySection(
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
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    if (activePlaylist != null) {
        val displayedTracks = remember(activePlaylist.tracks, queryLower) {
            if (queryLower.isBlank()) activePlaylist.tracks
            else activePlaylist.tracks.filter { trackMatchesLibraryQuery(it, queryLower) }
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CUSTOM TAPE · ROOM SAVED", style = typo.uiMicro, color = colors.primary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stylizeScriptText(activePlaylist.name, useSerif = true),
                                style = typo.editorialSubhead.copy(fontSize = 20.sp).forScript(activePlaylist.name, useSerif = true),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activePlaylist.note.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stylizeScriptText(activePlaylist.note),
                                    style = typo.body.forScript(activePlaylist.note),
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LibraryTrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            indexLabel = (idx + 1).toString().padStart(2, '0'),
                            isFavorite = track.id in favoriteIds,
                            isCachedOffline = vid != null && vid in cachedVideoIds,
                            isDownloadingOffline = vid != null && vid in downloadingVideoIds,
                            onToggleFavorite = { onToggleFavorite(track.id) },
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLowest)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable { onSelectPlaylist(playlist) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        val leadTrack = playlist.tracks.firstOrNull()
                        if (leadTrack != null) {
                            TrackCoverImage(
                                track = leadTrack,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = playlist.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
                        }
                    }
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
private fun OfflineCollectionSyncButton(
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
private fun PlaylistEditDialog(
    title: String,
    initialName: String,
    initialNote: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var name by remember { mutableStateOf(initialName) }
    var note by remember { mutableStateOf(initialNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
        title = {
            Text(title, style = typo.editorialSubhead, color = colors.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                onClick = { if (name.isNotBlank()) onConfirm(name, note) },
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

@Composable
private fun AlbumsLibraryGrid(
    crates: List<AlbumCrate>,
    selectedCrateId: String?,
    activeTrackId: String?,
    queryTrimmed: String,
    resolveCoverResId: (String?) -> Int,
    onOpenCrate: (AlbumCrate) -> Unit,
    onPlayCrate: (AlbumCrate) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val rows = remember(crates) { crates.chunked(2) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (crates.isEmpty()) {
            item(key = "lib_albums_empty") {
                CrateEmptyCard(
                    title = if (queryTrimmed.isNotBlank()) "No albums match \"$queryTrimmed\"" else "No albums here yet",
                    subtitle = "Switch filters or clear the search filter.",
                    primaryLabel = if (queryTrimmed.isNotBlank()) "CLEAR FILTER" else null,
                    onPrimary = onClearFilter
                )
            }
        } else {
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { crate ->
                        val isPlaying = activeTrackId != null && crate.tracks.any { it.id == activeTrackId }
                        val selected = crate.id == selectedCrateId
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerLowest)
                                .border(
                                    if (isPlaying || selected) 1.5.dp else 1.dp,
                                    if (isPlaying || selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onOpenCrate(crate) }
                                .padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceContainer)
                            ) {
                                TrackCoverImage(
                                    track = crate.tracks.firstOrNull(),
                                    resolveCoverResId = resolveCoverResId,
                                    contentDescription = crate.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(colors.surface.copy(alpha = 0.90f))
                                        .clickable { onPlayCrate(crate) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play ${crate.title}",
                                        tint = colors.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.inverseSurface.copy(alpha = 0.78f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${crate.tracks.size} TRK",
                                        style = typo.monoMicro.copy(fontSize = 12.sp),
                                        color = colors.surfaceContainerLowest
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stylizeScriptText(crate.title),
                                style = typo.ledgerTitle.forScript(crate.title),
                                color = if (isPlaying) colors.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(crate.artist),
                                style = typo.body.copy(fontSize = 12.sp).forScript(crate.artist),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ArtistsLibraryList(
    groups: List<ArtistGroup>,
    resolveCoverResId: (String?) -> Int,
    onSelectArtist: (ArtistGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (groups.isEmpty()) {
            item(key = "lib_artists_empty") {
                CrateEmptyCard(
                    title = "No artists in this filter",
                    subtitle = "Switch filters or grant local audio access.",
                    primaryLabel = null,
                    onPrimary = {}
                )
            }
        } else {
            items(groups, key = { "art_${it.name}" }) { group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceContainerLowest)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { onSelectArtist(group) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                    ) {
                        TrackCoverImage(
                            track = group.tracks.firstOrNull(),
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = group.name,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stylizeScriptText(group.name),
                            style = typo.ledgerTitle.forScript(group.name),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${group.albumCount} albums · ${group.tracks.size} songs",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersLibraryList(
    groups: List<FolderGroup>,
    onSelectFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (groups.isEmpty()) {
            item(key = "lib_folders_empty") {
                CrateEmptyCard(
                    title = "No folders in this filter",
                    subtitle = "Grant local audio access to browse device folders.",
                    primaryLabel = null,
                    onPrimary = {}
                )
            }
        } else {
            items(groups, key = { "fld_${it.name}" }) { group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceContainerLowest)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { onSelectFolder(group.name) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryContainer.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stylizeScriptText(group.name),
                            style = typo.ledgerTitle.forScript(group.name),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${group.tracks.size} audio files",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PhysicalCrateDeckSection(
    crates: List<AlbumCrate>,
    activeCrateIndex: Int,
    activeTrackId: String?,
    queryTrimmed: String,
    resolveCoverResId: (String?) -> Int,
    onSelectCrate: (String) -> Unit,
    onLoadCrateOnPlatter: (AlbumCrate) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val activeCrate = crates.getOrNull(activeCrateIndex)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeCrate == null) {
            item(key = "deck_empty") {
                CrateEmptyCard(
                    title = if (queryTrimmed.isNotBlank()) "No crates match \"$queryTrimmed\"" else "Crate shelf is empty",
                    subtitle = "Adjust filters or search to browse physical album sleeves.",
                    primaryLabel = if (queryTrimmed.isNotBlank()) "CLEAR FILTER" else null,
                    onPrimary = onClearFilter
                )
            }
        } else {
            if (crates.size > 1) {
                item(key = "crate_pager") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    val prev = (activeCrateIndex - 1 + crates.size) % crates.size
                                    onSelectCrate(crates[prev].id)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text("PREV", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        }
                        Text(
                            text = "CRATE ${activeCrateIndex + 1} OF ${crates.size}",
                            style = typo.uiMicro,
                            color = colors.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    val next = (activeCrateIndex + 1) % crates.size
                                    onSelectCrate(crates[next].id)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("NEXT", style = typo.uiMicro, color = colors.onSurfaceVariant)
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            item(key = "crate_card_${activeCrate.id}") {
                val backOne = crates.getOrNull((activeCrateIndex + 1).mod(crates.size))
                val backTwo = crates.getOrNull((activeCrateIndex + 2).mod(crates.size))
                PhysicalVinylCrateCard(
                    activeCrate = activeCrate,
                    midgroundCrate = if (crates.size > 1) backOne else null,
                    backgroundCrate = if (crates.size > 2) backTwo else null,
                    resolveCoverResId = resolveCoverResId,
                    onSwipeNext = {
                        if (crates.size > 1) {
                            onSelectCrate(crates[(activeCrateIndex + 1) % crates.size].id)
                        }
                    },
                    onSwipePrevious = {
                        if (crates.size > 1) {
                            onSelectCrate(crates[(activeCrateIndex - 1 + crates.size) % crates.size].id)
                        }
                    },
                    onLoadCrate = { onLoadCrateOnPlatter(activeCrate) }
                )
            }

            item(key = "crate_cuts_hdr_${activeCrate.id}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TRACKLIST · ${activeCrate.tracks.size} CUTS", style = typo.uiMicro, color = colors.outline)
                    Text(activeCrate.tracks.firstOrNull()?.codecLabel ?: "", style = typo.monoMicro, color = colors.onSurfaceVariant)
                }
            }

            itemsIndexed(
                items = activeCrate.tracks,
                key = { idx, t -> "c_trk_${activeCrate.id}_${idx}_${t.id}" }
            ) { idx, track ->
                LibraryTrackRow(
                    track = track,
                    indexLabel = (idx + 1).toString().padStart(2, '0'),
                    isActive = track.id == activeTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onClick = { onPlayTrack(track, activeCrate.tracks) }
                )
            }
        }
    }
}

@Composable
private fun PhysicalVinylCrateCard(
    activeCrate: AlbumCrate,
    midgroundCrate: AlbumCrate?,
    backgroundCrate: AlbumCrate?,
    resolveCoverResId: (String?) -> Int,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onLoadCrate: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var dragAccumulator by remember(activeCrate.id) { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerHigh)
            .pointerInput(activeCrate.id, midgroundCrate?.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccumulator += dragAmount },
                    onDragEnd = {
                        when {
                            dragAccumulator < -70f -> onSwipeNext()
                            dragAccumulator > 70f -> onSwipePrevious()
                        }
                        dragAccumulator = 0f
                    }
                )
            }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (backgroundCrate != null) {
            CrateSpineStrip(backgroundCrate, 0.90f, colors.surfaceContainerHighest)
            Spacer(Modifier.height(3.dp))
        }
        if (midgroundCrate != null) {
            CrateSpineStrip(midgroundCrate, 0.95f, colors.surfaceContainer)
            Spacer(Modifier.height(4.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainerLowest)
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Canvas(
                    modifier = Modifier
                        .size(138.dp)
                        .align(Alignment.CenterEnd)
                        .offset(x = (-8).dp)
                ) {
                    val r = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = colors.vinylBody, radius = r, center = center)
                    listOf(0.86f, 0.72f, 0.58f, 0.44f).forEach { factor ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = r * factor,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    drawCircle(color = colors.primary, radius = r * 0.28f, center = center)
                    drawCircle(color = colors.surfaceContainerLowest, radius = 4.dp.toPx(), center = center)
                }

                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .shadow(4.dp, RoundedCornerShape(4.dp))
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainer)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .width(36.dp)
                                .fillMaxHeight()
                                .background(colors.primary)
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                activeCrate.catalogTag.ifBlank { "LP" }.take(3).forEach { ch ->
                                    Text(
                                        text = ch.toString(),
                                        style = typo.monoBold,
                                        color = colors.onPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = activeCrate.obiPrice,
                                style = typo.monoMicro,
                                color = colors.onPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        TrackCoverImage(
                            track = activeCrate.tracks.firstOrNull(),
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = activeCrate.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${activeCrate.catalogNumber} · ${activeCrate.year}", style = typo.monoMicro, color = colors.primary)
                Text("${activeCrate.tracks.size} TRACKS", style = typo.monoMicro, color = colors.outline)
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = stylizeScriptText(activeCrate.title, useSerif = true),
                style = typo.trackHeadline.forScript(activeCrate.title, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val artistLabelLine = "${activeCrate.artist} · ${activeCrate.label}"
            Text(
                text = stylizeScriptText(artistLabelLine),
                style = typo.body.forScript(artistLabelLine),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primary)
                    .clickable(onClick = onLoadCrate)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("LOAD CRATE ON PLATTER", style = typo.uiLabel, color = colors.onPrimary)
            }
        }
    }
}

@Composable
private fun CrateSpineStrip(crate: AlbumCrate, widthFraction: Float, containerColor: Color) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val spineTitle = "${crate.catalogNumber} · ${crate.title.uppercase()}"
        Text(
            text = stylizeScriptText(spineTitle),
            style = typo.monoMicro.copy(fontSize = 12.sp).forScript(spineTitle),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stylizeScriptText(crate.artist),
            style = typo.body.copy(fontSize = 12.sp).forScript(crate.artist),
            color = colors.secondary,
            maxLines = 1
        )
    }
}

@Composable
private fun LibraryTrackRow(
    track: Track,
    isActive: Boolean,
    resolveCoverResId: (String?) -> Int,
    indexLabel: String? = null,
    isFavorite: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onToggleOffline: (() -> Unit)? = null,
    trailingDelete: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val badge = when {
        track.sourceType == SourceType.YTM && isDownloadingOffline -> "SAVING"
        track.sourceType == SourceType.YTM && isCachedOffline -> "OFFLINE"
        else -> compactLibraryBadge(track)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (isActive) colors.primaryContainer.copy(alpha = 0.36f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (indexLabel != null) {
                Text(
                    text = indexLabel,
                    style = typo.monoMicro,
                    color = if (isActive) colors.primary else colors.outline,
                    modifier = Modifier.width(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(if (indexLabel != null) 42.dp else 46.dp)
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
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "Now playing",
                            tint = colors.primaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.copy(fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal).forScript(track.title),
                    color = if (isActive) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val artistAlbum = "${track.artist} · ${track.album}"
                Text(
                    text = stylizeScriptText(artistAlbum),
                    style = typo.body.copy(fontSize = 12.sp).forScript(artistAlbum),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (track.isLiveStream) "LIVE" else formatTimecode(track.durationMs),
                    style = typo.monoMicro,
                    color = if (isActive) colors.primary else colors.onSurfaceVariant
                )
                Text(
                    text = badge,
                    style = typo.monoMicro.copy(
                        fontWeight = if (isCachedOffline || track.sourceType == SourceType.ARCHIVE_ORG) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = when {
                        isCachedOffline -> colors.primary
                        track.sourceType == SourceType.YTM ||
                            track.sourceType == SourceType.ARCHIVE_ORG ||
                            track.sourceType == SourceType.RADIO -> colors.onPrimaryContainer
                        else -> colors.outline
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (onToggleOffline != null) {
                Spacer(Modifier.width(2.dp))
                KissaOfflineActionButton(
                    isCachedOffline = isCachedOffline,
                    isDownloadingOffline = isDownloadingOffline,
                    onClick = onToggleOffline
                )
            }

            if (onToggleFavorite != null || onAddToPlaylist != null || trailingDelete != null) {
                KissaTrackOverflowMenu(
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    removeLabel = if (trailingDelete != null) "Remove" else null,
                    onRemove = trailingDelete
                )
            }
        }
        KissaLedgerDivider()
    }
}

@Composable
private fun CrateEmptyCard(
    title: String,
    subtitle: String,
    primaryLabel: String?,
    onPrimary: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(16.dp)
    ) {
        Text(stylizeScriptText(title), style = typo.ledgerTitle.forScript(title), color = colors.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = typo.body, color = colors.onSurfaceVariant)
        if (primaryLabel != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.primary)
                    .clickable(onClick = onPrimary)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(primaryLabel, style = typo.uiMicro, color = colors.onPrimary)
            }
        }
    }
}

private fun filterCratesBySource(crates: List<AlbumCrate>, type: SourceType): List<AlbumCrate> {
    return crates.mapNotNull { crate ->
        val filtered = crate.tracks.filter { it.sourceType == type }
        if (filtered.isNotEmpty()) crate.copy(tracks = filtered) else null
    }
}

private fun trackMatchesLibraryQuery(track: Track, q: String): Boolean {
    return track.title.lowercase().contains(q) ||
        track.artist.lowercase().contains(q) ||
        track.album.lowercase().contains(q) ||
        track.catalogNumber.lowercase().contains(q) ||
        track.folderName.lowercase().contains(q)
}

private fun compactLibraryBadge(track: Track): String = when (track.sourceType) {
    SourceType.YTM -> "YTM"
    SourceType.ARCHIVE_ORG -> if (track.codecLabel.contains("24-BIT", ignoreCase = true)) "24B" else "FLAC"
    SourceType.RADIO -> "RADIO"
    SourceType.AUDIOBOOK -> "BOOK"
    SourceType.LOCAL -> {
        val raw = "${track.formatShort} ${track.codecLabel}".uppercase()
        when {
            "FLAC" in raw -> "FLAC"
            "ALAC" in raw -> "ALAC"
            "WAV" in raw || "PCM" in raw -> "WAV"
            "OPUS" in raw -> "OPUS"
            "OGG" in raw -> "OGG"
            "M4A" in raw || "AAC" in raw -> "M4A"
            "MP3" in raw -> "MP3"
            else -> "LOCAL"
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun CrateScreenPreview() {
    val t = Track(
        id = "p1",
        title = "Sample Track",
        artist = "Preview Artist",
        album = "Preview Album",
        catalogNumber = "CAT. S-001",
        sideCode = "A1",
        durationMs = 240_000L,
        sourceType = SourceType.LOCAL,
        mediaUri = ""
    )
    val c = AlbumCrate(
        id = "c1",
        catalogNumber = "CAT. S-001",
        title = "Preview Album",
        artist = "Preview Artist",
        year = "2026",
        label = "LOCAL AUDIO",
        filedIn = "Device Storage",
        catalogTag = "LOCAL",
        obiPrice = "1 CUT",
        description = "Local album preview",
        tracks = listOf(t)
    )
    KissaTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        CrateScreen(
            crates = listOf(c),
            allTracks = listOf(t),
            localTrackCount = 1,
            ytmTrackCount = 0,
            logs = emptyList(),
            selectedCrateId = c.id,
            crateFilter = CrateFilter.ALL,
            crateSort = CrateSort.FILED,
            crateViewMode = CrateViewMode.SONGS,
            librarySearchQuery = "",
            activeTrackId = t.id,
            hasAudioPermission = true,
            isDarkSurface = false,
            resolveCoverResId = { 0 },
            onToggleSurface = {},
            onRequestAudioPermission = {},
            onSelectFilter = {},
            onCycleSort = {},
            onSelectViewMode = {},
            onUpdateLibraryQuery = {},
            onSelectCrate = {},
            onLoadCrateOnPlatter = {},
            onPlayTrack = { _, _ -> },
            onRemoveSavedYtmTrack = {},
            onRescanLocal = {},
            onOpenSearch = {}
        )
    }
}
