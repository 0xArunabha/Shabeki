package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateSort
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.KissaOfflineActionButton
import com.kissa.player.ui.components.KissaTrackOverflowMenu
import com.kissa.player.ui.components.TrackCoverImage
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun SongsLibraryList(
    tracks: List<Track>,
    crateFilter: CrateFilter,
    crateSort: CrateSort,
    queryTrimmed: String,
    hasAudioPermission: Boolean,
    activeTrackId: String?,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOffline: (Track) -> Unit,
    onRemoveYtm: (String) -> Unit,
    onClearFilter: () -> Unit,
    onRescanLocal: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onRemoveHiRes: (String) -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onShareCard: ((Track) -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val showAzRail = tracks.size >= 20
    val azLetters = remember { listOf('#') + ('A'..'Z').toList() }
    val letterIndexMap = remember(tracks, crateSort) {
        val map = HashMap<Char, Int>(28)
        val sortByArtist = crateSort == CrateSort.ARTIST
        tracks.forEachIndexed { idx, track ->
            val raw = if (sortByArtist) track.artist else track.title
            val ch = raw.trimStart().firstOrNull()?.uppercaseChar()?.let {
                if (it in 'A'..'Z') it else '#'
            } ?: '#'
            if (!map.containsKey(ch)) {
                map[ch] = idx
            }
        }
        map
    }

    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var dragRatio by remember { mutableFloatStateOf(0f) }
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun jumpToLetter(letter: Char, ratio: Float) {
        activeLetter = letter
        dragRatio = ratio.coerceIn(0f, 1f)
        val direct = letterIndexMap[letter]
        val target = when {
            direct != null -> direct
            else -> {
                val letterPos = azLetters.indexOf(letter).coerceAtLeast(0)
                var nearest: Int? = null
                for (delta in 1 until azLetters.size) {
                    val prev = azLetters.getOrNull(letterPos - delta)?.let { letterIndexMap[it] }
                    if (prev != null) {
                        nearest = prev
                        break
                    }
                    val next = azLetters.getOrNull(letterPos + delta)?.let { letterIndexMap[it] }
                    if (next != null) {
                        nearest = next
                        break
                    }
                }
                nearest ?: (dragRatio * tracks.lastIndex.coerceAtLeast(0)).roundToInt()
            }
        }
        coroutineScope.launch {
            listState.scrollToItem(target.coerceIn(0, tracks.lastIndex.coerceAtLeast(0)))
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = if (showAzRail) 30.dp else 18.dp,
                top = 4.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (tracks.isEmpty()) {
                item(key = "lib_songs_empty") {
                    val title = when {
                        queryTrimmed.isNotBlank() -> "No library tracks match \"$queryTrimmed\""
                        crateFilter == CrateFilter.YTM -> "No saved YT Music tracks yet"
                        crateFilter == CrateFilter.HI_RES -> "No saved Hi-Res FLAC tracks yet"
                        crateFilter == CrateFilter.FAVORITES -> "No favorited cuts yet"
                        crateFilter == CrateFilter.HISTORY -> "No spins logged yet"
                        crateFilter == CrateFilter.LOCAL && !hasAudioPermission -> "Local audio access required"
                        else -> "No tracks in this view"
                    }
                    val subtitle = when {
                        queryTrimmed.isNotBlank() -> "Clear the library filter or head to Search to stream tracks from YT Music or Archive.org."
                        crateFilter == CrateFilter.YTM -> "Tap Search below to bookmark or spin tracks from YouTube Music."
                        crateFilter == CrateFilter.HI_RES -> "Explore Open Hi-Res Pressings in Lounge or Search to bookmark 24-bit Archive.org FLACs."
                        crateFilter == CrateFilter.FAVORITES -> "Tap Heart on any song row, platter, or lock screen to bookmark your favorites."
                        crateFilter == CrateFilter.HISTORY -> "Play any song to build your recent listening shelf here."
                        else -> "Rescan local folders after copying FLAC, MP3, or M4A music to this phone."
                    }
                    CrateEmptyCard(
                        title = title,
                        subtitle = subtitle,
                        primaryLabel = when {
                            queryTrimmed.isNotBlank() -> "CLEAR FILTER"
                            crateFilter == CrateFilter.YTM || crateFilter == CrateFilter.HI_RES -> "OPEN SEARCH"
                            hasAudioPermission && crateFilter == CrateFilter.LOCAL -> "RESCAN DEVICE"
                            else -> null
                        },
                        onPrimary = {
                            when {
                                queryTrimmed.isNotBlank() -> onClearFilter()
                                crateFilter == CrateFilter.YTM || crateFilter == CrateFilter.HI_RES -> onOpenSearch()
                                else -> onRescanLocal()
                            }
                        }
                    )
                }
            } else {
                items(
                    items = tracks,
                    key = { "lib_song_${it.id}" },
                    contentType = { "lib_song_row" }
                ) { track ->
                    val vid = track.ytmVideoId
                    LibraryTrackRow(
                        track = track,
                        isActive = track.id == activeTrackId,
                        resolveCoverResId = resolveCoverResId,
                        isFavorite = track.id in favoriteIds,
                        isCachedOffline = vid != null && vid in cachedVideoIds,
                        isDownloadingOffline = vid != null && vid in downloadingVideoIds,
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onPlayNext = onPlayNext?.let { fn -> { fn(track) } },
                        onAddToQueue = onAddToQueue?.let { fn -> { fn(track) } },
                        onShareCard = onShareCard?.let { fn -> { fn(track) } },
                        onToggleOffline = if (track.sourceType == SourceType.YTM && vid != null) {
                            { onToggleOffline(track) }
                        } else null,
                        trailingDelete = when {
                            track.sourceType == SourceType.YTM && crateFilter == CrateFilter.YTM -> {
                                { onRemoveYtm(track.id) }
                            }
                            track.sourceType == SourceType.ARCHIVE_ORG && crateFilter == CrateFilter.HI_RES -> {
                                { onRemoveHiRes(track.id) }
                            }
                            else -> null
                        },
                        onClick = { onPlayTrack(track) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }

        if (showAzRail) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 3.dp, top = 6.dp, bottom = 22.dp)
                    .width(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.72f))
                    .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
                    .pointerInput(azLetters, tracks, crateSort) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val ratio = (offset.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val ratio = (change.position.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                            },
                            onDragEnd = { activeLetter = null },
                            onDragCancel = { activeLetter = null }
                        )
                    }
                    .pointerInput(azLetters, tracks, crateSort) {
                        detectTapGestures(
                            onPress = { offset ->
                                val ratio = (offset.y / railHeightPx.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * azLetters.lastIndex).roundToInt().coerceIn(0, azLetters.lastIndex)
                                jumpToLetter(azLetters[idx], ratio)
                                tryAwaitRelease()
                                activeLetter = null
                            }
                        )
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                val maxRailLabels = with(androidx.compose.ui.platform.LocalDensity.current) {
                    (railHeightPx / 16.dp.toPx()).toInt().coerceIn(7, azLetters.size)
                }
                val visibleLetters = remember(azLetters, maxRailLabels) {
                    if (maxRailLabels >= azLetters.size) azLetters
                    else List(maxRailLabels) { slot ->
                        val srcIdx = (slot * azLetters.lastIndex) / (maxRailLabels - 1).coerceAtLeast(1)
                        azLetters[srcIdx]
                    }
                }
                visibleLetters.forEach { ch ->
                    val isSelected = activeLetter == ch
                    val hasItems = letterIndexMap.containsKey(ch)
                    Text(
                        text = ch.toString(),
                        style = typo.uiMicro.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            lineHeight = 14.sp,
                            letterSpacing = 0.sp
                        ),
                        color = when {
                            isSelected -> colors.primary
                            hasItems -> colors.onSurfaceVariant
                            else -> colors.outline.copy(alpha = 0.45f)
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }

            activeLetter?.let { ch ->
                val yOffset = ((dragRatio * (railHeightPx - 140).coerceAtLeast(0))).roundToInt()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 36.dp)
                        .offset { IntOffset(0, yOffset) }
                        .size(52.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.toString(),
                        style = typo.crateDisplay.copy(fontSize = 24.sp),
                        color = colors.onPrimary
                    )
                }
            }
        }
    }
}


@Composable
internal fun LibraryTrackRow(
    track: Track,
    isActive: Boolean,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    indexLabel: String? = null,
    isFavorite: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onShareCard: (() -> Unit)? = null,
    onToggleOffline: (() -> Unit)? = null,
    trailingDelete: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val badge = when {
        track.sourceType == SourceType.YTM && isDownloadingOffline -> "SAVING"
        track.sourceType == SourceType.YTM && isCachedOffline -> "OFFLINE"
        else -> compactLibraryBadge(track)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .kissaTactilePress(pressedScale = 0.98f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isActive) colors.primaryContainer.copy(alpha = 0.36f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (indexLabel != null) {
                Text(
                    text = indexLabel,
                    style = typo.monoMicro,
                    color = if (isActive) colors.primary else colors.outline,
                    modifier = Modifier.width(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(if (indexLabel != null) 42.dp else 46.dp)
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
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.primaryContainer,
                            barCount = 3,
                            modifier = Modifier.size(width = 16.dp, height = 14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.ledgerTitle.copy(fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal).forScript(track.title),
                    color = if (isActive) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val artistAlbum = "${track.artist} · ${track.album}"
                Text(
                    text = stylizeScriptText(artistAlbum),
                    style = typo.body.copy(fontSize = 12.sp).forScript(artistAlbum),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (track.isLiveStream) "LIVE" else formatTimecode(track.durationMs),
                    style = typo.monoMicro,
                    color = if (isActive) colors.primary else colors.onSurfaceVariant
                )
                Text(
                    text = badge,
                    style = typo.monoMicro.copy(
                        fontWeight = if (isCachedOffline || track.sourceType == SourceType.ARCHIVE_ORG) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = when {
                        isCachedOffline -> colors.primary
                        track.sourceType == SourceType.YTM ||
                            track.sourceType == SourceType.ARCHIVE_ORG ||
                            track.sourceType == SourceType.RADIO -> colors.onPrimaryContainer
                        else -> colors.outline
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (onToggleOffline != null) {
                Spacer(Modifier.width(2.dp))
                KissaOfflineActionButton(
                    isCachedOffline = isCachedOffline,
                    isDownloadingOffline = isDownloadingOffline,
                    onClick = onToggleOffline
                )
            }

            if (onToggleFavorite != null || onAddToPlaylist != null || onPlayNext != null || onAddToQueue != null || onShareCard != null || trailingDelete != null) {
                KissaTrackOverflowMenu(
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onShareCard = onShareCard,
                    removeLabel = if (trailingDelete != null) "Remove" else null,
                    onRemove = trailingDelete
                )
            }
        }
        KissaLedgerDivider()
    }
}

@Composable
internal fun CrateEmptyCard(
    title: String,
    subtitle: String,
    primaryLabel: String?,
    onPrimary: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(16.dp)
    ) {
        Text(stylizeScriptText(title), style = typo.ledgerTitle.forScript(title), color = colors.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = typo.body, color = colors.onSurfaceVariant)
        if (primaryLabel != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.primary)
                    .clickable(onClick = onPrimary)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(primaryLabel, style = typo.uiMicro, color = colors.onPrimary)
            }
        }
    }
}

internal fun filterCratesBySource(crates: List<AlbumCrate>, type: SourceType): List<AlbumCrate> {
    return crates.mapNotNull { crate ->
        val filtered = crate.tracks.filter { it.sourceType == type }
        if (filtered.isNotEmpty()) crate.copy(tracks = filtered) else null
    }
}

internal fun trackMatchesLibraryQuery(track: Track, q: String): Boolean {
    return track.title.lowercase().contains(q) ||
        track.artist.lowercase().contains(q) ||
        track.album.lowercase().contains(q) ||
        track.catalogNumber.lowercase().contains(q) ||
        track.folderName.lowercase().contains(q)
}

internal fun compactLibraryBadge(track: Track): String = when (track.sourceType) {
    SourceType.YTM -> "YTM"
    SourceType.ARCHIVE_ORG -> if (track.codecLabel.contains("24-BIT", ignoreCase = true)) "24B" else "FLAC"
    SourceType.NAVIDROME -> "NAVI"
    SourceType.RADIO -> "RADIO"
    SourceType.AUDIOBOOK -> "BOOK"
    SourceType.LOCAL -> {
        val raw = "${track.formatShort} ${track.codecLabel}".uppercase()
        when {
            "FLAC" in raw -> "FLAC"
            "ALAC" in raw -> "ALAC"
            "WAV" in raw || "PCM" in raw -> "WAV"
            "OPUS" in raw -> "OPUS"
            "OGG" in raw -> "OGG"
            "M4A" in raw || "AAC" in raw -> "M4A"
            "MP3" in raw -> "MP3"
            else -> "LOCAL"
        }
    }
}

