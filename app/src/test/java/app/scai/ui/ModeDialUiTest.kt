package app.scai.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.domain.TestCameraSession
import app.scai.settings.ScopePosition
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

    /** The second row comes with the camera's answer. If it pushed the modes away, a quick second tap would hit that row instead of a mode. */
    @Test fun theModesStayWhereTheyAre() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.M"))
        val strip = bounds("Video"); assertFalse(has("Video: P"))
        fun inPlace(what: String) { assertEquals(what, strip.top, bounds("Video").top, .5f); assertEquals(what, strip.bottom, bounds("Video").bottom, .5f) }
        tap("Video"); inPlace("in Video"); assertTrue("the second row is above the modes", bounds("Video: P").bottom <= bounds("Video").top)
        tap("Slow and quick motion (S&Q)"); inPlace("in S&Q"); assertTrue(has("S&Q: P"))
        tap("Aperture priority (A)"); inPlace("in A"); assertFalse(has("Video: P"))
        // On the Capture page everything hangs from the top: there the second row is below the shutter, which would jump otherwise.
        compose.onAllNodes(hasText("Capture")).onFirst().performClick(); settle()
        val modes = bounds("Video").top; val button = bounds("Shutter button").top; tap("Video")
        assertEquals("the modes on the Capture page", modes, bounds("Video").top, .5f); assertEquals("its large button", button, bounds("Start recording").top, .5f)
        assertTrue(bounds("Video: P").top >= bounds("Start recording").bottom)
    }

    /** The strip turns with the tap and then rests. If it turned when the camera answers, it would move just when the next tap comes. */
    @Test fun theStripTurnsWithTheTap() {
        attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.P")); cam.setLatencyMs = { 4000 }
        fun places() = listOf("Aperture priority (A)", "Video", "Slow and quick motion (S&Q)").map { bounds(it) }
        val before = places()
        node("Video").performClick(); settle(300)
        assertEquals("the camera has not answered yet", "expo.P", graph.modes.dial.value!!.current!!.current!!.tag); assertFalse(selected("Video"))
        val turned = places(); shot("on_its_way")
        assertTrue("the strip has turned: $before $turned", turned[0].left < before[0].left - 10)
        Thread.sleep(4200); settle(); assertTrue(selected("Video"))
        // The letters of the chosen mode are a little bolder, which makes a pixel or two.
        turned.zip(places()).forEach { (then, now) -> assertEquals("and does not move again", then.left, now.left, 3f) }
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
        column("Full screen", "Shooting mode: Video\u00A0· M", "Shutter button", "Start recording", "Open the library")
        tap("Shooting mode: Video\u00A0· M"); shot("land_panel")
        tap("S&Q: P"); assertEquals("expo.sq.P", graph.modes.dial.value!!.current!!.current!!.tag)
    }

    /** One below the other on one axis, none over another, all on the screen. */
    private fun column(vararg names: String) {
        val r = names.map { it to bounds(it) }; val screen = compose.onRoot().fetchSemanticsNode().size
        r.forEach { (n, b) -> assertEquals("$n stands on the axis: $r", r[0].second.center.x, b.center.x, 1.5f); assertTrue("$n is on the screen: $b", b.top >= 0 && b.bottom <= screen.height && b.right <= screen.width) }
        r.zipWithNext { (n, b), (m, c) -> assertTrue("$m stands clear of $n: $c under $b", c.top >= b.bottom + 4 * density) }
    }

    /** Many phones are only 360 dp high when held sideways, and the bars of the system take a part of that. */
    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi") fun lowPhoneSideways() {
        bars(top = 24, bottom = 0); attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("land_low")
        column("Full screen", "Shooting mode: Video\u00A0· M", "Shutter button", "Start recording", "Open the library")
        bars(top = 24, bottom = 24); settle(); shot("land_low_bars")
        column("Full screen", "Shooting mode: Video\u00A0· M", "Shutter button", "Start recording", "Open the library")
        toolsWhole("two bars")
        // A note under the bar takes height as well: the graphs give way, never the buttons.
        tap("Enlarge to check focus"); shot("land_low_note"); toolsWhole("a note"); graphsClear("a note")
        bars(top = 28, bottom = 48); settle(); shot("land_low_buttons"); toolsWhole("a note and the three buttons of the system")
        column("Full screen", "Shooting mode: Video\u00A0· M", "Shutter button", "Start recording")
        tap("Enlarge to check focus")
        graph.settings.updateMonitor { it.withScope(1, true).withScope(2, true).copy(scopePosition = ScopePosition.TopStart) }; settle(); shot("land_low_top")
        toolsWhole("graphs at the top"); graphsClear("graphs at the top")
    }

    /** Larger letters and a window that is only a part of the screen. */
    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi", fontScale = 1.5f) fun lowPhoneSidewaysLargeText() {
        bars(top = 24, bottom = 24); attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("land_low_large"); toolsWhole("large text")
        column("Full screen", "Shooting mode: Video\u00A0· M", "Shutter button", "Start recording")
        tap("Enlarge to check focus"); shot("land_low_large_note"); toolsWhole("large text and a note")
    }

    @Test @Config(qualifiers = "w393dp-h430dp-xhdpi") fun halfAScreen() {
        bars(top = 24, bottom = 0); attach(ScriptedCamera.withoutDial("ILME-FX30", "expo.movie.M")); shot("half"); toolsWhole("half a screen", "Monitoring tools", "Shutter button", "Start recording")
        // The row of tools scrolls to the one that is tapped.
        tap("Enlarge to check focus"); shot("half_note"); toolsWhole("half a screen and a note", "Enlarge to check focus", "Shutter button", "Start recording")
    }

    private fun toolsWhole(where: String, vararg buttons: String = arrayOf("Monitoring tools", "Lock the screen")) {
        val screen = compose.onRoot().fetchSemanticsNode().size
        for (n in buttons) { val b = bounds(n); assertTrue("$where: $n keeps its size: $b", b.height >= 39 * density && b.width >= 39 * density && b.bottom <= screen.height) }
    }

    private fun graphsClear(where: String) {
        val bar = compose.onAllNodes(hasText("ILME-FX30")).onFirst().fetchSemanticsNode().boundsInRoot
        for (n in compose.onAllNodes(hasText("Histogram")).fetchSemanticsNodes()) assertTrue("$where: the graph ${n.boundsInRoot} is clear of the bar $bar", n.boundsInRoot.top >= bar.bottom)
    }

    private fun bars(top: Int, bottom: Int) {
        val dp = { v: Int -> (v * density).toInt() }; val type = WindowInsetsCompat.Type.statusBars(); val nav = WindowInsetsCompat.Type.navigationBars()
        val insets = WindowInsetsCompat.Builder().setInsets(type, Insets.of(0, dp(top), 0, 0)).setInsets(nav, Insets.of(0, 0, 0, dp(bottom))).build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets) }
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
