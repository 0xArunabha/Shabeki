package com.shabeki.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography

/** Standard calm header icon action with 40dp hit area and zero unnecessary border chrome. */
@Composable
fun ShabekiHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val colors = LocalShabekiColors.current
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceContainer)
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
    }
}

/** Shared offline download / stop / cached status toggle across Search, Crate, and Platter. */
@Composable
fun ShabekiOfflineActionButton(
    isCachedOffline: Boolean,
    isDownloadingOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isCachedOffline || isDownloadingOffline) colors.primaryContainer.copy(alpha = 0.8f)
                else Color.Transparent
            )
            .clickable(
                onClickLabel = if (isDownloadingOffline) "Stop download" else "Toggle offline cache",
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isDownloadingOffline) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 1.7.dp,
                    modifier = Modifier.size(16.dp)
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(colors.primary)
                )
            }
        } else {
            Icon(
                imageVector = if (isCachedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                contentDescription = if (isCachedOffline) "Cached offline" else "Download offline",
                tint = if (isCachedOffline) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Hairline horizontal rule separating open ledger rows on the paper surface. */
@Composable
fun ShabekiLedgerDivider(modifier: Modifier = Modifier) {
    val colors = LocalShabekiColors.current
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.75.dp,
        color = colors.outlineVariant.copy(alpha = 0.38f)
    )
}

/**
 * Compact overflow menu consolidating secondary track row actions (Favorite, Playlist,
 * Crate save/remove, and Offline cache toggle) to avoid multi-button row clutter.
 */
@Composable
fun ShabekiTrackOverflowMenu(
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    onToggleFavorite: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onShareCard: (() -> Unit)? = null,
    isSavedToCrate: Boolean? = null,
    onToggleSaveToCrate: (() -> Unit)? = null,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
    offlineActionLabel: String? = null,
    onToggleOffline: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onNotRecommended: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClickLabel = "More track actions") { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More actions",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfaceContainerLowest
        ) {
            if (onToggleFavorite != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isFavorite) "Remove favorite" else "Favorite",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFavorite) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onToggleFavorite()
                    }
                )
            }

            if (onAddToPlaylist != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Add to playlist",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onAddToPlaylist()
                    }
                )
            }

            if (onPlayNext != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Play next",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onPlayNext()
                    }
                )
            }

            if (onAddToQueue != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Add to queue",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onAddToQueue()
                    }
                )
            }

            if (onShareCard != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Share card",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onShareCard()
                    }
                )
            }

            if (onToggleSaveToCrate != null && isSavedToCrate != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isSavedToCrate) "Remove from saved" else "Save",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isSavedToCrate) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = if (isSavedToCrate) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onToggleSaveToCrate()
                    }
                )
            }

            if (onToggleOffline != null && offlineActionLabel != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = offlineActionLabel,
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DownloadForOffline,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onToggleOffline()
                    }
                )
            }

            if (onStartRadio != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Start radio",
                            style = typo.body,
                            color = colors.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onStartRadio()
                    }
                )
            }

            if (onNotRecommended != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Not recommended",
                            style = typo.body,
                            color = colors.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onNotRecommended()
                    }
                )
            }

            if (onRemove != null && removeLabel != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = removeLabel,
                            style = typo.body,
                            color = colors.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onRemove()
                    }
                )
            }
        }
    }
}
