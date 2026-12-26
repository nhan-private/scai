package app.scai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.scai.core.ptp.PtpObjectInfo
import app.scai.core.media.LocalMediaRepository
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight gettext-style localisation: texts are written in English in the code and looked up in [Vi] when
 * Vietnamese is active. A text without an entry stays in English rather than failing; TranslationCoverageTest
 * makes sure that does not happen for anything the app itself writes. How the Vietnamese is written:
 * docs/localization/README.md.
 */
val LocalLanguage = staticCompositionLocalOf { "en" }

object I18n {
    fun resolve(stored: String?): String = stored ?: if (Locale.getDefault().language == "vi") "vi" else "en"

    /** Numbers inside sentences follow the language of the sentence, not the phone's. */
    fun locale(lang: String): Locale = if (lang == "vi") VIETNAMESE else Locale.US

    /** A number that SCAI has worked out: 5,6 in Vietnamese. What the camera shows stays as it is there (F2.8, +0.3 EV). */
    fun decimal(lang: String, value: Number, digits: Int = 1): String = String.format(locale(lang), "%.${digits}f", value.toDouble())
    private val VIETNAMESE = Locale.forLanguageTag("vi-VN")

    /** A text written by SCAI, in the language [lang]. Texts with changing parts ("Copying 3 files") are put together from patterns. */
    fun translate(lang: String, text: String): String {
        if (lang != "vi" || text.isEmpty()) return text
        return Vi.table[text] ?: texts.getOrPut(text) { compose(text) }
    }

    /**
     * A value the camera reports, such as "Daylight" or "Self-timer 10 s ×3". Numbers, letters printed on the
     * camera (P, AF-C, F2.8) and values without an entry stay exactly as the camera gives them.
     */
    fun value(lang: String, label: String): String {
        if (lang != "vi" || label.none { it.isLetter() }) return label
        return Vi.values[label] ?: values.getOrPut(label) { fill(Vi.valuePatterns, label) ?: translate(lang, label) }
    }

    private fun vi(text: String) = translate("vi", text)

    private fun compose(text: String): String {
        entry(text)?.let { return it }
        // "Capture: The camera is busy. Try again in a moment." – what was being done, then what happened.
        LABELLED.matchEntire(text)?.let { m ->
            val (label, rest) = m.destructured
            val name = vi(label); val said = vi(rest)
            if (name != label || said != rest) return "$name: $said"
        }
        return sentences(text) ?: dotted(text) ?: text
    }

    /** What [Vi] has for exactly this text: an entry, a pattern, or the same sentence without its full stop. */
    private fun entry(text: String): String? = known(text) ?: if (text.endsWith(".")) known(text.dropLast(1))?.let { "$it." } else null
    private fun known(text: String): String? = Vi.table[text] ?: fill(Vi.patterns, text)

    /** Messages joined from several texts: the longest runs of sentences that [Vi] knows, one after the other. */
    private fun sentences(text: String): String? {
        val all = SENTENCE.split(text)
        if (all.size < 2) return null
        val out = ArrayList<String>()
        var from = 0
        while (from < all.size) {
            var to = all.size
            var hit: String? = null
            while (to > from) { hit = entry(all.subList(from, to).joinToString(" ")); if (hit != null) break; to-- }
            if (hit == null) to = from + 1
            out += hit ?: vi(all[from])
            from = to
        }
        return out.joinToString(" ").takeIf { it != text }
    }

    /** "Gallery · Pictures/SCAI" */
    private fun dotted(text: String): String? {
        val parts = DOT.split(text)
        return if (parts.size < 2) null else parts.joinToString(" · ") { vi(it) }.takeIf { it != text }
    }

    /** The first pattern that fits, with its parts filled in: {1} as it is, {t1} translated, {v1} as a camera value. */
    private fun fill(patterns: List<Pair<Regex, String>>, text: String): String? {
        for ((re, template) in patterns) {
            val m = re.matchEntire(text) ?: continue
            return PLACEHOLDER.replace(template) { p ->
                val part = m.groupValues.getOrNull(p.groupValues[2].toInt()).orEmpty()
                when (p.groupValues[1]) { "t" -> vi(part); "v" -> value("vi", part); else -> part }
            }.trim()
        }
        return null
    }

    // Texts with changing parts are asked for again on every redraw: remember the most recent ones.
    private val texts = Recent(400)
    private val values = Recent(400)

    private class Recent(private val max: Int) {
        private val map = object : LinkedHashMap<String, String>(64, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > max
        }
        fun getOrPut(key: String, make: () -> String): String {
            synchronized(map) { map[key] }?.let { return it }
            return make().also { synchronized(map) { map[key] = it } }
        }
    }

    // Android's regex engine (ICU) rejects a bare "}": it must be escaped. The desktop JVM accepts it, so
    // unit tests alone cannot catch this (it crashed every launch in 0.6.0–0.6.6); see AndroidRegexTest.
    private val PLACEHOLDER = Regex("\\{([tv]?)(\\d)\\}")
    private val LABELLED = Regex("([^:.]{2,40}): (.+)", RegexOption.DOT_MATCHES_ALL)
    private val SENTENCE = Regex("(?<=\\.) (?=[A-Z0-9])")
    private val DOT = Regex(" · ")
}

@Composable
@ReadOnlyComposable
fun t(text: String): String = I18n.translate(LocalLanguage.current, text)

@Composable
@ReadOnlyComposable
fun t(text: String, vararg args: Any?): String = LocalLanguage.current.let { String.format(I18n.locale(it), I18n.translate(it, text), *args) }

/** A value the camera reports, in the app's language; see [I18n.value]. */
@Composable
@ReadOnlyComposable
fun cameraValue(label: String): String = I18n.value(LocalLanguage.current, label)

/** Between short facts on one line. The no-break space keeps the dot at the end of a line, never at the start of the next one. */
const val FACTS = "\u00A0· "

/** File sizes and dates written the way the app's language writes them. */
@Composable
@ReadOnlyComposable
fun fileSize(bytes: Long): String = if (bytes == PtpObjectInfo.SIZE_4GB_OR_MORE) "> 4 GB" else LocalMediaRepository.formatBytes(bytes, I18n.locale(LocalLanguage.current))

/** See [I18n.decimal]. */
@Composable
@ReadOnlyComposable
fun decimal(value: Number, digits: Int = 1): String = I18n.decimal(LocalLanguage.current, value, digits)

@Composable
fun dateTime(millis: Long, short: Boolean = false): String {
    val lang = LocalLanguage.current
    val format = remember(lang, short) { DateFormat.getDateTimeInstance(if (short) DateFormat.SHORT else DateFormat.MEDIUM, DateFormat.SHORT, I18n.locale(lang)) }
    return format.format(Date(millis))
}
