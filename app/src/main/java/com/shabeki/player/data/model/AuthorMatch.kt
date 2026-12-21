package com.shabeki.player.data.model

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

@Immutable
data class AuthorProfileState(
    val authorName: String,
    val localBooks: List<BookItem> = emptyList(),
    val ebooks: List<BookItem> = emptyList(),
    val audiobooks: List<BookItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

private val COMBINING_DIACRITICS_REGEX =
    Regex("[\\u0300-\\u036F\\u1DC0-\\u1DFF\\u20D0-\\u20FF\\uFE20-\\uFE2F]+")
private val PUNCT_SYMBOL_REGEX = Regex("[\\p{P}\\p{S}]+")
private val WHITESPACE_REGEX = Regex("\\s+")
private val PARENS_BRACKETS_REGEX = Regex("\\([^)]*\\)|\\[[^\\]]*]")
private val MULTI_AUTHOR_SEP_REGEX =
    Regex("\\s*;\\s*|\\s*&\\s*|\\s*/\\s*|(?:\\s*,\\s*|\\s+)[aA][nN][dD]\\s+")
private val YEAR_RANGE_REGEX = Regex("^\\d{3,4}(?:\\s*[-–—]\\s*\\d{0,4})?$")
private val ROLE_SUFFIX_REGEX =
    Regex(
        "^(?:translator|trans|editor|ed|illustrator|illus|compiler|comp|adapter|foreword|introduction|intro)\\.?$",
        RegexOption.IGNORE_CASE
    )

/**
 * Strips Latin/Greek/Cyrillic combining diacritics via NFD while keeping Indic vowel signs and
 * viramas intact, lowercases with [Locale.ROOT], removes punctuation, and collapses whitespace.
 */
fun normalizeAuthorName(raw: String): String {
    if (raw.isBlank()) return ""
    val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
    val withoutMarks = decomposed.replace(COMBINING_DIACRITICS_REGEX, "")
    return withoutMarks
        .lowercase(Locale.ROOT)
        .replace(PUNCT_SYMBOL_REGEX, " ")
        .replace(WHITESPACE_REGEX, " ")
        .trim()
}

/**
 * Returns true when [bookAuthor] refers to [queryAuthor], handling inverted `"Last, First"`
 * ordering, middle initials or middle names, diacritics, and multi-author strings while rejecting
 * short or partial substring matches.
 */
fun matchesAuthor(bookAuthor: String, queryAuthor: String): Boolean {
    val queryCandidates = extractAuthorCandidates(queryAuthor)
    if (queryCandidates.isEmpty()) return false
    val bookCandidates = extractAuthorCandidates(bookAuthor)
    if (bookCandidates.isEmpty()) return false

    return bookCandidates.any { bookTokens ->
        queryCandidates.any { queryTokens ->
            authorTokensMatch(bookTokens, queryTokens)
        }
    }
}

/**
 * Deduplicates [books] by [BookItem.id] and partitions them into disjoint
 * `(inLibrary, ebooks, audiobooks)` lists.
 */
fun partitionAuthorBooks(
    books: List<BookItem>,
    savedIds: Set<String>
): Triple<List<BookItem>, List<BookItem>, List<BookItem>> {
    val unique = books.distinctBy { it.id }
    val inLibrary = ArrayList<BookItem>()
    val ebooks = ArrayList<BookItem>()
    val audiobooks = ArrayList<BookItem>()

    for (book in unique) {
        when {
            book.id in savedIds -> inLibrary.add(book)
            book.mediaType == BookMediaType.AUDIOBOOK -> audiobooks.add(book)
            else -> ebooks.add(book)
        }
    }

    return Triple(inLibrary, ebooks, audiobooks)
}

private fun extractAuthorCandidates(raw: String): List<List<String>> {
    if (raw.isBlank()) return emptyList()
    val stripped = raw.replace(PARENS_BRACKETS_REGEX, " ").trim()
    if (stripped.isBlank()) return emptyList()

    val result = ArrayList<List<String>>(2)
    val segments = stripped.split(MULTI_AUTHOR_SEP_REGEX)

    for (segment in segments) {
        val commaParts = segment.split(',')
            .map { it.trim() }
            .filter { part ->
                part.isNotBlank() &&
                    !YEAR_RANGE_REGEX.matches(part) &&
                    !ROLE_SUFFIX_REGEX.matches(part)
            }
        if (commaParts.isEmpty()) continue

        val tokenizedParts = commaParts.mapNotNull { part ->
            normalizeAuthorName(part)
                .split(' ')
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
        }
        if (tokenizedParts.isEmpty()) continue

        when {
            tokenizedParts.size == 1 -> {
                result.add(tokenizedParts[0])
            }
            tokenizedParts.size == 2 -> {
                val first = tokenizedParts[0]
                val second = tokenizedParts[1]
                // Two multi-word names separated by a comma are co-authors ("Leo Tolstoy, Fyodor Dostoevsky").
                if (first.size >= 2 && second.size >= 2) {
                    result.add(first)
                    result.add(second)
                } else {
                    // Otherwise treat as inverted "Last, First" ("Dostoevsky, Fyodor", "Tolkien, J. R. R.").
                    result.add(second + first)
                }
            }
            tokenizedParts.size % 2 == 0 &&
                tokenizedParts.indices.step(2).all { tokenizedParts[it].size == 1 } -> {
                // Paired inverted list ("Dostoevsky, Fyodor, Tolstoy, Leo").
                for (i in tokenizedParts.indices step 2) {
                    result.add(tokenizedParts[i + 1] + tokenizedParts[i])
                }
            }
            else -> {
                result.addAll(tokenizedParts)
            }
        }
    }

    return result.distinct()
}

private fun authorTokensMatch(candTokens: List<String>, queryTokens: List<String>): Boolean {
    if (candTokens.isEmpty() || queryTokens.isEmpty()) return false

    if (candTokens == queryTokens) return true

    val candCollapsed = collapseInitialRuns(candTokens)
    val queryCollapsed = collapseInitialRuns(queryTokens)
    if (candCollapsed == queryCollapsed) return true

    // Single-token names must match exactly (already checked above); never match partial words or bare surnames.
    if (candCollapsed.size < 2 || queryCollapsed.size < 2) return false

    // Order-independent exact match across multi-token names (handles unpunctuated inverted forms).
    if (candTokens.size == queryTokens.size && candTokens.sorted() == queryTokens.sorted()) return true
    if (candCollapsed.size == queryCollapsed.size && candCollapsed.sorted() == queryCollapsed.sorted()) return true

    val candLast = candTokens.last()
    val queryLast = queryTokens.last()
    if (candLast != queryLast || candLast.length < 2) return false

    val (shorter, longer) = if (candTokens.size <= queryTokens.size) {
        candTokens to queryTokens
    } else {
        queryTokens to candTokens
    }

    if (!givenTokenMatches(shorter.first(), longer.first())) return false

    if (shorter.size == longer.size) {
        for (i in 1 until shorter.lastIndex) {
            if (!givenTokenMatches(shorter[i], longer[i])) return false
        }
        return true
    }

    // Different token counts: any middle tokens on the shorter side must match in order within the longer side.
    val shorterMiddle = shorter.subList(1, shorter.lastIndex)
    val longerMiddle = longer.subList(1, longer.lastIndex)
    return isCompatibleSubsequence(shorterMiddle, longerMiddle)
}

private fun collapseInitialRuns(tokens: List<String>): List<String> {
    if (tokens.size < 2) return tokens
    val out = ArrayList<String>(tokens.size)
    val initials = StringBuilder()

    fun flushInitials() {
        if (initials.isNotEmpty()) {
            out.add(initials.toString())
            initials.clear()
        }
    }

    for (token in tokens) {
        if (token.length == 1 && token[0].isLetter()) {
            initials.append(token)
        } else {
            flushInitials()
            out.add(token)
        }
    }
    flushInitials()
    return out
}

private fun givenTokenMatches(a: String, b: String): Boolean {
    if (a == b) return true
    if (a.length == 1 && b.length > 1) return a[0] == b[0]
    if (b.length == 1 && a.length > 1) return b[0] == a[0]
    return false
}

private fun isCompatibleSubsequence(needles: List<String>, haystack: List<String>): Boolean {
    if (needles.isEmpty()) return true
    var hIdx = 0
    for (needle in needles) {
        var found = false
        while (hIdx < haystack.size) {
            if (givenTokenMatches(needle, haystack[hIdx])) {
                hIdx++
                found = true
                break
            }
            hIdx++
        }
        if (!found) return false
    }
    return true
}
