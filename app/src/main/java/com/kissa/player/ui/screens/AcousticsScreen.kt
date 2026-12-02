package com.kissa.player.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.ReplayGainMode
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import kotlin.math.roundToInt

@Composable
fun AcousticsScreen(
    acoustics: AcousticsState,
    presets: List<String>,
    onToggleEq: (Boolean) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onApplyPreset: (String) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onSpeedAndPitchChange: (Float, Float) -> Unit,
    onRefreshDevices: () -> Unit,
    modifier: Modifier = Modifier,
    embeddedHeader: (@Composable () -> Unit)? = null,
    bottomPadding: Dp = 160.dp,
    crossfadeSeconds: Int = 0,
    onCrossfadeChange: (Int) -> Unit = {},
    onToggleUsbBitPerfect: (Boolean) -> Unit = {},
    onSelectReplayGainMode: (ReplayGainMode) -> Unit = {},
    onVinylCrackleChange: (Boolean, Float) -> Unit = { _, _ -> }
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (embeddedHeader == null) Modifier.statusBarsPadding() else Modifier)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (embeddedHeader != null) {
            embeddedHeader()
        } else {
            Text(
                text = "SOUND DESK · ACOUSTICS",
                style = typo.uiMicro,
                color = colors.onSurfaceVariant
            )
            Text(
                text = "Acoustics",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
        }

        // Hardware Output Telemetry + Hi-Res Signal Path Card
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    val devIcon = when (acoustics.outputDeviceType) {
                        "USB DAC", "USB AUDIO" -> Icons.Outlined.Usb
                        "BLUETOOTH", "WIRED", "BLE AUDIO" -> Icons.Outlined.Headphones
                        else -> Icons.Outlined.Speaker
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = devIcon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "OUTPUT · ${acoustics.outputDeviceType} · ${acoustics.mixerBehaviorLabel}",
                            style = typo.monoMicro,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = acoustics.outputDeviceName,
                            style = typo.editorialSubhead.copy(fontSize = 17.sp),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "STREAM ${acoustics.sampleRateLabel}",
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "SINK MAX · ${acoustics.sinkCapabilitiesLabel}",
                            style = typo.monoMicro,
                            color = colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .kissaTactilePress(pressedScale = 0.90f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .clickable(onClick = onRefreshDevices),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh output device",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioStampToggle(
                    label = if (!acoustics.eqEnabled) "EQ OFF ✓" else "EQ OFF",
                    active = !acoustics.eqEnabled,
                    onClick = { onToggleEq(!acoustics.eqEnabled) }
                )
                val usbLabel = when {
                    acoustics.usbBitPerfectActive -> "USB BIT-PERFECT ✓"
                    acoustics.usbBitPerfectSupported -> "USB BIT-PERFECT"
                    acoustics.hasUsbDac -> "USB DAC · SYSTEM MIXER"
                    else -> "USB BIT-PERFECT (PLUG DAC)"
                }
                StudioStampToggle(
                    label = usbLabel,
                    active = acoustics.usbBitPerfectActive || acoustics.usbBitPerfectRequested,
                    onClick = { onToggleUsbBitPerfect(!acoustics.usbBitPerfectRequested) }
                )
            }
        }

        // Turntable Speed & Pitch Deck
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
                Text(
                    text = "TURNTABLE MOTOR",
                    style = typo.uiLabel,
                    color = colors.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${"%.2f".format(acoustics.speedMultiplier)}× · ${"%.2f".format(acoustics.pitchMultiplier)}P",
                    style = typo.monoBold,
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioStampToggle(
                    label = "33⅓ RPM (1.00×)",
                    active = kotlin.math.abs(acoustics.speedMultiplier - 1.0f) < 0.02f &&
                        kotlin.math.abs(acoustics.pitchMultiplier - 1.0f) < 0.02f,
                    onClick = { onSpeedAndPitchChange(1.0f, 1.0f) }
                )
                StudioStampToggle(
                    label = "45 RPM (1.35×)",
                    active = kotlin.math.abs(acoustics.speedMultiplier - 1.35f) < 0.03f,
                    onClick = { onSpeedAndPitchChange(1.35f, 1.15f) }
                )
                StudioStampToggle(
                    label = "SLOWED (0.85×)",
                    active = kotlin.math.abs(acoustics.speedMultiplier - 0.85f) < 0.03f,
                    onClick = { onSpeedAndPitchChange(0.85f, 0.90f) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "TEMPO SPEED", style = typo.uiMicro, color = colors.onSurfaceVariant)
                Text(text = "${"%.2f".format(acoustics.speedMultiplier)}×", style = typo.monoMicro, color = colors.primary)
            }
            HorizontalStudioFader(
                fraction = ((acoustics.speedMultiplier - 0.75f) / 0.70f).coerceIn(0f, 1f),
                enabled = true,
                accentColor = colors.primary,
                onFractionChange = { frac ->
                    onSpeedAndPitchChange(0.75f + frac * 0.70f, acoustics.pitchMultiplier)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "TONE PITCH", style = typo.uiMicro, color = colors.onSurfaceVariant)
                Text(text = "${"%.2f".format(acoustics.pitchMultiplier)}P", style = typo.monoMicro, color = colors.tertiary)
            }
            HorizontalStudioFader(
                fraction = ((acoustics.pitchMultiplier - 0.75f) / 0.70f).coerceIn(0f, 1f),
                enabled = true,
                accentColor = colors.tertiary,
                onFractionChange = { frac ->
                    onSpeedAndPitchChange(acoustics.speedMultiplier, 0.75f + frac * 0.70f)
                }
            )

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "TRANSITION / CROSSFADE", style = typo.uiMicro, color = colors.onSurfaceVariant)
                Text(
                    text = if (crossfadeSeconds == 0) "GAPLESS" else "${crossfadeSeconds}s BLEND",
                    style = typo.monoMicro,
                    color = colors.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to "GAPLESS", 2 to "2s", 4 to "4s", 6 to "6s").forEach { (sec, label) ->
                    StudioStampToggle(
                        label = label,
                        active = crossfadeSeconds == sec,
                        onClick = { onCrossfadeChange(sec) }
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "REPLAYGAIN LOUDNESS", style = typo.uiMicro, color = colors.onSurfaceVariant)
                val rgStatusText = when {
                    acoustics.usbBitPerfectActive && acoustics.replayGainMode != ReplayGainMode.OFF ->
                        "BYPASSED · USB BIT-PERFECT"
                    acoustics.replayGainMode == ReplayGainMode.OFF ->
                        "OFF"
                    acoustics.replayGainAppliedDb != null ->
                        String.format(java.util.Locale.US, "%+.1f dB APPLIED", acoustics.replayGainAppliedDb)
                    else ->
                        "${acoustics.replayGainMode.label.uppercase()} · NO TAG"
                }
                Text(
                    text = rgStatusText,
                    style = typo.monoMicro,
                    color = if (acoustics.replayGainAppliedDb != null && !acoustics.usbBitPerfectActive) colors.primary else colors.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReplayGainMode.entries.forEach { mode ->
                    StudioStampToggle(
                        label = mode.label.uppercase(),
                        active = acoustics.replayGainMode == mode,
                        onClick = { onSelectReplayGainMode(mode) }
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "VINYL CRACKLE LAYER", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    val crackleStatus = when {
                        acoustics.usbBitPerfectActive && acoustics.vinylCrackleEnabled -> "BYPASSED · USB BIT-PERFECT"
                        acoustics.vinylCrackleEnabled -> "SOFT SURFACE NOISE · ${(acoustics.vinylCrackleVolume * 100f).roundToInt()}%"
                        else -> "OFF (PURE DIGITAL)"
                    }
                    Text(
                        text = crackleStatus,
                        style = typo.monoMicro,
                        color = if (acoustics.vinylCrackleEnabled && !acoustics.usbBitPerfectActive) colors.primary else colors.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioStampToggle(
                        label = "OFF",
                        active = !acoustics.vinylCrackleEnabled,
                        onClick = { onVinylCrackleChange(false, acoustics.vinylCrackleVolume) }
                    )
                    StudioStampToggle(
                        label = "ON",
                        active = acoustics.vinylCrackleEnabled,
                        onClick = { onVinylCrackleChange(true, acoustics.vinylCrackleVolume.coerceAtLeast(0.15f)) }
                    )
                }
            }
            if (acoustics.vinylCrackleEnabled) {
                HorizontalStudioFader(
                    fraction = acoustics.vinylCrackleVolume.coerceIn(0f, 1f),
                    enabled = !acoustics.usbBitPerfectActive,
                    accentColor = colors.primary,
                    onFractionChange = { frac ->
                        onVinylCrackleChange(true, frac)
                    }
                )
            }
        }

        // Hardware 5-Channel Vertical EQ Rack & Tube Warmth Console
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLow)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "ANALOG EQ CONSOLE", style = typo.uiLabel, color = colors.onSurface)
                    Text(
                        text = if (acoustics.eqAvailable) {
                            "DSP ACTIVE · ${acoustics.presetName.uppercase()}"
                        } else {
                            "PRESET STAGED · PLAY AUDIO TO ENGAGE"
                        },
                        style = typo.uiMicro,
                        color = colors.onSurfaceVariant
                    )
                }
                StudioStampToggle(
                    label = if (acoustics.eqEnabled) "ENGAGED" else "BYPASS",
                    active = acoustics.eqEnabled,
                    onClick = { onToggleEq(!acoustics.eqEnabled) }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    StudioStampToggle(
                        label = preset.uppercase(),
                        active = acoustics.presetName == preset,
                        onClick = { onApplyPreset(preset) }
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            // 5-Channel Live Response Curve + Vertical Studio Mixer Fader Bank
            val minMb = acoustics.minBandLevelMb.toFloat()
            val maxMb = acoustics.maxBandLevelMb.toFloat()
            val spanMb = (maxMb - minMb).coerceAtLeast(1f)
            val normalizedBands = acoustics.bandFrequenciesHz.indices.map { idx ->
                val raw = acoustics.bandLevelsMb.getOrElse(idx) { 0 }
                ((raw - minMb) / spanMb).coerceIn(0f, 1f)
            }

            EqResponseCurveBar(
                normalizedBands = normalizedBands,
                enabled = acoustics.eqEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                acoustics.bandFrequenciesHz.forEachIndexed { idx, freqHz ->
                    val levelMb = acoustics.bandLevelsMb.getOrElse(idx) { 0 }
                    val norm = ((levelMb - minMb) / spanMb).coerceIn(0f, 1f)
                    val dbText = "${if (levelMb >= 0) "+" else ""}${"%.1f".format(levelMb / 100f)}"
                    val freqText = if (freqHz >= 1000) "${freqHz / 1000}K" else "${freqHz}"

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = dbText,
                            style = typo.monoBold,
                            color = if (acoustics.eqEnabled) colors.primary else colors.outline
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VerticalChannelFader(
                            fraction = norm,
                            enabled = acoustics.eqEnabled,
                            onFractionChange = { newFrac ->
                                val targetMb = (minMb + newFrac * spanMb).roundToInt()
                                onBandLevelChange(idx, targetMb)
                            },
                            modifier = Modifier
                                .width(42.dp)
                                .height(152.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = freqText,
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "TUBE WARMTH / BASS", style = typo.uiMicro, color = colors.onSurfaceVariant)
                Text(text = "${acoustics.bassBoostStrength / 10}%", style = typo.monoBold, color = colors.primary)
            }
            HorizontalStudioFader(
                fraction = (acoustics.bassBoostStrength / 1000f).coerceIn(0f, 1f),
                enabled = acoustics.eqEnabled,
                accentColor = colors.primary,
                onFractionChange = { frac ->
                    onBassBoostChange((frac * 1000f).roundToInt())
                }
            )
        }

        Spacer(modifier = Modifier.height(bottomPadding))
    }
}

@Composable
private fun EqResponseCurveBar(
    normalizedBands: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val animatedPoints = normalizedBands.mapIndexed { idx, value ->
        val animated by animateFloatAsState(
            targetValue = value.coerceIn(0f, 1f),
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = 440f
            ),
            label = "eqCurvePt$idx"
        )
        animated
    }
    val strokeColor by animateColorAsState(
        targetValue = if (enabled) colors.primary else colors.outline,
        animationSpec = tween(220),
        label = "eqCurveStroke"
    )

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.6f))
    ) {
        if (animatedPoints.size < 2) return@Canvas
        val padX = 24.dp.toPx()
        val padY = 7.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val midY = padY + usableH * 0.5f

        drawLine(
            color = colors.outlineVariant.copy(alpha = 0.7f),
            start = Offset(padX, midY),
            end = Offset(size.width - padX, midY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )

        val coords = animatedPoints.mapIndexed { i, v ->
            val x = padX + (i / (animatedPoints.size - 1).toFloat()) * usableW
            val y = (padY + usableH) - v * usableH
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.lastIndex) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.20f), Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        coords.forEach { pt ->
            drawCircle(color = colors.surfaceContainerLowest, radius = 3.5.dp.toPx(), center = pt)
            drawCircle(color = strokeColor, radius = 2.2.dp.toPx(), center = pt)
        }
    }
}

/**
 * Tactile vertical studio hardware fader with calibrated tick marks, recessed slot,
 * center 0 dB hairline, and milled ceramic fader cap with terracotta notch.
 */
@Composable
private fun VerticalChannelFader(
    fraction: Float,
    enabled: Boolean,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val haptic = LocalHapticFeedback.current
    var lastDetent by remember { mutableFloatStateOf(fraction) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 460f
        ),
        label = "eqVertFader"
    )
    val displayFraction = if (isDragging) fraction.coerceIn(0f, 1f) else animatedFraction
    val activeColor = if (enabled) colors.primary else colors.outline

    Canvas(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFractionChange(frac)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val frac = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        if (kotlin.math.abs(frac - lastDetent) >= 0.08f) {
                            lastDetent = frac
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onFractionChange(frac)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val padY = 12.dp.toPx()
        val trackTop = padY
        val trackBottom = h - padY
        val trackLen = (trackBottom - trackTop).coerceAtLeast(1f)

        // Engraved millimeter scale ticks beside slot
        val tickSteps = 8
        for (i in 0..tickSteps) {
            val ty = trackTop + (i / tickSteps.toFloat()) * trackLen
            val isCenter = i == tickSteps / 2
            val tickLen = if (isCenter) 7.dp.toPx() else 3.5.dp.toPx()
            val tColor = if (isCenter) activeColor.copy(alpha = 0.7f) else colors.outlineVariant.copy(alpha = 0.65f)
            drawLine(tColor, Offset(cx - 11.dp.toPx(), ty), Offset(cx - 11.dp.toPx() + tickLen, ty), strokeWidth = 1.dp.toPx())
            drawLine(tColor, Offset(cx + 11.dp.toPx() - tickLen, ty), Offset(cx + 11.dp.toPx(), ty), strokeWidth = 1.dp.toPx())
        }

        // Recessed channel slot
        val slotW = 3.dp.toPx()
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(cx - slotW / 2f, trackTop),
            size = Size(slotW, trackLen),
            cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
        )

        // Active fill from center 0 dB mark to knob
        val midY = trackTop + trackLen * 0.5f
        val knobY = trackBottom - (displayFraction * trackLen)
        val fillTop = minOf(midY, knobY)
        val fillH = kotlin.math.abs(knobY - midY)
        if (fillH > 0.5f) {
            drawRoundRect(
                color = activeColor.copy(alpha = 0.85f),
                topLeft = Offset(cx - slotW / 2f, fillTop),
                size = Size(slotW, fillH),
                cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
            )
        }

        // Milled ceramic fader cap
        val capW = 24.dp.toPx()
        val capH = 14.dp.toPx()
        val capTop = knobY - capH / 2f
        val capLeft = cx - capW / 2f

        drawRoundRect(
            color = Color.Black.copy(alpha = 0.16f),
            topLeft = Offset(capLeft, capTop + 1.5.dp.toPx()),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = colors.surfaceContainerLowest,
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = colors.outlineVariant,
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )
        // Precision center hairline notch
        drawLine(
            color = activeColor,
            start = Offset(capLeft + 4.dp.toPx(), knobY),
            end = Offset(capLeft + capW - 4.dp.toPx(), knobY),
            strokeWidth = 1.8.dp.toPx()
        )
    }
}

/**
 * Tactile horizontal hardware slider replacing default Material3 thick bars.
 */
@Composable
private fun HorizontalStudioFader(
    fraction: Float,
    enabled: Boolean,
    accentColor: Color,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val haptic = LocalHapticFeedback.current
    var lastDetent by remember { mutableFloatStateOf(fraction) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 460f
        ),
        label = "eqHorizFader"
    )
    val displayFraction = if (isDragging) fraction.coerceIn(0f, 1f) else animatedFraction
    val activeColor = if (enabled) accentColor else colors.outline

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFractionChange(frac)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        if (kotlin.math.abs(frac - lastDetent) >= 0.08f) {
                            lastDetent = frac
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onFractionChange(frac)
                    }
                )
            }
    ) {
        val w = size.width
        val cy = size.height / 2f
        val padX = 10.dp.toPx()
        val trackW = (w - padX * 2).coerceAtLeast(1f)

        // Subtle ruler ticks along track
        for (i in 0..16) {
            val tx = padX + (i / 16f) * trackW
            val th = if (i % 4 == 0) 6.dp.toPx() else 3.dp.toPx()
            drawLine(
                color = colors.outlineVariant.copy(alpha = 0.5f),
                start = Offset(tx, cy - th - 3.dp.toPx()),
                end = Offset(tx, cy - 3.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Recessed rail
        val railH = 3.dp.toPx()
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(padX, cy - railH / 2f),
            size = Size(trackW, railH),
            cornerRadius = CornerRadius(railH / 2f, railH / 2f)
        )

        val knobX = padX + displayFraction * trackW
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(padX, cy - railH / 2f),
            size = Size((knobX - padX).coerceAtLeast(0f), railH),
            cornerRadius = CornerRadius(railH / 2f, railH / 2f)
        )

        // Milled rectangular slider cap
        val capW = 14.dp.toPx()
        val capH = 20.dp.toPx()
        val capLeft = knobX - capW / 2f
        val capTop = cy - capH / 2f
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(capLeft, capTop + 1.5.dp.toPx()),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = colors.surfaceContainerLowest,
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = colors.outlineVariant,
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )
        drawLine(
            color = activeColor,
            start = Offset(knobX, capTop + 4.dp.toPx()),
            end = Offset(knobX, capTop + capH - 4.dp.toPx()),
            strokeWidth = 1.6.dp.toPx()
        )
    }
}

@Composable
private fun StudioStampToggle(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val bg by animateColorAsState(
        targetValue = if (active) colors.primaryContainer else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "studioStampBg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(180),
        label = "studioStampFg"
    )
    Box(
        modifier = Modifier
            .kissaTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(
                if (active) Modifier.border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = typo.uiMicro,
            color = fg
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 860, name = "Acoustics — Studio Faders")
@Composable
private fun AcousticsFadersPreview() {
    KissaTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalKissaColors.current.surface)) {
            AcousticsScreen(
                acoustics = AcousticsState(eqAvailable = true),
                presets = listOf("Kissa Warm Tube", "Flat Studio", "Late Night", "Vinyl Presence"),
                onToggleEq = {},
                onBandLevelChange = { _, _ -> },
                onApplyPreset = {},
                onBassBoostChange = {},
                onSpeedAndPitchChange = { _, _ -> },
                onRefreshDevices = {}
            )
        }
    }
}
