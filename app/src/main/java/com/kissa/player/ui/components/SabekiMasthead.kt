package com.kissa.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kissa.player.data.model.SabekiRoom
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

/**
 * Compact dual-room top masthead switching cleanly between:
 * - **SABEKI** (`সাবেকী`, Music Listening Room)
 * - **DOSTOY** (Literary Audiobooks & E-Books Reading Room)
 */
@Composable
fun SabekiMasthead(
    activeRoom: SabekiRoom,
    isAudioPlaying: Boolean,
    activeAudioLabel: String?,
    onSelectRoom: (SabekiRoom) -> Unit,
    onJumpToMusic: () -> Unit,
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
                .padding(horizontal = 18.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isAudioPlaying) colors.primary else colors.outlineVariant)
                )
                if (activeRoom == SabekiRoom.DOSTOY && isAudioPlaying && !activeAudioLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(onClick = onJumpToMusic)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Music playing",
                            tint = colors.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = activeAudioLabel,
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = if (activeRoom == SabekiRoom.MUSIC) {
                            "সাবেকী · LISTENING ROOM"
                        } else {
                            "দস্তয় · READING ROOM"
                        },
                        style = typo.monoMicro,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            SabekiRoomSwitch(
                activeRoom = activeRoom,
                onSelectRoom = onSelectRoom
            )
        }
        KissaLedgerDivider()
    }
}

@Composable
fun SabekiRoomSwitch(
    activeRoom: SabekiRoom,
    onSelectRoom: (SabekiRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SabekiRoom.entries.forEach { room ->
            val selected = room == activeRoom
            val pillBg by animateColorAsState(
                targetValue = if (selected) colors.primary else Color.Transparent,
                animationSpec = tween(220),
                label = "roomSwitchBg"
            )
            val pillFg by animateColorAsState(
                targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                animationSpec = tween(220),
                label = "roomSwitchFg"
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .clickable { onSelectRoom(room) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (room == SabekiRoom.MUSIC) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = room.label,
                    tint = pillFg,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = room.label,
                    style = typo.monoMicro.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = pillFg,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
