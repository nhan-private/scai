package app.scai.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction

/** [text] as the app shows it in [lang]. Tests name texts in English, so rewording the Vietnamese does not break them. */
fun tr(lang: String, text: String) = I18n.translate(lang, text)

/** A tab of the main navigation, by its English label. */
fun ComposeTestRule.tab(label: String, lang: String = "en"): SemanticsNodeInteraction =
    onAllNodes(hasContentDescription(tr(lang, label)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()

/** Scrolls [node] into view and above the floating tab bar, as a person would before tapping it. */
fun ComposeTestRule.reach(node: SemanticsNodeInteraction, lang: String = "en"): SemanticsNodeInteraction {
    node.performScrollTo()
    val hidden = node.fetchSemanticsNode().boundsInRoot.bottom - tab("Monitor", lang).fetchSemanticsNode().boundsInRoot.top
    if (hidden > 0f) onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onFirst()
        .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, hidden + 24f) }
    waitForIdle()
    return node
}
