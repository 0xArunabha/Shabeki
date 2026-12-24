package com.shabeki.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// Declared before the palettes: top-level values initialise in file order.
private val DefaultObiInk = Color(0xFF284A72)
private val DefaultObiInkDeep = Color(0xFF223E60)
private val ObiPaper = Color(0xFFF3ECDD)
private val ObiPaperMuted = Color(0xFFD9CFBD)
private val SumiObiInk = Color(0xFF2E2924)

/** Paper text and its muted variant both stay above 4.5:1 on any ink at or below this. */
private const val ObiInkMaxLuminance = 0.09f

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
    val lagoonBright: Color = Color(0xFFD9B27A),
    val hotFlame: Color = Color(0xFFD69A64),
    val hotBadgeBg: Color = Color(0xFF2E261F),
    val onHotBadge: Color = Color(0xFFECE3D2),
    val heroGradientStart: Color = DefaultObiInk,
    val heroGradientEnd: Color = DefaultObiInkDeep,
    val heroInk: Color = ObiPaper,
    val heroMuted: Color = ObiPaperMuted,
    val heroBtnBg: Color = Color(0xFFEFE7D6),
    val heroBtnFg: Color = Color(0xFF1A1511),
    /** Pilot lamp, lit and unlit. */
    val lamp: Color = Color(0xFFFFB761),
    val lampOff: Color = Color(0xFF3F3226),
    /** Brass hardware: knobs, rails, the selected plate. */
    val brass: Color = Color(0xFFC29A5C),
    /** The printed band that carries the album's colour, and the paper text printed on it. */
    val obiInk: Color = DefaultObiInk,
    val onObi: Color = ObiPaper,
    val onObiMuted: Color = ObiPaperMuted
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
    heroBtnFg = Color(0xFF112E24),
    obiInk = Color(0xFF112E24),
    lamp = Color(0xFFE27D10),
    lampOff = Color(0xFFD2CBB8),
    brass = Color(0xFF8A6833)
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
    heroBtnFg = Color(0xFF11271E),
    obiInk = Color(0xFF122920),
    lampOff = Color(0xFF33403A),
    brass = Color(0xFFC7B28E)
)

/**
 * Listening Room by day, the studio: washi paper, sumi ink, brass hardware. The room has no
 * accent colour of its own; light comes from the pilot lamps and colour from the obi bands.
 */
val StudioDayColors = ShabekiColors(
    isDark = false,
    surface = Color(0xFFEEE8DC),
    surfaceBright = Color(0xFFF5F0E6),
    surfaceContainerLowest = Color(0xFFFAF7F1),
    surfaceContainerLow = Color(0xFFF2ECE1),
    surfaceContainer = Color(0xFFE5DDCF),
    surfaceContainerHigh = Color(0xFFDDD3C1),
    surfaceContainerHighest = Color(0xFFD4C8B4),
    surfaceDim = Color(0xFFCFC4B1),
    platterWell = Color(0xFFE2D9C9),
    vinylBody = Color(0xFF171310),
    onSurface = Color(0xFF26211C),
    onSurfaceVariant = Color(0xFF5E554A),
    primary = Color(0xFF26211C),
    onPrimary = Color(0xFFF3ECDD),
    primaryContainer = Color(0xFFDDD3C1),
    onPrimaryContainer = Color(0xFF26211C),
    secondary = Color(0xFF6B6155),
    tertiary = Color(0xFF7E5E2C),
    tertiaryFixed = Color(0xFFE5DDCF),
    outline = Color(0xFF8C8172),
    outlineVariant = Color(0xFFCFC4B1),
    inverseSurface = Color(0xFF1E1A16),
    error = Color(0xFF9E3F4E),
    hotFlame = Color(0xFF9C5E36),
    hotBadgeBg = Color(0xFF26211C),
    onHotBadge = Color(0xFFF3ECDD),
    lamp = Color(0xFFE27D10),
    lampOff = Color(0xFFCDBFA8),
    brass = Color(0xFF9C7B45)
)

/**
 * Listening Room at night, the kissa: charcoal and walnut, ivory ink, brass hardware and amber
 * pilot lamps. Ivory is the ink of the room, so primary is ivory rather than a hue.
 */
val KissaNightColors = ShabekiColors(
    isDark = true,
    surface = Color(0xFF15120F),
    surfaceBright = Color(0xFF221C16),
    surfaceContainerLowest = Color(0xFF100E0B),
    surfaceContainerLow = Color(0xFF1A1511),
    surfaceContainer = Color(0xFF1E1813),
    surfaceContainerHigh = Color(0xFF261F19),
    surfaceContainerHighest = Color(0xFF2E261F),
    surfaceDim = Color(0xFF0D0B09),
    platterWell = Color(0xFF18130F),
    vinylBody = Color(0xFF0A0908),
    onSurface = Color(0xFFECE3D2),
    onSurfaceVariant = Color(0xFFA3978A),
    primary = Color(0xFFECE3D2),
    onPrimary = Color(0xFF1A1410),
    primaryContainer = Color(0xFF2E261F),
    onPrimaryContainer = Color(0xFFECE3D2),
    secondary = Color(0xFFB5A894),
    tertiary = Color(0xFFC29A5C),
    tertiaryFixed = Color(0xFF2A231C),
    outline = Color(0xFF6F6458),
    outlineVariant = Color(0xFF342B22),
    inverseSurface = Color(0xFFECE3D2),
    error = Color(0xFFE07A88)
)

/** Whether an artwork has a colour of its own: greys, black and white do not. */
fun hasHue(seed: Color): Boolean {
    val max = maxOf(seed.red, seed.green, seed.blue)
    val min = minOf(seed.red, seed.green, seed.blue)
    return max >= 0.08f && (max - min) / max >= 0.12f
}

/**
 * The ink an obi band is printed in for a given artwork: the artwork's hue, muted and darkened
 * until paper text on it stays readable. Greys, black and white get plain sumi ink.
 */
fun obiInkFor(seed: Color): Color {
    val r = seed.red
    val g = seed.green
    val b = seed.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    if (!hasHue(seed)) return SumiObiInk
    val saturation = delta / max
    val hue = when (max) {
        r -> 60f * ((g - b) / delta).mod(6f)
        g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }.coerceIn(0f, 359.99f)
    val inkSaturation = saturation.coerceIn(0.28f, 0.62f)
    var value = max.coerceIn(0.30f, 0.52f)
    var ink = Color.hsv(hue, inkSaturation, value)
    while (ink.luminance() > ObiInkMaxLuminance && value > 0.14f) {
        value -= 0.02f
        ink = Color.hsv(hue, inkSaturation, value)
    }
    return ink
}

/**
 * Puts the artwork's colour on the obi bands (the hero band and the mini player) and nowhere
 * else: the room's paper and walnut stay as they are.
 */
fun ShabekiColors.withAlbumInk(seedColor: Color?): ShabekiColors {
    if (seedColor == null) return this
    val ink = obiInkFor(seedColor)
    return copy(
        obiInk = ink,
        heroGradientStart = ink,
        heroGradientEnd = lerp(ink, Color.Black, 0.16f)
    )
}

val LocalShabekiColors = compositionLocalOf { StudioDayColors }
