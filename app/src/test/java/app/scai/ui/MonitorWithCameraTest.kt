package app.scai.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.scai.MainActivity
import app.scai.ScaiApplication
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
 * Renders the real app (MainActivity) with a scripted camera attached (see [ScriptedCamera]):
 * the monitor screen in both orientations and the adjustment panels, and checks that the panels
 * drive the camera through the same actions as the Control tab.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MonitorWithCameraTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var cam: TestCameraSession

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }

    private fun attach() {
        val graph = (compose.activity.application as ScaiApplication).graph
        cam = ScriptedCamera.session()
        compose.runOnIdle { graph.connection.attachForTest(cam) }
        settle(1500); settle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    private fun cell(prefix: String) = compose.onAllNodes(hasContentDescription(prefix, substring = true)).onFirst().also { runCatching { it.performScrollTo() } }

    @Test fun monitorPortrait() {
        attach(); shot("step8_monitor_portrait")
        cell("ISO: ").performClick(); settle(); shot("step8_panel_iso")
        cell("Shutter speed: ").performClick(); settle(); shot("step8_panel_shutter")
        cell("White balance: ").performClick(); settle(); shot("step8_panel_wb")
        cell("Drive mode: ").performClick(); settle(); shot("step8_panel_drive")
        cell("Exposure mode: ").performClick(); settle(); shot("step8_panel_mode")
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun monitorLandscape() {
        attach(); shot("step8_monitor_landscape")
        cell("Aperture: ").performClick(); settle(); shot("step8_panel_aperture_land")
    }

    @Test fun uiShowsTheAttachedCameraNotAnEarlierOne() {
        attach()
        // Each test attaches a fresh camera at ISO 800; an earlier test changes ISO on its own camera.
        compose.onAllNodes(hasContentDescription("ISO: 800")).onFirst().assertExists()
    }

    @Test fun panelValuesAreSentToTheCamera() {
        attach()
        cell("ISO: ").performClick(); settle()
        compose.onAllNodes(hasContentDescription("Next value")).onFirst().performClick(); settle()
        cell("Metering mode: ").performClick(); settle()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Spot (standard)")).onFirst().performClick(); settle()
        val calls = cam.calls.toList()
        assertTrue(calls.toString(), calls.any { it.startsWith("set 0xD21E=") })   // ISO next value
        assertTrue(calls.toString(), calls.any { it.startsWith("set 0x500B=") })   // metering mode
    }
}
