package com.shabeki.player.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BlockKind
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookImage
import com.shabeki.player.data.model.ReaderFont
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.NotoSerifBengaliFamily

internal data class ReaderPalette(
    val pageBg: Color,
    val barBg: Color,
    val chipBg: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val rule: Color
)

internal fun paletteFor(theme: ReaderSurfaceTheme): ReaderPalette = when (theme) {
    ReaderSurfaceTheme.PAPER -> ReaderPalette(
        pageBg = Color(0xFFFAF7F0),
        barBg = Color(0xFFF1ECE0),
        chipBg = Color(0xFFE7E0D1),
        inkPrimary = Color(0xFF191D21),
        inkMuted = Color(0xFF56616C),
        accent = Color(0xFF254A63),
        onAccent = Color(0xFFFAF7F0),
        rule = Color(0xFFD5DADF)
    )
    ReaderSurfaceTheme.SEPIA -> ReaderPalette(
        pageBg = Color(0xFFF3EAD7),
        barBg = Color(0xFFE9DDC4),
        chipBg = Color(0xFFDFCFAF),
        inkPrimary = Color(0xFF2A2118),
        inkMuted = Color(0xFF6B5843),
        accent = Color(0xFF8D4B28),
        onAccent = Color(0xFFFBF6EC),
        rule = Color(0xFFD2BE9D)
    )
    ReaderSurfaceTheme.NIGHT_INK -> ReaderPalette(
        pageBg = Color(0xFF121417),
        barBg = Color(0xFF1B1F25),
        chipBg = Color(0xFF242A32),
        inkPrimary = Color(0xFFDFDBD0),
        inkMuted = Color(0xFF93A1AF),
        accent = Color(0xFF7BA4C2),
        onAccent = Color(0xFF0E1216),
        rule = Color(0xFF2B323C)
    )
}

/** One laid-out unit of a chapter. Index 0 is the title; index n is paragraph n - 1. */
internal class ReaderBlock(
    val text: AnnotatedString,
    val style: TextStyle,
    /** Space above the block, in lines of body text. */
    val spaceBefore: Float = 0f,
    val keepWithNext: Boolean = false,
    val image: BookImage? = null
)

internal fun buildReaderBlocks(
    chapter: BookChapter,
    prefs: ReaderPrefs,
    fontSizeSp: Int
): List<ReaderBlock> {
    val chapterBengali = isBengaliChapter(chapter)
    val chapterMetrics = computeReaderTextMetrics(prefs, chapterBengali)
    val latinFamily = if (prefs.font == ReaderFont.SERIF) NewsreaderFamily else IbmPlexSansFamily
    val family = if (chapterBengali) NotoSerifBengaliFamily else latinFamily
    val lineHeight = (fontSizeSp * chapterMetrics.spacingMultiplier).sp
    val indent = (fontSizeSp * 1.4f).sp
    val body = TextStyle(
        fontFamily = family,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeight,
        textAlign = if (prefs.justify) TextAlign.Justify else TextAlign.Start,
        hyphens = if (chapterMetrics.enableHyphens) Hyphens.Auto else Hyphens.None,
        lineBreak = LineBreak.Paragraph
    )

    val titleIsBengali = containsBengaliScript(chapter.title)
    val titleSize = (fontSizeSp + 9).coerceAtLeast(24)
    val title = ReaderBlock(
        text = buildAnnotatedString {
            // A blank line first, so a chapter opens a little way down the page.
            append('\n')
            append(chapter.title)
            append('\n')
            withStyle(SpanStyle(fontStyle = FontStyle.Normal, fontSize = 14.sp)) { append("— ❦ —") }
        },
        style = TextStyle(
            fontFamily = if (titleIsBengali || chapterBengali) NotoSerifBengaliFamily else NewsreaderFamily,
            fontStyle = if (titleIsBengali || chapterBengali) FontStyle.Normal else FontStyle.Italic,
            fontSize = titleSize.sp,
            lineHeight = (titleSize * if (titleIsBengali || chapterBengali) 1.65f else 1.45f).sp,
            hyphens = if (titleIsBengali || chapterBengali) Hyphens.None else Hyphens.Auto,
            textAlign = TextAlign.Center
        ),
        keepWithNext = true
    )

    var afterBreak = true
    var previousWasBody = false
    val paragraphs = chapter.bodyParagraphs.mapIndexed { index, paragraph ->
        val kind = chapter.kinds[index] ?: BlockKind.BODY
        val sceneBreak = index in chapter.sceneBreaks
        if (kind == BlockKind.TITLE_ECHO) {
            return@mapIndexed ReaderBlock(AnnotatedString(""), body)
        }
        val paraBengali = chapterBengali || containsBengaliScript(paragraph)
        val paraBody = if (paraBengali && !chapterBengali) {
            val metrics = computeReaderTextMetrics(prefs, true)
            body.copy(
                fontFamily = NotoSerifBengaliFamily,
                lineHeight = (fontSizeSp * metrics.spacingMultiplier).sp,
                hyphens = Hyphens.None
            )
        } else {
            body
        }
        val text = buildAnnotatedString {
            append(paragraph)
            chapter.emphasis[index]?.forEach { run ->
                val start = run.start.coerceIn(0, paragraph.length)
                val end = run.end.coerceIn(start, paragraph.length)
                addStyle(
                    SpanStyle(
                        fontStyle = if (run.italic && !paraBengali) FontStyle.Italic else null,
                        fontWeight = if (run.bold) FontWeight.Bold else null
                    ),
                    start,
                    end
                )
            }
        }
        val isFirst = index == 0 || (index == 1 && chapter.kinds[0] == BlockKind.TITLE_ECHO)
        val opening = if (isFirst) 1f else 0f
        val block = when (kind) {
            BlockKind.IMAGE -> ReaderBlock(
                text = text,
                style = paraBody.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontStyle = if (paraBengali) FontStyle.Normal else FontStyle.Italic,
                    textAlign = TextAlign.Center,
                    hyphens = Hyphens.None
                ),
                spaceBefore = 0.7f,
                image = chapter.images[index]
            )
            BlockKind.HEADING -> ReaderBlock(
                text,
                paraBody.copy(
                    fontSize = (fontSizeSp + 3).sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    hyphens = Hyphens.None
                ),
                spaceBefore = 1f,
                keepWithNext = true
            )
            BlockKind.SEPARATOR -> ReaderBlock(text, paraBody.copy(textAlign = TextAlign.Center), spaceBefore = 0.8f)
            BlockKind.QUOTE -> ReaderBlock(
                text,
                paraBody.copy(
                    fontStyle = if (paraBengali) FontStyle.Normal else FontStyle.Italic,
                    textAlign = TextAlign.Start,
                    textIndent = TextIndent(firstLine = indent, restLine = indent)
                ),
                spaceBefore = maxOf(0.5f, opening)
            )
            BlockKind.VERSE -> ReaderBlock(
                text,
                paraBody.copy(textAlign = TextAlign.Start, textIndent = TextIndent(firstLine = indent, restLine = indent)),
                spaceBefore = maxOf(0.5f, opening)
            )
            else -> ReaderBlock(
                text,
                if (afterBreak || sceneBreak) paraBody else paraBody.copy(textIndent = TextIndent(firstLine = indent)),
                spaceBefore = when {
                    sceneBreak -> 1.2f
                    isFirst -> 1f
                    previousWasBody -> 0.1f
                    else -> 0.7f
                }
            )
        }
        afterBreak = kind == BlockKind.HEADING || kind == BlockKind.SEPARATOR
        previousWasBody = kind == BlockKind.BODY
        block
    }
    return listOf(title) + paragraphs
}
