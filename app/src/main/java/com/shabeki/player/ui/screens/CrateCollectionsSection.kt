package com.shabeki.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.ShelfLedge
import com.shabeki.player.ui.components.ledgerRow

@Composable
internal fun AlbumsLibraryGrid(
    crates: List<AlbumCrate>,
    selectedCrateId: String?,
    activeTrackId: String?,
    queryTrimmed: String,
    resolveCoverResId: (String?) -> Int,
    onOpenCrate: (AlbumCrate) -> Unit,
    onPlayCrate: (AlbumCrate) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: LibraryLayoutMode = LibraryLayoutMode.GRID,
    onScrollableChanged: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val rows = remember(crates) { crates.chunked(2) }
    val listState = rememberLazyListState()
    ReportListScrollCapability(listState, onScrollableChanged)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (layoutMode == LibraryLayoutMode.GRID) 14.dp else 0.dp)
    ) {
        if (crates.isEmpty()) {
            item(key = "lib_albums_empty") {
                CrateEmptyCard(
                    title = if (queryTrimmed.isNotBlank()) "No albums match \"$queryTrimmed\"" else "No albums",
                    subtitle = if (queryTrimmed.isNotBlank()) "Clear the filter to see all albums." else "Scan device audio or save music to see albums here.",
                    primaryLabel = if (queryTrimmed.isNotBlank()) "Clear filter" else null,
                    onPrimary = onClearFilter
                )
            }
        } else if (layoutMode == LibraryLayoutMode.LIST) {
            items(crates, key = { "alb_row_${it.id}" }) { crate ->
                val isPlaying = activeTrackId != null && crate.tracks.any { it.id == activeTrackId }
                val totalMs = remember(crate.tracks) { crate.tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
                val durText = formatCompactDuration(totalMs)
                Row(
                    modifier = glidingRow()
                        .fillMaxWidth()
                        .shabekiTactilePress(pressedScale = 0.98f)
                        .ledgerRow(colors, lit = isPlaying)
                        .clickable { onOpenCrate(crate) }
                        .padding(horizontal = 2.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        TrackCoverImage(
                            track = crate.tracks.firstOrNull(),
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = crate.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stylizeScriptText(crate.title),
                            style = typo.ledgerTitle.forScript(crate.title),
                            color = if (isPlaying) colors.primary else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildString {
                            append(crate.artist)
                            append(", ${crate.tracks.size} ${if (crate.tracks.size == 1) "song" else "songs"}")
                            if (durText.isNotEmpty()) append(", $durText")
                        }
                        Text(
                            text = stylizeScriptText(sub),
                            style = typo.body.copy(fontSize = 12.sp).forScript(sub),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { onPlayCrate(crate) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.PlayArrow,
                            contentDescription = "Play ${crate.title}",
                            tint = colors.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        } else {
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Column(modifier = glidingRow().fillMaxWidth()) {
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
                                    .shabekiTactilePress(pressedScale = 0.97f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onOpenCrate(crate) }
                                    .padding(vertical = 4.dp)
                            ) {
                                // Offset backing sleeve gives albums a stacked multi-disc silhouette
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(horizontal = 10.dp)
                                            .fillMaxWidth()
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(colors.surfaceContainerHigh)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(colors.surfaceContainer)
                                    ) {
                                        TrackCoverImage(
                                            track = crate.tracks.firstOrNull(),
                                            resolveCoverResId = resolveCoverResId,
                                            contentDescription = crate.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            targetSizePx = 560
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(colors.surface.copy(alpha = 0.92f))
                                                .clickable { onPlayCrate(crate) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ShabekiIcons.PlayArrow,
                                                contentDescription = "Play ${crate.title}",
                                                tint = colors.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                // The sleeve that is playing (or picked) has its lamp lit beside the title.
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isPlaying || selected) {
                                        LampDot(on = true, size = 6.dp)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = stylizeScriptText(crate.title),
                                        style = typo.ledgerTitle.forScript(crate.title),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val subtitleLine = "${crate.artist}, ${crate.tracks.size} ${if (crate.tracks.size == 1) "song" else "songs"}"
                                Text(
                                    text = stylizeScriptText(subtitleLine),
                                    style = typo.body.copy(fontSize = 12.sp).forScript(subtitleLine),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(4.dp))
                    ShelfLedge(height = 4.dp)
                }
            }
        }
    }
}

internal fun formatCompactDuration(totalMs: Long): String {
    if (totalMs <= 0L) return ""
    if (totalMs < 60_000L) {
        return "${(totalMs / 1000L).coerceAtLeast(1L)}s"
    }
    val totalMin = (totalMs / 60_000L).toInt().coerceAtLeast(1)
    val hrs = totalMin / 60
    val mins = totalMin % 60
    return when {
        hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
        hrs > 0 -> "${hrs}h"
        else -> "${mins}m"
    }
}

@Composable
internal fun ArtistsLibraryList(
    groups: List<ArtistGroup>,
    resolveCoverResId: (String?) -> Int,
    onSelectArtist: (ArtistGroup) -> Unit,
    modifier: Modifier = Modifier,
    onScrollableChanged: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val listState = rememberLazyListState()
    ReportListScrollCapability(listState, onScrollableChanged)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (groups.isEmpty()) {
            item(key = "lib_artists_empty") {
                CrateEmptyCard(
                    title = "No artists",
                    subtitle = "Change filter or scan local audio.",
                    primaryLabel = null,
                    onPrimary = {}
                )
            }
        } else {
            items(groups, key = { "art_${it.name}" }) { group ->
                Row(
                    modifier = glidingRow()
                        .fillMaxWidth()
                        .ledgerRow(colors)
                        .clickable { onSelectArtist(group) }
                        .padding(horizontal = 2.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                    ) {
                        TrackCoverImage(
                            track = group.tracks.firstOrNull(),
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = group.name,
                            contentScale = ContentScale.Crop,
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
                            text = "${group.albumCount} ${if (group.albumCount == 1) "album" else "albums"}, ${group.tracks.size} ${if (group.tracks.size == 1) "song" else "songs"}",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = ShabekiIcons.ChevronRight,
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
internal fun FoldersLibraryList(
    groups: List<FolderGroup>,
    onSelectFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
    onScrollableChanged: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val listState = rememberLazyListState()
    ReportListScrollCapability(listState, onScrollableChanged)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (groups.isEmpty()) {
            item(key = "lib_folders_empty") {
                CrateEmptyCard(
                    title = "No folders",
                    subtitle = "Allow audio access to browse device folders.",
                    primaryLabel = null,
                    onPrimary = {}
                )
            }
        } else if (groups.size >= 4) {
            val folderPairs = groups.chunked(2)
            items(folderPairs, key = { pair -> "fld_pair_${pair.first().name}" }) { pair ->
                Row(
                    modifier = glidingRow()
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { group ->
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .shabekiTactilePress(pressedScale = 0.97f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceContainerLow)
                                .clickable { onSelectFolder(group.name) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(colors.brass)
                            )
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                imageVector = ShabekiIcons.FolderOpen,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = stylizeScriptText(group.name),
                                    style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(group.name),
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${group.tracks.size} ${if (group.tracks.size == 1) "song" else "songs"}",
                                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(groups, key = { "fld_${it.name}" }) { group ->
                Row(
                    modifier = glidingRow()
                        .fillMaxWidth()
                        .ledgerRow(colors)
                        .clickable { onSelectFolder(group.name) }
                        .padding(horizontal = 2.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.FolderOpen,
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
                            text = "${group.tracks.size} songs",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = ShabekiIcons.ChevronRight,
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
internal fun PhysicalCrateDeckSection(
    crates: List<AlbumCrate>,
    activeCrateIndex: Int,
    activeTrackId: String?,
    queryTrimmed: String,
    resolveCoverResId: (String?) -> Int,
    onSelectCrate: (String) -> Unit,
    onLoadCrateOnPlatter: (AlbumCrate) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
    onScrollableChanged: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val activeCrate = crates.getOrNull(activeCrateIndex)
    val listState = rememberLazyListState()
    ReportListScrollCapability(listState, onScrollableChanged)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeCrate == null) {
            item(key = "deck_empty") {
                CrateEmptyCard(
                    title = if (queryTrimmed.isNotBlank()) "No albums match \"$queryTrimmed\"" else "No albums",
                    subtitle = "Adjust filters or search to browse albums.",
                    primaryLabel = if (queryTrimmed.isNotBlank()) "Clear filter" else null,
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
                            Icon(ShabekiIcons.ChevronLeft, contentDescription = "Previous", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text("Prev", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        }
                        Text(
                            text = "${activeCrateIndex + 1} of ${crates.size}",
                            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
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
                            Text("Next", style = typo.uiMicro, color = colors.onSurfaceVariant)
                            Icon(ShabekiIcons.ChevronRight, contentDescription = "Next", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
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
                    Text("${activeCrate.tracks.size} songs", style = typo.body.copy(fontSize = 12.sp), color = colors.outline)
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
internal fun PhysicalVinylCrateCard(
    activeCrate: AlbumCrate,
    midgroundCrate: AlbumCrate?,
    backgroundCrate: AlbumCrate?,
    resolveCoverResId: (String?) -> Int,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onLoadCrate: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            targetSizePx = 560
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
                Text(activeCrate.year, style = typo.monoMicro, color = colors.primary)
                Text("${activeCrate.tracks.size} songs", style = typo.body.copy(fontSize = 11.5.sp), color = colors.outline)
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = stylizeScriptText(activeCrate.title, useSerif = true),
                style = typo.trackHeadline.forScript(activeCrate.title, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val artistLabelLine = listOf(activeCrate.artist, activeCrate.label)
                .filter { it.isNotBlank() }
                .joinToString(", ")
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
                Icon(ShabekiIcons.PlayArrow, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play album", style = typo.uiLabel, color = colors.onPrimary)
            }
        }
    }
}

@Composable
internal fun CrateSpineStrip(crate: AlbumCrate, widthFraction: Float, containerColor: Color) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val spineTitle = crate.title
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

