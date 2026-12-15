package app.scai.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 17: every literal UI string passed to t("…") must have a Vietnamese translation (exact entry,
 * pattern or per-sentence). Before this test, 12 user-facing messages showed in English with Vietnamese
 * selected. Strings that are intentionally identical in both languages are listed in [SAME].
 */
class TranslationCoverageTest {
    private val SAME = setOf("SCAI", "AF", "LUT", "MF", "ISO")

    private fun unescape(s: String) = s.replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\")

    @Test
    fun everyLiteralUiStringHasAVietnameseTranslation() {
        val root = listOf(File("src/main/java/app/scai/ui"), File("app/src/main/java/app/scai/ui")).first { it.isDirectory }
        val literal = Regex("""\bt\("((?:[^"\\$]|\\.)*)"\)""")
        val used = root.walkTopDown().filter { it.extension == "kt" }
            .flatMap { f -> literal.findAll(f.readText()).map { unescape(it.groupValues[1]) } }
            .filter { it.isNotBlank() && it !in SAME }.toSortedSet()
        assertTrue("too few strings found (${used.size}); extraction broken?", used.size > 300)
        val missing = used.filter { it !in Vi.table && I18n.translate("vi", it) == it }
        assertTrue("No Vietnamese for ${missing.size} UI strings:\n" + missing.joinToString("\n"), missing.isEmpty())
    }
}
