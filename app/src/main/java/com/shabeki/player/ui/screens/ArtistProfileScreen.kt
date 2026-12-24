package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.shabeki.player.data.model.ArtistAlbumSummary
import com.shabeki.player.data.model.ArtistProfileState
import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.model.RelatedArtistSummary
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.ENTRANCE_LAST_ORDER
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiHeaderIconButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.ShabekiTrackOverflowMenu
import com.shabeki.player.ui.components.ShelfLedge
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.formatTimecode
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.ledgerRow
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.stableRowKeys
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

private const val COLLAPSED_TOP_SONGS_LIMIT = 5
private val PortraitFrameShape = RoundedCornerShape(6.dp)
private val PortraitInnerShape = RoundedCornerShape(4.dp)

/**
 * Full-screen Artist Profile overlay matching Shabeki's quiet ceramic & paper craft.
 */
@Composable
fun ArtistProfileScreen(
    state: ArtistProfileState,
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
    onOpenAlbum: (ArtistAlbumSummary) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenArtist: ((RelatedArtistSummary) -> Unit)? = null,
    onToggleFavorite: ((String) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onToggleTrackOffline: ((Track) -> Unit)? = null,
    onShareTrackCard: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    bottomContentPadding: Dp = 32.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val listState = rememberLazyListState()
    var topSongsExpanded by remember(state.key) { mutableStateOf(false) }

    val showCollapsedTitle by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 340
        }
    }

    val artistTitle = state.artistName.ifBlank { "Artist" }

    val primaryQueue = remember(state.topSongs, state.libraryTracks, state.recentReleases) {
        state.topSongs.ifEmpty { state.libraryTracks }.ifEmpty { state.recentReleases }
    }

    val radioSeedTrack = remember(primaryQueue) {
        primaryQueue.firstOrNull { !it.isLiveStream && it.sourceType != SourceType.AUDIOBOOK }
    }

    val heroSeedTrack = remember(
        state.key,
        state.artistName,
        state.artworkUri,
        state.localCoverRes,
        state.topSongs,
        state.libraryTracks,
        state.recentReleases
    ) {
        val seed = state.libraryTracks.firstOrNull {
            !it.artworkUri.isNullOrBlank() || !it.localCoverRes.isNullOrBlank() || it.sourceType == SourceType.LOCAL
        } ?: state.topSongs.firstOrNull() ?: state.recentReleases.firstOrNull()

        if (!state.artworkUri.isNullOrBlank() || !state.localCoverRes.isNullOrBlank()) {
            Track(
                id = state.key,
                title = state.artistName,
                artist = state.artistName,
                album = "",
                catalogNumber = "",
                sideCode = "",
                durationMs = 0L,
                sourceType = SourceType.YTM,
                mediaUri = "",
                artworkUri = state.artworkUri ?: seed?.artworkUri,
                localCoverRes = state.localCoverRes ?: seed?.localCoverRes
            )
        } else if (seed != null) {
            seed
        } else {
            Track(
                id = state.key,
                title = state.artistName,
                artist = state.artistName,
                album = "",
                catalogNumber = "",
                sideCode = "",
                durationMs = 0L,
                sourceType = SourceType.YTM,
                mediaUri = ""
            )
        }
    }

    val statLine = remember(state.libraryTracks.size, state.historyPlayCount) {
        formatArtistStatLine(
            libraryCount = state.libraryTracks.size,
            playCount = state.historyPlayCount
        )
    }

    val catalogSummaryLine = remember(state.albums.size, state.singles.size, state.topSongs.size, state.libraryTracks.size) {
        buildList {
            if (state.albums.isNotEmpty()) {
                add("${state.albums.size} ${if (state.albums.size == 1) "ALBUM" else "ALBUMS"}")
            }
            if (state.singles.isNotEmpty()) {
                add("${state.singles.size} ${if (state.singles.size == 1) "SINGLE" else "SINGLES"}")
            }
            val songCount = maxOf(state.topSongs.size, state.libraryTracks.size)
            if (songCount > 0) {
                add("$songCount ${if (songCount == 1) "TRACK" else "TRACKS"}")
            }
        }.joinToString("  ·  ")
    }

    val topSongKeys = remember(state.topSongs) {
        state.topSongs.mapTo(HashSet(state.topSongs.size)) {
            CatalogPageAggregator.trackIdentityKey(it)
        }
    }

    val distinctRecentReleases = remember(state.recentReleases, topSongKeys) {
        if (state.recentReleases.isEmpty()) {
            emptyList()
        } else {
            state.recentReleases.filter { CatalogPageAggregator.trackIdentityKey(it) !in topSongKeys }
        }
    }

    val distinctLibraryTracks = remember(state.libraryTracks, topSongKeys) {
        if (state.libraryTracks.isEmpty()) {
            emptyList()
        } else {
            state.libraryTracks.filter { CatalogPageAggregator.trackIdentityKey(it) !in topSongKeys }
        }
    }

    val canExpandTopSongs = state.topSongs.size > COLLAPSED_TOP_SONGS_LIMIT
    val visibleTopSongs = remember(state.topSongs, topSongsExpanded, canExpandTopSongs) {
        if (topSongsExpanded || !canExpandTopSongs) {
            state.topSongs
        } else {
            state.topSongs.take(COLLAPSED_TOP_SONGS_LIMIT)
        }
    }
    val entrance = rememberPageEntrance()
    val topSongRowKeys = remember(visibleTopSongs) { stableRowKeys("art_top_", visibleTopSongs.map { it.id }) }
    val recentRowKeys = remember(distinctRecentReleases) {
        stableRowKeys("art_rec_", distinctRecentReleases.map { it.id })
    }
    val libraryRowKeys = remember(distinctLibraryTracks) {
        stableRowKeys("art_lib_", distinctLibraryTracks.map { it.id })
    }

    val hasOverflowActions = onToggleFavorite != null ||
        onAddTrackToPlaylist != null ||
        onPlayNext != null ||
        onAddToQueue != null ||
        onShareTrackCard != null ||
        onToggleTrackOffline != null ||
        onStartRadio != null

    val hasAnyContent = primaryQueue.isNotEmpty() ||
        state.albums.isNotEmpty() ||
        state.singles.isNotEmpty() ||
        state.relatedArtists.isNotEmpty()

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

            AnimatedContent(
                targetState = showCollapsedTitle,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                modifier = Modifier.weight(1f),
                label = "artist_topbar_title"
            ) { collapsed ->
                if (collapsed) {
                    Text(
                        text = stylizeScriptText(artistTitle, useSerif = true),
                        style = typo.editorialSubhead.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Medium
                        ).forScript(artistTitle, useSerif = true),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "ARTIST",
                        style = typo.monoMicro,
                        color = colors.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AnimatedVisibility(
                visible = showCollapsedTitle && primaryQueue.isNotEmpty(),
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                ShabekiHeaderIconButton(
                    icon = ShabekiIcons.PlayArrow,
                    contentDescription = "Play $artistTitle",
                    tint = colors.primary,
                    onClick = { onPlayAll(primaryQueue) }
                )
            }
        }
        ShabekiLedgerDivider()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 18.dp, bottom = bottomContentPadding)
        ) {
            item(key = "artist_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Milled editorial portrait sleeve (no circular crop per Shabeki craft rules)
                    Box(
                        modifier = Modifier
                            .pageEntrance(entrance, 0)
                            .size(156.dp)
                            .shadow(10.dp, PortraitFrameShape)
                            .clip(PortraitFrameShape)
                            .background(colors.surfaceContainerLow)
                            .border(
                                width = 1.dp,
                                color = colors.outlineVariant.copy(alpha = 0.72f),
                                shape = PortraitFrameShape
                            )
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(PortraitInnerShape)
                                .background(colors.surfaceContainerHigh)
                                .border(
                                    width = 0.5.dp,
                                    color = colors.outlineVariant.copy(alpha = 0.4f),
                                    shape = PortraitInnerShape
                                )
                        ) {
                            TrackCoverImage(
                                track = heroSeedTrack,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = state.artistName,
                                contentScale = ContentScale.Crop,
                                targetSizePx = 520,
                                richFallback = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    if (catalogSummaryLine.isNotBlank()) {
                        Text(
                            text = catalogSummaryLine,
                            style = typo.monoMicro,
                            color = colors.outline,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.pageEntrance(entrance, 1)
                        )
                        Spacer(Modifier.height(4.dp))
                    }

                    Text(
                        text = stylizeScriptText(artistTitle, useSerif = true),
                        style = typo.crateDisplay.copy(
                            fontSize = 30.sp,
                            lineHeight = 36.sp
                        ).forScript(artistTitle, useSerif = true),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.pageEntrance(entrance, 1)
                    )

                    val heroSubLine = remember(state.subscriberText, statLine) {
                        listOfNotNull(
                            state.subscriberText?.takeIf { it.isNotBlank() },
                            statLine.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                    }
                    if (heroSubLine.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = heroSubLine,
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.pageEntrance(entrance, 2)
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    val showRadioButton = onStartRadio != null
                    val keyPadding = if (showRadioButton) {
                        PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    } else {
                        KeyDefaults.ContentPadding
                    }

                    Row(
                        modifier = Modifier
                            .pageEntrance(entrance, 3)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShabekiKey(
                            onClick = { onPlayAll(primaryQueue) },
                            enabled = primaryQueue.isNotEmpty(),
                            finish = KeyFinish.Ivory,
                            contentPadding = keyPadding,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(text = "Play", maxLines = 1)
                        }
                        ShabekiKey(
                            onClick = { onShuffleAll(primaryQueue) },
                            enabled = primaryQueue.isNotEmpty(),
                            finish = KeyFinish.Cap,
                            contentPadding = keyPadding,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(text = "Shuffle", maxLines = 1)
                        }
                        if (showRadioButton) {
                            ShabekiKey(
                                onClick = { radioSeedTrack?.let { onStartRadio?.invoke(it) } },
                                enabled = radioSeedTrack != null,
                                finish = KeyFinish.Cap,
                                contentPadding = keyPadding,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.Radio,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(text = "Radio", maxLines = 1)
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    ShabekiLedgerDivider()
                    Spacer(Modifier.height(18.dp))
                }
            }

            if (state.isLoading && !hasAnyContent) {
                item(key = "artist_loading") {
                    Column(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 4)
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShabekiBusy(
                            color = colors.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Loading artist…",
                            style = typo.body,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            } else if (state.errorMessage != null && !hasAnyContent) {
                item(key = "artist_error") {
                    CatalogErrorPanel(
                        message = state.errorMessage,
                        onRetry = onRetry,
                        modifier = glidingRow().padding(horizontal = 18.dp)
                    )
                }
            } else if (!hasAnyContent) {
                item(key = "artist_empty") {
                    CatalogErrorPanel(
                        message = "No songs found for this artist yet.",
                        onRetry = onRetry,
                        modifier = glidingRow().padding(horizontal = 18.dp)
                    )
                }
            } else {
                if (state.isLoading) {
                    item(key = "artist_updating") {
                        Row(
                            modifier = glidingRow()
                                .pageEntrance(entrance, 4)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShabekiBusy(
                                color = colors.primary,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Updating…",
                                style = typo.body.copy(fontSize = 12.5.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }

                if (state.errorMessage != null) {
                    item(key = "artist_error_inline") {
                        CatalogInlineRetryBanner(
                            message = state.errorMessage,
                            onRetry = onRetry,
                            modifier = glidingRow().padding(horizontal = 18.dp)
                        )
                    }
                }

                if (visibleTopSongs.isNotEmpty()) {
                    item(key = "artist_top_header") {
                        ArtistSectionHeader(
                            title = "Top songs",
                            count = state.topSongs.size,
                            modifier = glidingRow()
                                .pageEntrance(entrance, 4)
                                .padding(top = 2.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = visibleTopSongs,
                        key = { index, _ -> topSongRowKeys[index] }
                    ) { index, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        val sub = listOf(
                            track.album.trim(),
                            track.yearLabel.trim()
                        ).filter { it.isNotEmpty() }.distinct().joinToString(", ")

                        Box(
                            modifier = glidingRow()
                                .pageEntrance(entrance, 5 + index)
                                .padding(horizontal = 18.dp)
                        ) {
                            CatalogNumberedSongRow(
                                index = index,
                                track = track,
                                subtitle = sub,
                                isActive = isActive,
                                isTrackPlaying = isTrackPlaying,
                                isFavorite = track.id in favoriteIds,
                                offlineActionLabel = trackOfflineActionLabel(
                                    track = track,
                                    cachedVideoIds = cachedVideoIds,
                                    downloadingVideoIds = downloadingVideoIds
                                ),
                                showOverflow = hasOverflowActions,
                                onClick = { onPlayTrack(track, state.topSongs) },
                                onToggleFavorite = onToggleFavorite?.let { cb -> { cb(track.id) } },
                                onAddToPlaylist = onAddTrackToPlaylist?.let { cb -> { cb(track) } },
                                onPlayNext = onPlayNext?.let { cb -> { cb(track) } },
                                onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                onToggleOffline = onToggleTrackOffline?.takeIf { track.offlineCacheKey != null }
                                    ?.let { cb -> { cb(track) } },
                                onShareCard = onShareTrackCard?.let { cb -> { cb(track) } },
                                onStartRadio = onStartRadio?.let { cb -> { cb(track) } },
                                leadingCover = {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.surfaceContainerHigh)
                                    ) {
                                        TrackCoverImage(
                                            track = track,
                                            resolveCoverResId = resolveCoverResId,
                                            contentDescription = track.album.ifBlank { track.title },
                                            contentScale = ContentScale.Crop,
                                            targetSizePx = 160,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            )
                        }
                    }

                    if (canExpandTopSongs) {
                        item(key = "artist_top_expand") {
                            ArtistExpandSongsToggle(
                                expanded = topSongsExpanded,
                                totalCount = state.topSongs.size,
                                onToggle = { topSongsExpanded = !topSongsExpanded },
                                modifier = glidingRow()
                                    .pageEntrance(entrance, ENTRANCE_LAST_ORDER)
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (state.albums.isNotEmpty()) {
                    item(key = "artist_albums_section") {
                        Column(
                            modifier = glidingRow()
                                .pageEntrance(entrance, ENTRANCE_LAST_ORDER)
                                .fillMaxWidth()
                                .padding(top = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtistSectionHeader(
                                title = "Albums",
                                count = state.albums.size
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(
                                    items = state.albums,
                                    key = { index, album -> "art_alb_${index}_${album.id}" }
                                ) { _, album ->
                                    ArtistAlbumCard(
                                        album = album,
                                        resolveCoverResId = resolveCoverResId,
                                        onClick = { onOpenAlbum(album) }
                                    )
                                }
                            }
                            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                                ShelfLedge(height = 4.dp)
                            }
                        }
                    }
                }

                if (state.singles.isNotEmpty()) {
                    item(key = "artist_singles_section") {
                        Column(
                            modifier = glidingRow()
                                .pageEntrance(entrance, ENTRANCE_LAST_ORDER)
                                .fillMaxWidth()
                                .padding(top = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtistSectionHeader(
                                title = "Singles & EPs",
                                count = state.singles.size
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(
                                    items = state.singles,
                                    key = { index, single -> "art_sng_${index}_${single.id}" }
                                ) { _, single ->
                                    ArtistAlbumCard(
                                        album = single,
                                        resolveCoverResId = resolveCoverResId,
                                        onClick = { onOpenAlbum(single) }
                                    )
                                }
                            }
                            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                                ShelfLedge(height = 4.dp)
                            }
                        }
                    }
                }

                if (distinctRecentReleases.isNotEmpty()) {
                    item(key = "artist_recent_header") {
                        ArtistSectionHeader(
                            title = "Recent releases",
                            count = distinctRecentReleases.size,
                            modifier = glidingRow().padding(top = 24.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = distinctRecentReleases,
                        key = { index, _ -> recentRowKeys[index] }
                    ) { _, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        Box(modifier = glidingRow().padding(horizontal = 18.dp)) {
                            ArtistCompactSongRow(
                                track = track,
                                isActive = isActive,
                                isTrackPlaying = isTrackPlaying,
                                isFavorite = track.id in favoriteIds,
                                offlineActionLabel = trackOfflineActionLabel(
                                    track = track,
                                    cachedVideoIds = cachedVideoIds,
                                    downloadingVideoIds = downloadingVideoIds
                                ),
                                showOverflow = hasOverflowActions,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayTrack(track, distinctRecentReleases) },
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

                if (distinctLibraryTracks.isNotEmpty()) {
                    item(key = "artist_library_header") {
                        ArtistSectionHeader(
                            title = "In your library",
                            count = distinctLibraryTracks.size,
                            modifier = glidingRow().padding(top = 24.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = distinctLibraryTracks,
                        key = { index, _ -> libraryRowKeys[index] }
                    ) { _, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        Box(modifier = glidingRow().padding(horizontal = 18.dp)) {
                            ArtistCompactSongRow(
                                track = track,
                                isActive = isActive,
                                isTrackPlaying = isTrackPlaying,
                                isFavorite = track.id in favoriteIds,
                                offlineActionLabel = trackOfflineActionLabel(
                                    track = track,
                                    cachedVideoIds = cachedVideoIds,
                                    downloadingVideoIds = downloadingVideoIds
                                ),
                                showOverflow = hasOverflowActions,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayTrack(track, distinctLibraryTracks) },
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

                if (state.relatedArtists.isNotEmpty() && onOpenArtist != null) {
                    item(key = "artist_related_section") {
                        Column(
                            modifier = glidingRow()
                                .pageEntrance(entrance, ENTRANCE_LAST_ORDER)
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtistSectionHeader(
                                title = "Related artists",
                                count = state.relatedArtists.size
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(
                                    items = state.relatedArtists,
                                    key = { index, related -> "art_rel_${index}_${related.browseId}" }
                                ) { _, related ->
                                    RelatedArtistCard(
                                        artist = related,
                                        resolveCoverResId = resolveCoverResId,
                                        onClick = { onOpenArtist(related) }
                                    )
                                }
                            }
                            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                                ShelfLedge(height = 4.dp)
                            }
                        }
                    }
                }

                val bioText = state.description?.trim().orEmpty()
                if (bioText.isNotEmpty()) {
                    item(key = "artist_bio_section") {
                        ArtistBioCard(
                            artistKey = state.key,
                            bio = bioText,
                            modifier = glidingRow()
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, top = 26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistBioCard(
    artistKey: String,
    bio: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var expanded by remember(artistKey) { mutableStateOf(false) }
    var hasOverflow by remember(artistKey, bio) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerLow)
            .border(
                width = 0.75.dp,
                color = colors.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "LINER NOTES",
            style = typo.monoMicro,
            color = colors.outline,
            maxLines = 1
        )
        Text(
            text = stylizeScriptText(bio),
            style = typo.body.copy(fontSize = 13.5.sp, lineHeight = 20.sp).forScript(bio),
            color = colors.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded && result.hasVisualOverflow) {
                    hasOverflow = true
                }
            }
        )
        if (hasOverflow || expanded) {
            val toggleLabel = if (expanded) "Show less" else "Read more"
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(role = Role.Button, onClickLabel = toggleLabel) {
                        expanded = !expanded
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = toggleLabel,
                    style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = colors.primary
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = if (expanded) ShabekiIcons.ExpandLess else ShabekiIcons.ExpandMore,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun RelatedArtistCard(
    artist: RelatedArtistSummary,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val coverSeed = remember(artist.browseId, artist.name, artist.artworkUri) {
        Track(
            id = "rel_${artist.browseId}",
            title = artist.name,
            artist = artist.name,
            album = "",
            catalogNumber = "",
            sideCode = "",
            durationMs = 0L,
            sourceType = SourceType.YTM,
            mediaUri = "",
            artworkUri = artist.artworkUri,
            artistBrowseId = artist.browseId
        )
    }

    Column(
        modifier = Modifier
            .width(120.dp)
            .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
            .clickable(
                role = Role.Button,
                onClickLabel = "Open ${artist.name}",
                onClick = onClick
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(PortraitFrameShape)
                .background(colors.surfaceContainerLow)
                .border(
                    width = 0.75.dp,
                    color = colors.outlineVariant.copy(alpha = 0.65f),
                    shape = PortraitFrameShape
                )
                .padding(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(PortraitInnerShape)
                    .background(colors.surfaceContainerHigh)
            ) {
                TrackCoverImage(
                    track = coverSeed,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    targetSizePx = 320,
                    richFallback = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Text(
            text = stylizeScriptText(artist.name, useSerif = true),
            style = typo.editorialSubhead.copy(
                fontFamily = NewsreaderFamily,
                fontSize = 14.5.sp,
                lineHeight = 18.sp
            ).forScript(artist.name, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (artist.subscriberText.isNotBlank()) {
            Text(
                text = artist.subscriberText,
                style = typo.body.copy(fontSize = 11.5.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
private fun ArtistSectionHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = stylizeScriptText(title, useSerif = true),
            style = typo.trackHeadline.copy(
                fontFamily = NewsreaderFamily,
                fontSize = 21.sp,
                lineHeight = 26.sp
            ).forScript(title, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = count.toString(),
            style = typo.monoMicro,
            color = colors.outline,
            maxLines = 1
        )
    }
}

@Composable
private fun ArtistExpandSongsToggle(
    expanded: Boolean,
    totalCount: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val label = if (expanded) "Show fewer" else "Show all $totalCount songs"

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerLow)
            .border(
                width = 0.75.dp,
                color = colors.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(6.dp)
            )
            .shabekiTactilePress(pressedScale = 0.985f)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = colors.primary,
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) ShabekiIcons.ExpandLess else ShabekiIcons.ExpandMore,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ArtistAlbumCard(
    album: ArtistAlbumSummary,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val coverSeed = remember(album.id, album.seedTrack, album.artworkUri, album.localCoverRes) {
        album.seedTrack.copy(
            artworkUri = album.artworkUri ?: album.seedTrack.artworkUri,
            localCoverRes = album.localCoverRes ?: album.seedTrack.localCoverRes
        )
    }
    val subLine = remember(album.yearLabel, album.trackCount) {
        buildList {
            album.yearLabel.trim().takeIf { it.isNotEmpty() }?.let(::add)
            if (album.trackCount > 0) add(catalogSongCountLabel(album.trackCount))
        }.joinToString(", ")
    }

    Column(
        modifier = Modifier
            .width(138.dp)
            .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
            .clickable(
                role = Role.Button,
                onClickLabel = "Open ${album.title}",
                onClick = onClick
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(138.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceContainerHigh)
                .border(
                    width = 0.75.dp,
                    color = colors.outlineVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(4.dp)
                )
        ) {
            TrackCoverImage(
                track = coverSeed,
                resolveCoverResId = resolveCoverResId,
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                targetSizePx = 380,
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            text = stylizeScriptText(album.title, useSerif = true),
            style = typo.editorialSubhead.copy(
                fontFamily = NewsreaderFamily,
                fontSize = 15.sp,
                lineHeight = 19.sp
            ).forScript(album.title, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subLine.isNotBlank()) {
            Text(
                text = subLine,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ArtistCompactSongRow(
    track: Track,
    isActive: Boolean,
    isTrackPlaying: Boolean,
    isFavorite: Boolean,
    offlineActionLabel: String?,
    showOverflow: Boolean,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onToggleOffline: (() -> Unit)?,
    onShareCard: (() -> Unit)?,
    onStartRadio: (() -> Unit)?
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val subtitle = remember(track.album, track.yearLabel) {
        listOf(track.album.trim(), track.yearLabel.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shabekiTactilePress(pressedScale = 0.985f)
            .ledgerRow(colors, lit = isActive)
            .clickable(role = Role.Button, onClickLabel = "Play ${track.title}", onClick = onClick)
            .padding(
                start = 2.dp,
                end = if (showOverflow) 0.dp else 4.dp,
                top = 9.dp,
                bottom = 9.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceContainerHigh)
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track.album.ifBlank { track.title },
                contentScale = ContentScale.Crop,
                targetSizePx = 160,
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
                        isPlaying = isTrackPlaying,
                        color = colors.primaryContainer,
                        barCount = 3,
                        modifier = Modifier.size(width = 15.dp, height = 13.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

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

internal fun formatArtistStatLine(libraryCount: Int, playCount: Int): String =
    buildList {
        if (libraryCount > 0) {
            add("$libraryCount ${if (libraryCount == 1) "song" else "songs"} in your library")
        }
        if (playCount > 0) {
            add("$playCount ${if (playCount == 1) "play" else "plays"}")
        }
    }.joinToString(", ")
