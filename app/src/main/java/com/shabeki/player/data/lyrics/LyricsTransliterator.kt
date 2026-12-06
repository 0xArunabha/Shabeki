package com.shabeki.player.data.lyrics

import android.os.Build

/**
 * Clean-room on-device phonetic romanization helper for non-Latin lyric lines.
 * - Returns null for text that is already primarily Latin script.
 * - Uses conversational Devanagari & Bengali phonetic mapping (including nukta variants and
 *   word-final schwa dropping) so Hindi/Bengali songs read naturally on all API levels (minSdk 26+).
 * - Delegates CJK / Cyrillic / Arabic / other scripts to Android's built-in ICU Transliterator
 *   on API 29+ when supported by the system ICU dataset.
 */
object LyricsTransliterator {

    private val availableIcuIds: Set<String> by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val ids = android.icu.text.Transliterator.getAvailableIDs()
                buildSet {
                    while (ids.hasMoreElements()) {
                        add(ids.nextElement())
                    }
                }
            }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
    }

    fun transliterateLine(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty() || !hasNonLatinLetters(text)) return null

        val result = when {
            containsRange(text, '\u0900', '\u097F') -> transliterateDevanagari(text)
            containsRange(text, '\u0980', '\u09FF') -> transliterateBengali(text)
            else -> transliterateViaIcu(text)
        }?.trim()

        return result?.takeIf { it.isNotBlank() && !it.equals(text, ignoreCase = true) }
    }

    fun hasNonLatinLetters(text: String): Boolean {
        for (ch in text) {
            if (Character.isLetter(ch) && ch.code > 0x024F) return true
        }
        return false
    }

    private fun containsRange(text: String, start: Char, end: Char): Boolean {
        for (ch in text) {
            if (ch in start..end) return true
        }
        return false
    }

    private fun transliterateViaIcu(text: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val ids = availableIcuIds
        val preferred = listOfNotNull(
            when {
                containsRange(text, '\u3040', '\u30FF') && "Katakana-Latin" in ids ->
                    "Katakana-Latin; Hiragana-Latin; Latin-ASCII"
                containsRange(text, '\uAC00', '\uD7AF') && "Hangul-Latin" in ids ->
                    "Hangul-Latin; Latin-ASCII"
                "Any-Latin" in ids -> "Any-Latin; Latin-ASCII"
                else -> null
            }
        )
        for (id in preferred) {
            val out = runCatching {
                android.icu.text.Transliterator.getInstance(id).transliterate(text)
            }.getOrNull()
            if (!out.isNullOrBlank()) return out.lowercase()
        }
        return null
    }

    internal fun transliterateDevanagari(text: String): String {
        val out = StringBuilder(text.length * 2)
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            if (ch !in '\u0900'..'\u097F') {
                out.append(ch)
                i++
                continue
            }

            // Two-codepoint nukta consonant forms (e.g. फ़ = फ + ़, ज़ = ज + ़)
            val next = text.getOrNull(i + 1)
            val basePair: String? = if (next == '\u093C') devanagariNuktaMap[ch] else null
            val baseConsonant = basePair ?: devanagariConsonants[ch]
            if (baseConsonant != null) {
                val advanceBase = if (basePair != null) 2 else 1
                val after = text.getOrNull(i + advanceBase)
                when {
                    after == '\u094D' -> {
                        // Virama suppresses inherent 'a'
                        out.append(baseConsonant)
                        i += advanceBase + 1
                    }
                    after != null && after in devanagariMatras -> {
                        out.append(baseConsonant).append(devanagariMatras[after])
                        i += advanceBase + 1
                    }
                    else -> {
                        out.append(baseConsonant)
                        // Drop inherent 'a' cleanly at word endings unless monosyllable like न/च
                        val nextNonNasal = skipNasalSign(text, i + advanceBase)
                        val nextCh = text.getOrNull(nextNonNasal)
                        val endsWord = nextCh == null || nextCh !in '\u0900'..'\u097F'
                        val hadSyllableBefore = i > 0 && text[i - 1] in '\u0900'..'\u097F'
                        if (!endsWord || !hadSyllableBefore) {
                            out.append('a')
                        }
                        i += advanceBase
                    }
                }
                continue
            }

            val indepVowel = devanagariVowels[ch]
            if (indepVowel != null) {
                out.append(indepVowel)
                i++
                continue
            }

            when (ch) {
                '\u0902' -> { // Anusvara ं
                    val nextC = text.getOrNull(i + 1)
                    out.append(if (nextC in setOf('\u092A', '\u092B', '\u092C', '\u092D', '\u092E')) 'm' else 'n')
                }
                '\u0901' -> out.append('n') // Chandrabindu ँ
                '\u0903' -> out.append('h') // Visarga ः
                '\u093D' -> Unit // Avagraha ऽ
                '\u0964', '\u0965' -> out.append('.') // Danda
                in '\u0966'..'\u096F' -> out.append(('0'.code + (ch.code - 0x0966)).toChar())
                else -> Unit
            }
            i++
        }
        return out.toString()
    }

    internal fun transliterateBengali(text: String): String {
        val out = StringBuilder(text.length * 2)
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            if (ch !in '\u0980'..'\u09FF') {
                out.append(ch)
                i++
                continue
            }

            val next = text.getOrNull(i + 1)
            val basePair: String? = if (next == '\u09BC') bengaliNuktaMap[ch] else null
            val baseConsonant = basePair ?: bengaliConsonants[ch]
            if (baseConsonant != null) {
                val advanceBase = if (basePair != null) 2 else 1
                val after = text.getOrNull(i + advanceBase)
                when {
                    after == '\u09CD' -> {
                        out.append(baseConsonant)
                        i += advanceBase + 1
                    }
                    after != null && after in bengaliMatras -> {
                        out.append(baseConsonant).append(bengaliMatras[after])
                        i += advanceBase + 1
                    }
                    else -> {
                        out.append(baseConsonant)
                        val nextNonNasal = if (after in setOf('\u0981', '\u0982')) i + advanceBase + 1 else i + advanceBase
                        val nextCh = text.getOrNull(nextNonNasal)
                        val endsWord = nextCh == null || nextCh !in '\u0980'..'\u09FF'
                        val hadSyllableBefore = i > 0 && text[i - 1] in '\u0980'..'\u09FF'
                        if (!endsWord || !hadSyllableBefore) {
                            out.append('o')
                        }
                        i += advanceBase
                    }
                }
                continue
            }

            val vowel = bengaliVowels[ch]
            if (vowel != null) {
                out.append(vowel)
                i++
                continue
            }

            when (ch) {
                '\u0982' -> out.append("ng")
                '\u0981' -> out.append('n')
                '\u0983' -> out.append('h')
                '\u09CE' -> out.append('t') // Khanda ta ৎ
                in '\u09E6'..'\u09EF' -> out.append(('0'.code + (ch.code - 0x09E6)).toChar())
                else -> Unit
            }
            i++
        }
        return out.toString()
    }

    private fun skipNasalSign(text: String, idx: Int): Int =
        if (text.getOrNull(idx) in setOf('\u0901', '\u0902')) idx + 1 else idx

    private val devanagariVowels = mapOf(
        '\u0905' to "a", '\u0906' to "aa", '\u0907' to "i", '\u0908' to "ee",
        '\u0909' to "u", '\u090A' to "oo", '\u090B' to "ri",
        '\u090F' to "e", '\u0910' to "ai", '\u0913' to "o", '\u0914' to "au",
        '\u090D' to "e", '\u0911' to "o"
    )

    private val devanagariMatras = mapOf(
        '\u093E' to "aa", '\u093F' to "i", '\u0940' to "ee",
        '\u0941' to "u", '\u0942' to "oo", '\u0943' to "ri",
        '\u0947' to "e", '\u0948' to "ai", '\u094B' to "o", '\u094C' to "au",
        '\u0945' to "e", '\u0949' to "o"
    )

    private val devanagariConsonants = mapOf(
        '\u0915' to "k", '\u0916' to "kh", '\u0917' to "g", '\u0918' to "gh", '\u0919' to "ng",
        '\u091A' to "ch", '\u091B' to "chh", '\u091C' to "j", '\u091D' to "jh", '\u091E' to "ny",
        '\u091F' to "t", '\u0920' to "th", '\u0921' to "d", '\u0922' to "dh", '\u0923' to "n",
        '\u0924' to "t", '\u0925' to "th", '\u0926' to "d", '\u0927' to "dh", '\u0928' to "n",
        '\u092A' to "p", '\u092B' to "ph", '\u092C' to "b", '\u092D' to "bh", '\u092E' to "m",
        '\u092F' to "y", '\u0930' to "r", '\u0932' to "l", '\u0935' to "v",
        '\u0936' to "sh", '\u0937' to "sh", '\u0938' to "s", '\u0939' to "h",
        '\u0933' to "l", '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh",
        '\u095B' to "z", '\u095C' to "d", '\u095D' to "dh", '\u095E' to "f", '\u095F' to "y"
    )

    private val devanagariNuktaMap = mapOf(
        '\u0915' to "q", '\u0916' to "kh", '\u0917' to "gh",
        '\u091C' to "z", '\u0921' to "r", '\u0922' to "rh", '\u092B' to "f"
    )

    private val bengaliVowels = mapOf(
        '\u0985' to "o", '\u0986' to "a", '\u0987' to "i", '\u0988' to "ee",
        '\u0989' to "u", '\u098A' to "oo", '\u098B' to "ri",
        '\u098F' to "e", '\u0990' to "oi", '\u0993' to "o", '\u0994' to "ou"
    )

    private val bengaliMatras = mapOf(
        '\u09BE' to "a", '\u09BF' to "i", '\u09C0' to "ee",
        '\u09C1' to "u", '\u09C2' to "oo", '\u09C3' to "ri",
        '\u09C7' to "e", '\u09C8' to "oi", '\u09CB' to "o", '\u09CC' to "ou"
    )

    private val bengaliConsonants = mapOf(
        '\u0995' to "k", '\u0996' to "kh", '\u0997' to "g", '\u0998' to "gh", '\u0999' to "ng",
        '\u099A' to "ch", '\u099B' to "chh", '\u099C' to "j", '\u099D' to "jh", '\u099E' to "ny",
        '\u099F' to "t", '\u09A0' to "th", '\u09A1' to "d", '\u09A2' to "dh", '\u09A3' to "n",
        '\u09A4' to "t", '\u09A5' to "th", '\u09A6' to "d", '\u09A7' to "dh", '\u09A8' to "n",
        '\u09AA' to "p", '\u09AB' to "ph", '\u09AC' to "b", '\u09AD' to "bh", '\u09AE' to "m",
        '\u09AF' to "j", '\u09B0' to "r", '\u09B2' to "l",
        '\u09B6' to "sh", '\u09B7' to "sh", '\u09B8' to "s", '\u09B9' to "h",
        '\u09DF' to "y", '\u09DC' to "r", '\u09DD' to "rh"
    )

    private val bengaliNuktaMap = mapOf(
        '\u09A1' to "r", '\u09A2' to "rh", '\u09AF' to "y"
    )
}
