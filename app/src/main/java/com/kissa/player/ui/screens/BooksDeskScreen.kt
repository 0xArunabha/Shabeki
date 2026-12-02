package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt

@Composable
internal fun DostoyDeskScreen(
    modernBooks: List<BookItem>,
    featuredAudiobooks: List<BookItem>,
    featuredEbooks: List<BookItem>,
    isLoadingFeatured: Boolean,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    measuredWpm: Int = 220,
    onOpenCatalog: (DostoyCatalogFilter) -> Unit,
    onOpenQuickTopic: (String, DostoyCatalogFilter) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onResumeBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val recentResumeBook = remember(savedBooks, bookProgressMap) {
        val sortedProgress = bookProgressMap.values.sortedByDescending { it.updatedAtMs }
        sortedProgress.firstNotNullOfOrNull { p -> savedBooks.firstOrNull { it.id == p.bookId } }
            ?: savedBooks.firstOrNull()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "dostoy_desk_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "DOSTOY READING ROOM",
                        style = typo.monoMicro,
                        color = colors.primary
                    )
                    Text(
                        text = "Desk",
                        style = typo.crateDisplay,
                        color = colors.onSurface
                    )
                    Text(
                        text = "Continue reading & curated picks",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.95f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Import EPUB or TXT books") { onImportLocalBook() }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "+ Import",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface
                    )
                }
            }
        }

        if (recentResumeBook != null) {
            val prog = bookProgressMap[recentResumeBook.id]
            item(key = "dostoy_resume_card") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onResumeBook(recentResumeBook) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(50.dp)
                            .height(72.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        BookCoverArtwork(book = recentResumeBook, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val timeLeft = estimateBookTimeLeftLabel(recentResumeBook, prog, measuredWpm)
                        val stateTag = when {
                            prog?.isFinished == true -> "FINISHED ✓"
                            recentResumeBook.mediaType == BookMediaType.AUDIOBOOK -> buildString {
                                append("CONTINUE LISTENING · CH. ${(prog?.chapterIndex ?: 0) + 1}")
                                if (timeLeft != null) append(" · $timeLeft")
                            }
                            else -> {
                                val pct = ((prog?.progressFraction ?: 0f) * 100f).roundToInt()
                                buildString {
                                    append(if (pct > 0) "CONTINUE READING · $pct%" else "ON YOUR DESK")
                                    if (timeLeft != null) append(" · $timeLeft")
                                }
                            }
                        }
                        Text(stateTag, style = typo.uiMicro, color = colors.primary)
                        Text(
                            text = stylizeScriptText(recentResumeBook.title),
                            style = typo.ledgerTitle.forScript(recentResumeBook.title),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(recentResumeBook.author),
                            style = typo.body.copy(fontSize = 12.sp).forScript(recentResumeBook.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (recentResumeBook.mediaType == BookMediaType.AUDIOBOOK) {
                                Icons.Rounded.Headphones
                            } else {
                                Icons.AutoMirrored.Rounded.MenuBook
                            },
                            contentDescription = "Continue",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Quick literary shelves strip
        item(key = "dostoy_quick_topics") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DOSTOY_TOPICS, key = { it.title }) { topic ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), CircleShape)
                            .clickable { onOpenQuickTopic(topic.query, topic.filter) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(topic.tint)
                        )
                        Text(
                            text = topic.title,
                            style = typo.uiMicro,
                            color = colors.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Modern Essentials Shelf (Contemporary Bestsellers + Open Library Trending)
        item(key = "dostoy_modern_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "CONTEMPORARY · OPEN LIBRARY",
                    title = "Modern Essentials",
                    actionLabel = "EXPLORE",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.MODERN) }
                )
                if (isLoadingFeatured && modernBooks.isEmpty()) {
                    DostoyLoadingStrip("Gathering contemporary bestsellers & Open Library picks...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(modernBooks, key = { "desk_mod_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }

        // LibriVox Audiobooks Shelf
        item(key = "dostoy_audiobooks_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "LIBRIVOX · SPOKEN WORD",
                    title = "Audiobooks",
                    actionLabel = "SEARCH",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.AUDIOBOOK) }
                )
                if (isLoadingFeatured && featuredAudiobooks.isEmpty()) {
                    DostoyLoadingStrip("Cataloging LibriVox spoken editions...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featuredAudiobooks, key = { "desk_ab_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }

        // Open E-Books Shelf
        item(key = "dostoy_ebooks_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "INTERNET ARCHIVE · EPUB & TEXT",
                    title = "Literary Editions",
                    actionLabel = "EXPLORE",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.EBOOK) }
                )
                if (isLoadingFeatured && featuredEbooks.isEmpty()) {
                    DostoyLoadingStrip("Gathering public-domain EPUB editions...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featuredEbooks, key = { "desk_eb_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }
    }
}

