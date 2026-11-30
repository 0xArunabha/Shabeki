package com.kissa.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@Immutable
data class KissaColors(
    val isDark: Boolean,
    val surface: Color,
    val surfaceBright: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val surfaceDim: Color,
    val platterWell: Color,
    val vinylBody: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val tertiary: Color,
    val tertiaryFixed: Color,
    val outline: Color,
    val outlineVariant: Color,
    val inverseSurface: Color,
    val error: Color
)

/** Reading Room daylight cotton-rag paper with Prussian slate fountain-pen ink accent. */
val DaylightDostoyColors = KissaColors(
    isDark = false,
    surface = Color(0xFFFAF7F0),
    surfaceBright = Color(0xFFFAF7F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3EFE4),
    surfaceContainer = Color(0xFFECE7DA),
    surfaceContainerHigh = Color(0xFFE4DEC9),
    surfaceContainerHighest = Color(0xFFDCD5BE),
    surfaceDim = Color(0xFFD4CCB2),
    platterWell = Color(0xFFE0DACB),
    vinylBody = Color(0xFF14171A),
    onSurface = Color(0xFF23272A),
    onSurfaceVariant = Color(0xFF565D62),
    primary = Color(0xFF234D66),
    onPrimary = Color(0xFFF7FAFC),
    primaryContainer = Color(0xFFD6E5EE),
    onPrimaryContainer = Color(0xFF1A3A4E),
    secondary = Color(0xFF5A564D),
    tertiary = Color(0xFF6A5847),
    tertiaryFixed = Color(0xFFE6DFD0),
    outline = Color(0xFF72787D),
    outlineVariant = Color(0xFFB3B8BA),
    inverseSurface = Color(0xFF111417),
    error = Color(0xFF9E3F4E)
)

/** Reading Room nocturnal study charcoal-ink with cool lantern slate highlights. */
val MidnightDostoyColors = KissaColors(
    isDark = true,
    surface = Color(0xFF121518),
    surfaceBright = Color(0xFF1B1F23),
    surfaceContainerLowest = Color(0xFF0E1012),
    surfaceContainerLow = Color(0xFF181B1F),
    surfaceContainer = Color(0xFF1E2328),
    surfaceContainerHigh = Color(0xFF262C32),
    surfaceContainerHighest = Color(0xFF2E353C),
    surfaceDim = Color(0xFF0C0E10),
    platterWell = Color(0xFF16191D),
    vinylBody = Color(0xFF0B0D0F),
    onSurface = Color(0xFFEAE5D9),
    onSurfaceVariant = Color(0xFFA0A7AD),
    primary = Color(0xFF7FAAC7),
    onPrimary = Color(0xFF0F181F),
    primaryContainer = Color(0xFF1E3647),
    onPrimaryContainer = Color(0xFFD6E5EE),
    secondary = Color(0xFFB4B0A4),
    tertiary = Color(0xFFC4B09A),
    tertiaryFixed = Color(0xFF3E3A33),
    outline = Color(0xFF757E85),
    outlineVariant = Color(0xFF2D343B),
    inverseSurface = Color(0xFFF3EFE4),
    error = Color(0xFFE07A88)
)

val DaylightStoneColors = KissaColors(
    isDark = false,
    surface = Color(0xFFFEF9F0),
    surfaceBright = Color(0xFFFEF9F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9F3E7),
    surfaceContainer = Color(0xFFF3EEDF),
    surfaceContainerHigh = Color(0xFFEEE8D7),
    surfaceContainerHighest = Color(0xFFE8E2CE),
    surfaceDim = Color(0xFFE0DAC3),
    platterWell = Color(0xFFE4DDD0),
    vinylBody = Color(0xFF161513),
    onSurface = Color(0xFF353325),
    onSurfaceVariant = Color(0xFF635F4F),
    primary = Color(0xFFA43C21),
    onPrimary = Color(0xFFFFF6F4),
    primaryContainer = Color(0xFFFFDAD2),
    onPrimaryContainer = Color(0xFF933016),
    secondary = Color(0xFF655E52),
    tertiary = Color(0xFF6D5C4A),
    tertiaryFixed = Color(0xFFFCE4CC),
    outline = Color(0xFF7F7B6A),
    outlineVariant = Color(0xFFB7B29F),
    inverseSurface = Color(0xFF0F0E09),
    error = Color(0xFF9E3F4E)
)

val KilnCharcoalColors = KissaColors(
    isDark = true,
    surface = Color(0xFF171513),
    surfaceBright = Color(0xFF201D1A),
    surfaceContainerLowest = Color(0xFF12100E),
    surfaceContainerLow = Color(0xFF1D1A17),
    surfaceContainer = Color(0xFF24201C),
    surfaceContainerHigh = Color(0xFF2C2722),
    surfaceContainerHighest = Color(0xFF342E28),
    surfaceDim = Color(0xFF110F0D),
    platterWell = Color(0xFF1C1916),
    vinylBody = Color(0xFF0F0E0D),
    onSurface = Color(0xFFEAE3D6),
    onSurfaceVariant = Color(0xFFA89F91),
    primary = Color(0xFFD86747),
    onPrimary = Color(0xFF1A110E),
    primaryContainer = Color(0xFF4B2419),
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = Color(0xFFB8AFA0),
    tertiary = Color(0xFFC5A88C),
    tertiaryFixed = Color(0xFF514132),
    outline = Color(0xFF83796B),
    outlineVariant = Color(0xFF3A342C),
    inverseSurface = Color(0xFFF3EEDF),
    error = Color(0xFFE07A88)
)

/**
 * Gently blends 6-8% of the album artwork's muted tonal character into the ceramic/paper chassis,
 * preserving crisp ink contrast and never turning into muddy gradients.
 */
fun KissaColors.withAlbumTint(seedColor: Color?): KissaColors {
    if (seedColor == null) return this
    // Keep tint restrained: pull seed slightly toward neutral warmth before blending
    val restrainedSeed = if (isDark) {
        if (seedColor.luminance() > 0.45f) lerp(seedColor, Color(0xFF2B241E), 0.55f) else seedColor
    } else {
        if (seedColor.luminance() < 0.25f) lerp(seedColor, Color(0xFFE8DCCB), 0.60f) else seedColor
    }
    val factor = if (isDark) 0.08f else 0.065f
    return copy(
        surface = lerp(surface, restrainedSeed, factor),
        surfaceBright = lerp(surfaceBright, restrainedSeed, factor * 0.8f),
        surfaceContainerLow = lerp(surfaceContainerLow, restrainedSeed, factor * 0.9f),
        surfaceContainer = lerp(surfaceContainer, restrainedSeed, factor),
        surfaceContainerHigh = lerp(surfaceContainerHigh, restrainedSeed, factor * 1.1f),
        surfaceContainerHighest = lerp(surfaceContainerHighest, restrainedSeed, factor * 1.15f),
        platterWell = lerp(platterWell, restrainedSeed, factor * 1.2f)
    )
}

val LocalKissaColors = staticCompositionLocalOf { DaylightStoneColors }
