package com.shabeki.player.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateSort
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.LibraryOrganization
import com.shabeki.player.data.model.LibraryQuickHub
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.SharedAxisSwap
import com.shabeki.player.ui.components.rememberForward
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.ShabekiHeaderIconButton
import com.shabeki.player.ui.components.TopChromeCollapseState
import com.shabeki.player.ui.components.rememberTopChromeCollapseState
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt
import com.shabeki.player.ui.components.PaperMenu
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import com.shabeki.player.ui.components.DividerTab
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.dividerTabsRule
import androidx.compose.foundation.layout.PaddingValues
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.ShabekiKey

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


/** What the Library's list area shows: a tab, and the artist, folder or playlist [opened] in it. */
private data class LibraryPane(val mode: CrateViewMode, val opened: String?) {
    /** Its place from left to right: the tabs as they stand, and something opened just past its tab. */
    val place: Int
        get() = when (mode) {
            CrateViewMode.SONGS -> 0
            CrateViewMode.ALBUMS -> 2
            CrateViewMode.DECK -> 3
            CrateViewMode.ARTISTS -> 4
            CrateViewMode.PLAYLISTS -> 6
            CrateViewMode.FOLDERS -> 8
        } + if (opened != null) 1 else 0
}

@Composable
fun CrateScreen(
    crates: List<AlbumCrate>,
    allTracks: List<Track>,
    localTrackCount: Int,
    ytmTrackCount: Int,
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
    onCycleSort: () -> Unit,
    onSelectViewMode: (CrateViewMode) -> Unit,
    onUpdateLibraryQuery: (String) -> Unit,
    onSelectCrate: (String) -> Unit,
    onLoadCrateOnPlatter: (AlbumCrate) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    onRescanLocal: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    hiResTrackCount: Int = 0,
    onSelectSort: (CrateSort) -> Unit = {},
    onRemoveSavedHiResTrack: (String) -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    playlists: List<ShabekiPlaylist> = emptyList(),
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
    onSharePlaylist: (ShabekiPlaylist) -> Unit = {},
    onImportPlaylist: () -> Unit = {},
    layoutMode: LibraryLayoutMode = LibraryLayoutMode.LIST,
    quickHub: LibraryQuickHub = LibraryQuickHub.NONE,
    importBatchCount: Int = 0,
    resyncingPlaylistId: String? = null,
    requestedPlaylistId: String? = null,
    onSelectLayoutMode: (LibraryLayoutMode) -> Unit = {},
    onSelectQuickHub: (LibraryQuickHub) -> Unit = {},
    onOpenManageImports: () -> Unit = {},
    onResyncPlaylist: (ShabekiPlaylist) -> Unit = {},
    onExportPlaylistCsv: (ShabekiPlaylist) -> Unit = {},
    onConsumeRequestedPlaylistId: () -> Unit = {},
    collapseState: TopChromeCollapseState = rememberTopChromeCollapseState(),
    isPlaying: Boolean = false,
    onOpenAlbumDetail: ((AlbumCrate) -> Unit)? = null,
    onOpenArtistProfile: ((artistName: String, artistBrowseId: String?, seedTrack: Track?) -> Unit)? = null,
    allowBackHandling: Boolean = true
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    var selectedArtistDrill by remember { mutableStateOf<String?>(null) }
    var selectedFolderDrill by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistDrill by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<ShabekiPlaylist?>(null) }
    var showLibrarySearch by rememberSaveable { mutableStateOf(librarySearchQuery.isNotBlank()) }
    LaunchedEffect(librarySearchQuery) {
        if (librarySearchQuery.isNotBlank()) {
            showLibrarySearch = true
        }
    }

    LaunchedEffect(crateViewMode) {
        if (crateViewMode != CrateViewMode.ARTISTS) selectedArtistDrill = null
        if (crateViewMode != CrateViewMode.FOLDERS) selectedFolderDrill = null
        if (crateViewMode != CrateViewMode.PLAYLISTS) selectedPlaylistDrill = null
    }
    LaunchedEffect(crateFilter) {
        selectedArtistDrill = null
        selectedFolderDrill = null
    }
    LaunchedEffect(requestedPlaylistId, crateViewMode) {
        if (requestedPlaylistId != null && crateViewMode == CrateViewMode.PLAYLISTS) {
            selectedPlaylistDrill = requestedPlaylistId
            onConsumeRequestedPlaylistId()
        }
    }

    val allTrackById = remember(allTracks) { allTracks.associateBy { it.id } }
    val historyTracks = remember(logs, allTrackById) {
        logs.mapNotNull { allTrackById[it.trackId] }.distinctBy { it.id }
    }

    val offlineTrackIds = remember(allTracks, cachedVideoIds) {
        allTracks.mapNotNull { track ->
            val offline = track.sourceType == SourceType.LOCAL ||
                (track.sourceType == SourceType.YTM && track.ytmVideoId != null && track.ytmVideoId in cachedVideoIds)
            if (offline) track.id else null
        }.toHashSet()
    }
    val importedPlaylistsCount = remember(playlists) { playlists.count { it.isImported } }
    val customPlaylistsCount = remember(playlists, importedPlaylistsCount) {
        (playlists.size - importedPlaylistsCount).coerceAtLeast(0)
    }
    val totalLibraryDurationMs = remember(allTracks) { allTracks.sumOf { it.durationMs.coerceAtLeast(0L) } }

    val queryTrimmed = librarySearchQuery.trim()
    val queryLower = queryTrimmed.lowercase()

    val baseTracksForHub = remember(allTracks, quickHub, offlineTrackIds) {
        if (quickHub == LibraryQuickHub.OFFLINE) {
            allTracks.filter { it.id in offlineTrackIds }
        } else {
            allTracks
        }
    }

    val filteredTracks = remember(baseTracksForHub, historyTracks, favoriteIds, crateFilter, crateSort, queryLower) {
        LibraryOrganization.filterAndSortTracks(
            allTracks = baseTracksForHub,
            historyTracks = historyTracks,
            favoriteIds = favoriteIds,
            filter = crateFilter,
            sort = crateSort,
            query = queryLower
        )
    }

    val sourceTracks = remember(baseTracksForHub, historyTracks, favoriteIds, crateFilter) {
        LibraryOrganization.filterAndSortTracks(
            allTracks = baseTracksForHub,
            historyTracks = historyTracks,
            favoriteIds = favoriteIds,
            filter = crateFilter,
            sort = CrateSort.FILED,
            query = ""
        )
    }

    val sourceCrates = remember(crates, crateFilter, historyTracks, favoriteIds, quickHub, offlineTrackIds) {
        val raw = when (crateFilter) {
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
        if (quickHub == LibraryQuickHub.OFFLINE) {
            raw.mapNotNull { crate ->
                val sub = crate.tracks.filter { it.id in offlineTrackIds }
                if (sub.isNotEmpty()) crate.copy(tracks = sub) else null
            }
        } else raw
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
                    SourceType.LOCAL -> track.folderName.ifBlank { "On this phone" }
                    SourceType.YTM -> "Saved from YouTube Music"
                    SourceType.ARCHIVE_ORG -> "Hi-res albums"
                    SourceType.NAVIDROME -> "Navidrome"
                    SourceType.RADIO -> "Radio"
                    SourceType.AUDIOBOOK -> "Audiobooks"
                }
            }
            .map { (folder, tracks) -> FolderGroup(name = folder, tracks = tracks) }
            .sortedBy { it.name.lowercase() }
    }

    val activeCrateIndex = remember(filteredCrates, selectedCrateId) {
        filteredCrates.indexOfFirst { it.id == selectedCrateId }.takeIf { it >= 0 } ?: 0
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var showOnlyCustomPlaylists by rememberSaveable { mutableStateOf(false) }
    var playlistSortOrder by rememberSaveable { mutableStateOf(PlaylistSortOrder.FILED) }
    val collapsedEnoughForMenu by remember(collapseState) {
        derivedStateOf { collapseState.crateCollapseFraction > 0.2f }
    }

    LaunchedEffect(quickHub) {
        if (quickHub == LibraryQuickHub.IMPORTED) {
            showOnlyCustomPlaylists = false
        }
    }

    LaunchedEffect(
        crateViewMode,
        selectedArtistDrill,
        selectedFolderDrill,
        selectedPlaylistDrill,
        quickHub,
        crateFilter,
        layoutMode,
        showLibrarySearch,
        showOnlyCustomPlaylists
    ) {
        collapseState.expandSmoothly()
    }

    LaunchedEffect(collapsedEnoughForMenu) {
        if (collapsedEnoughForMenu) showSortMenu = false
    }

    LaunchedEffect(collapseState.maxTotalInt) {
        collapseState.clampToBounds()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .nestedScroll(collapseState.nestedScrollConnection)
    ) {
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
        val displayedPlaylistCount = remember(playlists, queryLower, quickHub, showOnlyCustomPlaylists) {
            val onlyImp = quickHub == LibraryQuickHub.IMPORTED
            playlists.count { pl ->
                (!onlyImp || pl.isImported) &&
                    (!showOnlyCustomPlaylists || !pl.isImported) &&
                    (queryLower.isBlank() ||
                        pl.name.lowercase().contains(queryLower) ||
                        pl.note.lowercase().contains(queryLower) ||
                        (pl.sourcePlatform?.lowercase()?.contains(queryLower) == true))
            }
        }
        val activeDrill = when {
            crateViewMode == CrateViewMode.DECK -> "Albums"
            crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill != null -> activePlaylistDrill.name
            else -> selectedArtistDrill ?: selectedFolderDrill
        }
        val favYtmTracks = remember(sourceTracks, crateFilter) {
            if (crateFilter == CrateFilter.FAVORITES) {
                sourceTracks.filter { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
            } else emptyList()
        }

        val controlAndFavoritesSection: @Composable (Modifier) -> Unit = { sectionModifier ->
            Column(modifier = sectionModifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeDrill != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Back from $activeDrill"
                                ) {
                                    if (crateViewMode == CrateViewMode.DECK) {
                                        onSelectViewMode(CrateViewMode.ALBUMS)
                                    } else {
                                        selectedArtistDrill = null
                                        selectedFolderDrill = null
                                        selectedPlaylistDrill = null
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stylizeScriptText(activeDrill),
                                style = typo.uiMicro.forScript(activeDrill),
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (crateViewMode == CrateViewMode.PLAYLISTS) {
                        Text(
                            text = buildString {
                                append("$displayedPlaylistCount ${if (displayedPlaylistCount == 1) "playlist" else "playlists"}")
                                when {
                                    quickHub == LibraryQuickHub.IMPORTED -> append(" · imported")
                                    showOnlyCustomPlaylists -> append(" · custom")
                                }
                            },
                            style = typo.monoMicro,
                            color = colors.outline,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = "${filteredTracks.size} ${if (filteredTracks.size == 1) "song" else "songs"}, ${filteredCrates.size} ${if (filteredCrates.size == 1) "album" else "albums"}",
                            style = typo.monoMicro,
                            color = colors.outline,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if ((crateViewMode == CrateViewMode.ALBUMS ||
                                (crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill == null))
                        ) {
                            val isGrid = layoutMode == LibraryLayoutMode.GRID
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isGrid) "Switch to list layout" else "Switch to grid layout"
                                    ) {
                                        onSelectLayoutMode(if (isGrid) LibraryLayoutMode.LIST else LibraryLayoutMode.GRID)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isGrid) {
                                        ShabekiIcons.FormatListBulleted
                                    } else {
                                        ShabekiIcons.GridView
                                    },
                                    contentDescription = if (isGrid) "List layout" else "Grid layout",
                                    tint = colors.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (crateViewMode == CrateViewMode.SONGS ||
                            crateViewMode == CrateViewMode.ALBUMS ||
                            (crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill == null)
                        ) {
                            Box {
                                val currentSortLabel = if (crateViewMode == CrateViewMode.PLAYLISTS) {
                                    playlistSortOrder.label
                                } else {
                                    crateSort.label
                                }
                                // A printed label with a caret, not a button: it opens the sort list.
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Sort options") {
                                            showSortMenu = true
                                        }
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$currentSortLabel ▾",
                                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                PaperMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    if (crateViewMode == CrateViewMode.PLAYLISTS) {
                                        PlaylistSortOrder.entries.forEach { sortOpt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sortOpt.label,
                                                        style = typo.body,
                                                        color = if (sortOpt == playlistSortOrder) colors.primary else colors.onSurface
                                                    )
                                                },
                                                trailingIcon = if (sortOpt == playlistSortOrder) {
                                                    { Icon(ShabekiIcons.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                                                } else null,
                                                onClick = {
                                                    playlistSortOrder = sortOpt
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    } else {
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
                                                    { Icon(ShabekiIcons.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                                                } else null,
                                                onClick = {
                                                    onSelectSort(sortOpt)
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                        if (crateViewMode == CrateViewMode.ALBUMS) {
                                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                                            DropdownMenuItem(
                                                text = {
                                                    Text("Cover view", style = typo.body, color = colors.onSurface)
                                                },
                                                onClick = {
                                                    onSelectViewMode(CrateViewMode.DECK)
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                        if (hasAudioPermission) {
                                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
                                            DropdownMenuItem(
                                                text = {
                                                    Text("Rescan device audio", style = typo.body, color = colors.primary)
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
                        }

                        if (crateViewMode == CrateViewMode.PLAYLISTS && activePlaylistDrill == null) {
                            ShabekiKey(
                                onClick = { showCreatePlaylistDialog = true },
                                depth = 3.dp,
                                cornerRadius = 3.dp,
                                minFaceHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                onClickLabel = "New playlist"
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "New",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                        } else if (visibleTracksForSummary.isNotEmpty() && crateViewMode != CrateViewMode.DECK) {
                            ShabekiKey(
                                onClick = {
                                    val shuffled = visibleTracksForSummary.shuffled()
                                    onPlayTrack(shuffled.first(), shuffled)
                                },
                                finish = KeyFinish.Cap,
                                depth = 3.dp,
                                cornerRadius = 3.dp,
                                minFaceHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                onClickLabel = "Shuffle"
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Shuffle",
                                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Favorites Offline Bar when viewing Favorites
                if (crateFilter == CrateFilter.FAVORITES && favYtmTracks.isNotEmpty() && crateViewMode != CrateViewMode.PLAYLISTS) {
                    val cachedFavCount = favYtmTracks.count { it.ytmVideoId in cachedVideoIds }
                    val favSyncProgress = playlistSyncProgress[FAVORITES_SYNC_KEY]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerLowest)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline favorites", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                            Text(
                                text = if (favSyncProgress != null) {
                                    "Saving ${favSyncProgress.first}/${favSyncProgress.second}…"
                                } else {
                                    "$cachedFavCount/${favYtmTracks.size} saved offline"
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
            }
        }

        // 1-3. Organized 3-tier Library top stage (Header -> Underlined Tabs -> Unified Filter Row -> Summary Bar)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                    val fullH = placeable.height
                    if (collapseState.maxCrateHeightPx != fullH) {
                        collapseState.maxCrateHeightPx = fullH
                    }
                    val collapsed = collapseState.crateCollapsedInt.coerceIn(0, fullH)
                    val visibleH = (fullH - collapsed).coerceIn(0, fullH)
                    val p = if (fullH > 0) (collapsed.toFloat() / fullH.toFloat()).coerceIn(0f, 1f) else 0f
                    layout(placeable.width, visibleH) {
                        val yOffset = -(collapsed * 0.85f).roundToInt()
                        placeable.placeRelativeWithLayer(0, yOffset) {
                            alpha = (1f - ((p - 0.78f) / 0.22f).coerceIn(0f, 1f))
                        }
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Tier 1: Library Title + Balanced Overview Stats + Utility Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val stage = (collapseState.crateCollapseFraction / 0.50f).coerceIn(0f, 1f)
                            alpha = 1f - stage
                            val scale = 1f - 0.045f * stage
                            scaleX = scale
                            scaleY = scale
                            translationY = -stage * 10.dp.toPx()
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Library",
                            style = typo.crateDisplay,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${allTracks.size} ${if (allTracks.size == 1) "song" else "songs"}")
                                append(", ")
                                append("${playlists.size} ${if (playlists.size == 1) "playlist" else "playlists"}")
                                if (totalLibraryDurationMs > 0L) {
                                    append(", ")
                                    append(formatCompactDuration(totalLibraryDurationMs))
                                }
                            },
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShabekiKey(
                            onClick = onImportPlaylist,
                            finish = KeyFinish.Cap,
                            depth = 3.dp,
                            cornerRadius = 3.dp,
                            minFaceHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            onClickLabel = "Import playlist"
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(text = "Import", style = typo.uiMicro, maxLines = 1)
                        }

                        if (importBatchCount > 0 || importedPlaylistsCount > 0) {
                            ShabekiHeaderIconButton(
                                icon = ShabekiIcons.Tune,
                                contentDescription = "Manage imports",
                                tint = colors.primary,
                                onClick = onOpenManageImports
                            )
                        }

                        ShabekiHeaderIconButton(
                            icon = if (showLibrarySearch) ShabekiIcons.Close else ShabekiIcons.Search,
                            contentDescription = if (showLibrarySearch) "Close library filter" else "Filter library",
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
                }

                // Tier 2A: Primary Section Tabs with crisp active underline indicator
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val stage = ((collapseState.crateCollapseFraction - 0.10f) / 0.56f).coerceIn(0f, 1f)
                            alpha = 1f - stage
                        }
                ) {
                    val viewTabs = remember {
                        listOf(
                            CrateViewMode.SONGS to "Songs",
                            CrateViewMode.ALBUMS to "Albums",
                            CrateViewMode.ARTISTS to "Artists",
                            CrateViewMode.PLAYLISTS to "Playlists",
                            CrateViewMode.FOLDERS to "Folders"
                        )
                    }
                    // Crate divider cards on a rule; the open section's card stands up in ink.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dividerTabsRule(colors.outlineVariant)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        viewTabs.forEach { (mode, label) ->
                            val isSelected = crateViewMode == mode ||
                                (mode == CrateViewMode.ALBUMS && crateViewMode == CrateViewMode.DECK)
                            DividerTab(
                                label = AnnotatedString(label),
                                selected = isSelected,
                                onClick = {
                                    if (mode == CrateViewMode.PLAYLISTS) {
                                        onSelectViewMode(CrateViewMode.PLAYLISTS)
                                        selectedPlaylistDrill = null
                                    } else {
                                        if (quickHub == LibraryQuickHub.IMPORTED) {
                                            onSelectQuickHub(LibraryQuickHub.NONE)
                                        }
                                        if (crateFilter == CrateFilter.PLAYLISTS) {
                                            onSelectFilter(CrateFilter.ALL)
                                        }
                                        onSelectViewMode(mode)
                                    }
                                }
                            )
                        }
                    }
                }

                // Tier 2B: Single Unified Context Filter Row (replaces scattered QuickHub + duplicate Source rows)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val stage = ((collapseState.crateCollapseFraction - 0.22f) / 0.60f).coerceIn(0f, 1f)
                            alpha = 1f - stage
                        }
                ) {
                    if (crateViewMode == CrateViewMode.PLAYLISTS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allSelected = quickHub != LibraryQuickHub.IMPORTED && !showOnlyCustomPlaylists
                            val importedSelected = quickHub == LibraryQuickHub.IMPORTED && !showOnlyCustomPlaylists
                            LibraryChip(
                                label = "All (${playlists.size})",
                                selected = allSelected,
                                accent = true,
                                onClick = {
                                    showOnlyCustomPlaylists = false
                                    if (quickHub == LibraryQuickHub.IMPORTED) {
                                        onSelectQuickHub(LibraryQuickHub.NONE)
                                    }
                                }
                            )
                            if (importedPlaylistsCount > 0) {
                                LibraryChip(
                                    label = "Imported ($importedPlaylistsCount)",
                                    selected = importedSelected,
                                    accent = false,
                                    leadingIcon = ShabekiIcons.FileDownload,
                                    onClick = {
                                        showOnlyCustomPlaylists = false
                                        onSelectQuickHub(
                                            if (importedSelected) LibraryQuickHub.NONE else LibraryQuickHub.IMPORTED
                                        )
                                    }
                                )
                            }
                            if (customPlaylistsCount > 0) {
                                LibraryChip(
                                    label = "Custom ($customPlaylistsCount)",
                                    selected = showOnlyCustomPlaylists,
                                    accent = false,
                                    onClick = {
                                        val next = !showOnlyCustomPlaylists
                                        showOnlyCustomPlaylists = next
                                        if (next && quickHub == LibraryQuickHub.IMPORTED) {
                                            onSelectQuickHub(LibraryQuickHub.NONE)
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        val isFavSelected = quickHub == LibraryQuickHub.FAVORITES || crateFilter == CrateFilter.FAVORITES
                        val isOfflineSelected = quickHub == LibraryQuickHub.OFFLINE
                        val isAllSelected = quickHub == LibraryQuickHub.NONE && crateFilter == CrateFilter.ALL

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LibraryChip(
                                label = "All",
                                selected = isAllSelected,
                                accent = true,
                                onClick = {
                                    if (quickHub != LibraryQuickHub.NONE) onSelectQuickHub(LibraryQuickHub.NONE)
                                    onSelectFilter(CrateFilter.ALL)
                                }
                            )
                            LibraryChip(
                                label = "Favorites (${favoriteIds.size})",
                                selected = isFavSelected,
                                accent = false,
                                leadingIcon = if (isFavSelected) ShabekiIcons.Favorite else ShabekiIcons.FavoriteBorder,
                                onClick = {
                                    if (isFavSelected) {
                                        onSelectQuickHub(LibraryQuickHub.NONE)
                                        if (crateFilter == CrateFilter.FAVORITES) onSelectFilter(CrateFilter.ALL)
                                    } else {
                                        onSelectQuickHub(LibraryQuickHub.FAVORITES)
                                        onSelectFilter(CrateFilter.FAVORITES)
                                    }
                                }
                            )
                            LibraryChip(
                                label = "Offline (${offlineTrackIds.size})",
                                selected = isOfflineSelected,
                                accent = false,
                                leadingIcon = ShabekiIcons.DownloadDone,
                                onClick = {
                                    if (isOfflineSelected) {
                                        onSelectQuickHub(LibraryQuickHub.NONE)
                                    } else {
                                        onSelectQuickHub(LibraryQuickHub.OFFLINE)
                                        if (crateFilter != CrateFilter.ALL) onSelectFilter(CrateFilter.ALL)
                                    }
                                }
                            )
                            listOf(
                                CrateFilter.LOCAL to "Local",
                                CrateFilter.YTM to "YT Music",
                                CrateFilter.HI_RES to "Hi-Res",
                                CrateFilter.HISTORY to "History"
                            ).forEach { (filter, label) ->
                                val selected = quickHub == LibraryQuickHub.NONE && crateFilter == filter
                                LibraryChip(
                                    label = label,
                                    selected = selected,
                                    accent = false,
                                    onClick = {
                                        if (quickHub != LibraryQuickHub.NONE) onSelectQuickHub(LibraryQuickHub.NONE)
                                        onSelectFilter(if (selected) CrateFilter.ALL else filter)
                                    }
                                )
                            }
                        }
                    }

                    if (!hasAudioPermission && (crateFilter == CrateFilter.ALL || crateFilter == CrateFilter.LOCAL) && crateViewMode != CrateViewMode.PLAYLISTS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerLow)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(22.dp)
                                    .background(colors.primary)
                            )
                            Spacer(Modifier.width(10.dp))
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(ShabekiIcons.LibraryMusic, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Allow audio access for local files",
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
                                    text = "Allow",
                                    style = typo.uiMicro,
                                    color = colors.onPrimary
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }

                if (activeDrill == null) {
                    controlAndFavoritesSection(
                        Modifier.graphicsLayer {
                            val stage = ((collapseState.crateCollapseFraction - 0.36f) / 0.58f).coerceIn(0f, 1f)
                            alpha = 1f - stage
                        }
                    )
                }
            }
        }

        // Expandable Library Search Bar (stays pinned when active)
        AnimatedVisibility(visible = showLibrarySearch || librarySearchQuery.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerLowest)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ShabekiIcons.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (librarySearchQuery.isEmpty()) {
                        Text(
                            text = "Filter songs, albums, playlists…",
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
                        imageVector = ShabekiIcons.Close,
                        contentDescription = "Clear filter",
                        tint = colors.outline,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(role = Role.Button, onClickLabel = "Clear filter") { onUpdateLibraryQuery("") }
                    )
                }
            }
        }

        if (activeDrill != null) {
            controlAndFavoritesSection(Modifier)
        }

        // 5. Active Content Surface
        val pane = LibraryPane(
            mode = crateViewMode,
            opened = when (crateViewMode) {
                CrateViewMode.ARTISTS -> selectedArtistDrill
                CrateViewMode.FOLDERS -> selectedFolderDrill
                CrateViewMode.PLAYLISTS -> activePlaylistDrill?.id
                else -> null
            }
        )
        // Back closes the opened artist, folder or playlist first. One that is no longer in the library
        // shows its tab's full list, so there is nothing to close.
        val showsOpened = when (pane.mode) {
            CrateViewMode.ARTISTS -> artistGroups.any { it.name == pane.opened }
            CrateViewMode.FOLDERS -> folderGroups.any { it.name == pane.opened }
            else -> pane.opened != null
        }
        BackHandler(enabled = allowBackHandling && showsOpened) {
            selectedArtistDrill = null
            selectedFolderDrill = null
            selectedPlaylistDrill = null
        }
        SharedAxisSwap(
            targetState = pane,
            forward = rememberForward(pane.place),
            label = "libraryPane",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { shown ->
        Column(modifier = Modifier.fillMaxSize()) {
        when (shown.mode) {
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
                    onScrollableChanged = { collapseState.canContentScroll = it },
                    recentHeaderContent = if (
                        crateFilter == CrateFilter.ALL &&
                        queryTrimmed.isBlank() &&
                        historyTracks.isNotEmpty()
                    ) {
                        {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Recently played",
                                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                MusicFilmstripRow(
                                    shelfKey = "crate_recent",
                                    tracks = historyTracks.take(10),
                                    activeTrackId = activeTrackId,
                                    isPlaying = isPlaying,
                                    resolveCoverResId = resolveCoverResId,
                                    onPlay = { t -> onPlayTrack(t, historyTracks) },
                                    horizontalPadding = 16.dp,
                                    showLedge = true
                                )
                            }
                        }
                    } else {
                        null
                    },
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
                        if (onOpenAlbumDetail != null) {
                            onOpenAlbumDetail(crate)
                        } else {
                            onSelectCrate(crate.id)
                            onSelectViewMode(CrateViewMode.DECK)
                        }
                    },
                    onPlayCrate = onLoadCrateOnPlatter,
                    onClearFilter = { onUpdateLibraryQuery("") },
                    layoutMode = layoutMode,
                    onScrollableChanged = { collapseState.canContentScroll = it },
                    modifier = Modifier.weight(1f)
                )
            }

            CrateViewMode.ARTISTS -> {
                val activeArtist = artistGroups.firstOrNull { it.name == shown.opened }
                if (activeArtist != null) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (onOpenArtistProfile != null) {
                            val seed = activeArtist.tracks.firstOrNull()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerLow)
                                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClickLabel = "View artist page") {
                                        onOpenArtistProfile(activeArtist.name, seed?.artistBrowseId, seed)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "View artist page",
                                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.primary
                                )
                                Icon(
                                    imageVector = ShabekiIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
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
                            onScrollableChanged = { collapseState.canContentScroll = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    ArtistsLibraryList(
                        groups = artistGroups,
                        resolveCoverResId = resolveCoverResId,
                        onSelectArtist = { selectedArtistDrill = it.name },
                        onScrollableChanged = { collapseState.canContentScroll = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CrateViewMode.FOLDERS -> {
                val activeFolder = folderGroups.firstOrNull { it.name == shown.opened }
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
                        onScrollableChanged = { collapseState.canContentScroll = it },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    FoldersLibraryList(
                        groups = folderGroups,
                        onSelectFolder = { selectedFolderDrill = it },
                        onScrollableChanged = { collapseState.canContentScroll = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CrateViewMode.PLAYLISTS -> {
                PlaylistsLibrarySection(
                    playlists = playlists,
                    activePlaylist = playlists.firstOrNull { it.id == shown.opened },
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
                    layoutMode = layoutMode,
                    resyncingPlaylistId = resyncingPlaylistId,
                    showOnlyImported = quickHub == LibraryQuickHub.IMPORTED && !showOnlyCustomPlaylists,
                    showOnlyCustom = showOnlyCustomPlaylists,
                    sortOrder = playlistSortOrder,
                    onResyncPlaylist = onResyncPlaylist,
                    onExportPlaylistCsv = onExportPlaylistCsv,
                    onImportPlaylist = onImportPlaylist,
                    onScrollableChanged = { collapseState.canContentScroll = it },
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
                    onScrollableChanged = { collapseState.canContentScroll = it },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        }
        }
    }

    if (showCreatePlaylistDialog) {
        PlaylistEditDialog(
            title = "New Playlist",
            initialName = "",
            initialNote = "",
            confirmLabel = "Create",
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
            confirmLabel = "Save",
            playlistId = target.id,
            onDismiss = { renamePlaylistTarget = null },
            onConfirm = { name, note ->
                renamePlaylistTarget = null
                onRenamePlaylist(target.id, name, note)
            }
        )
    }
}

/**
 * A filter printed on the crate's label strip: ink, no container. The chosen filter's lamp is lit.
 * [accent] is kept for callers; the lamp is the only mark of selection now.
 */
@Composable
internal fun LibraryChip(
    label: String,
    selected: Boolean,
    accent: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val fg = if (selected) colors.onSurface else colors.onSurfaceVariant

    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LampDot(on = selected)
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = label,
            style = typo.uiMicro.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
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
        label = "Local",
        filedIn = "On this phone",
        catalogTag = "Local",
        obiPrice = "1 song",
        description = "Local album preview",
        tracks = listOf(t)
    )
    ShabekiTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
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
