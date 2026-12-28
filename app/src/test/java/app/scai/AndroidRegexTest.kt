package app.scai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Android compiles `java.util.regex` patterns with ICU, which is stricter than the desktop JVM that runs
 * these tests: a literal `}` (or `{`) must be escaped, otherwise `Pattern.compile` throws at run time on
 * every phone while every unit test stays green. That is exactly how 0.6.0–0.6.6 shipped an app that closed
 * at the first line of text. This test reads the pattern literals from the source and applies ICU's rule.
 */
class AndroidRegexTest {
    @Test fun everyPatternInTheAppCompilesOnAndroid() {
        val root = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        // Unrolled loops, one line at a time: alternation inside a star recurses and overflows on long files.
        val str = """"([^"\\\n]*+(?:\\.[^"\\\n]*+)*+)""""
        val literal = Regex("""(?:Regex|Pattern\.compile)\(\s*$str|$str\.toRegex\(""")
        val raw = Regex("(?:Regex|Pattern\\.compile)\\(\\s*\"\"\"(.*?)\"\"\"", RegexOption.DOT_MATCHES_ALL)
        var checked = 0
        val bad = ArrayList<String>()
        root.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            val patterns = literal.findAll(text).map { m -> unescapeKotlin(m.groupValues[1].ifEmpty { m.groupValues[2] }) } +
                raw.findAll(text).map { it.groupValues[1] }
            patterns.forEach { p ->
                checked++
                firstBareBrace(p)?.let { at -> bad += "${f.name}: /$p/ has an unescaped brace at $at" }
            }
        }
        assertTrue("the scan found no patterns; did the source move?", checked >= 20)
        assertEquals("patterns Android would reject", emptyList<String>(), bad)
    }

    @Test fun theRuleMatchesWhatAndroidDid() {
        // The pattern that crashed on Android 10: "Syntax error in regexp pattern near index 11", which is the
        // position after the bare brace (index 10).
        assertEquals(10, firstBareBrace("\\{(t?)(\\d)}"))
        assertFalse(firstBareBrace("\\{(t?)(\\d)\\}") != null)
        assertFalse(firstBareBrace("\\d{4}-\\d{2,}[}{]\\p{L}\\x{1F}") != null)
    }

    /** Index of the first `{`/`}` that is neither escaped, in a character class, nor part of a quantifier. */
    private fun firstBareBrace(p: String): Int? {
        var i = 0
        var inClass = false
        while (i < p.length) {
            when (p[i]) {
                '\\' -> {
                    // \p{..}, \P{..}, \x{..}, \N{..}, \k<..>: skip the argument as well
                    if (i + 2 < p.length && p[i + 1] in "pPxN" && p[i + 2] == '{') i = p.indexOf('}', i) else i++
                }
                '[' -> inClass = true
                ']' -> inClass = false
                '{' -> if (!inClass) {
                    val q = Regex("^\\{\\d+(,\\d*)?\\}").find(p.substring(i)) ?: return i
                    i += q.value.length - 1
                }
                '}' -> if (!inClass) return i
                else -> {}
            }
            i++
        }
        return null
    }

    private fun unescapeKotlin(s: String): String = s
        .replace("\\\\", "\u0001").replace("\\\"", "\"").replace("\\$", "$").replace("\u0001", "\\")
}
