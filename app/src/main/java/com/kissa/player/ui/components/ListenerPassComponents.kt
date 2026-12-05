package com.kissa.player.ui.components

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kissa.player.data.model.ListenerPassTheme
import com.kissa.player.data.model.ListenerProfile
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal object KissaHardwarePalette {
    val BrassFoil = Color(0xFFD1A954)
    val BrassHighlight = Color(0xFFEBD28F)
    val BrassShadow = Color(0xFF8C6B2A)
    val WaxOxblood = Color(0xFF7C2E2B)
    val WaxRim = Color(0xFF541C1A)
    val WaxHighlight = Color(0xFFA84C46)
    val BakeliteBody = Color(0xFF1A1816)
    val BakeliteIvory = Color(0xFFF2ECE0)
    val SignalRed = Color(0xFFC02820)
    val ArchivalCream = Color(0xFFF4EFE4)
    val ArchivalCreamInk = Color(0xFF1F1C18)
    val ArchivalCreamMuted = Color(0xFF5A5246)
    val NightVellum = Color(0xFF1B2325)
    val NightVellumInk = Color(0xFFEDE8DB)
    val NightVellumMuted = Color(0xFFAAB5B6)
}

internal fun ListenerPassTheme.leatherPalette(): Pair<Color, Color> = when (this) {
    ListenerPassTheme.ESPRESSO -> Color(0xFF2B1E18) to Color(0xFF18100C)
    ListenerPassTheme.OXBLOOD -> Color(0xFF42191C) to Color(0xFF230D0F)
    ListenerPassTheme.SLATE -> Color(0xFF16272B) to Color(0xFF0C1618)
    ListenerPassTheme.MOSS -> Color(0xFF172C21) to Color(0xFF0C1912)
}

/**
 * Tactile Bakelite rocker switch with spring-loaded milled actuator and warm jewel status LED.
 */
@Composable
fun KissaBakeliteSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    val colors = LocalKissaColors.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = if (reduceMotion) tween(90) else spring(
            dampingRatio = 0.72f,
            stiffness = 500f
        ),
        label = "bakeliteKnobOffset"
    )
    val slotBg by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceContainerHigh.copy(alpha = 0.65f)
            checked -> if (colors.isDark) Color(0xFF12191B) else Color(0xFF232B2C)
            else -> colors.surfaceContainerHighest
        },
        animationSpec = tween(180),
        label = "bakeliteSlotBg"
    )
    val knobColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.outline.copy(alpha = 0.45f)
            checked -> if (colors.isDark) KissaHardwarePalette.BrassFoil else KissaHardwarePalette.BakeliteIvory
            else -> if (colors.isDark) Color(0xFF566062) else Color(0xFFFAF6EE)
        },
        animationSpec = tween(180),
        label = "bakeliteKnobColor"
    )
    val jewelColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.outline.copy(alpha = 0.25f)
            checked -> if (colors.isDark) KissaHardwarePalette.BrassHighlight else colors.primary
            else -> colors.outline.copy(alpha = 0.35f)
        },
        animationSpec = tween(200),
        label = "bakeliteJewelColor"
    )

    Box(
        modifier = modifier
            .width(48.dp)
            .height(26.dp)
            .kissaTactilePress(enabled = enabled, pressedScale = 0.94f)
            .clip(RoundedCornerShape(7.dp))
            .background(slotBg)
            .border(
                1.dp,
                if (checked && enabled) KissaHardwarePalette.BrassFoil.copy(alpha = 0.55f)
                else colors.outlineVariant.copy(alpha = 0.7f),
                RoundedCornerShape(7.dp)
            )
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
                stateDescription = if (checked) "On" else "Off"
            }
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClickLabel = contentDescription ?: "Toggle hardware switch"
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Subtle recessed center jewel LED visible behind the sliding actuator
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 7.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(jewelColor)
        )
        // Milled Bakelite / Brass actuator block
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.roundToPx(), 0) }
                .size(width = 24.dp, height = 20.dp)
                .shadow(if (enabled) 2.dp else 0.dp, RoundedCornerShape(5.dp))
                .clip(RoundedCornerShape(5.dp))
                .background(knobColor)
                .border(
                    0.8.dp,
                    if (checked) KissaHardwarePalette.BrassShadow.copy(alpha = 0.55f)
                    else colors.outlineVariant.copy(alpha = 0.75f),
                    RoundedCornerShape(5.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Tactile machined center grip bar
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (checked) KissaHardwarePalette.BrassShadow.copy(alpha = 0.75f)
                        else colors.outline.copy(alpha = 0.5f)
                    )
            )
        }
    }
}

/**
 * Tactile stamped studio button / chip shared across hardware panels.
 */
@Composable
fun KissaHardwareChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val resolvedAccent = accentColor ?: colors.primary
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceContainer.copy(alpha = 0.6f)
            active -> resolvedAccent
            else -> colors.surfaceContainer
        },
        animationSpec = tween(180),
        label = "hardwareChipBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> colors.outline
            active -> if (accentColor != null) Color(0xFF1A1610) else colors.onPrimary
            else -> colors.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "hardwareChipFg"
    )
    val borderCol = when {
        active -> resolvedAccent.copy(alpha = 0.75f)
        else -> colors.outlineVariant.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .kissaTactilePress(enabled = enabled, pressedScale = 0.94f)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(0.9.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typo.uiMicro,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Calibrated horizontal studio fader with engraved millimeter tick scale, spring detents,
 * and milled ceramic cap. Tracks finger 1:1 while dragging.
 */
@Composable
fun KissaCalibratedSlider(
    fraction: Float,
    enabled: Boolean,
    accentColor: Color,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tickCount: Int = 16,
    onDragFinished: (() -> Unit)? = null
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
        label = "calibratedSliderPos"
    )
    val displayFraction = if (isDragging) dragFraction else animatedFraction
    val activeColor = if (enabled) accentColor else colors.outline

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val padPx = 10.dp.toPx()
                    val trackPx = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                    val frac = ((offset.x - padPx) / trackPx).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFractionChange(frac)
                    onDragFinished?.invoke()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val padPx = 10.dp.toPx()
                        val trackPx = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                        val frac = ((offset.x - padPx) / trackPx).coerceIn(0f, 1f)
                        dragFraction = frac
                        onFractionChange(frac)
                    },
                    onDragEnd = {
                        isDragging = false
                        onDragFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val padPx = 10.dp.toPx()
                        val trackPx = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                        val frac = ((change.position.x - padPx) / trackPx).coerceIn(0f, 1f)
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
        val cy = size.height / 2f
        val padX = 10.dp.toPx()
        val trackW = (w - padX * 2).coerceAtLeast(1f)
        val steps = tickCount.coerceAtLeast(4)

        for (i in 0..steps) {
            val tx = padX + (i / steps.toFloat()) * trackW
            val th = if (i % 4 == 0) 6.dp.toPx() else 3.dp.toPx()
            drawLine(
                color = colors.outlineVariant.copy(alpha = 0.55f),
                start = Offset(tx, cy - th - 3.dp.toPx()),
                end = Offset(tx, cy - 3.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }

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

/**
 * Compact avatar medallion in ShabekiMasthead top-right cluster, indicating Listener Pass
 * and flashing a SignalRed guest-mode beacon when history logging is paused.
 */
@Composable
fun ListenerPassAvatarButton(
    profile: ListenerProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val (dyeStart, dyeEnd) = remember(profile.passTheme) { profile.passTheme.leatherPalette() }
    val rimColor = if (profile.guestModePauseHistory) {
        colors.hotFlame
    } else {
        KissaHardwarePalette.BrassFoil
    }
    val initial = remember(profile.displayName) {
        profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
    }
    var loadFailed by remember(profile.avatarUri) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(40.dp)
            .kissaTactilePress(pressedScale = 0.92f)
            .clip(RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = if (profile.guestModePauseHistory) {
                    "Open Listener Pass (${profile.displayName}), Guest mode active"
                } else {
                    "Open Listener Pass (${profile.displayName})"
                }
            }
            .clickable(
                role = Role.Button,
                onClickLabel = "Open Listener Pass",
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(31.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(dyeStart, dyeEnd)))
                .border(1.4.dp, rimColor, CircleShape)
                .padding(1.5.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!profile.avatarUri.isNullOrBlank() && !loadFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(profile.avatarUri)
                        .size(120)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initial,
                    style = typo.editorialSubhead.copy(
                        fontFamily = NewsreaderFamily,
                        fontStyle = FontStyle.Italic,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = KissaHardwarePalette.ArchivalCream,
                    maxLines = 1
                )
            }
        }
        if (profile.guestModePauseHistory) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(KissaHardwarePalette.SignalRed)
            )
        }
    }
}

/**
 * Full-grain leather collector press pass card with brass lanyard grommet, scalloped oxblood
 * wax seal (or guest paused stamp), cream archival insert, and diagonal brass foil sheen sweep.
 */
@Composable
fun ListenerPassCard(
    profile: ListenerProfile,
    activeGearName: String,
    outputDeviceType: String,
    listeningSummary: String,
    modifier: Modifier = Modifier,
    previewAvatarOverride: Any? = null,
    hideAvatarPreview: Boolean = false,
    interactive: Boolean = true,
    sheenTriggerKey: Any = Unit,
    onEditPass: (() -> Unit)? = null,
    onToggleGuestMode: ((Boolean) -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()

    val (leatherTop, leatherBottom) = remember(profile.passTheme) { profile.passTheme.leatherPalette() }
    val sheenProgress = remember { Animatable(-0.6f) }
    var tapSweepCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        sheenTriggerKey,
        tapSweepCount,
        profile.passTheme,
        profile.guestModePauseHistory,
        reduceMotion
    ) {
        if (reduceMotion) return@LaunchedEffect
        sheenProgress.snapTo(-0.6f)
        sheenProgress.animateTo(
            targetValue = 1.6f,
            animationSpec = tween(durationMillis = 1150, easing = FastOutSlowInEasing)
        )
        // Calm periodic catch-light on active card
        if (interactive) {
            while (true) {
                delay(8500L)
                sheenProgress.snapTo(-0.6f)
                sheenProgress.animateTo(
                    targetValue = 1.6f,
                    animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val shape = RoundedCornerShape(18.dp)
    val effectiveAvatarModel: Any? = when {
        hideAvatarPreview -> null
        previewAvatarOverride != null -> previewAvatarOverride
        !profile.avatarUri.isNullOrBlank() -> profile.avatarUri
        else -> null
    }
    var avatarFailed by remember(effectiveAvatarModel) { mutableStateOf(false) }

    val archivalBg = if (colors.isDark) KissaHardwarePalette.NightVellum else KissaHardwarePalette.ArchivalCream
    val archivalInk = if (colors.isDark) KissaHardwarePalette.NightVellumInk else KissaHardwarePalette.ArchivalCreamInk
    val archivalMuted = if (colors.isDark) KissaHardwarePalette.NightVellumMuted else KissaHardwarePalette.ArchivalCreamMuted

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (interactive && onEditPass != null) {
                    Modifier.kissaTactilePress(pressedScale = 0.985f, enableHaptic = true)
                } else {
                    Modifier
                }
            )
            .shadow(8.dp, shape, ambientColor = Color.Black.copy(alpha = 0.42f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(leatherTop, leatherBottom)))
            .leatherBindingBackground(
                cornerRadius = 18.dp,
                stitchColor = KissaHardwarePalette.BrassFoil.copy(alpha = 0.95f),
                grainStrength = 1.05f
            )
            .border(1.2.dp, Color.Black.copy(alpha = 0.42f), shape)
            .drawWithContent {
                drawContent()
                val shift = sheenProgress.value
                if (reduceMotion) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                KissaHardwarePalette.BrassHighlight.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.55f, size.height * 0.55f)
                        )
                    )
                } else if (shift > -0.55f && shift < 1.55f) {
                    val w = size.width
                    val h = size.height
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.34f to KissaHardwarePalette.BrassFoil.copy(alpha = 0.13f),
                                0.50f to Color(0xFFFFF8E6).copy(alpha = 0.22f),
                                0.66f to KissaHardwarePalette.BrassFoil.copy(alpha = 0.11f),
                                1.0f to Color.Transparent
                            ),
                            start = Offset(w * shift, 0f),
                            end = Offset(w * (shift + 0.38f), h)
                        )
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                KissaHardwarePalette.BrassHighlight.copy(alpha = 0.72f),
                                Color.Transparent
                            ),
                            start = Offset(w * (shift - 0.04f), 0f),
                            end = Offset(w * (shift + 0.34f), h)
                        ),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                        style = Stroke(width = 1.35.dp.toPx())
                    )
                }
            }
            .then(
                if (interactive && onEditPass != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = "Edit Listener Pass"
                    ) {
                        tapSweepCount++
                        onEditPass()
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row 1: Brass Lanyard Eyelet + Press Pass Header + Wax Seal / Guest Stamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                BrassLanyardGrommet()
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "SHABEKI LISTENING CLUB · PRESS PASS",
                        style = typo.monoMicro.copy(fontSize = 10.5.sp, letterSpacing = 0.7.sp),
                        color = KissaHardwarePalette.BrassHighlight.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "NO. ${profile.passSerial.ifBlank { "SHB-042" }.uppercase()}",
                        style = typo.monoBold.copy(fontSize = 11.sp),
                        color = Color(0xFFD8D0C0).copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (profile.guestModePauseHistory) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { rotationZ = -2.2f }
                        .clip(RoundedCornerShape(6.dp))
                        .background(KissaHardwarePalette.WaxRim.copy(alpha = 0.85f))
                        .border(1.2.dp, KissaHardwarePalette.BrassFoil.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .then(
                            if (interactive && onToggleGuestMode != null) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = "Resume listening history"
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleGuestMode(false)
                                }
                            } else Modifier
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "GUEST · PAUSED",
                        style = typo.monoBold.copy(fontSize = 10.sp, letterSpacing = 0.5.sp),
                        color = KissaHardwarePalette.BrassHighlight
                    )
                }
            } else {
                ScallopedWaxSeal(
                    modifier = Modifier.then(
                        if (interactive && onToggleGuestMode != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = "Enable guest mode"
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleGuestMode(true)
                            }
                        } else Modifier
                    )
                )
            }
        }

        // Row 2: Double-ringed Portrait + Newsreader Display Name + Handle + Motto
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(4.dp, RoundedCornerShape(13.dp))
                    .clip(RoundedCornerShape(13.dp))
                    .background(KissaHardwarePalette.BakeliteBody)
                    .border(1.5.dp, KissaHardwarePalette.BrassFoil, RoundedCornerShape(13.dp))
                    .padding(2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color.Black.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .background(KissaHardwarePalette.WaxOxblood.copy(alpha = 0.90f)),
                contentAlignment = Alignment.Center
            ) {
                if (effectiveAvatarModel != null && !avatarFailed) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(effectiveAvatarModel)
                            .size(220)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Listener portrait",
                        contentScale = ContentScale.Crop,
                        onError = { avatarFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val monogram = remember(profile.displayName) {
                        profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                    }
                    Text(
                        text = monogram,
                        style = typo.crateDisplay.copy(
                            fontFamily = NewsreaderFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = 26.sp
                        ),
                        color = KissaHardwarePalette.ArchivalCream
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val safeName = profile.displayName.trim().ifBlank { "Studio Member" }
                Text(
                    text = stylizeScriptText(safeName, useSerif = true),
                    style = typo.trackHeadline.copy(fontSize = 21.sp, lineHeight = 25.sp)
                        .forScript(safeName, useSerif = true),
                    color = KissaHardwarePalette.ArchivalCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaHandle = listOfNotNull(
                    profile.handle.trim().takeIf { it.isNotBlank() }?.let {
                        if (it.startsWith("@")) it else "@$it"
                    },
                    profile.signatureGear.trim().takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (metaHandle.isNotBlank()) {
                    Text(
                        text = stylizeScriptText(metaHandle),
                        style = typo.monoMicro.copy(fontSize = 11.5.sp).forScript(metaHandle),
                        color = KissaHardwarePalette.BrassHighlight.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val motto = profile.tagline.trim().ifBlank {
                    "Quiet paper desk · Listening & reading in session"
                }
                Text(
                    text = stylizeScriptText(motto, useSerif = true),
                    style = typo.body.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontStyle = FontStyle.Italic
                    ).forScript(motto, useSerif = true),
                    color = Color(0xFFE5DDD0).copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Row 3: Cream Archival Cardstock Spec Insert Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(archivalBg)
                .paperGrainBackground(alpha = 0.055f, forceDarkContrast = colors.isDark)
                .border(1.dp, KissaHardwarePalette.BrassFoil.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                val rigText = activeGearName.ifBlank { outputDeviceType }
                Text(
                    text = "RIG · ${rigText.uppercase()}",
                    style = typo.monoBold.copy(fontSize = 11.sp),
                    color = archivalInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listeningSummary,
                    style = typo.monoMicro.copy(fontSize = 11.sp),
                    color = archivalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (interactive && onEditPass != null) {
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (colors.isDark) KissaHardwarePalette.BrassFoil.copy(alpha = 0.18f)
                            else Color(0xFFE5DEC9)
                        )
                        .border(
                            0.8.dp,
                            KissaHardwarePalette.BrassShadow.copy(alpha = 0.45f),
                            RoundedCornerShape(7.dp)
                        )
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Edit pass"
                        ) { onEditPass() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (colors.isDark) KissaHardwarePalette.BrassHighlight else KissaHardwarePalette.WaxOxblood,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "EDIT PASS",
                        style = typo.monoBold.copy(fontSize = 10.5.sp),
                        color = if (colors.isDark) KissaHardwarePalette.BrassHighlight else KissaHardwarePalette.ArchivalCreamInk
                    )
                }
            }
        }
    }
}

@Composable
private fun BrassLanyardGrommet() {
    Canvas(modifier = Modifier.size(16.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension * 0.46f
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(KissaHardwarePalette.BrassHighlight, KissaHardwarePalette.BrassShadow),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            radius = outerR,
            center = center
        )
        drawCircle(
            color = KissaHardwarePalette.BakeliteBody,
            radius = outerR * 0.52f,
            center = center
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = outerR * 0.52f,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

@Composable
private fun ScallopedWaxSeal(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseR = size.minDimension * 0.43f
            val path = Path()
            val steps = 72
            for (i in 0..steps) {
                val theta = (i / steps.toFloat()) * (2.0 * PI)
                val r = baseR * (1.0f + 0.075f * sin(10.0 * theta).toFloat())
                val x = cx + r * cos(theta).toFloat()
                val y = cy + r * sin(theta).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(
                path = path,
                brush = Brush.radialGradient(
                    colors = listOf(
                        KissaHardwarePalette.WaxHighlight,
                        KissaHardwarePalette.WaxOxblood,
                        KissaHardwarePalette.WaxRim
                    ),
                    center = Offset(cx - baseR * 0.28f, cy - baseR * 0.28f),
                    radius = baseR * 1.45f
                )
            )
            drawPath(
                path = path,
                color = KissaHardwarePalette.WaxRim.copy(alpha = 0.85f),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.26f),
                radius = baseR * 0.68f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = KissaHardwarePalette.BrassFoil.copy(alpha = 0.30f),
                radius = baseR * 0.63f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.7.dp.toPx())
            )
        }
        Text(
            text = "S",
            style = LocalKissaTypography.current.editorialSubhead.copy(
                fontFamily = NewsreaderFamily,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp
            ),
            color = KissaHardwarePalette.BrassHighlight.copy(alpha = 0.92f)
        )
    }
}

/**
 * Full-craft modal bottom sheet editor for Listener Pass identity, portrait photo picker,
 * leather dye theme, and Incognito Guest Mode switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenerPassEditorSheet(
    profile: ListenerProfile,
    pendingAvatarUri: Uri?,
    pendingRemoveAvatar: Boolean,
    activeGearName: String,
    outputDeviceType: String,
    listeningSummary: String,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
    onSave: (updatedProfile: ListenerProfile, pickedAvatarUri: Uri?, removeAvatar: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember(profile.updatedAtMs) { mutableStateOf(profile.displayName) }
    var handle by remember(profile.updatedAtMs) { mutableStateOf(profile.handle) }
    var tagline by remember(profile.updatedAtMs) { mutableStateOf(profile.tagline) }
    var signatureGear by remember(profile.updatedAtMs) { mutableStateOf(profile.signatureGear) }
    var passSerial by remember(profile.updatedAtMs) { mutableStateOf(profile.passSerial) }
    var passTheme by remember(profile.updatedAtMs) { mutableStateOf(profile.passTheme) }
    var guestMode by remember(profile.updatedAtMs) { mutableStateOf(profile.guestModePauseHistory) }

    val draftProfile = remember(
        profile,
        displayName,
        handle,
        tagline,
        signatureGear,
        passSerial,
        passTheme,
        guestMode
    ) {
        profile.copy(
            displayName = displayName.ifBlank { "Studio Member" },
            handle = handle,
            tagline = tagline,
            signatureGear = signatureGear,
            passSerial = passSerial.ifBlank { "SHB-042" },
            passTheme = passTheme,
            guestModePauseHistory = guestMode
        )
    }

    val hasAnyAvatar = !pendingRemoveAvatar && (pendingAvatarUri != null || !profile.avatarUri.isNullOrBlank())

    val isLightSystemBars = !colors.isDark
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLowest,
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = isLightSystemBars,
            isAppearanceLightNavigationBars = isLightSystemBars
        )
    ) {
        val sheetView = LocalView.current
        if (!sheetView.isInEditMode) {
            SideEffect {
                val window = (sheetView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, sheetView)
                controller.isAppearanceLightStatusBars = isLightSystemBars
                controller.isAppearanceLightNavigationBars = isLightSystemBars
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .paperGrainBackground(alpha = 0.045f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "STUDIO CREDENTIALS",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                    Text(
                        text = "Listener Press Pass",
                        style = typo.crateDisplay.copy(fontSize = 24.sp),
                        color = colors.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClickLabel = "Close Listener Pass editor", onClick = onDismiss),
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live Pass Preview
                ListenerPassCard(
                    profile = draftProfile,
                    activeGearName = activeGearName,
                    outputDeviceType = outputDeviceType,
                    listeningSummary = listeningSummary,
                    previewAvatarOverride = pendingAvatarUri,
                    hideAvatarPreview = pendingRemoveAvatar,
                    interactive = false,
                    sheenTriggerKey = Triple(passTheme, guestMode, pendingAvatarUri ?: pendingRemoveAvatar)
                )

                // Portrait Photo Picker Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val previewModel: Any? = when {
                        pendingRemoveAvatar -> null
                        pendingAvatarUri != null -> pendingAvatarUri
                        !profile.avatarUri.isNullOrBlank() -> profile.avatarUri
                        else -> null
                    }
                    var thumbFailed by remember(previewModel) { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KissaHardwarePalette.WaxOxblood.copy(alpha = 0.85f))
                            .border(1.5.dp, KissaHardwarePalette.BrassFoil, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewModel != null && !thumbFailed) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(previewModel)
                                    .size(220)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Pass portrait preview",
                                contentScale = ContentScale.Crop,
                                onError = { thumbFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = KissaHardwarePalette.BrassHighlight,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("PASS PORTRAIT", style = typo.uiMicro, color = colors.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KissaHardwareChip(
                                label = "CHOOSE PHOTO",
                                active = true,
                                onClick = onPickAvatar
                            )
                            if (hasAnyAvatar) {
                                KissaHardwareChip(
                                    label = "CLEAR",
                                    active = false,
                                    onClick = onClearAvatar
                                )
                            }
                        }
                    }
                }

                // Leather Dye Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LEATHER BINDING DYE", style = typo.uiMicro, color = colors.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ListenerPassTheme.entries.forEach { theme ->
                            val selected = theme == passTheme
                            val (swatchStart, _) = theme.leatherPalette()
                            Row(
                                modifier = Modifier
                                    .kissaTactilePress(pressedScale = 0.95f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) colors.primary else colors.surfaceContainer)
                                    .border(
                                        1.dp,
                                        if (selected) KissaHardwarePalette.BrassFoil else colors.outlineVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        passTheme = theme
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchStart)
                                        .border(1.dp, KissaHardwarePalette.BrassFoil.copy(alpha = 0.8f), CircleShape)
                                )
                                Text(
                                    text = theme.label.uppercase(),
                                    style = typo.uiMicro,
                                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Identity Form Fields
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outlineVariant
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text("Display name") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = handle,
                        onValueChange = { handle = it.take(28) },
                        label = { Text("Handle") },
                        placeholder = { Text("@listener") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = passSerial,
                        onValueChange = { passSerial = it.take(12) },
                        label = { Text("Serial") },
                        placeholder = { Text("SHB-042") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = signatureGear,
                    onValueChange = { signatureGear = it.take(48) },
                    label = { Text("Signature headphones / rig") },
                    placeholder = { Text("e.g. Sennheiser HD 650 · USB DAC") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it.take(90) },
                    label = { Text("Listening desk motto") },
                    maxLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Guest Mode ("Incognito Listening Desk")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(
                            1.dp,
                            if (guestMode) colors.hotFlame.copy(alpha = 0.55f) else colors.outlineVariant.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(role = Role.Switch, onClickLabel = "Toggle Guest Mode") {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            guestMode = !guestMode
                        }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Guest Mode · Incognito Listening Desk",
                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = if (guestMode) {
                                "ON · Listening logbook & skip signals are paused"
                            } else {
                                "Pause history & skip learning when lending your headphones"
                            },
                            style = typo.body.copy(fontSize = 12.sp),
                            color = if (guestMode) colors.hotFlame else colors.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    KissaBakeliteSwitch(
                        checked = guestMode,
                        onCheckedChange = { guestMode = it },
                        contentDescription = "Guest Mode pause history"
                    )
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (guestMode) "GUEST · HISTORY PAUSED" else "LOCAL · NEVER UPLOADED",
                    style = typo.monoMicro.copy(fontSize = 11.sp),
                    color = if (guestMode) colors.hotFlame else colors.outline
                )
                Box(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.96f, enableHaptic = true)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primary)
                        .border(1.dp, KissaHardwarePalette.BrassFoil.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClickLabel = "Stamp and save Listener Pass") {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSave(
                                draftProfile.copy(
                                    displayName = displayName.trim().ifBlank { "Studio Member" },
                                    handle = handle.trim(),
                                    tagline = tagline.trim(),
                                    signatureGear = signatureGear.trim(),
                                    passSerial = passSerial.trim().ifBlank { "SHB-042" }.uppercase(),
                                    passTheme = passTheme,
                                    guestModePauseHistory = guestMode
                                ),
                                pendingAvatarUri,
                                pendingRemoveAvatar
                            )
                            onDismiss()
                        }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "STAMP & SAVE PASS",
                        style = typo.uiMicro,
                        color = colors.onPrimary
                    )
                }
            }
        }
    }
}
