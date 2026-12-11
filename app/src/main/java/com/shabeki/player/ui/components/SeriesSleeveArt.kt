package com.shabeki.player.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A printed series sleeve: one of the print designs in one of the print runs, drawn like the Country Edition
 * covers (a pale spine strip down the left, overprinted inks, ink that never quite covers the paper, a catalogue
 * line in the corner). The playlist's name is not on it: the obi band wraps that on, so one design serves any title.
 */
@Composable
fun SeriesSleeveArt(
    spec: SleeveArtSpec,
    modifier: Modifier = Modifier,
    px: Int = SleeveArtRenderer.DEFAULT_PX
) {
    val art by produceState(initialValue = SleeveArtRenderer.peek(spec, px), spec, px) {
        value = SleeveArtRenderer.get(spec, px)
    }
    val paper = Color(SleevePalettes[spec.palette].paper)
    Canvas(modifier = modifier) {
        drawRect(paper)
        art?.let {
            drawImage(
                image = it,
                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.Medium
            )
        }
    }
}

/** Draws sleeves off the main thread and remembers the last few, so a flip never waits on a print run. */
object SleeveArtRenderer {
    const val DEFAULT_PX = 768
    private const val MAX_CACHED = 24

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap>>()

    private val cache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > MAX_CACHED
    }

    private fun keyOf(spec: SleeveArtSpec, px: Int) = "${spec.encode()}@$px"

    fun peek(spec: SleeveArtSpec, px: Int): ImageBitmap? = synchronized(cache) { cache[keyOf(spec, px)] }

    suspend fun get(spec: SleeveArtSpec, px: Int = DEFAULT_PX): ImageBitmap {
        peek(spec, px)?.let { return it }
        val key = keyOf(spec, px)
        val ours = CompletableDeferred<ImageBitmap>()
        val existing = inFlight.putIfAbsent(key, ours)
        if (existing != null) return existing.await()
        scope.launch {
            try {
                val made = render(spec, px)
                synchronized(cache) { cache[key] = made }
                ours.complete(made)
            } catch (t: Throwable) {
                ours.completeExceptionally(t)
            } finally {
                inFlight.remove(key, ours)
            }
        }
        return ours.await()
    }

    fun render(spec: SleeveArtSpec, px: Int): ImageBitmap {
        val androidBitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val bitmap = androidBitmap.asImageBitmap()
        val canvas = ComposeCanvas(bitmap)
        val palette = SleevePalettes[spec.palette.mod(SleevePalettes.size)]
        val ink = Ink(Color(palette.paper), Color(palette.inkA), Color(palette.inkB), Color(palette.inkC))
        val rnd = Random(spec.seed)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(px.toFloat(), px.toFloat())) {
            drawRect(ink.paper)
            paperStains(ink, rnd)
            when (spec.motif) {
                SleeveMotif.HALFTONE -> halftoneArt(ink, rnd)
                SleeveMotif.ARCHES -> archesArt(ink, rnd)
                SleeveMotif.MOON -> moonArt(ink, rnd)
                SleeveMotif.TRUCHET -> truchetArt(ink, rnd)
                SleeveMotif.STRIPES -> stripesArt(ink, rnd)
                SleeveMotif.SUNBANDS -> sunbandsArt(ink, rnd)
                SleeveMotif.RINGS -> ringsArt(ink, rnd)
                SleeveMotif.WAVES -> wavesArt(ink, rnd)
                SleeveMotif.BLOBS -> blobsArt(ink, rnd)
                SleeveMotif.DIAMONDS -> diamondsArt(ink, rnd)
                SleeveMotif.CHECKER -> checkerArt(ink, rnd)
            }
            starvedInk(ink, rnd)
            val zoneLuma = sampleCornerZone(androidBitmap)
            spineAndCatalogue(spec, ink, zoneLuma)
        }
        return bitmap
    }
}

private class ZoneLuma(val avg: Float, val min: Float, val max: Float)

private fun sampleCornerZone(bitmap: Bitmap): ZoneLuma {
    val w = bitmap.width
    val h = bitmap.height
    val x0 = (w * 0.56f).toInt().coerceIn(0, w - 1)
    val x1 = (w * 0.985f).toInt().coerceIn(x0 + 1, w)
    val y0 = (h * 0.935f).toInt().coerceIn(0, h - 1)
    val y1 = (h * 0.99f).toInt().coerceIn(y0 + 1, h)
    val step = maxOf(2, w / 160)
    var sum = 0f
    var minL = 1f
    var maxL = 0f
    var count = 0
    var y = y0
    while (y < y1) {
        var x = x0
        while (x < x1) {
            val c = bitmap.getPixel(x, y)
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            sum += luma
            if (luma < minL) minL = luma
            if (luma > maxL) maxL = luma
            count++
            x += step
        }
        y += step
    }
    val avg = if (count > 0) sum / count else 0.5f
    return ZoneLuma(avg, minL, maxL)
}

private class Ink(val paper: Color, val a: Color, val b: Color, val c: Color)

private fun smooth(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Fills the page with round dots on a tilted grid; [radius] says how big a dot is at each place (0..100 coordinates). */
private fun DrawScope.dotField(
    angleDeg: Float,
    spacing: Float,
    color: Color,
    alpha: Float,
    radius: (Float, Float) -> Float
) {
    val u = size.width / 100f
    val a = angleDeg * PI.toFloat() / 180f
    val ca = cos(a)
    val sa = sin(a)
    val n = (142f / spacing).toInt() + 2
    for (i in -n..n) {
        for (j in -n..n) {
            val gx = i * spacing
            val gy = j * spacing
            val px = 50f + gx * ca - gy * sa
            val py = 50f + gx * sa + gy * ca
            if (px < -3f || px > 103f || py < -3f || py > 103f) continue
            val r = radius(px, py)
            if (r < 0.2f) continue
            drawCircle(color, r * u, Offset(px * u, py * u), alpha = alpha, blendMode = BlendMode.Multiply)
        }
    }
}

/** Stains and soft tide marks of the paper stock, under everything. */
private fun DrawScope.paperStains(k: Ink, rnd: Random) {
    val u = size.width / 100f
    repeat(6) {
        val c = Offset(rnd.nextFloat() * 100f * u, rnd.nextFloat() * 100f * u)
        val r = (18f + rnd.nextFloat() * 26f) * u
        drawCircle(
            brush = Brush.radialGradient(
                listOf(lerp(k.paper, Color(0xFF8A6A3A), 0.16f).copy(alpha = 0.5f), Color.Transparent),
                center = c,
                radius = r
            ),
            radius = r,
            center = c
        )
    }
}

// ---------------------------------------------------------------------------------------------------
// The designs. Each paints the whole square in 0..100 coordinates; the spine strip is laid over it after.
// ---------------------------------------------------------------------------------------------------

private fun DrawScope.halftoneArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val cx = 58f + rnd.nextFloat() * 10f
    val cy = 36f + rnd.nextFloat() * 8f
    val reach = 32f
    drawCircle(k.b, reach * u, Offset(cx * u, cy * u), blendMode = BlendMode.Multiply)
    val angle = if (rnd.nextBoolean()) 45f else 22f
    dotField(angle, 4.3f, k.a, 1f) { x, y ->
        val t = y / 100f * 0.9f + x / 100f * 0.22f - 0.14f
        4.3f * 0.52f * sqrt(smooth(t))
    }
    dotField(angle + 60f, 3.0f, k.c, 0.78f) { x, y ->
        val d = hypot(x - cx, y - cy) / reach
        if (d > 1f) 0f else 3.0f * 0.5f * sqrt(smooth((1f - d) * (1.15f - y / 100f)))
    }
    drawRect(k.c, Offset(0f, 80.2f * u), Size(100f * u, 0.55f * u), alpha = 0.85f)
}

private fun DrawScope.archesArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val ground = 78f
    val cx = 56f + rnd.nextFloat() * 12f
    val big = floatArrayOf(40f, 31f, 22f, 13f)
    val bigInk = listOf(k.a, k.b, k.paper, k.c)
    big.forEachIndexed { i, r ->
        val blend = if (bigInk[i] == k.paper) BlendMode.SrcOver else BlendMode.Multiply
        drawArc(bigInk[i], 180f, 180f, true, Offset((cx - r) * u, (ground - r) * u), Size(2f * r * u, 2f * r * u), blendMode = blend)
    }
    val small = floatArrayOf(17f, 11f, 5f)
    val smallInk = listOf(k.b, k.a, k.paper)
    small.forEachIndexed { i, r ->
        val blend = if (smallInk[i] == k.paper) BlendMode.SrcOver else BlendMode.Multiply
        drawArc(smallInk[i], 180f, 180f, true, Offset((18f - r) * u, (ground - r) * u), Size(2f * r * u, 2f * r * u), blendMode = blend)
    }
    drawCircle(k.b, 4.6f * u, Offset((84f - rnd.nextFloat() * 6f) * u, 17f * u), blendMode = BlendMode.Multiply)
    drawRect(k.c, Offset(0f, ground * u), Size(100f * u, (100f - ground) * u))
    drawRect(k.paper, Offset(0f, (ground + 2.8f) * u), Size(100f * u, 0.45f * u), alpha = 0.7f)
    drawRect(k.paper, Offset(0f, (ground + 4.6f) * u), Size(100f * u, 0.3f * u), alpha = 0.45f)
}

private fun DrawScope.moonArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    drawRect(k.c)
    repeat(46) {
        val r = (0.22f + rnd.nextFloat() * 0.42f) * u
        drawCircle(k.paper, r, Offset(rnd.nextFloat() * 100f * u, rnd.nextFloat() * 62f * u), alpha = 0.45f + rnd.nextFloat() * 0.5f)
    }
    repeat(6) {
        val x = (14f + rnd.nextFloat() * 80f) * u
        val y = (6f + rnd.nextFloat() * 40f) * u
        val s = (1.0f + rnd.nextFloat() * 0.9f) * u
        drawLine(k.paper, Offset(x - s, y), Offset(x + s, y), strokeWidth = 0.28f * u, alpha = 0.8f)
        drawLine(k.paper, Offset(x, y - s), Offset(x, y + s), strokeWidth = 0.28f * u, alpha = 0.8f)
    }
    val mx = 60f + rnd.nextFloat() * 10f
    val my = 33f
    for (i in 1..3) {
        drawCircle(k.paper, (19f + i * 5.5f) * u, Offset(mx * u, my * u), alpha = 0.07f / i, style = Stroke(0.35f * u))
    }
    drawCircle(k.paper, 19f * u, Offset(mx * u, my * u))
    drawCircle(k.c, 16.5f * u, Offset((mx + 7.5f) * u, (my - 4f) * u))
    val hill = listOf(k.a, lerp(k.a, k.c, 0.5f), lerp(k.b, k.c, 0.72f))
    val base = floatArrayOf(66f, 76f, 86f)
    hill.forEachIndexed { i, color ->
        val phase = rnd.nextFloat() * 6.28f
        val amp = 4.2f + i * 1.2f
        val path = Path().apply {
            moveTo(0f, 100f * u)
            var x = 0f
            while (x <= 100.01f) {
                lineTo(x * u, (base[i] + amp * sin(x * 0.075f * (i + 1) + phase)) * u)
                x += 2f
            }
            lineTo(100f * u, 100f * u)
            close()
        }
        drawPath(path, color)
    }
}

private fun DrawScope.truchetArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val cells = 5
    val s = 100f / cells
    for (i in 0 until cells) {
        for (j in 0 until cells) {
            val x = i * s
            val y = j * s
            if ((i + j) % 2 == 0) drawRect(k.b, Offset(x * u, y * u), Size(s * u, s * u), alpha = 0.9f, blendMode = BlendMode.Multiply)
            val flip = rnd.nextBoolean()
            val corners = if (flip) listOf(0 to 0, 1 to 1) else listOf(1 to 0, 0 to 1)
            corners.forEach { (cx, cy) ->
                val start = when {
                    cx == 0 && cy == 0 -> 0f
                    cx == 1 && cy == 0 -> 90f
                    cx == 1 && cy == 1 -> 180f
                    else -> 270f
                }
                val cxp = x + cx * s
                val cyp = y + cy * s
                fun quarter(r: Float, color: Color, blend: BlendMode) = drawArc(
                    color, start, 90f, true,
                    Offset((cxp - r) * u, (cyp - r) * u), Size(2f * r * u, 2f * r * u), blendMode = blend
                )
                quarter(s * 0.98f, k.a, BlendMode.Multiply)
                quarter(s * 0.62f, k.paper, BlendMode.SrcOver)
                quarter(s * 0.3f, k.c, BlendMode.Multiply)
            }
        }
    }
}

private fun DrawScope.stripesArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    var x = 12f
    var color = k.c
    while (x < 98f) {
        val w = 1.2f + rnd.nextFloat() * 3.8f
        val h = 14f + rnd.nextFloat() * 36f
        color = if (rnd.nextFloat() < 0.28f) k.b else k.c
        drawRect(color, Offset(x * u, (56f - h) * u), Size(w * u, h * u), blendMode = BlendMode.Multiply)
        x += w + 1.2f + rnd.nextFloat() * 2.8f
    }
    drawRect(k.a, Offset(0f, 58f * u), Size(100f * u, 42f * u), blendMode = BlendMode.Multiply)
    drawRect(k.b, Offset(0f, 56f * u), Size(100f * u, 2.4f * u), blendMode = BlendMode.Multiply)
    drawRect(k.paper, Offset(0f, 63.5f * u), Size(100f * u, 0.5f * u), alpha = 0.8f)
    drawRect(k.paper, Offset(0f, 65f * u), Size(100f * u, 0.3f * u), alpha = 0.55f)
}

private fun DrawScope.sunbandsArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val horizon = 62f
    val sky = listOf(k.a, lerp(k.a, k.b, 0.28f), lerp(k.a, k.b, 0.55f), lerp(k.a, k.b, 0.8f), k.b)
    val bandH = horizon / sky.size
    sky.forEachIndexed { i, c ->
        drawRect(c, Offset(0f, i * bandH * u), Size(100f * u, (bandH + 0.2f) * u), blendMode = BlendMode.Multiply)
    }
    val cx = 58f + rnd.nextFloat() * 8f
    val cy = 44f
    val r = 21f
    var y = cy - r
    var step = 0
    while (y < cy + r) {
        val slab = if (y < cy) 4.4f else 4.6f - step * 0.34f
        val gap = if (y < cy) 0.5f else 0.7f + step * 0.5f
        val mid = (y + slab / 2f).coerceAtMost(cy + r)
        val half = sqrt((r * r - (mid - cy) * (mid - cy)).coerceAtLeast(0f))
        if (slab > 0.3f) drawRect(k.paper, Offset((cx - half) * u, y * u), Size(2f * half * u, slab.coerceAtLeast(0.4f) * u))
        y += slab.coerceAtLeast(0.4f) + gap
        if (y >= cy) step++
    }
    drawRect(k.c, Offset(0f, horizon * u), Size(100f * u, (100f - horizon) * u))
    for (i in 1..6) {
        val ly = horizon + 1.4f * i * i * 0.55f
        if (ly < 100f) drawRect(k.b, Offset(0f, ly * u), Size(100f * u, (0.22f + i * 0.06f) * u), alpha = 0.7f)
    }
    for (i in -6..6) {
        drawLine(k.b, Offset(cx * u, horizon * u), Offset((cx + i * 22f) * u, 100f * u), strokeWidth = 0.28f * u, alpha = 0.55f)
    }
}

private fun DrawScope.ringsArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val c = Offset((66f + rnd.nextFloat() * 8f) * u, (58f + rnd.nextFloat() * 8f) * u)
    drawCircle(k.c, 70f * u, c, alpha = 0.92f, blendMode = BlendMode.Multiply)
    var r = 25f
    while (r < 69f) {
        val bold = ((r - 25f) / 3.2f).toInt() % 7 == 6
        drawCircle(k.paper, r * u, c, alpha = if (bold) 0.34f else 0.16f, style = Stroke(if (bold) 0.55f * u else 0.26f * u))
        r += 1.55f
    }
    drawCircle(k.a, 23f * u, c, blendMode = BlendMode.Multiply)
    drawCircle(k.b, 16.5f * u, c, blendMode = BlendMode.Multiply)
    drawCircle(k.paper, 4.4f * u, c)
    drawCircle(k.c, 1.1f * u, c)
    drawArc(Color.White, -62f, 22f, true, Offset(c.x - 70f * u, c.y - 70f * u), Size(140f * u, 140f * u), alpha = 0.06f)
    drawArc(Color.White, 118f, 22f, true, Offset(c.x - 70f * u, c.y - 70f * u), Size(140f * u, 140f * u), alpha = 0.06f)
}

private fun DrawScope.wavesArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val layers = 9
    val colors = (0 until layers).map { i ->
        val t = i / (layers - 1f)
        if (t < 0.5f) lerp(k.b, k.a, t * 2f) else lerp(k.a, k.c, (t - 0.5f) * 2f)
    }
    for (i in 0 until layers) {
        val base = 8f + i * 10.5f
        val phase = rnd.nextFloat() * 6.28f
        val amp = 3.2f + rnd.nextFloat() * 3.4f
        val freq = 0.06f + rnd.nextFloat() * 0.05f
        val path = Path().apply {
            moveTo(0f, 100f * u)
            var x = 0f
            while (x <= 100.01f) {
                lineTo(x * u, (base + amp * sin(x * freq * 3.1f + phase) + 1.6f * sin(x * 0.21f + phase * 2f)) * u)
                x += 1.6f
            }
            lineTo(100f * u, 100f * u)
            close()
        }
        drawPath(path, colors[i], alpha = 0.94f, blendMode = BlendMode.Multiply)
        drawPath(path, k.paper, alpha = 0.5f, style = Stroke(0.4f * u))
    }
}

private fun DrawScope.blobsArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    fun jit() = (rnd.nextFloat() - 0.5f) * 12f
    val swap = rnd.nextBoolean()
    val first = if (swap) k.b else k.a
    val second = if (swap) k.a else k.b
    drawCircle(first, 27f * u, Offset((38f + jit()) * u, (36f + jit()) * u), blendMode = BlendMode.Multiply)
    withTransform({ rotate(10f + jit(), Offset(62f * u, 52f * u)) }) {
        drawRect(second, Offset((40f + jit() * 0.3f) * u, 36f * u), Size(46f * u, 34f * u), blendMode = BlendMode.Multiply)
    }
    drawArc(k.c, 180f, 180f, true, Offset((54f + jit()) * u, (62f) * u), Size(34f * u, 34f * u), alpha = 0.92f, blendMode = BlendMode.Multiply)
    drawCircle(k.paper, 6.5f * u, Offset((30f + jit() * 0.5f) * u, (30f + jit() * 0.5f) * u))
    drawArc(first, 90f, 90f, true, Offset(60f * u, -40f * u), Size(80f * u, 80f * u), alpha = 0.9f, blendMode = BlendMode.Multiply)
    for (i in 0 until 3) {
        for (j in 0 until 3) {
            drawCircle(k.c, 1.15f * u, Offset((14f + i * 4.6f) * u, (78f + j * 4.6f) * u), alpha = 0.85f)
        }
    }
    drawRect(k.c, Offset(0f, 94f * u), Size(100f * u, 0.5f * u), alpha = 0.8f)
}

private fun DrawScope.diamondsArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val w = 21f
    val h = 29f
    val offset = rnd.nextFloat() * 6f
    val cols = listOf(k.a, k.b, k.paper)
    val rows = (100f / (h / 2f)).toInt() + 3
    for (j in -1..rows) {
        for (i in -1..(100f / w).toInt() + 2) {
            val cx = i * w + (if (j % 2 == 0) 0f else w / 2f) + offset
            val cy = j * h / 2f
            val color = cols[((i + j * 2) % 3 + 3) % 3]
            val path = Path().apply {
                moveTo(cx * u, (cy - h / 2f) * u)
                lineTo((cx + w / 2f) * u, cy * u)
                lineTo(cx * u, (cy + h / 2f) * u)
                lineTo((cx - w / 2f) * u, cy * u)
                close()
            }
            if (color != k.paper) drawPath(path, color, alpha = 0.95f, blendMode = BlendMode.Multiply)
            drawPath(path, k.c, alpha = 0.5f, style = Stroke(0.35f * u))
            drawCircle(k.paper, 0.7f * u, Offset(cx * u, cy * u), alpha = 0.85f)
        }
    }
}

private fun DrawScope.checkerArt(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val n = 12
    val phase = rnd.nextFloat() * 6.28f
    fun vx(i: Int, j: Int): Offset {
        val gx = i / n.toFloat() * 100f
        val gy = j / n.toFloat() * 100f
        val dx = gx - 56f
        val dy = gy - 44f
        val d = hypot(dx, dy)
        val push = 11f * (1f - smooth(d / 62f))
        val x = gx + 3.6f * sin(gy * 0.07f + phase) + (if (d > 0.01f) dx / d * push else 0f)
        val y = gy + 3.6f * sin(gx * 0.07f + phase * 1.4f) + (if (d > 0.01f) dy / d * push else 0f)
        return Offset(x * u, y * u)
    }
    for (i in 0 until n) {
        for (j in 0 until n) {
            if ((i + j) % 2 != 0) continue
            val accent = rnd.nextFloat() < 0.1f
            val path = Path().apply {
                val p0 = vx(i, j)
                val p1 = vx(i + 1, j)
                val p2 = vx(i + 1, j + 1)
                val p3 = vx(i, j + 1)
                moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close()
            }
            drawPath(path, if (accent) k.a else k.c, alpha = 0.95f, blendMode = BlendMode.Multiply)
        }
    }
    drawCircle(k.b, 9f * u, Offset(56f * u, 44f * u), alpha = 0.9f, blendMode = BlendMode.Multiply)
}

// ---------------------------------------------------------------------------------------------------
// Finishing: ink that does not quite cover, then the spine strip and the catalogue line.
// ---------------------------------------------------------------------------------------------------

private fun DrawScope.starvedInk(k: Ink, rnd: Random) {
    val u = size.width / 100f
    val native = drawContext.canvas.nativeCanvas
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // Batch 2,800 paper-tooth speckles across 3 radius buckets in 3 native drawPoints calls.
    val paperCounts = intArrayOf(1100, 1100, 600)
    val paperRadii = floatArrayOf(0.14f, 0.24f, 0.36f)
    val paperAlphas = floatArrayOf(0.55f, 0.50f, 0.45f)
    for (b in 0..2) {
        val count = paperCounts[b]
        val pts = FloatArray(count * 2)
        for (i in 0 until count) {
            pts[i * 2] = rnd.nextFloat() * size.width
            pts[i * 2 + 1] = rnd.nextFloat() * size.height
        }
        paint.strokeWidth = paperRadii[b] * 2f * u
        paint.color = k.paper.copy(alpha = paperAlphas[b]).toArgbSafe()
        native.drawPoints(pts, paint)
    }

    // Batch 380 dark press speckles across 2 buckets.
    val inkCounts = intArrayOf(240, 140)
    val inkRadii = floatArrayOf(0.11f, 0.21f)
    val inkAlphas = floatArrayOf(0.14f, 0.17f)
    for (b in 0..1) {
        val count = inkCounts[b]
        val pts = FloatArray(count * 2)
        for (i in 0 until count) {
            pts[i * 2] = rnd.nextFloat() * size.width
            pts[i * 2 + 1] = rnd.nextFloat() * size.height
        }
        paint.strokeWidth = inkRadii[b] * 2f * u
        paint.color = k.c.copy(alpha = inkAlphas[b]).toArgbSafe()
        native.drawPoints(pts, paint)
    }

    val edge = Brush.linearGradient(listOf(k.c.copy(alpha = 0.16f), Color.Transparent), Offset.Zero, Offset(0f, 2.6f * u))
    drawRect(edge, Offset.Zero, Size(size.width, 2.6f * u))
    val edgeBottom = Brush.linearGradient(listOf(Color.Transparent, k.c.copy(alpha = 0.18f)), Offset(0f, size.height - 2.6f * u), Offset(0f, size.height))
    drawRect(edgeBottom, Offset(0f, size.height - 2.6f * u), Size(size.width, 2.6f * u))
}

private fun DrawScope.spineAndCatalogue(spec: SleeveArtSpec, k: Ink, cornerLuma: ZoneLuma) {
    val u = size.width / 100f
    val spineW = 7.2f
    val canvas = drawContext.canvas.nativeCanvas
    drawRect(lerp(k.paper, Color.White, 0.38f), Offset.Zero, Size(spineW * u, size.height))
    drawRect(k.c, Offset((spineW - 0.12f) * u, 0f), Size(0.24f * u, size.height), alpha = 0.2f)
    drawRect(
        Brush.linearGradient(listOf(Color(0x1A5A4020), Color.Transparent), Offset.Zero, Offset(spineW * u, 0f)),
        Offset.Zero, Size(spineW * u, size.height)
    )

    val number = (spec.seed % 89) + 10
    val serif = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    val mono = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.typeface = serif
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = 4.6f * u
    paint.color = k.a.copy(alpha = 0.9f).toArgbSafe()
    canvas.drawText(number.toString().padStart(2, '0'), spineW / 2f * u, 7.4f * u, paint)
    drawRect(k.a, Offset((spineW / 2f - 1.5f) * u, 9.2f * u), Size(3f * u, 0.2f * u), alpha = 0.7f)
    paint.typeface = mono
    paint.textSize = 1.45f * u
    paint.letterSpacing = 0.16f
    paint.color = k.c.copy(alpha = 0.7f).toArgbSafe()
    canvas.drawText("CRATE", spineW / 2f * u, 11.6f * u, paint)

    // Keep the vertical spine imprint strictly in the upper band (y = 14.5%..47.5%)
    // so the obi band (which wraps across the lower third) never slices it mid-word.
    val spineLabel = "SHABEKI · PLAYLIST EDITIONS"
    val spineAnchorY = 47.5f * u
    val spineAnchorX = spineW / 2f * u + 0.55f * u
    paint.textAlign = Paint.Align.LEFT
    paint.letterSpacing = 0.14f
    var spineSize = 1.45f * u
    paint.textSize = spineSize
    val maxSpineSpan = 32.5f * u
    val measuredSpine = paint.measureText(spineLabel)
    if (measuredSpine > maxSpineSpan && measuredSpine > 0f) {
        spineSize *= (maxSpineSpan / measuredSpine)
        paint.textSize = spineSize
    }
    paint.color = k.c.copy(alpha = 0.78f).toArgbSafe()
    canvas.save()
    canvas.rotate(-90f, spineAnchorX, spineAnchorY)
    canvas.drawText(spineLabel, spineAnchorX, spineAnchorY, paint)
    canvas.restore()

    val box = 4.3f
    val bx = (spineW - box) / 2f
    val by = 91.4f
    drawRect(k.a, Offset(bx * u, by * u), Size(box * u, box * u), alpha = 0.85f, style = Stroke(0.28f * u))
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = 1.55f * u
    paint.letterSpacing = 0.05f
    paint.color = k.a.copy(alpha = 0.9f).toArgbSafe()
    canvas.drawText(spec.motif.code, spineW / 2f * u, (by + box / 2f + 0.55f) * u, paint)

    // Adapt the catalogue plate to the artwork beneath it: light ink on uniform dark prints,
    // a small paper reserve on patterned/split-tone corners, and dark ink on plain paper.
    paint.typeface = mono
    paint.textAlign = Paint.Align.RIGHT
    paint.textSize = 1.75f * u
    paint.letterSpacing = 0.1f
    val line = "SHB-CR-0${number.toString().padStart(2, '0')} · SIDE A"
    val right = 97.6f * u
    val textW = paint.measureText(line)
    val needsPaperPlate = (cornerLuma.max - cornerLuma.min) > 0.24f ||
        (cornerLuma.avg in 0.25f..0.55f)
    val darkGround = !needsPaperPlate && cornerLuma.avg < 0.25f

    if (needsPaperPlate) {
        val plateLeft = right - textW - 6.0f * u
        val plateTop = 94.4f * u
        val plateSize = Size(textW + 7.2f * u, 4.1f * u)
        drawRect(k.paper.copy(alpha = 0.93f), Offset(plateLeft, plateTop), plateSize)
        drawRect(k.c.copy(alpha = 0.24f), Offset(plateLeft, plateTop), plateSize, style = Stroke(0.22f * u))
    }

    paint.color = if (darkGround) {
        k.paper.copy(alpha = 0.92f).toArgbSafe()
    } else {
        k.c.copy(alpha = 0.84f).toArgbSafe()
    }
    canvas.drawText(line, right, 97.1f * u, paint)

    val dotA = Offset(right - textW - 3.8f * u, 96.5f * u)
    val dotB = Offset(right - textW - 2.1f * u, 96.5f * u)
    if (darkGround) {
        if (k.a.luminance() < 0.22f) drawCircle(k.paper.copy(alpha = 0.72f), 0.95f * u, dotA)
        if (k.b.luminance() < 0.22f) drawCircle(k.paper.copy(alpha = 0.72f), 0.95f * u, dotB)
    }
    drawCircle(k.a, 0.75f * u, dotA)
    drawCircle(k.b, 0.75f * u, dotB)
}

private fun Color.toArgbSafe(): Int = this.toArgb()
