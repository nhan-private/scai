package app.scai.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst

/** [text] as the app shows it in [lang]. Tests name texts in English, so rewording the Vietnamese does not break them. */
fun tr(lang: String, text: String) = I18n.translate(lang, text)

/** A tab of the main navigation, by its English label. */
fun ComposeTestRule.tab(label: String, lang: String = "en"): SemanticsNodeInteraction =
    onAllNodes(hasContentDescription(tr(lang, label)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()
