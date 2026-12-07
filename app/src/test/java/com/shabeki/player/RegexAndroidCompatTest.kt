package com.shabeki.player

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The JVM accepts a bare `}` in a regex, but Android's ICU engine throws PatternSyntaxException,
 * which crashed the app at launch once. Unit tests run on the JVM, so this scans the sources for
 * regex literals that only Android would reject: a `{` or `}` that is not part of `{n}`, `{n,}`,
 * `{n,m}` or `\p{..}`, and is not escaped.
 */
class RegexAndroidCompatTest {

    private val rawLiteral = Regex("""Regex\(\s*\"\"\"(.*?)\"\"\"""", RegexOption.DOT_MATCHES_ALL)
    private val plainLiteral = Regex("""Regex\(\s*"((?:[^"\\\n]|\\.)*)"""")

    private fun sourceRoot(): File =
        listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }

    private fun problem(pattern: String): String? {
        var p = pattern
        p = p.replace(Regex("""\\[pP]\{[^}]*\}"""), "")   // \p{L}
        p = p.replace(Regex("""\\."""), "")               // escaped characters, incl. \{ and \}
        p = p.replace(Regex("""\[\^?\]?[^\]]*\]"""), "")  // character classes
        p = p.replace(Regex("""\{\d+(,\d*)?\}"""), "")    // intervals
        return if (p.contains('{') || p.contains('}')) p else null
    }

    @Test
    fun noRegexLiteralNeedsAJvmOnlyBraceRule() {
        val bad = mutableListOf<String>()
        sourceRoot().walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            rawLiteral.findAll(text).forEach { m ->
                problem(m.groupValues[1])?.let { bad += "${file.name}: ${m.groupValues[1].take(80)}" }
            }
            plainLiteral.findAll(text).forEach { m ->
                // A plain Kotlin string doubles its backslashes: "\\{" is the regex \{.
                val pattern = m.groupValues[1].replace("\\\\", "\\")
                problem(pattern)?.let { bad += "${file.name}: ${m.groupValues[1].take(80)}" }
            }
        }
        assertTrue("Regex literals Android would reject (escape the braces):\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
