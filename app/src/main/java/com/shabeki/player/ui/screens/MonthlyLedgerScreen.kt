package com.shabeki.player.ui.screens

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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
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
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.MonthlyLedgerSummary
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.ListenerPassCard
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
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
    modifier: Modifier = Modifier,
    listenerProfile: ListenerProfile? = null,
    activeGearName: String = "",
    outputDeviceType: String = "",
    onEditProfile: (() -> Unit)? = null,
    onToggleGuestMode: ((Boolean) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
                        .background(colors.primary)
                        .clickable(role = Role.Button, onClickLabel = "Share monthly summary") {
                            onShareLedger(summary)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    Text("Share", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                }
            }
        }

        if (listenerProfile != null) {
            item(key = "ledger_profile") {
                val totalMin = remember(logs) { logs.sumOf { it.durationPlayedMs } / 60_000L }
                val profileSummary = remember(totalMin, logs.size, savedBooks.size) {
                    val hrs = String.format(Locale.US, "%.1f", totalMin / 60f)
                    "$hrs hrs, ${logs.size} plays, ${savedBooks.size} books"
                }
                ListenerPassCard(
                    profile = listenerProfile,
                    activeGearName = activeGearName,
                    outputDeviceType = outputDeviceType,
                    listeningSummary = profileSummary,
                    onEditPass = onEditProfile,
                    onToggleGuestMode = onToggleGuestMode
                )
            }
        }

        item(key = "ledger_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedgerMetricTile(
                        label = "Listening",
                        value = formatMinutesCompact(summary.listeningMinutes),
                        sub = "${summary.listeningSessions} sessions",
                        modifier = Modifier.weight(1f)
                    )
                    LedgerMetricTile(
                        label = "Reading",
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
                        label = "Books finished",
                        value = "${summary.booksFinishedCount}",
                        sub = summary.finishedBookTitles.firstOrNull() ?: "None finished yet",
                        modifier = Modifier.weight(1f)
                    )
                    LedgerMetricTile(
                        label = "Reading streak",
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
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("Top artists", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                }
                if (summary.topArtists.isEmpty()) {
                    Text(
                        text = "Nothing played in ${summary.monthTitle}.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    summary.topArtists.forEachIndexed { idx, stat ->
                        if (idx > 0) ShabekiLedgerDivider()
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
                                text = "${mins} min, ${stat.sessionCount} plays",
                                style = typo.monoMicro,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    ShabekiLedgerDivider()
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
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("Finished in ${summary.monthTitle}", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                }
                if (summary.finishedBookTitles.isEmpty()) {
                    Text(
                        text = "Books and audiobooks you finish show up here.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    summary.finishedBookTitles.forEachIndexed { idx, title ->
                        if (idx > 0) ShabekiLedgerDivider()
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, style = typo.bodyMedium.copy(fontSize = 11.5.sp), color = colors.onSurfaceVariant)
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
