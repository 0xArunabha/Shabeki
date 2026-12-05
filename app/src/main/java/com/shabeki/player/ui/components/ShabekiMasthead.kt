package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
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
            .background(colors.surface)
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
                AnimatedContent(
                    targetState = activeRoom,
                    transitionSpec = {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    },
                    label = "mastheadRoomWordmark"
                ) { room ->
                    Text(
                        text = if (room == ShabekiRoom.DOSTOY) "Reading room" else "Shabeki",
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
                AnimatedContent(
                    targetState = isAudioPlaying,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "mastheadStatusDot"
                ) { playing ->
                    if (playing) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            color = colors.primary,
                            barCount = 3,
                            modifier = Modifier.size(width = 12.dp, height = 11.dp)
                        )
                    } else if (!activeAudioLabel.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.55f))
                        )
                    }
                }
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
                    ShabekiHeaderIconButton(
                        icon = if (isDarkSurface) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (isDarkSurface) "Switch to daylight paper" else "Switch to night mode",
                        onClick = onToggleSurface
                    )
                }
                ShabekiHeaderIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Open Settings",
                    onClick = onOpenSettings
                )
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
    val slotGap = 3.dp
    val selectedIndex = ShabekiRoom.entries.indexOf(activeRoom).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(3.dp)
    ) {
        val count = ShabekiRoom.entries.size
        val slotWidth = ((maxWidth - slotGap * (count - 1)) / count).coerceAtLeast(0.dp)
        val pillOffset by animateDpAsState(
            targetValue = (slotWidth + slotGap) * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = 480f
            ),
            label = "roomSwitchOffset"
        )

        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(pillOffset.roundToPx(), 0) }
                .width(slotWidth)
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.primary)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(slotGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShabekiRoom.entries.forEach { room ->
                val selected = room == activeRoom
                val label = room.displayTitle()
                val pillFg by animateColorAsState(
                    targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "roomSwitchFg"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = 500f
                    ),
                    label = "roomSwitchIconScale"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .shabekiTactilePress(pressedScale = 0.97f)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics {
                            this.selected = selected
                            contentDescription = label
                        }
                        .clickable(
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
                        tint = pillFg,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = typo.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = pillFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}
