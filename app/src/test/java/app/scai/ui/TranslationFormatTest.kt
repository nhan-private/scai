package app.scai.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A translated format text must take the same arguments as the English one; otherwise `t(text, args)` throws at
 * runtime (e.g. an unescaped "18% grey" parses as "% g").
 */
class TranslationFormatTest {
    private val spec = Regex("%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?([a-zA-Z%])")

    private fun specs(s: String) = spec.findAll(s).map { it.value }.filter { it != "%%" }.toList()

    @Test fun vietnameseFormatTextsMatchEnglish() {
        var checked = 0
        for ((en, vi) in Vi.table) {
            // Only texts used as formats carry specifiers; a plain text may hold a bare "75%".
            if (specs(en).isEmpty() && specs(vi).isEmpty()) continue
            assertEquals("Format arguments differ for \"$en\"", specs(en), specs(vi))
            val args = specs(en).map { when (it.last()) { 'd' -> 7; 'f' -> 1.5; else -> "x" } }.toTypedArray<Any>()
            for (text in listOf(en, vi)) String.format(I18n.locale("vi"), text, *args) // throws if a % is not escaped
            checked++
        }
        assertTrue("format texts checked: $checked", checked > 40)
    }

    /** Numbers that SCAI works out take the decimal sign of the language, also inside a sentence. */
    @Test fun numbersAreWrittenInTheLanguage() {
        assertEquals(listOf("5.6", "29.97"), listOf(I18n.decimal("en", 5.6f), I18n.decimal("en", 29.97, 2)))
        assertEquals(listOf("5,6", "29,97"), listOf(I18n.decimal("vi", 5.6f), I18n.decimal("vi", 29.97, 2)))
        val fixed = Regex("\\bt\\(\"[^\"]*\", [^)]*String\\.format\\(Locale\\.US")
        val wrong = File("src/main/java/app/scai/ui").walkTopDown().filter { it.extension == "kt" }
            .flatMap { f -> f.readLines().filter(fixed::containsMatchIn).map { "${f.name}: ${it.trim()}" } }.toList()
        assertEquals("use decimal()", emptyList<String>(), wrong)
    }

    @Test fun exposureCaptionFormatsInBothLanguages() {
        val en = "against 18%% grey (%s)"
        assertEquals("against 18% grey (S-Log3)", String.format(en, "S-Log3"))
        assertEquals("so với xám 18% (S-Log3)", String.format(I18n.translate("vi", en), "S-Log3"))
    }
}
