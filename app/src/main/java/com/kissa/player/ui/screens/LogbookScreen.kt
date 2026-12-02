package com.kissa.player.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogbookScreen(
    logs: List<ListeningLogEntry>,
    onUpdateNote: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
    embeddedHeader: (@Composable () -> Unit)? = null,
    bottomPadding: Dp = 160.dp,
    onOpenMonthlyLedger: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var editingEntry by remember { mutableStateOf<ListeningLogEntry?>(null) }

    val totalPlayedMs = remember(logs) { logs.sumOf { it.durationPlayedMs }.coerceAtLeast(0L) }
    val totalTimeLabel = if (totalPlayedMs < 60_000L) {
        "${totalPlayedMs / 1000L}S"
    } else {
        "${totalPlayedMs / 60_000L}M"
    }
    val topAlbum = remember(logs) {
        logs.groupingBy { it.album }.eachCount().maxByOrNull { it.value }?.key ?: "—"
    }
    val dateFmt = remember { SimpleDateFormat("MMM dd · HH:mm", Locale.getDefault()) }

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
                    text = "LISTENING LOG · LOGBOOK",
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Logbook",
                    style = typo.crateDisplay,
                    color = colors.onSurface
                )
            }
        }

        // Studio Session Telemetry Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LogMetricCard(label = "SESSIONS", value = logs.size.toString(), modifier = Modifier.weight(1f))
                    LogMetricCard(label = "LISTENED", value = totalTimeLabel, modifier = Modifier.weight(1f))
                    LogMetricCard(label = "TOP PRESSING", value = topAlbum, modifier = Modifier.weight(1.4f))
                }
                if (onOpenMonthlyLedger != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primaryContainer.copy(alpha = 0.7f))
                            .border(1.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable { onOpenMonthlyLedger() }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Insights, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Text("Open Monthly Ledger & Share Card", style = typo.bodyMedium, color = colors.onPrimaryContainer)
                        }
                        Text("VIEW", style = typo.uiMicro, color = colors.primary)
                    }
                }
                KissaLedgerDivider()
            }
        }

        if (logs.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoStories,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No Cuts Logged Yet",
                        style = typo.editorialSubhead,
                        color = colors.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Drop the tonearm on any track from The Crate to start your archival listening journal.",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            items(logs, key = { it.id }) { entry ->
                Column(
                    modifier = Modifier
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
                            text = "${entry.catalogNumber} · ${entry.sourceType.badge}",
                            style = typo.monoMicro,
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
                    val metaArtist = "${entry.artist} — ${entry.album} · ${formatTimecode(entry.durationPlayedMs)}"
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
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = "Edit note",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        val noteDisplay = entry.note.ifBlank { "Tap to jot a listening note..." }
                        Text(
                            text = stylizeScriptText(noteDisplay),
                            style = typo.body.copy(fontSize = 12.sp).forScript(noteDisplay),
                            color = if (entry.note.isBlank()) colors.outline else colors.onSurface,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    KissaLedgerDivider()
                }
            }
        }

        item { Spacer(modifier = Modifier.height(bottomPadding)) }
    }

    editingEntry?.let { entry ->
        var draft by remember(entry.id) { mutableStateOf(entry.note) }
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = colors.surfaceContainerLow,
            title = {
                Text(
                    text = stylizeScriptText(entry.title, useSerif = true),
                    style = typo.editorialSubhead.forScript(entry.title, useSerif = true),
                    color = colors.onSurface
                )
            },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Listening note", style = typo.uiMicro) },
                    singleLine = false,
                    maxLines = 4
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateNote(entry.id, draft.trim())
                        editingEntry = null
                    }
                ) {
                    Text("SAVE", style = typo.uiMicro, color = colors.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) {
                    Text("CANCEL", style = typo.uiLabel, color = colors.onSurfaceVariant)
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = modifier.padding(vertical = 4.dp)
    ) {
        Text(text = label, style = typo.uiMicro, color = colors.onSurfaceVariant)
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
