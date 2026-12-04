package com.kissa.player.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.kissa.player.ui.theme.LocalKissaColors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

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
    val isDark = forceDarkContrast ?: LocalKissaColors.current.isDark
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

@Composable
private fun rememberPaperGrainTile(isDark: Boolean, alpha: Float): ImageBitmap =
    remember(isDark, alpha) {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val darkAlpha = (if (isDark) alpha * 1.45f else alpha * 1.05f).coerceIn(0f, 0.30f)
        val lightAlpha = (if (isDark) alpha * 0.92f else alpha * 1.15f).coerceIn(0f, 0.25f)

        val darkPaint = Paint().apply {
            isAntiAlias = false
            color = Color(if (isDark) 0xFF040706 else 0xFF332D22).copy(alpha = darkAlpha).toArgb()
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
        bmp.asImageBitmap()
    }
