package com.shabeki.player.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.ui.components.ShabekiHardwarePalette
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import java.util.Locale
import kotlin.math.abs

// ---- Model -----------------------------------------------------------------------------------

/** The four tabs of the Advanced area. */
internal enum class SoundGroup(val label: String) {
    OUTPUT("Output"),
    TONE("Tone"),
    SPACE("Space"),
    EXTRAS("Extras")
}

/** Where a signal-path chip leads. Surround sits above the Advanced area, so it has no tab. */
internal enum class SoundTarget(val group: SoundGroup?) {
    OUTPUT(SoundGroup.OUTPUT),
    TONE(SoundGroup.TONE),
    SPACE(SoundGroup.SPACE),
    EXTRAS(SoundGroup.EXTRAS),
    SURROUND(null)
}

internal data class SoundChainStage(val label: String, val target: SoundTarget)

/** Screen-space anchors that chips use to scroll to a card. Plain fields: writes never recompose. */
internal class SoundScrollAnchors {
    var viewportTop: Float = 0f
    var advancedTop: Float = 0f
    var surroundTop: Float = 0f
}

private const val LIMITER_SHOWS_AT_DB = 0.1f
private const val LOUDNESS_BOOST_SHOWS_AT_DB = 0.05f
private const val SPEED_PITCH_EPSILON = 0.02f

/**
 * The stages that are shaping the sound right now, in processing order. Direct USB bypasses every
 * effect, so it replaces the whole chain.
 */
internal fun soundChainStages(a: AcousticsState): List<SoundChainStage> {
    if (a.usbBitPerfectActive) return listOf(SoundChainStage("Direct USB", SoundTarget.OUTPUT))
    return buildList {
        if (abs(a.speedMultiplier - 1f) > SPEED_PITCH_EPSILON) add(SoundChainStage("Speed", SoundTarget.EXTRAS))
        if (abs(a.pitchMultiplier - 1f) > SPEED_PITCH_EPSILON) add(SoundChainStage("Pitch", SoundTarget.EXTRAS))
        if (a.voiceClarity.enabled) add(SoundChainStage("Voice", SoundTarget.TONE))
        if (a.eqEnabled) add(SoundChainStage("EQ", SoundTarget.TONE))
        if (a.tapeWarmth.enabled) add(SoundChainStage("Warmth", SoundTarget.EXTRAS))
        if (a.monoBass.enabled) add(SoundChainStage("Mono bass", SoundTarget.EXTRAS))
        if (a.crossfeed.enabled) add(SoundChainStage("Crossfeed", SoundTarget.TONE))
        if (a.stage3D.isActive) add(SoundChainStage("Stage", SoundTarget.SPACE))
        if (a.surround3D.isActive) add(SoundChainStage("Surround", SoundTarget.SURROUND))
        if (a.eightD.enabled) add(SoundChainStage("8D", SoundTarget.EXTRAS))
        if (a.vinylCrackleEnabled) add(SoundChainStage("Crackle", SoundTarget.EXTRAS))
        if (a.loudnessBoostDb > LOUDNESS_BOOST_SHOWS_AT_DB) add(SoundChainStage("Boost", SoundTarget.EXTRAS))
        if (a.limiterGrDb >= LIMITER_SHOWS_AT_DB) add(SoundChainStage("Limiter", SoundTarget.OUTPUT))
    }
}

/** Number of effects the listener switched on. The limiter and Direct USB are not counted. */
internal fun soundEffectCount(stages: List<SoundChainStage>): Int =
    stages.count { it.label != "Limiter" && it.label != "Direct USB" }

/** True when a tab holds something the listener switched on, so its tab shows a dot. */
internal fun soundGroupIsActive(group: SoundGroup, a: AcousticsState, crossfadeSeconds: Int): Boolean = when (group) {
    SoundGroup.OUTPUT -> a.usbBitPerfectActive || a.usbBitPerfectRequested
    SoundGroup.TONE -> a.eqEnabled || a.crossfeed.enabled || a.voiceClarity.enabled
    SoundGroup.SPACE -> a.stage3D.isActive
    SoundGroup.EXTRAS ->
        a.tapeWarmth.enabled ||
            a.monoBass.enabled ||
            a.eightD.enabled ||
            a.vinylCrackleEnabled ||
            a.loudnessBoostDb > LOUDNESS_BOOST_SHOWS_AT_DB ||
            abs(a.speedMultiplier - 1f) > SPEED_PITCH_EPSILON ||
            abs(a.pitchMultiplier - 1f) > SPEED_PITCH_EPSILON ||
            crossfadeSeconds > 0
}

internal fun isHiResStreamLabel(label: String): Boolean {
    val upper = label.uppercase(Locale.US)
    return upper.contains("24-BIT") ||
        upper.contains("32-BIT") ||
        upper.contains("88.2") ||
        upper.contains("96 KHZ") ||
        upper.contains("176.4") ||
        upper.contains("192 KHZ") ||
        upper.contains("352.8") ||
        upper.contains("384 KHZ")
}

internal fun soundOutputTypeLabel(type: String): String = when (type) {
    "USB DAC" -> "USB DAC"
    "USB AUDIO" -> "USB audio"
    "BLUETOOTH" -> "Bluetooth"
    "BLE AUDIO" -> "Bluetooth LE"
    "WIRED" -> "Wired"
    "INTERNAL" -> "Speaker"
    else -> type
}

// ---- Overview card ---------------------------------------------------------------------------

/**
 * Top of the Sound page: where the sound is going, and the path it takes to get there. Only the
 * stages that are on appear, and each one opens its controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SoundOverviewCard(
    deviceName: String,
    deviceType: String,
    streamLabel: String,
    directUsb: Boolean,
    stages: List<SoundChainStage>,
    onJump: (SoundTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val cardShape = RoundedCornerShape(12.dp)
    val hiRes = remember(streamLabel) { isHiResStreamLabel(streamLabel) }
    val effectCount = remember(stages) { soundEffectCount(stages) }
    val icon = when (deviceType) {
        "USB DAC", "USB AUDIO" -> Icons.Rounded.Usb
        "BLUETOOTH", "WIRED", "BLE AUDIO" -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }
    val streamColor = when {
        hiRes && colors.isDark -> ShabekiHardwarePalette.BrassHighlight
        hiRes -> ShabekiHardwarePalette.BrassShadow
        else -> colors.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = deviceName,
                    style = typo.uiLabel.copy(fontSize = 15.sp),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${soundOutputTypeLabel(deviceType)} · $streamLabel",
                    style = typo.monoMicro,
                    color = streamColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            EffectCountBadge(count = effectCount, directUsb = directUsb)
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        Text(
            text = "SIGNAL PATH",
            style = typo.uiMicro.copy(fontSize = 10.5.sp, letterSpacing = 1.2.sp),
            color = colors.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChainEndcap("Source")
            stages.forEach { stage ->
                ChainLink { ChainChip(label = stage.label, onClick = { onJump(stage.target) }) }
            }
            ChainLink { ChainEndcap(if (directUsb) "DAC" else "Output") }
        }
        if (stages.isEmpty()) {
            Text(
                text = "No effects are on. You hear the track as recorded.",
                style = typo.body.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.onSurfaceVariant
            )
        } else if (directUsb) {
            Text(
                text = "Direct USB sends audio untouched, so all effects are off.",
                style = typo.body.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EffectCountBadge(count: Int, directUsb: Boolean) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val active = directUsb || count > 0
    val text = when {
        directUsb -> "Direct"
        count == 0 -> "Flat"
        else -> "$count on"
    }
    val bg by animateColorAsState(
        targetValue = if (active) colors.primaryContainer else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "soundCountBg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "soundCountFg"
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                1.dp,
                if (active) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = typo.monoBold.copy(fontSize = 11.sp),
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ChainEndcap(text: String) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Box(modifier = Modifier.height(CHAIN_ITEM_HEIGHT), contentAlignment = Alignment.CenterStart) {
        Text(
            text = text,
            style = typo.monoMicro,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** An arrow and the item it points to, kept together so a wrapped line starts with the arrow, never ends with one. */
@Composable
private fun ChainLink(content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ChainSeparator()
        content()
    }
}

@Composable
private fun ChainSeparator() {
    val colors = LocalShabekiColors.current
    Box(modifier = Modifier.height(CHAIN_ITEM_HEIGHT), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.outline,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ChainChip(label: String, onClick: () -> Unit) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .height(CHAIN_ITEM_HEIGHT)
            .shabekiTactilePress(pressedScale = 0.94f)
            .clip(shape)
            .background(colors.primaryContainer)
            .border(1.dp, colors.primary.copy(alpha = 0.45f), shape)
            .clickable(role = Role.Button, onClickLabel = "Open $label settings", onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.uiMicro,
            color = colors.primary,
            maxLines = 1,
            softWrap = false
        )
    }
}

private val CHAIN_ITEM_HEIGHT = 32.dp

// ---- Tabs ------------------------------------------------------------------------------------

/** Output, Tone, Space and Extras. A dot marks a tab with something switched on. */
@Composable
internal fun SoundGroupTabs(
    selected: SoundGroup,
    activeGroups: Set<SoundGroup>,
    onSelect: (SoundGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SoundGroup.entries.forEach { group ->
            SoundGroupTab(
                label = group.label,
                selected = group == selected,
                hasActive = group in activeGroups,
                onClick = { onSelect(group) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SoundGroupTab(
    label: String,
    selected: Boolean,
    hasActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
        animationSpec = tween(180),
        label = "soundTabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "soundTabFg"
    )
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .selectable(selected = selected, role = Role.Tab) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasActive) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = typo.uiLabel,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}
