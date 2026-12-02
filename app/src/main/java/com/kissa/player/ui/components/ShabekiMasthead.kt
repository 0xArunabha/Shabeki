package com.kissa.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.ShabekiRoom
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText

private fun ShabekiRoom.displayTitle(): String = when (this) {
    ShabekiRoom.MUSIC -> "Music"
    ShabekiRoom.DOSTOY -> "Books"
}

/**
 * Shared top masthead for both Music and Books rooms:
 * left audio/brand status indicator, centered room switcher, and one Settings gear.
 */
@Composable
fun ShabekiMasthead(
    activeRoom: ShabekiRoom,
    isAudioPlaying: Boolean,
    activeAudioLabel: String?,
    onSelectRoom: (ShabekiRoom) -> Unit,
    onJumpToMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedContent(
                        targetState = isAudioPlaying,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "mastheadStatusIndicator"
                    ) { playing ->
                        if (playing) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 12.dp, height = 11.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.outlineVariant)
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = activeRoom,
                        transitionSpec = {
                            (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                                (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 3 })
                        },
                        label = "mastheadBrandWordmark"
                    ) { room ->
                        if (room == ShabekiRoom.DOSTOY && isAudioPlaying && !activeAudioLabel.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .kissaTactilePress(pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Open now playing track",
                                        onClick = onJumpToMusic
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "DOSTOY · ${stylizeScriptText(activeAudioLabel)}",
                                    style = typo.uiMicro.forScript(activeAudioLabel),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = room.label,
                                style = typo.monoBold.copy(fontSize = 12.sp),
                                color = if (room == ShabekiRoom.DOSTOY) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            ShabekiRoomSwitch(
                activeRoom = activeRoom,
                onSelectRoom = onSelectRoom
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                KissaHeaderIconButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = "Open Settings",
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
fun ShabekiRoomSwitch(
    activeRoom: ShabekiRoom,
    onSelectRoom: (ShabekiRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val segmentWidth = 84.dp
    val segmentGap = 2.dp
    val selectedIndex = ShabekiRoom.entries.indexOf(activeRoom).coerceAtLeast(0)
    val pillOffset by animateDpAsState(
        targetValue = (segmentWidth + segmentGap) * selectedIndex,
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = 480f
        ),
        label = "roomSwitchOffset"
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(pillOffset.roundToPx(), 0) }
                .width(segmentWidth)
                .height(28.dp)
                .clip(CircleShape)
                .background(colors.primary)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(segmentGap),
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
                    targetValue = if (selected) 1.06f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = 500f
                    ),
                    label = "roomSwitchIconScale"
                )
                Row(
                    modifier = Modifier
                        .width(segmentWidth)
                        .height(28.dp)
                        .kissaTactilePress(pressedScale = 0.95f)
                        .clip(CircleShape)
                        .semantics {
                            this.selected = selected
                            contentDescription = "$label room"
                        }
                        .clickable(
                            role = Role.Tab,
                            onClickLabel = "Switch to $label room"
                        ) { onSelectRoom(room) }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (room == ShabekiRoom.MUSIC) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = pillFg,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = typo.bodyMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = pillFg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
