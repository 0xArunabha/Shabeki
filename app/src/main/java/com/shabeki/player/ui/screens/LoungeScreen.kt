package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.shabeki.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.CrateStage
import com.shabeki.player.ui.components.CrateStageBuilder
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.HotMusicShelf
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.TasteFilterStrip
import com.shabeki.player.ui.components.Top50ChartsShelf
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.shabekiBufferingAura
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import com.shabeki.player.ui.components.ObiBand
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShelfLedge
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.lampPool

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
    onPlayCrate: (AlbumCrate) -> Unit,
    modifier: Modifier = Modifier,
    radioStations: List<Track> = emptyList(),
    featuredHiResTracks: List<Track> = emptyList(),
    isLoadingFeaturedHiRes: Boolean = false,
    onPlayHiResTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onPlayRadioStation: (Track) -> Unit = {},
    tastePreferences: TastePreferences = TastePreferences(),
    hotCatalog: HotCatalogState = HotCatalogState(),
    resolvingHotTrackId: String? = null,
    onSelectMusicTasteChip: (String) -> Unit = {},
    onEditInterests: () -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { track, list -> onPlayTrack(track, list) },
    onOpenHotSeeAll: (String) -> Unit = {},
    onOpenTopChartPlaylist: (String) -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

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
        hotCatalog.musicMainstream.items.firstOrNull()?.item
            ?: allTracks.firstOrNull()
            ?: radioStations.firstOrNull()
    } else null

    val loungeColors = LocalShabekiColors.current
    val lampLight = if (loungeColors.isDark) loungeColors.lamp.copy(alpha = 0.11f) else Color(0xB3FFFCF4)

    // The crate at the top of Home: recommended playlists, chosen from what is loaded and the tab picked below it.
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val crateSleeves = remember(hotCatalog, tastePreferences, hour) {
        CrateStageBuilder.build(hotCatalog, tastePreferences, hour)
    }
    val listState = rememberLazyListState()
    val leanRangePx = with(LocalDensity.current) { 360.dp.toPx() }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .lampPool(color = { lampLight }, radius = 270.dp, centerY = 170.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Hero Resume / Ready Card
        item(key = "lounge_hero_card") {
            val showCrate = crateSleeves.size >= 2
            AnimatedContent(
                targetState = showCrate,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                },
                label = "loungeHeroStageSwitch"
            ) { useCrate ->
            if (useCrate && crateSleeves.isNotEmpty()) {
                CrateStage(
                    sleeves = crateSleeves,
                    crateKey = hotCatalog.activeMusicChipId,
                    activeTrackId = playback.currentTrack?.id,
                    isPlaying = playback.isPlaying,
                    isBuffering = playback.isBuffering,
                    resolvingTrackId = resolvingHotTrackId,
                    scrollLean = {
                        if (listState.firstVisibleItemIndex > 0) 1f
                        else (listState.firstVisibleItemScrollOffset / leanRangePx).coerceIn(0f, 1f)
                    },
                    onOpen = { sleeve -> onOpenTopChartPlaylist(sleeve.id) },
                    onPlay = { sleeve -> onPlayHotTrack(sleeve.tracks.first(), sleeve.tracks) },
                    onTogglePlayPause = onTogglePlayPause
                )
            } else {
            val active = playback.currentTrack
            val displayTrack = active ?: idleStarterTrack
            val isStarter = active == null && idleStarterTrack != null
                    val startAction = {
                        when {
                            active != null -> onTogglePlayPause()
                            displayTrack != null -> {
                                when {
                                    displayTrack.isLiveStream -> onPlayRadioStation(displayTrack)
                                    displayTrack.sourceType == SourceType.ARCHIVE_ORG -> onPlayHiResTrack(
                                        displayTrack,
                                        featuredHiResTracks.ifEmpty { listOf(displayTrack) }
                                    )
                                    displayTrack.sourceType == SourceType.YTM && displayTrack.ytmVideoId == null ->
                                        onPlayHotTrack(displayTrack, hotCatalog.musicMainstream.items.map { it.item })
                                    else -> onPlayTrack(displayTrack, allTracks.ifEmpty { listOf(displayTrack) })
                                }
                            }
                            else -> onOpenSearch()
                        }
                    }
                    LoungeHeroCard(
                        track = displayTrack,
                        isPlaying = playback.isPlaying && active != null,
                        isBuffering = (active != null && playback.isBuffering) ||
                            (displayTrack != null && displayTrack.id == resolvingHotTrackId),
                        isStarter = isStarter,
                        resolveCoverResId = resolveCoverResId,
                        onPrimaryAction = startAction,
                        onCardClick = {
                            if (active != null) onOpenPlatter() else startAction()
                        }
                    )
            }
            }
        }

        // 2. Taste Filter Chips + visible Edit trigger
        item(key = "lounge_taste_strip") {
            TasteFilterStrip(
                selectedIds = tastePreferences.selectedIds,
                group = TasteGroup.MUSIC,
                activeChipId = hotCatalog.activeMusicChipId,
                onSelectChip = onSelectMusicTasteChip,
                onEditInterests = onEditInterests
            )
        }

        // 3. Hot right now (Mainstream / Language-aware picks)
        item(key = "lounge_hot_mainstream") {
            HotMusicShelf(
                shelf = hotCatalog.musicMainstream,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicMainstream.key) }
            )
        }

        // 3b. Top 50 Chart Playlists (World, India, Pop, USA, UK, Japan)
        item(key = "lounge_top50_charts") {
            Top50ChartsShelf(
                playlists = hotCatalog.topChartsPlaylists,
                isLoading = hotCatalog.isLoadingTopCharts,
                activeTrackId = playback.currentTrack?.id,
                resolveCoverResId = resolveCoverResId,
                onOpenPlaylist = { playlist -> onOpenTopChartPlaylist(playlist.id) }
            )
        }

        // 4. Local Audio Permission Banner (compact, non-blocking)
        if (!hasAudioPermission) {
            item(key = "lounge_permission") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.LibraryMusic,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Connect your device music",
                                style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface
                            )
                            Text(
                                text = "Allow audio access for local FLAC & MP3 folders.",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .shabekiTactilePress(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .clickable(onClick = onRequestAudioPermission)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Allow",
                            style = typo.uiLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }

        // 5. Hot on Radio
        item(key = "lounge_hot_radio") {
            HotMusicShelf(
                shelf = hotCatalog.musicRadio,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicRadio.key) }
            )
        }

        // 6. Hot Hi-Res & Concerts
        item(key = "lounge_hot_hires") {
            HotMusicShelf(
                shelf = hotCatalog.musicHiRes,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicHiRes.key) }
            )
        }

        // 7. Your own hot (offline personal most-played this month)
        item(key = "lounge_hot_personal") {
            HotMusicShelf(
                shelf = hotCatalog.musicPersonal,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicPersonal.key) }
            )
        }

        // 7b. Quick picks (on-device weighted seeds + related discovery mix)
        item(key = "lounge_rec_quick_picks") {
            HotMusicShelf(
                shelf = hotCatalog.musicQuickPicks,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicQuickPicks.key) }
            )
        }

        // 7c. Forgotten favorites (played >30 days ago, quiet recently)
        item(key = "lounge_rec_forgotten") {
            HotMusicShelf(
                shelf = hotCatalog.musicForgotten,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicForgotten.key) }
            )
        }

        // 7d. Dynamic Mochy-style rows (Because you like, More like Artist, New Releases, Genres, Home)
        items(
            items = hotCatalog.musicRecommendationShelves,
            key = { shelf -> "lounge_rec_row_${shelf.key}" }
        ) { shelf ->
            HotMusicShelf(
                shelf = shelf,
                activeTrackId = playback.currentTrack?.id,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(shelf.key) }
            )
        }

        // 8. Shelf: RECENTLY SPUN (Quick Horizontal Track Carousel)
        if (recentTracks.isNotEmpty()) {
            item(key = "lounge_recent_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        title = "Recently played",
                        actionLabel = stringResource(R.string.see_all_action),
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
                        title = "On this phone",
                        actionLabel = stringResource(R.string.see_all_action),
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

        // 6. Fallback Shelf: LIVE LOSSLESS FLAC RADIO (when Hot Radio is offline/empty)
        if (!hotCatalog.musicRadio.isLoading && hotCatalog.musicRadio.items.isEmpty() && radioStations.isNotEmpty()) {
            item(key = "lounge_radio_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        title = "Lossless radio",
                        actionLabel = stringResource(R.string.see_all_action),
                        onActionClick = { onOpenMoodSearch("", SearchCatalogSource.RADIO) },
                        sourceLine = "Radio streams"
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

        // 7. Fallback Shelf: OPEN HI-RES ARCHIVE (when Hot Hi-Res is offline/empty)
        if (!hotCatalog.musicHiRes.isLoading && hotCatalog.musicHiRes.items.isEmpty() && featuredHiResReleases.isNotEmpty()) {
            item(key = "lounge_hires_featured_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        title = "Hi-res concerts",
                        actionLabel = stringResource(R.string.see_all_action),
                        onActionClick = { onOpenMoodSearch("24bit concert", SearchCatalogSource.ARCHIVE_ORG) },
                        sourceLine = "Internet Archive"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featuredHiResReleases.take(12), key = { "fhr_${it.first.id}" }) { (leadTrack, releaseTracks) ->
                            SquareTrackCard(
                                track = leadTrack.copy(title = leadTrack.album),
                                badgeOverride = if (releaseTracks.size > 1) "${releaseTracks.size} songs" else leadTrack.codecLabel,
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

        if (hiResCrates.isNotEmpty()) {
            val savedHiResTracks = hiResCrates.flatMap { it.tracks }
            item(key = "lounge_hires_saved_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        title = "Saved hi-res",
                        actionLabel = stringResource(R.string.see_all_action),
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

        if (ytmCrates.isNotEmpty()) {
            val savedYtmTracks = ytmCrates.flatMap { it.tracks }
            item(key = "lounge_ytm_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        title = "Saved from YouTube Music",
                        actionLabel = stringResource(R.string.see_all_action),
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
private fun LoungeHeroCard(
    track: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isStarter: Boolean,
    resolveCoverResId: (String?) -> Int,
    onPrimaryAction: () -> Unit,
    onCardClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()

    val headline = track?.title ?: "Nothing playing"
    val subline = track?.artist ?: "Try a station, your own files, or a mix made for you."
    val keyLabel = when {
        track != null && isBuffering -> "Loading"
        track != null && isPlaying -> "Pause"
        track != null && !isStarter -> "Resume"
        track != null -> "Play"
        else -> "Browse"
    }
    // The obi is printed in the record's ink and eases to the next record's.
    val obiInk = animateColorAsState(colors.obiInk, tween(480), label = "heroObiInk")
    val sleeveShape = RoundedCornerShape(2.dp)

    // The record stands face out on a shelf, its obi band wrapped round the lower part of the sleeve.
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .shabekiTactilePress(pressedScale = 0.985f, enableHaptic = true)
                .shadow(
                    elevation = 18.dp,
                    shape = sleeveShape,
                    ambientColor = parts.shadow,
                    spotColor = Color.Black
                )
                .background(colors.surfaceContainerHigh)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (track != null && !isStarter) "Open Now Playing" else keyLabel,
                    onClick = onCardClick
                )
        ) {
            if (track != null) {
                TrackCoverImage(
                    track = track,
                    resolveCoverResId = resolveCoverResId,
                    contentDescription = track.album,
                    targetSizePx = 900
                )
            } else {
                EmptySleeve(modifier = Modifier.fillMaxSize())
            }

            ObiBand(
                ink = { obiInk.value },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 58.dp)
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stylizeScriptText(headline, useSerif = true),
                        style = typo.trackHeadline.copy(
                            fontFamily = NewsreaderFamily,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Normal,
                            fontSize = 28.sp,
                            lineHeight = 32.sp
                        ).forScript(headline, useSerif = true),
                        color = colors.onObi,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(subline),
                        style = typo.body.copy(
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        ).forScript(subline),
                        color = colors.onObi,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ShabekiKey(
                    onClick = onPrimaryAction,
                    modifier = Modifier
                        .width(52.dp)
                        .shabekiBufferingAura(
                            isBuffering = track != null && isBuffering,
                            color = colors.onObi,
                            cornerRadius = 4.dp
                        ),
                    minFaceHeight = 46.dp,
                    contentPadding = PaddingValues(0.dp),
                    onClickLabel = keyLabel
                ) {
                    if (track != null) {
                        ShabekiPlayPauseIcon(
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            tint = LocalContentColor.current,
                            size = 20.dp,
                            labelPrefix = "loungeHeroPlayMorph"
                        )
                    } else {
                        Icon(
                            imageVector = ShabekiIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        ShelfLedge()
    }
}

/** A plain paper sleeve with the record showing through its centre hole, for when nothing is queued. */
@Composable
private fun EmptySleeve(modifier: Modifier = Modifier) {
    val colors = LocalShabekiColors.current
    Canvas(modifier = modifier) {
        val radius = size.minDimension * 0.27f
        val center = Offset(size.width / 2f, size.height * 0.32f)
        val hairline = 1.dp.toPx()
        drawCircle(colors.vinylBody, radius = radius, center = center)
        for (ring in 1..4) {
            drawCircle(
                color = colors.onSurface.copy(alpha = 0.07f),
                radius = radius * (0.5f + ring * 0.11f),
                center = center,
                style = Stroke(width = hairline)
            )
        }
        drawCircle(colors.brass, radius = radius * 0.32f, center = center)
        drawCircle(colors.vinylBody, radius = radius * 0.04f, center = center)
        drawCircle(
            color = colors.onSurface.copy(alpha = 0.12f),
            radius = radius + hairline * 3f,
            center = center,
            style = Stroke(width = hairline)
        )
    }
}

@Composable
private fun RadioStationSleeveCard(
    station: Track,
    tint: Color,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val shortTitle = station.title.substringAfter("·", station.title).trim()
    val networkLabel = station.title.substringBefore("·", "").trim().ifBlank { "Radio" }

    Column(
        modifier = modifier
            .width(144.dp)
            .shabekiTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .size(144.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint)
                .border(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp)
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
                            .background(if (isActive) colors.primaryContainer else colors.lagoonBright)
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
                val streamTag = "Live"
                Text(
                    text = streamTag,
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
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    sourceLine: String = ""
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily, fontSize = 21.sp, lineHeight = 26.sp)
                    .forScript(title, useSerif = true),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Row(
                modifier = Modifier
                    .shabekiTactilePress(pressedScale = 0.94f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = actionLabel,
                    style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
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
        if (sourceLine.isNotBlank()) {
            Text(
                text = sourceLine,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    badgeOverride: String? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .width(144.dp)
            .shabekiTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(144.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceContainerHigh)
                .border(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = if (isActive) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                targetSizePx = 420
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
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(track.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(track.title),
            color = if (isActive) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val metaSub = when {
            badgeOverride != null -> "${track.artist}, $badgeOverride"
            track.isLiveStream -> "${track.artist}, Live"
            else -> track.artist
        }
        Text(
            text = stylizeScriptText(metaSub),
            style = typo.body.copy(fontSize = 12.sp).forScript(metaSub),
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .width(144.dp)
            .shabekiTactilePress(pressedScale = 0.96f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(144.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        ) {
            TrackCoverImage(
                track = crate.tracks.firstOrNull(),
                resolveCoverResId = resolveCoverResId,
                contentDescription = crate.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                targetSizePx = 420
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(crate.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(crate.title),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val crateSub = "${crate.artist} · ${crate.tracks.size} tracks"
        Text(
            text = stylizeScriptText(crateSub),
            style = typo.body.copy(fontSize = 12.sp).forScript(crateSub),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
