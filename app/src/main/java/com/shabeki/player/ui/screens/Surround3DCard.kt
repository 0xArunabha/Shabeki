package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DLive
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DPreset
import com.shabeki.player.data.model.Surround3DRoomSize
import com.shabeki.player.data.model.Surround3DSpeakerSpan
import com.shabeki.player.ui.components.ShabekiBakeliteSwitch
import com.shabeki.player.ui.components.ShabekiCalibratedSlider
import com.shabeki.player.ui.components.ShabekiHardwareChip
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlin.math.roundToInt

/** One line describing what 3D Surround is doing right now, shared by this card and Now Playing. */
internal fun surround3DStatusLine(
    config: Surround3DConfig,
    resolvedMode: Surround3DOutputMode,
    bitPerfectBypassed: Boolean
): String = when {
    bitPerfectBypassed && config.enabled -> "Off while direct USB is on"
    config.isActive -> {
        val auto = if (config.outputMode == Surround3DOutputMode.AUTO) " (auto)" else ""
        if (resolvedMode == Surround3DOutputMode.SPEAKERS) {
            "${config.preset.label} · speakers$auto · ${config.speakerSpan.label.lowercase()} spacing"
        } else {
            "${config.preset.label} · headphones$auto · 5 virtual speakers"
        }
    }
    else -> "Virtual 5.1 on headphones, wider sound on speakers"
}

/** The card's live line: what the effect is doing with the audio right now. Null when off. */
internal fun surround3DLiveLine(live: Surround3DLive): String? = when (live) {
    Surround3DLive.OFF -> null
    Surround3DLive.WAITING -> "Starts when music plays"
    Surround3DLive.PROCESSING -> "Live: running on the audio"
    Surround3DLive.NO_AUDIO -> "Playing, but no audio is reaching the effect"
    Surround3DLive.MONO_TRACK -> "This track is mono, so there is nothing to widen"
    Surround3DLive.MULTICHANNEL_TRACK -> "Multichannel track: passed through untouched"
    Surround3DLive.ODD_RATE -> "Sample rate not supported: passed through"
}

/**
 * One phone speaker only plays the left-plus-right sum, and 3D surround leaves that sum almost
 * untouched (by design, so it never colours mono playback). Say so instead of looking broken.
 */
internal const val SURROUND_BUILT_IN_SPEAKER_HINT =
    "Playing on the built-in speaker. A single phone speaker has no left and right to widen, " +
        "so you will hear little change. Use headphones for the full effect."

/** Short form for the banner shown when 3D surround is switched on over the built-in speaker. */
internal const val SURROUND_BUILT_IN_SPEAKER_BANNER =
    "3D surround works best on headphones; one phone speaker can't show it"

/**
 * 3D Surround card: a switch, presets, the output choice, and the sliders that make sense for
 * the resolved output. Any slider edit moves the preset to Custom.
 */
@Composable
internal fun Surround3DCard(
    config: Surround3DConfig,
    resolvedMode: Surround3DOutputMode,
    bitPerfectBypassed: Boolean,
    onSetSurround3D: (Surround3DConfig) -> Unit,
    modifier: Modifier = Modifier,
    builtInSpeakerOutput: Boolean = false,
    live: Surround3DLive = Surround3DLive.OFF
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val active = config.isActive && !bitPerfectBypassed
    val speakers = resolvedMode == Surround3DOutputMode.SPEAKERS

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("3D surround", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = surround3DStatusLine(config, resolvedMode, bitPerfectBypassed),
                    style = typo.monoMicro.copy(fontSize = 11.sp),
                    color = if (active) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val liveLine = if (active) surround3DLiveLine(live) else null
                if (liveLine != null) {
                    Text(
                        text = liveLine,
                        style = typo.monoMicro.copy(fontSize = 11.sp),
                        color = if (live == Surround3DLive.PROCESSING) colors.primary else colors.tertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            ShabekiBakeliteSwitch(
                checked = active,
                enabled = !bitPerfectBypassed,
                onCheckedChange = { on -> onSetSurround3D(config.copy(enabled = on)) },
                contentDescription = "Toggle 3D surround"
            )
        }

        if (builtInSpeakerOutput) {
            Text(
                text = SURROUND_BUILT_IN_SPEAKER_HINT,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.tertiary
            )
        }

        AnimatedVisibility(
            visible = active,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 400f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(130))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SurroundChipRow {
                    Surround3DPreset.entries
                        .filter { it != Surround3DPreset.CUSTOM || config.preset == Surround3DPreset.CUSTOM }
                        .forEach { preset ->
                            ShabekiHardwareChip(
                                label = preset.label,
                                active = config.preset == preset,
                                onClick = { onSetSurround3D(config.withPreset(preset)) }
                            )
                        }
                }
                Text(
                    text = if (config.preset == Surround3DPreset.CUSTOM) "Your own mix" else config.preset.blurb,
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                Text("Play on", style = typo.uiMicro, color = colors.onSurfaceVariant)
                SurroundChipRow {
                    Surround3DOutputMode.entries.forEach { mode ->
                        ShabekiHardwareChip(
                            label = mode.label,
                            active = config.outputMode == mode,
                            onClick = { onSetSurround3D(config.copy(outputMode = mode)) }
                        )
                    }
                }

                SurroundSlider(
                    label = "Intensity",
                    value = config.intensity,
                    accent = colors.primary,
                    onChange = { onSetSurround3D(config.copy(intensity = it, preset = Surround3DPreset.CUSTOM)) }
                )
                SurroundSlider(
                    label = if (speakers) "Widening" else "Stage width",
                    value = config.width,
                    accent = colors.primary,
                    onChange = { onSetSurround3D(config.copy(width = it, preset = Surround3DPreset.CUSTOM)) }
                )
                SurroundSlider(
                    label = if (speakers) "Ambience" else "Surround level",
                    value = config.surround,
                    accent = colors.tertiary,
                    onChange = { onSetSurround3D(config.copy(surround = it, preset = Surround3DPreset.CUSTOM)) }
                )
                SurroundSlider(
                    label = if (speakers) "Keep voices centred" else "Vocal focus",
                    value = config.vocalFocus,
                    accent = colors.tertiary,
                    onChange = { onSetSurround3D(config.copy(vocalFocus = it, preset = Surround3DPreset.CUSTOM)) }
                )

                if (speakers) {
                    Text("Speaker spacing", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    SurroundChipRow {
                        Surround3DSpeakerSpan.entries.forEach { span ->
                            ShabekiHardwareChip(
                                label = span.label,
                                active = config.speakerSpan == span,
                                onClick = { onSetSurround3D(config.copy(speakerSpan = span)) }
                            )
                        }
                    }
                } else {
                    SurroundSlider(
                        label = "Room",
                        value = config.room,
                        accent = colors.tertiary,
                        onChange = { onSetSurround3D(config.copy(room = it, preset = Surround3DPreset.CUSTOM)) }
                    )
                    Text("Room size", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    SurroundChipRow {
                        Surround3DRoomSize.entries.forEach { size ->
                            ShabekiHardwareChip(
                                label = size.label,
                                active = config.roomSize == size,
                                onClick = {
                                    onSetSurround3D(config.copy(roomSize = size, preset = Surround3DPreset.CUSTOM))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurroundChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun SurroundSlider(
    label: String,
    value: Float,
    accent: Color,
    onChange: (Float) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = typo.uiMicro, color = colors.onSurfaceVariant)
            Text("${(value * 100f).roundToInt()}%", style = typo.monoMicro, color = accent)
        }
        ShabekiCalibratedSlider(
            fraction = value.coerceIn(0f, 1f),
            enabled = true,
            accentColor = accent,
            onFractionChange = { onChange(it.coerceIn(0f, 1f)) }
        )
    }
}
