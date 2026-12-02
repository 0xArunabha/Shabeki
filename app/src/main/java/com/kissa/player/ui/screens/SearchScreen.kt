package com.kissa.player.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.KissaOfflineActionButton
import com.kissa.player.ui.components.KissaTrackOverflowMenu
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

private data class DiscoverCategoryTile(
    val title: String,
    val query: String,
    val tag: String,
    val tint: Color
)

private val MOOD_TILES = listOf(
    DiscoverCategoryTile("Late Night Jazz", "late night jazz piano trio", "NOCTURNE", Color(0xFF52606D)),
    DiscoverCategoryTile("Piano Trio", "piano trio jazz acoustic", "ACOUSTIC TRIO", Color(0xFF8A6542)),
    DiscoverCategoryTile("Ambient Sounds", "ambient soundscapes nature", "AMBIENT", Color(0xFF556B5E)),
    DiscoverCategoryTile("City Pop", "city pop retro funk", "ANALOG POP", Color(0xFFA43C21)),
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
    DiscoverCategoryTile("Soul & Neo-Funk", "jazz fusion soul funk", "FUSION", Color(0xFF844631))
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
    searchSourceTab: SearchCatalogSource = SearchCatalogSource.ALL,
    archiveOrgResults: List<Track> = emptyList(),
    isSearchingArchiveOrg: Boolean = false,
    radioStations: List<Track> = emptyList(),
    activeTrackId: String?,
    isDarkSurface: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectQuickQuery: (String) -> Unit,
    onSelectSourceTab: (SearchCatalogSource) -> Unit = {},
    onPlayLibraryTrack: (Track, List<Track>) -> Unit,
    onPlayYtmTrack: (Track) -> Unit,
    onSaveYtmTrack: (Track) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    onPlayHiResTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onSaveHiResTrack: (Track) -> Unit = {},
    onRemoveSavedHiResTrack: (String) -> Unit = {},
    onPlayRadioStation: (Track) -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    cachedVideoIds: Set<String> = emptySet(),
    downloadingVideoIds: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    onToggleOfflineYtm: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val savedYtmIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.YTM }.mapTo(HashSet()) { it.id }
    }
    val savedHiResIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.ARCHIVE_ORG }.mapTo(HashSet()) { it.id }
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
                text = "Find songs, albums & live lossless radio",
                style = typo.body,
                color = colors.onSurfaceVariant
            )
        }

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
                            SearchCatalogSource.RADIO -> "Filter live FLAC radio stations..."
                            SearchCatalogSource.ARCHIVE_ORG -> "Search 24-bit & 16-bit FLAC on Archive.org..."
                            SearchCatalogSource.YTM -> "Search YouTube Music catalog..."
                            SearchCatalogSource.ALL -> "Search YT Music, 24-bit Archive FLAC, or Radio..."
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

        // Catalog Source Filter Row (All Sources | YT Music | Hi-Res Archive | FLAC Radio)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            SearchCatalogSource.entries.forEach { source ->
                val selected = source == searchSourceTab
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                            CircleShape
                        )
                        .clickable { onSelectSourceTab(source) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = source.label.uppercase(),
                        style = typo.uiMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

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
                if (filteredRadioStations.isEmpty()) {
                    item(key = "search_radio_empty") {
                        SearchPromptCard(
                            message = "No radio stations match \"$trimmed\". Clear the filter to show all channels.",
                            actionLabel = "CLEAR",
                            onAction = { onQueryChange("") }
                        )
                    }
                } else {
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
            } else {
                if (trimmed.isEmpty()) {
                    // Quick artist pills
                    item(key = "discover_quick_artists") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            ARTIST_CHIPS.forEach { artist ->
                                val selected = trimmed.equals(artist, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                                        .border(
                                            1.dp,
                                            if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                                            CircleShape
                                        )
                                        .clickable { onSelectQuickQuery(artist) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = artist,
                                        style = typo.uiMicro.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ).forScript(artist),
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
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
                    // Active query: Library matches, Archive.org 24-bit FLAC, YT Music, and Radio matches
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
                                onClick = { onPlayLibraryTrack(track, libraryMatches) }
                            )
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.ARCHIVE_ORG) {
                        item(key = "search_hires_header") {
                            Text(
                                text = "OPEN HI-RES ARCHIVE · 24-BIT & 16-BIT FLAC",
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        when {
                            isSearchingArchiveOrg -> item(key = "search_hires_loading") {
                                SearchLoadingCard(message = "Searching Archive.org lossless FLAC pressings...")
                            }
                            archiveOrgResults.isEmpty() -> item(key = "search_hires_empty") {
                                SearchPromptCard(
                                    message = "Tap FIND to query Internet Archive 24-bit/16-bit FLAC for \"$trimmed\".",
                                    actionLabel = "SEARCH",
                                    onAction = onSubmitSearch
                                )
                            }
                            else -> items(
                                items = archiveOrgResults,
                                key = { "s_hr_${it.id}" }
                            ) { track ->
                                val isSaved = savedHiResIds.contains(track.id)
                                SearchCatalogResultRow(
                                    track = track,
                                    metaLabel = buildString {
                                        if (track.durationMs > 0L) {
                                            append(formatTimecode(track.durationMs))
                                            append(" · ")
                                        }
                                        append(track.codecLabel.ifBlank { "HI-RES FLAC" })
                                    },
                                    isSaved = isSaved,
                                    isActive = track.id == activeTrackId,
                                    showOfflineAction = false,
                                    isCachedOffline = false,
                                    isDownloadingOffline = false,
                                    resolveCoverResId = resolveCoverResId,
                                    onSaveToggle = {
                                        if (isSaved) onRemoveSavedHiResTrack(track.id) else onSaveHiResTrack(track)
                                    },
                                    onOfflineToggle = {},
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onSpin = { onPlayHiResTrack(track, archiveOrgResults) }
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && filteredRadioStations.isNotEmpty()) {
                        item(key = "search_radio_inline_header") {
                            Text(
                                text = "LOSSLESS FLAC RADIO (${filteredRadioStations.size})",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
                        }
                        items(
                            items = filteredRadioStations.take(4),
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

                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.YTM) {
                        item(key = "search_ytm_header") {
                            Text(
                                text = "YOUTUBE MUSIC CATALOG",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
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
                                    onSpin = { onPlayYtmTrack(track) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryMosaicCard(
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
private fun SearchLibraryRow(
    track: Track,
    isActive: Boolean,
    isFavorite: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClick: () -> Unit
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
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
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
            Text(
                text = if (track.isLiveStream) "LIVE FLAC" else formatTimecode(track.durationMs),
                style = typo.monoMicro,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.width(2.dp))
            KissaTrackOverflowMenu(
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist
            )
        }
        KissaLedgerDivider()
    }
}

@Composable
private fun SearchLoadingCard(message: String) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            color = colors.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = message,
            style = typo.body,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun SearchPromptCard(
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
private fun SearchRadioResultRow(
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
            Text(
                text = "LIVE · FLAC",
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
                    .clickable(onClick = onSpin),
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
private fun SearchCatalogResultRow(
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
                            imageVector = Icons.Rounded.GraphicEq,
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
                isFavorite = false,
                onAddToPlaylist = onAddToPlaylist,
                isSavedToCrate = isSaved,
                onToggleSaveToCrate = onSaveToggle,
                offlineActionLabel = if (showOfflineAction) {
                    when {
                        isDownloadingOffline -> "Stop download"
                        isCachedOffline -> "Remove offline file"
                        else -> "Download offline"
                    }
                } else null,
                onToggleOffline = if (showOfflineAction) onOfflineToggle else null
            )
        }
        KissaLedgerDivider()
    }
}
