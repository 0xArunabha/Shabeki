package com.kissa.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.SabekiRoom
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
fun KissaBottomBar(
    selectedTab: MainDestination,
    onSelectTab: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeRoom: SabekiRoom = SabekiRoom.MUSIC,
    selectedDostoyTab: DostoyDestination = DostoyDestination.DESK,
    onSelectDostoyTab: (DostoyDestination) -> Unit = {}
) {
    val colors = LocalKissaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.55f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeRoom == SabekiRoom.MUSIC) {
                MainDestination.entries.forEach { dest ->
                    val active = dest == selectedTab
                    val icon = when (dest) {
                        MainDestination.LOUNGE -> if (active) Icons.Rounded.Home else Icons.Outlined.Home
                        MainDestination.SEARCH -> Icons.Rounded.Search
                        MainDestination.CRATE -> if (active) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
                        MainDestination.STUDIO -> if (active) Icons.Rounded.GraphicEq else Icons.Outlined.Tune
                    }
                    BottomNavSlot(
                        label = dest.label.uppercase(),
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
                        DostoyDestination.STUDY -> if (active) Icons.Rounded.Tune else Icons.Outlined.Tune
                    }
                    BottomNavSlot(
                        label = dest.label.uppercase(),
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

@Composable
private fun BottomNavSlot(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val tint = if (active) colors.primary else colors.onSurfaceVariant

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = typo.monoMicro,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .size(if (active) 4.dp else 0.dp)
                .clip(CircleShape)
                .background(colors.primary)
        )
    }
}
