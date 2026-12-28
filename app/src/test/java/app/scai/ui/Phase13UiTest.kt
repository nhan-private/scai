package app.scai.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.Capability
import app.scai.domain.TestCameraSession
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 13 UI: the camera focus-magnifier row appears only when the camera lists its keys and
 * drives the session; the monitor shows the "settings may be out of date" pill when a read fails.
 * Scripted camera (no hardware); renders English and Vietnamese.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Phase13UiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val graph get() = (compose.activity.application as ScaiApplication).graph

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    private fun exists(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun attach(caps: Set<Capability>): TestCameraSession {
        val base = ScriptedCamera.session()
        val cam = TestCameraSession(base.capabilities.value + caps, base.properties.value, liveFrames = base.liveFrames)
        cam.status.value = base.status.value
        compose.runOnIdle { graph.connection.attachForTest(cam) }
        settle(1500); settle()
        return cam
    }

    private fun run(lang: String) {
        graph.settings.setLanguage(lang)
        val cam = attach(setOf(Capability.FOCUS_MAGNIFY, Capability.FOCUS_MAGNIFY_MOVE, Capability.MANUAL_FOCUS_DRIVE))
        compose.tab("Control", lang).performClick(); settle()
        val magnify = compose.onAllNodes(hasText(tr(lang, "Magnify"))).onFirst()
        magnify.performScrollTo()
        compose.onAllNodes(hasText(tr(lang, "The camera enlarges its own picture; each press goes one step further. Not yet verified on a real camera."))).onFirst().performScrollTo(); settle()
        shot("phase13_control_focus_magnifier_$lang")
        compose.reach(magnify, lang).performClick(); settle()
        compose.reach(compose.onAllNodes(hasContentDescription(tr(lang, "Move magnified area left"))).onFirst(), lang).performClick(); settle()
        compose.reach(compose.onAllNodes(hasText(tr(lang, "Exit"))).onFirst(), lang).performClick(); settle()
        assertTrue(cam.calls.toString(), cam.calls.containsAll(listOf("magnifier STEP", "magnifier LEFT", "magnifier EXIT")))

        // A failed settings read: the monitor's quick chips get the out-of-date pill.
        cam.status.value = cam.status.value.copy(propertiesStale = true)
        compose.tab("Monitor", lang).performClick(); settle()
        assertTrue(exists(tr(lang, "Settings could not be read and may have changed")))
        shot("phase13_monitor_stale_settings_$lang")
    }

    @Test fun english() = run("en")
    @Test fun vietnamese() = run("vi")

    @Test fun magnifierHiddenWithoutTheCapability() {
        attach(emptySet())
        compose.tab("Control").performClick(); settle()
        assertTrue(!exists("Magnify") && !exists("Camera focus magnifier"))
    }
}
