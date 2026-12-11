package com.shabeki.player.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.ui.components.BrassRail
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.NewsreaderFamily
import kotlinx.coroutines.delay

/*
 * Shared pieces of the Dostoy reading room: the page-edge progress bar with its ribbon, the
 * printed paperback covers used when a book has no cover image, the shelf of covers on a brass
 * rail, and the deal-in motion that lays covers onto a shelf.
 */

internal val DealEasing: Easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
internal val SnapDealEasing: Easing = CubicBezierEasing(0.3f, 1.3f, 0.5f, 1f)

/** Gilt ribbon colours: the warm one marks a book in progress, the pale one an early page. */
internal val RibbonGold = Color(0xFFC9922E)
internal val RibbonPale = Color(0xFFC9A45E)

/**
 * Reading progress drawn as a book's fore-edge: the pages already read are darker and tighter,
 * the pages left are paler, and a cloth ribbon hangs at your place. [reveal] runs 0 to 1 to
 * riffle the read pages in and slide the ribbon along to its spot.
 */
@Composable
internal fun PageEdgeProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    ribbon: Color = RibbonGold,
    height: Dp = 8.dp,
    ribbonLength: Dp = 18.dp,
    reveal: () -> Float = { 1f }
) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                val hair = 1.dp.toPx().coerceAtLeast(1f)
                fun edgeLines(step: Float) = Path().apply {
                    var x = 0f
                    while (x < size.width) {
                        moveTo(x, 0f)
                        lineTo(x, size.height)
                        x += step
                    }
                }
                val leftLines = edgeLines(3.dp.toPx())
                val readLines = edgeLines(2.5.dp.toPx())
                val leftFill = Brush.verticalGradient(listOf(Color(0xFFF1EAD8), Color(0xFFDCD2BC)))
                val readFill = Brush.verticalGradient(listOf(Color(0xFFD9C7A0), Color(0xFFB59E74)))
                val ribbonW = 7.dp.toPx()
                val ribbonTop = 1.dp.toPx()
                val ribbonLen = ribbonLength.toPx()
                val ribbonPath = Path().apply {
                    moveTo(-ribbonW / 2f, ribbonTop)
                    lineTo(ribbonW / 2f, ribbonTop)
                    lineTo(ribbonW / 2f, ribbonTop + ribbonLen)
                    lineTo(0f, ribbonTop + ribbonLen * 0.76f)
                    lineTo(-ribbonW / 2f, ribbonTop + ribbonLen)
                    close()
                }
                val ribbonSheen = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.2f),
                    0.45f to Color.White.copy(alpha = 0.2f),
                    1f to Color.Black.copy(alpha = 0.15f),
                    startX = -ribbonW / 2f,
                    endX = ribbonW / 2f
                )
                val shadowW = 8.dp.toPx()
                val shadowTop = -3.dp.toPx()
                val shadowH = 14.dp.toPx()
                val ribbonShadow = Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f), Color.Transparent),
                    startX = -shadowW / 2f,
                    endX = shadowW / 2f
                )
                onDrawBehind {
                    val f = fraction.coerceIn(0f, 1f)
                    val r = reveal().coerceIn(0f, 1f)
                    drawRect(
                        Color.Black.copy(alpha = 0.22f),
                        topLeft = Offset(0f, size.height),
                        size = Size(size.width, hair)
                    )
                    drawRect(leftFill)
                    drawPath(leftLines, Color(0x47705A3C), style = Stroke(hair))
                    val readW = size.width * f * r
                    if (readW > 0.5f) {
                        clipRect(right = readW) {
                            drawRect(readFill)
                            drawPath(readLines, Color(0x57503A1E), style = Stroke(hair))
                        }
                    }
                    if (f > 0f) {
                        translate(left = readW.coerceAtLeast(ribbonW / 2f)) {
                            drawRect(ribbonShadow, topLeft = Offset(-shadowW / 2f, shadowTop), size = Size(shadowW, shadowH))
                            drawPath(ribbonPath, ribbon)
                            drawPath(ribbonPath, ribbonSheen)
                        }
                    }
                }
            }
    )
}

/**
 * Lays a card onto a shelf: it slides in from [fromX], [fromY] with a small [turn] and settles,
 * staggered by [index]. With [enabled] false the card is simply there.
 */
@Composable
internal fun Modifier.dostoyDealIn(
    index: Int,
    enabled: Boolean,
    baseDelayMs: Int = 0,
    fromX: Dp = 48.dp,
    fromY: Dp = 0.dp,
    turn: Float = 4f,
    staggerMs: Int = 80,
    durationMs: Int = 700,
    easing: Easing = DealEasing
): Modifier {
    val t = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (t.value < 1f) {
            t.animateTo(1f, tween(durationMs, delayMillis = baseDelayMs + index * staggerMs, easing = easing))
        }
    }
    return this.graphicsLayer {
        val v = t.value
        val k = 1f - v
        alpha = v.coerceIn(0f, 1f)
        translationX = k * fromX.toPx()
        translationY = k * fromY.toPx()
        rotationZ = k * turn
    }
}

/** Fades and lifts a block into place after [delayMs]; used for the desk's staggered entrance. */
@Composable
internal fun Modifier.dostoyRise(delayMs: Int, enabled: Boolean, rise: Dp = 14.dp, durationMs: Int = 760): Modifier {
    val t = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (t.value < 1f) t.animateTo(1f, tween(durationMs, delayMillis = delayMs, easing = DealEasing))
    }
    return this.graphicsLayer {
        alpha = t.value.coerceIn(0f, 1f)
        translationY = (1f - t.value) * rise.toPx()
    }
}

// ---------------------------------------------------------------------------------------------
// Printed paperback covers
// ---------------------------------------------------------------------------------------------

/**
 * A modernist printed paperback: a flat paper field, one geometric motif in a second ink, and the
 * title set in the cover's ink. [board] is the binding colour, used for the inside of the cover
 * and for the obi band when the book is pulled from the shelf.
 */
internal data class PrintedCoverSpec(
    val field: Color,
    val motif: Int,
    val accent: Color,
    val accent2: Color,
    val ink: Color,
    val subInk: Color,
    val board: Color
)

private val PrintedCovers = listOf(
    PrintedCoverSpec(Color(0xFFEFE6D2), 0, Color(0xFF2B3A67), Color(0xFFC9922E), Color(0xFF1C1A17), Color(0xFF5A534A), Color(0xFF2B3A67)),
    PrintedCoverSpec(Color(0xFFECE6D9), 1, Color(0xFFB3262A), Color(0xFFB3262A), Color(0xFF1C1A17), Color(0xFF5A534A), Color(0xFF8E1F22)),
    PrintedCoverSpec(Color(0xFFD3DDCB), 2, Color(0xE6C96F6F), Color(0xD92F5D4A), Color(0xFF1C1A17), Color(0xFF4A5148), Color(0xFF2F5D4A)),
    PrintedCoverSpec(Color(0xFF1F4E5A), 3, Color(0xFFEEE8DA), Color(0xFFEEE8DA), Color(0xFFEEE8DA), Color(0xFFBCD0CF), Color(0xFF173C45)),
    PrintedCoverSpec(Color(0xFFEFE7D4), 4, Color(0xFF1A4F40), Color(0xFF1A4F40), Color(0xFF1C1A17), Color(0xFF5A534A), Color(0xFF1A4F40)),
    PrintedCoverSpec(Color(0xFF4B5257), 5, Color(0xFFE9B949), Color(0xFFE9B949), Color(0xFFEEE8DA), Color(0xFFC9CCC9), Color(0xFF3E454A)),
    PrintedCoverSpec(Color(0xFF1F2C4C), 6, Color(0xFFE9E2CF), Color(0xFFE9E2CF), Color(0xFFEDE6D3), Color(0xFFB9C0D2), Color(0xFF17213A)),
    PrintedCoverSpec(Color(0xFF2B1B1F), 7, Color(0xFFE8DCC4), Color(0xFFE8DCC4), Color(0xFFEFE6D6), Color(0xFFCDBFB9), Color(0xFF4A1E24))
)

/** The same title always gets the same printed cover. */
internal fun printedCoverFor(key: String): PrintedCoverSpec {
    val hash = key.fold(7) { acc, c -> acc * 31 + c.code }
    return PrintedCovers[Math.floorMod(hash, PrintedCovers.size)]
}

/** Paints the field and motif of a printed cover into a [w] by [h] box at the origin. */
internal fun DrawScope.drawPrintedCoverArt(spec: PrintedCoverSpec, w: Float, h: Float) {
    clipRect(0f, 0f, w, h) {
        drawRect(spec.field, size = Size(w, h))
        when (spec.motif) {
            0 -> {
                // A low sun over the page, with a small gilt block.
                drawCircle(spec.accent, radius = w * 0.62f, center = Offset(w * 0.96f, h * 0.70f))
                drawRect(spec.accent2, topLeft = Offset(w * 0.86f * 0.18f, h * 0.91f * 0.62f), size = Size(w * 0.14f, h * 0.09f))
            }
            1 -> {
                // One diagonal slash across the field.
                val band = Path().apply {
                    moveTo(w * 0.30f, h * 1.05f)
                    lineTo(w * 0.52f, h * 1.05f)
                    lineTo(w * 1.05f, h * 0.18f)
                    lineTo(w * 1.05f, -h * 0.05f)
                    close()
                }
                drawPath(band, spec.accent)
            }
            2 -> {
                // Two overlapping circles.
                drawCircle(spec.accent, radius = w * 0.23f, center = Offset(w * 0.40f, h * 0.64f))
                drawCircle(spec.accent2, radius = w * 0.23f, center = Offset(w * 0.60f, h * 0.64f))
            }
            3 -> {
                // A pale sea rising at the foot of the cover.
                drawOval(spec.accent, topLeft = Offset(w * 0.5f - w * 0.88f, h * 1.06f - h * 0.39f), size = Size(w * 1.76f, h * 0.78f))
            }
            4 -> {
                // A block of fine vertical rules, like strings.
                val left = w * 0.2f
                val top = h * 0.462f
                val ruleW = w * 0.016f
                val step = w * 0.073f
                var x = left
                while (x < left + w * 0.6f) {
                    drawRect(spec.accent, topLeft = Offset(x, top), size = Size(ruleW, h * 0.34f))
                    x += step
                }
            }
            5 -> {
                // One lit window.
                drawRect(spec.accent, topLeft = Offset(w * 0.612f, h * 0.44f), size = Size(w * 0.15f, h * 0.12f))
            }
            6 -> {
                // A moon.
                drawCircle(spec.accent, radius = w * 0.25f, center = Offset(w * 0.66f, h * 0.58f))
            }
            else -> {
                // A lit doorway.
                drawRect(spec.accent, topLeft = Offset(w * 0.42f, h * 0.462f), size = Size(w * 0.16f, h * 0.34f))
            }
        }
    }
}

/** A printed cover with its title and author set on it; the fallback when a book has no image. */
@Composable
internal fun DostoyPrintedCover(title: String, author: String, modifier: Modifier = Modifier) {
    val spec = remember(title) { printedCoverFor(title) }
    BoxWithConstraints(modifier = modifier.drawBehind { drawPrintedCoverArt(spec, size.width, size.height) }) {
        val w = maxWidth
        val density = LocalDensity.current
        val titleSize = with(density) { (w * 0.135f).toSp() }
        val authorSize = with(density) { (w * 0.072f).toSp() }
        Column(
            modifier = Modifier.padding(start = w * 0.107f, end = w * 0.086f, top = w * 0.1f),
            verticalArrangement = Arrangement.spacedBy(w * 0.04f)
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = NewsreaderFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = titleSize,
                    lineHeight = titleSize * 1.1f
                ),
                color = spec.ink,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (author.isNotBlank() && w >= 56.dp) {
                Text(
                    text = author,
                    style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = authorSize, lineHeight = authorSize * 1.3f),
                    color = spec.subInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shelf of covers
// ---------------------------------------------------------------------------------------------

private val CoverShape = RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 3.dp, bottomEnd = 3.dp)

/** A paperback standing on a shelf: cover art, a spine crease on the left and a soft drop shadow. */
@Composable
internal fun DostoyShelfCover(
    book: BookItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 96.dp
) {
    Box(
        modifier = modifier
            .width(width)
            .height(width * 1.5f)
            .drawBehind {
                val inset = 4.dp.toPx()
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent),
                        startY = size.height - 10.dp.toPx(),
                        endY = size.height + 6.dp.toPx()
                    ),
                    topLeft = Offset(inset, size.height - 10.dp.toPx()),
                    size = Size(size.width - inset * 2f, 16.dp.toPx())
                )
            }
            .shabekiTactilePress(pressedScale = 0.96f)
            .clip(CoverShape)
            .clickable(role = Role.Button, onClickLabel = "Open ${book.title}", onClick = onClick)
    ) {
        BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
        SpineCrease(Modifier.fillMaxHeight().width(width * 0.0625f))
    }
}

/** The pressed fold along a paperback's spine. */
@Composable
internal fun SpineCrease(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawBehind {
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.2f),
                    0.55f to Color.White.copy(alpha = 0.16f),
                    1f to Color.Transparent
                )
            )
        }
    )
}

/**
 * A row of covers standing on a brass rail. The first covers are dealt onto the shelf the first
 * time it appears; scrolling it later leaves them be.
 */
@Composable
internal fun DostoyCoverShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    dealDelayMs: Int = 0
) {
    // Saved with the list item, so scrolling the shelf off and back does not deal it again.
    var dealt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (dealt) return@LaunchedEffect
        delay(dealDelayMs + 1200L)
        dealt = true
    }
    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(books, key = { _, b -> "${keyPrefix}_${b.id}" }) { index, book ->
                DostoyShelfCover(
                    book = book,
                    onClick = { onOpenBook(book) },
                    modifier = Modifier.dostoyDealIn(index = index, enabled = !dealt && index < 6, baseDelayMs = dealDelayMs)
                )
            }
        }
        BrassRail(modifier = Modifier.fillMaxWidth().dostoyDrawRail(enabled = !dealt, delayMs = dealDelayMs), height = 4.dp)
    }
}

/** Draws a rail out from the left edge, like a shelf being slid in. */
@Composable
internal fun Modifier.dostoyDrawRail(enabled: Boolean, delayMs: Int = 0): Modifier {
    val t = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (t.value < 1f) t.animateTo(1f, tween(800, delayMillis = delayMs, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
    }
    return this.graphicsLayer {
        scaleX = t.value.coerceIn(0f, 1f)
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
    }
}

/** No ripple, for surfaces whose own motion answers the tap. */
@Composable
internal fun rememberQuietInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }
