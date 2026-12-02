package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LibraryMusic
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateViewMode
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.KissaHeaderIconButton
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow

private val RADIO_STATION_WASHES = listOf(
    Color(0xFF47545E),
    Color(0xFF5D6A5B),
    Color(0xFF7B4837),
    Color(0xFF6B5D4A),
    Color(0xFF4D586B),
    Color(0xFF664F5E)
)

@Composable
fun LoungeScreen(
    playback: PlaybackSnapshot,
    positionMsFlow: StateFlow<Long>,
    crates: List<AlbumCrate>,
    allTracks: List<Track>,
    logs: List<ListeningLogEntry>,
    radioStations: List<Track> = emptyList(),
    featuredHiResTracks: List<Track> = emptyList(),
    isLoadingFeaturedHiRes: Boolean = false,
    hasAudioPermission: Boolean,
    isDarkSurface: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenPlatter: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMoodSearch: (String, SearchCatalogSource) -> Unit,
    onOpenCrateSection: (CrateFilter, CrateViewMode) -> Unit,
    onOpenLogbook: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayHiResTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onPlayRadioStation: (Track) -> Unit = {},
    onPlayCrate: (AlbumCrate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val trackMap = remember(allTracks) { allTracks.associateBy { it.id } }

    val activeId = playback.currentTrack?.id
    val recentTracks = remember(logs, trackMap, allTracks, activeId) {
        val fromLogs = logs.mapNotNull { trackMap[it.trackId] }.distinctBy { it.id }
        val base = fromLogs.ifEmpty { allTracks.take(10) }
        val others = base.filter { it.id != activeId }
        others.ifEmpty { base }
    }

    val localCrates = remember(crates) {
        crates.filter { crate -> crate.tracks.any { it.sourceType == SourceType.LOCAL } }
    }
    val ytmCrates = remember(crates) {
        crates.filter { crate -> crate.tracks.any { it.sourceType == SourceType.YTM } }
    }
    val hiResCrates = remember(crates) {
        crates.filter { crate -> crate.tracks.any { it.sourceType == SourceType.ARCHIVE_ORG } }
    }
    // Group Open Hi-Res pressings by Archive concert/release so identical album artwork doesn't repeat in the carousel
    val featuredHiResReleases = remember(featuredHiResTracks) {
        featuredHiResTracks.groupBy { it.catalogNumber.ifBlank { it.album } }.values.map { group ->
            group.first() to group
        }
    }

    val idleStarterTrack = if (playback.currentTrack == null) {
        allTracks.firstOrNull() ?: radioStations.firstOrNull()
    } else null

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Editorial Header with plain subtitle (Search lives in bottom Search tab)
        item(key = "lounge_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Lounge",
                    style = typo.crateDisplay,
                    color = colors.onSurface
                )
                Text(
                    text = "Music, live radio & recent plays",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            }
        }

        // 2. Local Audio Permission Banner (when needed)
        if (!hasAudioPermission) {
            item(key = "lounge_permission") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.55f))
                        .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Connect your device crate",
                                style = typo.bodyMedium,
                                color = colors.onSurface
                            )
                            Text(
                                text = "Allow audio access to surface your local FLAC & MP3 shelves here.",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .clickable(onClick = onRequestAudioPermission)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "ALLOW",
                            style = typo.uiMicro,
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }

        // 3. First-run quick-start card ONLY when nothing is staged in MiniPlatterStrip
        if (idleStarterTrack != null) {
            item(key = "lounge_idle_starter") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .kissaTactilePress(pressedScale = 0.97f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .clickable {
                            when {
                                idleStarterTrack.isLiveStream -> onPlayRadioStation(idleStarterTrack)
                                idleStarterTrack.sourceType == SourceType.ARCHIVE_ORG -> onPlayHiResTrack(
                                    idleStarterTrack,
                                    featuredHiResTracks.ifEmpty { listOf(idleStarterTrack) }
                                )
                                else -> onPlayTrack(idleStarterTrack, allTracks.ifEmpty { listOf(idleStarterTrack) })
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(1.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        TrackCoverImage(
                            track = idleStarterTrack,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = idleStarterTrack.album,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "STAGE ON PLATTER",
                            style = typo.uiMicro,
                            color = colors.primary
                        )
                        Text(
                            text = stylizeScriptText(idleStarterTrack.title),
                            style = typo.ledgerTitle.forScript(idleStarterTrack.title),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val starterMeta = "${idleStarterTrack.artist} · ${idleStarterTrack.codecLabel}"
                        Text(
                            text = stylizeScriptText(starterMeta),
                            style = typo.body.copy(fontSize = 12.sp).forScript(starterMeta),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Start playback",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 4. Shelf: RECENTLY SPUN (Quick Horizontal Track Carousel)
        if (recentTracks.isNotEmpty()) {
            item(key = "lounge_recent_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "RECENT CUTS",
                        title = "Jump Back In",
                        actionLabel = "LOGBOOK",
                        onActionClick = onOpenLogbook
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentTracks.take(15), key = { "rec_${it.id}" }) { track ->
                            SquareTrackCard(
                                track = track,
                                isActive = track.id == playback.currentTrack?.id,
                                isPlaying = playback.isPlaying,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayTrack(track, recentTracks) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        // 5. Shelf: LOCAL PRESSINGS (when device has local music)
        if (localCrates.isNotEmpty()) {
            item(key = "lounge_local_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "FROM THIS DEVICE",
                        title = "Local Pressings",
                        actionLabel = "ALL (${localCrates.size})",
                        onActionClick = { onOpenCrateSection(CrateFilter.LOCAL, CrateViewMode.ALBUMS) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(localCrates.take(16), key = { "loc_${it.id}" }) { crate ->
                            SquareCrateCard(
                                crate = crate,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayCrate(crate) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        // 6. Shelf: LIVE LOSSLESS FLAC RADIO (Typographic station sleeves)
        if (radioStations.isNotEmpty()) {
            item(key = "lounge_radio_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "DIRECT HTTPS FLAC · LIVE",
                        title = "Lossless FLAC Radio",
                        actionLabel = "STATIONS",
                        onActionClick = { onOpenMoodSearch("", SearchCatalogSource.RADIO) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(radioStations.size, key = { idx -> "rad_${radioStations[idx].id}" }) { idx ->
                            val station = radioStations[idx]
                            RadioStationSleeveCard(
                                station = station,
                                tint = RADIO_STATION_WASHES[idx % RADIO_STATION_WASHES.size],
                                isActive = station.id == playback.currentTrack?.id,
                                isPlaying = playback.isPlaying,
                                onClick = { onPlayRadioStation(station) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        // 7. Shelf: OPEN HI-RES ARCHIVE (Grouped by release/concert)
        if (isLoadingFeaturedHiRes || featuredHiResReleases.isNotEmpty()) {
            item(key = "lounge_hires_featured_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "INTERNET ARCHIVE · 24-BIT & 16-BIT FLAC",
                        title = "Open Hi-Res Pressings",
                        actionLabel = "EXPLORE",
                        onActionClick = { onOpenMoodSearch("24bit concert", SearchCatalogSource.ARCHIVE_ORG) }
                    )
                    if (isLoadingFeaturedHiRes && featuredHiResReleases.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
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
                                text = "Scanning open 24-bit FLAC pressings...",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(featuredHiResReleases.take(12), key = { "fhr_${it.first.id}" }) { (leadTrack, releaseTracks) ->
                                SquareTrackCard(
                                    track = leadTrack.copy(title = leadTrack.album),
                                    badgeOverride = if (releaseTracks.size > 1) "${releaseTracks.size} CUTS" else leadTrack.codecLabel,
                                    isActive = releaseTracks.any { it.id == playback.currentTrack?.id },
                                    isPlaying = playback.isPlaying,
                                    resolveCoverResId = resolveCoverResId,
                                    onClick = { onPlayHiResTrack(leadTrack, releaseTracks) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Shelf: SAVED HI-RES ARCHIVE (when user bookmarked/played Archive.org FLACs)
        if (hiResCrates.isNotEmpty()) {
            val savedHiResTracks = hiResCrates.flatMap { it.tracks }
            item(key = "lounge_hires_saved_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "HI-RES CRATE",
                        title = "Saved Hi-Res FLAC",
                        actionLabel = "OPEN CRATE",
                        onActionClick = { onOpenCrateSection(CrateFilter.HI_RES, CrateViewMode.SONGS) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(savedHiResTracks.take(15), key = { "shr_${it.id}" }) { track ->
                            SquareTrackCard(
                                track = track,
                                isActive = track.id == playback.currentTrack?.id,
                                isPlaying = playback.isPlaying,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayTrack(track, savedHiResTracks) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        // 9. Shelf: SAVED YT MUSIC (when user bookmarked/played YTM tracks)
        if (ytmCrates.isNotEmpty()) {
            val savedYtmTracks = ytmCrates.flatMap { it.tracks }
            item(key = "lounge_ytm_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "STREAM ARCHIVE",
                        title = "Saved YT Music",
                        actionLabel = "OPEN CRATE",
                        onActionClick = { onOpenCrateSection(CrateFilter.YTM, CrateViewMode.SONGS) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(savedYtmTracks.take(15), key = { "lytm_${it.id}" }) { track ->
                            SquareTrackCard(
                                track = track,
                                isActive = track.id == playback.currentTrack?.id,
                                isPlaying = playback.isPlaying,
                                resolveCoverResId = resolveCoverResId,
                                onClick = { onPlayTrack(track, savedYtmTracks) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun RadioStationSleeveCard(
    station: Track,
    tint: Color,
    isActive: Boolean,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val shortTitle = station.title.substringAfter("·", station.title).trim()
    val networkLabel = station.title.substringBefore("·", "").trim().uppercase().ifBlank { "RADIO" }

    Column(
        modifier = modifier
            .width(132.dp)
            .kissaTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint)
                .then(
                    if (isActive) Modifier.border(2.dp, colors.primary, RoundedCornerShape(12.dp))
                    else Modifier
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = networkLabel,
                    style = typo.uiMicro.copy(letterSpacing = 0.25.sp),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isActive && isPlaying) {
                    AnimatedEqualizerBars(
                        isPlaying = true,
                        color = colors.primaryContainer,
                        barCount = 3,
                        modifier = Modifier.size(width = 12.dp, height = 10.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isActive) colors.primaryContainer else Color(0xFFD9E6D6))
                    )
                }
            }
            Column {
                Text(
                    text = stylizeScriptText(shortTitle, useSerif = true),
                    style = typo.editorialSubhead.copy(fontSize = 18.sp).forScript(shortTitle, useSerif = true),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "LIVE FLAC",
                    style = typo.monoMicro,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(station.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(station.title),
            color = if (isActive) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stylizeScriptText(station.artist),
            style = typo.body.copy(fontSize = 12.sp).forScript(station.artist),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LoungeShelfHeader(
    eyebrow: String,
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eyebrow,
                style = typo.uiMicro,
                color = colors.outline
            )
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = typo.editorialSubhead.copy(fontSize = 20.sp).forScript(title, useSerif = true),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionLabel,
                style = typo.uiMicro,
                color = colors.primary
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SquareTrackCard(
    track: Track,
    isActive: Boolean,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    isPlaying: Boolean = false,
    badgeOverride: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .width(132.dp)
            .kissaTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainer)
                .then(
                    if (isActive) Modifier.border(1.5.dp, colors.primary, RoundedCornerShape(12.dp))
                    else Modifier
                )
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.inverseSurface.copy(alpha = 0.84f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(
                        isPlaying = isPlaying,
                        color = colors.primaryContainer,
                        barCount = 3,
                        modifier = Modifier.size(width = 13.dp, height = 10.dp)
                    )
                }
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
                    text = badgeOverride ?: if (track.isLiveStream) "LIVE FLAC" else formatTimecode(track.durationMs),
                    style = typo.monoMicro,
                    color = colors.surfaceContainerLowest
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(track.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(track.title),
            color = if (isActive) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stylizeScriptText(track.artist),
            style = typo.body.copy(fontSize = 12.sp).forScript(track.artist),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SquareCrateCard(
    crate: AlbumCrate,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .width(132.dp)
            .kissaTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(12.dp))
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
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.inverseSurface.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${crate.tracks.size} TRK",
                    style = typo.monoMicro,
                    color = colors.surfaceContainerLowest
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(crate.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(crate.title),
            color = colors.onSurface,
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
