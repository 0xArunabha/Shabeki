package com.kissa.player.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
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
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.ShabekiRoom
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

/** Option B Pocket Shelf elevated pill bottom dock shared across both Music and Books rooms (3 tabs). */
@Composable
fun KissaBottomBar(
    selectedTab: MainDestination,
    onSelectTab: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeRoom: ShabekiRoom = ShabekiRoom.MUSIC,
    selectedDostoyTab: DostoyDestination = DostoyDestination.DESK,
    onSelectDostoyTab: (DostoyDestination) -> Unit = {}
) {
    val colors = LocalKissaColors.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        val slotSpacing = 4.dp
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

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            val totalSpacing = slotSpacing * (slotCount - 1)
            val slotWidth = ((maxWidth - totalSpacing) / slotCount).coerceAtLeast(0.dp)
            val indicatorOffset by animateDpAsState(
                targetValue = (slotWidth + slotSpacing) * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.80f,
                    stiffness = 460f
                ),
                label = "dockIndicatorOffset"
            )

            Box(
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(slotWidth)
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(slotSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeRoom == ShabekiRoom.MUSIC) {
                    MainDestination.entries.forEach { dest ->
                        val active = dest == selectedTab
                        val icon = when (dest) {
                            MainDestination.LOUNGE -> if (active) Icons.Rounded.Home else Icons.Outlined.Home
                            MainDestination.SEARCH -> Icons.Rounded.Search
                            MainDestination.CRATE -> if (active) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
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
                            DostoyDestination.DESK -> if (active) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories
                            DostoyDestination.CATALOG -> Icons.Rounded.Search
                            DostoyDestination.SHELF -> if (active) Icons.Rounded.Bookmarks else Icons.Outlined.Bookmarks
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val fg by animateColorAsState(
        targetValue = if (active) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(200),
        label = "dockPillFg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 500f
        ),
        label = "dockIconScale"
    )

    Row(
        modifier = modifier
            .height(42.dp)
            .kissaTactilePress(pressedScale = 0.94f)
            .clip(RoundedCornerShape(10.dp))
            .semantics {
                selected = active
                contentDescription = "$label tab"
            }
            .clickable(
                role = Role.Tab,
                onClickLabel = "Open $label",
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.width(6.dp))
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
