package com.kissa.player.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.HotShelf
import com.kissa.player.data.model.RankedHotItem
import com.kissa.player.data.model.SearchQuerySuggestion
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.data.model.Track
import com.kissa.player.ui.screens.BookCoverArtwork
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import com.kissa.player.ui.theme.SpaceMonoFamily
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

@Composable
fun TasteFilterStrip(
    selectedIds: Set<String>,
    group: TasteGroup,
    activeChipId: String,
    onSelectChip: (String) -> Unit,
    onEditInterests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val interests = remember(selectedIds, group) {
        TasteInterest.byGroup(group).filter { it.id in selectedIds }
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "taste_for_you") {
            TasteFilterChipPill(
                label = "For you",
                selected = activeChipId == "for_you",
                onClick = { onSelectChip("for_you") }
            )
        }
        items(interests, key = { it.id }) { interest ->
            TasteFilterChipPill(
                label = interest.label,
                selected = activeChipId == interest.id,
                onClick = { onSelectChip(interest.id) }
            )
        }
        item(key = "taste_edit_btn") {
            Row(
                modifier = Modifier
                    .kissaTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Edit home interests") {
                        onEditInterests()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Edit",
                    style = typo.uiLabel.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary
                )
            }
        }
    }
}

@Composable
private fun TasteFilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val bg = if (selected) colors.onSurface else colors.surfaceContainerLowest
    val fg = if (selected) colors.surface else colors.onSurface
    val borderColor = if (selected) colors.onSurface else colors.outlineVariant

    Box(
        modifier = Modifier
            .kissaTactilePress(pressedScale = 0.96f, enableHaptic = true)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stylizeScriptText(label, useSerif = false),
            style = typo.uiLabel.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                .forScript(label, useSerif = false),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun HotRankBadge(
    rank: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = LocalKissaColors.current
    val padH = if (compact) 5.dp else 7.dp
    val padV = if (compact) 2.dp else 3.dp
    val fontSize = if (compact) 10.sp else 11.sp
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.hotBadgeBg)
            .border(1.5.dp, colors.surface, RoundedCornerShape(6.dp))
            .padding(horizontal = padH, vertical = padV),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "#$rank",
            fontFamily = SpaceMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            lineHeight = fontSize,
            color = colors.onHotBadge,
            maxLines = 1
        )
    }
}

@Composable
fun HotMusicShelf(
    shelf: HotShelf<Track>,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shelf.isLoading && shelf.items.isEmpty()) return

    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val trackList = remember(shelf.items) { shelf.items.map { it.item } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HotShelfHeader(
            title = shelf.title,
            sourceLine = shelf.sourceLine,
            canSeeAll = shelf.items.isNotEmpty(),
            onSeeAll = onSeeAll
        )

        if (shelf.isLoading && shelf.items.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(4) {
                    Column(
                        modifier = Modifier.width(144.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(144.dp)
                                .kissaShimmer(cornerRadius = 10.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(112.dp)
                                .height(13.dp)
                                .kissaShimmer(cornerRadius = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(78.dp)
                                .height(11.dp)
                                .kissaShimmer(cornerRadius = 4.dp)
                        )
                    }
                }
            }
        } else {
            val visibleItems = remember(shelf.items) { shelf.items.take(10) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(visibleItems, key = { _, e -> "${shelf.key}_${e.rank}_${e.item.id}" }) { index, entry ->
                    val track = entry.item
                    val isPlayingHere = track.id == activeTrackId
                    val isResolvingHere = track.id == resolvingHotTrackId
                    val subtitle = when (track.sourceType) {
                        SourceType.RADIO -> buildString {
                            append(track.artist.ifBlank { "Radio" })
                            if (track.album.isNotBlank() && !track.album.equals(track.artist, ignoreCase = true)) {
                                append(" · ")
                                append(track.album)
                            }
                        }
                        else -> track.artist.ifBlank { track.album }
                    }

                    Column(
                        modifier = Modifier
                            .width(144.dp)
                            .kissaShelfEntrance(index)
                            .kissaTactilePress(pressedScale = 0.97f, enableHaptic = true)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Play ${track.title}"
                            ) { onPlayTrack(track, trackList) },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(144.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        ) {
                            TrackCoverImage(
                                track = track,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = track.title,
                                targetSizePx = 280
                            )
                            HotRankBadge(
                                rank = entry.rank,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(7.dp)
                            )
                            if (isResolvingHere) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(colors.onSurface.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.surface,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else if (isPlayingHere) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                        .padding(horizontal = 7.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedEqualizerBars(
                                        isPlaying = true,
                                        color = colors.onPrimary,
                                        barCount = 3,
                                        modifier = Modifier.size(width = 12.dp, height = 10.dp)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(track.title),
                                style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(track.title),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(subtitle),
                                style = typo.body.copy(fontSize = 12.sp).forScript(subtitle),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HotBooksShelf(
    shelf: HotShelf<BookItem>,
    onOpenBook: (BookItem) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shelf.isLoading && shelf.items.isEmpty()) return

    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HotShelfHeader(
            title = shelf.title,
            sourceLine = shelf.sourceLine,
            canSeeAll = shelf.items.isNotEmpty(),
            onSeeAll = onSeeAll
        )

        if (shelf.isLoading && shelf.items.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(4) {
                    Column(
                        modifier = Modifier.width(112.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(112.dp)
                                .height(164.dp)
                                .kissaShimmer(cornerRadius = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(12.dp)
                                .kissaShimmer(cornerRadius = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(10.dp)
                                .kissaShimmer(cornerRadius = 4.dp)
                        )
                    }
                }
            }
        } else {
            val visibleItems = remember(shelf.items) { shelf.items.take(10) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(visibleItems, key = { _, e -> "${shelf.key}_${e.rank}_${e.item.id}" }) { index, entry ->
                    val book = entry.item
                    Column(
                        modifier = Modifier
                            .width(112.dp)
                            .kissaShelfEntrance(index)
                            .kissaTactilePress(pressedScale = 0.97f, enableHaptic = true)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Open ${book.title}"
                            ) { onOpenBook(book) },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(112.dp)
                                .height(164.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        ) {
                            BookCoverArtwork(
                                book = book,
                                modifier = Modifier.fillMaxSize()
                            )
                            HotRankBadge(
                                rank = entry.rank,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            )
                            if (book.mediaType == BookMediaType.AUDIOBOOK) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(colors.onSurface.copy(alpha = 0.78f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = null,
                                        tint = colors.surface,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "AUDIO",
                                        style = typo.monoMicro.copy(fontSize = 9.sp),
                                        color = colors.surface
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(book.title),
                                style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(book.title),
                                color = colors.onSurface,
                                maxLines = 2,
                                lineHeight = 16.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(book.author),
                                style = typo.body.copy(fontSize = 11.5.sp).forScript(book.author),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HotShelfHeader(
    title: String,
    sourceLine: String,
    canSeeAll: Boolean,
    onSeeAll: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = colors.hotFlame,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canSeeAll) {
                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onSeeAll)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "See all",
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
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
        Text(
            text = sourceLine,
            style = typo.body.copy(fontSize = 12.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HotSearchTracksGroup(
    shelf: HotShelf<Track>,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shelf.isLoading && shelf.items.isEmpty()) return

    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val tracks = remember(shelf.items) { shelf.items.map { it.item } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HotCompactGroupHeader(
            title = shelf.title,
            sourceLine = shelf.sourceLine,
            canSeeAll = shelf.items.isNotEmpty(),
            onSeeAll = onSeeAll
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
        ) {
            if (shelf.isLoading && shelf.items.isEmpty()) {
                repeat(3) { idx ->
                    HotSearchShimmerRow(isBook = false)
                    if (idx < 2) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                }
            } else {
                val topThree = shelf.items.take(3)
                topThree.forEachIndexed { idx, entry ->
                    val track = entry.item
                    val isPlayingHere = track.id == activeTrackId
                    val isResolving = track.id == resolvingHotTrackId
                    val subtitle = if (track.sourceType == SourceType.RADIO) {
                        listOf(track.artist, track.album)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString(" · ")
                    } else {
                        track.artist.ifBlank { track.album }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .kissaTactilePress(pressedScale = 0.985f, enableHaptic = true)
                            .clickable(role = Role.Button) { onPlayTrack(track, tracks) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        ) {
                            TrackCoverImage(
                                track = track,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = track.title,
                                targetSizePx = 150
                            )
                            HotRankBadge(
                                rank = entry.rank,
                                compact = true,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(2.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(track.title),
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(track.title),
                                color = if (isPlayingHere) colors.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(subtitle),
                                style = typo.body.copy(fontSize = 12.sp).forScript(subtitle),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (isResolving) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (isPlayingHere) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 12.dp, height = 11.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = colors.outline,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < topThree.lastIndex) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
fun HotSearchBooksGroup(
    shelf: HotShelf<BookItem>,
    onOpenBook: (BookItem) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shelf.isLoading && shelf.items.isEmpty()) return

    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HotCompactGroupHeader(
            title = shelf.title,
            sourceLine = shelf.sourceLine,
            canSeeAll = shelf.items.isNotEmpty(),
            onSeeAll = onSeeAll
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
        ) {
            if (shelf.isLoading && shelf.items.isEmpty()) {
                repeat(3) { idx ->
                    HotSearchShimmerRow(isBook = true)
                    if (idx < 2) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                }
            } else {
                val topThree = shelf.items.take(3)
                topThree.forEachIndexed { idx, entry ->
                    val book = entry.item
                    val subtitle = buildString {
                        append(book.author)
                        if (book.mediaType == BookMediaType.AUDIOBOOK) {
                            append(" · Audiobook")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .kissaTactilePress(pressedScale = 0.985f, enableHaptic = true)
                            .clickable(role = Role.Button) { onOpenBook(book) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        ) {
                            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                            HotRankBadge(
                                rank = entry.rank,
                                compact = true,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(2.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(book.title),
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(book.title),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(subtitle),
                                style = typo.body.copy(fontSize = 12.sp).forScript(subtitle),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (idx < topThree.lastIndex) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HotCompactGroupHeader(
    title: String,
    sourceLine: String,
    canSeeAll: Boolean,
    onSeeAll: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = colors.hotFlame,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = typo.editorialSubhead,
                    color = colors.onSurface
                )
            }
            if (canSeeAll) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onSeeAll)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "See all",
                        style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Text(
            text = sourceLine,
            style = typo.body.copy(fontSize = 11.5.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HotSearchShimmerRow(isBook: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = if (isBook) 38.dp else 48.dp, height = if (isBook) 54.dp else 48.dp)
                .kissaShimmer(cornerRadius = 7.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(13.dp)
                    .kissaShimmer(cornerRadius = 4.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .height(11.dp)
                    .kissaShimmer(cornerRadius = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotSeeAllSheet(
    shelfTitle: String,
    sourceLine: String,
    trackItems: List<RankedHotItem<Track>>,
    bookItems: List<RankedHotItem<BookItem>>,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenBook: (BookItem) -> Unit,
    onDismiss: () -> Unit,
    onStartRadio: ((Track) -> Unit)? = null,
    onNotRecommended: ((Track) -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val trackQueue = remember(trackItems) { trackItems.map { it.item } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = colors.hotFlame,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = shelfTitle,
                            style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily),
                            color = colors.onSurface
                        )
                        Text(
                            text = sourceLine,
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(
                color = colors.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 8.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(trackItems, key = { "all_t_${it.rank}_${it.item.id}" }) { entry ->
                    val track = entry.item
                    val isPlayingHere = track.id == activeTrackId
                    val isResolving = track.id == resolvingHotTrackId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .kissaTactilePress(pressedScale = 0.98f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPlayingHere) colors.surfaceContainerHigh else colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onPlayTrack(track, trackQueue) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HotRankBadge(rank = entry.rank, compact = true)
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        ) {
                            TrackCoverImage(
                                track = track,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = track.title,
                                targetSizePx = 140
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(track.title),
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(track.title),
                                color = if (isPlayingHere) colors.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(track.artist.ifBlank { track.album }),
                                style = typo.body.copy(fontSize = 12.sp).forScript(track.artist),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isResolving) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (isPlayingHere) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 12.dp, height = 11.dp)
                            )
                        }
                        if (onStartRadio != null || onNotRecommended != null) {
                            KissaTrackOverflowMenu(
                                isFavorite = false,
                                onStartRadio = onStartRadio?.takeIf { !track.isLiveStream && track.sourceType != SourceType.AUDIOBOOK }?.let { fn ->
                                    { fn(track) }
                                },
                                onNotRecommended = onNotRecommended?.takeIf { track.sourceType != SourceType.AUDIOBOOK }?.let { fn ->
                                    { fn(track) }
                                }
                            )
                        }
                    }
                }

                items(bookItems, key = { "all_b_${it.rank}_${it.item.id}" }) { entry ->
                    val book = entry.item
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .kissaTactilePress(pressedScale = 0.98f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                onDismiss()
                                onOpenBook(book)
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HotRankBadge(rank = entry.rank, compact = true)
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        ) {
                            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stylizeScriptText(book.title),
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(book.title),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(book.author),
                                style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TastePickerSectionList(
    selectedIds: Set<String>,
    onToggleInterest: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        TasteGroupSection(
            heading = "MUSIC",
            interests = TasteInterest.byGroup(TasteGroup.MUSIC),
            selectedIds = selectedIds,
            onToggle = onToggleInterest,
            headingColor = colors.primary,
            microStyle = typo.uiMicro
        )
        TasteGroupSection(
            heading = "BOOKS & AUDIOBOOKS",
            interests = TasteInterest.byGroup(TasteGroup.BOOKS),
            selectedIds = selectedIds,
            onToggle = onToggleInterest,
            headingColor = colors.primary,
            microStyle = typo.uiMicro
        )
        TasteGroupSection(
            heading = "RADIO",
            interests = TasteInterest.byGroup(TasteGroup.RADIO),
            selectedIds = selectedIds,
            onToggle = onToggleInterest,
            headingColor = colors.primary,
            microStyle = typo.uiMicro
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteGroupSection(
    heading: String,
    interests: List<TasteInterest>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    headingColor: androidx.compose.ui.graphics.Color,
    microStyle: androidx.compose.ui.text.TextStyle
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = heading,
            style = microStyle,
            color = headingColor
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            interests.forEach { interest ->
                val isSelected = interest.id in selectedIds
                val pillBg = if (isSelected) colors.primary else colors.surfaceContainerLowest
                val pillFg = if (isSelected) colors.onPrimary else colors.onSurface
                val borderCol = if (isSelected) colors.primary else colors.outlineVariant

                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.96f, enableHaptic = true)
                        .clip(RoundedCornerShape(20.dp))
                        .background(pillBg)
                        .border(1.dp, borderCol, RoundedCornerShape(20.dp))
                        .clickable(role = Role.Checkbox, onClick = { onToggle(interest.id) })
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = pillFg,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = stylizeScriptText(interest.label, useSerif = false),
                        style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            .forScript(interest.label, useSerif = false),
                        color = pillFg
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasteEditorModalSheet(
    initialSelectedIds: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var workingSelection by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "YOUR HOME TASTES",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                    Text(
                        text = "What do you want to see first?",
                        style = typo.crateDisplay.copy(fontSize = 23.sp),
                        color = colors.onSurface
                    )
                    Text(
                        text = "Hot shelves and quick chips adapt locally. Nothing leaves your phone.",
                        style = typo.body.copy(fontSize = 13.sp),
                        color = colors.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                TastePickerSectionList(
                    selectedIds = workingSelection,
                    onToggleInterest = { id ->
                        workingSelection = if (id in workingSelection) {
                            workingSelection - id
                        } else {
                            workingSelection + id
                        }
                    }
                )
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${workingSelection.size} picked",
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.96f, enableHaptic = true)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primary)
                        .clickable(role = Role.Button) {
                            onSave(workingSelection)
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save & update Home",
                        style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScopeToggleBar(
    activeScope: SearchScope,
    onSelectScope: (SearchScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val outerShape = RoundedCornerShape(10.dp)
    val pillShape = RoundedCornerShape(8.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(38.dp)
            .clip(outerShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), outerShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchScope.entries.forEach { scope ->
            val selected = scope == activeScope
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .kissaTactilePress(pressedScale = 0.98f, enableHaptic = true)
                    .clip(pillShape)
                    .background(if (selected) colors.surfaceContainerLowest else colors.surfaceContainer)
                    .then(
                        if (selected) Modifier.border(1.dp, colors.outlineVariant.copy(alpha = 0.8f), pillShape)
                        else Modifier
                    )
                    .clickable(role = Role.Tab, onClick = { onSelectScope(scope) }),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = scope.label,
                    style = typo.uiLabel.copy(
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private val SearchGlideEasing = CubicBezierEasing(0.20f, 0.96f, 0.30f, 1.0f)

/**
 * Coordinates the Search focus choreography purely on GPU RenderNodes (`alpha` + `translationY`)
 * while holding child scroll containers at stable measure constraints so focus/unfocus stays 60/120fps.
 */
@Composable
fun SearchMotionShell(
    isFocusedVisual: Boolean,
    showResults: Boolean,
    modifier: Modifier = Modifier,
    headerContent: @Composable () -> Unit,
    topChromeContent: @Composable () -> Unit,
    resultFiltersContent: @Composable () -> Unit,
    hotBrowseContent: @Composable () -> Unit,
    typingSuggestionsContent: @Composable () -> Unit,
    resultsContent: @Composable () -> Unit
) {
    val colors = LocalKissaColors.current
    val reduceMotion = rememberReduceMotion()
    val focusProgress by animateFloatAsState(
        targetValue = if (isFocusedVisual) 1f else 0f,
        animationSpec = if (reduceMotion) tween(90) else tween(durationMillis = 250, easing = SearchGlideEasing),
        label = "searchFocusGlide"
    )
    val resultsProgress by animateFloatAsState(
        targetValue = if (showResults) 1f else 0f,
        animationSpec = if (reduceMotion) tween(80) else tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "searchResultsCrossfade"
    )

    val showHeader = focusProgress < 0.99f
    val showHotLayer = focusProgress < 0.99f && resultsProgress < 0.99f
    val showSuggestionsLayer = focusProgress > 0.01f && resultsProgress < 0.99f
    val showResultsLayer = resultsProgress > 0.01f

    val hotInteractive = !isFocusedVisual && !showResults
    val suggestionsInteractive = isFocusedVisual && !showResults
    val resultsInteractive = showResults

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        Layout(
            contents = listOf(
                {
                    if (showHeader) {
                        Box(
                            modifier = if (isFocusedVisual) Modifier.clearAndSetSemantics {} else Modifier
                        ) {
                            headerContent()
                        }
                    }
                },
                {
                    Box(modifier = Modifier.background(colors.surface)) {
                        topChromeContent()
                    }
                },
                {
                    if (showResultsLayer) {
                        Box(
                            modifier = Modifier
                                .background(colors.surface)
                                .then(if (!resultsInteractive) Modifier.clearAndSetSemantics {} else Modifier)
                        ) {
                            resultFiltersContent()
                        }
                    }
                },
                {
                    if (showHotLayer) {
                        SearchPaneContainer(interactive = hotInteractive) {
                            hotBrowseContent()
                        }
                    }
                },
                {
                    if (showSuggestionsLayer) {
                        SearchPaneContainer(interactive = suggestionsInteractive) {
                            typingSuggestionsContent()
                        }
                    }
                },
                {
                    if (showResultsLayer) {
                        SearchPaneContainer(interactive = resultsInteractive) {
                            resultsContent()
                        }
                    }
                }
            )
        ) { measurables, constraints ->
            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val width = constraints.maxWidth
            val totalHeight = constraints.maxHeight
            val topGapPx = 6.dp.roundToPx()

            val headerPlaceables = measurables[0].map { it.measure(looseConstraints) }
            val headerH = headerPlaceables.maxOfOrNull { it.height } ?: 0

            val topChromePlaceables = measurables[1].map { it.measure(looseConstraints) }
            val topChromeH = topChromePlaceables.maxOfOrNull { it.height } ?: 0

            val filterPlaceables = measurables[2].map { it.measure(looseConstraints) }
            val filterH = filterPlaceables.maxOfOrNull { it.height } ?: 0

            val hotH = (totalHeight - headerH - topChromeH).coerceAtLeast(0)
            val hotPlaceables = measurables[3].map {
                it.measure(Constraints.fixed(width, hotH))
            }

            val suggestionsH = (totalHeight - topGapPx - topChromeH).coerceAtLeast(0)
            val suggestionsPlaceables = measurables[4].map {
                it.measure(Constraints.fixed(width, suggestionsH))
            }

            val topChromeY = (headerH + (topGapPx - headerH) * focusProgress).toInt()
            val filterY = topChromeY + topChromeH
            val resultsY = filterY + filterH
            val resultsH = (totalHeight - resultsY).coerceAtLeast(0)
            val resultsPlaceables = measurables[5].map {
                it.measure(Constraints.fixed(width, resultsH))
            }

            layout(width, totalHeight) {
                headerPlaceables.forEach { p ->
                    val alphaVal = (1f - focusProgress * 1.65f).coerceIn(0f, 1f)
                    val driftY = -headerH * 0.36f * focusProgress
                    p.placeRelativeWithLayer(0, 0) {
                        alpha = alphaVal
                        translationY = driftY
                    }
                }

                fun placeHot() {
                    hotPlaceables.forEach { p ->
                        val fade = ((1f - focusProgress * 1.8f).coerceIn(0f, 1f)) * (1f - resultsProgress)
                        val driftY = -12.dp.toPx() * focusProgress
                        p.placeRelativeWithLayer(0, headerH + topChromeH) {
                            alpha = fade
                            translationY = driftY
                        }
                    }
                }

                fun placeSuggestions() {
                    suggestionsPlaceables.forEach { p ->
                        val fade = (((focusProgress - 0.10f) / 0.90f).coerceIn(0f, 1f)) * (1f - resultsProgress)
                        val slideY = (1f - focusProgress) * 52.dp.toPx()
                        p.placeRelativeWithLayer(0, topGapPx + topChromeH) {
                            alpha = fade
                            translationY = slideY
                        }
                    }
                }

                fun placeResults() {
                    resultsPlaceables.forEach { p ->
                        val slideY = (1f - resultsProgress) * 14.dp.toPx()
                        p.placeRelativeWithLayer(0, resultsY) {
                            alpha = resultsProgress
                            translationY = slideY
                        }
                    }
                }

                // Draw active pane last so it always wins hit-testing and fades cleanly over exiting panes
                when {
                    resultsInteractive -> {
                        placeHot()
                        placeSuggestions()
                        placeResults()
                    }
                    suggestionsInteractive -> {
                        placeHot()
                        placeResults()
                        placeSuggestions()
                    }
                    else -> {
                        placeSuggestions()
                        placeResults()
                        placeHot()
                    }
                }

                filterPlaceables.forEach { p ->
                    val filterShiftY = -(1f - resultsProgress) * (filterH * 0.35f)
                    p.placeRelativeWithLayer(0, filterY) {
                        alpha = resultsProgress
                        translationY = filterShiftY
                    }
                }

                topChromePlaceables.forEach { p ->
                    p.placeRelative(0, topChromeY)
                }
            }
        }
    }
}

@Composable
private fun SearchPaneContainer(
    interactive: Boolean,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (interactive) {
                    Modifier
                } else {
                    Modifier
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                }
            )
    ) {
        content()
    }
}

@Composable
fun rememberSearchScrollDismissConnection(
    hideKeyboardOnly: Boolean
): NestedScrollConnection {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    return remember(hideKeyboardOnly, keyboardController, focusManager) {
        object : NestedScrollConnection {
            private var lastDismissAtMs = 0L

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 8f) {
                    val now = System.currentTimeMillis()
                    if (now - lastDismissAtMs >= 450L) {
                        lastDismissAtMs = now
                        keyboardController?.hide()
                        if (!hideKeyboardOnly) {
                            focusManager.clearFocus(force = false)
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
}

@Composable
fun SearchTypingSuggestionRow(
    suggestion: SearchQuerySuggestion,
    onRunQuery: (String) -> Unit,
    onPrefillQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRemoveRecent: ((String) -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val renderedQuery = remember(suggestion.query) { stylizeScriptText(suggestion.query, useSerif = false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onRunQuery(suggestion.query) }
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (suggestion.isRecent) Icons.Rounded.History else Icons.Rounded.Search,
                contentDescription = null,
                tint = if (suggestion.isRecent) colors.onSurfaceVariant else colors.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = renderedQuery,
                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    .forScript(suggestion.query, useSerif = false),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (suggestion.tag.isNotBlank()) {
                Text(
                    text = suggestion.tag,
                    style = typo.monoMicro.copy(fontSize = 10.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        if (suggestion.isRecent && onRemoveRecent != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Remove ${suggestion.query}") {
                        onRemoveRecent(suggestion.query)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove recent search",
                    tint = colors.outline,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        if (!suggestion.isLiveAction) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Fill ${suggestion.query}") {
                        onPrefillQuery(suggestion.query)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.NorthWest,
                    contentDescription = "Insert query",
                    tint = colors.outline,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
