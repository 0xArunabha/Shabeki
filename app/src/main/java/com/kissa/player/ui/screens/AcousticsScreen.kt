package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.AudioGearProfile
import com.kissa.player.data.model.CrossfeedConfig
import com.kissa.player.data.model.EightDRotationConfig
import com.kissa.player.data.model.MonoBassConfig
import com.kissa.player.data.model.ReplayGainMode
import com.kissa.player.data.model.Stage3DPreset
import com.kissa.player.data.model.Stage3DWallMaterial
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.TapeWarmthConfig
import com.kissa.player.data.model.VoiceClarityConfig
import com.kissa.player.data.model.WarmthMode
import com.kissa.player.ui.components.KissaBakeliteSwitch
import com.kissa.player.ui.components.KissaCalibratedSlider
import com.kissa.player.ui.components.KissaHardwareChip
import com.kissa.player.ui.components.KissaHardwarePalette
import com.kissa.player.ui.components.Stage3DRadarPanel
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.components.paperGrainBackground
import com.kissa.player.ui.components.rememberReduceMotion
import com.kissa.player.ui.theme.KissaTheme
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val EQ_CURVE_FREQS_HZ = FloatArray(29) { i ->
    val t = i / 28.0
    (20.0 * 1000.0.pow(t)).toFloat()
}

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
    onVinylCrackleChange: (Boolean, Float) -> Unit = { _, _ -> },
    isAudioPlaying: Boolean = false,
    isVoiceClarityAutoActive: Boolean = false,
    gearProfiles: List<AudioGearProfile> = emptyList(),
    onSaveGearProfile: (name: String, outputDeviceType: String?, autoApply: Boolean, existingId: String?) -> Unit = { _, _, _, _ -> },
    onApplyGearProfile: (AudioGearProfile) -> Unit = {},
    onToggleGearAutoApply: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteGearProfile: (String) -> Unit = {},
    onLaunchAutoEqPicker: () -> Unit = {},
    onClearAutoEq: () -> Unit = {},
    sampleEqResponseDb: ((FloatArray) -> FloatArray)? = null,
    onSetCrossfeed: (CrossfeedConfig) -> Unit = {},
    onSetVoiceClarity: (VoiceClarityConfig) -> Unit = {},
    onSetStage3DEnabled: (Boolean) -> Unit = {},
    onSelectStage3DPreset: (Stage3DPreset) -> Unit = {},
    onSelectStage3DWallMaterial: (Stage3DWallMaterial) -> Unit = {},
    onUpdateStage3DParams: (
        azimuthDeg: Float?,
        elevationDeg: Float?,
        width: Float?,
        depth: Float?,
        roomSize: Float?,
        roomAmount: Float?,
        wallMaterial: Stage3DWallMaterial?,
        speakerSafe: Boolean?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetMonoBass: (MonoBassConfig) -> Unit = {},
    onSetTapeWarmth: (TapeWarmthConfig) -> Unit = {},
    onSetEightD: (EightDRotationConfig) -> Unit = {},
    onSetLoudnessBoostDb: (Float) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val bitPerfectBypass = acoustics.usbBitPerfectActive

    var showSaveGearDialog by remember { mutableStateOf(false) }
    var managingGearProfile by remember { mutableStateOf<AudioGearProfile?>(null) }
    var deskExtrasExpanded by remember { mutableStateOf(false) }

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

        // 1. Hardware Output Telemetry + Hi-Res Signal Badge + Bakelite USB Bit-Perfect + Gear Profiles
        HardwareOutputAndGearCard(
            acoustics = acoustics,
            gearProfiles = gearProfiles,
            onRefreshDevices = onRefreshDevices,
            onToggleUsbBitPerfect = onToggleUsbBitPerfect,
            onApplyGearProfile = onApplyGearProfile,
            onManageGearProfile = { managingGearProfile = it },
            onOpenSaveGear = { showSaveGearDialog = true }
        )

        // 2. Twin Analog VU Limiter Meters (-0.5 dBTP True-Peak Ceiling)
        TwinAnalogVuLimiterCard(
            limiterGrDb = acoustics.limiterGrDb,
            bitPerfectBypassed = bitPerfectBypass
        )

        // 3. Parametric EQ Console + AutoEQ (.txt) Import + Composite Curve
        ParametricEqConsoleCard(
            acoustics = acoustics,
            presets = presets,
            bitPerfectBypassed = bitPerfectBypass,
            sampleEqResponseDb = sampleEqResponseDb,
            onToggleEq = onToggleEq,
            onApplyPreset = onApplyPreset,
            onBandLevelChange = onBandLevelChange,
            onLaunchAutoEqPicker = onLaunchAutoEqPicker,
            onClearAutoEq = onClearAutoEq
        )

        // 4. Headphone Crossfeed & Audiobook Voice Clarity Console
        HeadphoneAndVoiceConsoleCard(
            crossfeed = acoustics.crossfeed,
            voiceClarity = acoustics.voiceClarity,
            isVoiceClarityAutoActive = isVoiceClarityAutoActive,
            bitPerfectBypassed = bitPerfectBypass,
            onSetCrossfeed = onSetCrossfeed,
            onSetVoiceClarity = onSetVoiceClarity
        )

        // 5. Interactive 3D Binaural Soundstage Polar Radar
        Stage3DRadarPanel(
            stage3D = acoustics.stage3D,
            telemetryBands = acoustics.stage3DTelemetryBands,
            isAudioPlaying = isAudioPlaying,
            bitPerfectBypassed = bitPerfectBypass,
            onToggleEnabled = onSetStage3DEnabled,
            onSelectPreset = onSelectStage3DPreset,
            onSelectWallMaterial = onSelectStage3DWallMaterial,
            onUpdateParams = onUpdateStage3DParams
        )

        // 6. Clean Collapsible "DESK EXTRAS" Hardware Drawer
        DeskExtrasDrawerCard(
            expanded = deskExtrasExpanded,
            onToggleExpanded = { deskExtrasExpanded = !deskExtrasExpanded },
            acoustics = acoustics,
            crossfadeSeconds = crossfadeSeconds,
            bitPerfectBypassed = bitPerfectBypass,
            onSetMonoBass = onSetMonoBass,
            onSetTapeWarmth = onSetTapeWarmth,
            onBassBoostChange = onBassBoostChange,
            onSetEightD = onSetEightD,
            onVinylCrackleChange = onVinylCrackleChange,
            onSpeedAndPitchChange = onSpeedAndPitchChange,
            onCrossfadeChange = onCrossfadeChange,
            onSelectReplayGainMode = onSelectReplayGainMode,
            onSetLoudnessBoostDb = onSetLoudnessBoostDb
        )

        Spacer(modifier = Modifier.height(bottomPadding))
    }

    if (showSaveGearDialog) {
        SaveAudioGearDialog(
            defaultName = acoustics.outputDeviceName,
            outputDeviceType = acoustics.outputDeviceType,
            onDismiss = { showSaveGearDialog = false },
            onConfirm = { name, autoApply ->
                onSaveGearProfile(name, acoustics.outputDeviceType, autoApply, null)
                showSaveGearDialog = false
            }
        )
    }

    managingGearProfile?.let { target ->
        ManageGearProfileDialog(
            profile = target,
            onDismiss = { managingGearProfile = null },
            onApply = {
                onApplyGearProfile(target)
                managingGearProfile = null
            },
            onToggleAutoApply = { enabled ->
                onToggleGearAutoApply(target.id, enabled)
                managingGearProfile = target.copy(autoApplyOnConnect = enabled)
            },
            onDelete = {
                onDeleteGearProfile(target.id)
                managingGearProfile = null
            }
        )
    }
}

@Composable
private fun HardwareOutputAndGearCard(
    acoustics: AcousticsState,
    gearProfiles: List<AudioGearProfile>,
    onRefreshDevices: () -> Unit,
    onToggleUsbBitPerfect: (Boolean) -> Unit,
    onApplyGearProfile: (AudioGearProfile) -> Unit,
    onManageGearProfile: (AudioGearProfile) -> Unit,
    onOpenSaveGear: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val isHiResStream = remember(acoustics.sampleRateLabel) {
        val upper = acoustics.sampleRateLabel.uppercase(Locale.US)
        upper.contains("24-BIT") ||
            upper.contains("32-BIT") ||
            upper.contains("88.2") ||
            upper.contains("96 KHZ") ||
            upper.contains("176.4") ||
            upper.contains("192 KHZ") ||
            upper.contains("352.8") ||
            upper.contains("384 KHZ")
    }
    val isLosslessStream = isHiResStream || acoustics.sampleRateLabel.contains("FLAC", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                    .clickable(role = Role.Button, onClickLabel = "Refresh output device", onClick = onRefreshDevices),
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

        // Brass-framed Hi-Res Signal Path Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (isHiResStream) KissaHardwarePalette.BrassFoil.copy(alpha = if (colors.isDark) 0.14f else 0.18f)
                    else colors.surfaceContainer
                )
                .border(
                    1.dp,
                    if (isHiResStream) KissaHardwarePalette.BrassFoil.copy(alpha = 0.7f)
                    else colors.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    isHiResStream -> "HI-RES STREAM"
                    isLosslessStream -> "LOSSLESS STREAM"
                    else -> "SIGNAL PATH"
                },
                style = typo.monoBold.copy(fontSize = 11.sp),
                color = if (isHiResStream) {
                    if (colors.isDark) KissaHardwarePalette.BrassHighlight else KissaHardwarePalette.BrassShadow
                } else if (isLosslessStream) {
                    colors.primary
                } else {
                    colors.onSurfaceVariant
                }
            )
            Text(
                text = acoustics.sampleRateLabel,
                style = typo.monoBold.copy(fontSize = 11.sp),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        // Tactile Bakelite USB Bit-Perfect Switch Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("USB BIT-PERFECT DIRECT", style = typo.uiMicro, color = colors.onSurface)
                val usbSubtitle = when {
                    acoustics.usbBitPerfectActive -> "ACTIVE · ALL SOFTWARE DSP BYPASSED"
                    acoustics.usbBitPerfectRequested && acoustics.hasUsbDac -> "REQUESTED · WAITING FOR DAC MODE"
                    acoustics.usbBitPerfectSupported -> "DAC READY · TAP TO BYPASS MIXER"
                    acoustics.hasUsbDac -> "USB DAC DETECTED · SYSTEM MIXER"
                    else -> "PLUG USB DAC TO ENABLE BIT-PERFECT"
                }
                Text(
                    text = usbSubtitle,
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = if (acoustics.usbBitPerfectActive) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            KissaBakeliteSwitch(
                checked = acoustics.usbBitPerfectActive || acoustics.usbBitPerfectRequested,
                onCheckedChange = onToggleUsbBitPerfect,
                contentDescription = "Toggle USB Bit-Perfect Direct"
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        // Saved AudioGearProfile Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("GEAR PROFILES", style = typo.uiMicro, color = colors.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .kissaTactilePress(pressedScale = 0.94f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(KissaHardwarePalette.BrassFoil.copy(alpha = if (colors.isDark) 0.16f else 0.20f))
                    .border(1.dp, KissaHardwarePalette.BrassFoil.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Save current audio setup as gear profile", onClick = onOpenSaveGear)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = if (colors.isDark) KissaHardwarePalette.BrassHighlight else KissaHardwarePalette.ArchivalCreamInk,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "SAVE GEAR",
                    style = typo.monoBold.copy(fontSize = 10.5.sp),
                    color = if (colors.isDark) KissaHardwarePalette.BrassHighlight else KissaHardwarePalette.ArchivalCreamInk
                )
            }
        }

        if (gearProfiles.isEmpty()) {
            Text(
                text = "Save your headphone or DAC chain to auto-switch when plugged in.",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gearProfiles.forEach { profile ->
                    val isActive = profile.id == acoustics.activeGearProfileId
                    val autoBadge = if (profile.autoApplyOnConnect && !profile.outputDeviceType.isNullOrBlank()) {
                        " · AUTO"
                    } else ""
                    Row(
                        modifier = Modifier
                            .kissaTactilePress(pressedScale = 0.95f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) colors.primary else colors.surfaceContainer)
                            .border(
                                1.dp,
                                if (isActive) KissaHardwarePalette.BrassFoil else colors.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(role = Role.Button, onClickLabel = "Apply ${profile.name}") {
                                onApplyGearProfile(profile)
                            }
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${profile.name.uppercase()}$autoBadge",
                            style = typo.uiMicro,
                            color = if (isActive) colors.onPrimary else colors.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) colors.onPrimary.copy(alpha = 0.16f)
                                    else colors.surfaceContainerHigh
                                )
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Manage ${profile.name}"
                                ) { onManageGearProfile(profile) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "•••",
                                style = typo.monoMicro.copy(fontSize = 9.sp),
                                color = if (isActive) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Twin LA-2A style moving-coil analog VU Gain-Reduction meters anchored to the -0.5 dBTP limiter ceiling.
 */
@Composable
private fun TwinAnalogVuLimiterCard(
    limiterGrDb: Float,
    bitPerfectBypassed: Boolean
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val activeGr = if (bitPerfectBypassed) 0f else limiterGrDb.coerceIn(0f, 12f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("TRUE-PEAK LIMITER · -0.5 dBTP", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = "ANALOG MOVING-COIL GAIN REDUCTION",
                    style = typo.uiMicro,
                    color = colors.onSurfaceVariant
                )
            }
            Text(
                text = when {
                    bitPerfectBypassed -> "BYPASSED"
                    activeGr > 0.05f -> String.format(Locale.US, "GR -%.1f dB", activeGr)
                    else -> "0.0 dB GR"
                },
                style = typo.monoBold,
                color = when {
                    bitPerfectBypassed -> colors.outline
                    activeGr > 0.25f -> colors.hotFlame
                    else -> colors.primary
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnalogVuMeterWindow(
                channelTag = "L · LIMITER GR",
                grDb = activeGr,
                varianceDeg = if (activeGr > 0.1f) -0.9f else 0f,
                modifier = Modifier.weight(1f)
            )
            AnalogVuMeterWindow(
                channelTag = "R · -0.5 dBTP",
                grDb = activeGr,
                varianceDeg = if (activeGr > 0.1f) 0.9f else 0f,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AnalogVuMeterWindow(
    channelTag: String,
    grDb: Float,
    varianceDeg: Float,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val reduceMotion = rememberReduceMotion()
    // Rest on right at +42° (0 dB), deflect leftward toward -42° (-12 dB GR)
    val targetAngle = (42f - (grDb.coerceIn(0f, 12f) / 12f) * 84f + varianceDeg).coerceIn(-44f, 44f)
    val needleAngle by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = if (reduceMotion) tween(160) else spring(
            dampingRatio = 0.48f,
            stiffness = 240f
        ),
        label = "vuNeedle$channelTag"
    )
    val clipEngaged = grDb > 0.25f

    val dialBg = if (colors.isDark) {
        Brush.radialGradient(listOf(Color(0xFF282118), Color(0xFF15120E)))
    } else {
        Brush.radialGradient(listOf(Color(0xFFF6EFE0), Color(0xFFE6DAC1)))
    }
    val dialInk = if (colors.isDark) Color(0xFFE8DEC8) else Color(0xFF23201D)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(dialBg)
                .paperGrainBackground(alpha = 0.05f, forceDarkContrast = colors.isDark)
                .border(1.dp, Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.25f), RoundedCornerShape(7.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val pivot = Offset(w * 0.5f, h * 1.18f)
                val arcR = h * 0.92f

                // Scale Arc (-42°..+42° from vertical North)
                for (dbStep in 0..12 step 2) {
                    val norm = dbStep / 12f // 0 = 0 dB (right +42°), 12 = -12 dB (left -42°)
                    val angleDeg = 42f - norm * 84f
                    val rad = (angleDeg - 90f) * (PI / 180.0)
                    val isRedZone = dbStep <= 2
                    val tickColor = if (isRedZone) KissaHardwarePalette.SignalRed else dialInk.copy(alpha = 0.78f)
                    val rOut = arcR
                    val rIn = arcR - (if (dbStep % 4 == 0) 7.dp.toPx() else 4.dp.toPx())
                    drawLine(
                        color = tickColor,
                        start = Offset(pivot.x + (rIn * cos(rad)).toFloat(), pivot.y + (rIn * sin(rad)).toFloat()),
                        end = Offset(pivot.x + (rOut * cos(rad)).toFloat(), pivot.y + (rOut * sin(rad)).toFloat()),
                        strokeWidth = if (dbStep % 4 == 0) 1.4.dp.toPx() else 0.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Red ceiling warning arc from +28° to +42° (-3..0 dBTP)
                drawArc(
                    color = KissaHardwarePalette.SignalRed.copy(alpha = 0.85f),
                    startAngle = -90f + 26f,
                    sweepAngle = 16f,
                    useCenter = false,
                    topLeft = Offset(pivot.x - arcR + 2.dp.toPx(), pivot.y - arcR + 2.dp.toPx()),
                    size = Size((arcR - 2.dp.toPx()) * 2f, (arcR - 2.dp.toPx()) * 2f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Normal scale hairline (-42° to +26°)
                drawArc(
                    color = dialInk.copy(alpha = 0.45f),
                    startAngle = -90f - 42f,
                    sweepAngle = 68f,
                    useCenter = false,
                    topLeft = Offset(pivot.x - arcR + 2.dp.toPx(), pivot.y - arcR + 2.dp.toPx()),
                    size = Size((arcR - 2.dp.toPx()) * 2f, (arcR - 2.dp.toPx()) * 2f),
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )

                // Moving-coil needle + 1.5dp drop shadow
                val nRad = (needleAngle - 90f) * (PI / 180.0)
                val nLen = arcR + 2.dp.toPx()
                val tip = Offset(pivot.x + (nLen * cos(nRad)).toFloat(), pivot.y + (nLen * sin(nRad)).toFloat())
                val shadowShift = Offset(1.5.dp.toPx(), 1.5.dp.toPx())
                drawLine(
                    color = Color.Black.copy(alpha = 0.25f),
                    start = pivot + shadowShift,
                    end = tip + shadowShift,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = dialInk,
                    start = pivot,
                    end = tip,
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Red needle pointer tip
                val midTip = Offset(
                    pivot.x + ((nLen * 0.72f) * cos(nRad)).toFloat(),
                    pivot.y + ((nLen * 0.72f) * sin(nRad)).toFloat()
                )
                drawLine(
                    color = KissaHardwarePalette.SignalRed,
                    start = midTip,
                    end = tip,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Brushed brass bottom pivot cap
                drawCircle(
                    color = KissaHardwarePalette.BrassFoil,
                    radius = 9.dp.toPx(),
                    center = Offset(pivot.x, h - 2.dp.toPx())
                )

                // Curved glass diagonal highlight sheen
                val glassPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.56f, 0f)
                    lineTo(w * 0.22f, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = glassPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (colors.isDark) 0.06f else 0.14f),
                            Color.Transparent
                        ),
                        start = Offset.Zero,
                        end = Offset(w * 0.4f, h * 0.8f)
                    )
                )
            }

            // Scale legends
            Text(
                text = "-12",
                style = typo.monoMicro.copy(fontSize = 9.sp),
                color = dialInk.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp)
            )
            Text(
                text = "0 dB",
                style = typo.monoBold.copy(fontSize = 9.sp),
                color = KissaHardwarePalette.SignalRed,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp)
            )

            // Amber/Red Jewel Limiter Clip LED
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (clipEngaged) KissaHardwarePalette.SignalRed
                        else dialInk.copy(alpha = 0.22f)
                    )
                    .border(0.7.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
            )
        }

        Text(
            text = channelTag,
            style = typo.monoMicro.copy(fontSize = 10.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ParametricEqConsoleCard(
    acoustics: AcousticsState,
    presets: List<String>,
    bitPerfectBypassed: Boolean,
    sampleEqResponseDb: ((FloatArray) -> FloatArray)?,
    onToggleEq: (Boolean) -> Unit,
    onApplyPreset: (String) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onLaunchAutoEqPicker: () -> Unit,
    onClearAutoEq: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val eqActive = acoustics.eqEnabled && !bitPerfectBypassed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "PARAMETRIC EQ CONSOLE", style = typo.uiLabel, color = colors.onSurface)
                val eqSub = when {
                    bitPerfectBypassed -> "BYPASSED · USB BIT-PERFECT"
                    !acoustics.eqEnabled -> "BYPASSED · PURE DIRECT"
                    acoustics.autoEqName != null -> "ACTIVE · ${acoustics.presetName.uppercase()} + AUTOEQ"
                    else -> "DSP ACTIVE · ${acoustics.presetName.uppercase()}"
                }
                Text(
                    text = eqSub,
                    style = typo.uiMicro,
                    color = if (eqActive) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            KissaBakeliteSwitch(
                checked = eqActive,
                enabled = !bitPerfectBypassed,
                onCheckedChange = onToggleEq,
                contentDescription = "Toggle Parametric EQ"
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                KissaHardwareChip(
                    label = preset.uppercase(),
                    active = acoustics.presetName == preset && eqActive,
                    enabled = !bitPerfectBypassed,
                    onClick = { onApplyPreset(preset) }
                )
            }
        }

        // AutoEQ (.txt) Import & Active Badge Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surfaceContainer)
                .border(
                    1.dp,
                    if (acoustics.autoEqName != null) KissaHardwarePalette.BrassFoil.copy(alpha = 0.65f)
                    else colors.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(9.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.UploadFile,
                    contentDescription = null,
                    tint = if (acoustics.autoEqName != null) KissaHardwarePalette.BrassFoil else colors.primary,
                    modifier = Modifier.size(17.dp)
                )
                Column {
                    val autoLabel = acoustics.autoEqName?.let {
                        "AUTOEQ · ${it.uppercase()} · ${acoustics.parametricEq.bands.size}-BAND"
                    } ?: "AUTOEQ PARAMETRIC (.TXT)"
                    Text(
                        text = autoLabel,
                        style = typo.monoBold.copy(fontSize = 11.sp),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (acoustics.autoEqName != null) {
                            String.format(Locale.US, "Preamp %+.1f dB applied", acoustics.parametricEq.preampDb)
                        } else {
                            "Import headphone target ParametricEQ.txt"
                        },
                        style = typo.body.copy(fontSize = 11.5.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (acoustics.autoEqName != null) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.surfaceContainerHigh)
                            .clickable(
                                enabled = !bitPerfectBypassed,
                                role = Role.Button,
                                onClickLabel = "Clear AutoEQ",
                                onClick = onClearAutoEq
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear AutoEQ",
                            tint = colors.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                KissaHardwareChip(
                    label = if (acoustics.autoEqName != null) "REPLACE" else "IMPORT .TXT",
                    active = false,
                    enabled = !bitPerfectBypassed,
                    accentColor = KissaHardwarePalette.BrassFoil,
                    onClick = onLaunchAutoEqPicker
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        // Composite EQ Response Curve + 5-Channel Studio Vertical Faders
        val minMb = acoustics.minBandLevelMb.toFloat()
        val maxMb = acoustics.maxBandLevelMb.toFloat()
        val spanMb = (maxMb - minMb).coerceAtLeast(1f)
        val normalizedCurve = remember(
            acoustics.eqEnabled,
            acoustics.bandLevelsMb,
            acoustics.bassBoostStrength,
            acoustics.parametricEq,
            acoustics.autoEqName,
            bitPerfectBypassed
        ) {
            val sampled = sampleEqResponseDb?.invoke(EQ_CURVE_FREQS_HZ)
            if (sampled != null && sampled.size >= 5) {
                sampled.map { db ->
                    val safeDb = if (db.isFinite()) db else 0f
                    ((safeDb + 15f) / 30f).coerceIn(0f, 1f)
                }
            } else {
                acoustics.bandFrequenciesHz.indices.map { idx ->
                    val raw = acoustics.bandLevelsMb.getOrElse(idx) { 0 }
                    ((raw - minMb) / spanMb).coerceIn(0f, 1f)
                }
            }
        }

        EqResponseCurveBar(
            normalizedPoints = normalizedCurve,
            enabled = eqActive,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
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
                val freqText = if (freqHz >= 1000) "${freqHz / 1000}K" else "$freqHz"

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = dbText,
                        style = typo.monoBold,
                        color = if (eqActive) colors.primary else colors.outline
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    VerticalChannelFader(
                        fraction = norm,
                        enabled = eqActive,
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
    }
}

@Composable
private fun HeadphoneAndVoiceConsoleCard(
    crossfeed: CrossfeedConfig,
    voiceClarity: VoiceClarityConfig,
    isVoiceClarityAutoActive: Boolean,
    bitPerfectBypassed: Boolean,
    onSetCrossfeed: (CrossfeedConfig) -> Unit,
    onSetVoiceClarity: (VoiceClarityConfig) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Crossfeed Section with Mini L <-> R Cross-Arc Schematic
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CrossfeedArcGraphic(
                    enabled = crossfeed.enabled && !bitPerfectBypassed,
                    strength = crossfeed.strength,
                    modifier = Modifier.size(width = 44.dp, height = 28.dp)
                )
                Column {
                    Text("HEADPHONE CROSSFEED", style = typo.uiLabel, color = colors.onSurface)
                    Text(
                        text = when {
                            bitPerfectBypassed -> "BYPASSED · USB BIT-PERFECT"
                            crossfeed.enabled -> "BAUER L↔R · ${(crossfeed.strength * 100f).roundToInt()}% · ${crossfeed.cutoffHz.roundToInt()} HZ"
                            else -> "OFF · DISCRETE STEREO"
                        },
                        style = typo.monoMicro.copy(fontSize = 10.5.sp),
                        color = if (crossfeed.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                    )
                }
            }
            KissaBakeliteSwitch(
                checked = crossfeed.enabled && !bitPerfectBypassed,
                enabled = !bitPerfectBypassed,
                onCheckedChange = { onSetCrossfeed(crossfeed.copy(enabled = it)) },
                contentDescription = "Toggle Headphone Crossfeed"
            )
        }

        if (crossfeed.enabled && !bitPerfectBypassed) {
            KissaCalibratedSlider(
                fraction = crossfeed.strength.coerceIn(0f, 1f),
                enabled = true,
                accentColor = colors.primary,
                onFractionChange = { onSetCrossfeed(crossfeed.copy(strength = it)) }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(550f, 700f, 900f).forEach { hz ->
                    KissaHardwareChip(
                        label = "${hz.roundToInt()} HZ",
                        active = abs(crossfeed.cutoffHz - hz) < 25f,
                        onClick = { onSetCrossfeed(crossfeed.copy(cutoffHz = hz)) }
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        // Audiobook & Talk Voice Clarity
        val clarityEffective = (voiceClarity.enabled || isVoiceClarityAutoActive) && !bitPerfectBypassed
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("VOICE CLARITY · 2.8 KHZ", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = when {
                        bitPerfectBypassed -> "BYPASSED · USB BIT-PERFECT"
                        isVoiceClarityAutoActive && !voiceClarity.enabled -> "AUTO ACTIVE · AUDIOBOOK IN DECK"
                        voiceClarity.enabled -> "ON · ${(voiceClarity.amount * 100f).roundToInt()}% PRESENCE"
                        else -> "OFF · NATURAL SPEECH"
                    },
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = if (clarityEffective) colors.primary else colors.onSurfaceVariant
                )
            }
            KissaBakeliteSwitch(
                checked = voiceClarity.enabled && !bitPerfectBypassed,
                enabled = !bitPerfectBypassed,
                onCheckedChange = { onSetVoiceClarity(voiceClarity.copy(enabled = it)) },
                contentDescription = "Toggle Voice Clarity"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("AUTO-ENGAGE FOR AUDIOBOOKS", style = typo.uiMicro, color = colors.onSurfaceVariant)
            KissaHardwareChip(
                label = if (voiceClarity.autoForAudiobooks) "AUTO ON ✓" else "MANUAL ONLY",
                active = voiceClarity.autoForAudiobooks,
                enabled = !bitPerfectBypassed,
                onClick = {
                    onSetVoiceClarity(voiceClarity.copy(autoForAudiobooks = !voiceClarity.autoForAudiobooks))
                }
            )
        }

        if (clarityEffective) {
            KissaCalibratedSlider(
                fraction = voiceClarity.amount.coerceIn(0f, 1f),
                enabled = true,
                accentColor = colors.tertiary,
                onFractionChange = { onSetVoiceClarity(voiceClarity.copy(amount = it)) }
            )
        }
    }
}

@Composable
private fun CrossfeedArcGraphic(
    enabled: Boolean,
    strength: Float,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(colors.surfaceContainer)
            .border(0.8.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
    ) {
        val leftX = size.width * 0.24f
        val rightX = size.width * 0.76f
        val cy = size.height * 0.55f
        val nodeR = 4.dp.toPx()
        val arcColor = if (enabled) colors.primary.copy(alpha = 0.35f + strength * 0.65f) else colors.outline.copy(alpha = 0.4f)

        // L <-> R Crossfeed bridge arcs
        val topArc = Path().apply {
            moveTo(leftX, cy)
            quadraticTo(size.width * 0.5f, size.height * 0.08f, rightX, cy)
        }
        val botArc = Path().apply {
            moveTo(rightX, cy)
            quadraticTo(size.width * 0.5f, size.height * 0.92f, leftX, cy)
        }
        drawPath(
            path = topArc,
            color = arcColor,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = botArc,
            color = arcColor,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(color = if (enabled) colors.primary else colors.outline, radius = nodeR, center = Offset(leftX, cy))
        drawCircle(color = if (enabled) colors.hotFlame else colors.outline, radius = nodeR, center = Offset(rightX, cy))
    }
}

@Composable
private fun DeskExtrasDrawerCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    acoustics: AcousticsState,
    crossfadeSeconds: Int,
    bitPerfectBypassed: Boolean,
    onSetMonoBass: (MonoBassConfig) -> Unit,
    onSetTapeWarmth: (TapeWarmthConfig) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onSetEightD: (EightDRotationConfig) -> Unit,
    onVinylCrackleChange: (Boolean, Float) -> Unit,
    onSpeedAndPitchChange: (Float, Float) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onSelectReplayGainMode: (ReplayGainMode) -> Unit,
    onSetLoudnessBoostDb: (Float) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "deskExtrasChevron"
    )
    val activeSummary = remember(
        acoustics.monoBass.enabled,
        acoustics.tapeWarmth.enabled,
        acoustics.eightD.enabled,
        acoustics.vinylCrackleEnabled,
        acoustics.speedMultiplier,
        acoustics.pitchMultiplier,
        acoustics.loudnessBoostDb
    ) {
        val tags = buildList {
            if (acoustics.monoBass.enabled) add("MONO-BASS")
            if (acoustics.tapeWarmth.enabled) add(acoustics.tapeWarmth.mode.label.uppercase())
            if (acoustics.eightD.enabled) add("8D ORBIT")
            if (acoustics.vinylCrackleEnabled) add("CRACKLE")
            if (abs(acoustics.speedMultiplier - 1f) > 0.02f || abs(acoustics.pitchMultiplier - 1f) > 0.02f) add("MOTOR")
            if (acoustics.loudnessBoostDb > 0.05f) add(String.format(Locale.US, "+%.1fdB", acoustics.loudnessBoostDb))
        }
        if (tags.isEmpty()) "MONO-BASS · TAPE/TUBE · 8D · CRACKLE · MOTOR" else tags.joinToString(" · ")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse Desk Extras" else "Expand Desk Extras") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleExpanded()
                }
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("DESK EXTRAS", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = activeSummary,
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRot }
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 400f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(130))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 1) Mono-Bass (<80-120 Hz)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MONO-BASS SUM (<80–120 HZ)", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = if (acoustics.monoBass.enabled && !bitPerfectBypassed) {
                                "CENTERING SUB BELOW ${acoustics.monoBass.cutoffHz.roundToInt()} HZ"
                            } else {
                                "OFF · STEREO LOW END"
                            },
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = if (acoustics.monoBass.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    KissaBakeliteSwitch(
                        checked = acoustics.monoBass.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetMonoBass(acoustics.monoBass.copy(enabled = it)) },
                        contentDescription = "Toggle Mono-Bass"
                    )
                }
                if (acoustics.monoBass.enabled && !bitPerfectBypassed) {
                    KissaCalibratedSlider(
                        fraction = ((acoustics.monoBass.cutoffHz - 60f) / 100f).coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.primary,
                        onFractionChange = { frac ->
                            onSetMonoBass(acoustics.monoBass.copy(cutoffHz = 60f + frac * 100f))
                        }
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 2) Tube / Tape Warmth + Sub Bass Boost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TUBE / TAPE WARMTH", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = if (acoustics.tapeWarmth.enabled && !bitPerfectBypassed) {
                                "${acoustics.tapeWarmth.mode.label.uppercase()} · ${(acoustics.tapeWarmth.amount * 100f).roundToInt()}% · ${if (acoustics.tapeWarmth.oversample2x) "2× OS" else "1×"}"
                            } else {
                                "OFF · LINEAR STAGE"
                            },
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = if (acoustics.tapeWarmth.enabled && !bitPerfectBypassed) colors.hotFlame else colors.onSurfaceVariant
                        )
                    }
                    KissaBakeliteSwitch(
                        checked = acoustics.tapeWarmth.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetTapeWarmth(acoustics.tapeWarmth.copy(enabled = it)) },
                        contentDescription = "Toggle Tape or Tube Warmth"
                    )
                }
                if (acoustics.tapeWarmth.enabled && !bitPerfectBypassed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WarmthMode.entries.forEach { mode ->
                            KissaHardwareChip(
                                label = mode.label.uppercase(),
                                active = acoustics.tapeWarmth.mode == mode,
                                onClick = { onSetTapeWarmth(acoustics.tapeWarmth.copy(mode = mode)) }
                            )
                        }
                        KissaHardwareChip(
                            label = if (acoustics.tapeWarmth.oversample2x) "2× OVERSAMPLE ✓" else "1× BASE",
                            active = acoustics.tapeWarmth.oversample2x,
                            onClick = {
                                onSetTapeWarmth(acoustics.tapeWarmth.copy(oversample2x = !acoustics.tapeWarmth.oversample2x))
                            }
                        )
                    }
                    KissaCalibratedSlider(
                        fraction = acoustics.tapeWarmth.amount.coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.hotFlame,
                        onFractionChange = { onSetTapeWarmth(acoustics.tapeWarmth.copy(amount = it)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "ANALOG BASS BOOST", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(
                        text = "${acoustics.bassBoostStrength / 10}%",
                        style = typo.monoBold,
                        color = if (acoustics.eqEnabled && !bitPerfectBypassed) colors.primary else colors.outline
                    )
                }
                KissaCalibratedSlider(
                    fraction = (acoustics.bassBoostStrength / 1000f).coerceIn(0f, 1f),
                    enabled = acoustics.eqEnabled && !bitPerfectBypassed,
                    accentColor = colors.primary,
                    onFractionChange = { frac -> onBassBoostChange((frac * 1000f).roundToInt()) }
                )

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 3) 8D Auto-Rotation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("8D AUTO-ROTATION", style = typo.uiMicro, color = colors.onSurface)
                        val cycleSec = (1f / acoustics.eightD.rateHz.coerceAtLeast(0.05f))
                        Text(
                            text = if (acoustics.eightD.enabled && !bitPerfectBypassed) {
                                String.format(Locale.US, "ORBIT %.1fs · %d%% DEPTH", cycleSec, (acoustics.eightD.depth * 100f).roundToInt())
                            } else {
                                "OFF · STATIONARY IMAGE"
                            },
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = if (acoustics.eightD.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    KissaBakeliteSwitch(
                        checked = acoustics.eightD.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetEightD(acoustics.eightD.copy(enabled = it)) },
                        contentDescription = "Toggle 8D Auto-Rotation"
                    )
                }
                if (acoustics.eightD.enabled && !bitPerfectBypassed) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ORBIT SPEED", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        Text("${"%.2f".format(acoustics.eightD.rateHz)} HZ", style = typo.monoMicro, color = colors.primary)
                    }
                    KissaCalibratedSlider(
                        fraction = ((acoustics.eightD.rateHz - 0.05f) / 0.75f).coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.primary,
                        onFractionChange = { frac ->
                            onSetEightD(acoustics.eightD.copy(rateHz = 0.05f + frac * 0.75f))
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SWEEP DEPTH", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        Text("${(acoustics.eightD.depth * 100f).roundToInt()}%", style = typo.monoMicro, color = colors.tertiary)
                    }
                    KissaCalibratedSlider(
                        fraction = acoustics.eightD.depth.coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.tertiary,
                        onFractionChange = { onSetEightD(acoustics.eightD.copy(depth = it)) }
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 4) Vinyl Crackle Layer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("VINYL CRACKLE LAYER", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = when {
                                bitPerfectBypassed && acoustics.vinylCrackleEnabled -> "BYPASSED · USB BIT-PERFECT"
                                acoustics.vinylCrackleEnabled -> "SURFACE DUST · ${(acoustics.vinylCrackleVolume * 100f).roundToInt()}%"
                                else -> "OFF · PURE DIGITAL"
                            },
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = if (acoustics.vinylCrackleEnabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    KissaBakeliteSwitch(
                        checked = acoustics.vinylCrackleEnabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { enabled ->
                            onVinylCrackleChange(
                                enabled,
                                if (enabled) acoustics.vinylCrackleVolume.coerceAtLeast(0.15f) else acoustics.vinylCrackleVolume
                            )
                        },
                        contentDescription = "Toggle Vinyl Crackle"
                    )
                }
                if (acoustics.vinylCrackleEnabled && !bitPerfectBypassed) {
                    KissaCalibratedSlider(
                        fraction = acoustics.vinylCrackleVolume.coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.primary,
                        onFractionChange = { onVinylCrackleChange(true, it) }
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 5) Turntable Motor + Crossfade + ReplayGain & 0..+3 dB Loudness Boost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "TURNTABLE MOTOR", style = typo.uiMicro, color = colors.onSurface)
                    Text(
                        text = "${"%.2f".format(acoustics.speedMultiplier)}× · ${"%.2f".format(acoustics.pitchMultiplier)}P",
                        style = typo.monoBold,
                        color = colors.primary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KissaHardwareChip(
                        label = "33⅓ RPM (1.00×)",
                        active = abs(acoustics.speedMultiplier - 1.0f) < 0.02f &&
                            abs(acoustics.pitchMultiplier - 1.0f) < 0.02f,
                        onClick = { onSpeedAndPitchChange(1.0f, 1.0f) }
                    )
                    KissaHardwareChip(
                        label = "45 RPM (1.35×)",
                        active = abs(acoustics.speedMultiplier - 1.35f) < 0.03f,
                        onClick = { onSpeedAndPitchChange(1.35f, 1.15f) }
                    )
                    KissaHardwareChip(
                        label = "SLOWED (0.85×)",
                        active = abs(acoustics.speedMultiplier - 0.85f) < 0.03f,
                        onClick = { onSpeedAndPitchChange(0.85f, 0.90f) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "TEMPO SPEED", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(text = "${"%.2f".format(acoustics.speedMultiplier)}×", style = typo.monoMicro, color = colors.primary)
                }
                KissaCalibratedSlider(
                    fraction = ((acoustics.speedMultiplier - 0.75f) / 0.70f).coerceIn(0f, 1f),
                    enabled = true,
                    accentColor = colors.primary,
                    onFractionChange = { frac -> onSpeedAndPitchChange(0.75f + frac * 0.70f, acoustics.pitchMultiplier) }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "TONE PITCH", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(text = "${"%.2f".format(acoustics.pitchMultiplier)}P", style = typo.monoMicro, color = colors.tertiary)
                }
                KissaCalibratedSlider(
                    fraction = ((acoustics.pitchMultiplier - 0.75f) / 0.70f).coerceIn(0f, 1f),
                    enabled = true,
                    accentColor = colors.tertiary,
                    onFractionChange = { frac -> onSpeedAndPitchChange(acoustics.speedMultiplier, 0.75f + frac * 0.70f) }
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
                        KissaHardwareChip(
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
                        bitPerfectBypassed && acoustics.replayGainMode != ReplayGainMode.OFF ->
                            "BYPASSED · USB BIT-PERFECT"
                        acoustics.replayGainMode == ReplayGainMode.OFF -> "OFF"
                        acoustics.replayGainAppliedDb != null ->
                            String.format(Locale.US, "%+.1f dB APPLIED", acoustics.replayGainAppliedDb)
                        else -> "${acoustics.replayGainMode.label.uppercase()} · NO TAG"
                    }
                    Text(
                        text = rgStatusText,
                        style = typo.monoMicro,
                        color = if (acoustics.replayGainAppliedDb != null && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReplayGainMode.entries.forEach { mode ->
                        KissaHardwareChip(
                            label = mode.label.uppercase(),
                            active = acoustics.replayGainMode == mode,
                            onClick = { onSelectReplayGainMode(mode) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "LOUDNESS TRIM BOOST (0..+3 dB)", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(
                        text = String.format(Locale.US, "+%.1f dB", acoustics.loudnessBoostDb),
                        style = typo.monoBold,
                        color = if (!bitPerfectBypassed) colors.primary else colors.outline
                    )
                }
                KissaCalibratedSlider(
                    fraction = (acoustics.loudnessBoostDb / 3.0f).coerceIn(0f, 1f),
                    enabled = !bitPerfectBypassed,
                    accentColor = colors.primary,
                    onFractionChange = { frac -> onSetLoudnessBoostDb((frac * 3.0f).coerceIn(0f, 3.0f)) }
                )
            }
        }
    }
}

@Composable
private fun SaveAudioGearDialog(
    defaultName: String,
    outputDeviceType: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, autoApply: Boolean) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var gearName by remember { mutableStateOf(defaultName) }
    var autoApply by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("SAVE GEAR RIG", style = typo.uiMicro, color = colors.primary)
                Text("Capture current Acoustics", style = typo.editorialSubhead, color = colors.onSurface)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = gearName,
                    onValueChange = { gearName = it.take(32) },
                    label = { Text("Gear profile name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerLow)
                        .clickable(role = Role.Switch) { autoApply = !autoApply }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-apply on connect", style = typo.bodyMedium, color = colors.onSurface)
                        Text(
                            text = "Matches $outputDeviceType output",
                            style = typo.monoMicro.copy(fontSize = 10.5.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    KissaBakeliteSwitch(
                        checked = autoApply,
                        onCheckedChange = { autoApply = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(gearName, autoApply) }) {
                Text("SAVE RIG", style = typo.uiMicro, color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", style = typo.uiMicro, color = colors.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun ManageGearProfileDialog(
    profile: AudioGearProfile,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    onToggleAutoApply: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("AUDIO GEAR PROFILE", style = typo.uiMicro, color = colors.primary)
                Text(profile.name, style = typo.editorialSubhead, color = colors.onSurface)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Target output: ${profile.outputDeviceType ?: "Any"} · EQ ${profile.presetName}" +
                        (profile.autoEqName?.let { " + AutoEQ ($it)" } ?: ""),
                    style = typo.body.copy(fontSize = 12.5.sp),
                    color = colors.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerLow)
                        .clickable(role = Role.Switch) { onToggleAutoApply(!profile.autoApplyOnConnect) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-apply on device switch", style = typo.bodyMedium, color = colors.onSurface)
                    KissaBakeliteSwitch(
                        checked = profile.autoApplyOnConnect,
                        onCheckedChange = onToggleAutoApply
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.error.copy(alpha = 0.12f))
                        .clickable(role = Role.Button, onClick = onDelete)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("DELETE PROFILE", style = typo.uiMicro, color = colors.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onApply) {
                Text("APPLY NOW", style = typo.uiMicro, color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", style = typo.uiMicro, color = colors.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun EqResponseCurveBar(
    normalizedPoints: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val animatedPoints = normalizedPoints.mapIndexed { idx, value ->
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
        val padX = 18.dp.toPx()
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
        if (coords.size <= 7) {
            coords.forEach { pt ->
                drawCircle(color = colors.surfaceContainerLowest, radius = 3.5.dp.toPx(), center = pt)
                drawCircle(color = strokeColor, radius = 2.2.dp.toPx(), center = pt)
            }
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
    var dragFraction by remember { mutableFloatStateOf(fraction.coerceIn(0f, 1f)) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 460f
        ),
        label = "eqVertFader"
    )
    val displayFraction = if (isDragging) dragFraction else animatedFraction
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
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        dragFraction = frac
                        onFractionChange(frac)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val frac = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        dragFraction = frac
                        if (abs(frac - lastDetent) >= 0.08f) {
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

        val tickSteps = 8
        for (i in 0..tickSteps) {
            val ty = trackTop + (i / tickSteps.toFloat()) * trackLen
            val isCenter = i == tickSteps / 2
            val tickLen = if (isCenter) 7.dp.toPx() else 3.5.dp.toPx()
            val tColor = if (isCenter) activeColor.copy(alpha = 0.7f) else colors.outlineVariant.copy(alpha = 0.65f)
            drawLine(tColor, Offset(cx - 11.dp.toPx(), ty), Offset(cx - 11.dp.toPx() + tickLen, ty), strokeWidth = 1.dp.toPx())
            drawLine(tColor, Offset(cx + 11.dp.toPx() - tickLen, ty), Offset(cx + 11.dp.toPx(), ty), strokeWidth = 1.dp.toPx())
        }

        val slotW = 3.dp.toPx()
        drawRoundRect(
            color = colors.surfaceContainerHighest,
            topLeft = Offset(cx - slotW / 2f, trackTop),
            size = Size(slotW, trackLen),
            cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
        )

        val midY = trackTop + trackLen * 0.5f
        val knobY = trackBottom - (displayFraction * trackLen)
        val fillTop = minOf(midY, knobY)
        val fillH = abs(knobY - midY)
        if (fillH > 0.5f) {
            drawRoundRect(
                color = activeColor.copy(alpha = 0.85f),
                topLeft = Offset(cx - slotW / 2f, fillTop),
                size = Size(slotW, fillH),
                cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
            )
        }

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
        drawLine(
            color = activeColor,
            start = Offset(capLeft + 4.dp.toPx(), knobY),
            end = Offset(capLeft + capW - 4.dp.toPx(), knobY),
            strokeWidth = 1.8.dp.toPx()
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 960, name = "Acoustics — Console")
@Composable
private fun AcousticsFadersPreview() {
    KissaTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalKissaColors.current.surface)) {
            AcousticsScreen(
                acoustics = AcousticsState(
                    eqAvailable = true,
                    sampleRateLabel = "FLAC · 24-BIT · 96 KHZ",
                    limiterGrDb = 2.4f
                ),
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
