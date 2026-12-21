package com.shabeki.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.PilotLamp
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShelfLedge
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.ledgerRow
import com.shabeki.player.ui.components.ledgerSection
import com.shabeki.player.ui.components.shabekiShelfEntrance
import com.shabeki.player.ui.components.shabekiShimmer
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.SpaceMonoFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

@Composable
internal fun MusicShelfHeader(
    title: String,
    sourceLine: String = "",
    canSeeAll: Boolean = false,
    actionLabel: String = "See all",
    onSeeAll: () -> Unit = {},
    horizontalPadding: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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
            if (canSeeAll) {
                Row(
                    modifier = Modifier
                        .shabekiTactilePress(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onSeeAll)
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

/**
 * Renders any [HotShelf] of [Track]s using a tailored [MusicShelfArchetype], with height-matched
 * shimmer placeholders while loading so sections do not jump when data arrives.
 */
@Composable
internal fun MusicShelfRouter(
    shelf: HotShelf<Track>,
    archetype: MusicShelfArchetype,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 18.dp,
    maxItems: Int = 12
) {
    if (!shelf.isLoading && shelf.items.isEmpty()) return

    val trackList = remember(shelf.items) { shelf.items.map { it.item } }
    val visibleItems = remember(shelf.items, maxItems) { shelf.items.take(maxItems) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MusicShelfHeader(
            title = shelf.title,
            sourceLine = shelf.sourceLine,
            canSeeAll = shelf.items.isNotEmpty(),
            onSeeAll = onSeeAll,
            horizontalPadding = horizontalPadding
        )

        if (shelf.isLoading && shelf.items.isEmpty()) {
            MusicShelfShimmer(archetype = archetype, horizontalPadding = horizontalPadding)
        } else {
            when (archetype) {
                MusicShelfArchetype.SPOTLIGHT_TALL -> SpotlightTallTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.TUNER_DIAL -> TunerDialTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.GATEFOLD_LIVE -> GatefoldLiveTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.RANKED_COLUMNS -> PagedLedgerColumnsRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    rowsPerColumn = 4,
                    showRank = true,
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.QUICK_PICK_COLUMNS -> PagedLedgerColumnsRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    rowsPerColumn = 3,
                    showRank = false,
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.COMPACT_TWO_ROW_LIST -> PagedLedgerColumnsRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    rowsPerColumn = 2,
                    showRank = false,
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.VINYL_PEEK -> VinylPeekTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.WIDE_DUO -> WideDuoTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.CIRCULAR_FOCUS -> CircularFocusTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.RELEASE_JACKETS -> ReleaseJacketsTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.COMPACT_FILMSTRIP -> MusicFilmstripRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.SPINED_SLEEVE -> SpinedSleeveTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )

                MusicShelfArchetype.BOX_SET_STACK,
                MusicShelfArchetype.SQUARES -> CompactSquareTrackRow(
                    shelfKey = shelf.key,
                    tracks = visibleItems.map { it.item },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    resolvingTrackId = resolvingHotTrackId,
                    resolveCoverResId = resolveCoverResId,
                    onPlay = { t -> onPlayTrack(t, trackList) },
                    horizontalPadding = horizontalPadding
                )
            }
        }
    }
}

@Composable
private fun SpotlightTallTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_spot_${idx}_${t.id}" },
            contentType = { idx, _ -> if (idx == 0) "spotlight_lead" else "spotlight_tall" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            if (index == 0) {
                // Featured wide lead sleeve card
                Row(
                    modifier = Modifier
                        .width(268.dp)
                        .height(166.dp)
                        .shabekiShelfEntrance(0)
                        .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceContainerLow)
                        .border(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.surfaceContainerHigh)
                    ) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.title,
                            targetSizePx = 420
                        )
                        TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "01",
                                style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontWeight = FontWeight.Bold),
                                color = colors.primary
                            )
                            Text(
                                text = stylizeScriptText(track.title, useSerif = true),
                                style = typo.editorialSubhead.copy(
                                    fontFamily = NewsreaderFamily,
                                    fontSize = 18.sp,
                                    lineHeight = 22.sp
                                ).forScript(track.title, useSerif = true),
                                color = colors.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(track.artist.ifBlank { track.album }),
                                style = typo.body.copy(fontSize = 12.sp).forScript(track.artist),
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LampDot(on = active, size = 6.dp)
                            Text(
                                text = if (active && isPlaying) "Playing" else "Play",
                                style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) colors.primary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Tall editorial jacket card
                Column(
                    modifier = Modifier
                        .width(126.dp)
                        .shabekiShelfEntrance(index)
                        .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
                        .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(126.dp)
                            .height(140.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(4.dp)
                            )
                    ) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 380
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(colors.inverseSurface.copy(alpha = 0.78f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = (index + 1).toString().padStart(2, '0'),
                                style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontSize = 9.5.sp),
                                color = colors.surface
                            )
                        }
                        TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                    }
                    Text(
                        text = stylizeScriptText(track.title),
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            .forScript(track.title),
                        color = if (active) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(track.artist.ifBlank { track.album }),
                        style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Brushed radio tuner dial plates with live pilot lamp and subtle bottom frequency ticks. */
@Composable
internal fun TunerDialTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp = 18.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val tickColor = colors.outlineVariant.copy(alpha = if (colors.isDark) 0.55f else 0.75f)
    val accentTickColor = colors.primary.copy(alpha = 0.7f)

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_dial_${idx}_${t.id}" },
            contentType = { _, _ -> "tuner_dial" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            val rawName = track.title.substringAfter("·", track.title).trim()
            val network = track.title.substringBefore("·", "").trim()
                .takeIf { it.isNotBlank() && it != rawName }
                ?: track.artist.ifBlank { "Radio" }
            val subLine = track.album.takeIf { it.isNotBlank() && !it.equals(network, ignoreCase = true) }
                ?: track.artist.takeIf { it.isNotBlank() && !it.equals(network, ignoreCase = true) }
                ?: "Live stream"
            val needleFraction = remember(track.id) { 0.16f + (Math.floorMod(track.id.hashCode(), 68) / 100f) }

            Column(
                modifier = Modifier
                    .width(214.dp)
                    .height(104.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) colors.surfaceContainer else colors.surfaceContainerLow)
                    .border(
                        width = if (active) 1.5.dp else 1.dp,
                        color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable(role = Role.Button, onClickLabel = "Play $rawName") { onPlay(track) }
                    .drawBehind {
                        val baselineY = size.height - 6.dp.toPx()
                        val startX = 12.dp.toPx()
                        val endX = size.width - 12.dp.toPx()
                        val span = (endX - startX).coerceAtLeast(1f)
                        val count = 18
                        for (i in 0..count) {
                            val x = startX + span * (i / count.toFloat())
                            val h = if (i % 6 == 0) 8.dp.toPx() else if (i % 3 == 0) 5.dp.toPx() else 3.dp.toPx()
                            drawLine(tickColor, Offset(x, baselineY), Offset(x, baselineY - h), 1.dp.toPx())
                        }
                        val needleX = startX + span * needleFraction
                        drawLine(
                            accentTickColor,
                            Offset(needleX, baselineY + 1.dp.toPx()),
                            Offset(needleX, baselineY - 12.dp.toPx()),
                            2.dp.toPx()
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stylizeScriptText(network),
                        style = typo.monoMicro.copy(fontSize = 10.5.sp, letterSpacing = 0.2.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (resolving) {
                            ShabekiBusy(color = colors.primary, strokeWidth = 1.6.dp, modifier = Modifier.size(12.dp))
                        } else if (active && isPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 11.dp, height = 9.dp)
                            )
                        } else {
                            PilotLamp(on = active, size = 9.dp)
                            Text(
                                text = "Live",
                                style = typo.monoMicro.copy(fontSize = 10.sp),
                                color = if (active) colors.primary else colors.outline
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = stylizeScriptText(rawName, useSerif = true),
                        style = typo.editorialSubhead.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 17.sp,
                            lineHeight = 20.sp
                        ).forScript(rawName, useSerif = true),
                        color = if (active) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(subLine),
                        style = typo.body.copy(fontSize = 11.5.sp).forScript(subLine),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Wide concert/session gatefold cards for hi-res live releases. */
@Composable
private fun GatefoldLiveTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_gf_${idx}_${t.id}" },
            contentType = { _, _ -> "gatefold_live" }
        ) { index, track ->
            GatefoldCard(
                track = track,
                title = track.title,
                artist = track.artist.ifBlank { track.album },
                tag = track.yearLabel.takeIf { it.isNotBlank() } ?: "Live session",
                isActive = track.id == activeTrackId,
                isPlaying = isPlaying,
                isResolving = track.id == resolvingTrackId,
                resolveCoverResId = resolveCoverResId,
                onClick = { onPlay(track) },
                modifier = Modifier.shabekiShelfEntrance(index)
            )
        }
    }
}

@Composable
internal fun GatefoldReleasesRow(
    releases: List<Pair<Track, List<Track>>>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolveCoverResId: (String?) -> Int,
    onPlayRelease: (Track, List<Track>) -> Unit,
    horizontalPadding: Dp = 18.dp
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = releases,
            key = { _, pair -> "fhr_gf_${pair.first.id}" },
            contentType = { _, _ -> "gatefold_release" }
        ) { index, (lead, group) ->
            GatefoldCard(
                track = lead,
                title = lead.album.ifBlank { lead.title },
                artist = lead.artist,
                tag = if (group.size > 1) "${group.size} songs" else lead.yearLabel.ifBlank { "Concert" },
                isActive = group.any { it.id == activeTrackId },
                isPlaying = isPlaying,
                isResolving = false,
                resolveCoverResId = resolveCoverResId,
                onClick = { onPlayRelease(lead, group) },
                modifier = Modifier.shabekiShelfEntrance(index)
            )
        }
    }
}

@Composable
private fun GatefoldCard(
    track: Track,
    title: String,
    artist: String,
    tag: String,
    isActive: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .width(206.dp)
            .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
            .clickable(role = Role.Button, onClickLabel = "Play $title", onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(206.dp)
                .height(122.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(colors.surfaceContainerHigh)
                .border(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = if (isActive) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(5.dp)
                )
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                targetSizePx = 560
            )
            // Subtle bottom fold gradient for crisp tag readability
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xBD14110D)))
                    )
            )
            Text(
                text = tag,
                style = typo.monoMicro.copy(fontSize = 10.sp),
                color = Color(0xFFF3ECDD),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            )
            TrackCoverOverlayState(isActive = isActive, isPlaying = isPlaying, isResolving = isResolving)
        }
        Text(
            text = stylizeScriptText(title, useSerif = true),
            style = typo.editorialSubhead.copy(
                fontFamily = NewsreaderFamily,
                fontSize = 15.5.sp,
                lineHeight = 19.sp
            ).forScript(title, useSerif = true),
            color = if (isActive) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stylizeScriptText(artist),
            style = typo.body.copy(fontSize = 12.sp).forScript(artist),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Multi-row horizontal ledger columns (ranked 4-row chart, 3-row quick picks, or 2-row saved list). */
@Composable
private fun PagedLedgerColumnsRow(
    shelfKey: String,
    tracks: List<Track>,
    rowsPerColumn: Int,
    showRank: Boolean,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val columns = remember(tracks, rowsPerColumn) { chunkForColumns(tracks, rowsPerColumn) }
    val colWidth = if (showRank) 278.dp else 270.dp

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(
            items = columns,
            key = { colIdx, _ -> "${shelfKey}_col_${rowsPerColumn}_$colIdx" },
            contentType = { _, _ -> "ledger_col_$rowsPerColumn" }
        ) { colIdx, columnTracks ->
            Column(
                modifier = Modifier
                    .width(colWidth)
                    .ledgerSection(colors)
                    .padding(top = 5.dp)
            ) {
                columnTracks.forEachIndexed { rowIdx, track ->
                    val globalRank = colIdx * rowsPerColumn + rowIdx + 1
                    val active = track.id == activeTrackId
                    val resolving = track.id == resolvingTrackId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .ledgerRow(colors, lit = active)
                            .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showRank) {
                            Text(
                                text = globalRank.toString().padStart(2, '0'),
                                style = typo.monoBold.copy(fontFamily = SpaceMonoFamily, fontSize = 12.sp),
                                color = if (active) colors.primary else colors.outline,
                                modifier = Modifier.width(26.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(if (showRank) 44.dp else 48.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.surfaceContainerHigh)
                        ) {
                            TrackCoverImage(
                                track = track,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = track.title,
                                targetSizePx = 150
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stylizeScriptText(track.title),
                                style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    .forScript(track.title),
                                color = if (active) colors.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(track.artist.ifBlank { track.album }),
                                style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (resolving) {
                            ShabekiBusy(color = colors.primary, strokeWidth = 1.6.dp, modifier = Modifier.size(14.dp))
                        } else if (active && isPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 12.dp, height = 10.dp)
                            )
                        } else if (active) {
                            LampDot(on = true, size = 6.dp)
                        } else if (!showRank) {
                            Icon(
                                imageVector = ShabekiIcons.PlayArrow,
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
}

/** Sleeves with a vinyl record peeking out from the right edge (for Forgotten favorites). */
@Composable
private fun VinylPeekTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_vp_${idx}_${t.id}" },
            contentType = { _, _ -> "vinyl_peek" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            Column(
                modifier = Modifier
                    .width(152.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(width = 152.dp, height = 124.dp)) {
                    // Peeking vinyl disc behind sleeve
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(112.dp)
                    ) {
                        val r = size.minDimension / 2f
                        drawCircle(colors.vinylBody, radius = r, center = center)
                        for (ring in 1..3) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.08f),
                                radius = r * (0.58f + ring * 0.11f),
                                center = center,
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                        }
                        drawCircle(if (active) colors.lamp else colors.brass, radius = r * 0.30f, center = center)
                        drawCircle(colors.vinylBody, radius = r * 0.06f, center = center)
                    }
                    // Square sleeve in front
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(124.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(3.dp)
                            )
                    ) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 360
                        )
                        TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                    }
                }
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        .forScript(track.title),
                    color = if (active) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(track.artist.ifBlank { track.album }),
                    style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Wide horizontal duo slip card (for "Because you like..." recommendation rows). */
@Composable
private fun WideDuoTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_duo_${idx}_${t.id}" },
            contentType = { _, _ -> "wide_duo" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            Row(
                modifier = Modifier
                    .width(224.dp)
                    .height(92.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.97f, enableHaptic = true)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) colors.surfaceContainer else colors.surfaceContainerLow)
                    .border(
                        width = if (active) 1.5.dp else 1.dp,
                        color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.surfaceContainerHigh)
                ) {
                    TrackCoverImage(
                        track = track,
                        resolveCoverResId = resolveCoverResId,
                        contentDescription = track.title,
                        targetSizePx = 220
                    )
                    TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stylizeScriptText(track.title, useSerif = true),
                        style = typo.ledgerTitle.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 15.sp,
                            lineHeight = 18.sp
                        ).forScript(track.title, useSerif = true),
                        color = if (active) colors.primary else colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(track.artist.ifBlank { track.album }),
                        style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Circular portrait-cropped cover row (for "More like <Artist>"). */
@Composable
private fun CircularFocusTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_circ_${idx}_${t.id}" },
            contentType = { _, _ -> "circular_focus" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            Column(
                modifier = Modifier
                    .width(108.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .border(
                            width = if (active) 2.dp else 1.dp,
                            color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                            shape = CircleShape
                        )
                ) {
                    TrackCoverImage(
                        track = track,
                        resolveCoverResId = resolveCoverResId,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        targetSizePx = 300
                    )
                    TrackCoverOverlayState(
                        isActive = active,
                        isPlaying = isPlaying,
                        isResolving = resolving,
                        centerWhenActive = true
                    )
                }
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        .forScript(track.title),
                    color = if (active) colors.primary else colors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(track.artist.ifBlank { track.album }),
                    style = typo.body.copy(fontSize = 11.sp).forScript(track.artist),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Tall release jackets with optional year stamp (for "New from your artists"). */
@Composable
private fun ReleaseJacketsTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_rel_${idx}_${t.id}" },
            contentType = { _, _ -> "release_jacket" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            Column(
                modifier = Modifier
                    .width(134.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(134.dp)
                        .height(162.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(4.dp)
                        )
                ) {
                    TrackCoverImage(
                        track = track,
                        resolveCoverResId = resolveCoverResId,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        targetSizePx = 420
                    )
                    if (track.yearLabel.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(colors.inverseSurface.copy(alpha = 0.82f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = track.yearLabel,
                                style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontSize = 10.sp),
                                color = colors.surface,
                                maxLines = 1
                            )
                        }
                    }
                    TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                }
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        .forScript(track.title),
                    color = if (active) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(track.artist.ifBlank { track.album }),
                    style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** High-density horizontal filmstrip of compact sleeves resting on a subtle shelf ledge. */
@Composable
internal fun MusicFilmstripRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp = 18.dp,
    showLedge: Boolean = true
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = tracks,
                key = { idx, t -> "${shelfKey}_fs_${idx}_${t.id}" },
                contentType = { _, _ -> "music_filmstrip" }
            ) { _, track ->
                val active = track.id == activeTrackId
                Column(
                    modifier = Modifier
                        .width(102.dp)
                        .shabekiTactilePress(pressedScale = 0.96f)
                        .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(102.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(
                                width = if (active) 1.5.dp else 0.8.dp,
                                color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(2.dp)
                            )
                    ) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 280
                        )
                        if (active) {
                            TrackCoverOverlayState(isActive = true, isPlaying = isPlaying, isResolving = false)
                        }
                    }
                    Text(
                        text = stylizeScriptText(track.title),
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            .forScript(track.title),
                        color = if (active) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (showLedge) {
            Spacer(Modifier.height(6.dp))
            ShelfLedge(height = 5.dp, modifier = Modifier.padding(horizontal = horizontalPadding))
        }
    }
}

/** Stacked box-set album cards for local album collections (with separate artist and song-count lines). */
@Composable
internal fun BoxSetCratesRow(
    crates: List<AlbumCrate>,
    activeTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlayCrate: (AlbumCrate) -> Unit,
    horizontalPadding: Dp = 18.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(
            items = crates,
            key = { "box_${it.id}" },
            contentType = { "box_set_crate" }
        ) { crate ->
            val active = activeTrackId != null && crate.tracks.any { it.id == activeTrackId }
            val countLabel = "${crate.tracks.size} ${if (crate.tracks.size == 1) "song" else "songs"}"
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clickable(role = Role.Button, onClickLabel = "Play ${crate.title}") { onPlayCrate(crate) }
                    .semantics { contentDescription = "${crate.title} by ${crate.artist}, $countLabel" }
            ) {
                Box(modifier = Modifier.size(width = 150.dp, height = 156.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 12.dp)
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(150.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.surfaceContainer)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(3.dp)
                            )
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
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stylizeScriptText(crate.title, useSerif = true),
                    style = typo.ledgerTitle.copy(
                        fontFamily = NewsreaderFamily,
                        fontSize = 15.sp
                    ).forScript(crate.title, useSerif = true),
                    color = if (active) colors.primary else colors.onSurface,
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
                Text(
                    text = countLabel,
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = colors.outline,
                    maxLines = 1
                )
            }
        }
    }
}

/** Compact square sleeves carrying a thin binding stripe on the left edge (for Saved hi-res). */
@Composable
internal fun SpinedSleeveTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp = 18.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_sp_${idx}_${t.id}" },
            contentType = { _, _ -> "spined_sleeve" }
        ) { _, track ->
            val active = track.id == activeTrackId
            Column(
                modifier = Modifier
                    .width(122.dp)
                    .shabekiTactilePress(pressedScale = 0.96f)
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .size(122.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(3.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxSize()
                            .background(if (active) colors.primary else colors.brass)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        TrackCoverImage(
                            track = track,
                            resolveCoverResId = resolveCoverResId,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            targetSizePx = 360
                        )
                        if (active) {
                            TrackCoverOverlayState(isActive = true, isPlaying = isPlaying, isResolving = false)
                        }
                    }
                }
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        .forScript(track.title),
                    color = if (active) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(track.artist.ifBlank { track.album }),
                    style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Compact square track row used as one alternating layout inside dynamic recommendation sections. */
@Composable
private fun CompactSquareTrackRow(
    shelfKey: String,
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    resolvingTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onPlay: (Track) -> Unit,
    horizontalPadding: Dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${shelfKey}_sq_${idx}_${t.id}" },
            contentType = { _, _ -> "compact_square" }
        ) { index, track ->
            val active = track.id == activeTrackId
            val resolving = track.id == resolvingTrackId
            Column(
                modifier = Modifier
                    .width(134.dp)
                    .shabekiShelfEntrance(index)
                    .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
                    .clickable(role = Role.Button, onClickLabel = "Play ${track.title}") { onPlay(track) },
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(134.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp)
                        )
                ) {
                    TrackCoverImage(
                        track = track,
                        resolveCoverResId = resolveCoverResId,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        targetSizePx = 380
                    )
                    TrackCoverOverlayState(isActive = active, isPlaying = isPlaying, isResolving = resolving)
                }
                Text(
                    text = stylizeScriptText(track.title),
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        .forScript(track.title),
                    color = if (active) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(track.artist.ifBlank { track.album }),
                    style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.TrackCoverOverlayState(
    isActive: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    centerWhenActive: Boolean = false
) {
    val colors = LocalShabekiColors.current
    if (isResolving) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.onSurface.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            ShabekiBusy(
                color = colors.surface,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
        }
    } else if (isActive) {
        Box(
            modifier = Modifier
                .align(if (centerWhenActive) Alignment.Center else Alignment.BottomEnd)
                .padding(6.dp)
                .clip(CircleShape)
                .background(colors.primary)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedEqualizerBars(
                isPlaying = isPlaying,
                color = colors.onPrimary,
                barCount = 3,
                modifier = Modifier.size(width = 11.dp, height = 9.dp)
            )
        }
    }
}

@Composable
private fun MusicShelfShimmer(archetype: MusicShelfArchetype, horizontalPadding: Dp) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (archetype) {
            MusicShelfArchetype.SPOTLIGHT_TALL -> {
                item {
                    Box(Modifier.size(width = 268.dp, height = 166.dp).shabekiShimmer(cornerRadius = 6.dp))
                }
                items(3) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(width = 126.dp, height = 140.dp).shabekiShimmer(cornerRadius = 4.dp))
                        Box(Modifier.size(width = 96.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                    }
                }
            }

            MusicShelfArchetype.TUNER_DIAL -> items(3) {
                Box(Modifier.size(width = 214.dp, height = 104.dp).shabekiShimmer(cornerRadius = 6.dp))
            }

            MusicShelfArchetype.GATEFOLD_LIVE -> items(3) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 206.dp, height = 122.dp).shabekiShimmer(cornerRadius = 5.dp))
                    Box(Modifier.size(width = 140.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                    Box(Modifier.size(width = 92.dp, height = 10.dp).shabekiShimmer(cornerRadius = 3.dp))
                }
            }

            MusicShelfArchetype.RANKED_COLUMNS,
            MusicShelfArchetype.QUICK_PICK_COLUMNS,
            MusicShelfArchetype.COMPACT_TWO_ROW_LIST -> {
                val rows = when (archetype) {
                    MusicShelfArchetype.RANKED_COLUMNS -> 4
                    MusicShelfArchetype.COMPACT_TWO_ROW_LIST -> 2
                    else -> 3
                }
                items(2) {
                    Column(
                        modifier = Modifier.width(270.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(rows) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(Modifier.size(46.dp).shabekiShimmer(cornerRadius = 2.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.size(width = 152.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                                    Box(Modifier.size(width = 98.dp, height = 10.dp).shabekiShimmer(cornerRadius = 3.dp))
                                }
                            }
                        }
                    }
                }
            }

            MusicShelfArchetype.WIDE_DUO -> items(3) {
                Box(Modifier.size(width = 224.dp, height = 92.dp).shabekiShimmer(cornerRadius = 5.dp))
            }

            MusicShelfArchetype.CIRCULAR_FOCUS -> items(4) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(104.dp).clip(CircleShape).shabekiShimmer(cornerRadius = 52.dp))
                    Box(Modifier.size(width = 76.dp, height = 11.dp).shabekiShimmer(cornerRadius = 3.dp))
                }
            }

            MusicShelfArchetype.RELEASE_JACKETS -> items(3) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 134.dp, height = 162.dp).shabekiShimmer(cornerRadius = 4.dp))
                    Box(Modifier.size(width = 100.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                }
            }

            MusicShelfArchetype.VINYL_PEEK -> items(3) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 152.dp, height = 124.dp).shabekiShimmer(cornerRadius = 4.dp))
                    Box(Modifier.size(width = 106.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                }
            }

            MusicShelfArchetype.COMPACT_FILMSTRIP -> items(4) {
                Box(Modifier.size(102.dp).shabekiShimmer(cornerRadius = 2.dp))
            }

            MusicShelfArchetype.SPINED_SLEEVE,
            MusicShelfArchetype.BOX_SET_STACK,
            MusicShelfArchetype.SQUARES -> items(4) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(134.dp).shabekiShimmer(cornerRadius = 6.dp))
                    Box(Modifier.size(width = 102.dp, height = 12.dp).shabekiShimmer(cornerRadius = 3.dp))
                    Box(Modifier.size(width = 72.dp, height = 10.dp).shabekiShimmer(cornerRadius = 3.dp))
                }
            }
        }
    }
}
