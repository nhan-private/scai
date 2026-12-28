package app.scai.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.scai.MainActivity
import app.scai.ScaiApplication
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Back gesture closes what is open, leaves full screen, returns to the main page, and only then leaves the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BackTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle(ms: Long = 500) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertFalse("the app is still open", compose.activity.isFinishing) }
    private fun tab(name: String) = compose.onAllNodes(hasContentDescription(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()
    private fun named(name: String) = compose.onAllNodes(hasContentDescription(name)).onFirst()
    private fun nothingLeftForBack() = compose.runOnUiThread { assertFalse(compose.activity.onBackPressedDispatcher.hasEnabledCallbacks()) }

    @Test fun withoutACameraBackReturnsToConnect() {
        settle(); tab("Connect").assertIsSelected(); nothingLeftForBack()
        tab("Settings").performClick(); settle(); tab("Settings").assertIsSelected()
        back(); tab("Connect").assertIsSelected(); nothingLeftForBack()
    }

    @Test fun withACameraBackKeepsTheMonitorOpen() {
        val graph = (compose.activity.application as ScaiApplication).graph
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        settle(1500); settle(); tab("Monitor").assertIsSelected(); nothingLeftForBack()
        named("Monitoring tools").performClick(); settle()
        named("Full screen").performClick(); settle(); named("Leave full screen").assertExists()
        back(); named("Leave full screen").assertExists("the first Back closes the panel only")
        back(); named("Full screen").assertExists(); tab("Monitor").assertIsSelected(); nothingLeftForBack()
        tab("Capture").performClick(); settle()
        back(); tab("Monitor").assertIsSelected(); nothingLeftForBack()
    }
}
