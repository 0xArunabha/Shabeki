package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.WarmthMode
import com.shabeki.player.ui.components.ShabekiBakeliteSwitch
import com.shabeki.player.ui.components.ShabekiCalibratedSlider
import com.shabeki.player.ui.components.ShabekiHardwareChip
import com.shabeki.player.ui.components.ShabekiHardwarePalette
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.Stage3DRadarPanel
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.theme.ShabekiTheme
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton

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
    onSetSurround3D: (Surround3DConfig) -> Unit = {},
    onSetLoudnessBoostDb: (Float) -> Unit = {},
    onCompareOriginal: (Boolean) -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bitPerfectBypass = acoustics.usbBitPerfectActive

    var showSaveGearDialog by remember { mutableStateOf(false) }
    var managingGearProfile by remember { mutableStateOf<AudioGearProfile?>(null) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedGroup by rememberSaveable { mutableStateOf(SoundGroup.TONE) }
    // The Extras tab opens with its drawer showing, so the tab is never just a closed header.
    var deskExtrasExpanded by remember { mutableStateOf(true) }
    val usbConnected = acoustics.hasUsbDac || acoustics.usbBitPerfectActive

    // Look at the output again whenever the page opens, in case a headphone event was missed while idle.
    LaunchedEffect(Unit) { onRefreshDevices() }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val anchors = remember { SoundScrollAnchors() }
    val chainStages = remember(acoustics) { soundChainStages(acoustics) }
    val activeGroups = remember(acoustics, crossfadeSeconds) {
        SoundGroup.entries.filter { soundGroupIsActive(it, acoustics, crossfadeSeconds) }.toSet()
    }
    // A signal-path chip opens its tab and scrolls to it. Surround has no tab, so it only scrolls.
    val jumpTo: (SoundTarget) -> Unit = { target ->
        val group = target.group
        val opening = group != null && (!advancedExpanded || selectedGroup != group)
        if (group != null) {
            advancedExpanded = true
            selectedGroup = group
        }
        scope.launch {
            // Let the tab content measure first, or the target moves while the scroll animates.
            if (opening) delay(220)
            val anchorY = if (target == SoundTarget.SURROUND) anchors.surroundTop else anchors.advancedTop
            val offsetPx = anchorY - anchors.viewportTop - with(density) { 12.dp.toPx() }
            scrollState.animateScrollTo((scrollState.value + offsetPx).roundToInt().coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { anchors.viewportTop = it.positionInRoot().y }
            .then(if (embeddedHeader == null) Modifier.statusBarsPadding() else Modifier)
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (embeddedHeader != null) {
            embeddedHeader()
        } else {
            Text(
                text = "Sound",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
        }

        SoundOverviewCard(
            deviceName = acoustics.outputDeviceName,
            deviceType = acoustics.outputDeviceType,
            streamLabel = acoustics.sampleRateLabel,
            directUsb = bitPerfectBypass,
            stages = chainStages,
            onJump = jumpTo
        )

        CompareOriginalCard(
            holding = acoustics.compareOriginal,
            anyEffectOn = acoustics.hasAnyEffectOn(),
            bitPerfectBypass = bitPerfectBypass,
            builtInSpeaker = acoustics.outputDeviceType == "INTERNAL",
            onCompareOriginal = onCompareOriginal
        )

        SoundSimpleCard(
            acoustics = acoustics,
            bitPerfectBypass = bitPerfectBypass,
            isVoiceClarityAutoActive = isVoiceClarityAutoActive,
            showDirectUsb = usbConnected,
            onSelectFlat = {
                if (acoustics.surround3D.enabled) onSetSurround3D(acoustics.surround3D.copy(enabled = false))
                onToggleEq(false)
                onApplyPreset("Flat")
                onSetCrossfeed(acoustics.crossfeed.copy(enabled = false))
                onSetVoiceClarity(acoustics.voiceClarity.copy(enabled = false))
                onSetStage3DEnabled(false)
                onSetMonoBass(acoustics.monoBass.copy(enabled = false))
                onSetTapeWarmth(acoustics.tapeWarmth.copy(enabled = false))
                onSetEightD(acoustics.eightD.copy(enabled = false))
                if (acoustics.vinylCrackleEnabled) {
                    onVinylCrackleChange(false, acoustics.vinylCrackleVolume)
                }
            },
            onSelectHeadphones = {
                onToggleEq(true)
                onApplyPreset("Warm tube")
                // Surround already covers headphones; crossfeed would switch it off.
                if (!acoustics.surround3D.isActive) onSetCrossfeed(acoustics.crossfeed.copy(enabled = true))
                onSetVoiceClarity(acoustics.voiceClarity.copy(enabled = false))
                onSetEightD(acoustics.eightD.copy(enabled = false))
            },
            onSelectVoice = {
                if (acoustics.surround3D.enabled) onSetSurround3D(acoustics.surround3D.copy(enabled = false))
                onToggleEq(true)
                onApplyPreset("Flat")
                onSetVoiceClarity(acoustics.voiceClarity.copy(enabled = true))
                onSetCrossfeed(acoustics.crossfeed.copy(enabled = false))
                onSetStage3DEnabled(false)
                onSetEightD(acoustics.eightD.copy(enabled = false))
            },
            onToggleUsbBitPerfect = onToggleUsbBitPerfect
        )

        Box(modifier = Modifier.onGloballyPositioned { anchors.surroundTop = it.positionInRoot().y }) {
            Surround3DCard(
                config = acoustics.surround3D,
                resolvedMode = acoustics.surround3DResolvedMode,
                bitPerfectBypassed = bitPerfectBypass,
                builtInSpeakerOutput = acoustics.outputDeviceType == "INTERNAL",
                live = acoustics.surround3DLive,
                onSetSurround3D = onSetSurround3D
            )
        }

        Box(modifier = Modifier.onGloballyPositioned { anchors.advancedTop = it.positionInRoot().y }) {
            SoundAdvancedToggleRow(
                expanded = advancedExpanded,
                onToggle = { advancedExpanded = !advancedExpanded }
            )
        }

        AnimatedVisibility(
            visible = advancedExpanded,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 400f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(130))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SoundGroupTabs(
                    selected = selectedGroup,
                    activeGroups = activeGroups,
                    onSelect = { selectedGroup = it }
                )

                AnimatedContent(
                    targetState = selectedGroup,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "soundGroupContent"
                ) { group ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (group) {
                            SoundGroup.OUTPUT -> {
                                // Hardware output telemetry, USB bit-perfect and gear profiles.
                                HardwareOutputAndGearCard(
                                    acoustics = acoustics,
                                    gearProfiles = gearProfiles,
                                    onRefreshDevices = onRefreshDevices,
                                    onToggleUsbBitPerfect = onToggleUsbBitPerfect,
                                    onApplyGearProfile = onApplyGearProfile,
                                    onManageGearProfile = { managingGearProfile = it },
                                    onOpenSaveGear = { showSaveGearDialog = true }
                                )

                                // Twin analog VU limiter meters (-0.5 dBTP true-peak ceiling).
                                TwinAnalogVuLimiterCard(
                                    limiterGrDb = acoustics.limiterGrDb,
                                    bitPerfectBypassed = bitPerfectBypass
                                )
                            }

                            SoundGroup.TONE -> {
                                // Parametric EQ console, AutoEQ (.txt) import and composite curve.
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

                                // Headphone crossfeed and voice clarity.
                                HeadphoneAndVoiceConsoleCard(
                                    crossfeed = acoustics.crossfeed,
                                    voiceClarity = acoustics.voiceClarity,
                                    isVoiceClarityAutoActive = isVoiceClarityAutoActive,
                                    bitPerfectBypassed = bitPerfectBypass,
                                    onSetCrossfeed = onSetCrossfeed,
                                    onSetVoiceClarity = onSetVoiceClarity
                                )
                            }

                            SoundGroup.SPACE -> {
                                // Interactive 3D binaural soundstage polar radar.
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
                            }

                            SoundGroup.EXTRAS -> {
                                // Mono bass, warmth, 8D, crackle, speed and pitch, crossfade, loudness.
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
                            }
                        }
                    }
                }
            }
        }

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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val isHiResStream = remember(acoustics.sampleRateLabel) { isHiResStreamLabel(acoustics.sampleRateLabel) }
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
                    "USB DAC", "USB AUDIO" -> ShabekiIcons.Usb
                    "BLUETOOTH", "WIRED", "BLE AUDIO" -> ShabekiIcons.Headphones
                    else -> ShabekiIcons.Speaker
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
                    val outputTypeLabel = soundOutputTypeLabel(acoustics.outputDeviceType)
                    Text(
                        text = "$outputTypeLabel, ${acoustics.mixerBehaviorLabel}",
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
                        text = "Max output: ${acoustics.sinkCapabilitiesLabel}",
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
                    .shabekiTactilePress(pressedScale = 0.90f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
                    .clickable(role = Role.Button, onClickLabel = "Refresh output device", onClick = onRefreshDevices),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.Refresh,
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
                    if (isHiResStream) ShabekiHardwarePalette.BrassFoil.copy(alpha = if (colors.isDark) 0.14f else 0.18f)
                    else colors.surfaceContainer
                )
                .border(
                    1.dp,
                    if (isHiResStream) ShabekiHardwarePalette.BrassFoil.copy(alpha = 0.7f)
                    else colors.outlineVariant.copy(alpha = 0.45f),
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    isHiResStream -> "Hi-res stream"
                    isLosslessStream -> "Lossless stream"
                    else -> "Signal path"
                },
                style = typo.monoBold.copy(fontSize = 11.sp),
                color = if (isHiResStream) {
                    if (colors.isDark) ShabekiHardwarePalette.BrassHighlight else ShabekiHardwarePalette.BrassShadow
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
                Text("Direct USB", style = typo.uiMicro, color = colors.onSurface)
                val usbSubtitle = when {
                    acoustics.usbBitPerfectActive -> "Direct USB is on. Sound effects are off."
                    acoustics.usbBitPerfectRequested && acoustics.hasUsbDac -> "Waiting for your USB DAC"
                    acoustics.usbBitPerfectSupported -> "USB DAC ready. Tap to use direct USB."
                    acoustics.hasUsbDac -> "USB DAC connected"
                    else -> "Plug in a USB DAC to use direct USB"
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
            ShabekiBakeliteSwitch(
                checked = acoustics.usbBitPerfectActive || acoustics.usbBitPerfectRequested,
                onCheckedChange = onToggleUsbBitPerfect,
                contentDescription = "Toggle direct USB"
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

        // Saved AudioGearProfile Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Gear", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .shabekiTactilePress(pressedScale = 0.94f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ShabekiHardwarePalette.BrassFoil.copy(alpha = if (colors.isDark) 0.16f else 0.20f))
                    .border(1.dp, ShabekiHardwarePalette.BrassFoil.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Save current audio setup as gear profile", onClick = onOpenSaveGear)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = ShabekiIcons.Add,
                    contentDescription = null,
                    tint = if (colors.isDark) ShabekiHardwarePalette.BrassHighlight else ShabekiHardwarePalette.ArchivalCreamInk,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Save gear",
                    style = typo.monoBold.copy(fontSize = 10.5.sp),
                    color = if (colors.isDark) ShabekiHardwarePalette.BrassHighlight else ShabekiHardwarePalette.ArchivalCreamInk
                )
            }
        }

        if (gearProfiles.isEmpty()) {
            Text(
                text = "Save a headphone or DAC preset to switch automatically.",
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
                        " (Auto)"
                    } else ""
                    Row(
                        modifier = Modifier
                            .shabekiTactilePress(pressedScale = 0.95f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) colors.primary else colors.surfaceContainer)
                            .border(
                                1.dp,
                                if (isActive) ShabekiHardwarePalette.BrassFoil else colors.outlineVariant.copy(alpha = 0.5f),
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
                            text = "${profile.name}$autoBadge",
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
                Text("Limiter", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = "True-peak ceiling at -0.5 dBTP",
                    style = typo.uiMicro,
                    color = colors.onSurfaceVariant
                )
            }
            Text(
                text = when {
                    bitPerfectBypassed -> "Off while direct USB is on"
                    activeGr > 0.05f -> String.format(Locale.US, "-%.1f dB", activeGr)
                    else -> "0.0 dB"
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
                channelTag = "Left",
                grDb = activeGr,
                varianceDeg = if (activeGr > 0.1f) -0.9f else 0f,
                modifier = Modifier.weight(1f)
            )
            AnalogVuMeterWindow(
                channelTag = "Right",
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
                    val tickColor = if (isRedZone) ShabekiHardwarePalette.SignalRed else dialInk.copy(alpha = 0.78f)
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
                    color = ShabekiHardwarePalette.SignalRed.copy(alpha = 0.85f),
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
                    color = ShabekiHardwarePalette.SignalRed,
                    start = midTip,
                    end = tip,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Brushed brass bottom pivot cap
                drawCircle(
                    color = ShabekiHardwarePalette.BrassFoil,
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
                color = ShabekiHardwarePalette.SignalRed,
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
                        if (clipEngaged) ShabekiHardwarePalette.SignalRed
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
                Text(text = "Equaliser", style = typo.uiLabel, color = colors.onSurface)
                val eqSub = when {
                    bitPerfectBypassed -> "Off while direct USB is on"
                    !acoustics.eqEnabled -> "Off"
                    acoustics.autoEqName != null -> "${acoustics.presetName} and ${acoustics.autoEqName}"
                    else -> acoustics.presetName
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
            ShabekiBakeliteSwitch(
                checked = eqActive,
                enabled = !bitPerfectBypassed,
                onCheckedChange = onToggleEq,
                contentDescription = "Toggle Equaliser"
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                ShabekiHardwareChip(
                    label = preset,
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
                    if (acoustics.autoEqName != null) ShabekiHardwarePalette.BrassFoil.copy(alpha = 0.65f)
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
                    imageVector = ShabekiIcons.UploadFile,
                    contentDescription = null,
                    tint = if (acoustics.autoEqName != null) ShabekiHardwarePalette.BrassFoil else colors.primary,
                    modifier = Modifier.size(17.dp)
                )
                Column {
                    val autoLabel = acoustics.autoEqName?.let {
                        "$it (${acoustics.parametricEq.bands.size} bands)"
                    } ?: "AutoEQ profile"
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
                            "Import a ParametricEQ.txt file"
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
                            imageVector = ShabekiIcons.Close,
                            contentDescription = "Clear AutoEQ",
                            tint = colors.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                ShabekiHardwareChip(
                    label = if (acoustics.autoEqName != null) "Replace" else "Import .txt",
                    active = false,
                    enabled = !bitPerfectBypassed,
                    accentColor = ShabekiHardwarePalette.BrassFoil,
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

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
                    Text("Headphone crossfeed", style = typo.uiLabel, color = colors.onSurface)
                    Text(
                        text = when {
                            bitPerfectBypassed -> "Off while direct USB is on"
                            crossfeed.enabled -> "${(crossfeed.strength * 100f).roundToInt()}% blend, ${crossfeed.cutoffHz.roundToInt()} Hz"
                            else -> "Blends left and right channels for headphone comfort"
                        },
                        style = typo.monoMicro.copy(fontSize = 11.sp),
                        color = if (crossfeed.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                    )
                }
            }
            ShabekiBakeliteSwitch(
                checked = crossfeed.enabled && !bitPerfectBypassed,
                enabled = !bitPerfectBypassed,
                onCheckedChange = { onSetCrossfeed(crossfeed.copy(enabled = it)) },
                contentDescription = "Toggle headphone crossfeed"
            )
        }

        if (crossfeed.enabled && !bitPerfectBypassed) {
            ShabekiCalibratedSlider(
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
                    ShabekiHardwareChip(
                        label = "${hz.roundToInt()} Hz",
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
                Text("Voice clarity", style = typo.uiLabel, color = colors.onSurface)
                Text(
                    text = when {
                        bitPerfectBypassed -> "Off while direct USB is on"
                        isVoiceClarityAutoActive && !voiceClarity.enabled -> "On for this audiobook"
                        voiceClarity.enabled -> "On, ${(voiceClarity.amount * 100f).roundToInt()}%"
                        else -> "Brings spoken voices and vocals forward"
                    },
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = if (clarityEffective) colors.primary else colors.onSurfaceVariant
                )
            }
            ShabekiBakeliteSwitch(
                checked = voiceClarity.enabled && !bitPerfectBypassed,
                enabled = !bitPerfectBypassed,
                onCheckedChange = { onSetVoiceClarity(voiceClarity.copy(enabled = it)) },
                contentDescription = "Toggle voice clarity"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto on for audiobooks", style = typo.uiMicro, color = colors.onSurfaceVariant)
            ShabekiHardwareChip(
                label = if (voiceClarity.autoForAudiobooks) "Auto on" else "Manual",
                active = voiceClarity.autoForAudiobooks,
                enabled = !bitPerfectBypassed,
                onClick = {
                    onSetVoiceClarity(voiceClarity.copy(autoForAudiobooks = !voiceClarity.autoForAudiobooks))
                }
            )
        }

        if (clarityEffective) {
            ShabekiCalibratedSlider(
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
    val colors = LocalShabekiColors.current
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
        val activeCount = listOf(
            acoustics.monoBass.enabled,
            acoustics.tapeWarmth.enabled,
            acoustics.eightD.enabled,
            acoustics.vinylCrackleEnabled,
            abs(acoustics.speedMultiplier - 1f) > 0.02f || abs(acoustics.pitchMultiplier - 1f) > 0.02f,
            acoustics.loudnessBoostDb > 0.05f
        ).count { it }
        if (activeCount == 0) "Off" else "$activeCount on"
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
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse more effects" else "Expand more effects") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleExpanded()
                }
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("More effects", style = typo.uiLabel, color = colors.onSurface)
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
                    imageVector = ShabekiIcons.ExpandMore,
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
                        Text("Mono bass", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = when {
                                bitPerfectBypassed && acoustics.monoBass.enabled -> "Off while direct USB is on"
                                acoustics.monoBass.enabled -> "Below ${acoustics.monoBass.cutoffHz.roundToInt()} Hz"
                                else -> "Centers deep bass cleanly in mono"
                            },
                            style = typo.monoMicro.copy(fontSize = 11.sp),
                            color = if (acoustics.monoBass.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    ShabekiBakeliteSwitch(
                        checked = acoustics.monoBass.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetMonoBass(acoustics.monoBass.copy(enabled = it)) },
                        contentDescription = "Toggle mono bass"
                    )
                }
                if (acoustics.monoBass.enabled && !bitPerfectBypassed) {
                    ShabekiCalibratedSlider(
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
                        Text("Tube and tape warmth", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = when {
                                bitPerfectBypassed && acoustics.tapeWarmth.enabled -> "Off while direct USB is on"
                                acoustics.tapeWarmth.enabled -> "${acoustics.tapeWarmth.mode.label}, ${(acoustics.tapeWarmth.amount * 100f).roundToInt()}%"
                                else -> "Adds gentle analog warmth"
                            },
                            style = typo.monoMicro.copy(fontSize = 11.sp),
                            color = if (acoustics.tapeWarmth.enabled && !bitPerfectBypassed) colors.hotFlame else colors.onSurfaceVariant
                        )
                    }
                    ShabekiBakeliteSwitch(
                        checked = acoustics.tapeWarmth.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetTapeWarmth(acoustics.tapeWarmth.copy(enabled = it)) },
                        contentDescription = "Toggle tape or tube warmth"
                    )
                }
                if (acoustics.tapeWarmth.enabled && !bitPerfectBypassed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WarmthMode.entries.forEach { mode ->
                            ShabekiHardwareChip(
                                label = mode.label,
                                active = acoustics.tapeWarmth.mode == mode,
                                onClick = { onSetTapeWarmth(acoustics.tapeWarmth.copy(mode = mode)) }
                            )
                        }
                        ShabekiHardwareChip(
                            label = if (acoustics.tapeWarmth.oversample2x) "2x oversampling" else "1x",
                            active = acoustics.tapeWarmth.oversample2x,
                            onClick = {
                                onSetTapeWarmth(acoustics.tapeWarmth.copy(oversample2x = !acoustics.tapeWarmth.oversample2x))
                            }
                        )
                    }
                    ShabekiCalibratedSlider(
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
                    Text(text = "Bass boost", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(
                        text = "${acoustics.bassBoostStrength / 10}%",
                        style = typo.monoBold,
                        color = if (acoustics.eqEnabled && !bitPerfectBypassed) colors.primary else colors.outline
                    )
                }
                ShabekiCalibratedSlider(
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
                        Text("8D rotation", style = typo.uiMicro, color = colors.onSurface)
                        val cycleSec = (1f / acoustics.eightD.rateHz.coerceAtLeast(0.05f))
                        Text(
                            text = when {
                                bitPerfectBypassed && acoustics.eightD.enabled -> "Off while direct USB is on"
                                acoustics.eightD.enabled -> String.format(Locale.US, "Every %.1fs, %d%% depth", cycleSec, (acoustics.eightD.depth * 100f).roundToInt())
                                else -> "Moves sound slowly around your headphones"
                            },
                            style = typo.monoMicro.copy(fontSize = 11.sp),
                            color = if (acoustics.eightD.enabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    ShabekiBakeliteSwitch(
                        checked = acoustics.eightD.enabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { onSetEightD(acoustics.eightD.copy(enabled = it)) },
                        contentDescription = "Toggle 8D rotation"
                    )
                }
                if (acoustics.eightD.enabled && !bitPerfectBypassed) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sweep speed", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        Text("${"%.2f".format(acoustics.eightD.rateHz)} Hz", style = typo.monoMicro, color = colors.primary)
                    }
                    ShabekiCalibratedSlider(
                        fraction = ((acoustics.eightD.rateHz - 0.05f) / 0.75f).coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.primary,
                        onFractionChange = { frac ->
                            onSetEightD(acoustics.eightD.copy(rateHz = 0.05f + frac * 0.75f))
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sweep depth", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        Text("${(acoustics.eightD.depth * 100f).roundToInt()}%", style = typo.monoMicro, color = colors.tertiary)
                    }
                    ShabekiCalibratedSlider(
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
                        Text("Vinyl crackle", style = typo.uiMicro, color = colors.onSurface)
                        Text(
                            text = when {
                                bitPerfectBypassed && acoustics.vinylCrackleEnabled -> "Off while direct USB is on"
                                acoustics.vinylCrackleEnabled -> "Level ${(acoustics.vinylCrackleVolume * 100f).roundToInt()}%"
                                else -> "Mixes soft record surface texture"
                            },
                            style = typo.monoMicro.copy(fontSize = 11.sp),
                            color = if (acoustics.vinylCrackleEnabled && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    ShabekiBakeliteSwitch(
                        checked = acoustics.vinylCrackleEnabled && !bitPerfectBypassed,
                        enabled = !bitPerfectBypassed,
                        onCheckedChange = { enabled ->
                            onVinylCrackleChange(
                                enabled,
                                if (enabled) acoustics.vinylCrackleVolume.coerceAtLeast(0.15f) else acoustics.vinylCrackleVolume
                            )
                        },
                        contentDescription = "Toggle vinyl crackle"
                    )
                }
                if (acoustics.vinylCrackleEnabled && !bitPerfectBypassed) {
                    ShabekiCalibratedSlider(
                        fraction = acoustics.vinylCrackleVolume.coerceIn(0f, 1f),
                        enabled = true,
                        accentColor = colors.primary,
                        onFractionChange = { onVinylCrackleChange(true, it) }
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))

                // 5) Speed, Pitch, Crossfade, ReplayGain & Loudness Boost
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Speed and pitch", style = typo.uiMicro, color = colors.onSurface)
                    Text(
                        text = "${"%.2f".format(acoustics.speedMultiplier)}x speed, ${"%.2f".format(acoustics.pitchMultiplier)}x pitch",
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
                    ShabekiHardwareChip(
                        label = "Normal (1.00x)",
                        active = abs(acoustics.speedMultiplier - 1.0f) < 0.02f &&
                            abs(acoustics.pitchMultiplier - 1.0f) < 0.02f,
                        onClick = { onSpeedAndPitchChange(1.0f, 1.0f) }
                    )
                    ShabekiHardwareChip(
                        label = "Fast (1.35x)",
                        active = abs(acoustics.speedMultiplier - 1.35f) < 0.03f,
                        onClick = { onSpeedAndPitchChange(1.35f, 1.15f) }
                    )
                    ShabekiHardwareChip(
                        label = "Slow (0.85x)",
                        active = abs(acoustics.speedMultiplier - 0.85f) < 0.03f,
                        onClick = { onSpeedAndPitchChange(0.85f, 0.90f) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Speed", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(text = "${"%.2f".format(acoustics.speedMultiplier)}x", style = typo.monoMicro, color = colors.primary)
                }
                ShabekiCalibratedSlider(
                    fraction = ((acoustics.speedMultiplier - 0.75f) / 0.70f).coerceIn(0f, 1f),
                    enabled = true,
                    accentColor = colors.primary,
                    onFractionChange = { frac -> onSpeedAndPitchChange(0.75f + frac * 0.70f, acoustics.pitchMultiplier) }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Pitch", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(text = "${"%.2f".format(acoustics.pitchMultiplier)}x", style = typo.monoMicro, color = colors.tertiary)
                }
                ShabekiCalibratedSlider(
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
                    Text(text = "Crossfade", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(
                        text = if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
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
                    listOf(0 to "Off", 2 to "2s", 4 to "4s", 6 to "6s").forEach { (sec, label) ->
                        ShabekiHardwareChip(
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
                    Text(text = "ReplayGain", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    val rgStatusText = when {
                        bitPerfectBypassed && acoustics.replayGainMode != ReplayGainMode.OFF ->
                            "Off while direct USB is on"
                        acoustics.replayGainMode == ReplayGainMode.OFF -> "Off"
                        acoustics.replayGainAppliedDb != null ->
                            String.format(Locale.US, "%+.1f dB", acoustics.replayGainAppliedDb)
                        else -> "${acoustics.replayGainMode.label}, no tag"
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
                        ShabekiHardwareChip(
                            label = mode.label,
                            active = acoustics.replayGainMode == mode,
                            onClick = { onSelectReplayGainMode(mode) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Loudness boost", style = typo.uiMicro, color = colors.onSurfaceVariant)
                    Text(
                        text = String.format(Locale.US, "+%.1f dB", acoustics.loudnessBoostDb),
                        style = typo.monoBold,
                        color = if (!bitPerfectBypassed) colors.primary else colors.outline
                    )
                }
                ShabekiCalibratedSlider(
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var gearName by remember { mutableStateOf(defaultName) }
    var autoApply by remember { mutableStateOf(true) }

    PaperDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Save audio gear", style = typo.uiMicro, color = colors.primary)
                Text("Save current sound settings", style = typo.editorialSubhead, color = colors.onSurface)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LedgerTextField(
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
                    ShabekiBakeliteSwitch(
                        checked = autoApply,
                        onCheckedChange = { autoApply = it }
                    )
                }
            }
        },
        confirmButton = {
            PrintedButton(onClick = { onConfirm(gearName, autoApply) }) {
                Text("Save", style = typo.uiMicro)
            }
        },
        dismissButton = {
            PrintedButton(onClick = onDismiss) {
                Text("Cancel", style = typo.uiMicro, color = colors.onSurfaceVariant)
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
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    PaperDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Audio gear profile", style = typo.uiMicro, color = colors.primary)
                Text(profile.name, style = typo.editorialSubhead, color = colors.onSurface)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "For ${profile.outputDeviceType ?: "any output"}, EQ ${profile.presetName}" +
                        (profile.autoEqName?.let { ", AutoEQ $it" } ?: ""),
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
                    ShabekiBakeliteSwitch(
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
                    Icon(ShabekiIcons.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete", style = typo.uiMicro, color = colors.error)
                }
            }
        },
        confirmButton = {
            PrintedButton(onClick = onApply) {
                Text("Apply", style = typo.uiMicro)
            }
        },
        dismissButton = {
            PrintedButton(onClick = onDismiss) {
                Text("Close", style = typo.uiMicro, color = colors.onSurfaceVariant)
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
    val colors = LocalShabekiColors.current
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
    val colors = LocalShabekiColors.current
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

private fun AcousticsState.hasAnyEffectOn(): Boolean =
    eqEnabled || crossfeed.enabled || voiceClarity.enabled || stage3D.isActive || surround3D.isActive ||
        tapeWarmth.enabled || monoBass.enabled || eightD.enabled || vinylCrackleEnabled

/**
 * Press and hold to hear the original. Every effect fades out while the finger is down and fades back in
 * on release, so a listener can judge for themselves what the effects do. It lets go by itself if the
 * page goes away mid-hold, so the sound can never be left in the "original" state.
 */
@Composable
private fun CompareOriginalCard(
    holding: Boolean,
    anyEffectOn: Boolean,
    bitPerfectBypass: Boolean,
    builtInSpeaker: Boolean,
    onCompareOriginal: (Boolean) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(12.dp)
    val canHold = !bitPerfectBypass
    DisposableEffect(Unit) { onDispose { onCompareOriginal(false) } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (holding) colors.primary else colors.surfaceContainerLow)
            .border(1.dp, if (holding) colors.primary else colors.outlineVariant.copy(alpha = 0.45f), shape)
            .then(
                if (canHold) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCompareOriginal(true)
                            try {
                                tryAwaitRelease()
                            } finally {
                                onCompareOriginal(false)
                            }
                        })
                    }
                } else {
                    Modifier
                }
            )
            .semantics {
                role = Role.Button
                contentDescription = "Hold to hear the original sound without any effects"
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = if (holding) "Hearing the original" else "Hold to hear the original",
            style = typo.bodyMedium,
            color = if (holding) colors.onPrimary else colors.onSurface
        )
        Text(
            text = when {
                !canHold -> "Direct USB is on, so nothing is being changed."
                holding -> "Every effect is off. Let go to hear your sound again."
                anyEffectOn -> "Keep your finger down to switch every effect off, let go to bring them back."
                else -> "No effects are on yet, so there is nothing to compare."
            },
            style = typo.body.copy(fontSize = 12.sp),
            color = if (holding) colors.onPrimary.copy(alpha = 0.85f) else colors.onSurfaceVariant
        )
        if (builtInSpeaker && !holding) {
            Text(
                text = "You are on the phone speaker, which plays almost no bass and has no left and right, " +
                    "so most effects stay faint here. Headphones show them best.",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.tertiary
            )
        }
    }
}

private enum class SimpleSoundPreset(val label: String, val caption: String) {
    FLAT("Flat", "Original sound"),
    HEADPHONES("Headphones", "Natural stereo"),
    VOICE("Voice", "Clear speech")
}

@Composable
private fun SoundSimpleCard(
    acoustics: AcousticsState,
    bitPerfectBypass: Boolean,
    isVoiceClarityAutoActive: Boolean,
    showDirectUsb: Boolean,
    onSelectFlat: () -> Unit,
    onSelectHeadphones: () -> Unit,
    onSelectVoice: () -> Unit,
    onToggleUsbBitPerfect: (Boolean) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val activePreset = when {
        acoustics.voiceClarity.enabled -> SimpleSoundPreset.VOICE
        acoustics.crossfeed.enabled || acoustics.stage3D.enabled || acoustics.surround3D.isActive ->
            SimpleSoundPreset.HEADPHONES
        !acoustics.eqEnabled &&
            !acoustics.surround3D.isActive &&
            !acoustics.stage3D.enabled &&
            !acoustics.tapeWarmth.enabled &&
            !acoustics.monoBass.enabled &&
            !acoustics.eightD.enabled &&
            !acoustics.vinylCrackleEnabled -> SimpleSoundPreset.FLAT
        else -> null
    }
    val statusText = when {
        bitPerfectBypass -> "Direct USB is on. Sound effects are off."
        acoustics.voiceClarity.enabled || isVoiceClarityAutoActive -> "Voice preset is active for clear speech."
        acoustics.surround3D.isActive -> "3D surround is on."
        acoustics.crossfeed.enabled || acoustics.stage3D.enabled -> "Headphones preset is active."
        acoustics.eqEnabled ||
            acoustics.tapeWarmth.enabled ||
            acoustics.monoBass.enabled ||
            acoustics.eightD.enabled ||
            acoustics.vinylCrackleEnabled -> "Custom sound effects are on."
        else -> "Playing with Flat sound."
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = statusText,
            style = typo.body,
            color = if (bitPerfectBypass || activePreset != SimpleSoundPreset.FLAT) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SimpleSoundPreset.entries.forEach { preset ->
                val icon = when (preset) {
                    SimpleSoundPreset.FLAT -> ShabekiIcons.GraphicEq
                    SimpleSoundPreset.HEADPHONES -> ShabekiIcons.Headphones
                    SimpleSoundPreset.VOICE -> ShabekiIcons.RecordVoiceOver
                }
                SimplePresetTile(
                    label = preset.label,
                    caption = preset.caption,
                    icon = icon,
                    selected = !bitPerfectBypass && activePreset == preset,
                    onClick = {
                        when (preset) {
                            SimpleSoundPreset.FLAT -> onSelectFlat()
                            SimpleSoundPreset.HEADPHONES -> onSelectHeadphones()
                            SimpleSoundPreset.VOICE -> onSelectVoice()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (showDirectUsb) {
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.45f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Direct USB", style = typo.uiLabel, color = colors.onSurface)
                    val usbStatus = when {
                        acoustics.usbBitPerfectActive -> "Direct USB is on. Sound effects are off."
                        acoustics.usbBitPerfectRequested -> "Waiting for your USB DAC"
                        else -> "Send audio straight to your USB DAC"
                    }
                    Text(
                        text = usbStatus,
                        style = typo.body.copy(fontSize = 12.sp),
                        color = if (acoustics.usbBitPerfectActive) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                ShabekiBakeliteSwitch(
                    checked = acoustics.usbBitPerfectActive || acoustics.usbBitPerfectRequested,
                    onCheckedChange = onToggleUsbBitPerfect,
                    contentDescription = "Toggle direct USB"
                )
            }
        }
    }
}

@Composable
private fun SimplePresetTile(
    label: String,
    caption: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bg = if (selected) colors.primaryContainer else colors.surfaceContainer
    val borderColor = if (selected) colors.primary.copy(alpha = 0.65f) else colors.outlineVariant.copy(alpha = 0.45f)
    val fg = if (selected) colors.primary else colors.onSurface

    Column(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.96f, enableHaptic = true)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        // Three equal tiles are narrow. No letter spacing and no ellipsis: "Headphones" may use the tile's
        // own padding instead of being cut to "Headpho...".
        Text(
            text = label,
            style = typo.uiLabel.copy(letterSpacing = 0.sp),
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible
        )
        Text(
            text = caption,
            style = typo.body.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
            color = if (selected) fg.copy(alpha = 0.85f) else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SoundAdvancedToggleRow(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "soundAdvancedChevron"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Hide advanced sound settings" else "Show advanced sound settings"
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Advanced", style = typo.uiLabel, color = colors.onSurface)
            Text(
                text = "Output, tone, space and extras",
                style = typo.body.copy(fontSize = 12.sp),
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
                imageVector = ShabekiIcons.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRot }
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 960, name = "Sound")
@Composable
private fun AcousticsFadersPreview() {
    ShabekiTheme(surfaceMode = SurfaceMode.DAYLIGHT_STONE) {
        Box(modifier = Modifier.background(LocalShabekiColors.current.surface)) {
            AcousticsScreen(
                acoustics = AcousticsState(
                    eqAvailable = true,
                    sampleRateLabel = "FLAC, 24-bit, 96 kHz",
                    limiterGrDb = 2.4f
                ),
                presets = listOf("Warm tube", "Flat studio", "Late night", "Vinyl crackle"),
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
