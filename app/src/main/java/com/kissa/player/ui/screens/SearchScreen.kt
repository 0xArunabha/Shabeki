package com.kissa.player.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.HotCatalogState
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.model.BookItem
import com.kissa.player.ui.components.HotSearchBooksGroup
import com.kissa.player.ui.components.HotSearchTracksGroup
import com.kissa.player.ui.components.SearchScopeToggleBar
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript

private val MOOD_TILES = listOf(
    DiscoverCategoryTile("Late Night Jazz", "late night jazz piano trio", "NOCTURNE", Color(0xFF52606D)),
    DiscoverCategoryTile("Piano Trio", "piano trio jazz acoustic", "ACOUSTIC TRIO", Color(0xFF8A6542)),
    DiscoverCategoryTile("Ambient Sounds", "ambient soundscapes nature", "AMBIENT", Color(0xFF556B5E)),
    DiscoverCategoryTile("City Pop", "city pop retro funk", "ANALOG POP", Color(0xFF0E6C73)),
    DiscoverCategoryTile("Focus & Study", "instrumental focus study beats", "DEEP WORK", Color(0xFF5D574C)),
    DiscoverCategoryTile("Sleep & Tape", "ambient tape loops sleep", "TAPE LOOP", Color(0xFF475066)),
    DiscoverCategoryTile("Lo-Fi Chill", "chill jazz beats instrumental", "LO-FI", Color(0xFF6B7353)),
    DiscoverCategoryTile("Acoustic & Bossa", "bossa nova acoustic guitar", "BOSSA NOVA", Color(0xFF7B5046))
)

private val GENRE_TILES = listOf(
    DiscoverCategoryTile("Jazz Kissa Vibes", "70s jazz piano trio coffee shop", "KISSA ARCHIVE", Color(0xFF6E5340)),
    DiscoverCategoryTile("Cool & Modal", "modal jazz cool jazz", "MODAL", Color(0xFF4A5C6A)),
    DiscoverCategoryTile("Dub & Downtempo", "downtempo dub ambient", "DOWNTEMPO", Color(0xFF545A4A)),
    DiscoverCategoryTile("Solo Acoustic", "solo piano acoustic folk", "SOLO PRESSING", Color(0xFF715A6B)),
    DiscoverCategoryTile("Post-Rock", "post rock instrumental", "INSTRUMENTAL", Color(0xFF5F4F48)),
    DiscoverCategoryTile("Soul & Neo-Funk", "jazz fusion soul funk", "FUSION", Color(0xFF3E5A68))
)

private val ARTIST_CHIPS = listOf(
    "Jazz Piano",
    "Ambient",
    "Lo-Fi Beats",
    "City Pop",
    "Downtempo",
    "Acoustic"
)

@Composable
fun SearchScreen(
    discoverQuery: String,
    allTracks: List<Track>,
    ytmResults: List<Track>,
    isSearchingYtm: Boolean,
    activeTrackId: String?,
    isDarkSurface: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectQuickQuery: (String) -> Unit,
    onPlayLibraryTrack: (Track, List<Track>) -> Unit,
    onPlayYtmTrack: (Track) -> Unit,
    onSaveYtmTrack: (Track) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    modifier: Modifier = Modifier,
    searchSourceTab: SearchCatalogSource = SearchCatalogSource.ALL,
    archiveOrgResults: List<Track> = emptyList(),
    isSearchingArchiveOrg: Boolean = false,
    radioStations: List<Track> = emptyList(),
    radioBrowserResults: List<Track> = emptyList(),
    navidromeResults: List<Track> = emptyList(),
    isSearchingRadio: Boolean = false,
    isSearchingNavidrome: Boolean = false,
    radioSearchError: String? = null,
    navidromeError: String? = null,
    navidromeConfigured: Boolean = false,
    onSelectSourceTab: (SearchCatalogSource) -> Unit = {},
    onPlayHiResTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onSaveHiResTrack: (Track) -> Unit = {},
    onRemoveSavedHiResTrack: (String) -> Unit = {},
    onDownloadAlbum: (String, List<Track>, String) -> Unit = { _, _, _ -> },
    onPlayRadioStation: (Track) -> Unit = {},
    onOpenSourcesSettings: () -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    cachedVideoIds: Set<String> = emptySet(),
    downloadingVideoIds: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    onToggleOfflineYtm: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onShareTrackCard: (Track) -> Unit = {},
    onPlayWithVinylSides: (List<Track>) -> Unit = {},
    hotCatalog: HotCatalogState = HotCatalogState(),
    activeSearchScope: SearchScope = SearchScope.MUSIC,
    resolvingHotTrackId: String? = null,
    onSelectSearchScope: (SearchScope) -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenHotBook: (BookItem) -> Unit = {},
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val savedYtmIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.YTM }.mapTo(HashSet()) { it.id }
    }
    val savedHiResIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.ARCHIVE_ORG || it.sourceType == SourceType.NAVIDROME }
            .mapTo(HashSet()) { it.id }
    }
    val archiveAlbums = remember(archiveOrgResults) {
        archiveOrgResults.groupBy { it.folderName.ifBlank { it.catalogNumber } }.entries.toList()
    }
    val trimmed = discoverQuery.trim()
    val queryLower = trimmed.lowercase()

    val libraryMatches = remember(allTracks, queryLower) {
        if (queryLower.isBlank()) emptyList()
        else allTracks.filter {
            it.title.lowercase().contains(queryLower) ||
                it.artist.lowercase().contains(queryLower) ||
                it.album.lowercase().contains(queryLower)
        }
    }
    val filteredRadioStations = remember(radioStations, queryLower) {
        if (queryLower.isBlank()) radioStations
        else radioStations.filter {
            it.title.lowercase().contains(queryLower) ||
                it.artist.lowercase().contains(queryLower) ||
                it.album.lowercase().contains(queryLower) ||
                it.linerNote.lowercase().contains(queryLower)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        // Header with plain subtitle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Search",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
            Text(
                text = "Find songs, live radio, ebooks & audiobooks",
                style = typo.body,
                color = colors.onSurfaceVariant
            )
        }

        SearchScopeToggleBar(
            activeScope = activeSearchScope,
            onSelectScope = onSelectSearchScope
        )
        Spacer(Modifier.height(10.dp))

        // Sticky Search Pill (inspired by Mochy's prominent Search field, rendered in stoneware cardstock)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (discoverQuery.isEmpty()) {
                    Text(
                        text = when (searchSourceTab) {
                            SearchCatalogSource.RADIO -> "Search Radio Browser or live FLAC radio..."
                            SearchCatalogSource.ARCHIVE_ORG -> "Search Hi-Res 24-bit / 16-bit FLAC albums..."
                            SearchCatalogSource.YTM -> "Search YouTube Music catalog..."
                            SearchCatalogSource.NAVIDROME -> if (navidromeConfigured) "Search your Navidrome server..." else "Configure Navidrome in Settings -> Sources"
                            SearchCatalogSource.ALL -> "Search YT Music 1st, Hi-Res FLAC, or Radio..."
                        },
                        style = typo.body,
                        color = colors.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = discoverQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = typo.body.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trimmed.length >= 2) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.93f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary)
                        .clickable(onClick = onSubmitSearch)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "FIND",
                        style = typo.uiMicro,
                        color = colors.onPrimary
                    )
                }
            }
            if (discoverQuery.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = colors.outline,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onQueryChange("") }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Catalog Source Filter Tabs (All Sources | YT Music | Hi-Res Archive | FLAC Radio)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            SearchCatalogSource.entries.forEach { source ->
                val selected = source == searchSourceTab
                val tabFg by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "searchSrcFg"
                )
                Column(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.95f)
                        .clickable { onSelectSourceTab(source) }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = source.label.uppercase(),
                        style = typo.uiMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = tabFg,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.dp)
                            .background(if (selected) colors.primary else Color.Transparent)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(1.dp)
                .background(colors.outlineVariant.copy(alpha = 0.45f))
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (searchSourceTab == SearchCatalogSource.RADIO) {
                item(key = "search_radio_tab_header") {
                    Text(
                        text = "DIRECT HTTPS FLAC RADIO · LIVE CHANNELS (${filteredRadioStations.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                if (filteredRadioStations.isNotEmpty()) {
                    items(
                        items = filteredRadioStations,
                        key = { "s_rad_tab_${it.id}" }
                    ) { station ->
                        SearchRadioResultRow(
                            track = station,
                            isActive = station.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onSpin = { onPlayRadioStation(station) }
                        )
                    }
                }
                item(key = "search_rb_tab_header") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "RADIO BROWSER · WORLDWIDE DIRECTORY (${radioBrowserResults.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                when {
                    isSearchingRadio -> item(key = "search_rb_loading") {
                        SearchLoadingCard(message = "Searching Radio Browser stations...")
                    }
                    !radioSearchError.isNullOrBlank() -> item(key = "search_rb_error") {
                        SearchPromptCard(
                            message = radioSearchError,
                            actionLabel = "RETRY",
                            onAction = onSubmitSearch
                        )
                    }
                    radioBrowserResults.isEmpty() -> item(key = "search_rb_empty") {
                        SearchPromptCard(
                            message = "Search live stations worldwide (e.g. jazz, classical, ambient) or load top-voted streams.",
                            actionLabel = "LOAD STATIONS",
                            onAction = onSubmitSearch
                        )
                    }
                    else -> items(
                        items = radioBrowserResults,
                        key = { "s_rb_tab_${it.id}" }
                    ) { station ->
                        SearchRadioResultRow(
                            track = station,
                            isActive = station.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onSpin = { onPlayRadioStation(station) }
                        )
                    }
                }
            } else if (searchSourceTab == SearchCatalogSource.NAVIDROME) {
                item(key = "search_nd_tab_header") {
                    Text(
                        text = "NAVIDROME / SUBSONIC PERSONAL SERVER (${navidromeResults.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                when {
                    !navidromeConfigured -> item(key = "search_nd_unconfigured") {
                        SearchPromptCard(
                            message = "Connect your personal Navidrome / Subsonic music server in Settings -> Catalogs & Servers.",
                            actionLabel = "CONFIGURE",
                            onAction = onOpenSourcesSettings
                        )
                    }
                    isSearchingNavidrome -> item(key = "search_nd_loading") {
                        SearchLoadingCard(message = "Querying Navidrome server...")
                    }
                    !navidromeError.isNullOrBlank() -> item(key = "search_nd_error") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchPromptCard(
                                message = navidromeError,
                                actionLabel = "RETRY",
                                onAction = onSubmitSearch
                            )
                            SearchPromptCard(
                                message = "Check server URL, username, or password in Catalogs & Servers.",
                                actionLabel = "SETTINGS",
                                onAction = onOpenSourcesSettings
                            )
                        }
                    }
                    navidromeResults.isEmpty() -> item(key = "search_nd_empty") {
                        SearchPromptCard(
                            message = if (trimmed.isEmpty()) "Tap REFRESH to list newest albums from your server."
                            else "No Navidrome tracks matched \"$trimmed\".",
                            actionLabel = if (trimmed.isEmpty()) "REFRESH" else "SEARCH",
                            onAction = onSubmitSearch
                        )
                    }
                    else -> items(
                        items = navidromeResults,
                        key = { "s_nd_tab_${it.id}" }
                    ) { track ->
                        val isSaved = savedHiResIds.contains(track.id)
                        val cacheKey = track.offlineCacheKey
                        val isCached = cacheKey != null && cacheKey in cachedVideoIds
                        val isDownloading = cacheKey != null && cacheKey in downloadingVideoIds
                        SearchCatalogResultRow(
                            track = track,
                            metaLabel = buildString {
                                if (track.durationMs > 0L) {
                                    append(formatTimecode(track.durationMs))
                                    append(" · ")
                                }
                                append(track.codecLabel.ifBlank { "NAVIDROME" })
                                if (isCached) append(" · OFFLINE")
                            },
                            isSaved = isSaved,
                            isActive = track.id == activeTrackId,
                            showOfflineAction = cacheKey != null,
                            isCachedOffline = isCached,
                            isDownloadingOffline = isDownloading,
                            resolveCoverResId = resolveCoverResId,
                            onSaveToggle = {
                                if (isSaved) onRemoveSavedHiResTrack(track.id) else onSaveHiResTrack(track)
                            },
                            onOfflineToggle = { onToggleOfflineYtm(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            isFavorite = track.id in favoriteIds,
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onShareCard = { onShareTrackCard(track) },
                            onSpin = { onPlayHiResTrack(track, navidromeResults) }
                        )
                    }
                }
            } else {
                if (trimmed.isEmpty()) {
                    // Unified 4 compact Hot discovery rows (Songs, Radio, Ebooks, Audiobooks)
                    item(key = "discover_hot_songs") {
                        HotSearchTracksGroup(
                            shelf = hotCatalog.musicMainstream,
                            activeTrackId = activeTrackId,
                            resolvingHotTrackId = resolvingHotTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onPlayTrack = onPlayHotTrack,
                            onSeeAll = { onOpenHotSeeAll(hotCatalog.musicMainstream.key) }
                        )
                    }
                    item(key = "discover_hot_radio") {
                        HotSearchTracksGroup(
                            shelf = hotCatalog.musicRadio,
                            activeTrackId = activeTrackId,
                            resolvingHotTrackId = resolvingHotTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onPlayTrack = onPlayHotTrack,
                            onSeeAll = { onOpenHotSeeAll(hotCatalog.musicRadio.key) }
                        )
                    }
                    item(key = "discover_hot_ebooks") {
                        HotSearchBooksGroup(
                            shelf = hotCatalog.booksEbooks,
                            onOpenBook = onOpenHotBook,
                            onSeeAll = { onOpenHotSeeAll(hotCatalog.booksEbooks.key) }
                        )
                    }
                    item(key = "discover_hot_audiobooks") {
                        HotSearchBooksGroup(
                            shelf = hotCatalog.booksAudiobooks,
                            onOpenBook = onOpenHotBook,
                            onSeeAll = { onOpenHotSeeAll(hotCatalog.booksAudiobooks.key) }
                        )
                    }

                    // Quick artist prompts (unbordered stoneware tiles)
                    if (searchSourceTab != SearchCatalogSource.ARCHIVE_ORG) {
                        item(key = "discover_quick_hires") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainerLow)
                                    .clickable { onSelectSourceTab(SearchCatalogSource.ARCHIVE_ORG) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "HI-RES 24-BIT / 16-BIT FLAC ARCHIVE",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary
                                    )
                                    Text(
                                        text = "Switch to lossless full albums, etree concerts & classical masters",
                                        style = typo.body.copy(fontSize = 12.sp),
                                        color = colors.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "HI-RES →",
                                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                        }
                    }
                    item(key = "discover_quick_artists") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ARTIST_CHIPS.forEach { artist ->
                                val selected = trimmed.equals(artist, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) colors.primary else colors.surfaceContainer)
                                        .clickable { onSelectQuickQuery(artist) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = artist,
                                        style = typo.uiMicro.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ).forScript(artist),
                                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Empty search -> Moods & Sessions + Genres grids in Kissa ceramic palette
                    item(key = "moods_heading") {
                        Text(
                            text = "Moods & moments",
                            style = typo.editorialSubhead.copy(fontSize = 20.sp),
                            color = colors.onSurface
                        )
                    }

                    items(
                        items = MOOD_TILES.chunked(2),
                        key = { row -> row.joinToString("_") { it.title } }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { tile ->
                                CategoryMosaicCard(
                                    tile = tile,
                                    onClick = { onSelectQuickQuery(tile.query) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }

                    item(key = "genres_heading") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Genres & pressings",
                            style = typo.editorialSubhead.copy(fontSize = 20.sp),
                            color = colors.onSurface
                        )
                    }

                    items(
                        items = GENRE_TILES.chunked(2),
                        key = { row -> row.joinToString("_") { it.title } }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { tile ->
                                CategoryMosaicCard(
                                    tile = tile,
                                    onClick = { onSelectQuickQuery(tile.query) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    // Active query: YT Music 1st, Library matches, Hi-Res Archive (FLAC), Navidrome, and Radio matches
                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.YTM) {
                        item(key = "search_ytm_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (searchSourceTab == SearchCatalogSource.ALL) {
                                        "YOUTUBE MUSIC CATALOG · TOP MATCHES"
                                    } else {
                                        "YOUTUBE MUSIC CATALOG"
                                    },
                                    style = typo.uiMicro,
                                    color = colors.primary
                                )
                                if (searchSourceTab == SearchCatalogSource.ALL) {
                                    Text(
                                        text = "HI-RES FLAC →",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .kissaTactilePress(pressedScale = 0.95f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .clickable { onSelectSourceTab(SearchCatalogSource.ARCHIVE_ORG) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        when {
                            isSearchingYtm -> item(key = "search_ytm_loading") {
                                SearchLoadingCard(message = "Searching YouTube Music...")
                            }
                            ytmResults.isEmpty() -> item(key = "search_ytm_empty") {
                                SearchPromptCard(
                                    message = "Tap FIND to query InnerTube for \"$trimmed\".",
                                    actionLabel = "SEARCH",
                                    onAction = onSubmitSearch
                                )
                            }
                            else -> items(
                                items = ytmResults,
                                key = { "s_ytm_${it.id}" }
                            ) { track ->
                                val isSaved = savedYtmIds.contains(track.id)
                                val vid = track.ytmVideoId
                                val isCached = vid != null && vid in cachedVideoIds
                                val isDownloading = vid != null && vid in downloadingVideoIds
                                SearchCatalogResultRow(
                                    track = track,
                                    metaLabel = buildString {
                                        append(formatTimecode(track.durationMs))
                                        append(" · YT MUSIC")
                                        if (isCached) append(" · OFFLINE")
                                    },
                                    isSaved = isSaved,
                                    isActive = track.id == activeTrackId,
                                    showOfflineAction = true,
                                    isCachedOffline = isCached,
                                    isDownloadingOffline = isDownloading,
                                    resolveCoverResId = resolveCoverResId,
                                    onSaveToggle = {
                                        if (isSaved) onRemoveSavedYtmTrack(track.id) else onSaveYtmTrack(track)
                                    },
                                    onOfflineToggle = { onToggleOfflineYtm(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    isFavorite = track.id in favoriteIds,
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onShareCard = { onShareTrackCard(track) },
                                    onSpin = { onPlayYtmTrack(track) }
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && libraryMatches.isNotEmpty()) {
                        item(key = "search_local_header") {
                            Text(
                                text = "IN YOUR LIBRARY (${libraryMatches.size})",
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        items(
                            items = libraryMatches.take(8),
                            key = { "lib_${it.id}" }
                        ) { track ->
                            SearchLibraryRow(
                                track = track,
                                isActive = track.id == activeTrackId,
                                isFavorite = track.id in favoriteIds,
                                resolveCoverResId = resolveCoverResId,
                                onToggleFavorite = { onToggleFavorite(track.id) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onShareCard = { onShareTrackCard(track) },
                                onClick = { onPlayLibraryTrack(track, libraryMatches) }
                            )
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.ARCHIVE_ORG) {
                        item(key = "search_hires_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OPEN HI-RES ARCHIVE · ALBUMS & 24-BIT / 16-BIT FLAC",
                                    style = typo.uiMicro,
                                    color = colors.primary
                                )
                                if (searchSourceTab == SearchCatalogSource.ALL) {
                                    Text(
                                        text = "MORE HI-RES →",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .kissaTactilePress(pressedScale = 0.95f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .clickable { onSelectSourceTab(SearchCatalogSource.ARCHIVE_ORG) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        when {
                            isSearchingArchiveOrg -> item(key = "search_hires_loading") {
                                SearchLoadingCard(message = "Searching Archive.org albums & full tracklists...")
                            }
                            archiveAlbums.isEmpty() -> item(key = "search_hires_empty") {
                                SearchPromptCard(
                                    message = "Tap FIND to query Internet Archive full albums & FLAC for \"$trimmed\".",
                                    actionLabel = "SEARCH",
                                    onAction = onSubmitSearch
                                )
                            }
                            else -> itemsIndexed(
                                items = archiveAlbums,
                                key = { _, entry -> "ia_alb_${entry.key}" }
                            ) { idx, (albumKey, albumTracks) ->
                                val lead = albumTracks.first()
                                val albumTitle = lead.album.ifBlank { albumKey }
                                SearchArchiveAlbumCard(
                                    albumTitle = albumTitle,
                                    albumArtist = lead.artist,
                                    tracks = albumTracks,
                                    activeTrackId = activeTrackId,
                                    savedTrackIds = savedHiResIds,
                                    cachedKeys = cachedVideoIds,
                                    downloadingKeys = downloadingVideoIds,
                                    resolveCoverResId = resolveCoverResId,
                                    onPlayAlbum = { onPlayHiResTrack(lead, albumTracks) },
                                    onPlayTrack = { track -> onPlayHiResTrack(track, albumTracks) },
                                    onDownloadAlbum = { onDownloadAlbum("ia_$albumKey", albumTracks, albumTitle) },
                                    onSaveTrack = onSaveHiResTrack,
                                    onRemoveSavedTrack = onRemoveSavedHiResTrack,
                                    onToggleOfflineTrack = onToggleOfflineYtm,
                                    onAddToPlaylist = onAddToPlaylist,
                                    favoriteIds = favoriteIds,
                                    onToggleFavorite = onToggleFavorite,
                                    onPlayWithVinylSides = { onPlayWithVinylSides(albumTracks) },
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onShareTrackCard = onShareTrackCard,
                                    initiallyExpanded = idx == 0
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && navidromeConfigured &&
                        (navidromeResults.isNotEmpty() || !navidromeError.isNullOrBlank())
                    ) {
                        item(key = "search_nd_inline_header") {
                            Text(
                                text = "NAVIDROME SERVER (${navidromeResults.size})",
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        if (!navidromeError.isNullOrBlank()) {
                            item(key = "search_nd_inline_err") {
                                SearchPromptCard(
                                    message = navidromeError,
                                    actionLabel = "SETTINGS",
                                    onAction = onOpenSourcesSettings
                                )
                            }
                        } else {
                            items(
                                items = navidromeResults.take(8),
                                key = { "s_nd_in_${it.id}" }
                            ) { track ->
                                val isSaved = savedHiResIds.contains(track.id)
                                val cacheKey = track.offlineCacheKey
                                val isCached = cacheKey != null && cacheKey in cachedVideoIds
                                val isDownloading = cacheKey != null && cacheKey in downloadingVideoIds
                                SearchCatalogResultRow(
                                    track = track,
                                    metaLabel = "${track.codecLabel} · NAVIDROME${if (isCached) " · OFFLINE" else ""}",
                                    isSaved = isSaved,
                                    isActive = track.id == activeTrackId,
                                    showOfflineAction = cacheKey != null,
                                    isCachedOffline = isCached,
                                    isDownloadingOffline = isDownloading,
                                    resolveCoverResId = resolveCoverResId,
                                    onSaveToggle = {
                                        if (isSaved) onRemoveSavedHiResTrack(track.id) else onSaveHiResTrack(track)
                                    },
                                    onOfflineToggle = { onToggleOfflineYtm(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    isFavorite = track.id in favoriteIds,
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onShareCard = { onShareTrackCard(track) },
                                    onSpin = { onPlayHiResTrack(track, navidromeResults) }
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && (filteredRadioStations.isNotEmpty() || radioBrowserResults.isNotEmpty())) {
                        item(key = "search_radio_inline_header") {
                            Text(
                                text = "RADIO BROWSER & FLAC RADIO (${filteredRadioStations.size + radioBrowserResults.size})",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
                        }
                        items(
                            items = (filteredRadioStations + radioBrowserResults).take(6),
                            key = { "s_rad_in_${it.id}" }
                        ) { station ->
                            SearchRadioResultRow(
                                track = station,
                                isActive = station.id == activeTrackId,
                                resolveCoverResId = resolveCoverResId,
                                onSpin = { onPlayRadioStation(station) }
                            )
                        }
                    }

                }
            }
        }
    }
}
