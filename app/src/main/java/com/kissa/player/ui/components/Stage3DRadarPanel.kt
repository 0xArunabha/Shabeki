package com.kissa.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.Stage3DConfig
import com.kissa.player.data.model.Stage3DPreset
import com.kissa.player.data.model.Stage3DWallMaterial
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive 3D Binaural Soundstage polar radar & acoustic console.
 * Supports direct 2D drag for azimuth/depth with 15° haptic detents, double-tap center reset,
 * animated acoustic wave rings modulated by live 6-band energy, 4-wall material geometry,
 * elevation stem projection, and tactile studio controls.
 */
@Composable
fun Stage3DRadarPanel(
    stage3D: Stage3DConfig,
    telemetryBands: List<Float>,
    isAudioPlaying: Boolean,
    bitPerfectBypassed: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (Stage3DPreset) -> Unit,
    onSelectWallMaterial: (Stage3DWallMaterial) -> Unit,
    onUpdateParams: (
        azimuthDeg: Float?,
        elevationDeg: Float?,
        width: Float?,
        depth: Float?,
        roomSize: Float?,
        roomAmount: Float?,
        wallMaterial: Stage3DWallMaterial?,
        speakerSafe: Boolean?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val controlsEnabled = !bitPerfectBypassed && stage3D.isActive

    var isDraggingDish by remember { mutableStateOf(false) }
    var dragAzimuthDeg by remember { mutableFloatStateOf(stage3D.azimuthDeg) }
    var dragDepth by remember { mutableFloatStateOf(stage3D.depth) }
    var lastSnapBucket by remember { mutableIntStateOf((stage3D.azimuthDeg / 15f).roundToInt()) }
    var lastSign by remember {
        mutableIntStateOf(if (stage3D.azimuthDeg > 3f) 1 else if (stage3D.azimuthDeg < -3f) -1 else 0)
    }

    val animSpec = if (reduceMotion) tween<Float>(120) else spring(
        dampingRatio = 0.78f,
        stiffness = 420f
    )
    val animatedAzimuth by animateFloatAsState(
        targetValue = stage3D.azimuthDeg.coerceIn(-180f, 180f),
        animationSpec = animSpec,
        label = "stageAzimuth"
    )
    val animatedDepth by animateFloatAsState(
        targetValue = stage3D.depth.coerceIn(0f, 1f),
        animationSpec = animSpec,
        label = "stageDepth"
    )
    val animatedElevation by animateFloatAsState(
        targetValue = stage3D.elevationDeg.coerceIn(-45f, 90f),
        animationSpec = animSpec,
        label = "stageElevation"
    )
    val animatedWidth by animateFloatAsState(
        targetValue = stage3D.width.coerceIn(0f, 1.8f),
        animationSpec = animSpec,
        label = "stageWidth"
    )
    val animatedRoomSize by animateFloatAsState(
        targetValue = stage3D.roomSize.coerceIn(0.1f, 2.0f),
        animationSpec = animSpec,
        label = "stageRoomSize"
    )

    val shownAzimuth = if (isDraggingDish) dragAzimuthDeg else animatedAzimuth
    val shownDepth = if (isDraggingDish) dragDepth else animatedDepth

    // Zero-frame-cost acoustic wave loop: runs ONLY when 3D Stage is active, playing, and motion allowed
    var wavePhase by remember { mutableFloatStateOf(0f) }
    val waveActive = stage3D.isActive && !bitPerfectBypassed && isAudioPlaying && !reduceMotion
    LaunchedEffect(waveActive) {
        if (!waveActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    wavePhase = (wavePhase + dt * 0.55f) % 1f
                }
                lastNanos = now
            }
        }
    }

    val b0 = telemetryBands.getOrElse(0) { 0f }.coerceIn(0f, 1f)
    val b1 = telemetryBands.getOrElse(1) { 0f }.coerceIn(0f, 1f)
    val b2 = telemetryBands.getOrElse(2) { 0f }.coerceIn(0f, 1f)
    val b3 = telemetryBands.getOrElse(3) { 0f }.coerceIn(0f, 1f)
    val b4 = telemetryBands.getOrElse(4) { 0f }.coerceIn(0f, 1f)
    val b5 = telemetryBands.getOrElse(5) { 0f }.coerceIn(0f, 1f)
    val lowMidEnergy = ((b0 + b1) * 0.5f).coerceIn(0f, 1f)
    val highEnergy = ((b3 + b4 + b5) / 3f).coerceIn(0f, 1f)
    val overallEnergy = ((b0 + b1 + b2 + b3 + b4 + b5) / 6f).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row + Master Bakelite Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "3D BINAURAL SOUNDSTAGE",
                    style = typo.uiLabel,
                    color = colors.onSurface
                )
                val statusText = when {
                    bitPerfectBypassed -> "BYPASSED · USB BIT-PERFECT"
                    stage3D.isActive -> {
                        val az = shownAzimuth.roundToInt()
                        val el = stage3D.elevationDeg.roundToInt()
                        "${stage3D.preset.label.uppercase()} · AZ ${if (az >= 0) "+" else ""}$az° · EL ${if (el >= 0) "+" else ""}$el°"
                    }
                    else -> "OFF · STEREO DIRECT"
                }
                Text(
                    text = statusText,
                    style = typo.monoMicro,
                    color = if (stage3D.isActive && !bitPerfectBypassed) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            KissaBakeliteSwitch(
                checked = stage3D.isActive && !bitPerfectBypassed,
                enabled = !bitPerfectBypassed,
                onCheckedChange = onToggleEnabled,
                contentDescription = "Toggle 3D Binaural Soundstage"
            )
        }

        // Preset Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Stage3DPreset.entries.forEach { preset ->
                val isSelected = if (preset == Stage3DPreset.OFF) {
                    !stage3D.isActive
                } else {
                    stage3D.isActive && stage3D.preset == preset
                }
                KissaHardwareChip(
                    label = preset.label.uppercase(),
                    active = isSelected,
                    enabled = !bitPerfectBypassed,
                    onClick = { onSelectPreset(preset) }
                )
            }
        }

        // Polar Soundstage Radar Dish
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.55f))
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                fun updateFromPointer(pos: Offset, dishW: Int, dishH: Int, checkDetents: Boolean) {
                    val cx = dishW / 2f
                    val cy = dishH / 2f
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val maxR = minOf(dishW, dishH) * 0.43f
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                    if (deg > 180f) deg -= 360f
                    if (deg < -180f) deg += 360f
                    val clampedDeg = deg.coerceIn(-180f, 180f)
                    val dist = hypot(dx, dy)
                    val newDepth = ((dist / maxR - 0.16f) / 0.78f).coerceIn(0.15f, 1.0f)

                    if (checkDetents) {
                        val bucket = (clampedDeg / 15f).roundToInt()
                        val sign = if (clampedDeg > 3f) 1 else if (clampedDeg < -3f) -1 else 0
                        if (bucket != lastSnapBucket || (lastSign != 0 && sign == 0) || (lastSign * sign < 0)) {
                            lastSnapBucket = bucket
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        lastSign = sign
                    }

                    dragAzimuthDeg = clampedDeg
                    dragDepth = newDepth
                    onUpdateParams(clampedDeg, null, null, newDepth, null, null, null, null)
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(controlsEnabled) {
                            if (!controlsEnabled) return@pointerInput
                            detectTapGestures(
                                onDoubleTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragAzimuthDeg = 0f
                                    onUpdateParams(0f, null, null, null, null, null, null, null)
                                },
                                onTap = { offset ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    updateFromPointer(offset, size.width, size.height, checkDetents = false)
                                }
                            )
                        }
                        .pointerInput(controlsEnabled) {
                            if (!controlsEnabled) return@pointerInput
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    isDraggingDish = true
                                    updateFromPointer(startOffset, size.width, size.height, checkDetents = true)
                                },
                                onDragEnd = { isDraggingDish = false },
                                onDragCancel = { isDraggingDish = false },
                                onDrag = { change, _ ->
                                    change.consume()
                                    updateFromPointer(change.position, size.width, size.height, checkDetents = true)
                                }
                            )
                        }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension * 0.47f
                    val dishRadius = size.minDimension * 0.43f

                    // Layer 1: Recessed polar dish & brass-indexed bezel ticks (every 15°; 45° major)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colors.platterWell, colors.surfaceContainerHighest),
                            center = center,
                            radius = outerRadius
                        ),
                        radius = outerRadius,
                        center = center
                    )
                    drawCircle(
                        color = if (controlsEnabled) KissaHardwarePalette.BrassFoil.copy(alpha = 0.55f)
                        else colors.outlineVariant.copy(alpha = 0.55f),
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    for (degStep in 0 until 360 step 15) {
                        val isMajor = degStep % 45 == 0
                        val rad = (degStep - 90f) * (PI / 180.0)
                        val rOut = outerRadius - 2.dp.toPx()
                        val rIn = rOut - (if (isMajor) 7.dp.toPx() else 3.5.dp.toPx())
                        val tickColor = if (isMajor) {
                            KissaHardwarePalette.BrassFoil.copy(alpha = if (controlsEnabled) 0.80f else 0.35f)
                        } else {
                            colors.outlineVariant.copy(alpha = 0.65f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(
                                center.x + (rIn * cos(rad)).toFloat(),
                                center.y + (rIn * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (rOut * cos(rad)).toFloat(),
                                center.y + (rOut * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (isMajor) 1.4.dp.toPx() else 0.9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Layer 2: 4-Wall Virtual Room Boundary scaled by roomSize (0.1f..2.0f)
                    val roomNorm = ((animatedRoomSize - 0.1f) / 1.9f).coerceIn(0f, 1f)
                    val roomHalf = dishRadius * (0.42f + roomNorm * 0.50f)
                    val roomTopLeft = Offset(center.x - roomHalf, center.y - roomHalf)
                    val roomBoxSize = Size(roomHalf * 2f, roomHalf * 2f)
                    when (stage3D.wallMaterial) {
                        Stage3DWallMaterial.SOFT -> {
                            drawRoundRect(
                                color = colors.outline.copy(alpha = if (controlsEnabled) 0.72f else 0.35f),
                                topLeft = roomTopLeft,
                                size = roomBoxSize,
                                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                style = Stroke(
                                    width = 1.4.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))
                                )
                            )
                        }
                        Stage3DWallMaterial.WOOD -> {
                            val woodColor = colors.hotFlame.copy(alpha = if (controlsEnabled) 0.62f else 0.32f)
                            drawRoundRect(
                                color = woodColor,
                                topLeft = roomTopLeft,
                                size = roomBoxSize,
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                            val innerOff = 3.dp.toPx()
                            drawRoundRect(
                                color = woodColor.copy(alpha = woodColor.alpha * 0.55f),
                                topLeft = Offset(roomTopLeft.x + innerOff, roomTopLeft.y + innerOff),
                                size = Size(
                                    (roomBoxSize.width - innerOff * 2f).coerceAtLeast(1f),
                                    (roomBoxSize.height - innerOff * 2f).coerceAtLeast(1f)
                                ),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                        }
                        Stage3DWallMaterial.CONCRETE -> {
                            val concreteColor = colors.onSurfaceVariant.copy(alpha = if (controlsEnabled) 0.72f else 0.35f)
                            drawRect(
                                color = concreteColor,
                                topLeft = roomTopLeft,
                                size = roomBoxSize,
                                style = Stroke(width = 2.0.dp.toPx())
                            )
                            val innerOff = 3.dp.toPx()
                            drawRect(
                                color = concreteColor.copy(alpha = concreteColor.alpha * 0.45f),
                                topLeft = Offset(roomTopLeft.x + innerOff, roomTopLeft.y + innerOff),
                                size = Size(
                                    (roomBoxSize.width - innerOff * 2f).coerceAtLeast(1f),
                                    (roomBoxSize.height - innerOff * 2f).coerceAtLeast(1f)
                                ),
                                style = Stroke(width = 0.9.dp.toPx())
                            )
                        }
                    }

                    // Layer 3: 3 concentric distance rings (25%/50%/75%) + cardinal crosshairs
                    listOf(0.28f, 0.52f, 0.76f).forEach { frac ->
                        drawCircle(
                            color = colors.outlineVariant.copy(alpha = 0.50f),
                            radius = dishRadius * frac,
                            center = center,
                            style = Stroke(width = 0.75.dp.toPx())
                        )
                    }
                    drawLine(
                        color = colors.outlineVariant.copy(alpha = 0.55f),
                        start = Offset(center.x, center.y - dishRadius),
                        end = Offset(center.x, center.y + dishRadius),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    drawLine(
                        color = colors.outlineVariant.copy(alpha = 0.55f),
                        start = Offset(center.x - dishRadius, center.y),
                        end = Offset(center.x + dishRadius, center.y),
                        strokeWidth = 0.75.dp.toPx()
                    )

                    // Source base floor coordinates from (azimuth, depth)
                    val srcDist = (0.18f + shownDepth * 0.72f) * dishRadius
                    val srcRad = (shownAzimuth - 90f) * (PI / 180.0)
                    val floorX = center.x + (srcDist * cos(srcRad)).toFloat()
                    val floorY = center.y + (srcDist * sin(srcRad)).toFloat()
                    val floorPos = Offset(floorX, floorY)

                    // Layer 4: Stereo Sound Cone + L/R Phantom Speaker Nodes
                    val spreadDeg = 12f + (animatedWidth / 1.8f).coerceIn(0f, 1f) * 56f
                    val leftRad = (shownAzimuth - spreadDeg - 90f) * (PI / 180.0)
                    val rightRad = (shownAzimuth + spreadDeg - 90f) * (PI / 180.0)
                    val leftNode = Offset(
                        center.x + (srcDist * cos(leftRad)).toFloat(),
                        center.y + (srcDist * sin(leftRad)).toFloat()
                    )
                    val rightNode = Offset(
                        center.x + (srcDist * cos(rightRad)).toFloat(),
                        center.y + (srcDist * sin(rightRad)).toFloat()
                    )
                    val coneColor = if (controlsEnabled) colors.primary else colors.outline
                    val conePath = Path().apply {
                        moveTo(center.x, center.y)
                        lineTo(leftNode.x, leftNode.y)
                        lineTo(floorPos.x, floorPos.y)
                        lineTo(rightNode.x, rightNode.y)
                        close()
                    }
                    drawPath(
                        path = conePath,
                        brush = Brush.radialGradient(
                            colors = listOf(
                                coneColor.copy(alpha = if (controlsEnabled) 0.22f else 0.08f),
                                coneColor.copy(alpha = 0.04f)
                            ),
                            center = center,
                            radius = srcDist.coerceAtLeast(10f)
                        )
                    )
                    drawLine(
                        color = coneColor.copy(alpha = if (controlsEnabled) 0.42f else 0.20f),
                        start = center,
                        end = leftNode,
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = coneColor.copy(alpha = if (controlsEnabled) 0.42f else 0.20f),
                        start = center,
                        end = rightNode,
                        strokeWidth = 1.dp.toPx()
                    )
                    listOf(leftNode, rightNode).forEach { phantom ->
                        drawCircle(
                            color = colors.surfaceContainerLowest,
                            radius = 4.2.dp.toPx(),
                            center = phantom
                        )
                        drawCircle(
                            color = coneColor,
                            radius = 2.8.dp.toPx(),
                            center = phantom
                        )
                    }

                    // Layer 5: Animated Acoustic Wave Rings + Wall Reflection Echo Arcs
                    if (controlsEnabled) {
                        val rippleBaseAlpha = 0.22f + overallEnergy * 0.28f
                        val ringCount = 3
                        for (i in 0 until ringCount) {
                            val phase = if (waveActive) (wavePhase + i / ringCount.toFloat()) % 1f else (i + 1) * 0.28f
                            val ringAlpha = ((1f - phase).pow(1.6f) * rippleBaseAlpha).coerceIn(0f, 0.55f)
                            val ringRadius = 10.dp.toPx() + phase * dishRadius * 0.46f
                            drawCircle(
                                color = colors.primary.copy(alpha = ringAlpha),
                                radius = ringRadius,
                                center = floorPos,
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }

                        // 4 subtle wall-reflection echo arcs scaled by roomAmount + highEnergy
                        val echoAlpha = (stage3D.roomAmount * (0.28f + highEnergy * 0.52f)).coerceIn(0.05f, 0.58f)
                        val echoColor = KissaHardwarePalette.BrassFoil.copy(alpha = echoAlpha)
                        val echoOffset = roomHalf - 5.dp.toPx()
                        val echoSpan = roomHalf * 0.45f
                        // North & South reflection waves
                        drawLine(
                            color = echoColor,
                            start = Offset(center.x - echoSpan, center.y - echoOffset),
                            end = Offset(center.x + echoSpan, center.y - echoOffset),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = echoColor,
                            start = Offset(center.x - echoSpan, center.y + echoOffset),
                            end = Offset(center.x + echoSpan, center.y + echoOffset),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        // West & East reflection waves
                        drawLine(
                            color = echoColor,
                            start = Offset(center.x - echoOffset, center.y - echoSpan),
                            end = Offset(center.x - echoOffset, center.y + echoSpan),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = echoColor,
                            start = Offset(center.x + echoOffset, center.y - echoSpan),
                            end = Offset(center.x + echoOffset, center.y + echoSpan),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Layer 6: 3D Elevation Projection (floor shadow + dashed altitude stem + floating source orb)
                    val elevNorm = (animatedElevation / 90f).coerceIn(-0.5f, 1.0f)
                    val elevLiftPx = elevNorm * 22.dp.toPx()
                    val floatingOrbCenter = Offset(floorPos.x, floorPos.y - elevLiftPx)

                    // Grounded elliptical floor shadow
                    drawOval(
                        color = Color.Black.copy(alpha = if (controlsEnabled) 0.24f else 0.10f),
                        topLeft = Offset(floorPos.x - 9.dp.toPx(), floorPos.y - 4.dp.toPx()),
                        size = Size(18.dp.toPx(), 8.dp.toPx())
                    )
                    // Dashed altitude stem when elevated/depressed
                    if (abs(elevLiftPx) > 1.5f) {
                        drawLine(
                            color = KissaHardwarePalette.BrassFoil.copy(alpha = 0.78f),
                            start = floorPos,
                            end = floatingOrbCenter,
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                        )
                    }
                    // Floating source orb with subtle bass-driven breathing
                    val breathScale = if (controlsEnabled) 1f + lowMidEnergy * 0.16f else 1f
                    val orbRadius = 9.dp.toPx() * breathScale
                    if (controlsEnabled) {
                        drawCircle(
                            color = colors.hotFlame.copy(alpha = 0.22f + lowMidEnergy * 0.18f),
                            radius = orbRadius * 1.65f,
                            center = floatingOrbCenter
                        )
                    }
                    drawCircle(
                        color = if (controlsEnabled) colors.hotFlame else colors.outline,
                        radius = orbRadius,
                        center = floatingOrbCenter
                    )
                    drawCircle(
                        color = KissaHardwarePalette.BrassHighlight.copy(alpha = if (controlsEnabled) 0.95f else 0.4f),
                        radius = orbRadius,
                        center = floatingOrbCenter,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = 2.4.dp.toPx(),
                        center = Offset(floatingOrbCenter.x - 2.dp.toPx(), floatingOrbCenter.y - 2.dp.toPx())
                    )

                    // Layer 7: Center Listener Head (top-down headphones + forward nose notch)
                    val headAlpha = if (stage3D.speakerSafe) 0.68f else 1.0f
                    val headR = 11.dp.toPx()
                    // Forward nose indicator pointing 0° North
                    val nosePath = Path().apply {
                        moveTo(center.x, center.y - headR - 5.dp.toPx())
                        lineTo(center.x - 3.5.dp.toPx(), center.y - headR + 1.dp.toPx())
                        lineTo(center.x + 3.5.dp.toPx(), center.y - headR + 1.dp.toPx())
                        close()
                    }
                    drawPath(
                        path = nosePath,
                        color = colors.primary.copy(alpha = 0.85f * headAlpha)
                    )
                    // Headphone headband arc across top
                    drawArc(
                        color = KissaHardwarePalette.BrassFoil.copy(alpha = 0.85f * headAlpha),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(center.x - headR - 2.dp.toPx(), center.y - headR - 2.dp.toPx()),
                        size = Size((headR + 2.dp.toPx()) * 2f, (headR + 2.dp.toPx()) * 2f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Left & Right headphone cups
                    drawRoundRect(
                        color = KissaHardwarePalette.BakeliteBody.copy(alpha = headAlpha),
                        topLeft = Offset(center.x - headR - 4.dp.toPx(), center.y - 5.dp.toPx()),
                        size = Size(5.dp.toPx(), 10.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    drawRoundRect(
                        color = KissaHardwarePalette.BakeliteBody.copy(alpha = headAlpha),
                        topLeft = Offset(center.x + headR - 1.dp.toPx(), center.y - 5.dp.toPx()),
                        size = Size(5.dp.toPx(), 10.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Listener head core
                    drawCircle(
                        color = colors.surfaceContainerLowest.copy(alpha = headAlpha),
                        radius = headR * 0.82f,
                        center = center
                    )
                    drawCircle(
                        color = colors.onSurface.copy(alpha = 0.78f * headAlpha),
                        radius = headR * 0.82f,
                        center = center,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }

                // Cardinal Legend Micro Labels
                Text(
                    text = "FRONT",
                    style = typo.monoMicro.copy(fontSize = 10.sp),
                    color = colors.primary,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp)
                )
                Text(
                    text = "REAR",
                    style = typo.monoMicro.copy(fontSize = 10.sp),
                    color = colors.outline,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                )
                Text(
                    text = "L",
                    style = typo.monoBold.copy(fontSize = 10.sp),
                    color = colors.outline,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)
                )
                Text(
                    text = "R",
                    style = typo.monoBold.copy(fontSize = 10.sp),
                    color = colors.outline,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)
                )
            }
        }

        // Telemetry Readout + Live 6-Band Spectrum Micro Meter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "WIDTH ${(animatedWidth * 100f).roundToInt()}% · DEPTH ${(shownDepth * 100f).roundToInt()}%",
                    style = typo.monoBold.copy(fontSize = 11.sp),
                    color = if (controlsEnabled) colors.onSurface else colors.outline
                )
                Text(
                    text = "DRAG DISH TO POSITION · DOUBLE-TAP CENTER",
                    style = typo.monoMicro.copy(fontSize = 10.sp),
                    color = colors.onSurfaceVariant
                )
            }
            // Live 6-band energy bars (60, 250, 1K, 3K, 8K, 14K Hz)
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.height(22.dp)
            ) {
                for (i in 0 until 6) {
                    val lvl = if (controlsEnabled) telemetryBands.getOrElse(i) { 0f }.coerceIn(0f, 1f) else 0f
                    val barH = (4f + lvl * 18f).dp
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(barH)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(
                                if (controlsEnabled && lvl > 0.05f) colors.primary
                                else colors.outlineVariant.copy(alpha = 0.6f)
                            )
                    )
                }
            }
        }

        // 3-Way Wall Material Sliding Switch (SOFT / WOOD / CONCRETE)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("ROOM WALL ACOUSTICS", style = typo.uiMicro, color = colors.onSurfaceVariant)
                Text(
                    text = stage3D.wallMaterial.label.uppercase(),
                    style = typo.monoBold,
                    color = if (controlsEnabled) colors.primary else colors.outline
                )
            }
            WallMaterialSegmentedSwitch(
                selectedMaterial = stage3D.wallMaterial,
                enabled = controlsEnabled,
                onSelect = onSelectWallMaterial
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.4f))

        // Calibrated Parameter Sliders
        StageSliderRow(
            label = "STAGE WIDTH",
            valueText = "${(stage3D.width * 100f).roundToInt()}%",
            fraction = (stage3D.width / 1.8f).coerceIn(0f, 1f),
            enabled = controlsEnabled,
            accentColor = colors.primary,
            onFractionChange = { frac ->
                onUpdateParams(null, null, (frac * 1.8f).coerceIn(0f, 1.8f), null, null, null, null, null)
            }
        )
        StageSliderRow(
            label = "STAGE DEPTH",
            valueText = "${(stage3D.depth * 100f).roundToInt()}%",
            fraction = stage3D.depth.coerceIn(0f, 1f),
            enabled = controlsEnabled,
            accentColor = colors.primary,
            onFractionChange = { frac ->
                onUpdateParams(null, null, null, frac, null, null, null, null)
            }
        )
        StageSliderRow(
            label = "ELEVATION ANGLE",
            valueText = "${if (stage3D.elevationDeg >= 0f) "+" else ""}${stage3D.elevationDeg.roundToInt()}°",
            fraction = ((stage3D.elevationDeg + 45f) / 135f).coerceIn(0f, 1f),
            enabled = controlsEnabled,
            accentColor = colors.hotFlame,
            onFractionChange = { frac ->
                val deg = (-45f + frac * 135f).coerceIn(-45f, 90f)
                onUpdateParams(null, deg, null, null, null, null, null, null)
            }
        )
        StageSliderRow(
            label = "ROOM SIZE",
            valueText = "${"%.2f".format(stage3D.roomSize)}×",
            fraction = ((stage3D.roomSize - 0.1f) / 1.9f).coerceIn(0f, 1f),
            enabled = controlsEnabled,
            accentColor = colors.tertiary,
            onFractionChange = { frac ->
                onUpdateParams(null, null, null, null, (0.1f + frac * 1.9f).coerceIn(0.1f, 2.0f), null, null, null)
            }
        )
        StageSliderRow(
            label = "ROOM REFLECTIONS",
            valueText = "${(stage3D.roomAmount * 100f).roundToInt()}%",
            fraction = stage3D.roomAmount.coerceIn(0f, 1f),
            enabled = controlsEnabled,
            accentColor = colors.tertiary,
            onFractionChange = { frac ->
                onUpdateParams(null, null, null, null, null, frac, null, null)
            }
        )

        // Speaker-Safe Toggle Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("SPEAKER-SAFE MODE", style = typo.uiMicro, color = colors.onSurface)
                Text(
                    text = "Gentle cross-binaural blend for stereo speakers",
                    style = typo.body.copy(fontSize = 11.5.sp),
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            KissaHardwareChip(
                label = if (stage3D.speakerSafe) "SAFE ON ✓" else "HEADPHONE",
                active = stage3D.speakerSafe,
                enabled = controlsEnabled,
                onClick = {
                    onUpdateParams(null, null, null, null, null, null, null, !stage3D.speakerSafe)
                }
            )
        }
    }
}

@Composable
private fun StageSliderRow(
    label: String,
    valueText: String,
    fraction: Float,
    enabled: Boolean,
    accentColor: Color,
    onFractionChange: (Float) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = typo.uiMicro, color = colors.onSurfaceVariant)
            Text(
                text = valueText,
                style = typo.monoMicro,
                color = if (enabled) accentColor else colors.outline
            )
        }
        KissaCalibratedSlider(
            fraction = fraction,
            enabled = enabled,
            accentColor = accentColor,
            onFractionChange = onFractionChange
        )
    }
}

@Composable
private fun WallMaterialSegmentedSwitch(
    selectedMaterial: Stage3DWallMaterial,
    enabled: Boolean,
    onSelect: (Stage3DWallMaterial) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val slotGap = 3.dp
    val entries = Stage3DWallMaterial.entries
    val selectedIdx = entries.indexOf(selectedMaterial).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
            .padding(3.dp)
    ) {
        val slotWidth = ((maxWidth - slotGap * (entries.size - 1)) / entries.size).coerceAtLeast(0.dp)
        val pillOffset by animateDpAsState(
            targetValue = (slotWidth + slotGap) * selectedIdx,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
            label = "wallMaterialPillOffset"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(pillOffset.roundToPx(), 0) }
                .width(slotWidth)
                .height(30.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (enabled) colors.primary else colors.outline.copy(alpha = 0.45f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(slotGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            entries.forEach { material ->
                val isSelected = material == selectedMaterial
                val fg by animateColorAsState(
                    targetValue = when {
                        !enabled -> colors.outline
                        isSelected -> colors.onPrimary
                        else -> colors.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "wallMatFg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .semantics {
                            selected = isSelected
                            contentDescription = "Room wall material ${material.label}"
                        }
                        .clickable(
                            enabled = enabled,
                            role = Role.Tab,
                            onClickLabel = "Set wall material to ${material.label}"
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(material)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = material.label.uppercase(),
                        style = typo.uiMicro.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
