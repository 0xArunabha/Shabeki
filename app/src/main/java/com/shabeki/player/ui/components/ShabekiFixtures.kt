package com.shabeki.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import com.shabeki.player.ui.theme.ShabekiColors

/*
 * The fixtures of the listening bar that the parts are set into: the recessed bed under a row of
 * keys, the walnut panel, the shelf ledge and brass rail a record stands on, and the obi band
 * printed in the record's own ink.
 */

private val ObiDropShadow = Color(0x38000000)

/**
 * The recess a row of keys is set into: darker toward the bottom, shadowed under its top lip,
 * with a thin [lip] catching the light along its lower edge.
 */
fun Modifier.keyBed(
    parts: PartColors,
    cornerRadius: Dp = 6.dp,
    top: Color = parts.bedTop,
    bottom: Color = parts.bedBottom,
    lip: Color = parts.slotEdge
): Modifier = drawWithCache {
    val radius = CornerRadius(cornerRadius.toPx())
    val fill = Brush.verticalGradient(listOf(top, bottom))
    val innerShadow = Brush.verticalGradient(
        0f to parts.shadow,
        1f to Color.Transparent,
        startY = 0f,
        endY = 5.dp.toPx()
    )
    val hairline = 1.dp.toPx()
    onDrawBehind {
        drawRoundRect(brush = fill, cornerRadius = radius)
        drawRoundRect(brush = innerShadow, cornerRadius = radius)
        drawLine(
            color = lip,
            start = Offset(radius.x, size.height + hairline * 0.5f),
            end = Offset(size.width - radius.x, size.height + hairline * 0.5f),
            strokeWidth = hairline
        )
    }
}

/** A panel of walnut (night) or pale ash (day), lit along its top edge. */
fun Modifier.walnutPanel(parts: PartColors, cornerRadius: Dp = 0.dp): Modifier = drawWithCache {
    val radius = CornerRadius(cornerRadius.toPx())
    val fill = Brush.verticalGradient(listOf(parts.panelTop, parts.panelBottom))
    val hairline = 1.dp.toPx()
    onDrawBehind {
        drawRoundRect(brush = fill, cornerRadius = radius)
        drawLine(
            color = parts.panelHighlight,
            start = Offset(radius.x, hairline * 0.5f),
            end = Offset(size.width - radius.x, hairline * 0.5f),
            strokeWidth = hairline
        )
    }
}

/**
 * A pool of light falling on the room from above, centred horizontally and [centerY] down from
 * the top (the middle when null). [color] is read while drawing, so it can follow an animation
 * without recomposing anything.
 */
fun Modifier.lampPool(
    color: () -> Color,
    radius: Dp,
    centerY: Dp? = null
): Modifier = drawBehind {
    val light = color()
    if (light.alpha <= 0.004f) return@drawBehind
    val r = radius.toPx()
    val center = Offset(size.width / 2f, centerY?.toPx() ?: (size.height / 2f))
    drawCircle(
        brush = Brush.radialGradient(
            0f to light,
            0.72f to light.copy(alpha = 0f),
            center = center,
            radius = r
        ),
        radius = r,
        center = center
    )
}

/** The shelf ledge a record stands on, with its shadow on the wall below. */
@Composable
fun ShelfLedge(modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val parts = currentPartColors()
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                val hairline = 1.dp.toPx()
                val drop = 8.dp.toPx()
                val shade = Brush.verticalGradient(
                    listOf(parts.shadow, Color.Transparent),
                    startY = size.height,
                    endY = size.height + drop
                )
                onDrawBehind {
                    drawRect(shade, topLeft = Offset(0f, size.height), size = Size(size.width, drop))
                    drawRect(parts.ledge)
                    drawRect(parts.ledgeHighlight, size = Size(size.width, hairline))
                }
            }
    )
}

/** The brass rail a sleeve stands on in Now Playing. */
@Composable
fun BrassRail(modifier: Modifier = Modifier, height: Dp = 7.dp) {
    val parts = currentPartColors()
    Spacer(
        modifier = modifier
            .height(height)
            .drawWithCache {
                val hairline = 1.dp.toPx()
                val radius = CornerRadius(1.dp.toPx())
                val metal = Brush.verticalGradient(listOf(parts.brassHi, parts.brassLo))
                val drop = 12.dp.toPx()
                val shade = Brush.verticalGradient(
                    listOf(parts.shadow, Color.Transparent),
                    startY = size.height,
                    endY = size.height + drop
                )
                onDrawBehind {
                    drawRect(
                        shade,
                        topLeft = Offset(size.width * 0.04f, size.height),
                        size = Size(size.width * 0.92f, drop)
                    )
                    drawRoundRect(brush = metal, cornerRadius = radius)
                    drawLine(
                        color = Color(0x73FFF0D2),
                        start = Offset(radius.x, hairline * 0.5f),
                        end = Offset(size.width - radius.x, hairline * 0.5f),
                        strokeWidth = hairline
                    )
                }
            }
    )
}

/**
 * An obi band printed in the record's [ink]: two fine rules run along it, inset from its edges,
 * and it casts a hard little shadow on what it wraps. [ink] is read while drawing, so the band can
 * ease from one record's ink to the next without recomposing its content. [contentModifier] goes on
 * the printing alone, so it can fade in on a band that is already there.
 */
@Composable
fun ObiBand(
    ink: () -> Color,
    modifier: Modifier = Modifier,
    ruleInset: Dp = 5.dp,
    ruleColor: Color = LocalShabekiColors.current.onObi.copy(alpha = 0.4f),
    contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 16.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    contentModifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Box(
        modifier = modifier.drawBehind {
            drawObiBand(ink = ink(), ruleColor = ruleColor, ruleInset = ruleInset.toPx())
        },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(contentModifier)
                .padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Draws an obi band: [ink] over a hard little shadow, with two fine rules inset [ruleInset] from its long
 * edges. [topLeft] and [size] place it, so a band can also be drawn where no layout is, as it flies.
 */
fun DrawScope.drawObiBand(
    ink: Color,
    ruleColor: Color,
    topLeft: Offset = Offset.Zero,
    size: Size = this.size,
    ruleInset: Float = 5.dp.toPx(),
    alpha: Float = 1f
) {
    val hairline = 1.dp.toPx()
    drawRect(ObiDropShadow, topLeft = Offset(topLeft.x, topLeft.y + 2.dp.toPx()), size = size, alpha = alpha)
    drawRect(ink, topLeft = topLeft, size = size, alpha = alpha)
    drawRect(
        ruleColor,
        topLeft = Offset(topLeft.x, topLeft.y + ruleInset),
        size = Size(size.width, hairline),
        alpha = alpha
    )
    drawRect(
        ruleColor,
        topLeft = Offset(topLeft.x, topLeft.y + size.height - ruleInset - hairline),
        size = Size(size.width, hairline),
        alpha = alpha
    )
}

/** A bare pilot lens, for a lamp set into a key or a panel rather than a bezel of its own. */
@Composable
fun LampDot(on: Boolean, modifier: Modifier = Modifier, size: Dp = 6.dp) {
    val colors = LocalShabekiColors.current
    val level = animateLampLevel(on, "lampDot")
    Canvas(modifier = modifier.size(size)) {
        drawPilotLamp(
            center = center,
            lampRadius = this.size.minDimension / 2f,
            level = level.value,
            lampOn = colors.lamp,
            lampOff = colors.lampOff
        )
    }
}

/**
 * Rules a group of rows like a page of a ledger instead of boxing it in a card: a heavy line over a
 * hairline across the head, and a hairline under the last row. Nothing is filled, so the rows sit on
 * the room's own paper or wood. Leave about 5dp of top padding inside it for the double rule.
 */
fun Modifier.ledgerSection(colors: ShabekiColors): Modifier = drawBehind {
    val heavy = 1.5.dp.toPx()
    val hair = 0.8.dp.toPx()
    val gap = 2.dp.toPx()
    val ink = colors.onSurface.copy(alpha = if (colors.isDark) 0.30f else 0.42f)
    drawRect(ink, topLeft = Offset.Zero, size = Size(size.width, heavy))
    drawRect(colors.outlineVariant, topLeft = Offset(0f, heavy + gap), size = Size(size.width, hair))
    drawRect(colors.outlineVariant, topLeft = Offset(0f, size.height - hair), size = Size(size.width, hair))
}

private val SlipShape = RoundedCornerShape(3.dp)

/**
 * A request slip, the card a listener fills in at the bar: ivory stock with a printed line to write
 * on, lying on the table with a soft shadow. [lift] (0 to 1) raises it a little while it is being
 * written on. Write on it in [PartColors.keyInk]. The line runs from [ruleStart] to [ruleEnd] from
 * the right edge, just under a single line of text.
 */
fun Modifier.requestSlip(
    parts: PartColors,
    lift: () -> Float = { 0f },
    ruleStart: Dp = 43.dp,
    ruleEnd: Dp = 14.dp
): Modifier = this
    .graphicsLayer {
        val l = lift().coerceIn(0f, 1f)
        shadowElevation = (1.5f + 4.5f * l).dp.toPx()
        translationY = -(1.5f * l).dp.toPx()
        shape = SlipShape
        clip = false
    }
    .drawWithCache {
        val paper = Brush.verticalGradient(listOf(parts.keyTop, parts.keyBottom))
        val radius = CornerRadius(3.dp.toPx())
        val rule = 1.dp.toPx()
        val ruleColor = parts.keyInk.copy(alpha = 0.16f)
        onDrawBehind {
            drawRoundRect(brush = paper, cornerRadius = radius)
            val y = size.height - 11.dp.toPx()
            drawLine(ruleColor, Offset(ruleStart.toPx(), y), Offset(size.width - ruleEnd.toPx(), y), rule)
        }
    }

/**
 * One line of a ledger: a hairline under the row, and no card around it. A [lit] row (the one that
 * is playing) catches the lamp: a soft amber glow spreading from its left edge.
 */
fun Modifier.ledgerRow(colors: ShabekiColors, lit: Boolean = false): Modifier = drawBehind {
    if (lit) {
        drawRect(
            Brush.horizontalGradient(
                0f to colors.lamp.copy(alpha = if (colors.isDark) 0.16f else 0.20f),
                1f to Color.Transparent,
                startX = 0f,
                endX = size.width * 0.8f
            )
        )
    }
    val hair = 0.8.dp.toPx()
    drawRect(colors.outlineVariant, topLeft = Offset(0f, size.height - hair), size = Size(size.width, hair))
}
