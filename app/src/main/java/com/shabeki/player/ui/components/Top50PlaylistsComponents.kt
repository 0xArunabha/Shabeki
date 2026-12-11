package com.shabeki.player.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.shabeki.player.R
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.delay

/**
 * Horizontal shelf displaying World, India, Pop, USA, UK, and Japan Top 50 chart playlists.
 * Rendered as tactile stacked sleeve cards so they read unmistakably as playlists rather than song rows.
 */
@Composable
fun Top50ChartsShelf(
    playlists: List<TopChartPlaylist>,
    isLoading: Boolean,
    activeTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onOpenPlaylist: (TopChartPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isLoading && playlists.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HotShelfHeader(
            title = "Top 50",
            sourceLine = "Tap a playlist to play",
            canSeeAll = false,
            onSeeAll = {},
            icon = ShabekiIcons.QueueMusic
        )

        if (isLoading && playlists.isEmpty()) {
            Top50ShelfPlaceholderRow()
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    Top50PlaylistCard(
                        playlist = playlist,
                        activeTrackId = activeTrackId,
                        resolveCoverResId = resolveCoverResId,
                        onClick = { onOpenPlaylist(playlist) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Top50ShelfPlaceholderRow() {
    val colors = LocalShabekiColors.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(3) {
            Column(
                modifier = Modifier.width(172.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(width = 172.dp, height = 166.dp)) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 18.dp)
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                            .background(colors.surfaceContainerHigh.copy(alpha = 0.55f))
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, start = 9.dp, end = 9.dp)
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                            .background(colors.surfaceContainerHigh.copy(alpha = 0.8f))
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    )
                }
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerHigh)
                )
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerLow)
                )
            }
        }
    }
}

/**
 * Tactile stacked-sleeve playlist card showing multi-sleeve backing tabs, bespoke chart cover,
 * mini thumbnail stack, and top chart artists.
 */
@Composable
fun Top50PlaylistCard(
    playlist: TopChartPlaylist,
    activeTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val isPlaylistPlaying = remember(playlist.id, playlist.tracks, activeTrackId) {
        activeTrackId != null && playlist.tracks.any { it.id == activeTrackId }
    }
    val previewArtists = remember(playlist.tracks) {
        playlist.tracks.asSequence()
            .map { it.artist.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .joinToString(", ")
    }

    Column(
        modifier = modifier
            .width(172.dp)
            .shabekiTactilePress(pressedScale = 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "${playlist.title} playlist, ${playlist.tracks.size} songs"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Multi-sleeve backing silhouette so this reads unambiguously as a 50-song playlist stack.
        Box(
            modifier = Modifier
                .width(172.dp)
                .height(168.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                    .background(colors.surfaceContainerLow)
                    .border(
                        width = 1.dp,
                        color = colors.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp, start = 10.dp, end = 10.dp)
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .background(colors.surfaceContainer)
                    .border(
                        width = 1.dp,
                        color = colors.outlineVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                    )
            )

            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        width = if (isPlaylistPlaying) 2.dp else 1.dp,
                        color = if (isPlaylistPlaying) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp)
                    )
            ) {
                Top50PlaylistCover(
                    playlist = playlist,
                    resolveCoverResId = resolveCoverResId,
                    showTrackStack = true,
                    modifier = Modifier.fillMaxSize()
                )

                // Floating action medallion in bottom-right of jacket
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaylistPlaying) colors.primary else Color(0xFFF4EFE7).copy(alpha = 0.94f)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.Black.copy(alpha = 0.22f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaylistPlaying) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.onPrimary,
                            barCount = 3,
                            modifier = Modifier.size(width = 12.dp, height = 10.dp)
                        )
                    } else {
                        Icon(
                            imageVector = ShabekiIcons.PlayArrow,
                            contentDescription = "Open ${playlist.title}",
                            tint = Color(0xFF171C1B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = ShabekiIcons.QueueMusic,
                    contentDescription = null,
                    tint = if (isPlaylistPlaying) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = playlist.title,
                    style = typo.bodyMedium.copy(
                        fontFamily = NewsreaderFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (isPlaylistPlaying) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (previewArtists.isNotBlank()) {
                    "${playlist.tracks.size} songs, $previewArtists"
                } else {
                    playlist.subtitle
                },
                style = typo.body.copy(fontSize = 11.5.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Printed Country Edition sleeve for a country chart, keyed by chart id, or 0 when the chart has none
 * (only a chart without a printed sleeve keeps the typographic jacket). The artwork is drawn in design/country-editions.
 */
internal fun editionCoverRes(chartId: String): Int = when (chartId) {
    "top50_in" -> R.drawable.edition_in
    "top50_us" -> R.drawable.edition_us
    "top50_gb" -> R.drawable.edition_gb
    "top50_jp" -> R.drawable.edition_jp
    "top50_world" -> R.drawable.edition_world
    "top50_pop" -> R.drawable.edition_pop
    else -> 0
}

/**
 * Cover for Top 50 Chart playlists. Country charts show their printed Country Edition sleeve; the others get the
 * bespoke editorial vinyl-jacket with Newsreader "50" numeral and overlapping mini album thumbnails from the
 * chart's top songs.
 */
@Composable
fun Top50PlaylistCover(
    playlist: TopChartPlaylist,
    resolveCoverResId: (String?) -> Int,
    modifier: Modifier = Modifier,
    showTrackStack: Boolean = true,
    compactHeader: Boolean = false,
    /** The print's resolution, when it must match a sleeve drawn elsewhere (so it comes from the same cache entry). */
    artPx: Int? = null
) {
    val editionRes = editionCoverRes(playlist.id)
    val madeSleeve = remember(playlist.artSpec) { SleeveArtSpec.parse(playlist.artSpec) }
    if (editionRes == 0 && madeSleeve != null) {
        // A playlist made for the crate wears the same printed series sleeve it had on Home.
        SeriesSleeveArt(
            spec = madeSleeve,
            modifier = modifier,
            px = artPx ?: if (compactHeader) 384 else SleeveArtRenderer.DEFAULT_PX
        )
        return
    }
    if (editionRes != 0) {
        Image(
            bitmap = rememberEditionArt(editionRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        return
    }

    val colors = LocalShabekiColors.current

    Box(
        modifier = modifier.background(colors.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top micro jacket header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (compactHeader) "Chart" else "Playlist",
                    color = colors.primary,
                    fontSize = if (compactHeader) 9.sp else 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerLow)
                        .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${playlist.tracks.size.coerceAtLeast(50)} songs",
                        color = colors.onSurfaceVariant,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Center graphic typography: Region title + serif "50"
            Column(verticalArrangement = Arrangement.spacedBy((-4).dp)) {
                Text(
                    text = playlist.regionCode.uppercase(),
                    color = colors.primary,
                    fontSize = if (compactHeader) 10.sp else 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Top",
                        color = colors.onSurfaceVariant,
                        fontSize = if (compactHeader) 12.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = if (compactHeader) 6.dp else 8.dp)
                    )
                    Text(
                        text = "50",
                        color = colors.onSurface,
                        fontFamily = NewsreaderFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compactHeader) 36.sp else 44.sp,
                        lineHeight = if (compactHeader) 36.sp else 44.sp
                    )
                }
            }

            // Bottom mini overlapping album cover collage from tracks 1..3
            if (showTrackStack && playlist.tracks.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-6).dp)
                ) {
                    playlist.tracks.take(3).forEachIndexed { idx, track ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .zIndex((3 - idx).toFloat())
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceContainerLowest)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        ) {
                            TrackCoverImage(
                                track = track,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = track.title,
                                targetSizePx = 96
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

/**
 * Full-height bottom sheet presenting a Top 50 playlist with a tactile cover hero header,
 * Play All / Shuffle controls, and all 50 numbered chart songs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Top50PlaylistSheet(
    playlist: TopChartPlaylist,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onDismiss: () -> Unit,
    onPlayPlaylist: (TopChartPlaylist, Int, Boolean) -> Unit,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onNotRecommended: ((Track) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val sheet = remember { InlineSheetState() }

    // Opened from a sleeve in the Home crate: the sleeve flies in and lands on this cover (see SleeveHandoff).
    val handoff = LocalSleeveHandoff.current
    val arriving = remember(playlist.id) { handoff.claims(playlist.id) }
    val heroCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    if (arriving) {
        // However the flight ends, the cover must never stay out of sight (the wait follows the system's animation speed).
        val context = LocalContext.current
        LaunchedEffect(handoff) {
            delay((3000f * animatorScale(context)).toLong())
            handoff.land()
            handoff.finish()
        }
        DisposableEffect(handoff, sheet) {
            handoff.target = target@{
                val cover = heroCoords[0]?.takeIf { it.isAttached } ?: return@target null
                if (!sheet.placed) return@target null
                // Read through the sheet's layer, the cover stands where that layer was last drawn; taking off how far
                // down it was drawn leaves the place it rests in, which is the same whichever frame that was.
                val at = cover.positionInRoot()
                val rest = Rect(
                    Offset(at.x, at.y - sheet.appliedPx),
                    Size(cover.size.width.toFloat(), cover.size.height.toFloat())
                )
                // It is drawn where the sheet is now: the sheet's own position, as its layer takes it this frame.
                SleeveTarget(rest = rest, live = rest.translate(0f, sheet.offsetPx))
            }
            onDispose {
                handoff.target = null
                handoff.clear()
            }
        }
    }

    InlinePaperSheet(
        onDismissRequest = onDismiss,
        state = sheet,
        containerColor = colors.surface,
        contentColor = colors.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            // Editorial Playlist Hero Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(width = 112.dp, height = 118.dp)) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 10.dp)
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(colors.surfaceContainer)
                        )
                        Top50PlaylistCover(
                            playlist = playlist,
                            resolveCoverResId = resolveCoverResId,
                            showTrackStack = false,
                            compactHeader = true,
                            artPx = if (arriving) SleeveArtRenderer.DEFAULT_PX else null,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .fillMaxSize()
                                .onGloballyPositioned { heroCoords[0] = it }
                                // Out of sight while the sleeve is in the air; it lands on exactly this spot.
                                .graphicsLayer { alpha = if (arriving && handoff.heroHidden) 0f else 1f }
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (playlist.id.startsWith(CRATE_PLAYLIST_PREFIX)) playlist.subtitle else "Top 50 playlist",
                                style = typo.monoMicro.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHigh)
                                    .clickable(role = Role.Button, onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.Close,
                                    contentDescription = "Close playlist",
                                    tint = colors.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = stylizeScriptText(playlist.title, useSerif = true),
                            style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily, fontSize = 23.sp)
                                .forScript(playlist.title),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = playlist.sourceLine,
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${playlist.tracks.size} songs. Tap Play all or pick a song.",
                            style = typo.monoMicro.copy(fontSize = 10.sp),
                            color = colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Play All + Shuffle action bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShabekiKey(
                        onClick = { onPlayPlaylist(playlist, 0, false) },
                        enabled = playlist.tracks.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Play all",
                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    ShabekiKey(
                        finish = KeyFinish.Cap,
                        onClick = { onPlayPlaylist(playlist, 0, true) },
                        enabled = playlist.tracks.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Shuffle",
                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Numbered tracks 01..50
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    playlist.tracks,
                    key = { index, track -> "top50_${playlist.id}_${index}_${track.id}" }
                ) { index, track ->
                    RankedHotTrackRow(
                        rank = index + 1,
                        track = track,
                        isPlayingHere = track.id == activeTrackId,
                        isResolving = track.id == resolvingHotTrackId,
                        resolveCoverResId = resolveCoverResId,
                        onClick = { onPlayPlaylist(playlist, index, false) },
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onStartRadio = onStartRadio,
                        onNotRecommended = onNotRecommended
                    )
                }
            }
        }
    }
}
