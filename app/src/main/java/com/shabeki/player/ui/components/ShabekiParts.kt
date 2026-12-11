package com.shabeki.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The listening-bar parts: the physical objects that stand in for Material's buttons, switches,
 * sliders, chips and spinners. Colour comes from the materials (ivory, brass, bakelite, lamp
 * light), not from tinted containers, and every part answers a touch the way the object would:
 * keys travel down and spring back, lamps come on fast and fade slowly, switches throw.
 */

/** Material colours for the parts. Night is walnut and bakelite, day is paper and pale brass. */
@Immutable
data class PartColors(
    val keyTop: Color,
    val keyBottom: Color,
    val keySide: Color,
    val keyInk: Color,
    val capTop: Color,
    val capBottom: Color,
    val capSide: Color,
    val capHighlight: Color,
    val capInk: Color,
    val slot: Color,
    val slotEdge: Color,
    val brassHi: Color,
    val brassLo: Color,
    val onBrass: Color,
    val bezel: Color,
    val lensOff: Color,
    val shadow: Color,
    val scrim: Color,
    /** The recess a row of keys is set into. */
    val bedTop: Color,
    val bedBottom: Color,
    /** Walnut by night, pale ash by day, lit along its top edge. */
    val panelTop: Color,
    val panelBottom: Color,
    val panelHighlight: Color,
    /** The shelf ledge a record stands on. */
    val ledge: Color,
    val ledgeHighlight: Color,
    /** A turned bakelite knob, lit from the upper left. */
    val knobLight: Color,
    val knobDark: Color
)

private val NightParts = PartColors(
    keyTop = Color(0xFFFBF5E9),
    keyBottom = Color(0xFFE6DCC8),
    keySide = Color(0xFF8C806C),
    keyInk = Color(0xFF1E1813),
    capTop = Color(0xFF3A3027),
    capBottom = Color(0xFF2A221B),
    capSide = Color(0xFF120E0B),
    capHighlight = Color(0x1FFFECC8),
    capInk = Color(0xFFECE3D2),
    slot = Color(0xFF0C0A08),
    slotEdge = Color(0x0FFFECC8),
    brassHi = Color(0xFFD8B57B),
    brassLo = Color(0xFFA9844C),
    onBrass = Color(0xFF1C150F),
    bezel = Color(0xFF7E6440),
    lensOff = Color(0x61644E32),
    shadow = Color(0x73000000),
    scrim = Color(0x8C060504),
    bedTop = Color(0xFF1C1713),
    bedBottom = Color(0xFF0E0B09),
    panelTop = Color(0xFF1F1914),
    panelBottom = Color(0xFF16110D),
    panelHighlight = Color(0x47C29A5C),
    ledge = Color(0xFF2A2119),
    ledgeHighlight = Color(0xFF4D3E2E),
    knobLight = Color(0xFF5C4B3A),
    knobDark = Color(0xFF211A14)
)

private val DayParts = PartColors(
    keyTop = Color(0xFFFBF5E9),
    keyBottom = Color(0xFFE6DCC8),
    keySide = Color(0xFFA2967F),
    keyInk = Color(0xFF1E1813),
    capTop = Color(0xFFFAF6EE),
    capBottom = Color(0xFFEDE5D7),
    capSide = Color(0xFFB5A892),
    capHighlight = Color(0xE6FFFFFF),
    capInk = Color(0xFF26211C),
    slot = Color(0xFFD2C7B4),
    slotEdge = Color(0xB3FFFFFF),
    brassHi = Color(0xFFD2AE72),
    brassLo = Color(0xFFA5824B),
    onBrass = Color(0xFF1F1A15),
    bezel = Color(0xFF9C7D4C),
    lensOff = Color(0x61644E32),
    shadow = Color(0x52463420),
    scrim = Color(0x5726211C),
    bedTop = Color(0xFFD3C8B6),
    bedBottom = Color(0xFFC3B7A2),
    panelTop = Color(0xFFE9E1D3),
    panelBottom = Color(0xFFDDD3C2),
    panelHighlight = Color(0x598A6833),
    ledge = Color(0xFFD6CAB5),
    ledgeHighlight = Color(0xFFF7F1E6),
    knobLight = Color(0xFFCDBBA0),
    knobDark = Color(0xFF8A7760)
)

/** Lets a screen with its own paper (the book reader) pick night or day parts. */
val LocalPartColors = staticCompositionLocalOf<PartColors?> { null }

fun partColorsFor(dark: Boolean): PartColors = if (dark) NightParts else DayParts

@Composable
@ReadOnlyComposable
fun currentPartColors(): PartColors =
    LocalPartColors.current ?: partColorsFor(LocalShabekiColors.current.isDark)

// Lamps come on quickly and cool off slowly, like a filament.
private val LampOnSpec: AnimationSpec<Float> = tween(durationMillis = 90, easing = LinearOutSlowInEasing)
private val LampOffSpec: AnimationSpec<Float> = tween(durationMillis = 320, easing = FastOutLinearInEasing)

// Keys drop straight down and spring back up with a small overshoot.
private val KeyDownSpec: AnimationSpec<Float> = tween(durationMillis = 70, easing = LinearEasing)
private val KeyReleaseSpec: AnimationSpec<Float> = spring(dampingRatio = 0.42f, stiffness = 1100f)

private val SwitchThrowSpec: AnimationSpec<Float> =
    tween(durationMillis = 160, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
private val TabLiftSpec: AnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 700f)

private val LampSpecular = Color(0x2EFFFFFF)
private val BezelHighlight = Color(0x59FFF0D2)
private val BrassHighlight = Color(0x8CFFF5DC)
private val Knurl = Color(0x3D000000)

/** Animated brightness of a lamp, 0 (off) to 1 (lit). Read it in the draw phase. */
@Composable
fun animateLampLevel(on: Boolean, label: String = "lampLevel"): State<Float> =
    animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = if (on) LampOnSpec else LampOffSpec,
        label = label
    )

/**
 * Draws a pilot lamp: an optional brass bezel, the glow, the lens and its specular dot.
 * [level] is 0 (off) to 1 (lit).
 */
fun DrawScope.drawPilotLamp(
    center: Offset,
    lampRadius: Float,
    level: Float,
    lampOn: Color,
    lampOff: Color,
    bezel: Color? = null,
    bezelRadius: Float = lampRadius * 2.1f
) {
    if (bezel != null) {
        drawCircle(color = bezel, radius = bezelRadius, center = center)
        drawArc(
            color = BezelHighlight,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(center.x - bezelRadius * 0.82f, center.y - bezelRadius * 0.82f),
            size = Size(bezelRadius * 1.64f, bezelRadius * 1.64f),
            style = Stroke(width = bezelRadius * 0.16f, cap = StrokeCap.Round)
        )
        drawCircle(color = Color(0x66000000), radius = lampRadius * 1.3f, center = center)
    }
    if (level > 0.01f) {
        val glowRadius = lampRadius * 3.4f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lampOn.copy(alpha = 0.62f * level), lampOn.copy(alpha = 0f)),
                center = center,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = center
        )
    }
    drawCircle(color = lerp(lampOff, lampOn, level), radius = lampRadius, center = center)
    drawCircle(
        color = LampSpecular.copy(alpha = 0.18f + 0.3f * level),
        radius = lampRadius * 0.34f,
        center = Offset(center.x - lampRadius * 0.3f, center.y - lampRadius * 0.34f)
    )
}

/** A pilot lamp in a brass bezel. */
@Composable
fun PilotLamp(
    on: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 11.dp
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val level = animateLampLevel(on)
    Canvas(modifier = modifier.size(size)) {
        val bezelRadius = this.size.minDimension / 2f
        drawPilotLamp(
            center = center,
            lampRadius = bezelRadius * 0.46f,
            level = level.value,
            lampOn = colors.lamp,
            lampOff = colors.lampOff,
            bezel = parts.bezel,
            bezelRadius = bezelRadius
        )
    }
}

enum class KeyFinish {
    /** Ivory key, for the main action. */
    Ivory,

    /** Bakelite cap at night, paper cap by day, for secondary actions. */
    Cap
}

object KeyDefaults {
    val ContentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)
    val CompactPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
    val MinFaceHeight = 40.dp
    val Depth = 4.dp
}

/**
 * A piano-style key. It sits [depth] proud of its bed, drops when pressed and springs back with a
 * little overshoot. A [latched] key stays partly down (a toggle that is on). A non-null [lamp]
 * adds a lens on the key's face that lights when true.
 */
@Composable
fun ShabekiKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    finish: KeyFinish = KeyFinish.Ivory,
    latched: Boolean = false,
    lamp: Boolean? = null,
    depth: Dp = KeyDefaults.Depth,
    cornerRadius: Dp = 4.dp,
    minFaceHeight: Dp = KeyDefaults.MinFaceHeight,
    contentPadding: PaddingValues = KeyDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = enabled && pressed
    val travel = animateFloatAsState(
        targetValue = when {
            down -> 0.8f
            latched -> 0.6f
            else -> 0f
        },
        animationSpec = if (down || latched) KeyDownSpec else KeyReleaseSpec,
        label = "keyTravel"
    )
    val lensLevel = animateLampLevel(lamp == true, "keyLens")

    val ivory = finish == KeyFinish.Ivory
    val faceTop = if (ivory) parts.keyTop else parts.capTop
    val faceBottom = if (ivory) parts.keyBottom else parts.capBottom
    val side = if (ivory) parts.keySide else parts.capSide
    val ink = if (ivory) parts.keyInk else parts.capInk
    val highlight = if (ivory) Color(0x99FFFFFF) else parts.capHighlight
    val shadow = parts.shadow
    val lampOn = colors.lamp
    val lensOff = parts.lensOff
    val hasLens = lamp != null

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = minFaceHeight + depth)
            .alpha(if (enabled) 1f else 0.45f)
            .drawWithCache {
                val d = depth.toPx()
                val radius = CornerRadius(cornerRadius.toPx())
                val faceHeight = size.height - d
                val faceBrush = Brush.verticalGradient(
                    0f to faceTop,
                    0.72f to faceBottom,
                    startY = 0f,
                    endY = faceHeight
                )
                val hairline = 1.dp.toPx()
                val lensWidth = 16.dp.toPx()
                val lensHeight = 3.5.dp.toPx()
                val lensTop = 5.dp.toPx()
                onDrawBehind {
                    val t = travel.value * d
                    val lift = 1f - travel.value
                    // Contact shadow on the bed; it tightens as the key goes down.
                    drawRoundRect(
                        color = shadow.copy(alpha = shadow.alpha * (0.3f + 0.7f * lift)),
                        topLeft = Offset(-hairline, t + 2f * hairline + 2f * hairline * lift),
                        size = Size(size.width + 2f * hairline, size.height - t),
                        cornerRadius = radius
                    )
                    // The key's side, showing below the face.
                    drawRoundRect(
                        color = side,
                        topLeft = Offset(0f, t + radius.x),
                        size = Size(size.width, size.height - t - radius.x),
                        cornerRadius = radius
                    )
                    translate(top = t) {
                        drawRoundRect(brush = faceBrush, size = Size(size.width, faceHeight), cornerRadius = radius)
                        drawLine(
                            color = highlight,
                            start = Offset(radius.x, hairline * 0.5f),
                            end = Offset(size.width - radius.x, hairline * 0.5f),
                            strokeWidth = hairline
                        )
                        if (hasLens) {
                            val level = lensLevel.value
                            val lensLeft = (size.width - lensWidth) / 2f
                            if (level > 0.01f) {
                                val glowCenter = Offset(size.width / 2f, lensTop + lensHeight / 2f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(lampOn.copy(alpha = 0.55f * level), lampOn.copy(alpha = 0f)),
                                        center = glowCenter,
                                        radius = lensWidth
                                    ),
                                    radius = lensWidth,
                                    center = glowCenter
                                )
                            }
                            drawRoundRect(
                                color = lerp(lensOff, lampOn, level),
                                topLeft = Offset(lensLeft, lensTop),
                                size = Size(lensWidth, lensHeight),
                                cornerRadius = CornerRadius(lensHeight / 2f)
                            )
                        }
                    }
                }
            }
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = role,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onClick()
                }
            )
            .padding(bottom = depth),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides ink,
            LocalTextStyle provides typo.uiLabel.copy(color = ink)
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer { translationY = travel.value * depth.toPx() }
                    .padding(contentPadding)
                    .padding(top = if (hasLens) 6.dp else 0.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/** Set by [PaperDialog] around its confirm action, so a [PrintedButton] there becomes a key. */
val LocalPrintedButtonAsKey = staticCompositionLocalOf { false }

/**
 * A text action printed on the paper: ink, no container and no ripple; it dims while pressed.
 * Inside a [PaperDialog]'s confirm slot it is drawn as a small ivory key instead.
 */
@Composable
fun PrintedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit
) {
    if (LocalPrintedButtonAsKey.current) {
        ShabekiKey(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            depth = 3.dp,
            minFaceHeight = 34.dp,
            contentPadding = KeyDefaults.CompactPadding,
            content = content
        )
        return
    }
    val typo = LocalShabekiTypography.current
    val ink = if (contentColor.isSpecified) contentColor else LocalContentColor.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .graphicsLayer {
                alpha = when {
                    !enabled -> 0.4f
                    pressed -> 0.55f
                    else -> 1f
                }
            }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(
            LocalContentColor provides ink,
            LocalTextStyle provides typo.uiLabel.copy(color = ink)
        ) {
            content()
        }
    }
}

/**
 * A slide switch: a brass thumb thrown along a recessed slot, with a pilot lamp that lights
 * while the switch is on.
 */
@Composable
fun ShabekiSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val haptic = LocalHapticFeedback.current
    val thrown = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = SwitchThrowSpec,
        label = "switchThrow"
    )
    val lampLevel = animateLampLevel(checked, "switchLamp")
    val toggle = if (onCheckedChange != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { on ->
                    haptic.performHapticFeedback(
                        if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                    )
                    onCheckedChange(on)
                }
            )
    } else {
        Modifier
    }
    Canvas(
        modifier = modifier
            .then(toggle)
            .size(width = 62.dp, height = 26.dp)
            .alpha(if (enabled) 1f else 0.45f)
    ) {
        val hairline = 1.dp.toPx()
        // Lamp to the left of the slot.
        drawPilotLamp(
            center = Offset(6.5.dp.toPx(), size.height / 2f),
            lampRadius = 2.6.dp.toPx(),
            level = lampLevel.value,
            lampOn = colors.lamp,
            lampOff = colors.lampOff,
            bezel = parts.bezel,
            bezelRadius = 5.5.dp.toPx()
        )
        // Recessed slot.
        val slotLeft = 18.dp.toPx()
        val slotTop = 2.dp.toPx()
        val slotWidth = size.width - slotLeft
        val slotHeight = size.height - 2f * slotTop
        val slotRadius = CornerRadius(5.dp.toPx())
        drawRoundRect(
            color = parts.slot,
            topLeft = Offset(slotLeft, slotTop),
            size = Size(slotWidth, slotHeight),
            cornerRadius = slotRadius
        )
        drawLine(
            color = Color(0x47000000),
            start = Offset(slotLeft + slotRadius.x, slotTop + hairline),
            end = Offset(size.width - slotRadius.x, slotTop + hairline),
            strokeWidth = 1.5f * hairline
        )
        drawLine(
            color = parts.slotEdge,
            start = Offset(slotLeft + slotRadius.x, slotTop + slotHeight + 0.5f * hairline),
            end = Offset(size.width - slotRadius.x, slotTop + slotHeight + 0.5f * hairline),
            strokeWidth = hairline
        )
        // Brass thumb.
        val inset = 3.dp.toPx()
        val thumbWidth = 22.dp.toPx()
        val thumbHeight = slotHeight - 2f * inset
        val travelPx = slotWidth - 2f * inset - thumbWidth
        val thumbLeft = slotLeft + inset + travelPx * thrown.value
        val thumbTop = slotTop + inset
        val thumbRadius = CornerRadius(3.dp.toPx())
        drawRoundRect(
            color = Color(0x59000000),
            topLeft = Offset(thumbLeft, thumbTop + 1.5f * hairline),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = thumbRadius
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(parts.brassHi, parts.brassLo),
                startY = thumbTop,
                endY = thumbTop + thumbHeight
            ),
            topLeft = Offset(thumbLeft, thumbTop),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = thumbRadius
        )
        drawLine(
            color = BrassHighlight,
            start = Offset(thumbLeft + thumbRadius.x, thumbTop + 0.5f * hairline),
            end = Offset(thumbLeft + thumbWidth - thumbRadius.x, thumbTop + 0.5f * hairline),
            strokeWidth = hairline
        )
        val knurlTop = thumbTop + 3.dp.toPx()
        val knurlBottom = thumbTop + thumbHeight - 3.dp.toPx()
        val thumbCenter = thumbLeft + thumbWidth / 2f
        for (i in -2..2) {
            val x = thumbCenter + i * 2.5.dp.toPx()
            drawLine(Knurl, Offset(x, knurlTop), Offset(x, knurlBottom), strokeWidth = hairline)
        }
    }
}

private val FaderCapWidth = 12.dp

private fun snapToSteps(raw: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val clamped = raw.coerceIn(range.start, range.endInclusive)
    val span = range.endInclusive - range.start
    if (steps <= 0 || span <= 0f) return clamped
    val intervals = steps + 1
    val snapped = (((clamped - range.start) / span) * intervals).roundToInt() / intervals.toFloat()
    return range.start + snapped * span
}

/**
 * A fader: an ivory cap riding a recessed slot, with the run so far inked in. Drop-in for
 * Material's Slider (tap to jump, drag to slide, accessibility progress actions).
 */
@Composable
fun Fader(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    ink: Color = Color.Unspecified,
    parts: PartColors = currentPartColors()
) {
    val fillInk = if (ink.isSpecified) ink else LocalContentColor.current
    val capWidthPx = with(LocalDensity.current) { FaderCapWidth.toPx() }
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)
    val currentSteps by rememberUpdatedState(steps)
    var trackWidth by remember { mutableFloatStateOf(0f) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    val valueAt: (Float) -> Float = remember(capWidthPx) {
        { x ->
            val usable = (trackWidth - capWidthPx).coerceAtLeast(1f)
            val fraction = ((x - capWidthPx / 2f) / usable).coerceIn(0f, 1f)
            val range = currentRange
            snapToSteps(range.start + fraction * (range.endInclusive - range.start), range, currentSteps)
        }
    }
    val draggableState = rememberDraggableState { delta ->
        dragPosition += delta
        currentOnChange(valueAt(dragPosition))
    }
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0f) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f

    Canvas(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { trackWidth = it.width.toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                    range = valueRange,
                    steps = steps
                )
                if (enabled) {
                    setProgress { target ->
                        val next = snapToSteps(target, currentRange, currentSteps)
                        currentOnChange(next)
                        currentOnFinished?.invoke()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(onTap = { offset ->
                        currentOnChange(valueAt(offset.x))
                        currentOnFinished?.invoke()
                    })
                }
            }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = { offset ->
                    dragPosition = offset.x
                    currentOnChange(valueAt(dragPosition))
                },
                onDragStopped = { currentOnFinished?.invoke() }
            )
            .alpha(if (enabled) 1f else 0.45f)
    ) {
        val hairline = 1.dp.toPx()
        val centerY = size.height / 2f
        val left = capWidthPx / 2f
        val right = size.width - capWidthPx / 2f
        val slotHeight = 5.dp.toPx()
        drawRoundRect(
            color = parts.slot,
            topLeft = Offset(left - slotHeight / 2f, centerY - slotHeight / 2f),
            size = Size(right - left + slotHeight, slotHeight),
            cornerRadius = CornerRadius(slotHeight / 2f)
        )
        drawLine(
            color = parts.slotEdge,
            start = Offset(left, centerY + slotHeight / 2f + 0.5f * hairline),
            end = Offset(right, centerY + slotHeight / 2f + 0.5f * hairline),
            strokeWidth = hairline
        )
        if (steps > 0) {
            val tickTop = centerY + slotHeight / 2f + 3.dp.toPx()
            for (i in 0..steps + 1) {
                val x = left + (right - left) * i / (steps + 1).toFloat()
                drawLine(
                    color = fillInk.copy(alpha = 0.35f),
                    start = Offset(x, tickTop),
                    end = Offset(x, tickTop + 3.dp.toPx()),
                    strokeWidth = hairline
                )
            }
        }
        val capX = left + (right - left) * fraction
        drawLine(
            color = fillInk,
            start = Offset(left, centerY),
            end = Offset(capX, centerY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        val capHeight = 22.dp.toPx()
        val capDepth = 2.dp.toPx()
        val capTop = centerY - (capHeight + capDepth) / 2f
        val capLeft = capX - capWidthPx / 2f
        val capRadius = CornerRadius(2.dp.toPx())
        drawRoundRect(
            color = parts.shadow,
            topLeft = Offset(capLeft + 0.5f * hairline, capTop + 2f * hairline),
            size = Size(capWidthPx - hairline, capHeight + capDepth),
            cornerRadius = capRadius
        )
        drawRoundRect(
            color = parts.keySide,
            topLeft = Offset(capLeft, capTop + capDepth),
            size = Size(capWidthPx, capHeight),
            cornerRadius = capRadius
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(parts.keyTop, parts.keyBottom),
                startY = capTop,
                endY = capTop + capHeight
            ),
            topLeft = Offset(capLeft, capTop),
            size = Size(capWidthPx, capHeight),
            cornerRadius = capRadius
        )
        drawLine(
            color = parts.keyInk.copy(alpha = 0.75f),
            start = Offset(capX, capTop + 5.dp.toPx()),
            end = Offset(capX, capTop + capHeight - 5.dp.toPx()),
            strokeWidth = 1.4.dp.toPx()
        )
    }
}

/** Height of a row of [DividerTab]s; the selected tab stands this tall. */
val DividerTabRowHeight = 40.dp
private val DividerTabRestHeight = 32.dp
private val DividerTabSlant = 7.dp

/**
 * A crate divider tab. Tabs stand on a shared rule ([dividerTabsRule]); the chosen one rises to
 * full height and is printed in ink.
 */
@Composable
fun DividerTab(
    label: AnnotatedString,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalShabekiTypography.current.uiLabel
) {
    val colors = LocalShabekiColors.current
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lift = animateFloatAsState(
        targetValue = when {
            selected -> 1f
            pressed -> 0.45f
            else -> 0f
        },
        animationSpec = TabLiftSpec,
        label = "tabLift"
    )
    val background by animateColorAsState(
        targetValue = if (selected) colors.onSurface else colors.surfaceContainerHigh,
        animationSpec = tween(160),
        label = "tabBackground"
    )
    val ink by animateColorAsState(
        targetValue = if (selected) colors.surface else colors.onSurfaceVariant,
        animationSpec = tween(160),
        label = "tabInk"
    )
    val edge = if (colors.isDark) Color(0x0FFFECC8) else Color(0x80FFFFFF)
    val path = remember { Path() }
    Box(
        modifier = modifier
            .height(DividerTabRowHeight)
            .drawBehind {
                val tabHeight = mix(DividerTabRestHeight.toPx(), size.height, lift.value)
                val top = size.height - tabHeight
                val slant = DividerTabSlant.toPx()
                path.reset()
                path.moveTo(slant, top)
                path.lineTo(size.width - slant, top)
                path.lineTo(size.width, size.height)
                path.lineTo(0f, size.height)
                path.close()
                drawPath(path, background)
                drawLine(
                    color = edge,
                    start = Offset(slant, top + 0.5.dp.toPx()),
                    end = Offset(size.width - slant, top + 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onClick()
                }
            )
            .semantics { this.selected = selected }
            .padding(horizontal = DividerTabSlant + 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = textStyle.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = ink,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val rowHeight = DividerTabRowHeight.toPx()
                val tabHeight = mix(DividerTabRestHeight.toPx(), rowHeight, lift.value)
                translationY = (rowHeight - tabHeight) / 2f
            }
        )
    }
}

/** The shelf rule that a row of [DividerTab]s stands on. */
fun Modifier.dividerTabsRule(color: Color): Modifier = drawBehind {
    val hairline = 1.dp.toPx()
    drawLine(
        color = color,
        start = Offset(0f, size.height - hairline / 2f),
        end = Offset(size.width, size.height - hairline / 2f),
        strokeWidth = hairline
    )
}

/**
 * A small tape reel that turns while something loads. Drop-in for Material's indeterminate
 * CircularProgressIndicator.
 */
@Composable
fun ShabekiBusy(
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    strokeWidth: Dp = 2.dp
) {
    // Out of sight (a screen not showing, or a parked Now Playing) the reel stands still.
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    val turn: State<Float> = if (parked) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "busyReel").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 1500, easing = LinearEasing)),
            label = "busyTurn"
        )
    }
    Canvas(modifier = modifier.progressSemantics().size(40.dp)) {
        val stroke = strokeWidth.toPx().coerceAtMost(size.minDimension / 6f)
        val rimRadius = size.minDimension / 2f - stroke / 2f
        drawCircle(
            color = color.copy(alpha = color.alpha * 0.35f),
            radius = rimRadius,
            style = Stroke(width = stroke)
        )
        rotate(turn.value) {
            val hubRadius = rimRadius * 0.28f
            drawCircle(color = color, radius = hubRadius, style = Stroke(width = stroke))
            for (i in 0 until 3) {
                val angle = Math.toRadians(i * 120.0 - 90.0)
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                drawLine(
                    color = color,
                    start = Offset(center.x + dx * hubRadius, center.y + dy * hubRadius),
                    end = Offset(center.x + dx * rimRadius * 0.78f, center.y + dy * rimRadius * 0.78f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
            drawArc(
                color = color,
                startAngle = -30f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(center.x - rimRadius, center.y - rimRadius),
                size = Size(rimRadius * 2f, rimRadius * 2f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

/** A printed progress line. Drop-in for Material's determinate LinearProgressIndicator. */
@Composable
fun PrintedProgressLine(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    trackColor: Color = color.copy(alpha = 0.2f)
) {
    val current = progress().coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .progressSemantics(current)
            .fillMaxWidth()
            .height(3.dp)
    ) {
        val centerY = size.height / 2f
        drawLine(
            color = trackColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = color,
            start = Offset(0f, centerY),
            end = Offset(size.width * progress().coerceIn(0f, 1f), centerY),
            strokeWidth = size.height
        )
    }
}

object LedgerFieldDefaults {
    /** Write-in line colours: no container, an ink rule that darkens while focused. */
    @Composable
    fun colors(): TextFieldColors {
        val colors = LocalShabekiColors.current
        return TextFieldDefaults.colors(
            focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            cursorColor = colors.onSurface,
            focusedIndicatorColor = colors.onSurface,
            unfocusedIndicatorColor = colors.outline,
            focusedLabelColor = colors.onSurface,
            unfocusedLabelColor = colors.onSurfaceVariant,
            focusedPlaceholderColor = colors.onSurfaceVariant,
            unfocusedPlaceholderColor = colors.onSurfaceVariant,
            focusedTrailingIconColor = colors.onSurfaceVariant,
            unfocusedTrailingIconColor = colors.onSurfaceVariant
        )
    }
}

/**
 * A write-in line on the paper: the label sits above, the text is written on a ruled line.
 * Drop-in for Material's OutlinedTextField.
 */
@Composable
fun LedgerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalShabekiTypography.current.body,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    colors: TextFieldColors = LedgerFieldDefaults.colors()
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = RectangleShape,
        colors = colors
    )
}

private fun mix(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction
