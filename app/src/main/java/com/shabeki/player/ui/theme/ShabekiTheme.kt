package com.shabeki.player.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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

@Composable
private fun animateThemeColor(target: Color): Color {
    val value by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 320),
        label = "roomThemeColor"
    )
    return value
}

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

    val rawColors = when (activeRoom) {
        ShabekiRoom.MUSIC -> (if (isDark) KilnCharcoalColors else DaylightStoneColors).withAlbumTint(albumSeedColor)
        ShabekiRoom.DOSTOY -> if (isDark) MidnightDostoyColors else DaylightDostoyColors
    }

    val animatedColors = ShabekiColors(
        isDark = rawColors.isDark,
        surface = animateThemeColor(rawColors.surface),
        surfaceBright = animateThemeColor(rawColors.surfaceBright),
        surfaceContainerLowest = animateThemeColor(rawColors.surfaceContainerLowest),
        surfaceContainerLow = animateThemeColor(rawColors.surfaceContainerLow),
        surfaceContainer = animateThemeColor(rawColors.surfaceContainer),
        surfaceContainerHigh = animateThemeColor(rawColors.surfaceContainerHigh),
        surfaceContainerHighest = animateThemeColor(rawColors.surfaceContainerHighest),
        surfaceDim = animateThemeColor(rawColors.surfaceDim),
        platterWell = animateThemeColor(rawColors.platterWell),
        vinylBody = animateThemeColor(rawColors.vinylBody),
        onSurface = animateThemeColor(rawColors.onSurface),
        onSurfaceVariant = animateThemeColor(rawColors.onSurfaceVariant),
        primary = animateThemeColor(rawColors.primary),
        onPrimary = animateThemeColor(rawColors.onPrimary),
        primaryContainer = animateThemeColor(rawColors.primaryContainer),
        onPrimaryContainer = animateThemeColor(rawColors.onPrimaryContainer),
        secondary = animateThemeColor(rawColors.secondary),
        tertiary = animateThemeColor(rawColors.tertiary),
        tertiaryFixed = animateThemeColor(rawColors.tertiaryFixed),
        outline = animateThemeColor(rawColors.outline),
        outlineVariant = animateThemeColor(rawColors.outlineVariant),
        inverseSurface = animateThemeColor(rawColors.inverseSurface),
        error = animateThemeColor(rawColors.error),
        lagoonBright = animateThemeColor(rawColors.lagoonBright),
        hotFlame = animateThemeColor(rawColors.hotFlame),
        hotBadgeBg = animateThemeColor(rawColors.hotBadgeBg),
        onHotBadge = animateThemeColor(rawColors.onHotBadge),
        heroGradientStart = animateThemeColor(rawColors.heroGradientStart),
        heroGradientEnd = animateThemeColor(rawColors.heroGradientEnd),
        heroInk = animateThemeColor(rawColors.heroInk),
        heroMuted = animateThemeColor(rawColors.heroMuted),
        heroBtnBg = animateThemeColor(rawColors.heroBtnBg),
        heroBtnFg = animateThemeColor(rawColors.heroBtnFg)
    )

    val shabekiType = ShabekiTypography()
    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = animatedColors.primary,
            onPrimary = animatedColors.onPrimary,
            primaryContainer = animatedColors.primaryContainer,
            onPrimaryContainer = animatedColors.onPrimaryContainer,
            secondary = animatedColors.secondary,
            tertiary = animatedColors.tertiary,
            background = animatedColors.surface,
            onBackground = animatedColors.onSurface,
            surface = animatedColors.surface,
            onSurface = animatedColors.onSurface,
            surfaceVariant = animatedColors.surfaceContainerHigh,
            onSurfaceVariant = animatedColors.onSurfaceVariant,
            outline = animatedColors.outline,
            outlineVariant = animatedColors.outlineVariant
        )
    } else {
        lightColorScheme(
            primary = animatedColors.primary,
            onPrimary = animatedColors.onPrimary,
            primaryContainer = animatedColors.primaryContainer,
            onPrimaryContainer = animatedColors.onPrimaryContainer,
            secondary = animatedColors.secondary,
            tertiary = animatedColors.tertiary,
            background = animatedColors.surface,
            onBackground = animatedColors.onSurface,
            surface = animatedColors.surface,
            onSurface = animatedColors.onSurface,
            surfaceVariant = animatedColors.surfaceContainerHigh,
            onSurfaceVariant = animatedColors.onSurfaceVariant,
            outline = animatedColors.outline,
            outlineVariant = animatedColors.outlineVariant
        )
    }

    val materialTypography = Typography(
        headlineMedium = shabekiType.trackHeadline,
        titleLarge = shabekiType.editorialSubhead,
        bodyMedium = shabekiType.body,
        labelSmall = shabekiType.uiMicro
    )

    CompositionLocalProvider(
        LocalShabekiColors provides animatedColors,
        LocalShabekiTypography provides shabekiType
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            shapes = ShabekiShapes,
            typography = materialTypography,
            content = content
        )
    }
}
