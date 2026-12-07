package com.shabeki.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SurfaceMode

val ShabekiShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

private val DefaultShabekiTypography = ShabekiTypography()

private val DefaultMaterialTypography = Typography(
    headlineMedium = DefaultShabekiTypography.trackHeadline,
    titleLarge = DefaultShabekiTypography.editorialSubhead,
    bodyMedium = DefaultShabekiTypography.body,
    labelSmall = DefaultShabekiTypography.uiMicro
)

@Composable
fun ShabekiTheme(
    surfaceMode: SurfaceMode,
    activeRoom: ShabekiRoom = ShabekiRoom.MUSIC,
    albumSeedColor: Color? = null,
    content: @Composable () -> Unit
) {
    val isDark = when (surfaceMode) {
        SurfaceMode.AUTO -> isSystemInDarkTheme()
        SurfaceMode.DAYLIGHT_STONE -> false
        SurfaceMode.KILN_CHARCOAL -> true
    }

    val resolvedColors = remember(activeRoom, isDark, albumSeedColor) {
        when (activeRoom) {
            ShabekiRoom.MUSIC -> (if (isDark) KilnCharcoalColors else DaylightStoneColors).withAlbumTint(albumSeedColor)
            ShabekiRoom.DOSTOY -> if (isDark) MidnightDostoyColors else DaylightDostoyColors
        }
    }

    val materialScheme = remember(resolvedColors) {
        if (resolvedColors.isDark) {
            darkColorScheme(
                primary = resolvedColors.primary,
                onPrimary = resolvedColors.onPrimary,
                primaryContainer = resolvedColors.primaryContainer,
                onPrimaryContainer = resolvedColors.onPrimaryContainer,
                secondary = resolvedColors.secondary,
                tertiary = resolvedColors.tertiary,
                background = resolvedColors.surface,
                onBackground = resolvedColors.onSurface,
                surface = resolvedColors.surface,
                onSurface = resolvedColors.onSurface,
                surfaceVariant = resolvedColors.surfaceContainerHigh,
                onSurfaceVariant = resolvedColors.onSurfaceVariant,
                outline = resolvedColors.outline,
                outlineVariant = resolvedColors.outlineVariant
            )
        } else {
            lightColorScheme(
                primary = resolvedColors.primary,
                onPrimary = resolvedColors.onPrimary,
                primaryContainer = resolvedColors.primaryContainer,
                onPrimaryContainer = resolvedColors.onPrimaryContainer,
                secondary = resolvedColors.secondary,
                tertiary = resolvedColors.tertiary,
                background = resolvedColors.surface,
                onBackground = resolvedColors.onSurface,
                surface = resolvedColors.surface,
                onSurface = resolvedColors.onSurface,
                surfaceVariant = resolvedColors.surfaceContainerHigh,
                onSurfaceVariant = resolvedColors.onSurfaceVariant,
                outline = resolvedColors.outline,
                outlineVariant = resolvedColors.outlineVariant
            )
        }
    }

    CompositionLocalProvider(
        LocalShabekiColors provides resolvedColors,
        LocalShabekiTypography provides DefaultShabekiTypography
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            shapes = ShabekiShapes,
            typography = DefaultMaterialTypography,
            content = content
        )
    }
}
