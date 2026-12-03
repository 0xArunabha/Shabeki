package com.kissa.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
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
    val error: Color,
    val lagoonBright: Color = Color(0xFF0EB4AA),
    val hotFlame: Color = Color(0xFFEE4D78),
    val hotBadgeBg: Color = Color(0xFFD12E5B),
    val onHotBadge: Color = Color(0xFFFFFFFF),
    val heroGradientStart: Color = Color(0xFF093238),
    val heroGradientEnd: Color = Color(0xFF0D7A80),
    val heroInk: Color = Color(0xFFF2FBFB),
    val heroMuted: Color = Color(0xFFC3E6E6),
    val heroBtnBg: Color = Color(0xFFF2F7F8),
    val heroBtnFg: Color = Color(0xFF093238)
)

/** Reading Room warm paper with Library Green accent. */
val DaylightDostoyColors = KissaColors(
    isDark = false,
    surface = Color(0xFFF7F4EC),
    surfaceBright = Color(0xFFFAF7F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFDF8),
    surfaceContainer = Color(0xFFE9E6DA),
    surfaceContainerHigh = Color(0xFFE1DDD0),
    surfaceContainerHighest = Color(0xFFD8D4C5),
    surfaceDim = Color(0xFFCDC9B9),
    platterWell = Color(0xFFE2DFD3),
    vinylBody = Color(0xFF14181A),
    onSurface = Color(0xFF1C2326),
    onSurfaceVariant = Color(0xFF596267),
    primary = Color(0xFF22594F),
    onPrimary = Color(0xFFF7F4EC),
    primaryContainer = Color(0xFFD6EAE4),
    onPrimaryContainer = Color(0xFF12302A),
    secondary = Color(0xFF535D5A),
    tertiary = Color(0xFF6B5344),
    tertiaryFixed = Color(0xFFE8E2D4),
    outline = Color(0xFF6F787B),
    outlineVariant = Color(0xFFD6D5C9),
    inverseSurface = Color(0xFF111615),
    error = Color(0xFF9E3F4E),
    lagoonBright = Color(0xFF2E7769),
    hotFlame = Color(0xFFEE4D78),
    hotBadgeBg = Color(0xFFD12E5B),
    onHotBadge = Color(0xFFFFFFFF),
    heroGradientStart = Color(0xFF12302A),
    heroGradientEnd = Color(0xFF22594F),
    heroInk = Color(0xFFF4F1E8),
    heroMuted = Color(0xFFD3E2DC),
    heroBtnBg = Color(0xFFF7F4EC),
    heroBtnFg = Color(0xFF12302A)
)

/** Reading Room deep green-black study with Mint highlights. */
val MidnightDostoyColors = KissaColors(
    isDark = true,
    surface = Color(0xFF0F1513),
    surfaceBright = Color(0xFF1A2421),
    surfaceContainerLowest = Color(0xFF0B100E),
    surfaceContainerLow = Color(0xFF18201D),
    surfaceContainer = Color(0xFF232D29),
    surfaceContainerHigh = Color(0xFF2A3632),
    surfaceContainerHighest = Color(0xFF33413C),
    surfaceDim = Color(0xFF0A0F0D),
    platterWell = Color(0xFF151C19),
    vinylBody = Color(0xFF090D0B),
    onSurface = Color(0xFFE8EEE8),
    onSurfaceVariant = Color(0xFFA3B0AA),
    primary = Color(0xFF6FB8A8),
    onPrimary = Color(0xFF0B1411),
    primaryContainer = Color(0xFF183931),
    onPrimaryContainer = Color(0xFFD4EFE9),
    secondary = Color(0xFF9FB0A9),
    tertiary = Color(0xFFC2B29A),
    tertiaryFixed = Color(0xFF363C38),
    outline = Color(0xFF6E7D77),
    outlineVariant = Color(0xFF2C3733),
    inverseSurface = Color(0xFFF3EFE4),
    error = Color(0xFFE07A88),
    lagoonBright = Color(0xFF81CBBA),
    hotFlame = Color(0xFFFF7A9C),
    hotBadgeBg = Color(0xFFFF7A9C),
    onHotBadge = Color(0xFF1C2326),
    heroGradientStart = Color(0xFF16342D),
    heroGradientEnd = Color(0xFF245246),
    heroInk = Color(0xFFEEF3EC),
    heroMuted = Color(0xFFC5D6CF),
    heroBtnBg = Color(0xFF6FB8A8),
    heroBtnFg = Color(0xFF0B1411)
)

/** Listening Room daylight cool mineral paper with Deep Lagoon links/buttons & fresh Lagoon trim. */
val DaylightStoneColors = KissaColors(
    isDark = false,
    surface = Color(0xFFF2F7F8),
    surfaceBright = Color(0xFFF8FBFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFE4EFF1),
    surfaceContainerHigh = Color(0xFFD7E6E9),
    surfaceContainerHighest = Color(0xFFC9DCE0),
    surfaceDim = Color(0xFFBBD1D6),
    platterWell = Color(0xFFDFEBEE),
    vinylBody = Color(0xFF0C1417),
    onSurface = Color(0xFF132225),
    onSurfaceVariant = Color(0xFF4E6367),
    primary = Color(0xFF0C6970),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5F1EE),
    onPrimaryContainer = Color(0xFF07494E),
    secondary = Color(0xFF4A6064),
    tertiary = Color(0xFF0EB4AA),
    tertiaryFixed = Color(0xFFD6EEF0),
    outline = Color(0xFF6B8185),
    outlineVariant = Color(0xFFC8DCE0),
    inverseSurface = Color(0xFF0C1214),
    error = Color(0xFF9E3F4E),
    lagoonBright = Color(0xFF0EB4AA),
    hotFlame = Color(0xFFEE4D78),
    hotBadgeBg = Color(0xFFD12E5B),
    onHotBadge = Color(0xFFFFFFFF),
    heroGradientStart = Color(0xFF093238),
    heroGradientEnd = Color(0xFF0D7A80),
    heroInk = Color(0xFFF2FBFB),
    heroMuted = Color(0xFFC3E6E6),
    heroBtnBg = Color(0xFFF2F7F8),
    heroBtnFg = Color(0xFF093238)
)

/** Listening Room near-black obsidian slate with glowing Aqua accent. */
val KilnCharcoalColors = KissaColors(
    isDark = true,
    surface = Color(0xFF0C1214),
    surfaceBright = Color(0xFF172327),
    surfaceContainerLowest = Color(0xFF080D0E),
    surfaceContainerLow = Color(0xFF141E22),
    surfaceContainer = Color(0xFF1C292E),
    surfaceContainerHigh = Color(0xFF23343A),
    surfaceContainerHighest = Color(0xFF2C3F46),
    surfaceDim = Color(0xFF090E10),
    platterWell = Color(0xFF111A1D),
    vinylBody = Color(0xFF060A0B),
    onSurface = Color(0xFFEAF5F6),
    onSurfaceVariant = Color(0xFF94AEB2),
    primary = Color(0xFF4BE8D8),
    onPrimary = Color(0xFF061A1B),
    primaryContainer = Color(0xFF103F43),
    onPrimaryContainer = Color(0xFFB5FAF2),
    secondary = Color(0xFF8AA8AD),
    tertiary = Color(0xFF56ECE0),
    tertiaryFixed = Color(0xFF1D3A3E),
    outline = Color(0xFF648287),
    outlineVariant = Color(0xFF25353B),
    inverseSurface = Color(0xFFF2F7F8),
    error = Color(0xFFE07A88),
    lagoonBright = Color(0xFF56ECE0),
    hotFlame = Color(0xFFFF7A9C),
    hotBadgeBg = Color(0xFFFF7A9C),
    onHotBadge = Color(0xFF132225),
    heroGradientStart = Color(0xFF0B292E),
    heroGradientEnd = Color(0xFF0F6068),
    heroInk = Color(0xFFEFFBFB),
    heroMuted = Color(0xFFB6E3E4),
    heroBtnBg = Color(0xFF4BE8D8),
    heroBtnFg = Color(0xFF061A1B)
)

/**
 * Gently blends 6-8% of the artwork's muted tonal character into the ceramic/paper chassis
 * and subtly tints the hero gradient end while preserving crisp ink contrast.
 */
fun KissaColors.withAlbumTint(seedColor: Color?): KissaColors {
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

val LocalKissaColors = compositionLocalOf { DaylightStoneColors }
