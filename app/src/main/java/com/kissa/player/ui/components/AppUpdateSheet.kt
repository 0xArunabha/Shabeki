package com.kissa.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.roundToInt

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
    modifier: Modifier = Modifier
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
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                PaperGrainOverlay(
                    modifier = Modifier.matchParentSize(),
                    alpha = 0.028f
                )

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
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
    val isSpinning = !reduceMotion &&
        (phase == AppUpdatePhase.DOWNLOADING || phase == AppUpdatePhase.CHECKING)

    val spinAngle = if (isSpinning) {
        val transition = rememberInfiniteTransition(label = "editionSealSpin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sealSpinAngle"
        )
        angle
    } else {
        0f
    }

    val ringColor = colors.outlineVariant
    val grooveColor = colors.outlineVariant.copy(alpha = 0.45f)
    val accentColor = if (phase == AppUpdatePhase.ERROR) colors.error else colors.primary
    val trackBg = colors.surfaceContainerHigh

    Box(
        modifier = Modifier.size(64.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = spinAngle }
        ) {
            val strokeThin = 1.25.dp.toPx()
            val radius = size.minDimension / 2f - 2.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                color = ringColor,
                radius = radius,
                center = center,
                style = Stroke(width = strokeThin)
            )
            drawCircle(
                color = grooveColor,
                radius = radius * 0.78f,
                center = center,
                style = Stroke(width = strokeThin)
            )
            drawCircle(
                color = grooveColor,
                radius = radius * 0.62f,
                center = center,
                style = Stroke(width = strokeThin)
            )
        }

        if (phase == AppUpdatePhase.DOWNLOADING) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeProgress = 2.6.dp.toPx()
                val pad = 2.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                drawArc(
                    color = trackBg,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeProgress, cap = StrokeCap.Round)
                )
                val sweep = if (hasKnownTotal) (360f * progressFraction).coerceAtLeast(8f) else 110f
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeProgress, cap = StrokeCap.Round)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (phase == AppUpdatePhase.ERROR) colors.error.copy(alpha = 0.14f)
                    else colors.primaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            val icon = when (phase) {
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
                modifier = Modifier.size(16.dp)
            )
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
    val pulseFraction = if (!hasKnownTotal && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "indeterminateBar")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "barOffset"
        )
        value
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(colors.surfaceContainerHigh)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (hasKnownTotal) {
                val width = (size.width * progressFraction).coerceIn(0f, size.width)
                if (width > 0f) {
                    drawRect(
                        color = colors.primary,
                        topLeft = Offset.Zero,
                        size = Size(width, size.height)
                    )
                }
            } else {
                val segWidth = size.width * 0.34f
                val left = -segWidth + (size.width + segWidth) * pulseFraction
                drawRect(
                    color = colors.primary,
                    topLeft = Offset(left.coerceAtLeast(0f), 0f),
                    size = Size(
                        width = (left + segWidth).coerceAtMost(size.width) - left.coerceAtLeast(0f),
                        height = size.height
                    )
                )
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
