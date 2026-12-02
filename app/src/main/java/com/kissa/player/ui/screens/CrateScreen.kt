package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

internal const val FAVORITES_SYNC_KEY = "__favorites__"

internal data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val tracks: List<Track>
)

internal data class FolderGroup(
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
    onPlayWithVinylSides: (List<Track>) -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onShareTrackCard: ((Track) -> Unit)? = null,
    onSharePlaylist: (KissaPlaylist) -> Unit = {},
    onImportPlaylist: () -> Unit = {},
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
                    SourceType.NAVIDROME -> "Navidrome Server"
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceContainer)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClickLabel = "Import shared playlist file") {
                                    onImportPlaylist()
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "IMPORT",
                                style = typo.uiMicro,
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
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
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onShareCard = onShareTrackCard,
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
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onShareCard = onShareTrackCard,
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
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onShareCard = onShareTrackCard,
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
                    onPlayWithSides = onPlayWithVinylSides,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onShareTrackCard = onShareTrackCard,
                    onSharePlaylist = onSharePlaylist,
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
            playlistId = target.id,
            onDismiss = { renamePlaylistTarget = null },
            onConfirm = { name, note ->
                renamePlaylistTarget = null
                onRenamePlaylist(target.id, name, note)
            }
        )
    }
}

@Composable
internal fun LibraryChip(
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
            .kissaTactilePress(pressedScale = 0.94f)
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
