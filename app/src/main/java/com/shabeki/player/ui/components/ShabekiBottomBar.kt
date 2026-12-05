package com.shabeki.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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

/** Editorial 3-tab bottom bar shared across Music and Books rooms with top pill indicator. */
@Composable
fun ShabekiBottomBar(
    selectedTab: MainDestination,
    onSelectTab: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeRoom: ShabekiRoom = ShabekiRoom.MUSIC,
    selectedDostoyTab: DostoyDestination = DostoyDestination.DESK,
    onSelectDostoyTab: (DostoyDestination) -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val slotCount = if (activeRoom == ShabekiRoom.MUSIC) {
        MainDestination.entries.size
    } else {
        DostoyDestination.entries.size
    }
    val selectedIndex = if (activeRoom == ShabekiRoom.MUSIC) {
        MainDestination.entries.indexOf(selectedTab).coerceAtLeast(0)
    } else {
        DostoyDestination.entries.indexOf(selectedDostoyTab).coerceAtLeast(0)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val slotWidth = (maxWidth / slotCount).coerceAtLeast(0.dp)
            val indicatorWidth = 28.dp
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex + (slotWidth - indicatorWidth) / 2f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 460f
                ),
                label = "dockIndicatorOffset"
            )

            Box(
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(indicatorWidth)
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(colors.primary)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeRoom == ShabekiRoom.MUSIC) {
                    MainDestination.entries.forEach { dest ->
                        val active = dest == selectedTab
                        val icon = when (dest) {
                            MainDestination.LOUNGE -> Icons.Rounded.Home
                            MainDestination.SEARCH -> Icons.Rounded.Search
                            MainDestination.CRATE -> Icons.Rounded.LibraryMusic
                        }
                        PocketDockSlot(
                            label = dest.label,
                            icon = icon,
                            active = active,
                            onClick = { onSelectTab(dest) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    DostoyDestination.entries.forEach { dest ->
                        val active = dest == selectedDostoyTab
                        val icon = when (dest) {
                            DostoyDestination.DESK -> Icons.Rounded.AutoStories
                            DostoyDestination.CATALOG -> Icons.Rounded.Search
                            DostoyDestination.SHELF -> Icons.Rounded.Bookmarks
                        }
                        PocketDockSlot(
                            label = dest.label,
                            icon = icon,
                            active = active,
                            onClick = { onSelectDostoyTab(dest) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PocketDockSlot(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val fg by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(200),
        label = "dockPillFg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 500f
        ),
        label = "dockIconScale"
    )

    Column(
        modifier = modifier
            .height(64.dp)
            .shabekiTactilePress(pressedScale = 0.96f)
            .semantics {
                selected = active
                contentDescription = "$label tab"
            }
            .clickable(
                role = Role.Tab,
                onClickLabel = "Open $label",
                onClick = onClick
            )
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = typo.bodyMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}
