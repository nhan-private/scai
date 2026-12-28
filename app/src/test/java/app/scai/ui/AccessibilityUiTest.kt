package app.scai.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.scai.MainActivity
import app.scai.ScaiApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every control on every tab, with a camera attached: it can be named by a screen reader and hit by a finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AccessibilityUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }

    private fun SemanticsNode.name(): String = (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text) +
        // Text fields and sliders are read together with the text beside them.
        children.flatMap { listOf(it.name()) }).filter { it.isNotBlank() }.joinToString(" ")

    @Test fun controlsHaveNamesAndFingerSizedTargets() {
        val graph = (compose.activity.application as ScaiApplication).graph
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        settle(1500); settle()
        val density = compose.activity.resources.displayMetrics.density
        val problems = ArrayList<String>(); var count = 0
        fun look(where: String) {
            for (n in compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()) {
                count++
                val name = n.name(); val touch = n.touchBoundsInRoot
                val w = touch.width / density; val h = touch.height / density
                if (name.isBlank()) problems += "$where: a control without a name at ${n.boundsInRoot}"
                // Cells cut by the end of a row are smaller on screen than in the layout.
                val whole = n.boundsInRoot.width >= n.size.width - 1 && n.boundsInRoot.height >= n.size.height - 1
                if (whole && (w < 43.5f || h < 43.5f)) problems += "$where: \"$name\" can be touched on %.0f × %.0f dp only".format(java.util.Locale.ROOT, w, h)
            }
        }
        for (tab in listOf("Monitor", "Control", "Capture", "Library", "Connect", "Settings")) { compose.tab(tab).performClick(); settle(); look(tab) }
        compose.tab("Monitor").performClick(); settle()
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle(); look("Tools panel")
        println("controls checked: $count")
        assertTrue(problems.distinct().joinToString("\n", "\n"), problems.isEmpty())
    }
}
