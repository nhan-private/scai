package app.scai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.scai.core.media.LocalMediaRepository
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight gettext-style localisation. UI strings are written in English and looked up in
 * the Vietnamese table when Vietnamese is active (SCAI 0.3.0 shipped Vietnamese as default).
 * Missing entries fall back to English rather than failing.
 */
val LocalLanguage = staticCompositionLocalOf { "en" }

object I18n {
    fun resolve(stored: String?): String = stored ?: if (Locale.getDefault().language == "vi") "vi" else "en"

    /** Numbers inside sentences follow the language of the sentence, not the phone's. */
    fun locale(lang: String): Locale = if (lang == "vi") VIETNAMESE else Locale.US
    private val VIETNAMESE = Locale.forLanguageTag("vi-VN")

    fun translate(lang: String, text: String): String {
        if (lang != "vi" || text.isEmpty()) return text
        Vi.table[text]?.let { return it }
        for ((re, template) in Vi.patterns) {
            val m = re.matchEntire(text) ?: continue
            return PLACEHOLDER.replace(template) { p ->
                val g = m.groupValues.getOrNull(p.groupValues[2].toInt()).orEmpty()
                if (p.groupValues[1] == "t") translate(lang, g) else g
            }.trim()
        }
        // Messages built from several sentences ("Recording stopped. Movie saved…"): translate each.
        val parts = SENTENCE.split(text)
        if (parts.size > 1) {
            val translated = parts.map { translate(lang, it) }
            if (translated != parts) return translated.joinToString(" ")
        }
        return text
    }

    // Android's regex engine (ICU) rejects a bare "}": it must be escaped. The desktop JVM accepts it, so
    // unit tests alone cannot catch this (it crashed every launch in 0.6.0–0.6.6); see AndroidRegexTest.
    private val PLACEHOLDER = Regex("\\{(t?)(\\d)\\}")
    private val SENTENCE = Regex("(?<=\\.) (?=[A-Z0-9])")
}

@Composable
@ReadOnlyComposable
fun t(text: String): String = I18n.translate(LocalLanguage.current, text)

@Composable
@ReadOnlyComposable
fun t(text: String, vararg args: Any?): String = LocalLanguage.current.let { String.format(I18n.locale(it), I18n.translate(it, text), *args) }

/** File sizes and dates written the way the app's language writes them. */
@Composable
@ReadOnlyComposable
fun fileSize(bytes: Long): String = LocalMediaRepository.formatBytes(bytes, I18n.locale(LocalLanguage.current))

@Composable
fun dateTime(millis: Long, short: Boolean = false): String {
    val lang = LocalLanguage.current
    val format = remember(lang, short) { DateFormat.getDateTimeInstance(if (short) DateFormat.SHORT else DateFormat.MEDIUM, DateFormat.SHORT, I18n.locale(lang)) }
    return format.format(Date(millis))
}
