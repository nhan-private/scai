package app.scai.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.domain.TestCameraSession
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Live View with a camera that has no mode dial: where the modes, the shutter and the record button are, and what a tap does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class ModeDialUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var cam: TestCameraSession
    private val graph get() = (compose.activity.application as ScaiApplication).graph
    private val density get() = compose.activity.resources.displayMetrics.density

    private fun settle(ms: Long = 500) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    private fun attach(session: TestCameraSession, lang: String = "en") {
        graph.settings.setLanguage(lang)
        cam = session; compose.runOnIdle { graph.connection.attachForTest(cam) }; settle(1200); settle()
    }
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/mode_$name.png")
    private fun node(description: String) = compose.onAllNodes(hasContentDescription(description)).onFirst()
    private fun has(description: String) = compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    private fun bounds(description: String) = node(description).fetchSemanticsNode().boundsInRoot
    private fun selected(description: String) = node(description).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
    private fun tap(description: String) { node(description).also { runCatching { it.performScrollTo() } }.performClick(); settle() }

    @Test fun theLargeButtonFollowsTheMode() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.M")); shot("fx30_photo")
        val middle = compose.onRoot().fetchSemanticsNode().size.width / 2f
        assertTrue(selected("Manual exposure (M)")); assertEquals("the shutter is in the middle", middle, bounds("Shutter button").center.x, 3f)
        assertTrue("and larger than the record button", bounds("Shutter button").width > bounds("Start recording").width * 1.2f)
        assertTrue("the modes lie above it", bounds("Manual exposure (M)").bottom <= bounds("Shutter button").top)
        tap("Video"); shot("fx30_video")
        assertEquals("expo.movie.M", graph.modes.dial.value!!.current!!.current!!.tag)
        assertEquals("now the record button is", middle, bounds("Start recording").center.x, 3f); assertTrue(bounds("Start recording").width > bounds("Shutter button").width * 1.2f)
        tap("Video: F"); assertEquals("expo.movie.F", graph.modes.dial.value!!.current!!.current!!.tag)
        tap("Slow and quick motion (S&Q)"); shot("fx30_sq")
        assertEquals("expo.sq.F", graph.modes.dial.value!!.current!!.current!!.tag)
        // Recording: both buttons stay, and no other mode is sent.
        compose.mainClock.autoAdvance = false // the recording light never stops blinking
        tap("Start recording"); val sent = cam.calls.size
        tap("Program auto (P)"); assertEquals(sent, cam.calls.size); assertTrue(has("Stop recording")); shot("fx30_recording")
    }

    @Test fun aModeOnlyOnTheCameraSaysSo() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.A"))
        node("Memory recall (MR)").performScrollTo()
        assertEquals("Stored settings (MR) can only be recalled on the camera.", node("Memory recall (MR)").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        tap("Memory recall (MR)"); assertTrue(cam.calls.none { it.startsWith("set") })
        assertTrue(compose.onAllNodes(hasText("Stored settings (MR) can only be recalled on the camera.", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun scenesInVietnamese() {
        attach(ScriptedCamera.withoutDial("ZV-E10", "expo.scene.sunset"), "vi"); shot("zve10_scene_vi")
        assertTrue(selected("Chọn cảnh"))
        assertTrue(selected("Cảnh: Hoàng hôn")); tap("Cảnh: Chân dung"); shot("zve10_portrait_vi")
        assertEquals("expo.scene.portrait", graph.modes.dial.value!!.current!!.current!!.tag)
    }

    @Test fun aCameraWithAModeDialHasNoStrip() {
        attach(ScriptedCamera.session(model = "ILCE-7M4"))
        assertFalse(has("Program auto (P)")); assertTrue(has("Shutter button") && has("Start recording") && has("Open the library")); shot("a7iv")
    }

    @Test @Config(qualifiers = "w851dp-h393dp-land-xhdpi") fun sideways() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("land")
        assertFalse("no strip where the picture needs the height", has("Program auto (P)"))
        val height = compose.onRoot().fetchSemanticsNode().size.height
        for (n in listOf("Shooting mode: Video\u00A0· M", "Shutter button", "Start recording", "Open the library")) bounds(n).let { assertTrue("$n is on the screen: $it", it.top >= 0 && it.bottom <= height && it.height > 40 * density) }
        tap("Shooting mode: Video\u00A0· M"); shot("land_panel")
        tap("S&Q: P"); assertEquals("expo.sq.P", graph.modes.dial.value!!.current!!.current!!.tag)
    }

    @Test @Config(qualifiers = "w1180dp-h820dp-land-mdpi") fun tabletSideways() {
        attach(ScriptedCamera.withoutDial("ZV-E1", "expo.movie.auto")); shot("tablet_land")
        assertTrue(selected("Video"))
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallPhone() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("small")
        tap("Shooting mode: Video\u00A0· M"); shot("small_panel"); assertTrue(has("Video: P"))
    }

    @Test @Config(qualifiers = "w393dp-h420dp-port-xhdpi") fun splitScreen() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("split")
        val r = compose.onRoot().fetchSemanticsNode().size
        for (n in listOf("Shutter button", "Start recording")) bounds(n).let { assertTrue("$n: $it", it.right <= r.width && it.bottom <= r.height) }
    }

    @Test fun largeText() {
        android.provider.Settings.System.putFloat(compose.activity.contentResolver, android.provider.Settings.System.FONT_SCALE, 2f)
        org.robolectric.RuntimeEnvironment.setFontScale(2f); compose.activityRule.scenario.recreate(); settle()
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M"), "vi"); shot("large_text")
        val r = compose.onRoot().fetchSemanticsNode().size
        for (n in listOf("Nút chụp", "Bắt đầu ghi hình")) bounds(n).let { assertTrue("$n: $it", it.right <= r.width && it.bottom <= r.height) }
    }

    @Test fun captureTab() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.M"))
        compose.onAllNodes(hasText("Capture")).onFirst().performClick(); settle(); shot("capture")
        assertTrue(selected("Manual exposure (M)")); tap("Video"); assertTrue(has("Start recording")); shot("capture_video"); settle(); shot("capture_video2")
    }
}
