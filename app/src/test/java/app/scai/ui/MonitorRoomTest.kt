package app.scai.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.ui.screens.MonitorScreen
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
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

/**
 * The monitor lays itself out for the room it gets and not for the window size that Compose reports: on Android 10 that one is a
 * turn of the phone behind, and the picture shrank to a stamp when the phone was turned. The square window here says nothing either.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h900dp-xhdpi")
class MonitorRoomTest {
    @get:Rule val compose = createComposeRule()

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
    private fun centre(name: String) = compose.onAllNodes(hasContentDescription(name)).onFirst().fetchSemanticsNode().boundsInRoot.center

    /** Part of the middle column of the room that shows the picture. */
    private fun picture(name: String): Float {
        val file = "build/screenshots/$name.png"
        compose.onNodeWithTag("room").captureRoboImage(file)
        val b = BitmapFactory.decodeFile(file); val x = b.width / 2
        return (0 until b.height).count { y -> b.getPixel(x, y).let { c -> (c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 90 } } / b.height.toFloat()
    }

    @Test fun thePictureUsesTheRoomBeforeAndAfterATurn() {
        val app = ApplicationProvider.getApplicationContext<ScaiApplication>()
        val vm = AppViewModel(app)
        val upright = DpSize(411.dp, 891.dp); val sideways = DpSize(891.dp, 411.dp)
        var room by mutableStateOf(upright)
        compose.setContent {
            ScaiTheme(ScaiUi()) { Appearance(DarkPalette) { Box(Modifier.testTag("room").requiredSize(room), contentAlignment = Alignment.Center) { MonitorScreen(vm, false, {}, PaddingValues(0.dp)) {} } } }
        }
        compose.runOnIdle { app.graph.connection.attachForTest(ScriptedCamera.session()) }
        settle(1500); settle()
        fun uprightLayout(step: String) {
            assertTrue("$step: the shutter stands below the tools", centre("Shutter button").y > centre("Lock the screen").y + 40)
            assertEquals("$step: the shutter is in the middle", centre("Monitoring tools").x.let { compose.onNodeWithTag("room").fetchSemanticsNode().boundsInRoot.center.x }, centre("Shutter button").x, 4f)
            assertTrue("$step: ${picture("room_upright")} of the height is picture", picture("room_upright") in .2f.. .55f)
        }
        uprightLayout("upright")
        compose.runOnIdle { room = sideways }; settle()
        assertTrue("sideways: the shutter stands beside the picture", centre("Shutter button").y < centre("Lock the screen").y - 60)
        assertTrue("sideways: ${picture("room_sideways")} of the height is picture", picture("room_sideways") > .7f)
        compose.runOnIdle { room = upright }; settle()
        uprightLayout("upright again")
    }
}
