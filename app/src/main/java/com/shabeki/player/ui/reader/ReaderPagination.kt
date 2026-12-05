package com.shabeki.player.ui.reader

/**
 * Splits measured text blocks into pages. Plain Kotlin with no Android types, so it can be unit tested.
 *
 * All sizes are in pixels. Line tops and bottoms are relative to the top of their own block.
 */
class MeasuredBlock(
    val lineTops: FloatArray,
    val lineBottoms: FloatArray,
    /** Character offset at which each line starts. */
    val lineStarts: IntArray,
    val textLength: Int,
    val spaceBefore: Float = 0f,
    /** Headings should not be left alone at the bottom of a page. */
    val keepWithNext: Boolean = false,
    /** Tall pictures occupy a dedicated page on their own. */
    val soloPage: Boolean = false
) {
    val lineCount: Int get() = lineTops.size
}

/** Lines [firstLine, endLine) of one block, drawn [top] pixels below the top of the page. */
data class PageSlice(
    val block: Int,
    val firstLine: Int,
    val endLine: Int,
    val startChar: Int,
    val endChar: Int,
    val top: Float
)

data class BookPage(val slices: List<PageSlice>)

private const val EPSILON = 0.5f

fun paginate(blocks: List<MeasuredBlock>, pageHeight: Float): List<BookPage> {
    val pages = mutableListOf<BookPage>()
    var current = mutableListOf<PageSlice>()
    var used = 0f

    fun finishPage() {
        if (current.isNotEmpty()) pages += BookPage(current)
        current = mutableListOf()
        used = 0f
    }

    blocks.forEachIndexed { blockIndex, block ->
        if (block.soloPage && block.lineCount > 0) {
            finishPage()
            current += PageSlice(
                block = blockIndex,
                firstLine = 0,
                endLine = block.lineCount,
                startChar = block.lineStarts[0],
                endChar = block.textLength,
                top = 0f
            )
            finishPage()
            return@forEachIndexed
        }

        var line = 0
        while (line < block.lineCount) {
            val gap = if (current.isEmpty() || line > 0) 0f else block.spaceBefore
            val available = pageHeight - used - gap
            val origin = block.lineTops[line]
            val remaining = block.lineCount - line

            var fits = 0
            while (fits < remaining && block.lineBottoms[line + fits] - origin <= available + EPSILON) {
                fits++
            }

            // A heading moves to the next page unless some of the following text fits below it.
            if (line == 0 && block.keepWithNext && current.isNotEmpty() && fits == remaining) {
                val next = blocks.getOrNull(blockIndex + 1)
                if (next != null && next.lineCount > 0 && !next.soloPage) {
                    val needed = minOf(2, next.lineCount)
                    val nextHeight = next.lineBottoms[needed - 1] - next.lineTops[0]
                    val ownHeight = block.lineBottoms[block.lineCount - 1] - origin
                    if (ownHeight + next.spaceBefore + nextHeight > available + EPSILON) {
                        finishPage()
                        continue
                    }
                }
            }

            if (fits < remaining) {
                // Avoid a single line stranded at the bottom or top of a page.
                if (remaining - fits == 1 && fits > 1) fits--
                val stranded = fits == 1 && remaining > 1
                if (current.isNotEmpty() && (fits == 0 || stranded)) {
                    finishPage()
                    continue
                }
                // On an empty page always make progress, even if one line is taller than the page.
                if (fits == 0) fits = 1
            }

            val end = line + fits
            current += PageSlice(
                block = blockIndex,
                firstLine = line,
                endLine = end,
                startChar = block.lineStarts[line],
                endChar = if (end < block.lineCount) block.lineStarts[end] else block.textLength,
                top = used + gap
            )
            used += gap + (block.lineBottoms[end - 1] - origin)
            line = end
            if (line < block.lineCount) finishPage()
        }
    }
    finishPage()
    return pages
}

/** The page holding [charOffset] of [block]; the last page if the position is past the end. */
fun pageIndexFor(pages: List<BookPage>, block: Int, charOffset: Int): Int {
    if (pages.isEmpty()) return 0
    val index = pages.indexOfFirst { page ->
        page.slices.any { it.block > block || (it.block == block && charOffset < it.endChar) }
    }
    return if (index >= 0) index else pages.lastIndex
}

/**
 * The position to save for a page: the first paragraph that starts on it, so that bookmarks
 * and progress point at this page; otherwise the paragraph that continues across it.
 */
fun pageAnchor(page: BookPage): Pair<Int, Int> {
    val slice = page.slices.firstOrNull { it.firstLine == 0 } ?: page.slices.first()
    return slice.block to slice.startChar
}
