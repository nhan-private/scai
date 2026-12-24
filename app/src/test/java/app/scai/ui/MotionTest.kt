package app.scai.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.scai.ui.components.RollingValue
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.ScaiUi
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

/** Motion system: values actually animate, and the Reduce motion setting really removes motion everywhere. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h900dp-xxhdpi")
class MotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun setUp(reduce: Boolean): (String, Int) -> Unit {
        var value by mutableStateOf("1/50" to 10)
        compose.setContent {
            ScaiTheme(ScaiUi(reduceMotion = reduce)) {
                Box(Modifier.background(Color.Black).padding(16.dp)) {
                    RollingValue(value.first, value.second, ScaiType.mono, Color.White)
                }
            }
        }
        compose.waitForIdle()
        return { t, o -> value = t to o }
    }

    @Test fun rollingValueAnimatesBetweenValues() {
        val set = setUp(reduce = false)
        assertFalse("Reduce motion off must propagate to non-composable Motion.plain()", Motion.reduced)
        compose.mainClock.autoAdvance = false
        set("1/60", 11)
        repeat(4) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        // Mid-transition both the outgoing and the incoming value are on screen.
        assertEquals(1, compose.onAllNodesWithText("1/50").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("1/60").fetchSemanticsNodes().size)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/motion_rolling_mid.png")
        repeat(120) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        assertEquals(0, compose.onAllNodesWithText("1/50").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("1/60").fetchSemanticsNodes().size)
    }

    @Test fun reduceMotionSnapsInstantly() {
        val set = setUp(reduce = true)
        assertTrue("Reduce motion must reach Motion.plain() (it used to be ignored)", Motion.reduced)
        compose.mainClock.autoAdvance = false
        set("1/60", 11)
        // Recompose, apply the snap, drop the old child: done within 3 frames (≈50 ms), with no
        // intermediate offset/alpha. With motion on, the same change is still running after 4 frames.
        repeat(3) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        assertEquals(0, compose.onAllNodesWithText("1/50").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("1/60").fetchSemanticsNodes().size)
    }
}
