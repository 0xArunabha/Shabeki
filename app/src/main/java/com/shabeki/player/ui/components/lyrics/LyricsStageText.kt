package com.shabeki.player.ui.components.lyrics

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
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

/**
 * One compiled AGSL program for the whole process. Only the active line ever sweeps, and every
 * graphicsLayer pass writes all uniforms and builds its RenderEffect straight away, so sharing is
 * safe. Compiling per line (the old behaviour) cost a SkSL compile on every line change.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object LyricSweepShaderCache {
    val shader: RuntimeShader? by lazy {
        runCatching { RuntimeShader(SHABEKI_LYRIC_SWEEP_AGSL) }.getOrNull()
    }
}

/**
 * Compiles the sweep shader ahead of the first active line. Safe to call from any thread and
 * from any API level; does nothing below Android 13.
 */
fun prewarmLyricSweepShader(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && LyricSweepShaderCache.shader != null

/**
 * Per-line memo of the sweep head for the last position that was drawn. The layer block and the
 * mask draw both need it every frame; this makes them share one computation.
 */
private class SweepFrameCache {
    private var posMs: Long = Long.MIN_VALUE
    private var layout: TextLayoutResult? = null
    private var metrics: SweepHeadMetrics? = null

    fun resolve(
        layout: TextLayoutResult,
        line: LyricLine,
        nextLineStartMs: Long,
        textLength: Int,
        posMs: Long,
        paceLongGaps: Boolean = false
    ): SweepHeadMetrics? {
        if (posMs == this.posMs && layout === this.layout) return metrics
        val charOffset = if (paceLongGaps) {
            LyricsTimingEngine.computeFocusCharOffset(line, nextLineStartMs, posMs)
        } else {
            LyricsTimingEngine.computeActiveCharOffset(line, nextLineStartMs, posMs)
        }
        val resolved = computeSweepHeadMetrics(layout, textLength, charOffset)
        this.posMs = posMs
        this.layout = layout
        this.metrics = resolved
        return resolved
    }
}

private val SweepMaskLtr = listOf(Color.Black, Color.Transparent)
private val SweepMaskRtl = listOf(Color.Transparent, Color.Black)

/**
 * Renders a lyric line with `liga 0, clig 0`, progressive word/syllable horizontal sweep
 * via `BlendMode.DstIn` on all Android APIs, and Android 13+ AGSL lift + trailing bloom.
 * The AGSL program is shared process-wide; see [prewarmLyricSweepShader].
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
    modifier: Modifier = Modifier,
    useSerif: Boolean = true,
    sweepAllSyncedLines: Boolean = false,
    expressiveWave: Boolean = false,
    spotlightColor: Color = Color.Unspecified
) {
    val density = LocalDensity.current
    val featherPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 30.dp else 22.dp).toPx() } }
    val spanBehindPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 118.dp else 96.dp).toPx() } }
    val spanAheadPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 56.dp else 42.dp).toPx() } }
    val liftPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 4.8.dp else 2.2.dp).toPx() } }
    val bloomLagPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 22.dp else 18.dp).toPx() } }
    val bloomSpanPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 96.dp else 78.dp).toPx() } }
    val bloomRPx = remember(density, expressiveWave) { with(density) { (if (expressiveWave) 3.0.dp else 2.0.dp).toPx() } }
    val spotlightRadiusPx = remember(density) { with(density) { 54.dp.toPx() } }
    val waveZoomAmt = if (expressiveWave) 0.125f else 0.055f

    val displayText = remember(line.text, useSerif) { stylizeScriptText(line.text, useSerif = useSerif) }
    val resolvedStyle = remember(baseStyle, line.text, textAlign, useSerif) {
        baseStyle
            .forScript(line.text, useSerif = useSerif)
            .copy(
                textAlign = textAlign,
                fontFeatureSettings = "liga 0, clig 0"
            )
    }

    val effectiveMotion = if (reduceMotion) LyricsMotionStyle.STATIC else motionStyle
    val hasWordTiming = line.words.isNotEmpty()
    val useSweep = isActive && (hasWordTiming || sweepAllSyncedLines) && effectiveMotion != LyricsMotionStyle.STATIC

    // The base text keeps one position in the tree whether the line is idle, active, or sweeping,
    // so going active only changes its colour. No re-measure, no re-wrap.
    val targetBaseColor = when {
        isActive && useSweep -> unlitActiveColor
        isActive -> litColor
        isPast -> pastColor
        else -> inactiveColor
    }
    val colorSpec: AnimationSpec<Color> =
        if (effectiveMotion == LyricsMotionStyle.STATIC) snap() else tween(240)
    val baseColor by animateColorAsState(
        targetValue = targetBaseColor,
        animationSpec = colorSpec,
        label = "lyricBaseColor"
    )

    var textLayout by remember(displayText, resolvedStyle) { mutableStateOf<TextLayoutResult?>(null) }
    val frameCache = remember(line, nextLineStartMs, displayText) { SweepFrameCache() }

    // Read playback position exclusively inside layer/draw phases so word sweep updates skip recomposition.
    val shaderModifier: Modifier = if (useSweep && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = LyricSweepShaderCache.shader
        if (shader != null) {
            val enableLift = effectiveMotion == LyricsMotionStyle.SMOOTH
            Modifier.graphicsLayer {
                clip = false
                val layout = textLayout
                val headMetrics = if (layout != null && size.width > 0f && size.height > 0f) {
                    frameCache.resolve(
                        layout = layout,
                        line = line,
                        nextLineStartMs = nextLineStartMs,
                        textLength = displayText.length,
                        posMs = positionProvider(),
                        paceLongGaps = sweepAllSyncedLines
                    )
                } else {
                    null
                }
                val clipTopOffsetPx = if (expressiveWave) 5.dp.toPx() else 0f
                if (headMetrics != null) {
                    shader.setFloatUniform("layerSize", size.width, size.height)
                    shader.setFloatUniform("headX", headMetrics.headX)
                    shader.setFloatUniform("spanBehind", spanBehindPx)
                    shader.setFloatUniform("spanAhead", spanAheadPx)
                    shader.setFloatUniform("liftPx", if (enableLift) liftPx else 0f)
                    shader.setFloatUniform("zoomAmt", if (enableLift) waveZoomAmt else 0f)
                    shader.setFloatUniform("baseY", headMetrics.baseY + clipTopOffsetPx)
                    shader.setFloatUniform("lineTop", headMetrics.lineTop + clipTopOffsetPx)
                    shader.setFloatUniform("lineBottom", headMetrics.lineBottom + clipTopOffsetPx)
                    shader.setFloatUniform("lineStart", headMetrics.lineStart)
                    shader.setFloatUniform("prevTop", headMetrics.prevTop + clipTopOffsetPx)
                    shader.setFloatUniform("prevBottom", headMetrics.prevBottom + clipTopOffsetPx)
                    shader.setFloatUniform("prevEnd", headMetrics.prevEnd)
                    shader.setFloatUniform("prevBaseY", headMetrics.prevBaseY + clipTopOffsetPx)
                    shader.setFloatUniform("hasPrev", if (headMetrics.hasPrev) 1f else 0f)
                    shader.setFloatUniform("flowDir", if (headMetrics.isRtl) -1f else 1f)
                    shader.setFloatUniform("bloom", if (enableLift) (if (expressiveWave) 0.58f else 0.34f) else 0.22f)
                    shader.setFloatUniform("bloomR", bloomRPx)
                    shader.setFloatUniform("bloomLag", bloomLagPx)
                    shader.setFloatUniform("bloomSpan", bloomSpanPx)
                    shader.setFloatUniform("highQuality", if (enableLift) 1f else 0f)
                    // A RuntimeShader snapshots its uniforms when the effect is built, so a fresh
                    // effect per frame is required; there is nothing to reuse here.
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
    } else {
        Modifier
    }

    val glowModifier = if (useSweep && spotlightColor != Color.Unspecified) {
        Modifier.drawWithCache {
            val orbBrush = Brush.radialGradient(
                colors = listOf(spotlightColor.copy(alpha = 0.28f), Color.Transparent),
                center = Offset.Zero,
                radius = spotlightRadiusPx
            )
            onDrawWithContent {
                val layout = textLayout
                val metrics = if (layout != null && size.width > 0f) {
                    frameCache.resolve(
                        layout = layout,
                        line = line,
                        nextLineStartMs = nextLineStartMs,
                        textLength = displayText.length,
                        posMs = positionProvider(),
                        paceLongGaps = sweepAllSyncedLines
                    )
                } else {
                    null
                }
                if (metrics != null) {
                    val cx = metrics.headX
                    val cy = (metrics.lineTop + metrics.lineBottom) * 0.5f + if (expressiveWave) 5.dp.toPx() else 0f
                    translate(left = cx, top = cy) {
                        drawCircle(
                            brush = orbBrush,
                            radius = spotlightRadiusPx,
                            center = Offset.Zero
                        )
                    }
                }
                drawContent()
            }
        }
    } else {
        Modifier
    }

    val textInnerModifier = if (expressiveWave) {
        Modifier
            .fillMaxWidth()
            .padding(top = 5.dp, bottom = 2.dp)
    } else {
        Modifier.fillMaxWidth()
    }

    Box(modifier = modifier.then(glowModifier).then(shaderModifier)) {
        Text(
            text = displayText,
            style = resolvedStyle,
            color = baseColor,
            onTextLayout = { textLayout = it },
            modifier = textInnerModifier
        )
        if (useSweep) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        // Nothing is drawn until the head position is known, so a freshly
                        // activated line can never flash fully lit for one frame.
                        val layout = textLayout ?: return@drawWithContent
                        val metrics = frameCache.resolve(
                            layout = layout,
                            line = line,
                            nextLineStartMs = nextLineStartMs,
                            textLength = displayText.length,
                            posMs = positionProvider(),
                            paceLongGaps = sweepAllSyncedLines
                        ) ?: return@drawWithContent
                        val topOffsetPx = if (expressiveWave) 5.dp.toPx() else 0f
                        drawContent()
                        val count = layout.lineCount
                        val cur = metrics.curVisualLine.coerceIn(0, count - 1)

                        // Visual lines above the head stay fully lit: a DstIn with an opaque source
                        // is a no-op, so they need no draw call at all. Only the head line (feathered
                        // gradient) and everything below it (cleared) are masked.
                        val curTop = (if (cur == 0) 0f else layout.getLineTop(cur) + topOffsetPx)
                        val curBottom = if (cur == count - 1) size.height else layout.getLineBottom(cur) + topOffsetPx
                        val curHeight = (curBottom - curTop).coerceAtLeast(0f)
                        if (curHeight > 0f) {
                            val gradStart = metrics.headX - featherPx
                            val gradEnd = (metrics.headX + featherPx).coerceAtLeast(gradStart + 1f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = if (metrics.isRtl) SweepMaskRtl else SweepMaskLtr,
                                    startX = gradStart,
                                    endX = gradEnd
                                ),
                                topLeft = Offset(0f, curTop),
                                size = Size(size.width, curHeight),
                                blendMode = BlendMode.DstIn
                            )
                        }
                        if (cur < count - 1 && curBottom < size.height) {
                            drawRect(
                                color = Color.Transparent,
                                topLeft = Offset(0f, curBottom),
                                size = Size(size.width, size.height - curBottom),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
                Text(
                    text = displayText,
                    style = resolvedStyle,
                    color = litColor,
                    modifier = textInnerModifier
                )
            }
        }
    }
}
