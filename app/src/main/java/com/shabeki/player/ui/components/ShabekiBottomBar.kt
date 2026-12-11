package com.shabeki.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography

/**
 * The room's panel along the bottom: walnut by night, pale ash by day. Each place has a pilot
 * lamp over its printed name, and the lamp of the place you are in is lit.
 */
@Composable
fun ShabekiBottomBar(
    selectedTab: MainDestination,
    onSelectTab: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeRoom: ShabekiRoom = ShabekiRoom.MUSIC,
    selectedDostoyTab: DostoyDestination = DostoyDestination.DESK,
    onSelectDostoyTab: (DostoyDestination) -> Unit = {}
) {
    val parts = currentPartColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .walnutPanel(parts)
            .navigationBarsPadding()
            .height(64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (activeRoom == ShabekiRoom.MUSIC) {
            MainDestination.entries.forEach { dest ->
                PanelLampSlot(
                    label = dest.label,
                    active = dest == selectedTab,
                    onClick = { onSelectTab(dest) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            DostoyDestination.entries.forEach { dest ->
                PanelLampSlot(
                    label = dest.label,
                    active = dest == selectedDostoyTab,
                    onClick = { onSelectDostoyTab(dest) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PanelLampSlot(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val ink by animateColorAsState(
        targetValue = if (active) colors.onSurface else colors.onSurfaceVariant,
        animationSpec = tween(200),
        label = "panelSlotInk"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .semantics { selected = active }
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClickLabel = "Open $label"
            ) {
                if (!active) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PilotLamp(on = active, size = 11.dp)
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            style = typo.uiLabel.copy(
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = ink,
            maxLines = 1,
            softWrap = false
        )
    }
}
