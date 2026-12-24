package com.shabeki.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.formatTimecode
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance

@Composable
fun LogbookScreen(
    logs: List<ListeningLogEntry>,
    onUpdateNote: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
    embeddedHeader: (@Composable () -> Unit)? = null,
    bottomPadding: Dp = 160.dp,
    onOpenMonthlyLedger: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var editingEntry by remember { mutableStateOf<ListeningLogEntry?>(null) }

    val totalPlayedMs = remember(logs) { logs.sumOf { it.durationPlayedMs }.coerceAtLeast(0L) }
    val totalTimeLabel = if (totalPlayedMs < 60_000L) {
        "${totalPlayedMs / 1000L}s"
    } else {
        "${totalPlayedMs / 60_000L}m"
    }
    val topAlbum = remember(logs) {
        logs.groupingBy { it.album }.eachCount().maxByOrNull { it.value }?.key ?: "-"
    }
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
    val entrance = rememberPageEntrance()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .then(if (embeddedHeader == null) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (embeddedHeader != null) {
            item(key = "logbook_embedded_hdr") {
                embeddedHeader()
            }
        } else {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "History",
                    style = typo.crateDisplay,
                    color = colors.onSurface
                )
            }
        }

        // Studio Session Telemetry Strip
        item {
            Column(
                modifier = Modifier.pageEntrance(entrance, 0),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LogMetricCard(label = "Plays", value = logs.size.toString(), modifier = Modifier.weight(1f))
                    LogMetricCard(label = "Listened", value = totalTimeLabel, modifier = Modifier.weight(1f))
                    LogMetricCard(label = "Top album", value = topAlbum, modifier = Modifier.weight(1.4f))
                }
                ShabekiLedgerDivider()
            }
        }

        if (logs.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .pageEntrance(entrance, 1)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = ShabekiIcons.AutoStories,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Nothing played yet",
                        style = typo.editorialSubhead,
                        color = colors.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Songs you play will show up here.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(logs, key = { _, entry -> entry.id }) { index, entry ->
                Column(
                    modifier = glidingRow()
                        .pageEntrance(entrance, 1 + index)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editingEntry = entry }
                        .padding(vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.sourceType.badge,
                            style = typo.bodyMedium.copy(fontSize = 11.5.sp),
                            color = colors.primary
                        )
                        Text(
                            text = dateFmt.format(Date(entry.playedAtMs)),
                            style = typo.monoMicro,
                            color = colors.outline
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stylizeScriptText(entry.title, useSerif = true),
                        style = typo.editorialSubhead.copy(fontSize = 17.sp).forScript(entry.title, useSerif = true),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaArtist = "${entry.artist}, ${entry.album}, ${formatTimecode(entry.durationPlayedMs)}"
                    Text(
                        text = stylizeScriptText(metaArtist),
                        style = typo.body.copy(fontSize = 12.sp).forScript(metaArtist),
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = ShabekiIcons.EditNote,
                            contentDescription = "Edit note",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        val noteDisplay = entry.note.ifBlank { "Add a note…" }
                        Text(
                            text = stylizeScriptText(noteDisplay),
                            style = typo.body.copy(fontSize = 12.sp).forScript(noteDisplay),
                            color = if (entry.note.isBlank()) colors.outline else colors.onSurface,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ShabekiLedgerDivider()
                }
            }
        }

        item { Spacer(modifier = Modifier.height(bottomPadding)) }
    }

    editingEntry?.let { entry ->
        var draft by remember(entry.id) { mutableStateOf(entry.note) }
        PaperDialog(
            onDismissRequest = { editingEntry = null },
            title = {
                Text(
                    text = stylizeScriptText(entry.title, useSerif = true),
                    style = typo.editorialSubhead.forScript(entry.title, useSerif = true),
                    color = colors.onSurface
                )
            },
            text = {
                LedgerTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Note") },
                    singleLine = false,
                    maxLines = 4
                )
            },
            confirmButton = {
                PrintedButton(
                    onClick = {
                        onUpdateNote(entry.id, draft.trim())
                        editingEntry = null
                    }
                ) {
                    Text("Save", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
                }
            },
            dismissButton = {
                PrintedButton(onClick = { editingEntry = null }) {
                    Text("Cancel", style = typo.bodyMedium.copy(fontSize = 13.sp), color = colors.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun LogMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = modifier.padding(vertical = 4.dp)
    ) {
        Text(text = label, style = typo.bodyMedium.copy(fontSize = 11.5.sp), color = colors.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stylizeScriptText(value, useSerif = true),
            style = typo.editorialSubhead.copy(fontSize = 17.sp).forScript(value, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
