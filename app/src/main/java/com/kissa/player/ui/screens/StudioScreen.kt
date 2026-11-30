package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.CacheSummary
import com.kissa.player.data.model.CachedTrackInfo
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.StudioSection
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
fun StudioScreen(
    studioSection: StudioSection,
    acoustics: AcousticsState,
    presets: List<String>,
    logs: List<ListeningLogEntry>,
    surfaceMode: SurfaceMode,
    totalLibraryCount: Int,
    localCount: Int,
    ytmCount: Int,
    hiResCount: Int = 0,
    isDarkSurface: Boolean,
    onSelectSection: (StudioSection) -> Unit,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onToggleSurface: () -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onToggleUsbBitPerfect: (Boolean) -> Unit = {},
    onBandLevelChange: (Int, Int) -> Unit,
    onApplyPreset: (String) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onSpeedAndPitchChange: (Float, Float) -> Unit,
    onRefreshDevices: () -> Unit,
    onUpdateLogNote: (Long, String) -> Unit,
    onRescanLocal: () -> Unit,
    cacheSummary: CacheSummary = CacheSummary(),
    cachedTracks: List<CachedTrackInfo> = emptyList(),
    playlistCount: Int = 0,
    favoriteCount: Int = 0,
    crossfadeSeconds: Int = 0,
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepRemainingSec: Int? = null,
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onCrossfadeChange: (Int) -> Unit = {},
    onRemoveCachedTrack: (String) -> Unit = {},
    onClearYtmCache: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val headerBlock: @Composable () -> Unit = {
        StudioTopBar(
            studioSection = studioSection,
            localCount = localCount,
            hiResCount = hiResCount,
            ytmCount = ytmCount,
            onSelectSection = onSelectSection
        )
    }

    when (studioSection) {
        StudioSection.ACOUSTICS -> AcousticsScreen(
            acoustics = acoustics,
            presets = presets,
            onToggleEq = onToggleEq,
            onBandLevelChange = onBandLevelChange,
            onApplyPreset = onApplyPreset,
            onBassBoostChange = onBassBoostChange,
            onSpeedAndPitchChange = onSpeedAndPitchChange,
            onRefreshDevices = onRefreshDevices,
            embeddedHeader = headerBlock,
            bottomPadding = 24.dp,
            crossfadeSeconds = crossfadeSeconds,
            onCrossfadeChange = onCrossfadeChange,
            onToggleUsbBitPerfect = onToggleUsbBitPerfect,
            modifier = modifier
        )

        StudioSection.LOGBOOK -> LogbookScreen(
            logs = logs,
            onUpdateNote = onUpdateLogNote,
            embeddedHeader = headerBlock,
            bottomPadding = 24.dp,
            modifier = modifier
        )

        StudioSection.SYSTEM -> StudioSystemTab(
            logs = logs,
            surfaceMode = surfaceMode,
            cacheSummary = cacheSummary,
            cachedTracks = cachedTracks,
            playlistCount = playlistCount,
            favoriteCount = favoriteCount,
            sleepTimerOption = sleepTimerOption,
            sleepRemainingSec = sleepRemainingSec,
            onSelectSurfaceMode = onSelectSurfaceMode,
            onSetSleepTimer = onSetSleepTimer,
            onRemoveCachedTrack = onRemoveCachedTrack,
            onClearYtmCache = onClearYtmCache,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            headerBlock = headerBlock,
            modifier = modifier
        )
    }
}

@Composable
private fun StudioTopBar(
    studioSection: StudioSection,
    localCount: Int,
    hiResCount: Int,
    ytmCount: Int,
    onSelectSection: (StudioSection) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Studio",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$localCount LOCAL · $hiResCount HI-RES · $ytmCount YT MUSIC",
                style = typo.monoMicro,
                color = colors.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainerHigh)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioSection.entries.forEach { section ->
                val selected = section == studioSection
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.surfaceContainerLowest else Color.Transparent)
                        .clickable { onSelectSection(section) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = section.label.uppercase(),
                        style = typo.monoMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            letterSpacing = 0.5.sp
                        ),
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSystemTab(
    logs: List<ListeningLogEntry>,
    surfaceMode: SurfaceMode,
    cacheSummary: CacheSummary,
    cachedTracks: List<CachedTrackInfo>,
    playlistCount: Int,
    favoriteCount: Int,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onRemoveCachedTrack: (String) -> Unit,
    onClearYtmCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    headerBlock: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var cacheExpanded by remember { mutableStateOf(false) }

    val totalMs = remember(logs) { logs.sumOf { it.durationPlayedMs }.coerceAtLeast(0L) }
    val totalMinutes = totalMs / 60_000L
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    val topArtist = remember(logs) {
        logs.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key
    }

    val usedMb = cacheSummary.usedBytes / (1024f * 1024f)
    val limitMb = (cacheSummary.limitBytes / (1024f * 1024f)).coerceAtLeast(1f)
    val usageFraction = (usedMb / limitMb).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "sys_hdr") {
            headerBlock()
        }

        // Listener Summary Strip (hairline, zero decorative ticket stripes)
        item(key = "sys_summary") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "LISTENING TOTAL",
                            style = typo.monoMicro,
                            color = colors.outline
                        )
                        Text(
                            text = "${hours}h ${mins}m",
                            style = typo.crateDisplay.copy(fontSize = 26.sp, lineHeight = 30.sp),
                            color = colors.onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${logs.size} SPINS LOGGED",
                            style = typo.monoBold,
                            color = colors.primary
                        )
                        if (topArtist != null) {
                            Text(
                                text = topArtist,
                                style = typo.body,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                KissaLedgerDivider()
            }
        }

        // Surface Tone Selector (AUTO | STONE | KILN)
        item(key = "sys_surface") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SURFACE FINISH",
                    style = typo.monoBold,
                    color = colors.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SurfaceMode.entries.forEach { mode ->
                        val active = mode == surfaceMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) colors.surfaceContainerLowest else Color.Transparent)
                                .clickable { onSelectSurfaceMode(mode) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                style = typo.monoMicro.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (active) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Sleep Timer Section
        item(key = "sys_sleep") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = if (sleepTimerOption == SleepTimerOption.OFF) colors.onSurfaceVariant else colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("SLEEP TIMER", style = typo.monoBold, color = colors.onSurface)
                    }
                    val countdownLabel = when {
                        sleepTimerOption == SleepTimerOption.OFF -> "OFF"
                        sleepTimerOption == SleepTimerOption.END_OF_TRACK -> "ENDS AFTER TRACK"
                        sleepRemainingSec != null -> {
                            val m = sleepRemainingSec / 60
                            val s = sleepRemainingSec % 60
                            "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')} LEFT"
                        }
                        else -> sleepTimerOption.label.uppercase()
                    }
                    Text(
                        text = countdownLabel,
                        style = typo.monoBold,
                        color = if (sleepTimerOption == SleepTimerOption.OFF) colors.outline else colors.primary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = option == sleepTimerOption
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable { onSetSleepTimer(option) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label.uppercase(),
                                style = typo.monoMicro.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Offline YT Music Cache Manager
        item(key = "sys_cache") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = cachedTracks.isNotEmpty()) {
                                cacheExpanded = !cacheExpanded
                            }
                    ) {
                        Text("YT MUSIC OFFLINE CACHE", style = typo.monoBold, color = colors.onSurface)
                        Text(
                            text = "${cacheSummary.cachedCount} CACHED · ${"%.1f".format(usedMb)} MB / ${limitMb.toInt()} MB LRU",
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (cachedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable { cacheExpanded = !cacheExpanded }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (cacheExpanded) "HIDE" else "BROWSE",
                                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (cacheExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (cacheExpanded) "Collapse cached tracks" else "Browse cached tracks",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (cacheSummary.cachedCount > 0) colors.primaryContainer else colors.surfaceContainer
                                )
                                .clickable(enabled = cacheSummary.cachedCount > 0 || cacheSummary.usedBytes > 0L) {
                                    onClearYtmCache()
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear cache",
                                tint = if (cacheSummary.cachedCount > 0) colors.primary else colors.outline,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "CLEAR",
                                style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                color = if (cacheSummary.cachedCount > 0) colors.primary else colors.outline
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerHigh)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(usageFraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.primary)
                    )
                }

                AnimatedVisibility(visible = cacheExpanded && cachedTracks.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        cachedTracks.forEach { item ->
                            val sizeMb = item.fileSizeBytes / (1024f * 1024f)
                            KissaLedgerDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = typo.ledgerTitle,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.artist} · ${item.codecLabel} · ${"%.2f".format(sizeMb)} MB",
                                        style = typo.monoMicro,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onRemoveCachedTrack(item.videoId) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Evict ${item.title}",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // JSON Backup & Restore
        item(key = "sys_backup") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("CRATE & LOGBOOK BACKUP", style = typo.monoBold, color = colors.onSurface)
                    Text(
                        text = "$playlistCount PLAYLISTS · $favoriteCount FAVORITES · ${logs.size} LOGS",
                        style = typo.monoMicro,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryContainer)
                            .border(1.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onExportBackup)
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileUpload,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "EXPORT JSON",
                            style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(onClick = onImportBackup)
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = null,
                            tint = colors.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "IMPORT JSON",
                            style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface
                        )
                    }
                }
            }
        }
    }
}
