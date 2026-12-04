package com.kissa.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.source.AppUpdateManager
import com.kissa.player.data.source.AppUpdatePhase
import com.kissa.player.data.source.AppUpdateUiState
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Warm, paper-and-vinyl bottom sheet for checking, downloading, and installing
 * a newer edition of Shabeki without leaving the app.
 */
@Composable
fun AppUpdateOverlay(
    state: AppUpdateUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: (snoozeThisVersion: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onOpenInBrowser: () -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val reduceMotion = rememberReduceMotion()

    BackHandler(enabled = state.isSheetVisible) {
        onDismiss(false)
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = state.isSheetVisible,
            enter = fadeIn(tween(if (reduceMotion) 100 else 220)),
            exit = fadeOut(tween(if (reduceMotion) 100 else 180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.44f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onDismiss(false) }
                    )
            )
        }

        AnimatedVisibility(
            visible = state.isSheetVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (reduceMotion) {
                fadeIn(tween(120))
            } else {
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f)
                ) { it } + fadeIn(tween(220))
            },
            exit = if (reduceMotion) {
                fadeOut(tween(100))
            } else {
                slideOutVertically(tween(220)) { it } + fadeOut(tween(180))
            }
        ) {
            val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clip(sheetShape)
                    .background(colors.surfaceContainerLowest)
                    .paperGrainBackground(alpha = 0.055f)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp)
                        .padding(top = 12.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top handle + quiet close button
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(colors.outlineVariant.copy(alpha = 0.7f))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainer.copy(alpha = 0.75f))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Close update panel"
                                ) { onDismiss(false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val rawFraction = if (state.totalBytes > 0L) {
                        (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val smoothFraction by animateFloatAsState(
                        targetValue = rawFraction,
                        animationSpec = tween(durationMillis = 180),
                        label = "updateDownloadProgress"
                    )

                    EditionSealEmblem(
                        phase = state.phase,
                        progressFraction = smoothFraction,
                        hasKnownTotal = state.totalBytes > 0L,
                        reduceMotion = reduceMotion
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = phaseEyebrow(state.phase),
                        style = typo.uiMicro,
                        color = if (state.phase == AppUpdatePhase.ERROR) colors.error else colors.primary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = phaseHeadline(state.phase),
                        style = typo.trackHeadline.copy(fontSize = 25.sp, lineHeight = 31.sp),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Clean version badge strip
                    val release = state.release
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "v${state.currentVersion}",
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant
                        )
                        if (release != null && state.phase != AppUpdatePhase.UP_TO_DATE) {
                            Text(
                                text = "→",
                                style = typo.monoMicro,
                                color = colors.outline
                            )
                            Text(
                                text = "v${release.versionName}",
                                style = typo.monoBold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            val sizeLabel = AppUpdateManager.formatMegabytes(
                                state.totalBytes.takeIf { it > 0L } ?: release.sizeBytes
                            )
                            if (sizeLabel.isNotBlank()) {
                                Text(
                                    text = "· $sizeLabel",
                                    style = typo.monoMicro,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Release notes card when an edition is present
                    if (release != null &&
                        state.phase != AppUpdatePhase.UP_TO_DATE &&
                        state.phase != AppUpdatePhase.CHECKING
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainerLow)
                                .paperGrainBackground(alpha = 0.045f)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "WHAT'S NEW",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
                            KissaLedgerDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 175.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = release.notes,
                                    style = typo.body.copy(fontSize = 14.sp, lineHeight = 21.sp),
                                    color = colors.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    AnimatedContent(
                        targetState = state.phase,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "updatePhaseActions"
                    ) { phase ->
                        when (phase) {
                            AppUpdatePhase.CHECKING -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.primary
                                        )
                                        Text(
                                            text = "Checking quietly…",
                                            style = typo.body,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            AppUpdatePhase.UP_TO_DATE -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Everything here is already on the latest pressing.",
                                        style = typo.body,
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    PrimaryUpdateButton(
                                        label = "Done",
                                        onClick = { onDismiss(false) }
                                    )
                                }
                            }

                            AppUpdatePhase.AVAILABLE -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PrimaryUpdateButton(
                                        label = "Update Shabeki",
                                        onClick = onStartDownload
                                    )
                                    QuietSecondaryAction(
                                        label = "Not now",
                                        onClick = { onDismiss(true) }
                                    )
                                }
                            }

                            AppUpdatePhase.DOWNLOADING -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    VintageDownloadBar(
                                        progressFraction = smoothFraction,
                                        hasKnownTotal = state.totalBytes > 0L,
                                        reduceMotion = reduceMotion
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val downloadedText = AppUpdateManager.formatMegabytes(state.downloadedBytes)
                                        val totalText = AppUpdateManager.formatMegabytes(state.totalBytes)
                                        val progressLabel = when {
                                            downloadedText.isNotBlank() && totalText.isNotBlank() ->
                                                "$downloadedText of $totalText"
                                            downloadedText.isNotBlank() ->
                                                "Downloaded $downloadedText"
                                            else -> "Starting download…"
                                        }
                                        Text(
                                            text = progressLabel,
                                            style = typo.monoMicro,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (state.totalBytes > 0L) {
                                            Text(
                                                text = "${(smoothFraction * 100f).roundToInt()}%",
                                                style = typo.monoBold,
                                                color = colors.primary
                                            )
                                        }
                                    }
                                    QuietSecondaryAction(
                                        label = "Cancel",
                                        onClick = onCancelDownload
                                    )
                                }
                            }

                            AppUpdatePhase.READY_TO_INSTALL -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PrimaryUpdateButton(
                                        label = "Install Now",
                                        onClick = onInstallNow
                                    )
                                    QuietSecondaryAction(
                                        label = "Later",
                                        onClick = { onDismiss(false) }
                                    )
                                }
                            }

                            AppUpdatePhase.PERMISSION_REQUIRED -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Turn on \"Allow from this source\" once on the next screen, then press Back to install.",
                                        style = typo.body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    PrimaryUpdateButton(
                                        label = "Allow & Install",
                                        onClick = onInstallNow
                                    )
                                    QuietSecondaryAction(
                                        label = "Later",
                                        onClick = { onDismiss(false) }
                                    )
                                }
                            }

                            AppUpdatePhase.ERROR -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = state.errorMessage
                                            ?: "Couldn't finish right now. Please try again in a moment.",
                                        style = typo.body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                        color = colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    PrimaryUpdateButton(
                                        label = "Try Again",
                                        onClick = onRetry
                                    )
                                    QuietSecondaryAction(
                                        label = "Download in Browser",
                                        onClick = onOpenInBrowser
                                    )
                                    QuietSecondaryAction(
                                        label = "Close",
                                        onClick = { onDismiss(false) }
                                    )
                                }
                            }

                            AppUpdatePhase.IDLE -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditionSealEmblem(
    phase: AppUpdatePhase,
    progressFraction: Float,
    hasKnownTotal: Boolean,
    reduceMotion: Boolean
) {
    val colors = LocalKissaColors.current
    val isDownloading = phase == AppUpdatePhase.DOWNLOADING
    val isChecking = phase == AppUpdatePhase.CHECKING
    val isDone = phase == AppUpdatePhase.READY_TO_INSTALL || phase == AppUpdatePhase.UP_TO_DATE
    val isSpinning = !reduceMotion && (isDownloading || isChecking)

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "updateSealProgress"
    )

    val targetArmAngle = when {
        isDownloading -> -2f + 17f * (if (hasKnownTotal) animatedProgress else 0.35f)
        isChecking -> -2f
        else -> -16f
    }
    val armAngle by animateFloatAsState(
        targetValue = targetArmAngle,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "updateTonearmAngle"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "editionLatheTransition")
    val spinAngle = if (isSpinning) {
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isDownloading) 3200 else 5000,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "latheSpinAngle"
        )
        angle
    } else {
        0f
    }

    val indeterminateSweepAngle = if (isDownloading && !hasKnownTotal && !reduceMotion) {
        val angle by infiniteTransition.animateFloat(
            initialValue = -90f,
            targetValue = 270f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "indeterminateSweepAngle"
        )
        angle
    } else {
        -90f
    }

    val doneHaloPulse = if (isDone && !reduceMotion) {
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "doneHaloPulse"
        )
        pulse
    } else {
        0.35f
    }

    val arrowBobOffset = if (isDownloading && !reduceMotion) {
        val bob by infiniteTransition.animateFloat(
            initialValue = -1.6f,
            targetValue = 1.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "downloadArrowBob"
        )
        bob
    } else {
        0f
    }

    val accentColor = if (phase == AppUpdatePhase.ERROR) colors.error else colors.primary
    val vinylBody = Color(0xFF141918)
    val rimColor = colors.outlineVariant
    val strobeDotColor = accentColor.copy(alpha = if (isSpinning) 0.55f else 0.24f)
    val trackBg = colors.surfaceContainerHigh

    Box(
        modifier = Modifier.size(88.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val platterRadius = size.minDimension * 0.40f
            val bezelRadius = platterRadius * 1.13f

            // Completion breathing halo around the seal
            if (isDone) {
                drawCircle(
                    color = accentColor.copy(alpha = doneHaloPulse * 0.28f),
                    radius = platterRadius * 1.17f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Brushed turntable plinth bezel
            drawCircle(
                color = rimColor.copy(alpha = 0.35f),
                radius = bezelRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Rotating vinyl disc + strobe dots + dual satin reflections
            rotate(degrees = spinAngle, pivot = center) {
                // 24 turntable strobe dots around outer bezel
                val dotRadius = 1.1.dp.toPx()
                val strobeOrbit = platterRadius * 1.075f
                for (i in 0 until 24) {
                    val rad = (i * 15.0) * PI / 180.0
                    val dx = center.x + cos(rad).toFloat() * strobeOrbit
                    val dy = center.y + sin(rad).toFloat() * strobeOrbit
                    drawCircle(
                        color = if (i % 3 == 0) strobeDotColor else rimColor.copy(alpha = 0.25f),
                        radius = dotRadius,
                        center = Offset(dx, dy)
                    )
                }

                // Vinyl pressing disc body
                drawCircle(
                    color = vinylBody,
                    radius = platterRadius,
                    center = center
                )

                // Satin conical vinyl sheen
                drawCircle(
                    brush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.12f to Color.White.copy(alpha = 0.14f),
                        0.24f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.62f to Color.White.copy(alpha = 0.12f),
                        0.74f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center
                    ),
                    radius = platterRadius * 0.96f,
                    center = center
                )

                // Micro pressing grooves & eccentric index marker so rotation reads clearly
                val grooveStroke = 0.8.dp.toPx()
                for (scale in listOf(0.92f, 0.80f, 0.68f, 0.56f)) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = platterRadius * scale,
                        center = center,
                        style = Stroke(width = grooveStroke)
                    )
                }
                drawCircle(
                    color = accentColor.copy(alpha = 0.72f),
                    radius = 1.6.dp.toPx(),
                    center = Offset(center.x + platterRadius * 0.76f, center.y)
                )
            }

            // Outer lathe progress track & radiant leading stylus bead
            if (isDownloading || isChecking) {
                val trackRadius = platterRadius * 1.01f
                val arcSize = Size(trackRadius * 2f, trackRadius * 2f)
                val arcTopLeft = Offset(center.x - trackRadius, center.y - trackRadius)
                val arcStroke = 2.6.dp.toPx()

                drawArc(
                    color = trackBg.copy(alpha = 0.75f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                )

                val sweep = if (isDownloading && hasKnownTotal) {
                    (360f * animatedProgress).coerceAtLeast(10f)
                } else {
                    95f
                }
                val startDeg = if (isDownloading && hasKnownTotal) -90f else indeterminateSweepAngle
                drawArc(
                    color = accentColor,
                    startAngle = startDeg,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                )

                val tipRad = ((startDeg + sweep) * PI / 180.0)
                val tipOffset = Offset(
                    x = center.x + cos(tipRad).toFloat() * trackRadius,
                    y = center.y + sin(tipRad).toFloat() * trackRadius
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.30f),
                    radius = 4.6.dp.toPx(),
                    center = tipOffset
                )
                drawCircle(
                    color = accentColor,
                    radius = 2.2.dp.toPx(),
                    center = tipOffset
                )
            }

            // Articulated turntable tonearm mounted on upper-right bezel
            val pivot = Offset(size.width * 0.87f, size.height * 0.16f)
            val armLength = 29.dp.toPx()
            val armBaseColor = Color(0xFFD6CEC2)
            rotate(degrees = armAngle, pivot = pivot) {
                val elbow = Offset(pivot.x, pivot.y + armLength * 0.82f)
                val stylusTip = Offset(pivot.x - 4.5.dp.toPx(), pivot.y + armLength)

                // Main tonearm wand
                drawLine(
                    color = armBaseColor,
                    start = pivot,
                    end = elbow,
                    strokeWidth = 2.1.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Counterweight stub behind pivot
                drawLine(
                    color = rimColor,
                    start = Offset(pivot.x, pivot.y - 5.dp.toPx()),
                    end = pivot,
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Headshell cartridge angled into groove
                drawLine(
                    color = if (isDownloading || isChecking) accentColor else armBaseColor,
                    start = elbow,
                    end = stylusTip,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Jewel cartridge tip
                drawCircle(
                    color = if (isDownloading || isChecking) accentColor else Color.White.copy(alpha = 0.7f),
                    radius = 1.9.dp.toPx(),
                    center = stylusTip
                )
            }
            // Pivot bearing cap
            drawCircle(
                color = armBaseColor,
                radius = 4.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = vinylBody,
                radius = 1.7.dp.toPx(),
                center = pivot
            )
        }

        // Pressed center record label with spring icon transitions
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (phase == AppUpdatePhase.ERROR) colors.error.copy(alpha = 0.18f)
                    else colors.primaryContainer
                )
                .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.78f))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.85f))
                },
                label = "editionCenterIcon"
            ) { currentPhase ->
                val icon = when (currentPhase) {
                    AppUpdatePhase.READY_TO_INSTALL,
                    AppUpdatePhase.UP_TO_DATE -> Icons.Rounded.Check
                    AppUpdatePhase.DOWNLOADING -> Icons.Rounded.ArrowDownward
                    AppUpdatePhase.ERROR -> Icons.Rounded.Refresh
                    else -> Icons.Outlined.Album
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer {
                            translationY = if (currentPhase == AppUpdatePhase.DOWNLOADING) arrowBobOffset else 0f
                        }
                )
            }
        }
    }
}

@Composable
private fun VintageDownloadBar(
    progressFraction: Float,
    hasKnownTotal: Boolean,
    reduceMotion: Boolean
) {
    val colors = LocalKissaColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "vintageDownloadBarProgress"
    )

    val shimmerTransition = rememberInfiniteTransition(label = "downloadBarSweepTransition")
    val shimmerFraction = if (!reduceMotion) {
        val value by shimmerTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "barSweep"
        )
        value
    } else {
        0f
    }

    val tickColor = colors.outlineVariant.copy(alpha = 0.45f)
    val trackBg = colors.surfaceContainerHigh
    val fillPrimary = colors.primary
    val fillHighlight = colors.primary.copy(alpha = 0.72f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(trackBg)
            .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(99.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle 10-tick millimeter gauge notches across channel
            val tickWidth = 0.8.dp.toPx()
            for (i in 1..9) {
                val x = size.width * (i / 10f)
                drawLine(
                    color = tickColor,
                    start = Offset(x, size.height * 0.25f),
                    end = Offset(x, size.height * 0.75f),
                    strokeWidth = tickWidth
                )
            }

            if (hasKnownTotal) {
                val width = (size.width * animatedProgress).coerceIn(0f, size.width)
                if (width > 0f) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(fillHighlight, fillPrimary),
                            startX = 0f,
                            endX = width
                        ),
                        topLeft = Offset.Zero,
                        size = Size(width, size.height),
                        cornerRadius = corner
                    )

                    if (!reduceMotion && width > 24.dp.toPx()) {
                        val sheenSpan = 28.dp.toPx()
                        val sheenStart = ((width + sheenSpan) * shimmerFraction - sheenSpan)
                            .coerceIn(0f, (width - 8.dp.toPx()).coerceAtLeast(0f))
                        val sheenEnd = (sheenStart + sheenSpan).coerceAtMost(width)
                        if (sheenEnd > sheenStart) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.34f),
                                        Color.Transparent
                                    ),
                                    startX = sheenStart,
                                    endX = sheenEnd
                                ),
                                topLeft = Offset(sheenStart, 0f),
                                size = Size(sheenEnd - sheenStart, size.height),
                                cornerRadius = corner
                            )
                        }
                    }

                    // Bright needle-tip dot at the leading edge
                    val tipX = (width - size.height * 0.5f).coerceAtLeast(size.height * 0.5f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.75f),
                        radius = size.height * 0.24f,
                        center = Offset(tipX, size.height / 2f)
                    )
                }
            } else {
                val segWidth = size.width * 0.34f
                val left = -segWidth + (size.width + segWidth) * shimmerFraction
                val clippedLeft = left.coerceAtLeast(0f)
                val clippedWidth = ((left + segWidth).coerceAtMost(size.width) - clippedLeft).coerceAtLeast(0f)
                if (clippedWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(fillHighlight, fillPrimary),
                            startX = clippedLeft,
                            endX = clippedLeft + clippedWidth
                        ),
                        topLeft = Offset(clippedLeft, 0f),
                        size = Size(clippedWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryUpdateButton(
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .kissaTactilePress(pressedScale = 0.97f, enableHaptic = true)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.primary)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            color = colors.onPrimary
        )
    }
}

@Composable
private fun QuietSecondaryAction(
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = colors.onSurfaceVariant
        )
    }
}

private fun phaseEyebrow(phase: AppUpdatePhase): String = when (phase) {
    AppUpdatePhase.IDLE -> "EDITION"
    AppUpdatePhase.CHECKING -> "CHECKING"
    AppUpdatePhase.UP_TO_DATE -> "UP TO DATE"
    AppUpdatePhase.AVAILABLE -> "NEW EDITION"
    AppUpdatePhase.DOWNLOADING -> "GETTING UPDATE"
    AppUpdatePhase.READY_TO_INSTALL -> "READY TO INSTALL"
    AppUpdatePhase.PERMISSION_REQUIRED -> "ONE QUICK STEP"
    AppUpdatePhase.ERROR -> "TRY AGAIN"
}

private fun phaseHeadline(phase: AppUpdatePhase): String = when (phase) {
    AppUpdatePhase.IDLE -> "Shabeki"
    AppUpdatePhase.CHECKING -> "Checking for a newer edition"
    AppUpdatePhase.UP_TO_DATE -> "You’re on the latest edition"
    AppUpdatePhase.AVAILABLE -> "A fresh pressing of Shabeki"
    AppUpdatePhase.DOWNLOADING -> "Bringing in the new edition"
    AppUpdatePhase.READY_TO_INSTALL -> "Ready to install"
    AppUpdatePhase.PERMISSION_REQUIRED -> "Allow installs from Shabeki"
    AppUpdatePhase.ERROR -> "Couldn’t finish right now"
}
