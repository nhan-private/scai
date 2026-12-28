package app.scai.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import app.scai.ui.icons.Glyph
import app.scai.ui.screens.ShutterButton
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Buttons that act while they are held: the camera must always get the release, a keyboard and a screen reader must be able to
 * use them, and a control reached with the keyboard must be easy to see.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HeldButtonsTest {
    @get:Rule val compose = createComposeRule()
    private val calls = mutableListOf<String>()
    private var there by mutableStateOf(true)

    private object Keyboard : InputModeManager {
        override val inputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = true
    }

    private fun show(keyboard: Boolean = false, content: @Composable () -> Unit) = compose.setContent {
        ScaiTheme(ScaiUi()) { CompositionLocalProvider(LocalInputModeManager provides if (keyboard) Keyboard else LocalInputModeManager.current) { if (there) content() } }
    }

    private fun af(keyboard: Boolean = false) = show(keyboard) { HoldButton("AF", "Hold to focus", { calls += "down" }, { calls += "up" }) }

    private fun shutter(burst: Boolean, keyboard: Boolean = false) = show(keyboard) {
        ShutterButton(video = false, recording = false, busy = false, enabled = true, onTap = { calls += "photo" }, onHold = if (burst) { { calls += if (it) "burst on" else "burst off" } } else null)
    }

    /** Turning the phone or leaving the screen takes the button away under the finger. */
    private fun takeAway() { there = false; compose.waitForIdle() }

    @Test fun theFocusButtonIsReleasedWhenItGoesAwayUnderTheFinger() {
        af()
        compose.onNodeWithContentDescription("Hold to focus").performTouchInput { down(center) }
        compose.runOnIdle { assertEquals(listOf("down"), calls) }
        takeAway()
        assertEquals(listOf("down", "up"), calls)
    }

    @Test fun aBurstEndsWhenTheShutterGoesAwayUnderTheFinger() {
        shutter(burst = true)
        compose.onNodeWithContentDescription("Shutter button").performTouchInput { down(center); advanceEventTime(900) }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle { assertEquals(listOf("burst on"), calls) }
        takeAway()
        assertEquals(listOf("burst on", "burst off"), calls)
    }

    /** Some cameras report other functions while they shoot; the finger must still end the burst. */
    @Test fun aBurstEndsWhenTheCameraStopsOfferingItMeanwhile() {
        var offered by mutableStateOf(true)
        show { ShutterButton(video = false, recording = false, busy = false, enabled = true, onTap = { calls += "photo" }, onHold = if (offered) { { calls += if (it) "burst on" else "burst off" } } else null) }
        val button = compose.onNodeWithContentDescription("Shutter button")
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle { offered = false }
        compose.waitForIdle()
        assertEquals("the finger is still down", listOf("burst on"), calls)
        button.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf("burst on", "burst off"), calls) }
        button.performTouchInput { longClick(durationMillis = 900) }
        compose.runOnIdle { assertEquals(listOf("burst on", "burst off", "photo"), calls) }
    }

    @Test fun anEnterKeyThatIsStillDownWhenTheShutterGoesAwayTakesNoPhoto() {
        shutter(burst = false, keyboard = true)
        val button = compose.onNodeWithContentDescription("Shutter button")
        button.performSemanticsAction(SemanticsActions.RequestFocus)
        button.performKeyInput { keyDown(Key.Enter) }
        takeAway()
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun aLongTouchTakesAPhotoWhenTheCameraHasNoBurst() {
        shutter(burst = false)
        compose.onNodeWithContentDescription("Shutter button").performTouchInput { longClick(durationMillis = 900) }
        compose.runOnIdle { assertEquals(listOf("photo"), calls) }
    }

    @Test fun aLongTouchIsABurstWhenTheCameraHasOne() {
        shutter(burst = true)
        compose.onNodeWithContentDescription("Shutter button").performTouchInput { longClick(durationMillis = 900) }
        compose.runOnIdle { assertEquals(listOf("burst on", "burst off"), calls) }
    }

    @Test fun enterHoldsTheFocusButtonOnceAndReleasesIt() {
        af(keyboard = true)
        val button = compose.onNodeWithContentDescription("Hold to focus")
        button.performSemanticsAction(SemanticsActions.RequestFocus)
        button.performKeyInput { keyDown(Key.Enter); advanceEventTime(1500) } // the key repeats while it is held
        compose.runOnIdle { assertEquals(listOf("down"), calls) }
        button.performKeyInput { keyUp(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf("down", "up"), calls) }
    }

    @Test fun aHeldKeyIsReleasedWhenTheButtonGoesAway() {
        af(keyboard = true)
        val button = compose.onNodeWithContentDescription("Hold to focus")
        button.performSemanticsAction(SemanticsActions.RequestFocus)
        button.performKeyInput { keyDown(Key.Spacebar) }
        takeAway()
        assertEquals(listOf("down", "up"), calls)
    }

    @Test fun enterTakesAPhoto() {
        shutter(burst = true, keyboard = true)
        val button = compose.onNodeWithContentDescription("Shutter button")
        button.performSemanticsAction(SemanticsActions.RequestFocus)
        button.performKeyInput { keyDown(Key.Enter); keyUp(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf("photo"), calls) }
    }

    @Test fun aScreenReaderHoldsTheFocusButtonForAMoment() {
        af()
        compose.onNodeWithContentDescription("Hold to focus").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(1500)
        compose.runOnIdle { assertEquals(listOf("down", "up"), calls) }
    }

    @Test fun theControlReachedWithAKeyboardIsEasyToSee() {
        var dark by mutableStateOf(true)
        compose.setContent {
            ScaiTheme(ScaiUi(), dark) {
                CompositionLocalProvider(LocalInputModeManager provides Keyboard) {
                    Column(Modifier.testTag("page").background(LocalScaiPalette.current.bgMid).width(380.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        GlassButton("Find camera", {}, Modifier.testTag("button"), icon = Glyph.Search)
                        GlassChip("JPEG", true, {}, Modifier.testTag("chip"))
                        SettingRow("Language", icon = Glyph.Settings, onClick = {})
                        GlassSlider(.4f, {}, Modifier.testTag("slider"))
                        HoldButton("AF", "Hold to focus", {}, {}, Modifier.testTag("hold"))
                        ShutterButton(video = false, recording = false, busy = false, enabled = true, onTap = {})
                        GlassIconButton(Glyph.Info, "File details", {})
                    }
                }
            }
        }
        val controls = mapOf("button" to hasTestTag("button"), "chip" to hasTestTag("chip"), "row" to hasText("Language"), "slider" to hasTestTag("slider"),
            "hold" to hasTestTag("hold"), "shutter" to hasContentDescription("Shutter button"), "icon" to hasContentDescription("File details"))
        for (night in listOf(true, false)) {
            dark = night
            val pictures = controls.mapValues { (name, control) ->
                compose.onNode(control).performSemanticsAction(SemanticsActions.RequestFocus)
                compose.mainClock.advanceTimeBy(600)
                val file = "build/screenshots/focus_${if (night) "dark" else "light"}_$name.png"
                compose.onNodeWithTag("page").captureRoboImage(file)
                BitmapFactory.decodeFile(file)
            }
            pictures.forEach { (name, picture) ->
                // Compared with the picture in which another control has the focus, only looking at this control.
                val other = pictures.values.first { it !== picture }
                val at = compose.onNode(controls.getValue(name)).fetchSemanticsNode().boundsInRoot
                var changed = 0
                for (y in at.top.toInt() until minOf(at.bottom.toInt(), picture.height)) for (x in at.left.toInt() until minOf(at.right.toInt(), picture.width)) {
                    val a = picture.getPixel(x, y); val b = other.getPixel(x, y)
                    if (listOf(16, 8, 0).maxOf { abs((a shr it and 255) - (b shr it and 255)) } > 60) changed++
                }
                // At least half of the outline, a line about two points wide.
                val outline = 2 * (at.width + at.height)
                assertTrue("$name (dark=$night): $changed points stand out, outline $outline", changed > outline / 2)
            }
        }
    }
}
