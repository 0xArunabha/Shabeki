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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DailyReadingStat
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.MonthlyLedgerSummary
import com.kissa.player.data.source.MonthlyLedgerEngine
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import java.util.Locale

@Composable
fun MonthlyLedgerScreen(
    yearMonth: String,
    logs: List<ListeningLogEntry>,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    dailyReadingStats: List<DailyReadingStat>,
    onShiftMonth: (Long) -> Unit,
    onShareLedger: (MonthlyLedgerSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val summary = remember(yearMonth, logs, savedBooks, bookProgressMap, dailyReadingStats) {
        MonthlyLedgerEngine.computeMonthlyLedger(
            yearMonth = yearMonth,
            logs = logs,
            savedBooks = savedBooks,
            bookProgressMap = bookProgressMap,
            dailyReadingStats = dailyReadingStats
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "ledger_hdr") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(role = Role.Button, onClickLabel = "Previous month") { onShiftMonth(-1L) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = colors.onSurface
                        )
                    }
                    Column {
                        Text(summary.monthTitle, style = typo.crateDisplay.copy(fontSize = 24.sp), color = colors.onSurface)
                        Text(summary.yearMonth, style = typo.monoMicro, color = colors.onSurfaceVariant)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(role = Role.Button, onClickLabel = "Next month") { onShiftMonth(1L) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = colors.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primaryContainer)
                        .border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Share monthly ledger picture") {
                            onShareLedger(summary)
                        }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("SHARE CARD", style = typo.uiMicro.copy(fontWeight = FontWeight.Bold), color = colors.primary)
                }
            }
        }

        item(key = "ledger_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedgerMetricTile(
                        label = "LISTENING TIME",
                        value = formatMinutesCompact(summary.listeningMinutes),
                        sub = "${summary.listeningSessions} sessions",
                        modifier = Modifier.weight(1f)
                    )
                    LedgerMetricTile(
                        label = "READING TIME",
                        value = formatMinutesCompact(summary.readingMinutes),
                        sub = "${summary.readingDaysInMonth} active days",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedgerMetricTile(
                        label = "BOOKS FINISHED",
                        value = "${summary.booksFinishedCount}",
                        sub = summary.finishedBookTitles.firstOrNull() ?: "None finished yet",
                        modifier = Modifier.weight(1f)
                    )
                    LedgerMetricTile(
                        label = "READING STREAK",
                        value = "${summary.currentStreakDays}d",
                        sub = "Best streak: ${summary.bestStreakDays}d",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "ledger_artists") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("TOP ARTISTS THIS MONTH", style = typo.uiMicro, color = colors.primary)
                }
                if (summary.topArtists.isEmpty()) {
                    Text(
                        text = "No listening sessions recorded for ${summary.monthTitle}.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    summary.topArtists.forEachIndexed { idx, stat ->
                        if (idx > 0) KissaLedgerDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stylizeScriptText("${idx + 1}. ${stat.artist}"),
                                style = typo.ledgerTitle.forScript(stat.artist),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            val mins = (stat.totalMs / 60_000f).toInt().coerceAtLeast(1)
                            Text(
                                text = "${mins}m · ${stat.sessionCount} plays",
                                style = typo.monoMicro,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    KissaLedgerDivider()
                    Text(
                        text = "Top album: ${summary.topAlbum}",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item(key = "ledger_books") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("FINISHED IN ${summary.monthTitle.uppercase(Locale.US)}", style = typo.uiMicro, color = colors.primary)
                }
                if (summary.finishedBookTitles.isEmpty()) {
                    Text(
                        text = "Finish any e-book or audiobook chapter set to record it here.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    summary.finishedBookTitles.forEachIndexed { idx, title ->
                        if (idx > 0) KissaLedgerDivider()
                        Text(
                            text = stylizeScriptText(title),
                            style = typo.ledgerTitle.forScript(title),
                            color = colors.onSurface
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun LedgerMetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, style = typo.uiMicro, color = colors.onSurfaceVariant)
        Text(value, style = typo.crateDisplay.copy(fontSize = 24.sp), color = colors.primary)
        Text(
            text = sub,
            style = typo.body.copy(fontSize = 12.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatMinutesCompact(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
