package com.shabeki.player.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import androidx.compose.ui.graphics.drawscope.DrawScope

private val paperGrainTileCache = ConcurrentHashMap<Pair<Boolean, Int>, ImageBitmap>()
private val leatherGrainTileCache = ConcurrentHashMap<Int, ImageBitmap>()

/**
 * Tactile organic rough-paper & cotton-fiber texture cached once per light/dark theme
 * via an ImageShader brush (1 GPU draw call, zero per-frame allocation).
 */
@Composable
fun PaperGrainOverlay(
    modifier: Modifier = Modifier,
    alpha: Float = 0.055f,
    forceDarkContrast: Boolean? = null
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .paperGrainBackground(alpha = alpha, forceDarkContrast = forceDarkContrast)
    )
}

/**
 * Draws seamless rough cotton/washi grain directly over the preceding background fill/gradient
 * so matte paper fibers wrap cardstock, hero cards, mini-platter, and sheets without affecting text.
 */
fun Modifier.paperGrainBackground(
    alpha: Float = 0.055f,
    forceDarkContrast: Boolean? = null
): Modifier = composed {
    val isDark = forceDarkContrast ?: LocalShabekiColors.current.isDark
    val tileBitmap = rememberPaperGrainTile(isDark = isDark, alpha = alpha)
    drawWithCache {
        val brush = ShaderBrush(
            ImageShader(
                image = tileBitmap,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated
            )
        )
        onDrawBehind {
            drawRect(brush = brush)
        }
    }
}

/**
 * The room's own surface: its paper (day) or walnut (night) with the grain pressed into it.
 * Use it where a screen or the shell would otherwise paint plain [ShabekiColors.surface].
 */
fun Modifier.roomSurface(): Modifier = composed {
    background(LocalShabekiColors.current.surface).paperGrainBackground()
}

/**
 * [roomSurface] painted only down to [visibleBottomPx] (in this element's pixels, given its height),
 * for a surface that something opaque covers from below: what is under the cover is never seen.
 */
fun Modifier.roomSurface(visibleBottomPx: DrawScope.(heightPx: Float) -> Float): Modifier = composed {
    val colors = LocalShabekiColors.current
    val tileBitmap = rememberPaperGrainTile(isDark = colors.isDark, alpha = 0.055f)
    drawWithCache {
        val grain = ShaderBrush(
            ImageShader(
                image = tileBitmap,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated
            )
        )
        onDrawBehind {
            val bottom = visibleBottomPx(size.height).coerceIn(0f, size.height)
            if (bottom > 0f) {
                val area = Size(size.width, bottom)
                drawRect(colors.surface, size = area)
                drawRect(grain, size = area)
            }
        }
    }
}

/**
 * Draws a matte full-grain pebbled leather surface over a dark dyed leather base:
 * continuous Voronoi cellular pebble domes with shadowed grain valleys, burnished edge patina,
 * blind-tooled outer crease, and waxed-linen inset saddle stitching — zero glassy white speckle.
 */
fun Modifier.leatherBindingBackground(
    cornerRadius: Dp = 18.dp,
    stitchColor: Color = Color(0xFFEDE8DB),
    grainStrength: Float = 1.0f
): Modifier = composed {
    val tileBitmap = rememberLeatherGrainTile(grainStrength = grainStrength)
    drawWithCache {
        val grainBrush = ShaderBrush(
            ImageShader(
                image = tileBitmap,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated
            )
        )
        val burnishBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.62f to Color.Black.copy(alpha = 0.08f),
                1.0f to Color.Black.copy(alpha = 0.34f)
            ),
            center = Offset(size.width * 0.42f, size.height * 0.36f),
            radius = maxOf(size.width, size.height) * 0.88f
        )
        val creaseInset = 4.5.dp.toPx()
        val creaseRadius = (cornerRadius.toPx() - creaseInset).coerceAtLeast(4f)
        val stitchInset = 7.5.dp.toPx()
        val stitchRadius = (cornerRadius.toPx() - stitchInset).coerceAtLeast(4f)
        val stitchStroke = Stroke(
            width = 1.15.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(5.dp.toPx(), 4.5.dp.toPx()),
                phase = 0f
            )
        )
        val creaseStroke = Stroke(width = 0.9.dp.toPx())
        onDrawBehind {
            drawRect(brush = grainBrush)
            drawRect(brush = burnishBrush)
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(creaseInset, creaseInset),
                size = Size(
                    (size.width - creaseInset * 2f).coerceAtLeast(1f),
                    (size.height - creaseInset * 2f).coerceAtLeast(1f)
                ),
                cornerRadius = CornerRadius(creaseRadius, creaseRadius),
                style = creaseStroke
            )
            drawRoundRect(
                color = stitchColor.copy(alpha = 0.24f),
                topLeft = Offset(stitchInset, stitchInset),
                size = Size(
                    (size.width - stitchInset * 2f).coerceAtLeast(1f),
                    (size.height - stitchInset * 2f).coerceAtLeast(1f)
                ),
                cornerRadius = CornerRadius(stitchRadius, stitchRadius),
                style = stitchStroke
            )
        }
    }
}

@Composable
private fun rememberLeatherGrainTile(grainStrength: Float): ImageBitmap =
    remember(grainStrength) {
        val bucket = (grainStrength.coerceIn(0.4f, 1.5f) * 100f).toInt()
        leatherGrainTileCache.getOrPut(bucket) {
            buildLeatherGrainTile(grainStrength)
        }
    }

private fun buildLeatherGrainTile(grainStrength: Float): ImageBitmap {
        val size = 144
        val grid = 12
        val cellPx = size.toFloat() / grid
        val rng = Random(1987)
        val seedX = FloatArray(grid * grid)
        val seedY = FloatArray(grid * grid)
        val cellBias = FloatArray(grid * grid)

        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val idx = gy * grid + gx
                seedX[idx] = (gx + 0.18f + rng.nextFloat() * 0.64f) * cellPx
                seedY[idx] = (gy + 0.18f + rng.nextFloat() * 0.64f) * cellPx
                cellBias[idx] = (rng.nextFloat() - 0.5f) * 0.24f
            }
        }

        val height = FloatArray(size * size)
        val valley = FloatArray(size * size)
        val pixels = IntArray(size * size)
        val sizeF = size.toFloat()

        for (y in 0 until size) {
            val baseGy = (y / cellPx).toInt().coerceIn(0, grid - 1)
            for (x in 0 until size) {
                val baseGx = (x / cellPx).toInt().coerceIn(0, grid - 1)
                var d1 = Float.MAX_VALUE
                var d2 = Float.MAX_VALUE
                var nearestBias = 0f

                for (oy in -1..1) {
                    val ny = (baseGy + oy + grid) % grid
                    val wrapY = if (baseGy + oy < 0) -sizeF else if (baseGy + oy >= grid) sizeF else 0f
                    for (ox in -1..1) {
                        val nx = (baseGx + ox + grid) % grid
                        val wrapX = if (baseGx + ox < 0) -sizeF else if (baseGx + ox >= grid) sizeF else 0f
                        val idx = ny * grid + nx
                        val dx = (x + 0.5f) - (seedX[idx] + wrapX)
                        val dy = (y + 0.5f) - (seedY[idx] + wrapY)
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist < d1) {
                            d2 = d1
                            d1 = dist
                            nearestBias = cellBias[idx]
                        } else if (dist < d2) {
                            d2 = dist
                        }
                    }
                }

                val pIdx = y * size + x
                val gap = ((d2 - d1) / (cellPx * 0.28f)).coerceIn(0f, 1f)
                val smoothGap = gap * gap * (3f - 2f * gap)
                val dome = (1f - (d1 / (cellPx * 0.78f)).coerceIn(0f, 1f))
                height[pIdx] = (smoothGap * 0.68f + dome * 0.32f + nearestBias).coerceIn(0f, 1f)
                valley[pIdx] = 1f - smoothGap
            }
        }

        val strength = grainStrength.coerceIn(0.4f, 1.5f)
        for (y in 0 until size) {
            val ym = (y - 1 + size) % size
            val yp = (y + 1) % size
            for (x in 0 until size) {
                val xm = (x - 1 + size) % size
                val xp = (x + 1) % size
                val pIdx = y * size + x
                val slope = height[ym * size + xm] - height[yp * size + xp]
                val crease = valley[pIdx]

                // Grain valleys absorb light strongly; upper-left pebble shoulders show soft oiled sheen.
                if (crease > 0.22f || slope <= 0f) {
                    val shade = ((crease * 0.32f + (-slope).coerceAtLeast(0f) * 0.20f) * strength)
                        .coerceIn(0f, 0.44f)
                    pixels[pIdx] = Color(0xFF030505).copy(alpha = shade).toArgb()
                } else {
                    val sheen = (slope * 0.14f * (1f - crease) * strength).coerceIn(0f, 0.11f)
                    pixels[pIdx] = Color(0xFFF0E6D2).copy(alpha = sheen).toArgb()
                }
            }
        }

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp.asImageBitmap()
    }

@Composable
private fun rememberPaperGrainTile(isDark: Boolean, alpha: Float): ImageBitmap =
    remember(isDark, alpha) {
        val alphaBucket = (alpha * 1000f).toInt()
        paperGrainTileCache.getOrPut(isDark to alphaBucket) {
            buildPaperGrainTile(isDark = isDark, alpha = alpha)
        }
    }

private fun buildPaperGrainTile(isDark: Boolean, alpha: Float): ImageBitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val darkAlpha = (if (isDark) alpha * 1.45f else alpha * 1.05f).coerceIn(0f, 0.30f)
        val lightAlpha = (if (isDark) alpha * 0.92f else alpha * 1.15f).coerceIn(0f, 0.25f)

        val darkPaint = Paint().apply {
            isAntiAlias = false
            color = Color(if (isDark) 0xFF080604 else 0xFF332D22).copy(alpha = darkAlpha).toArgb()
        }
        val lightPaint = Paint().apply {
            isAntiAlias = false
            color = Color(if (isDark) 0xFFEAE3D3 else 0xFFFFFDF8).copy(alpha = lightAlpha).toArgb()
        }
        val fiberPaint = Paint().apply {
            isAntiAlias = true
            strokeWidth = 1.0f
            color = Color(if (isDark) 0xFFDAD2C0 else 0xFF5A5140).copy(alpha = (alpha * 0.65f).coerceIn(0f, 0.16f)).toArgb()
        }

        val rng = Random(2026)
        // Multi-scale porous paper grain stipples wrapped cleanly across edges.
        repeat(1200) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val dot = if (rng.nextInt(5) == 0) 2.2f else 1.25f
            canvas.drawRect(x, y, x + dot, y + dot, if (rng.nextBoolean()) lightPaint else darkPaint)
        }
        // Fine cotton/washi fibers for tangible deckle cardstock texture.
        repeat(140) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val len = 3f + rng.nextFloat() * 5.5f
            val angle = rng.nextFloat() * (Math.PI * 2.0)
            val dx = (cos(angle) * len).toFloat()
            val dy = (sin(angle) * len).toFloat()
            canvas.drawLine(x, y, x + dx, y + dy, fiberPaint)
        }
        return bmp.asImageBitmap()
    }
