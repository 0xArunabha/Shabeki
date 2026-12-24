package com.shabeki.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.shabeki.player.R

val NewsreaderFamily = FontFamily(
    Font(R.font.newsreader_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.noto_serif_bengali_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_bold, FontWeight.Bold, FontStyle.Normal)
)

/**
 * Newsreader in bold, cut for display sizes, for the lines sung on the lyric card. It is drawn from
 * Newsreader's variable font (weights 200-800, optical sizes 6-72), so the bold is the real one rather
 * than a thickened Medium, and the large type gets the display cut's finer strokes.
 */
@OptIn(ExperimentalTextApi::class)
val NewsreaderDisplayBoldFamily = FontFamily(
    Font(
        R.font.newsreader_variable,
        weight = FontWeight.Bold,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("opsz", 36f)
        )
    )
)

/** Newsreader at its largest optical size, a little under bold: for a month's name as wide as the screen. */
@OptIn(ExperimentalTextApi::class)
val NewsreaderMastheadFamily = FontFamily(
    Font(
        R.font.newsreader_variable,
        weight = FontWeight.SemiBold,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(650),
            FontVariation.Setting("opsz", 72f)
        )
    )
)

val NotoSerifBengaliFamily = FontFamily(
    Font(R.font.noto_serif_bengali_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.noto_serif_bengali_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.newsreader_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic)
)

val HindSiliguriFamily = FontFamily(
    Font(R.font.hind_siliguri_regular, FontWeight.Normal),
    Font(R.font.hind_siliguri_medium, FontWeight.Medium),
    Font(R.font.hind_siliguri_semibold, FontWeight.SemiBold),
    Font(R.font.hind_siliguri_semibold, FontWeight.Bold),
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold)
)

val IbmPlexSansFamily = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.Bold),
    Font(R.font.hind_siliguri_regular, FontWeight.Normal),
    Font(R.font.hind_siliguri_medium, FontWeight.Medium),
    Font(R.font.hind_siliguri_semibold, FontWeight.SemiBold),
    Font(R.font.hind_siliguri_semibold, FontWeight.Bold)
)

val SpaceMonoFamily = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold),
    Font(R.font.hind_siliguri_regular, FontWeight.Normal),
    Font(R.font.hind_siliguri_semibold, FontWeight.Bold)
)

@Immutable
data class ShabekiTypography(
    // Editorial Newsreader italic for big screen and track/book headings
    val crateDisplay: TextStyle = TextStyle(
        fontFamily = NewsreaderFamily,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    val trackHeadline: TextStyle = TextStyle(
        fontFamily = NewsreaderFamily,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    val editorialSubhead: TextStyle = TextStyle(
        fontFamily = NewsreaderFamily,
        fontStyle = FontStyle.Normal,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    // IBM Plex Sans for interface rows, controls, and body prose (minimum 12sp; body at 14sp)
    val ledgerTitle: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    val body: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val uiLabel: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    val uiMicro: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp
    ),
    // Tabular IBM Plex Sans for timecodes and numeric telemetry (Space Mono reserved for Hot ranks)
    val monoLabel: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    val monoMicro: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    ),
    val monoBold: TextStyle = TextStyle(
        fontFamily = IbmPlexSansFamily,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)

data class ScriptSpanRun(
    val text: String,
    val isBengali: Boolean
)

fun containsBengaliUnicode(text: String): Boolean {
    for (ch in text) {
        if (ch in '\u0980'..'\u09FF') return true
    }
    return false
}

/** Splits mixed strings so Latin keeps Newsreader / IBM Plex Sans while Bengali uses its dedicated font. */
fun splitBengaliScriptRuns(text: String): List<ScriptSpanRun> {
    if (text.isEmpty()) return emptyList()
    if (!containsBengaliUnicode(text)) return listOf(ScriptSpanRun(text, isBengali = false))

    val out = ArrayList<ScriptSpanRun>(4)
    val sb = StringBuilder()
    var currentBengali: Boolean? = null

    fun flush() {
        if (sb.isNotEmpty() && currentBengali != null) {
            out += ScriptSpanRun(sb.toString(), currentBengali!!)
            sb.clear()
        }
    }

    for (i in text.indices) {
        val ch = text[i]
        val isBenCore = ch in '\u0980'..'\u09FF' || ch == '\u0964' || ch == '\u0965'
        val isJoiner = ch == '\u200C' || ch == '\u200D'
        val isLatinLetter = ch in 'A'..'Z' || ch in 'a'..'z'
        val isNeutral = !isBenCore && !isLatinLetter
        val nextIsBengali = when {
            isBenCore || isJoiner -> true
            isLatinLetter -> false
            currentBengali != null && isNeutral -> {
                // Keep spaces/digits attached to the surrounding script unless a Latin word begins next.
                var lookahead = i + 1
                var followsWithLatin = false
                while (lookahead < text.length) {
                    val nxt = text[lookahead]
                    if (nxt in '\u0980'..'\u09FF') {
                        followsWithLatin = false
                        break
                    }
                    if (nxt in 'A'..'Z' || nxt in 'a'..'z') {
                        followsWithLatin = true
                        break
                    }
                    lookahead++
                }
                if (currentBengali == true && !followsWithLatin) true else false
            }
            else -> false
        }
        if (currentBengali != null && nextIsBengali != currentBengali) {
            flush()
        }
        currentBengali = nextIsBengali
        sb.append(ch)
    }
    flush()
    return out
}

fun TextStyle.forScript(text: String, useSerif: Boolean = fontFamily == NewsreaderFamily): TextStyle {
    if (!containsBengaliUnicode(text)) return this
    val hasLatinLetters = text.any { it in 'A'..'Z' || it in 'a'..'z' }
    val safeLineHeight = if (lineHeight.isSp) {
        maxOf(lineHeight.value, fontSize.value * 1.4f).sp
    } else {
        (fontSize.value * 1.4f).sp
    }
    return if (hasLatinLetters) {
        copy(lineHeight = safeLineHeight)
    } else {
        copy(
            fontFamily = if (useSerif) NotoSerifBengaliFamily else HindSiliguriFamily,
            fontStyle = FontStyle.Normal,
            letterSpacing = 0.sp,
            lineHeight = safeLineHeight
        )
    }
}

fun stylizeScriptText(text: String, useSerif: Boolean = false): AnnotatedString {
    if (!containsBengaliUnicode(text)) return AnnotatedString(text)
    val bengaliFamily = if (useSerif) NotoSerifBengaliFamily else HindSiliguriFamily
    return buildAnnotatedString {
        splitBengaliScriptRuns(text).forEach { run ->
            if (run.isBengali) {
                withStyle(
                    SpanStyle(
                        fontFamily = bengaliFamily,
                        fontStyle = FontStyle.Normal,
                        letterSpacing = 0.sp
                    )
                ) {
                    append(run.text)
                }
            } else {
                append(run.text)
            }
        }
    }
}

val LocalShabekiTypography = staticCompositionLocalOf { ShabekiTypography() }
