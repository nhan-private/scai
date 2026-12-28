package app.scai.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag
import app.scai.domain.TestCameraSession
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.update
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a camera in Sony's protocol 3.00 adds to the screens: who decides the settings with a dial, values without a name, and the way back to 2.00. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ProtocolUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as ScaiApplication
    private lateinit var cam: TestCameraSession
    private var lang = "vi"

    @After fun back() { app.graph.settings.setNewestProtocol(true); app.graph.settings.setLanguage("en") }

    private fun s(text: String) = tr(lang, text)
    private fun settle(ms: Long = 500) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    private fun shown(text: String) = compose.onAllNodes(hasText(s(text), substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/protocol_$name.png")
    private fun find(text: String) { compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(s(text), substring = true)); settle(200) }

    /** Presses what is there, also where the tab bar floats above it: a person scrolls a little further first. */
    private fun press(text: String) { compose.onAllNodes(hasText(s(text)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(1200) }

    private val phone = PropOption("1", "Application", ValueTag.PRIORITY_PHONE); private val camera = PropOption("0", "Camera", ValueTag.PRIORITY_CAMERA)

    /** The camera decides at first: its dial settings are shown but locked, as on an α1 II. */
    private fun attach() {
        val locked = setOf(PropId.EXPOSURE_MODE, PropId.EXPOSURE_COMP, PropId.FOCUS_MODE, PropId.DRIVE_MODE)
        val priority = CameraProp(PropId.CONTROL_PRIORITY, "0xD25A", "Priority (camera / application)", camera.label, camera.key, listOf(camera, phone), true, true, currentTag = camera.tag)
        val nameless = (1..3).map { CameraProp(PropId.OTHER, "0xD1B$it", "Property 0xD1B$it", "$it", "$it", emptyList(), false, true, known = false) }
        cam = ScriptedCamera.session(model = "ILCE-1M2")
        fun lock(on: Boolean) = cam.properties.update { l -> l.map { if (it.id in locked) it.copy(writable = !on) else it } }
        cam.properties.value = cam.properties.value + priority + nameless; lock(true)
        cam.applySets = true; cam.onSet = { id, key -> if (id == PropId.CONTROL_PRIORITY) lock(key == camera.key) }
        app.graph.settings.setLanguage(lang)
        compose.runOnIdle { app.graph.connection.attachForTest(cam) }; settle(1500)
        compose.tab("Control", lang).performClick(); settle(900)
    }

    @Test fun thePersonHandsTheDialsOverAndBack() {
        attach()
        find("The camera decides some settings"); shot("camera_decides_vi")
        assertTrue("names what is locked", compose.onAllNodes(hasText("Bù phơi sáng", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertFalse("nothing is taken over by itself", cam.calls.any { it.startsWith("set 0xD25A") })
        press("Change from the phone")
        assertTrue(cam.calls.toString(), "set 0xD25A=1" in cam.calls); find("SCAI decides the camera's settings"); shot("phone_decides_vi")
        press("Give it back to the camera")
        assertTrue(cam.calls.toString(), "set 0xD25A=0" in cam.calls); find("The camera decides some settings")
    }

    @Test fun valuesWithoutANameStayFolded() {
        lang = "en"; attach()
        compose.onAllNodes(hasText("All settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst().performClick(); settle(700)
        find("Unexplained values"); assertTrue(shown("The camera also reports 3 values")); assertFalse(shown("Property 0xD1B1")); shot("unexplained_en")
        press("Show them"); find("0xD1B1"); shot("unexplained_open_en")
        find("Hide them"); press("Hide them"); assertFalse(shown("0xD1B1"))
    }

    @Test fun theWayBackToTheOldProtocol() {
        app.graph.settings.setLanguage(lang); settle(); compose.tab("Settings", lang).performClick(); settle(900)
        assertTrue(app.graph.settings.current.newestProtocol)
        compose.onAllNodes(hasText(s("Newest Sony protocol"))).onFirst().performScrollTo(); press("Newest Sony protocol")
        assertEquals(false, app.graph.settings.current.newestProtocol); shot("switch_vi")
        press("Newest Sony protocol"); assertTrue(app.graph.settings.current.newestProtocol)
    }
}
