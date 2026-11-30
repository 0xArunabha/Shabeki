package com.kissa.player.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.kissa.player.ui.theme.LocalKissaColors
import kotlin.random.Random

/**
 * Lightweight GPU-tiled organic paper & stoneware texture cached once per light/dark theme
 * via an ImageShader brush (1 draw call, zero per-frame loop).
 */
@Composable
fun PaperGrainOverlay(
    modifier: Modifier = Modifier,
    alpha: Float = 0.032f
) {
    val colors = LocalKissaColors.current
    val isDark = colors.isDark

    val tileBitmap = remember(isDark, alpha) {
        val size = 160
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val darkPaint = Paint().apply {
            isAntiAlias = false
            color = (if (isDark) Color.Black.copy(alpha = alpha * 1.3f)
            else Color(0xFF353325).copy(alpha = alpha)).toArgb()
        }
        val lightPaint = Paint().apply {
            isAntiAlias = false
            color = (if (isDark) Color(0xFFEAE3D6).copy(alpha = alpha * 0.65f)
            else Color.White.copy(alpha = alpha * 1.15f)).toArgb()
        }
        val rng = Random(2026)
        repeat(180) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            canvas.drawRect(x, y, x + 1.5f, y + 1.5f, if (rng.nextBoolean()) lightPaint else darkPaint)
        }
        bmp.asImageBitmap()
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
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
    )
}
