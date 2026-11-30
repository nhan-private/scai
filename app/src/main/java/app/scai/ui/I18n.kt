package app.scai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * Lightweight gettext-style localisation. UI strings are written in English and looked up in
 * the Vietnamese table when Vietnamese is active (SCAI 0.3.0 shipped Vietnamese as default).
 * Missing entries fall back to English rather than failing.
 */
val LocalLanguage = staticCompositionLocalOf { "en" }

object I18n {
    fun resolve(stored: String?): String = stored ?: if (Locale.getDefault().language == "vi") "vi" else "en"

    fun translate(lang: String, text: String): String = if (lang == "vi") Vi.table[text] ?: text else text
}

@Composable
@ReadOnlyComposable
fun t(text: String): String = I18n.translate(LocalLanguage.current, text)

@Composable
@ReadOnlyComposable
fun t(text: String, vararg args: Any?): String = String.format(I18n.translate(LocalLanguage.current, text), *args)
