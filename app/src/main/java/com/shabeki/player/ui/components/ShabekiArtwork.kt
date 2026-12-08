package com.shabeki.player.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.LocalAudioCoverRequest
import com.shabeki.player.data.source.resolveArtworkDisplayUrl
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily

/**
 * Shared artwork renderer supporting local embedded audio thumbnails, remote album art URLs,
 * bundled archival drawables, and a lightweight zero-Canvas monogram placeholder when missing/loading.
 *
 * Pass [richFallback] on large covers (Now playing) to print a generated jacket instead of the
 * plain monogram tile when a track has no artwork. Keep it off in lists so rows stay cheap.
 * [richParallax] lets that jacket drift with tilt.
 */
@Composable
fun TrackCoverImage(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    targetSizePx: Int = 360,
    showPlaceholder: Boolean = true,
    onImageReady: (() -> Unit)? = null,
    richFallback: Boolean = false,
    richParallax: () -> Offset = NoParallax
) {
    val context = LocalContext.current
    val bundledRes = remember(track?.localCoverRes) { resolveCoverResId(track?.localCoverRes) }
    var loadFailed by remember(track?.id, track?.artworkUri) { mutableStateOf(false) }
    var fallbackToRawUrl by remember(track?.id, track?.artworkUri) { mutableStateOf(false) }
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
            val bucket = when {
                targetSizePx <= 240 -> "thumb"
                targetSizePx <= 560 -> "med"
                else -> "hi"
            }
            val cacheKey = track.albumId?.takeIf { it > 0L }?.let { "album_${bucket}_$it" }
                ?: "track_${bucket}_${track.id}"
            Box(modifier = modifier.fillMaxSize()) {
                if (showPlaceholder && showMonogram) {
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
            val resolvedUrl = remember(track.artworkUri, targetSizePx, fallbackToRawUrl) {
                if (fallbackToRawUrl) track.artworkUri
                else resolveArtworkDisplayUrl(track.artworkUri, targetSizePx) ?: track.artworkUri
            }
            Box(modifier = modifier.fillMaxSize()) {
                if (showPlaceholder && showMonogram) {
                    MonogramVinylPlaceholder(track = track)
                }
                AsyncImage(
                    model = remember(resolvedUrl, targetSizePx) {
                        ImageRequest.Builder(context)
                            .data(resolvedUrl)
                            .size(targetSizePx)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onSuccess = { showMonogram = false },
                    onError = {
                        if (!fallbackToRawUrl && resolvedUrl != track.artworkUri) {
                            fallbackToRawUrl = true
                        } else {
                            loadFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        richFallback -> {
            GenerativeTrackJacket(
                track = track,
                modifier = modifier.fillMaxSize(),
                parallax = richParallax
            )
        }
        else -> {
            MonogramVinylPlaceholder(track = track, modifier = modifier)
        }
    }

    if (onImageReady != null) {
        // Ready once the cover shows what it will keep showing: the loaded art, a bundled
        // drawable, or the placeholder when there is no art (or it failed to load).
        val loadsAsync = bundledRes == 0 && track != null && !loadFailed && (
            (track.sourceType == SourceType.LOCAL && track.mediaUri.isNotBlank()) ||
                track.artworkUri != null
            )
        val ready = !loadsAsync || !showMonogram
        val latestOnImageReady by rememberUpdatedState(onImageReady)
        LaunchedEffect(track?.id, ready) {
            if (ready) latestOnImageReady()
        }
    }
}

/**
 * Calm flat Lagoon fallback cover displaying a single uppercase initial on a muted surface.
 */
@Composable
fun CalmInitialCoverTile(
    title: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val initial = remember(title) {
        title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "S"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceContainerHigh)
            .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        val fontSize = ((minWidth.value.coerceAtMost(minHeight.value)) * 0.40f)
            .coerceIn(13f, 30f)
            .sp
        Text(
            text = initial,
            style = typo.editorialSubhead.copy(
                fontFamily = NewsreaderFamily,
                fontWeight = FontWeight.Medium,
                fontSize = fontSize,
                lineHeight = fontSize
            ),
            color = colors.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun MonogramVinylPlaceholder(
    track: Track?,
    modifier: Modifier = Modifier
) {
    val label = remember(track?.album, track?.title) {
        track?.album?.takeIf { it.isNotBlank() } ?: track?.title.orEmpty().ifBlank { "S" }
    }
    CalmInitialCoverTile(title = label, modifier = modifier)
}
