package com.shabeki.player.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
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
import com.shabeki.player.data.model.ArtistAlbumSummary
import com.shabeki.player.data.model.ArtistProfileState
import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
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
import com.shabeki.player.ui.components.ledgerRow
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

/**
 * Full-screen Artist Profile overlay matching Shabeki's paper-and-walnut craft.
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

    val primaryQueue = remember(state.topSongs, state.libraryTracks, state.recentReleases) {
        state.topSongs.ifEmpty { state.libraryTracks }.ifEmpty { state.recentReleases }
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

    val distinctLibraryTracks = remember(state.topSongs, state.libraryTracks) {
        if (state.libraryTracks.isEmpty()) {
            emptyList()
        } else {
            val topKeys = state.topSongs.mapTo(HashSet(state.topSongs.size)) {
                CatalogPageAggregator.trackIdentityKey(it)
            }
            state.libraryTracks.filter { CatalogPageAggregator.trackIdentityKey(it) !in topKeys }
        }
    }

    val hasOverflowActions = onToggleFavorite != null ||
        onAddTrackToPlaylist != null ||
        onPlayNext != null ||
        onAddToQueue != null ||
        onShareTrackCard != null ||
        onToggleTrackOffline != null ||
        onStartRadio != null

    val hasAnyContent = primaryQueue.isNotEmpty() || state.albums.isNotEmpty()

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
                text = "Artist",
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
            contentPadding = PaddingValues(top = 20.dp, bottom = bottomContentPadding)
        ) {
            item(key = "artist_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .border(
                                width = 0.75.dp,
                                color = colors.outlineVariant.copy(alpha = 0.65f),
                                shape = CircleShape
                            )
                    ) {
                        TrackCoverImage(
                            track = heroSeedTrack,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = state.artistName,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 480,
                            richFallback = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    val artistTitle = state.artistName.ifBlank { "Artist" }
                    Text(
                        text = stylizeScriptText(artistTitle, useSerif = true),
                        style = typo.crateDisplay.copy(
                            fontSize = 30.sp,
                            lineHeight = 36.sp
                        ).forScript(artistTitle, useSerif = true),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (statLine.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = statLine,
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShabekiKey(
                            onClick = { onPlayAll(primaryQueue) },
                            enabled = primaryQueue.isNotEmpty(),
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
                            onClick = { onShuffleAll(primaryQueue) },
                            enabled = primaryQueue.isNotEmpty(),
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

                    Spacer(Modifier.height(22.dp))
                }
            }

            if (state.isLoading && !hasAnyContent) {
                item(key = "artist_loading") {
                    Column(
                        modifier = Modifier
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
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            } else if (!hasAnyContent) {
                item(key = "artist_empty") {
                    CatalogErrorPanel(
                        message = "No songs found for this artist yet.",
                        onRetry = onRetry,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            } else {
                if (state.isLoading) {
                    item(key = "artist_updating") {
                        Row(
                            modifier = Modifier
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
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }
                }

                if (state.topSongs.isNotEmpty()) {
                    item(key = "artist_top_header") {
                        MusicShelfHeader(
                            title = "Top songs",
                            horizontalPadding = 18.dp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = state.topSongs,
                        key = { index, track -> "art_top_${index}_${track.id}" }
                    ) { index, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        val sub = listOf(
                            track.album.trim(),
                            track.yearLabel.trim()
                        ).filter { it.isNotEmpty() }.joinToString(", ")

                        Box(modifier = Modifier.padding(horizontal = 18.dp)) {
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
                                            .clip(RoundedCornerShape(3.dp))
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
                }

                if (state.albums.isNotEmpty()) {
                    item(key = "artist_albums_section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MusicShelfHeader(
                                title = "Albums",
                                horizontalPadding = 18.dp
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

                if (state.recentReleases.isNotEmpty()) {
                    item(key = "artist_recent_header") {
                        MusicShelfHeader(
                            title = "Recent releases",
                            horizontalPadding = 18.dp,
                            modifier = Modifier.padding(top = 24.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = state.recentReleases,
                        key = { index, track -> "art_rec_${index}_${track.id}" }
                    ) { _, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        Box(modifier = Modifier.padding(horizontal = 18.dp)) {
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
                                onClick = { onPlayTrack(track, state.recentReleases) },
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
                        MusicShelfHeader(
                            title = "In your library",
                            horizontalPadding = 18.dp,
                            modifier = Modifier.padding(top = 24.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = distinctLibraryTracks,
                        key = { index, track -> "art_lib_${index}_${track.id}" }
                    ) { _, track ->
                        val isActive = activeTrackId != null && track.id == activeTrackId
                        val isTrackPlaying = isActive && isPlaying
                        Box(modifier = Modifier.padding(horizontal = 18.dp)) {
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
            }
        }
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
                .clip(RoundedCornerShape(3.dp))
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
