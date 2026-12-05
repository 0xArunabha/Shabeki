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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateViewMode
import com.kissa.player.data.model.HotCatalogState
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.HotMusicShelf
import com.kissa.player.ui.components.KissaPlayPauseIcon
import com.kissa.player.ui.components.TasteFilterStrip
import com.kissa.player.ui.components.Top50ChartsShelf
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaBufferingAura
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.components.paperGrainBackground
import com.kissa.player.ui.components.leatherBindingBackground
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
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
        hotCatalog.musicMainstream.items.firstOrNull()?.item
            ?: allTracks.firstOrNull()
            ?: radioStations.firstOrNull()
    } else null

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Hero Resume / Ready Card
        item(key = "lounge_hero_card") {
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
                        durationMs = playback.durationMs,
                        positionMsFlow = positionMsFlow,
                        resolveCoverResId = resolveCoverResId,
                        onPrimaryAction = startAction,
                        onCardClick = {
                            if (active != null) onOpenPlatter() else startAction()
                        }
                    )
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
                            imageVector = Icons.Rounded.LibraryMusic,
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
                            .kissaTactilePress(pressedScale = 0.94f)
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
                        eyebrow = "RECENT CUTS",
                        title = "Jump Back In",
                        actionLabel = "Logbook",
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
                        actionLabel = "All (${localCrates.size})",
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
                        eyebrow = "DIRECT HTTPS FLAC · LIVE",
                        title = "Lossless FLAC Radio",
                        actionLabel = "Stations",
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

        // 7. Fallback Shelf: OPEN HI-RES ARCHIVE (when Hot Hi-Res is offline/empty)
        if (!hotCatalog.musicHiRes.isLoading && hotCatalog.musicHiRes.items.isEmpty() && featuredHiResReleases.isNotEmpty()) {
            item(key = "lounge_hires_featured_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "INTERNET ARCHIVE · 24-BIT & 16-BIT FLAC",
                        title = "Open Hi-Res Pressings",
                        actionLabel = "Explore",
                        onActionClick = { onOpenMoodSearch("24bit concert", SearchCatalogSource.ARCHIVE_ORG) }
                    )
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

        // 8. Shelf: SAVED HI-RES ARCHIVE (when user bookmarked/played Archive.org FLACs)
        if (hiResCrates.isNotEmpty()) {
            val savedHiResTracks = hiResCrates.flatMap { it.tracks }
            item(key = "lounge_hires_saved_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoungeShelfHeader(
                        eyebrow = "HI-RES CRATE",
                        title = "Saved Hi-Res FLAC",
                        actionLabel = "Open crate",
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
                        actionLabel = "Open crate",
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
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    resolveCoverResId: (String?) -> Int,
    onPrimaryAction: () -> Unit,
    onCardClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val cardShape = RoundedCornerShape(16.dp)

    val eyebrow = when {
        track != null && isBuffering -> "TUNING IN"
        track != null && isPlaying -> "PLAYING NOW"
        track != null && !isStarter -> "RESUME LISTENING"
        track != null -> "READY ON PLATTER"
        else -> "LISTENING ROOM"
    }
    val headline = track?.title ?: "Start with something warm"
    val subline = when {
        track != null -> listOf(track.artist, track.formatShort.ifBlank { track.codecLabel })
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        else -> "Spin picks, live FLAC radio, or local folders."
    }
    val ctaText = when {
        track != null && isBuffering -> "Loading"
        track != null && isPlaying -> "Pause"
        track != null && !isStarter -> "Resume"
        track != null -> "Play"
        else -> "Browse"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .heightIn(min = 184.dp)
            .kissaTactilePress(pressedScale = 0.985f, enableHaptic = true)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                )
            )
            .leatherBindingBackground(
                cornerRadius = 18.dp,
                stitchColor = colors.heroInk,
                grainStrength = 1.05f
            )
            .border(
                1.2.dp,
                Color.Black.copy(alpha = 0.42f),
                cardShape
            )
            .clickable(role = Role.Button, onClick = onCardClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPlaying) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.lagoonBright,
                            barCount = 3,
                            modifier = Modifier.size(width = 11.dp, height = 10.dp)
                        )
                    }
                    Text(
                        text = eyebrow,
                        style = typo.uiMicro,
                        color = colors.heroMuted,
                        maxLines = 1
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stylizeScriptText(headline, useSerif = true),
                        style = typo.trackHeadline.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 21.sp,
                            lineHeight = 25.sp
                        ).forScript(headline, useSerif = true),
                        color = colors.heroInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(subline),
                        style = typo.body.copy(fontSize = 12.5.sp).forScript(subline),
                        color = colors.heroMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track != null && !isStarter) {
                        HeroTimecodeLabel(
                            positionMsFlow = positionMsFlow,
                            durationMs = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L),
                            isLiveStream = track.isLiveStream
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.94f, enableHaptic = true)
                        .kissaBufferingAura(
                            isBuffering = track != null && isBuffering,
                            color = colors.heroBtnBg,
                            cornerRadius = 10.dp
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.heroBtnBg)
                        .clickable(role = Role.Button, onClick = onPrimaryAction)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KissaPlayPauseIcon(
                        isPlaying = track != null && isPlaying,
                        isBuffering = track != null && isBuffering,
                        tint = colors.heroBtnFg,
                        size = 16.dp,
                        labelPrefix = "loungeHeroPlayMorph"
                    )
                    Text(
                        text = ctaText,
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.heroBtnFg
                    )
                }
            }

            // Right-side stylized vinyl sleeve with Lagoon center ring (cannot collide with title)
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(colors.vinylBody.copy(alpha = 0.92f))
                    .border(1.dp, colors.heroInk.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(1.dp, colors.heroInk.copy(alpha = 0.1f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.lagoonBright)
                        .border(2.dp, colors.lagoonBright, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (track != null) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.album,
                            targetSizePx = 180
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(colors.heroInk)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTimecodeLabel(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isLiveStream: Boolean
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val pos by positionMsFlow.collectAsStateWithLifecycle()
    Text(
        text = if (isLiveStream) "LIVE STREAM" else "${formatTimecode(pos)} / ${formatTimecode(durationMs)}",
        style = typo.monoMicro,
        color = colors.lagoonBright,
        maxLines = 1
    )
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val shortTitle = station.title.substringAfter("·", station.title).trim()
    val networkLabel = station.title.substringBefore("·", "").trim().uppercase().ifBlank { "RADIO" }

    Column(
        modifier = modifier
            .width(144.dp)
            .kissaTactilePress(pressedScale = 0.96f)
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
                val streamTag = station.codecLabel.ifBlank { station.sideCode }
                    .takeIf { it.isNotBlank() && !it.equals("AUDIO", ignoreCase = true) }
                    ?.let { "LIVE ${it.uppercase()}" }
                    ?: "LIVE RADIO"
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
    @Suppress("UNUSED_PARAMETER") eyebrow: String,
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
                .kissaTactilePress(pressedScale = 0.94f)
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
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    badgeOverride: String? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .width(144.dp)
            .kissaTactilePress(pressedScale = 0.96f)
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
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(track.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(track.title),
            color = if (isActive) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val liveBadgeText = track.codecLabel.ifBlank { track.sideCode }
            .takeIf { it.isNotBlank() && !it.equals("AUDIO", ignoreCase = true) }
            ?.let { "LIVE ${it.uppercase()}" }
            ?: "LIVE RADIO"
        val badgeText = badgeOverride ?: if (track.isLiveStream) liveBadgeText else formatTimecode(track.durationMs)
        val metaSub = "${track.artist} · $badgeText"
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .width(144.dp)
            .kissaTactilePress(pressedScale = 0.96f)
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
                modifier = Modifier.fillMaxSize()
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
        val crateSub = "${crate.artist} · ${crate.tracks.size} trk"
        Text(
            text = stylizeScriptText(crateSub),
            style = typo.body.copy(fontSize = 12.sp).forScript(crateSub),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
