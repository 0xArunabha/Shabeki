package com.kissa.player.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val monogram = remember(track?.album, track?.title) {
        (track?.album?.firstOrNull() ?: track?.title?.firstOrNull() ?: 'S').uppercaseChar().toString()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceContainerHighest),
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
                    .background(colors.primary.copy(alpha = 0.90f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    style = typo.editorialSubhead.copy(fontSize = 14.sp),
                    color = colors.onPrimary
                )
            }
        }
    }
}
