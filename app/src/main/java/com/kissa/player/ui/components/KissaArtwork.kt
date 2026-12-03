package com.kissa.player.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.ui.theme.NewsreaderFamily
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.LocalAudioCoverRequest
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

/**
 * Shared artwork renderer supporting local embedded audio thumbnails, remote album art URLs,
 * bundled archival drawables, and a lightweight zero-Canvas monogram placeholder when missing/loading.
 */
@Composable
fun TrackCoverImage(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    targetSizePx: Int = 180
) {
    val context = LocalContext.current
    val bundledRes = remember(track?.localCoverRes) { resolveCoverResId(track?.localCoverRes) }
    var loadFailed by remember(track?.id, track?.artworkUri) { mutableStateOf(false) }
    var showMonogram by remember(track?.id, track?.artworkUri) { mutableStateOf(true) }

    when {
        bundledRes != 0 -> {
            Image(
                painter = painterResource(id = bundledRes),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier.fillMaxSize()
            )
        }
        track != null && track.sourceType == SourceType.LOCAL && track.mediaUri.isNotBlank() && !loadFailed -> {
            val bucket = if (targetSizePx <= 220) "thumb" else "hi"
            val cacheKey = track.albumId?.takeIf { it > 0L }?.let { "album_${bucket}_$it" }
                ?: "track_${bucket}_${track.id}"
            Box(modifier = modifier.fillMaxSize()) {
                if (showMonogram) {
                    MonogramVinylPlaceholder(track = track)
                }
                AsyncImage(
                    model = remember(track.id, track.albumId, track.artworkUri, track.localFilePath, targetSizePx) {
                        ImageRequest.Builder(context)
                            .data(
                                LocalAudioCoverRequest(
                                    trackContentUri = track.mediaUri,
                                    albumArtUri = track.artworkUri,
                                    albumId = track.albumId,
                                    targetSizePx = targetSizePx,
                                    localFilePath = track.localFilePath
                                )
                            )
                            .size(targetSizePx)
                            .memoryCacheKey(cacheKey)
                            .diskCacheKey(cacheKey)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onSuccess = { showMonogram = false },
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        track?.artworkUri != null && !loadFailed -> {
            Box(modifier = modifier.fillMaxSize()) {
                if (showMonogram) {
                    MonogramVinylPlaceholder(track = track)
                }
                AsyncImage(
                    model = remember(track.artworkUri, targetSizePx) {
                        ImageRequest.Builder(context)
                            .data(track.artworkUri)
                            .size(targetSizePx)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onSuccess = { showMonogram = false },
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        else -> {
            MonogramVinylPlaceholder(track = track, modifier = modifier)
        }
    }
}

@Composable
fun MonogramVinylPlaceholder(
    track: Track?,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val sleevePalette = remember {
        listOf(
            Color(0xFF0C6970),
            Color(0xFF22594F),
            Color(0xFF3E5A68),
            Color(0xFF4F5D4E),
            Color(0xFF5D4648),
            Color(0xFF514B66),
            Color(0xFF6B5842),
            Color(0xFF2D4963)
        )
    }
    val seedIdx = remember(track?.artist, track?.title) {
        val raw = "${track?.artist.orEmpty()}|${track?.title.orEmpty()}".hashCode()
        kotlin.math.abs(raw) % sleevePalette.size
    }
    val swatch = sleevePalette[seedIdx]
    val sleeveBg = lerp(colors.surfaceContainerHigh, swatch, if (colors.isDark) 0.34f else 0.16f)
    val monogram = remember(track?.album, track?.title) {
        (track?.album?.firstOrNull() ?: track?.title?.firstOrNull() ?: 'S').uppercaseChar().toString()
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(sleeveBg)
    ) {
        val showEditorialSleeve = maxWidth >= 92.dp && track != null
        if (showEditorialSleeve && track != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(11.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 22.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(swatch.copy(alpha = if (colors.isDark) 0.9f else 0.78f))
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stylizeScriptText(track.title, useSerif = true),
                        style = typo.editorialSubhead.copy(
                            fontFamily = NewsreaderFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 18.sp
                        ).forScript(track.title, useSerif = true),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(track.artist),
                        style = typo.body.copy(fontSize = 11.5.sp).forScript(track.artist),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.72f)
                        .clip(CircleShape)
                        .background(colors.vinylBody.copy(alpha = 0.88f))
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.46f)
                            .clip(CircleShape)
                            .background(swatch.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = monogram,
                            style = typo.editorialSubhead.copy(fontSize = 14.sp),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
