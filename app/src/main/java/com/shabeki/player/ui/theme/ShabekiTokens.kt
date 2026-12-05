package com.shabeki.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@Immutable
data class ShabekiColors(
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
    val error: Color,
    val lagoonBright: Color = Color(0xFF1D8085),
    val hotFlame: Color = Color(0xFFA45F38),
    val hotBadgeBg: Color = Color(0xFF185E63),
    val onHotBadge: Color = Color(0xFFF4F9F8),
    val heroGradientStart: Color = Color(0xFF0D2D31),
    val heroGradientEnd: Color = Color(0xFF15474D),
    val heroInk: Color = Color(0xFFF2F6F3),
    val heroMuted: Color = Color(0xFFC1DCDB),
    val heroBtnBg: Color = Color(0xFFF2F6F3),
    val heroBtnFg: Color = Color(0xFF0D2D31)
)

/** Reading Room warm paper with deep Folio green accent. */
val DaylightDostoyColors = ShabekiColors(
    isDark = false,
    surface = Color(0xFFF5F0E4),
    surfaceBright = Color(0xFFFAF6EC),
    surfaceContainerLowest = Color(0xFFFDFBF5),
    surfaceContainerLow = Color(0xFFFAF6EC),
    surfaceContainer = Color(0xFFE8E3D5),
    surfaceContainerHigh = Color(0xFFDFD9C8),
    surfaceContainerHighest = Color(0xFFD5CEBC),
    surfaceDim = Color(0xFFCAC2AE),
    platterWell = Color(0xFFE0DACB),
    vinylBody = Color(0xFF141816),
    onSurface = Color(0xFF1B231F),
    onSurfaceVariant = Color(0xFF525D57),
    primary = Color(0xFF1A4F40),
    onPrimary = Color(0xFFF6F1E6),
    primaryContainer = Color(0xFFD5E6DE),
    onPrimaryContainer = Color(0xFF0F3026),
    secondary = Color(0xFF525C57),
    tertiary = Color(0xFF6D5440),
    tertiaryFixed = Color(0xFFE7DFCF),
    outline = Color(0xFF6B756F),
    outlineVariant = Color(0xFFD2CEC0),
    inverseSurface = Color(0xFF111614),
    error = Color(0xFF9E3F4E),
    lagoonBright = Color(0xFF286E59),
    hotFlame = Color(0xFF9C5E36),
    hotBadgeBg = Color(0xFF2A5849),
    onHotBadge = Color(0xFFF6F1E6),
    heroGradientStart = Color(0xFF112E24),
    heroGradientEnd = Color(0xFF1A4234),
    heroInk = Color(0xFFF4EFE4),
    heroMuted = Color(0xFFCEE0D6),
    heroBtnBg = Color(0xFFF4EFE4),
    heroBtnFg = Color(0xFF112E24)
)

/** Reading Room deep clothbound forest study with celadon-sage & parchment highlights. */
val MidnightDostoyColors = ShabekiColors(
    isDark = true,
    surface = Color(0xFF0E1411),
    surfaceBright = Color(0xFF19241F),
    surfaceContainerLowest = Color(0xFF090E0B),
    surfaceContainerLow = Color(0xFF141D19),
    surfaceContainer = Color(0xFF1C2722),
    surfaceContainerHigh = Color(0xFF24322B),
    surfaceContainerHighest = Color(0xFF2D3E36),
    surfaceDim = Color(0xFF080D0A),
    platterWell = Color(0xFF121B17),
    vinylBody = Color(0xFF090D0B),
    onSurface = Color(0xFFEDEAE0),
    onSurfaceVariant = Color(0xFFA1B2A9),
    primary = Color(0xFF74C2A6),
    onPrimary = Color(0xFF0A1611),
    primaryContainer = Color(0xFF163529),
    onPrimaryContainer = Color(0xFFD0ECE1),
    secondary = Color(0xFF9AB0A6),
    tertiary = Color(0xFFC7B28E),
    tertiaryFixed = Color(0xFF333B36),
    outline = Color(0xFF6C7D74),
    outlineVariant = Color(0xFF2A3630),
    inverseSurface = Color(0xFFF3EFE4),
    error = Color(0xFFE07A88),
    lagoonBright = Color(0xFF83CEB4),
    hotFlame = Color(0xFFD69A64),
    hotBadgeBg = Color(0xFF244337),
    onHotBadge = Color(0xFFE8F1EC),
    heroGradientStart = Color(0xFF122920),
    heroGradientEnd = Color(0xFF1B3B2F),
    heroInk = Color(0xFFF0EBE0),
    heroMuted = Color(0xFFC2D7CE),
    heroBtnBg = Color(0xFFEDE6D7),
    heroBtnFg = Color(0xFF11271E)
)

/** Listening Room daylight cool mineral paper with Deep Ceramic Teal accents. */
val DaylightStoneColors = ShabekiColors(
    isDark = false,
    surface = Color(0xFFF1F5F3),
    surfaceBright = Color(0xFFF7FAF8),
    surfaceContainerLowest = Color(0xFFFCFDFA),
    surfaceContainerLow = Color(0xFFFAFBF9),
    surfaceContainer = Color(0xFFE3ECEA),
    surfaceContainerHigh = Color(0xFFD6E3E0),
    surfaceContainerHighest = Color(0xFFC8D8D4),
    surfaceDim = Color(0xFFB9CCC8),
    platterWell = Color(0xFFDBE7E5),
    vinylBody = Color(0xFF0D1416),
    onSurface = Color(0xFF132223),
    onSurfaceVariant = Color(0xFF4A6062),
    primary = Color(0xFF115E63),
    onPrimary = Color(0xFFF7FBF9),
    primaryContainer = Color(0xFFD1EAE7),
    onPrimaryContainer = Color(0xFF093B3F),
    secondary = Color(0xFF4B6163),
    tertiary = Color(0xFF1E7E82),
    tertiaryFixed = Color(0xFFD4EAE8),
    outline = Color(0xFF697F81),
    outlineVariant = Color(0xFFC6D8D5),
    inverseSurface = Color(0xFF0D1314),
    error = Color(0xFF9E3F4E),
    lagoonBright = Color(0xFF1D8085),
    hotFlame = Color(0xFFA45F38),
    hotBadgeBg = Color(0xFF185E63),
    onHotBadge = Color(0xFFF4F9F8),
    heroGradientStart = Color(0xFF0D2D31),
    heroGradientEnd = Color(0xFF15474D),
    heroInk = Color(0xFFF2F6F3),
    heroMuted = Color(0xFFC1DCDB),
    heroBtnBg = Color(0xFFF2F6F3),
    heroBtnFg = Color(0xFF0D2D31)
)

/** Listening Room kiln-fired soot stoneware with calm patina Teal accents & warm ivory ink. */
val KilnCharcoalColors = ShabekiColors(
    isDark = true,
    surface = Color(0xFF101516),
    surfaceBright = Color(0xFF192224),
    surfaceContainerLowest = Color(0xFF0B0F10),
    surfaceContainerLow = Color(0xFF151C1E),
    surfaceContainer = Color(0xFF1C2629),
    surfaceContainerHigh = Color(0xFF233034),
    surfaceContainerHighest = Color(0xFF2C3B3F),
    surfaceDim = Color(0xFF090D0E),
    platterWell = Color(0xFF121B1D),
    vinylBody = Color(0xFF070B0C),
    onSurface = Color(0xFFEDEAE2),
    onSurfaceVariant = Color(0xFF9EB0B2),
    primary = Color(0xFF53BFB4),
    onPrimary = Color(0xFF091716),
    primaryContainer = Color(0xFF143635),
    onPrimaryContainer = Color(0xFFC7EFEA),
    secondary = Color(0xFF8DA5A7),
    tertiary = Color(0xFF6CC9BF),
    tertiaryFixed = Color(0xFF1D383A),
    outline = Color(0xFF647D80),
    outlineVariant = Color(0xFF263438),
    inverseSurface = Color(0xFFF2F0E8),
    error = Color(0xFFE07A88),
    lagoonBright = Color(0xFF66C7BD),
    hotFlame = Color(0xFFD69A64),
    hotBadgeBg = Color(0xFF1D4042),
    onHotBadge = Color(0xFFE6F3F2),
    heroGradientStart = Color(0xFF0F282B),
    heroGradientEnd = Color(0xFF173E43),
    heroInk = Color(0xFFF0EDE5),
    heroMuted = Color(0xFFB8D4D4),
    heroBtnBg = Color(0xFFEDE8DB),
    heroBtnFg = Color(0xFF0F282B)
)

/**
 * Gently blends 6-8% of the artwork's muted tonal character into the ceramic/paper chassis
 * and subtly tints the hero gradient end while preserving crisp ink contrast.
 */
fun ShabekiColors.withAlbumTint(seedColor: Color?): ShabekiColors {
    if (seedColor == null) return this
    val restrainedSeed = if (isDark) {
        if (seedColor.luminance() > 0.45f) lerp(seedColor, Color(0xFF162225), 0.55f) else seedColor
    } else {
        if (seedColor.luminance() < 0.25f) lerp(seedColor, Color(0xFFDFEBED), 0.60f) else seedColor
    }
    val factor = if (isDark) 0.08f else 0.06f
    val cappedHeroSeed = if (seedColor.luminance() > 0.22f) {
        lerp(seedColor, heroGradientStart, 0.72f)
    } else {
        seedColor
    }
    val heroTint = lerp(heroGradientEnd, cappedHeroSeed, if (isDark) 0.24f else 0.18f)
    return copy(
        surface = lerp(surface, restrainedSeed, factor),
        surfaceBright = lerp(surfaceBright, restrainedSeed, factor * 0.8f),
        surfaceContainerLow = lerp(surfaceContainerLow, restrainedSeed, factor * 0.7f),
        surfaceContainer = lerp(surfaceContainer, restrainedSeed, factor),
        surfaceContainerHigh = lerp(surfaceContainerHigh, restrainedSeed, factor * 1.1f),
        surfaceContainerHighest = lerp(surfaceContainerHighest, restrainedSeed, factor * 1.15f),
        platterWell = lerp(platterWell, restrainedSeed, factor * 1.2f),
        heroGradientEnd = lerp(heroGradientStart, heroTint, 0.85f)
    )
}

val LocalShabekiColors = compositionLocalOf { DaylightStoneColors }
