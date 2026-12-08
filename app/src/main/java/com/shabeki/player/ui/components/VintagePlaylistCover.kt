package com.shabeki.player.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class VintageCoverStyle(val label: String) {
    AUTO("Auto"),
    BAUHAUS_ORBIT("Orbit"),
    BLUE_NOTE_SPLIT("Split"),
    SUNSET_OBI("Sunset"),
    REEL_TO_REEL("Reels"),
    WAVE_LEDGER("Waves"),
    KILN_ABSTRACT("Pebbles"),
    CONTACT_MOSAIC("Mosaic");

    companion object {
        val concreteStyles = entries.filter { it != AUTO }
        private val proceduralStyles = concreteStyles.filter { it != CONTACT_MOSAIC }

        fun defaultFor(playlistId: String, playlistName: String): VintageCoverStyle {
            var hash = 2166136261u
            for (ch in playlistName) {
                hash = (hash xor ch.code.toUInt()) * 16777619u
            }
            for (ch in playlistId) {
                hash = (hash xor ch.code.toUInt()) * 16777619u
            }
            val mixed = ((hash shr 16) xor hash).toInt() and 0x7fffffff
            return proceduralStyles[mixed % proceduralStyles.size]
        }
    }
}

object PlaylistCoverStyleStore {
    private const val PREFS_NAME = "shabeki_playlist_covers"
    private const val PREFIX = "style_"

    private val _styles = MutableStateFlow<Map<String, VintageCoverStyle>>(emptyMap())
    @Volatile
    private var loaded = false

    fun observe(context: Context): StateFlow<Map<String, VintageCoverStyle>> {
        ensureLoaded(context.applicationContext)
        return _styles.asStateFlow()
    }

    fun setStyle(context: Context, playlistId: String, style: VintageCoverStyle) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (style == VintageCoverStyle.AUTO) {
            prefs.edit().remove("$PREFIX$playlistId").apply()
            _styles.value = _styles.value - playlistId
        } else {
            prefs.edit().putString("$PREFIX$playlistId", style.name).apply()
            _styles.value = _styles.value + (playlistId to style)
        }
    }

    fun cycleStyle(context: Context, playlist: ShabekiPlaylist): VintageCoverStyle {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val current = _styles.value[playlist.id] ?: VintageCoverStyle.AUTO
        val order = VintageCoverStyle.entries
        val next = order[(order.indexOf(current) + 1) % order.size]
        setStyle(appCtx, playlist.id, next)
        return next
    }

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val parsed = buildMap {
                prefs.all.forEach { (k, v) ->
                    if (k.startsWith(PREFIX) && v is String) {
                        val id = k.removePrefix(PREFIX)
                        val style = VintageCoverStyle.entries.firstOrNull { it.name == v }
                        if (style != null && style != VintageCoverStyle.AUTO) {
                            put(id, style)
                        }
                    }
                }
            }
            _styles.value = parsed
            loaded = true
        }
    }
}

internal data class PressingColorway(
    val paper: Color,
    val accent: Color,
    val secondary: Color,
    val ink: Color
)

internal val PRESSING_COLORWAYS = listOf(
    PressingColorway(
        paper = Color(0xFFECE2CF),
        accent = Color(0xFFBF5335),
        secondary = Color(0xFFD19D56),
        ink = Color(0xFF23201D)
    ),
    PressingColorway(
        paper = Color(0xFFE9E2D4),
        accent = Color(0xFF2D4963),
        secondary = Color(0xFFCFA15A),
        ink = Color(0xFF1A1D21)
    ),
    PressingColorway(
        paper = Color(0xFFEAE2D3),
        accent = Color(0xFF3D594B),
        secondary = Color(0xFFB9573A),
        ink = Color(0xFF1E2420)
    ),
    PressingColorway(
        paper = Color(0xFFEDE4D4),
        accent = Color(0xFF6E3538),
        secondary = Color(0xFFC89B54),
        ink = Color(0xFF201B1B)
    ),
    PressingColorway(
        paper = Color(0xFF2A2522),
        accent = Color(0xFFC89B54),
        secondary = Color(0xFF8E412E),
        ink = Color(0xFFEDE4D4)
    ),
    PressingColorway(
        paper = Color(0xFF28364A),
        accent = Color(0xFFC95638),
        secondary = Color(0xFF859987),
        ink = Color(0xFFEDE4D6)
    )
)

/**
 * Handcrafted mid-century archival vinyl sleeve artwork for playlists.
 * Combines modernist Swiss/Tokyo geometric Canvas motifs, subtle LP cardboard ring wear,
 * and an optional 2x2 track contact sheet mode while gracefully adapting from 40dp to 140dp.
 */
@Composable
fun VintagePlaylistCover(
    playlist: ShabekiPlaylist,
    resolveCoverResId: (String?) -> Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    styleOverride: VintageCoverStyle? = null
) {
    val context = LocalContext.current
    val storedStyles by PlaylistCoverStyleStore.observe(context).collectAsState()
    val effectiveStyle = remember(playlist.id, storedStyles, styleOverride) {
        styleOverride ?: storedStyles[playlist.id] ?: VintageCoverStyle.AUTO
    }
    val palette = remember(playlist.id, playlist.name) {
        val seed = abs((playlist.id + playlist.name).hashCode())
        PRESSING_COLORWAYS[seed % PRESSING_COLORWAYS.size]
    }
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val catalogTag = remember(playlist.id, playlist.name) {
        val prefix = playlist.name.filter { it.isLetter() }.take(2).uppercase().ifBlank { "LP" }
        val num = (abs(playlist.id.hashCode()) % 89 + 10)
        "$prefix-$num"
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (effectiveStyle == VintageCoverStyle.AUTO) colors.surfaceContainerHigh else palette.paper)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(cornerRadius))
    ) {
        val showMicroStamp = maxWidth >= 66.dp

        AnimatedContent(
            targetState = effectiveStyle,
            transitionSpec = {
                (scaleIn(initialScale = 0.92f, animationSpec = tween(220)) + fadeIn(tween(220))) togetherWith
                    (scaleOut(targetScale = 0.94f, animationSpec = tween(150)) + fadeOut(tween(150)))
            },
            label = "vintagePlaylistCoverStyle"
        ) { style ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (style) {
                    VintageCoverStyle.AUTO -> {
                        AutoPlaylistCoverGrid(
                            playlist = playlist,
                            resolveCoverResId = resolveCoverResId
                        )
                    }

                    VintageCoverStyle.CONTACT_MOSAIC -> {
                        ContactMosaicArtwork(
                            playlist = playlist,
                            palette = palette,
                            resolveCoverResId = resolveCoverResId
                        )
                    }

                    VintageCoverStyle.SUNSET_OBI -> {
                        SunsetObiArtwork(
                            palette = palette,
                            catalogTag = catalogTag,
                            showMicroText = showMicroStamp,
                            typo = typo
                        )
                    }

                    else -> {
                        ProceduralGeometricArtwork(
                            style = style,
                            palette = palette,
                            catalogTag = catalogTag,
                            playlistName = playlist.name,
                            showMicroText = showMicroStamp
                        )
                    }
                }

                if (style != VintageCoverStyle.AUTO) {
                    if (showMicroStamp && style != VintageCoverStyle.SUNSET_OBI) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.ink.copy(alpha = 0.82f))
                                .padding(horizontal = 4.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = catalogTag,
                                style = typo.monoMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = palette.paper,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoPlaylistCoverGrid(
    playlist: ShabekiPlaylist,
    resolveCoverResId: (String?) -> Int
) {
    val colors = LocalShabekiColors.current
    val tracks = remember(playlist.tracks) {
        playlist.tracks
            .distinctBy { track ->
                track.album.takeIf { it.isNotBlank() }
                    ?: track.artworkUri
                    ?: track.localCoverRes
                    ?: track.id
            }
            .take(4)
    }

    when {
        tracks.isEmpty() -> {
            CalmInitialCoverTile(title = playlist.name)
        }
        tracks.size == 1 -> {
            TrackCoverImage(
                track = tracks.first(),
                resolveCoverResId = resolveCoverResId,
                contentDescription = playlist.name,
                modifier = Modifier.fillMaxSize(),
                targetSizePx = 480
            )
        }
        else -> {
            val topLeft = tracks[0]
            val topRight = tracks.getOrNull(1)
            val botLeft = tracks.getOrNull(2)
            val botRight = tracks.getOrNull(3)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.surface),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    MosaicTile(track = topLeft, tint = null, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
                    if (topRight != null) {
                        MosaicTile(track = topRight, tint = null, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
                    } else {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(colors.surfaceContainerHigh))
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    if (botLeft != null) {
                        MosaicTile(track = botLeft, tint = null, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
                    } else {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(colors.surfaceContainerHigh))
                    }
                    if (botRight != null) {
                        MosaicTile(track = botRight, tint = null, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
                    } else {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(colors.surfaceContainerHigh))
                    }
                }
            }
        }
    }
}

@Composable
private fun SunsetObiArtwork(
    palette: PressingColorway,
    catalogTag: String,
    showMicroText: Boolean,
    typo: com.shabeki.player.ui.theme.ShabekiTypography
) {
    Row(modifier = Modifier.fillMaxSize()) {
        // Left Japanese OBI band
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(if (showMicroText) 18.dp else 11.dp)
                .background(palette.accent)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (showMicroText) {
                Text(
                    text = "L\nP",
                    style = typo.monoMicro.copy(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold),
                    color = palette.paper
                )
                Text(
                    text = catalogTag.takeLast(2),
                    style = typo.monoMicro.copy(fontSize = 10.sp),
                    color = palette.paper
                )
            }
        }
        // Setting sun & engraved staff rulings
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(palette.paper)
        ) {
            val w = size.width
            val h = size.height
            drawCircle(
                color = palette.secondary,
                radius = w * 0.32f,
                center = Offset(w * 0.56f, h * 0.39f)
            )
            drawCircle(
                color = palette.ink,
                radius = w * 0.08f,
                center = Offset(w * 0.56f, h * 0.39f)
            )
            // Horizontal acoustic horizon rulings across lower third
            for (line in 0..4) {
                val y = h * (0.64f + line * 0.068f)
                drawLine(
                    color = palette.ink.copy(alpha = if (line == 0) 0.85f else 0.35f),
                    start = Offset(w * 0.08f, y),
                    end = Offset(w * 0.92f, y),
                    strokeWidth = if (line == 0) 2.2f else 1.2f
                )
            }
        }
    }
}

@Composable
private fun ContactMosaicArtwork(
    playlist: ShabekiPlaylist,
    palette: PressingColorway,
    resolveCoverResId: (String?) -> Int
) {
    val tracks = playlist.tracks.distinctBy { it.album.ifBlank { it.id } }.take(4)
    if (tracks.isEmpty()) {
        ProceduralGeometricArtwork(
            style = VintageCoverStyle.BLUE_NOTE_SPLIT,
            palette = palette,
            catalogTag = "00",
            playlistName = playlist.name,
            showMicroText = false
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.ink)
            .padding(1.5.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        val topLeft = tracks[0]
        val topRight = tracks.getOrNull(1)
        val botLeft = tracks.getOrNull(2)
        val botRight = tracks.getOrNull(3)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            MosaicTile(track = topLeft, tint = palette.accent, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
            if (topRight != null) {
                MosaicTile(track = topRight, tint = palette.secondary, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(palette.secondary))
            }
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            if (botLeft != null) {
                MosaicTile(track = botLeft, tint = palette.secondary, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(palette.accent))
            }
            if (botRight != null) {
                MosaicTile(track = botRight, tint = palette.accent, resolveCoverResId = resolveCoverResId, modifier = Modifier.weight(1f))
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(palette.paper))
            }
        }
    }
}

@Composable
private fun MosaicTile(
    track: com.shabeki.player.data.model.Track,
    tint: Color?,
    resolveCoverResId: (String?) -> Int,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxHeight()) {
        TrackCoverImage(
            track = track,
            resolveCoverResId = resolveCoverResId,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            targetSizePx = 280
        )
        if (tint != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tint.copy(alpha = 0.22f))
            )
        }
    }
}

@Composable
private fun ProceduralGeometricArtwork(
    style: VintageCoverStyle,
    palette: PressingColorway,
    catalogTag: String,
    playlistName: String,
    showMicroText: Boolean
) {
    val typo = LocalShabekiTypography.current
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.paper)
        ) {
            val w = size.width
            val h = size.height
            when (style) {
                VintageCoverStyle.BAUHAUS_ORBIT -> {
                    drawCircle(
                        color = palette.accent,
                        radius = w * 0.36f,
                        center = Offset(w * 0.36f, h * 0.42f)
                    )
                    drawCircle(
                        color = palette.secondary.copy(alpha = 0.90f),
                        radius = w * 0.21f,
                        center = Offset(w * 0.68f, h * 0.65f)
                    )
                    drawCircle(
                        color = palette.ink,
                        radius = w * 0.30f,
                        center = Offset(w * 0.56f, h * 0.50f),
                        style = Stroke(width = (w * 0.03f).coerceAtLeast(1.4f))
                    )
                    drawLine(
                        color = palette.ink,
                        start = Offset(w * 0.10f, h * 0.84f),
                        end = Offset(w * 0.90f, h * 0.16f),
                        strokeWidth = (w * 0.024f).coerceAtLeast(1.2f)
                    )
                }

                VintageCoverStyle.BLUE_NOTE_SPLIT -> {
                    drawRect(
                        color = palette.accent,
                        topLeft = Offset.Zero,
                        size = Size(w * 0.58f, h)
                    )
                    drawRect(
                        color = palette.secondary,
                        topLeft = Offset(w * 0.58f, 0f),
                        size = Size(w * 0.42f, h * 0.56f)
                    )
                    drawRect(
                        color = palette.ink,
                        topLeft = Offset(w * 0.54f, h * 0.14f),
                        size = Size(w * 0.04f, h * 0.72f)
                    )
                    drawCircle(
                        color = palette.paper,
                        radius = w * 0.15f,
                        center = Offset(w * 0.31f, h * 0.66f)
                    )
                }

                VintageCoverStyle.REEL_TO_REEL -> {
                    drawRect(color = palette.ink, topLeft = Offset.Zero, size = size)
                    drawRoundRect(
                        color = palette.paper.copy(alpha = 0.10f),
                        topLeft = Offset(w * 0.08f, h * 0.14f),
                        size = Size(w * 0.84f, h * 0.56f),
                        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                    )
                    val rRadius = w * 0.17f
                    val leftCenter = Offset(w * 0.31f, h * 0.42f)
                    val rightCenter = Offset(w * 0.69f, h * 0.42f)
                    listOf(leftCenter, rightCenter).forEachIndexed { reelIdx, center ->
                        drawCircle(color = palette.secondary, radius = rRadius, center = center)
                        drawCircle(color = palette.ink, radius = rRadius * 0.32f, center = center)
                        for (s in 0..2) {
                            val angle = ((s * 120f + reelIdx * 24f) * PI / 180.0)
                            drawLine(
                                color = palette.ink,
                                start = Offset(
                                    center.x + (rRadius * 0.35f * cos(angle)).toFloat(),
                                    center.y + (rRadius * 0.35f * sin(angle)).toFloat()
                                ),
                                end = Offset(
                                    center.x + (rRadius * 0.88f * cos(angle)).toFloat(),
                                    center.y + (rRadius * 0.88f * sin(angle)).toFloat()
                                ),
                                strokeWidth = (w * 0.03f).coerceAtLeast(1.4f),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    // Tape ribbon bridge across heads
                    drawLine(
                        color = palette.accent,
                        start = Offset(leftCenter.x - rRadius, h * 0.78f),
                        end = Offset(rightCenter.x + rRadius, h * 0.78f),
                        strokeWidth = (w * 0.035f).coerceAtLeast(1.6f),
                        cap = StrokeCap.Round
                    )
                }

                VintageCoverStyle.WAVE_LEDGER -> {
                    drawRect(color = palette.accent.copy(alpha = 0.14f), topLeft = Offset.Zero, size = size)
                    for (r in 1..4) {
                        val y = h * (r / 5f)
                        drawLine(
                            color = palette.ink.copy(alpha = 0.16f),
                            start = Offset(w * 0.08f, y),
                            end = Offset(w * 0.92f, y),
                            strokeWidth = 1f
                        )
                    }
                    val path = Path()
                    val steps = 36
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val x = w * (0.08f + t * 0.84f)
                        val env = sin(t * PI).toFloat()
                        val y = h * 0.5f + sin(t * PI * 4.5).toFloat() * (h * 0.25f) * env
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = palette.accent,
                        style = Stroke(width = (w * 0.045f).coerceAtLeast(2f), cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = palette.secondary,
                        radius = w * 0.06f,
                        center = Offset(w * 0.50f, h * 0.50f)
                    )
                }

                VintageCoverStyle.KILN_ABSTRACT -> {
                    drawOval(
                        color = palette.accent,
                        topLeft = Offset(w * 0.08f, h * 0.14f),
                        size = Size(w * 0.62f, h * 0.50f)
                    )
                    drawOval(
                        color = palette.secondary,
                        topLeft = Offset(w * 0.34f, h * 0.42f),
                        size = Size(w * 0.56f, h * 0.46f)
                    )
                    drawCircle(
                        color = palette.ink.copy(alpha = 0.86f),
                        radius = w * 0.15f,
                        center = Offset(w * 0.32f, h * 0.64f)
                    )
                }

                else -> {
                    drawCircle(color = palette.accent, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.5f))
                }
            }
        }

        if (showMicroText && style == VintageCoverStyle.BLUE_NOTE_SPLIT) {
            Text(
                text = playlistName.take(8).uppercase(),
                style = typo.monoMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = palette.paper,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
        }
    }
}
