package app.scai.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A translated format string must take the same arguments as the English one; otherwise
 * `t(text, args)` throws at runtime (e.g. an unescaped "18% grey" parses as "% g").
 */
class TranslationFormatTest {
    private val spec = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")

    private fun specs(s: String) = spec.findAll(s).map { it.value }.filter { it != "%%" }.toList()

    @Test fun vietnameseFormatStringsMatchEnglish() {
        for ((en, vi) in Vi.table) {
            // Only strings that are used as format strings carry specifiers; compare when either does.
            if (specs(en).isEmpty() && specs(vi).isEmpty()) continue
            assertEquals("Format arguments differ for \"$en\"", specs(en), specs(vi))
        }
    }

    @Test fun exposureCaptionFormatsInBothLanguages() {
        val en = "vs 18%% grey (%s, average of linear light)"
        assertEquals("vs 18% grey (S-Log3, average of linear light)", String.format(en, "S-Log3"))
        String.format(I18n.translate("vi", en), "S-Log3")
    }
}
