package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tactile ceramic turntable platter with:
 * - Real angular inertia spin-up & coast-down physics synced to `isPlaying` & speed
 * - Concentric micro-groove vinyl rendering and anisotropic light reflection wedges
 * - Circular album-art paper label around a machined brass spindle
 * - Finger-drag scratching / scrubbing directly on the vinyl surface with haptic detents
 * - Animated milled aluminum tonearm with terracotta stylus cue dot that tracks song progress
 *   and can be tapped to lift/drop (pause/play).
 */
@Composable
fun TurntableDeck(
    track: Track?,
    isPlaying: Boolean,
    progressFraction: Float,
    speedMultiplier: Float,
    resolveCoverResId: (String?) -> Int,
    onTogglePlayPause: () -> Unit,
    onScrubDeltaFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
    durationMs: Long = 1L,
    albumSeedColor: Color? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val adaptiveHalo by animateColorAsState(
        targetValue = albumSeedColor ?: colors.primary,
        animationSpec = tween(480),
        label = "turntableAdaptiveHalo"
    )

    var platterAngle by remember { mutableFloatStateOf(0f) }
    var angularVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var isDraggingVinyl by remember { mutableStateOf(false) }
    var dragAccumulatedDeg by remember { mutableFloatStateOf(0f) }

    // Realistic 33 1/3 RPM inertia physics loop (200 deg/sec nominal scaled slightly for graceful visual poise)
    val targetVelocity = if (isPlaying && !isDraggingVinyl) 78f * speedMultiplier else 0f
    val parked = LocalNowPlayingParked.current
    LaunchedEffect(isPlaying, speedMultiplier, isDraggingVinyl, parked) {
        // Parked behind Home between opens of Now Playing: the platter waits, and carries on at its
        // speed on the next open.
        if (parked) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    if (!isDraggingVinyl) {
                        val accel = if (targetVelocity > angularVelocityDegPerSec) 3.2f else 2.2f
                        angularVelocityDegPerSec += (targetVelocity - angularVelocityDegPerSec) * (dt * accel).coerceAtMost(1f)
                        if (kotlin.math.abs(angularVelocityDegPerSec) < 0.15f && targetVelocity == 0f) {
                            angularVelocityDegPerSec = 0f
                        }
                        platterAngle = (platterAngle + angularVelocityDegPerSec * dt) % 360f
                    }
                }
                lastNanos = frameNanos
            }
            if (!isPlaying && angularVelocityDegPerSec == 0f && !isDraggingVinyl) {
                break
            }
        }
    }

    // Vertical cueing: needle lifts cleanly when parked or while finger is scratching vinyl
    val cueDropProgress by animateFloatAsState(
        targetValue = if (isPlaying && !isDraggingVinyl) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cueDropProgress"
    )

    Box(
        modifier = modifier
            .widthIn(max = 352.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        // Recessed ceramic platter well + precision strobe dots around outer bezel
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.platterWell)
                .border(1.5.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = platterAngle * 0.5f }
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val wellRadius = size.minDimension * 0.49f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            adaptiveHalo.copy(alpha = if (isPlaying) 0.22f else 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = wellRadius
                    ),
                    radius = wellRadius,
                    center = center
                )
                val dotRingRadius = size.minDimension * 0.482f
                val dotCount = 60
                val dotColor = if (isPlaying) {
                    adaptiveHalo.copy(alpha = 0.56f)
                } else {
                    colors.outline.copy(alpha = 0.35f)
                }
                for (i in 0 until dotCount) {
                    val rad = (i * (360f / dotCount)) * (PI / 180.0)
                    val dx = center.x + (dotRingRadius * cos(rad)).toFloat()
                    val dy = center.y + (dotRingRadius * sin(rad)).toFloat()
                    drawCircle(
                        color = dotColor,
                        radius = if (i % 5 == 0) 2.2f else 1.4f,
                        center = Offset(dx, dy)
                    )
                }
            }
            // Spinning Vinyl Disc + Finger-Scratching Gesture Surface
            Box(
                modifier = Modifier
                    .fillMaxSize(0.92f)
                    .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f))
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        var lastAngle = 0f
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                isDraggingVinyl = true
                                dragAccumulatedDeg = 0f
                                val center = Offset(size.width / 2f, size.height / 2f)
                                lastAngle = atan2(
                                    startOffset.y - center.y,
                                    startOffset.x - center.x
                                ) * (180f / PI.toFloat())
                            },
                            onDragEnd = { isDraggingVinyl = false },
                            onDragCancel = { isDraggingVinyl = false },
                            onDrag = { change, _ ->
                                change.consume()
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val curr = atan2(
                                    change.position.y - center.y,
                                    change.position.x - center.x
                                ) * (180f / PI.toFloat())
                                var delta = curr - lastAngle
                                if (delta > 180f) delta -= 360f
                                if (delta < -180f) delta += 360f
                                lastAngle = curr
                                platterAngle = (platterAngle + delta) % 360f
                                dragAccumulatedDeg += kotlin.math.abs(delta)
                                if (dragAccumulatedDeg >= 18f) {
                                    dragAccumulatedDeg = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                // Full rotation scrubs ~12% of track
                                onScrubDeltaFraction(delta / 360f * 0.12f)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // Microgroove vinyl base + sheen drawn directly in Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = platterAngle }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f

                    // Matte black vinyl disc
                    drawCircle(color = colors.vinylBody, radius = maxRadius, center = center)

                    // Outer beaded rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = maxRadius - 1.5f,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )

                    // Anisotropic sheen wedges (creates subtle vinyl reflection when rotating)
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.12f to Color.White.copy(alpha = 0.07f),
                            0.24f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.62f to Color.White.copy(alpha = 0.06f),
                            0.74f to Color.Transparent,
                            1.0f to Color.Transparent,
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true
                    )

                    // Concentric micro-grooves
                    val innerLimit = maxRadius * 0.45f
                    val outerLimit = maxRadius * 0.96f
                    val steps = 16
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val r = innerLimit + (outerLimit - innerLimit) * t
                        val alpha = if (i % 4 == 0) 0.10f else 0.045f
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.0f)
                        )
                    }

                    // Run-out groove ring near center label
                    drawCircle(
                        color = Color.White.copy(alpha = 0.13f),
                        radius = maxRadius * 0.44f,
                        center = center,
                        style = Stroke(width = 1.2f)
                    )
                }

                // Rotating circular paper center label + cover art (animated swap on track change)
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.48f)
                        .nowPlayingHeroTarget(cornerRadius = 0.dp, targetSizePx = 720, circle = true)
                        .graphicsLayer { rotationZ = platterAngle }
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it?.id ?: "" },
                        transitionSpec = {
                            (scaleIn(
                                initialScale = 0.88f,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                            ) + fadeIn(tween(240))) togetherWith
                                (scaleOut(targetScale = 0.92f, animationSpec = tween(180)) + fadeOut(tween(160)))
                        },
                        label = "turntableLabelSwap"
                    ) { renderedTrack ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            TrackCoverImage(
                                track = renderedTrack,
                                resolveCoverResId = resolveCoverResId,
                                contentDescription = renderedTrack?.album ?: "Record label",
                                targetSizePx = 720,
                                onImageReady = rememberNowPlayingHeroImageReady(),
                                richFallback = true
                            )

                            // Soft warm glaze + printed label ring
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.22f))
                                    .padding(6.dp)
                                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Shabeki",
                                    style = typo.bodyMedium.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFFFEF9F0).copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = renderedTrack?.sideCode?.takeIf { it.isNotBlank() } ?: "",
                                    style = typo.monoMicro.copy(letterSpacing = 0.4.sp),
                                    color = Color(0xFFFEF9F0).copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }

                    // Machined brushed-brass center spindle pin
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .shadow(3.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.tertiaryFixed)
                            .border(1.dp, Color.Black.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E1C18))
                        )
                    }
                }
            }
        }

        // Precision Milled Tonearm (tap top-right gimbal or headshell to cue/lift needle)
        LiveTonearmLayer(
            positionMsFlow = positionMsFlow,
            fallbackFraction = progressFraction,
            durationMs = durationMs,
            isPlaying = isPlaying,
            isDraggingVinyl = isDraggingVinyl,
            cueDropProgress = cueDropProgress,
            primaryColor = colors.primary,
            gimbalColor = colors.surfaceContainerHighest,
            ringColor = colors.outlineVariant,
            onToggleTonearm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onTogglePlayPause()
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun LiveTonearmLayer(
    positionMsFlow: StateFlow<Long>?,
    fallbackFraction: Float,
    durationMs: Long,
    isPlaying: Boolean,
    isDraggingVinyl: Boolean,
    cueDropProgress: Float,
    primaryColor: Color,
    gimbalColor: Color,
    ringColor: Color,
    onToggleTonearm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveFraction = if (positionMsFlow != null) {
        val posMs by positionMsFlow.collectAsStateWithLifecycle()
        val safeDur = durationMs.coerceAtLeast(1L)
        (posMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    } else {
        fallbackFraction.coerceIn(0f, 1f)
    }
    val targetArmAngle = if (isPlaying || isDraggingVinyl) {
        3f + (liveFraction * 15f)
    } else {
        -24f
    }
    val animatedArmAngle by animateFloatAsState(
        targetValue = targetArmAngle,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "tonearmAngle"
    )
    TonearmOverlay(
        armAngleDeg = animatedArmAngle,
        cueDropProgress = cueDropProgress,
        isPlaying = isPlaying,
        primaryColor = primaryColor,
        gimbalColor = gimbalColor,
        ringColor = ringColor,
        onToggleTonearm = onToggleTonearm,
        modifier = modifier
    )
}

@Composable
private fun TonearmOverlay(
    armAngleDeg: Float,
    cueDropProgress: Float,
    isPlaying: Boolean,
    primaryColor: Color,
    gimbalColor: Color,
    ringColor: Color,
    onToggleTonearm: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.855f, size.height * 0.148f)
            val gimbalRadius = size.minDimension * 0.064f
            val armLength = size.minDimension * 0.54f

            // Machined tonearm rest cradle post at parked position (-24 deg)
            val parkRad = (-24f + 90f) * (PI / 180.0)
            val restDist = armLength * 0.72f
            val restPos = Offset(
                pivot.x + (restDist * cos(parkRad)).toFloat() * 0.56f,
                pivot.y + (restDist * sin(parkRad)).toFloat() * 0.85f
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.65f),
                radius = 7f,
                center = restPos,
                style = Stroke(width = 2.2f)
            )
            drawCircle(
                color = gimbalColor,
                radius = 4f,
                center = restPos
            )

            // Gimbal shadow & machined housing
            drawCircle(
                color = Color.Black.copy(alpha = 0.18f),
                radius = gimbalRadius + 2f,
                center = pivot + Offset(1f, 3f)
            )
            drawCircle(color = gimbalColor, radius = gimbalRadius, center = pivot)
            drawCircle(
                color = ringColor,
                radius = gimbalRadius,
                center = pivot,
                style = Stroke(width = 1.5f)
            )
            drawCircle(color = ringColor.copy(alpha = 0.45f), radius = gimbalRadius * 0.62f, center = pivot)
            drawCircle(color = Color(0xFF2B2823), radius = gimbalRadius * 0.28f, center = pivot)

            // Rotating arm assembly around pivot
            rotate(degrees = armAngleDeg, pivot = pivot) {
                // Rear counterweight cylinder
                drawRoundRect(
                    color = Color(0xFF595246),
                    topLeft = Offset(pivot.x - gimbalRadius * 0.35f, pivot.y - gimbalRadius * 1.45f),
                    size = Size(gimbalRadius * 0.7f, gimbalRadius * 0.85f)
                )

                // S-curved / angled precision tonearm path from pivot down toward groove
                val elbow = Offset(pivot.x - armLength * 0.06f, pivot.y + armLength * 0.54f)
                val wrist = Offset(pivot.x - armLength * 0.32f, pivot.y + armLength * 0.94f)
                val tip = Offset(pivot.x - armLength * 0.39f, pivot.y + armLength * 1.03f)

                val armPath = Path().apply {
                    moveTo(pivot.x, pivot.y)
                    lineTo(elbow.x, elbow.y)
                    lineTo(wrist.x, wrist.y)
                }

                // Z-height needle-lift shadow separates softly from platter when lifted
                val lift = (1f - cueDropProgress).coerceIn(0f, 1f)
                val shadowOffset = Offset(2.5f + lift * 8.5f, 4f + lift * 10f)
                val shadowPath = Path().apply {
                    moveTo(pivot.x, pivot.y)
                    lineTo(elbow.x + shadowOffset.x * 0.55f, elbow.y + shadowOffset.y * 0.55f)
                    lineTo(wrist.x + shadowOffset.x, wrist.y + shadowOffset.y)
                }
                drawPath(
                    path = shadowPath,
                    color = Color.Black.copy(alpha = 0.24f - lift * 0.08f),
                    style = Stroke(
                        width = 7f + lift * 3f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                // Machined aluminum tube
                drawPath(
                    path = armPath,
                    color = Color(0xFFCFC8BD),
                    style = Stroke(width = 4.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = armPath,
                    color = Color(0xFFF3EFE8),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Headshell cartridge block angled at end of wand (subtly magnifies on cue lift)
                val dx = tip.x - wrist.x
                val dy = tip.y - wrist.y
                val headAngle = atan2(dy, dx) * (180f / PI.toFloat())
                val headScale = 1f + lift * 0.045f
                rotate(degrees = headAngle - 90f, pivot = wrist) {
                    scale(scaleX = headScale, scaleY = headScale, pivot = wrist) {
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.24f),
                            topLeft = Offset(wrist.x - 7f + lift * 5f, wrist.y - 4f + lift * 6f),
                            size = Size(14f, 24f)
                        )
                        drawRoundRect(
                            color = Color(0xFF211E1A),
                            topLeft = Offset(wrist.x - 7f, wrist.y - 4f),
                            size = Size(14f, 24f)
                        )
                        // Finger lift wire
                        drawLine(
                            color = Color(0xFFD1CAC0),
                            start = Offset(wrist.x + 7f, wrist.y + 8f),
                            end = Offset(wrist.x + 15f, wrist.y + 4f),
                            strokeWidth = 2f,
                            cap = StrokeCap.Round
                        )
                        // Signature Terracotta cue indicator dot + active needle-drop glow on cartridge
                        if (cueDropProgress > 0.2f) {
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.26f * cueDropProgress),
                                radius = 7.5f + cueDropProgress * 2f,
                                center = Offset(wrist.x, wrist.y + 11f)
                            )
                        }
                        drawCircle(
                            color = if (isPlaying) primaryColor else primaryColor.copy(alpha = 0.55f),
                            radius = 3.5f,
                            center = Offset(wrist.x, wrist.y + 11f)
                        )
                    }
                }
            }
        }

        // Invisible accessible tap hitbox over the top-right gimbal to toggle playback
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(58.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Toggle playback",
                    onClick = onToggleTonearm
                )
        )
    }
}
