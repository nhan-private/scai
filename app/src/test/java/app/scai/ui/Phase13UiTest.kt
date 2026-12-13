package app.scai.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
    private fun tab(label: String) = compose.onAllNodes(hasContentDescription(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()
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
        val vi = lang == "vi"
        val cam = attach(setOf(Capability.FOCUS_MAGNIFY, Capability.FOCUS_MAGNIFY_MOVE, Capability.MANUAL_FOCUS_DRIVE))
        tab("Control").performClick(); settle()
        val magnify = compose.onAllNodes(hasText(if (vi) "Phóng to" else "Magnify")).onFirst()
        magnify.performScrollTo()
        compose.onAllNodes(hasText(if (vi) "Chưa được kiểm chứng" else "Not yet verified", substring = true)).onFirst().performScrollTo(); settle()
        shot("phase13_control_focus_magnifier_$lang")
        magnify.performScrollTo().performClick(); settle()
        compose.onAllNodes(hasContentDescription(if (vi) "Dời vùng phóng to sang trái" else "Move magnified area left")).onFirst().performScrollTo().performClick(); settle()
        compose.onAllNodes(hasText(if (vi) "Thoát" else "Exit")).onFirst().performScrollTo().performClick(); settle()
        assertTrue(cam.calls.toString(), cam.calls.containsAll(listOf("magnifier STEP", "magnifier LEFT", "magnifier EXIT")))

        // A failed settings read: the monitor's quick chips get the out-of-date pill.
        cam.status.value = cam.status.value.copy(propertiesStale = true)
        tab("Monitor").performClick(); settle()
        assertTrue(exists(if (vi) "Không đọc được thông số máy ảnh" else "Camera settings could not be read"))
        shot("phase13_monitor_stale_settings_$lang")
    }

    @Test fun english() = run("en")
    @Test fun vietnamese() = run("vi")

    @Test fun magnifierHiddenWithoutTheCapability() {
        attach(emptySet())
        tab("Control").performClick(); settle()
        assertTrue(!exists("Magnify") && !exists("CAMERA FOCUS MAGNIFIER"))
    }
}
