package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun ShabekiRoom.displayTitle(): String = when (this) {
    ShabekiRoom.MUSIC -> "Listening room"
    ShabekiRoom.DOSTOY -> "Reading room"
}

/**
 * Continuous, 1:1 finger-tracked collapse coordinator synchronizing ShabekiMasthead's
 * room-switch pill and Library (CrateScreen) headers without per-frame recomposition.
 */
@Stable
class TopChromeCollapseState internal constructor(
    private val scope: CoroutineScope,
    private val openThresholdPx: Float,
    private val closeThresholdPx: Float
) {
    var maxMastheadSwitchPx by mutableIntStateOf(0)
    var maxCrateHeightPx by mutableIntStateOf(0)
    var canContentScroll by mutableStateOf(false)

    var offsetPx by mutableFloatStateOf(0f)
        private set

    private var settleJob: Job? = null
    private var lastDragDir = 0 // +1 collapsing, -1 expanding

    val maxTotalInt: Int
        get() = (maxMastheadSwitchPx + maxCrateHeightPx).coerceAtLeast(0)

    val maxTotalPx: Float
        get() = maxTotalInt.toFloat()

    val totalCollapsedInt: Int
        get() = offsetPx.roundToInt().coerceIn(0, maxTotalInt)

    val mastheadCollapsedInt: Int
        get() {
            val maxM = maxMastheadSwitchPx
            val maxTotal = maxTotalInt
            if (maxM <= 0 || maxTotal <= 0) return 0
            return ((totalCollapsedInt.toFloat() * maxM) / maxTotal.toFloat())
                .roundToInt()
                .coerceIn(0, maxM)
        }

    val crateCollapsedInt: Int
        get() = (totalCollapsedInt - mastheadCollapsedInt).coerceIn(0, maxCrateHeightPx.coerceAtLeast(0))

    val mastheadSwitchFraction: Float
        get() {
            val maxM = maxMastheadSwitchPx.toFloat()
            return if (maxM <= 0f) 0f else (mastheadCollapsedInt / maxM).coerceIn(0f, 1f)
        }

    val crateCollapseFraction: Float
        get() {
            val maxC = maxCrateHeightPx.toFloat()
            return if (maxC <= 0f) 0f else (crateCollapsedInt / maxC).coerceIn(0f, 1f)
        }

    val totalCollapseFraction: Float
        get() {
            val maxT = maxTotalPx
            return if (maxT <= 0f) 0f else (offsetPx / maxT).coerceIn(0f, 1f)
        }

    fun clampToBounds() {
        val maxT = maxTotalPx
        if (offsetPx > maxT) {
            offsetPx = maxT
        }
    }

    fun expandSmoothly() {
        lastDragDir = 0
        animateToOffset(0f)
    }

    private fun animateToOffset(targetPx: Float) {
        val maxT = maxTotalPx
        val clamped = targetPx.coerceIn(0f, maxT)
        settleJob?.cancel()
        val start = offsetPx.coerceIn(0f, maxT)
        if (abs(start - clamped) < 0.5f) {
            offsetPx = clamped
            return
        }
        settleJob = scope.launch {
            val anim = Animatable(start)
            anim.animateTo(
                targetValue = clamped,
                animationSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = 340f
                )
            ) {
                offsetPx = value.coerceIn(0f, maxTotalPx)
            }
        }
    }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val maxT = maxTotalPx
            if (maxT <= 1f) return Offset.Zero

            val dy = available.y
            if (abs(dy) < 0.05f) return Offset.Zero

            settleJob?.cancel()

            if (dy < 0f) {
                if (!canContentScroll && offsetPx <= 0.5f) return Offset.Zero
                val old = offsetPx.coerceIn(0f, maxT)
                val next = (old - dy).coerceIn(0f, maxT)
                val delta = next - old
                if (delta > 0f) {
                    lastDragDir = 1
                    offsetPx = next
                    return Offset(0f, -delta)
                }
            } else if (dy > 0f && offsetPx > 0f) {
                val old = offsetPx.coerceIn(0f, maxT)
                val next = (old - dy).coerceIn(0f, maxT)
                val delta = old - next
                if (delta > 0f) {
                    lastDragDir = -1
                    offsetPx = next
                    return Offset(0f, delta)
                }
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val maxT = maxTotalPx
            if (maxT <= 1f) return Velocity.Zero
            val cur = offsetPx
            if (cur <= 0.5f) {
                offsetPx = 0f
                return Velocity.Zero
            }
            if (cur >= maxT - 0.5f) {
                offsetPx = maxT
                return Velocity.Zero
            }

            val vy = available.y
            val target = when {
                vy < -280f -> maxT
                vy > 280f -> 0f
                lastDragDir < 0 -> {
                    val expandedBy = maxT - cur
                    if (expandedBy >= minOf(openThresholdPx, maxT * 0.28f)) 0f else maxT
                }
                else -> {
                    if (cur >= minOf(closeThresholdPx, maxT * 0.25f)) maxT else 0f
                }
            }
            animateToOffset(target)
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberTopChromeCollapseState(): TopChromeCollapseState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val openPx = with(density) { 44.dp.toPx() }
    val closePx = with(density) { 36.dp.toPx() }
    return remember(scope, openPx, closePx) {
        TopChromeCollapseState(
            scope = scope,
            openThresholdPx = openPx,
            closeThresholdPx = closePx
        )
    }
}

/**
 * Compact dual-room top masthead:
 *  - Row 1: Italic Newsreader "Shabeki" wordmark + live playing indicator + Day/Night toggle + Settings
 *  - Row 2: Slim 38dp full-width segmented switch between Listening room and Reading room
 */
@Composable
fun ShabekiMasthead(
    activeRoom: ShabekiRoom,
    isAudioPlaying: Boolean,
    activeAudioLabel: String?,
    onSelectRoom: (ShabekiRoom) -> Unit,
    onJumpToMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkSurface: Boolean = false,
    onToggleSurface: (() -> Unit)? = null,
    listenerProfile: ListenerProfile = ListenerProfile(),
    onOpenListenerPass: (() -> Unit)? = null,
    collapseState: TopChromeCollapseState? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .roomSurface()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (!activeAudioLabel.isNullOrBlank()) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Open active audio player",
                                    onClick = onJumpToMusic
                                )
                                .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                // The wordmark is a two-name roller: Dostoy sits above Shabeki, so switching to the
                // listening room rolls the strip up and switching back rolls it down, with a small
                // spring overshoot like a counter wheel settling.
                AnimatedContent(
                    targetState = activeRoom,
                    transitionSpec = {
                        val up = targetState == ShabekiRoom.MUSIC
                        val roll = spring<IntOffset>(dampingRatio = 0.62f, stiffness = 420f)
                        (slideInVertically(roll) { h -> if (up) h else -h } + fadeIn(tween(160))) togetherWith
                            (slideOutVertically(roll) { h -> if (up) -h else h } + fadeOut(tween(220))) using
                            SizeTransform(clip = true)
                    },
                    label = "mastheadRoomWordmark"
                ) { room ->
                    Text(
                        text = if (room == ShabekiRoom.DOSTOY) "Dostoy" else "Shabeki",
                        style = typo.crateDisplay.copy(
                            fontFamily = NewsreaderFamily,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium,
                            fontSize = 26.sp,
                            lineHeight = 30.sp,
                            letterSpacing = (-0.25).sp
                        ),
                        color = colors.onSurface,
                        maxLines = 1
                    )
                }
                // The room's pilot lamp: lit while music plays.
                PilotLamp(on = isAudioPlaying, size = 12.dp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onOpenListenerPass != null) {
                    ListenerPassAvatarButton(
                        profile = listenerProfile,
                        onClick = onOpenListenerPass
                    )
                }
                if (onToggleSurface != null) {
                    RoomLampToggle(isDark = isDarkSurface, onClick = onToggleSurface)
                }
                SettingsKnob(onClick = onOpenSettings)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .then(
                    if (collapseState != null) {
                        Modifier.layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(minHeight = 0))
                            val fullH = placeable.height
                            if (collapseState.maxMastheadSwitchPx != fullH) {
                                collapseState.maxMastheadSwitchPx = fullH
                            }
                            val collapsed = collapseState.mastheadCollapsedInt.coerceIn(0, fullH)
                            val visibleH = (fullH - collapsed).coerceIn(0, fullH)
                            val p = if (fullH > 0) (collapsed.toFloat() / fullH.toFloat()).coerceIn(0f, 1f) else 0f
                            layout(placeable.width, visibleH) {
                                val slideY = -(collapsed * 0.72f).roundToInt()
                                placeable.placeRelativeWithLayer(0, slideY) {
                                    val easeAlpha = (1f - p * 1.45f).coerceIn(0f, 1f)
                                    alpha = easeAlpha
                                    val s = 0.96f + 0.04f * easeAlpha
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            ShabekiRoomSwitch(
                activeRoom = activeRoom,
                onSelectRoom = onSelectRoom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .graphicsLayer {
                    alpha = ((collapseState?.totalCollapseFraction ?: 0f) * 0.55f).coerceIn(0f, 0.55f)
                }
                .background(colors.outlineVariant)
        )
    }
}

@Composable
fun ShabekiRoomSwitch(
    activeRoom: ShabekiRoom,
    onSelectRoom: (ShabekiRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    val slotGap = 8.dp
    val selectedIndex = ShabekiRoom.entries.indexOf(activeRoom).coerceAtLeast(0)

    // A brass slider thrown along a recessed slot, one stop per room.
    BoxWithConstraints(
        modifier = modifier
            .height(40.dp)
            .drawBehind {
                val radius = CornerRadius(6.dp.toPx())
                val hairline = 1.dp.toPx()
                drawRoundRect(color = parts.slot, cornerRadius = radius)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0x66000000), Color.Transparent),
                        startY = 0f,
                        endY = 5.dp.toPx()
                    ),
                    size = Size(size.width, 5.dp.toPx()),
                    cornerRadius = radius
                )
                drawLine(
                    color = parts.slotEdge,
                    start = Offset(radius.x, size.height + hairline / 2f),
                    end = Offset(size.width - radius.x, size.height + hairline / 2f),
                    strokeWidth = hairline
                )
            }
            .padding(4.dp)
    ) {
        val count = ShabekiRoom.entries.size
        val slotWidth = ((maxWidth - slotGap * (count - 1)) / count).coerceAtLeast(0.dp)
        val thumbOffset by animateDpAsState(
            targetValue = (slotWidth + slotGap) * selectedIndex,
            // Thrown like a switch: quick off the mark, no wobble at the end.
            animationSpec = tween(durationMillis = 150, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            label = "roomSwitchOffset"
        )

        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(thumbOffset.roundToPx(), 0) }
                .width(slotWidth)
                .height(32.dp)
                .drawBehind {
                    val radius = CornerRadius(4.dp.toPx())
                    val hairline = 1.dp.toPx()
                    drawRoundRect(
                        color = Color(0x66000000),
                        topLeft = Offset(0f, 2.dp.toPx()),
                        size = size,
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(parts.brassHi, parts.brassLo)),
                        cornerRadius = radius
                    )
                    drawLine(
                        color = Color(0x8CFFF5DC),
                        start = Offset(radius.x, hairline / 2f),
                        end = Offset(size.width - radius.x, hairline / 2f),
                        strokeWidth = hairline
                    )
                    // Knurled grips at both ends of the slider.
                    val knurlTop = 7.dp.toPx()
                    val knurlBottom = size.height - 7.dp.toPx()
                    for (k in 0 until 4) {
                        val dx = 4.dp.toPx() + k * 2.5.dp.toPx()
                        drawLine(Color(0x3D000000), Offset(dx, knurlTop), Offset(dx, knurlBottom), hairline)
                        drawLine(
                            Color(0x3D000000),
                            Offset(size.width - dx, knurlTop),
                            Offset(size.width - dx, knurlBottom),
                            hairline
                        )
                    }
                }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(slotGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShabekiRoom.entries.forEach { room ->
                val selected = room == activeRoom
                val label = room.displayTitle()
                val labelInk by animateColorAsState(
                    targetValue = if (selected) parts.onBrass else colors.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "roomSwitchInk"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .semantics {
                            this.selected = selected
                            contentDescription = label
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClickLabel = "Switch to $label"
                        ) { onSelectRoom(room) }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (room == ShabekiRoom.MUSIC) ShabekiBrandIcons.ListeningRoom else ShabekiBrandIcons.ReadingRoom,
                        contentDescription = null,
                        tint = labelInk,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = label,
                        style = typo.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = labelInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * A pendant lamp over the room. At night its bulb is lit; tapping it switches between the night
 * room and daylight paper.
 */
@Composable
private fun RoomLampToggle(isDark: Boolean, onClick: () -> Unit) {
    val colors = LocalShabekiColors.current
    val level = animateLampLevel(on = isDark, label = "roomLamp")
    val ink = colors.onSurfaceVariant
    val lamp = colors.lamp
    val label = if (isDark) "Switch to daylight paper" else "Switch to night mode"
    Spacer(
        modifier = Modifier
            .size(44.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .semantics { contentDescription = label }
            .drawWithCache {
                // The glyph is drawn on a 24-unit grid centred in the touch target.
                val unit = 24.dp.toPx() / 24f
                val origin = Offset((size.width - 24f * unit) / 2f, (size.height - 24f * unit) / 2f)
                fun at(x: Float, y: Float) = Offset(origin.x + x * unit, origin.y + y * unit)
                val stroke = Stroke(width = 1.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shade = Path().apply {
                    at(5.8f, 13.5f).let { moveTo(it.x, it.y) }
                    at(8f, 7f).let { lineTo(it.x, it.y) }
                    at(16f, 7f).let { lineTo(it.x, it.y) }
                    at(18.2f, 13.5f).let { lineTo(it.x, it.y) }
                    close()
                }
                val bulb = at(12f, 16.2f)
                val bulbRadius = 2.1f * unit
                val glowRadius = 8f * unit
                onDrawBehind {
                    val lit = level.value
                    if (lit > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(lamp.copy(alpha = 0.5f * lit), lamp.copy(alpha = 0f)),
                                center = bulb,
                                radius = glowRadius
                            ),
                            radius = glowRadius,
                            center = bulb
                        )
                        drawCircle(lamp.copy(alpha = lit), radius = bulbRadius, center = bulb)
                    }
                    drawLine(ink, at(12f, 2.5f), at(12f, 7f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawPath(shade, ink, style = stroke)
                    drawCircle(ink, radius = bulbRadius, center = bulb, style = stroke)
                }
            }
    )
}

/** Settings is a knurled bakelite knob; it turns a little under the finger. */
@Composable
private fun SettingsKnob(onClick: () -> Unit) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val turn = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "settingsKnobTurn"
    )
    val ink = colors.onSurface
    Spacer(
        modifier = Modifier
            .size(44.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open Settings",
                onClick = onClick
            )
            .semantics { contentDescription = "Open Settings" }
            .drawWithCache {
                val radius = 13.dp.toPx()
                val c = Offset(size.width / 2f, size.height / 2f)
                val body = Brush.radialGradient(
                    colors = listOf(parts.knobLight, parts.knobDark),
                    center = Offset(c.x - radius * 0.3f, c.y - radius * 0.4f),
                    radius = radius * 1.44f
                )
                val groove = 1.2.dp.toPx()
                val drop = Offset(0f, 2.dp.toPx())
                val shadow = Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.2f)
                val highlightSize = Size(radius * 1.8f, radius * 1.8f)
                val highlightTopLeft = Offset(c.x - radius * 0.9f, c.y - radius * 0.9f)
                onDrawBehind {
                    drawCircle(shadow, radius = radius, center = c + drop)
                    drawCircle(body, radius = radius, center = c)
                    for (i in 0 until 24) {
                        val a = i * (PI.toFloat() / 12f)
                        val dir = Offset(sin(a), -cos(a))
                        drawLine(
                            color = Color(0x52000000),
                            start = c + dir * (radius * 0.8f),
                            end = c + dir * (radius * 0.98f),
                            strokeWidth = groove
                        )
                    }
                    drawArc(
                        color = Color(0x2EFFF0D2),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = highlightTopLeft,
                        size = highlightSize,
                        style = Stroke(width = groove)
                    )
                    val a = (38f + 34f * turn.value) * (PI.toFloat() / 180f)
                    val dir = Offset(sin(a), -cos(a))
                    drawLine(
                        color = ink,
                        start = c + dir * (radius * 0.12f),
                        end = c + dir * (radius * 0.74f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
    )
}
