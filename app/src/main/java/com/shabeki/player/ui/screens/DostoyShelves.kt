package com.shabeki.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.ui.components.BrassRail
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ledgerRow
import com.shabeki.player.ui.components.ledgerSection
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.SpaceMonoFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val SpineParchmentInk = Color(0xFFF3ECDD)
private val SpineGiltRule = Color(0x88E7C888)
private val BookCoverShape = RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 3.dp, bottomEnd = 3.dp)

/**
 * Wide reading-progress cards with live [PageEdgeProgress] and cloth ribbon for the user's most
 * read / active books on the Reading Desk.
 */
@Composable
internal fun DeskReadingProgressShelf(
    books: List<BookItem>,
    progressMap: Map<String, BookProgress>,
    measuredWpm: Int,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    dealDelayMs: Int = 0
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var dealt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!dealt) {
            delay(dealDelayMs + 1100L)
            dealt = true
        }
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = books,
            key = { idx, b -> "${keyPrefix}_prog_${idx}_${b.id}" },
            contentType = { _, _ -> "desk_reading_progress" }
        ) { index, book ->
            val progress = progressMap[book.id]
            val fraction = if (progress?.isFinished == true) 1f else (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
            val pct = (fraction * 100f).roundToInt()
            val timeLeft = estimateBookTimeLeftLabel(book, progress, measuredWpm)
            val statusText = when {
                progress?.isFinished == true -> "Finished"
                pct > 0 && timeLeft != null -> "$pct%, $timeLeft"
                pct > 0 -> "$pct% read"
                timeLeft != null -> timeLeft
                else -> "Open to start"
            }

            Row(
                modifier = Modifier
                    .width(256.dp)
                    .dostoyDealIn(index = index, enabled = !dealt && index < 4, baseDelayMs = dealDelayMs, fromX = 28.dp, turn = 1.5f)
                    .shabekiTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) }
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 60.dp, height = 90.dp)
                        .clip(BookCoverShape)
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    SpineCrease(Modifier.fillMaxHeight().width(4.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(90.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.editorialSubhead.copy(
                                fontFamily = NewsreaderFamily,
                                fontSize = 16.sp,
                                lineHeight = 19.sp
                            ).forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(book.author),
                            style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PageEdgeProgress(
                            fraction = fraction,
                            ribbon = if (fraction < 0.1f) RibbonPale else RibbonGold,
                            height = 6.dp,
                            ribbonLength = 12.dp
                        )
                        Text(
                            text = statusText,
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = if (fraction > 0f) colors.primary else colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Paperback covers standing on a brass rail with title, author, and optional publication year
 * printed cleanly below the rail.
 */
@Composable
internal fun DeskLabeledCoverShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    coverWidth: Dp = 118.dp,
    horizontalPadding: Dp = 20.dp,
    dealDelayMs: Int = 0
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var dealt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!dealt) {
            delay(dealDelayMs + 1100L)
            dealt = true
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        // Continuous brass rail positioned flush beneath the cover bottoms while covers + captions scroll as one row.
        BrassRail(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp + coverWidth * 1.5f, start = horizontalPadding, end = horizontalPadding)
                .dostoyDrawRail(enabled = !dealt, delayMs = dealDelayMs),
            height = 4.dp
        )
        LazyRow(
            contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = books,
                key = { idx, b -> "${keyPrefix}_lbl_${idx}_${b.id}" },
                contentType = { _, _ -> "desk_labeled_cover" }
            ) { index, book ->
                Column(
                    modifier = Modifier
                        .width(coverWidth)
                        .dostoyDealIn(index = index, enabled = !dealt && index < 6, baseDelayMs = dealDelayMs),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DostoyShelfCover(
                        book = book,
                        width = coverWidth,
                        onClick = { onOpenBook(book) }
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) },
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.ledgerTitle.copy(
                                fontFamily = NewsreaderFamily,
                                fontSize = 14.sp,
                                lineHeight = 17.sp
                            ).forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(book.author),
                            style = typo.body.copy(fontSize = 11.5.sp).forScript(book.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.yearLabel.isNotBlank()) {
                            Text(
                                text = book.yearLabel,
                                style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontSize = 10.sp),
                                color = colors.outline,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Standing cloth-bound book spines arranged side by side on a brass rail (used for Poetry so the
 * bookcase shelf stands out sharply from cover carousels).
 */
@Composable
internal fun DeskSpineBookcaseShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    dealDelayMs: Int = 0
) {
    val textMeasurer = rememberTextMeasurer()
    var dealt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!dealt) {
            delay(dealDelayMs + 1100L)
            dealt = true
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            itemsIndexed(
                items = books,
                key = { idx, b -> "${keyPrefix}_sp_${idx}_${b.id}" },
                contentType = { _, _ -> "desk_book_spine" }
            ) { index, book ->
                val (widthInt, heightInt) = remember(book.id, book.title) {
                    spineDimensionsFor(book.id.ifBlank { book.title })
                }
                val spec = remember(book.title) { printedCoverFor(book.title) }
                val titleStyle = remember(book.title) {
                    TextStyle(
                        fontFamily = NewsreaderFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = SpineParchmentInk
                    ).forScript(book.title, useSerif = true)
                }
                val isCompactSpine = widthInt < 38
                val authorLabel = remember(book.author, isCompactSpine) {
                    val trimmed = book.author.trim()
                    val last = trimmed.substringAfterLast(' ').ifBlank { trimmed }
                    if (isCompactSpine && trimmed.isNotBlank() && trimmed.all { it.code < 128 }) {
                        val parts = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
                        if (parts.size >= 2) "${parts.first().first()}.${parts.last().first()}." else last
                    } else {
                        last
                    }
                }
                val authorStyle = remember(authorLabel, isCompactSpine) {
                    TextStyle(
                        fontFamily = IbmPlexSansFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (isCompactSpine) 8.5.sp else 9.5.sp,
                        color = SpineParchmentInk.copy(alpha = 0.78f)
                    ).forScript(authorLabel)
                }

                Box(
                    modifier = Modifier
                        .width(widthInt.dp)
                        .height(heightInt.dp)
                        .dostoyDealIn(
                            index = index,
                            enabled = !dealt && index < 8,
                            baseDelayMs = dealDelayMs,
                            fromX = 0.dp,
                            fromY = (-18).dp,
                            turn = if (index % 2 == 0) -2f else 2f,
                            staggerMs = 55
                        )
                        .shabekiTactilePress(pressedScale = 0.96f)
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) }
                        .semantics { contentDescription = "${book.title} by ${book.author}" }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Cloth spine base + cylindrical edge shading
                        drawRect(spec.board)
                        drawRect(
                            Brush.horizontalGradient(
                                0f to Color.Black.copy(alpha = 0.28f),
                                0.18f to Color.White.copy(alpha = 0.10f),
                                0.55f to Color.Transparent,
                                0.88f to Color.Black.copy(alpha = 0.14f),
                                1f to Color.Black.copy(alpha = 0.34f)
                            )
                        )
                        // Gilt head and foot bands
                        val ruleH = 1.dp.toPx()
                        val topRuleY = 12.dp.toPx()
                        val botRuleY = size.height - 22.dp.toPx()
                        drawRect(SpineGiltRule, Offset(4.dp.toPx(), topRuleY), Size(size.width - 8.dp.toPx(), ruleH))
                        drawRect(SpineGiltRule, Offset(4.dp.toPx(), botRuleY), Size(size.width - 8.dp.toPx(), ruleH))
                        drawRect(
                            Color.White.copy(alpha = 0.18f),
                            Offset(0f, 0f),
                            Size(size.width, 1.5.dp.toPx())
                        )

                        // Rotated vertical book title centered along the spine
                        val availableLenPx = (botRuleY - topRuleY - 12.dp.toPx()).roundToInt().coerceAtLeast(1)
                        val titleLayout = textMeasurer.measure(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = titleStyle,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            constraints = Constraints(maxWidth = availableLenPx)
                        )
                        val spineCenter = Offset(size.width / 2f, (topRuleY + botRuleY) / 2f)
                        rotate(degrees = -90f, pivot = spineCenter) {
                            drawText(
                                textLayoutResult = titleLayout,
                                topLeft = Offset(
                                    x = spineCenter.x - titleLayout.size.width / 2f,
                                    y = spineCenter.y - titleLayout.size.height / 2f
                                )
                            )
                        }

                        // Compact author monogram or surname at the foot of the spine
                        if (authorLabel.isNotBlank()) {
                            val authorLayout = textMeasurer.measure(
                                text = stylizeScriptText(authorLabel),
                                style = authorStyle,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1,
                                constraints = Constraints(maxWidth = (size.width - 4.dp.toPx()).roundToInt().coerceAtLeast(1))
                            )
                            drawText(
                                textLayoutResult = authorLayout,
                                topLeft = Offset(
                                    x = (size.width - authorLayout.size.width) / 2f,
                                    y = botRuleY + (size.height - botRuleY - authorLayout.size.height) / 2f
                                )
                            )
                        }
                    }
                }
            }
        }
        BrassRail(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .dostoyDrawRail(enabled = !dealt, delayMs = dealDelayMs),
            height = 5.dp
        )
    }
}

/** Paged 2-row anthology digest columns (used for Short Stories). */
@Composable
internal fun DeskAnthologyDigestShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val columns = remember(books) { chunkForColumns(books, 2) }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(
            items = columns,
            key = { colIdx, _ -> "${keyPrefix}_dig_$colIdx" },
            contentType = { _, _ -> "desk_anthology_col" }
        ) { _, columnBooks ->
            Column(
                modifier = Modifier
                    .width(268.dp)
                    .ledgerSection(colors)
                    .padding(top = 5.dp)
            ) {
                columnBooks.forEach { book ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .ledgerRow(colors)
                            .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) }
                            .padding(vertical = 9.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 46.dp, height = 68.dp)
                                .clip(BookCoverShape)
                        ) {
                            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                            SpineCrease(Modifier.fillMaxHeight().width(3.dp))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stylizeScriptText(book.title, useSerif = true),
                                style = typo.editorialSubhead.copy(
                                    fontFamily = NewsreaderFamily,
                                    fontSize = 15.5.sp,
                                    lineHeight = 19.sp
                                ).forScript(book.title, useSerif = true),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stylizeScriptText(book.author),
                                style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = listOfNotNull(
                                book.yearLabel.takeIf { it.isNotBlank() },
                                book.language.takeIf { it.isNotBlank() }
                            ).joinToString(", ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = typo.monoMicro.copy(fontSize = 10.sp),
                                    color = colors.outline,
                                    maxLines = 1
                                )
                            }
                        }
                        Icon(
                            imageVector = ShabekiIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bibliographic folio index cards (used for Philosophy & Essays). Displays only authentic catalog
 * metadata (title, author, year stamp, language, format) — never boilerplate stub descriptions.
 */
@Composable
internal fun DeskFolioCardsShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = books,
            key = { idx, b -> "${keyPrefix}_fol_${idx}_${b.id}" },
            contentType = { _, _ -> "desk_folio_card" }
        ) { _, book ->
            Row(
                modifier = Modifier
                    .width(246.dp)
                    .height(118.dp)
                    .shabekiTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 62.dp, height = 92.dp)
                        .clip(BookCoverShape)
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    SpineCrease(Modifier.fillMaxHeight().width(3.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (book.yearLabel.isNotBlank()) {
                            Text(
                                text = book.yearLabel,
                                style = typo.editorialSubhead.copy(
                                    fontFamily = NewsreaderFamily,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 18.sp,
                                    lineHeight = 20.sp
                                ),
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.ledgerTitle.copy(
                                fontFamily = NewsreaderFamily,
                                fontSize = 15.5.sp,
                                lineHeight = 19.sp
                            ).forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stylizeScriptText(book.author),
                            style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val fmt = listOfNotNull(
                            book.language.takeIf { it.isNotBlank() },
                            book.sourceFormat.takeIf { it.isNotBlank() }
                        ).joinToString(", ")
                        if (fmt.isNotBlank()) {
                            Text(
                                text = fmt,
                                style = typo.monoMicro.copy(fontSize = 9.5.sp),
                                color = colors.outline,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Landscape spoken-word listening plates for audiobooks, showing narrator, duration, and chapters. */
@Composable
internal fun DeskAudiobookPlatesShelf(
    books: List<BookItem>,
    keyPrefix: String,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = books,
            key = { idx, b -> "${keyPrefix}_abp_${idx}_${b.id}" },
            contentType = { _, _ -> "desk_audiobook_plate" }
        ) { _, book ->
            val durationText = when {
                book.totalDurationMs > 0L -> formatHoursMinutesCompact(book.totalDurationMs)
                book.chapterCount > 1 -> "${book.chapterCount} ch"
                else -> "Audio"
            }
            val voiceLine = book.narrator.takeIf { it.isNotBlank() }?.let { "Read by $it" } ?: book.author

            Row(
                modifier = Modifier
                    .width(232.dp)
                    .height(106.dp)
                    .shabekiTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open audiobook ${book.title}") { onOpenBook(book) }
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerHigh)
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .size(22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xB814100C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.Headphones,
                            contentDescription = null,
                            tint = SpineParchmentInk,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.editorialSubhead.copy(
                                fontFamily = NewsreaderFamily,
                                fontSize = 15.sp,
                                lineHeight = 18.sp
                            ).forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(voiceLine),
                            style = typo.body.copy(fontSize = 11.5.sp).forScript(voiceLine),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = durationText,
                            style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontSize = 10.sp),
                            color = colors.primary,
                            maxLines = 1
                        )
                        if (book.totalDurationMs > 0L && book.chapterCount > 1) {
                            Text(
                                text = "${book.chapterCount} ch",
                                style = typo.monoMicro.copy(fontSize = 10.sp),
                                color = colors.outline,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Two-row linen-backed literary topic index cards with vertical cloth-binding stripe. */
@Composable
internal fun DeskTopicBentoRow(
    topics: List<LiteraryTopic>,
    onSelectTopic: (String, DostoyCatalogFilter) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val columns = remember(topics) { chunkForColumns(topics, 2) }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = columns,
            key = { colIdx, _ -> "topic_col_$colIdx" },
            contentType = { _, _ -> "topic_bento_col" }
        ) { _, colTopics ->
            Column(
                modifier = Modifier.width(172.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                colTopics.forEach { topic ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .shabekiTactilePress(pressedScale = 0.97f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button, onClickLabel = "Browse ${topic.title}") {
                                onSelectTopic(topic.query, topic.filter)
                            }
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .fillMaxHeight()
                                .background(topic.tint)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = topic.title,
                                style = typo.editorialSubhead.copy(
                                    fontFamily = NewsreaderFamily,
                                    fontSize = 14.5.sp,
                                    lineHeight = 17.sp
                                ),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = topic.tag,
                                style = typo.monoMicro.copy(fontSize = 10.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Vertical 2-column editorial display pair used at the bottom of the Reading Desk for Modern books. */
@Composable
internal fun DeskModernEditorialPairRow(
    pair: List<BookItem>,
    onOpenBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        pair.forEach { book ->
            val tag = when {
                book.isPreviewOnly -> "Preview"
                book.mediaType == BookMediaType.AUDIOBOOK -> "Audio"
                book.sourceFormat.isNotBlank() -> book.sourceFormat
                else -> "Book"
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .shabekiTactilePress(pressedScale = 0.97f)
                    .clickable(role = Role.Button, onClickLabel = "Open ${book.title}") { onOpenBook(book) },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.68f)
                        .clip(BookCoverShape)
                        .background(colors.surfaceContainerHigh)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), BookCoverShape)
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    SpineCrease(Modifier.fillMaxHeight().width(5.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.inverseSurface.copy(alpha = 0.82f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = tag,
                            style = typo.monoMicro.copy(fontSize = 9.5.sp),
                            color = colors.surface
                        )
                    }
                }
                Text(
                    text = stylizeScriptText(book.title, useSerif = true),
                    style = typo.editorialSubhead.copy(
                        fontFamily = NewsreaderFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 19.sp
                    ).forScript(book.title, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(book.author),
                    style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

private fun formatHoursMinutesCompact(totalMs: Long): String {
    val totalMin = (totalMs / 60_000L).toInt().coerceAtLeast(1)
    val hrs = totalMin / 60
    val mins = totalMin % 60
    return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
}
