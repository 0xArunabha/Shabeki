package com.shabeki.player.ui.components.lyrics

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import androidx.compose.material3.Text
import kotlin.math.floor

private const val SHABEKI_LYRIC_SWEEP_AGSL = """
uniform shader content;
uniform float2 layerSize;
uniform float headX;
uniform float spanBehind;
uniform float spanAhead;
uniform float liftPx;
uniform float zoomAmt;
uniform float baseY;
uniform float lineTop;
uniform float lineBottom;
uniform float lineStart;
uniform float prevTop;
uniform float prevBottom;
uniform float prevEnd;
uniform float prevBaseY;
uniform float hasPrev;
uniform float flowDir;
uniform float bloom;
uniform float bloomR;
uniform float bloomLag;
uniform float bloomSpan;
uniform float highQuality;

half4 sampleIn(float2 p) {
    if (p.x < 0.0 || p.y < 0.0 || p.x > layerSize.x || p.y > layerSize.y) return half4(0.0);
    return content.eval(p);
}

half4 main(float2 coord) {
    float onCur  = (coord.y < lineTop || coord.y > lineBottom) ? 0.0 : 1.0;
    float onPrev = (hasPrev < 0.5 || coord.y < prevTop || coord.y > prevBottom) ? 0.0 : 1.0;
    float onLine = max(onCur, onPrev);

    float dxCur  = (coord.x - headX) * flowDir;
    float dxPrev = -((prevEnd - coord.x) + (headX - lineStart)) * flowDir;
    float dx = onPrev > 0.5 ? dxPrev : dxCur;

    float bY = onPrev > 0.5 ? prevBaseY : baseY;

    float span = dx < 0.0 ? spanBehind : spanAhead;
    float a = min(1.0, abs(dx) / max(span, 1.0));
    float w = 1.0 - a;
    float bell = w * w * (3.0 - 2.0 * w) * onLine;

    float2 p = coord;
    p.y += liftPx * bell;
    p.y = bY + (p.y - bY) / (1.0 + zoomAmt * bell);

    half4 c = sampleIn(p);

    if (bloom > 0.0 && onLine > 0.0) {
        float bdx = dx + bloomLag;
        float ba = min(1.0, abs(bdx) / max(bloomSpan, 1.0));
        float bw = 1.0 - ba;
        float bbell = bw * bw * (3.0 - 2.0 * bw) * onLine;

        half4 b = sampleIn(p + float2(bloomR, bloomR))
                + sampleIn(p + float2(bloomR, -bloomR))
                + sampleIn(p + float2(-bloomR, bloomR))
                + sampleIn(p + float2(-bloomR, -bloomR));
        half weight = 0.25;
        if (highQuality > 0.5) {
            b += sampleIn(p + float2(bloomR, 0.0))
               + sampleIn(p - float2(bloomR, 0.0))
               + sampleIn(p + float2(0.0, bloomR))
               + sampleIn(p - float2(0.0, bloomR));
            weight = 0.125;
        }
        c += b * (bloom * bbell * weight);
    }
    return c;
}
"""

private data class SweepHeadMetrics(
    val curVisualLine: Int,
    val headX: Float,
    val isRtl: Boolean,
    val lineTop: Float,
    val lineBottom: Float,
    val lineStart: Float,
    val baseY: Float,
    val hasPrev: Boolean,
    val prevTop: Float,
    val prevBottom: Float,
    val prevEnd: Float,
    val prevBaseY: Float
)

private fun computeSweepHeadMetrics(
    layout: TextLayoutResult,
    textLength: Int,
    charOffset: Float
): SweepHeadMetrics? {
    if (textLength <= 0 || layout.lineCount <= 0) return null
    val clamped = charOffset.coerceIn(0f, textLength.toFloat())
    val idx0 = floor(clamped).toInt().coerceIn(0, textLength - 1)
    val visualLine = layout.getLineForOffset(idx0).coerceIn(0, layout.lineCount - 1)
    val isRtl = layout.getParagraphDirection(visualLine) == ResolvedTextDirection.Rtl
    val leftX = layout.getHorizontalPosition(idx0, usePrimaryDirection = true)
    val rightX = if (idx0 + 1 < textLength && layout.getLineForOffset(idx0 + 1) == visualLine) {
        layout.getHorizontalPosition(idx0 + 1, usePrimaryDirection = true)
    } else {
        if (isRtl) layout.getLineLeft(visualLine) else layout.getLineRight(visualLine)
    }
    val frac = (clamped - idx0).coerceIn(0f, 1f)
    val headX = leftX + (rightX - leftX) * frac

    val hasPrev = visualLine > 0
    return SweepHeadMetrics(
        curVisualLine = visualLine,
        headX = headX,
        isRtl = isRtl,
        lineTop = layout.getLineTop(visualLine),
        lineBottom = layout.getLineBottom(visualLine),
        lineStart = if (isRtl) layout.getLineRight(visualLine) else layout.getLineLeft(visualLine),
        baseY = layout.getLineBaseline(visualLine),
        hasPrev = hasPrev,
        prevTop = if (hasPrev) layout.getLineTop(visualLine - 1) else 0f,
        prevBottom = if (hasPrev) layout.getLineBottom(visualLine - 1) else 0f,
        prevEnd = if (hasPrev) {
            if (isRtl) layout.getLineLeft(visualLine - 1) else layout.getLineRight(visualLine - 1)
        } else 0f,
        prevBaseY = if (hasPrev) layout.getLineBaseline(visualLine - 1) else 0f
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LyricSweepShaderHolder {
    val shader: RuntimeShader? = runCatching { RuntimeShader(SHABEKI_LYRIC_SWEEP_AGSL) }.getOrNull()
}

/**
 * Renders a lyric line with `liga 0, clig 0`, progressive word/syllable horizontal sweep
 * via `BlendMode.DstIn` on all Android APIs, and Android 13+ AGSL lift + trailing bloom.
 */
@Composable
fun LyricSweepText(
    line: LyricLine,
    nextLineStartMs: Long,
    positionProvider: () -> Long,
    isActive: Boolean,
    isPast: Boolean,
    motionStyle: LyricsMotionStyle,
    reduceMotion: Boolean,
    baseStyle: TextStyle,
    litColor: Color,
    unlitActiveColor: Color,
    inactiveColor: Color,
    pastColor: Color,
    textAlign: TextAlign,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val featherPx = remember(density) { with(density) { 22.dp.toPx() } }
    val spanBehindPx = remember(density) { with(density) { 96.dp.toPx() } }
    val spanAheadPx = remember(density) { with(density) { 42.dp.toPx() } }
    val liftPx = remember(density) { with(density) { 2.2.dp.toPx() } }
    val bloomLagPx = remember(density) { with(density) { 18.dp.toPx() } }
    val bloomSpanPx = remember(density) { with(density) { 78.dp.toPx() } }
    val bloomRPx = remember(density) { with(density) { 2.0.dp.toPx() } }

    val displayText = remember(line.text) { stylizeScriptText(line.text, useSerif = true) }
    val resolvedStyle = remember(baseStyle, line.text, textAlign) {
        baseStyle
            .forScript(line.text, useSerif = true)
            .copy(
                textAlign = textAlign,
                fontFeatureSettings = "liga 0, clig 0"
            )
    }

    val effectiveMotion = if (reduceMotion) LyricsMotionStyle.STATIC else motionStyle
    val hasWordTiming = line.words.isNotEmpty()
    val useSweep = isActive && hasWordTiming && effectiveMotion != LyricsMotionStyle.STATIC

    if (!isActive || !useSweep) {
        val solidColor = when {
            isActive -> litColor
            isPast -> pastColor
            else -> inactiveColor
        }
        Text(
            text = displayText,
            style = resolvedStyle,
            color = solidColor,
            modifier = modifier
        )
        return
    }

    var textLayout by remember(displayText, resolvedStyle) { mutableStateOf<TextLayoutResult?>(null) }

    val shaderHolder = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LyricSweepShaderHolder() else null
    }

    // Read playback position exclusively inside layer/draw phases so word sweep updates skip recomposition.
    val shaderModifier = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        shaderHolder?.shader != null
    ) {
        val enableLift = effectiveMotion == LyricsMotionStyle.SMOOTH
        Modifier.graphicsLayer {
            clip = false
            val shader = shaderHolder.shader
            val layout = textLayout
            val headMetrics = if (layout != null && size.width > 0f && size.height > 0f) {
                val charOffset = LyricsTimingEngine.computeActiveCharOffset(
                    line,
                    nextLineStartMs,
                    positionProvider()
                )
                computeSweepHeadMetrics(layout, displayText.length, charOffset)
            } else {
                null
            }
            if (headMetrics != null) {
                shader.setFloatUniform("layerSize", size.width, size.height)
                shader.setFloatUniform("headX", headMetrics.headX)
                shader.setFloatUniform("spanBehind", spanBehindPx)
                shader.setFloatUniform("spanAhead", spanAheadPx)
                shader.setFloatUniform("liftPx", if (enableLift) liftPx else 0f)
                shader.setFloatUniform("zoomAmt", if (enableLift) 0.055f else 0f)
                shader.setFloatUniform("baseY", headMetrics.baseY)
                shader.setFloatUniform("lineTop", headMetrics.lineTop)
                shader.setFloatUniform("lineBottom", headMetrics.lineBottom)
                shader.setFloatUniform("lineStart", headMetrics.lineStart)
                shader.setFloatUniform("prevTop", headMetrics.prevTop)
                shader.setFloatUniform("prevBottom", headMetrics.prevBottom)
                shader.setFloatUniform("prevEnd", headMetrics.prevEnd)
                shader.setFloatUniform("prevBaseY", headMetrics.prevBaseY)
                shader.setFloatUniform("hasPrev", if (headMetrics.hasPrev) 1f else 0f)
                shader.setFloatUniform("flowDir", if (headMetrics.isRtl) -1f else 1f)
                shader.setFloatUniform("bloom", if (enableLift) 0.34f else 0.22f)
                shader.setFloatUniform("bloomR", bloomRPx)
                shader.setFloatUniform("bloomLag", bloomLagPx)
                shader.setFloatUniform("bloomSpan", bloomSpanPx)
                shader.setFloatUniform("highQuality", if (enableLift) 1f else 0f)
                renderEffect = AndroidRenderEffect
                    .createRuntimeShaderEffect(shader, "content")
                    .asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(shaderModifier)) {
        Text(
            text = displayText,
            style = resolvedStyle,
            color = unlitActiveColor
        )
        Box(
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val layout = textLayout ?: return@drawWithContent
                    val charOffset = LyricsTimingEngine.computeActiveCharOffset(
                        line,
                        nextLineStartMs,
                        positionProvider()
                    )
                    val metrics = computeSweepHeadMetrics(layout, displayText.length, charOffset)
                        ?: return@drawWithContent
                    val count = layout.lineCount
                    for (lineIdx in 0 until count) {
                        val top = if (lineIdx == 0) 0f else layout.getLineTop(lineIdx)
                        val bottom = if (lineIdx == count - 1) size.height else layout.getLineBottom(lineIdx)
                        val height = (bottom - top).coerceAtLeast(0f)
                        if (height <= 0f) continue
                        val topLeft = Offset(0f, top)
                        val rectSize = Size(size.width, height)

                        when {
                            lineIdx < metrics.curVisualLine -> {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = topLeft,
                                    size = rectSize,
                                    blendMode = BlendMode.DstIn
                                )
                            }

                            lineIdx > metrics.curVisualLine -> {
                                drawRect(
                                    color = Color.Transparent,
                                    topLeft = topLeft,
                                    size = rectSize,
                                    blendMode = BlendMode.DstIn
                                )
                            }

                            else -> {
                                val gradStart = metrics.headX - featherPx
                                val gradEnd = (metrics.headX + featherPx).coerceAtLeast(gradStart + 1f)
                                val sweepColors = if (metrics.isRtl) {
                                    listOf(Color.Transparent, Color.Black)
                                } else {
                                    listOf(Color.Black, Color.Transparent)
                                }
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = sweepColors,
                                        startX = gradStart,
                                        endX = gradEnd
                                    ),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                    }
                }
        ) {
            Text(
                text = displayText,
                style = resolvedStyle,
                color = litColor,
                onTextLayout = { textLayout = it }
            )
        }
    }
}
