package com.shabeki.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Parallax provider used when a jacket is not reacting to tilt. */
internal val NoParallax: () -> Offset = { Offset.Zero }

@Immutable
private data class JacketSpec(
    val style: Int,
    val colorway: PressingColorway,
    val catalog: String,
    val mirror: Boolean,
    val r1: Float,
    val r2: Float
)

private const val JACKET_STYLE_COUNT = 6

private fun buildJacketSpec(seedKey: String): JacketSpec {
    var hash = 2166136261u
    for (ch in seedKey) {
        hash = (hash xor ch.code.toUInt()) * 16777619u
    }
    val mixed = ((hash shr 15) xor hash).toInt() and 0x7fffffff
    val rnd = Random(mixed)
    val colorway = PRESSING_COLORWAYS[mixed % PRESSING_COLORWAYS.size]
    val style = (mixed / 7) % JACKET_STYLE_COUNT
    val prefix = seedKey.filter { it.isLetter() }.take(2).uppercase().ifBlank { "SB" }
    return JacketSpec(
        style = style,
        colorway = colorway,
        catalog = "$prefix-${10 + (mixed % 89)}",
        mirror = rnd.nextBoolean(),
        r1 = rnd.nextFloat(),
        r2 = rnd.nextFloat()
    )
}

private fun easeOutCubic(t: Float): Float {
    val u = 1f - t
    return 1f - u * u * u
}

/**
 * Print-style jacket generated from the record's own metadata, used when a track has no artwork.
 * The same album always gets the same jacket. Shapes print in once, then drift with [parallax]
 * at different depths so the jacket feels like layered card rather than a flat tile.
 */
@Composable
fun GenerativeJacket(
    seedKey: String,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
    parallax: () -> Offset = NoParallax
) {
    val typo = LocalShabekiTypography.current
    val reduceMotion = rememberReduceMotion()
    val spec = remember(seedKey) { buildJacketSpec(seedKey) }
    val cw = spec.colorway
    val reveal = remember(seedKey) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(seedKey, reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, tween(durationMillis = 1050, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val w = maxWidth
        val showType = w >= 96.dp
        // Its own layer: the print-in and the parallax redraw it, but not the type over it.
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            drawJacketGraphic(spec, reveal.value, parallax())
        }
        if (showType) {
            val titleSp = (w.value * 0.078f).coerceIn(11f, 26f)
            val artistSp = (w.value * 0.036f).coerceIn(10f, 13f)
            val pad = w * 0.06f
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.74f)
                    .height(maxHeight * 0.22f)
                    .padding(start = pad),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stylizeScriptText(title, useSerif = true),
                    style = typo.trackHeadline.copy(
                        fontSize = titleSp.sp,
                        lineHeight = (titleSp * 1.16f).sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    ).forScript(title, useSerif = true),
                    color = cw.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = stylizeScriptText(artist.uppercase()),
                        style = typo.uiMicro.copy(
                            fontSize = artistSp.sp,
                            lineHeight = (artistSp * 1.3f).sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.1.sp
                        ).forScript(artist),
                        color = cw.ink.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (w >= 150.dp) {
                Text(
                    text = spec.catalog,
                    style = typo.monoMicro.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                    color = cw.ink.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = pad, bottom = maxHeight * 0.05f)
                )
            }
        }
        PaperGrainOverlay(
            alpha = 0.07f,
            forceDarkContrast = cw.paper.luminance() < 0.3f
        )
    }
}

/** Generated jacket for a [Track]: the same album always prints the same jacket. */
@Composable
internal fun GenerativeTrackJacket(
    track: Track?,
    modifier: Modifier = Modifier,
    parallax: () -> Offset = NoParallax
) {
    val face = remember(track?.album, track?.title, track?.artist) {
        val heading = track?.album.orEmpty().ifBlank { track?.title.orEmpty() }.ifBlank { "Shabeki" }
        Triple("$heading|${track?.artist.orEmpty()}", heading, track?.artist.orEmpty())
    }
    GenerativeJacket(
        seedKey = face.first,
        title = face.second,
        artist = face.third,
        modifier = modifier,
        parallax = parallax
    )
}

private fun DrawScope.drawJacketGraphic(spec: JacketSpec, p: Float, par: Offset) {
    val cw = spec.colorway
    val w = size.width
    val full = size.height
    val ah = full * 0.78f
    val parX = if (spec.mirror) -par.x else par.x

    fun e(start: Float, end: Float): Float = easeOutCubic(((p - start) / (end - start)).coerceIn(0f, 1f))
    fun shift(depth: Float): Offset = Offset(parX * depth * w * 0.03f, par.y * depth * w * 0.03f)

    drawRect(color = cw.paper)

    val graphic: DrawScope.() -> Unit = {
        when (spec.style) {
            0 -> { // orbit
                val a = e(0f, 0.55f)
                val b = e(0.12f, 0.65f)
                val c = e(0.25f, 0.9f)
                val d = e(0.35f, 0.95f)
                drawCircle(cw.accent, w * 0.36f * a, Offset(w * 0.36f, ah * 0.46f) + shift(0.5f))
                drawCircle(
                    cw.secondary.copy(alpha = 0.92f),
                    w * 0.21f * b,
                    Offset(w * 0.68f, ah * 0.70f) + shift(1f)
                )
                drawCircle(
                    color = cw.ink.copy(alpha = c),
                    radius = w * 0.30f,
                    center = Offset(w * 0.56f, ah * 0.52f) + shift(0.8f),
                    style = Stroke(width = (w * 0.03f).coerceAtLeast(1.4f))
                )
                val s = Offset(w * 0.10f, ah * 0.90f)
                val t = Offset(w * 0.90f, ah * 0.12f)
                drawLine(
                    color = cw.ink,
                    start = s + shift(0.3f),
                    end = s + (t - s) * d + shift(0.3f),
                    strokeWidth = (w * 0.024f).coerceAtLeast(1.2f)
                )
                drawCircle(cw.paper, w * 0.035f * d, Offset(w * 0.78f, ah * 0.24f) + shift(1.2f))
            }

            1 -> { // split
                val a = e(0f, 0.5f)
                val b = e(0.1f, 0.6f)
                val c = e(0.3f, 0.8f)
                drawRect(cw.accent, Offset.Zero + shift(0.3f), Size(w * 0.58f, ah * a))
                drawRect(cw.secondary, Offset(w * 0.58f, 0f) + shift(0.6f), Size(w * 0.42f * b, ah * 0.56f))
                drawRect(cw.ink, Offset(w * 0.54f, ah * 0.14f) + shift(0.9f), Size(w * 0.04f, ah * 0.72f * c))
                drawCircle(cw.paper, w * 0.15f * e(0.35f, 0.85f), Offset(w * 0.31f, ah * 0.66f) + shift(1.2f))
            }

            2 -> { // setting sun
                val a = e(0f, 0.6f)
                val b = e(0.2f, 0.8f)
                drawRect(cw.accent, Offset.Zero, Size(w * 0.075f, ah))
                drawCircle(cw.secondary, w * 0.32f * a, Offset(w * 0.56f, ah * 0.42f) + shift(0.6f))
                drawCircle(cw.ink, w * 0.08f * a, Offset(w * 0.56f, ah * 0.42f) + shift(0.9f))
                for (line in 0..4) {
                    val y = ah * (0.68f + line * 0.062f)
                    drawLine(
                        color = cw.ink.copy(alpha = if (line == 0) 0.85f else 0.35f),
                        start = Offset(w * 0.12f, y),
                        end = Offset(w * 0.12f + w * 0.84f * b, y),
                        strokeWidth = if (line == 0) 2.2f else 1.2f
                    )
                }
            }

            3 -> { // groove rings
                val c = Offset(w * 0.5f, ah * 0.5f)
                for (i in 0..6) {
                    val r = w * (0.09f + 0.055f * i)
                    val frac = 0.35f + 0.65f * ((spec.r1 * (i + 1) * 1.7f) % 1f)
                    val sweep = 360f * frac * e(i * 0.05f, 0.55f + i * 0.05f)
                    val start = spec.r2 * 360f + i * 47f
                    val col = when (i % 3) {
                        0 -> cw.accent
                        1 -> cw.ink
                        else -> cw.secondary
                    }
                    drawArc(
                        color = col,
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = c + shift(0.3f + i * 0.12f) - Offset(r, r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = w * (if (i % 2 == 0) 0.026f else 0.014f))
                    )
                }
                drawCircle(cw.accent, w * 0.035f * e(0.4f, 0.9f), c + shift(1.2f))
            }

            4 -> { // halftone grid
                val cols = 7
                val rows = 6
                val cellW = w / cols
                val cellH = ah / rows
                val fx = w * (0.30f + 0.40f * spec.r1)
                val fy = ah * (0.25f + 0.50f * spec.r2)
                val maxD = hypot(w, ah)
                for (iy in 0 until rows) {
                    for (ix in 0 until cols) {
                        val px = (ix + 0.5f) * cellW
                        val py = (iy + 0.5f) * cellH
                        val dist = hypot(px - fx, py - fy) / maxD
                        val fall = (1f - dist * 1.5f).coerceIn(0.12f, 1f)
                        val appear = e(dist * 0.5f, dist * 0.5f + 0.45f)
                        val col = if ((ix + iy) % 3 == 0) cw.accent else cw.ink
                        drawCircle(
                            color = col,
                            radius = min(cellW, cellH) * 0.46f * fall * appear,
                            center = Offset(px, py) + shift(0.4f + fall * 0.8f)
                        )
                    }
                }
                drawCircle(cw.secondary, w * 0.11f * e(0.3f, 0.8f), Offset(fx, fy) + shift(1.2f))
            }

            else -> { // sound wave
                drawRect(cw.accent.copy(alpha = 0.14f), Offset.Zero, Size(w, ah))
                for (r in 1..4) {
                    val y = ah * (r / 5f)
                    drawLine(cw.ink.copy(alpha = 0.16f), Offset(w * 0.08f, y), Offset(w * 0.92f, y), 1f)
                }
                val path = Path()
                val steps = 48
                val upto = (steps * e(0.05f, 0.9f)).toInt().coerceAtLeast(1)
                val cycles = 3.5 + 2.0 * spec.r1
                for (i in 0..upto) {
                    val t = i / steps.toFloat()
                    val x = w * (0.08f + t * 0.84f)
                    val env = sin(t * PI).toFloat()
                    val y = ah * 0.5f + sin(t * PI * cycles).toFloat() * ah * 0.26f * env
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = cw.accent,
                    style = Stroke(width = (w * 0.045f).coerceAtLeast(2f), cap = StrokeCap.Round)
                )
                drawCircle(cw.secondary, w * 0.06f * e(0.5f, 1f), Offset(w * 0.5f, ah * 0.5f) + shift(1f))
            }
        }
    }

    if (spec.mirror) {
        scale(scaleX = -1f, scaleY = 1f, pivot = Offset(w / 2f, full / 2f)) { graphic() }
    } else {
        graphic()
    }

    // Title plate with a printed rule, then a thin inset frame.
    drawRect(cw.paper, Offset(0f, ah), Size(w, full - ah))
    drawLine(
        color = cw.ink.copy(alpha = 0.55f),
        start = Offset(w * 0.06f, ah),
        end = Offset(w * 0.94f, ah),
        strokeWidth = 1.2f
    )
    val inset = w * 0.035f
    drawRect(
        color = cw.ink.copy(alpha = 0.18f),
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, full - inset * 2f),
        style = Stroke(width = 1f)
    )
}
