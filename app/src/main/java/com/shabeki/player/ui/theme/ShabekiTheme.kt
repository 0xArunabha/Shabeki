package com.shabeki.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
            ShabekiRoom.MUSIC -> (if (isDark) KissaNightColors else StudioDayColors).withAlbumInk(albumSeedColor)
            ShabekiRoom.DOSTOY -> if (isDark) MidnightDostoyColors else DaylightDostoyColors
        }
    }

    val materialScheme = remember(resolvedColors) { resolvedColors.toMaterialScheme() }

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

/**
 * Every Material colour role, taken from the room's palette. Roles left unset would fall back to
 * Material's stock purple-grey neutrals in sheets, dialogs, menus, chips and snackbars.
 */
private fun ShabekiColors.toMaterialScheme(): ColorScheme {
    // Text on a filled accent: dark ink on light fills at night, paper on dark fills by day.
    val onFill = if (isDark) surface else surfaceContainerLowest
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = if (isDark) lerp(brass, Color.Black, 0.45f) else lerp(brass, Color.White, 0.35f),
        secondary = secondary,
        onSecondary = onFill,
        secondaryContainer = surfaceContainerHighest,
        onSecondaryContainer = onSurface,
        tertiary = tertiary,
        onTertiary = onFill,
        tertiaryContainer = tertiaryFixed,
        onTertiaryContainer = onSurface,
        background = surface,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceContainerHigh,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = inverseSurface,
        inverseOnSurface = surface,
        error = error,
        onError = onFill,
        errorContainer = lerp(surface, error, if (isDark) 0.25f else 0.18f),
        onErrorContainer = onSurface,
        outline = outline,
        outlineVariant = outlineVariant,
        surfaceBright = surfaceBright,
        surfaceDim = surfaceDim,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest
    )
}
