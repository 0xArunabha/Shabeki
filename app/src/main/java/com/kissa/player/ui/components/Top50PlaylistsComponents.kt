package com.kissa.player.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kissa.player.data.model.TopChartPlaylist
import com.kissa.player.data.model.Track
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
            title = "Top 50 Charts",
            sourceLine = "World, India & global chart playlists · Tap to open all 50 songs",
            canSeeAll = false,
            onSeeAll = {},
            icon = Icons.AutoMirrored.Rounded.QueueMusic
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
    val colors = LocalKissaColors.current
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
                            .paperGrainBackground(alpha = 0.05f)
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val isPlaylistPlaying = remember(playlist.id, playlist.tracks, activeTrackId) {
        activeTrackId != null && playlist.tracks.any { it.id == activeTrackId }
    }
    val secondaryColor = remember(playlist.secondaryHex) { Color(playlist.secondaryHex) }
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
            .kissaTactilePress(pressedScale = 0.96f)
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
                    .background(secondaryColor.copy(alpha = 0.45f))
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
                    .background(secondaryColor.copy(alpha = 0.72f))
                    .border(
                        width = 1.dp,
                        color = Color(0xFFF6EFE6).copy(alpha = 0.22f),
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
                        color = if (isPlaylistPlaying) colors.primary else Color(0xFFF6EFE6).copy(alpha = 0.24f),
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
                            imageVector = Icons.Rounded.PlayArrow,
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
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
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
                    "${playlist.tracks.size} songs · $previewArtists"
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
 * Bespoke editorial vinyl-jacket cover for Top 50 Chart playlists with region-specific Canvas
 * geometry, Newsreader "50" numeral, and overlapping mini album thumbnails from the chart's top songs.
 */
@Composable
fun Top50PlaylistCover(
    playlist: TopChartPlaylist,
    resolveCoverResId: (String?) -> Int,
    modifier: Modifier = Modifier,
    showTrackStack: Boolean = true,
    compactHeader: Boolean = false
) {
    val primary = remember(playlist.accentHex) { Color(playlist.accentHex) }
    val secondary = remember(playlist.secondaryHex) { Color(playlist.secondaryHex) }
    val cream = Color(0xFFF6EFE6)
    val warmGold = Color(0xFFE7C28D)

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(primary, secondary),
                    start = Offset(0f, 0f),
                    end = Offset(480f, 520f)
                )
            )
            .paperGrainBackground(alpha = 0.085f)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle warm radial glow in top-right quadrant
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(cream.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.16f),
                    radius = size.minDimension * 0.72f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.16f),
                radius = size.minDimension * 0.72f
            )

            drawRegionArtwork(
                regionCode = playlist.regionCode.uppercase(),
                inkColor = cream,
                accentColor = warmGold
            )

            // Collectible inner hairline sleeve frame
            val inset = 6.dp.toPx()
            drawRoundRect(
                color = cream.copy(alpha = 0.22f),
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
        }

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
                    text = if (compactHeader) "CHART" else "PLAYLIST",
                    color = warmGold,
                    fontSize = if (compactHeader) 8.sp else 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .border(0.75.dp, cream.copy(alpha = 0.24f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${playlist.tracks.size.coerceAtLeast(50)} SONGS",
                        color = cream.copy(alpha = 0.92f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                }
            }

            // Center graphic typography: Region title + oversized serif italic "50"
            Column(verticalArrangement = Arrangement.spacedBy((-6).dp)) {
                Text(
                    text = playlist.regionCode.uppercase(),
                    color = warmGold,
                    fontSize = if (compactHeader) 10.sp else 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "TOP",
                        color = cream.copy(alpha = 0.88f),
                        fontSize = if (compactHeader) 12.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(bottom = if (compactHeader) 6.dp else 8.dp)
                    )
                    Text(
                        text = "50",
                        color = cream,
                        fontFamily = NewsreaderFamily,
                        fontStyle = FontStyle.Italic,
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
                                .background(primary)
                                .border(1.dp, cream.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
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

private fun DrawScope.drawRegionArtwork(
    regionCode: String,
    inkColor: Color,
    accentColor: Color
) {
    val cx = size.width * 0.74f
    val cy = size.height * 0.46f
    val r = size.minDimension * 0.34f
    val strokeThin = 1.1.dp.toPx()
    val strokeMed = 1.6.dp.toPx()

    when (regionCode) {
        "WORLD" -> {
            drawCircle(
                color = inkColor.copy(alpha = 0.16f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
            drawOval(
                color = inkColor.copy(alpha = 0.14f),
                topLeft = Offset(cx - r * 0.48f, cy - r),
                size = Size(r * 0.96f, r * 2f),
                style = Stroke(width = strokeThin)
            )
            drawLine(
                color = accentColor.copy(alpha = 0.24f),
                start = Offset(cx - r, cy),
                end = Offset(cx + r, cy),
                strokeWidth = strokeThin
            )
            drawLine(
                color = inkColor.copy(alpha = 0.12f),
                start = Offset(cx - r * 0.86f, cy - r * 0.46f),
                end = Offset(cx + r * 0.86f, cy - r * 0.46f),
                strokeWidth = strokeThin
            )
            drawLine(
                color = inkColor.copy(alpha = 0.12f),
                start = Offset(cx - r * 0.86f, cy + r * 0.46f),
                end = Offset(cx + r * 0.86f, cy + r * 0.46f),
                strokeWidth = strokeThin
            )
        }
        "INDIA" -> {
            // Concentric chakra/mandala rings with 12 spokes
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
            drawCircle(
                color = inkColor.copy(alpha = 0.16f),
                radius = r * 0.56f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeThin)
            )
            for (i in 0 until 12) {
                val angle = (i * 30.0) * PI / 180.0
                val x1 = cx + cos(angle).toFloat() * (r * 0.24f)
                val y1 = cy + sin(angle).toFloat() * (r * 0.24f)
                val x2 = cx + cos(angle).toFloat() * r
                val y2 = cy + sin(angle).toFloat() * r
                drawLine(
                    color = inkColor.copy(alpha = 0.15f),
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = strokeThin
                )
            }
        }
        "POP" -> {
            // Four-point pop starburst & concentric soundwave rings
            drawCircle(
                color = inkColor.copy(alpha = 0.15f),
                radius = r * 0.92f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeThin)
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.20f),
                radius = r * 0.48f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
            val starPath = Path().apply {
                moveTo(cx, cy - r * 1.15f)
                quadraticTo(cx, cy, cx + r * 1.15f, cy)
                quadraticTo(cx, cy, cx, cy + r * 1.15f)
                quadraticTo(cx, cy, cx - r * 1.15f, cy)
                quadraticTo(cx, cy, cx, cy - r * 1.15f)
                close()
            }
            drawPath(starPath, color = accentColor.copy(alpha = 0.18f), style = Stroke(width = strokeMed))
        }
        "USA" -> {
            // Varsity stripes + geometric circle badge
            for (i in 0..3) {
                val offset = i * 9.dp.toPx()
                drawLine(
                    color = inkColor.copy(alpha = if (i % 2 == 0) 0.15f else 0.08f),
                    start = Offset(size.width * 0.42f + offset, 0f),
                    end = Offset(size.width, size.height * 0.62f - offset * 0.4f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = accentColor.copy(alpha = 0.20f),
                radius = r * 0.62f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
        }
        "UK" -> {
            // Crisp geometric radial rosette lines
            for (deg in listOf(0f, 45f, 90f, 135f)) {
                val rad = deg * PI.toFloat() / 180f
                val dx = cos(rad) * r * 1.05f
                val dy = sin(rad) * r * 1.05f
                drawLine(
                    color = inkColor.copy(alpha = 0.16f),
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = strokeThin
                )
            }
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = r * 0.85f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
        }
        "JAPAN" -> {
            // Rising sun disc glow & delicate torii horizontal lintel
            drawCircle(
                color = accentColor.copy(alpha = 0.18f),
                radius = r * 0.68f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = inkColor.copy(alpha = 0.14f),
                radius = r * 0.98f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeThin)
            )
        }
        else -> {
            drawCircle(
                color = inkColor.copy(alpha = 0.16f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = strokeMed)
            )
            drawCircle(
                color = inkColor.copy(alpha = 0.11f),
                radius = r * 0.62f,
                center = Offset(cx, cy),
                style = Stroke(width = strokeThin)
            )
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val secondaryColor = remember(playlist.secondaryHex) { Color(playlist.secondaryHex) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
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
                    Box(modifier = Modifier.size(width = 112.dp, height = 116.dp)) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 10.dp)
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(secondaryColor.copy(alpha = 0.65f))
                        )
                        Top50PlaylistCover(
                            playlist = playlist,
                            resolveCoverResId = resolveCoverResId,
                            showTrackStack = false,
                            compactHeader = true,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFF6EFE6).copy(alpha = 0.25f), RoundedCornerShape(12.dp))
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
                                text = "TOP 50 PLAYLIST · ${playlist.regionCode}",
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
                                    imageVector = Icons.Rounded.Close,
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
                            text = "${playlist.tracks.size} tracks · Tap Play All or any cut",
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
                    Button(
                        onClick = { onPlayPlaylist(playlist, 0, false) },
                        enabled = playlist.tracks.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Play All",
                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    OutlinedButton(
                        onClick = { onPlayPlaylist(playlist, 0, true) },
                        enabled = playlist.tracks.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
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
