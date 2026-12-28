package app.scai.ui

import android.graphics.RenderNode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.ui.screens.CaptureScreen
import app.scai.ui.screens.ControlScreen
import app.scai.ui.screens.MonitorScreen
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What stands still beside a live picture must not be drawn again with every picture. A mark in the same layer as the page counts how
 * often that happens. Until build 080c each picture drew the whole page once more, with its glass, shadows and letters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class StillPartsTest {
    @get:Rule val compose = createComposeRule()

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }

    /** One frame, recorded like the window does it: a layer in which nothing has changed is not recorded again. */
    private fun frame() {
        compose.waitForIdle()
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        compose.runOnIdle { val node = RenderNode("frame"); node.setPosition(0, 0, view.width, view.height); view.draw(node.beginRecording()); node.endRecording() }
    }

    private fun check(name: String, page: @Composable (AppViewModel) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<ScaiApplication>(); val vm = AppViewModel(app)
        var draws = 0
        compose.setContent {
            // One layer around the page, as the change between two pages has it.
            ScaiTheme(ScaiUi()) { Appearance(DarkPalette) { Box(Modifier.requiredSize(411.dp, 891.dp).graphicsLayer()) { page(vm); Box(Modifier.size(1.dp).drawBehind { draws++ }) } } }
        }
        compose.runOnIdle { app.graph.connection.attachForTest(ScriptedCamera.session()) }
        settle(1500); settle()
        frame(); val before = draws; val p = app.graph.pipeline.counters().displayed
        repeat(40) { Thread.sleep(100); frame() }
        val pictures = app.graph.pipeline.counters().displayed - p
        println("$name: $pictures pictures, the page around them drawn ${draws - before} times (in all $draws)")
        assertTrue("$pictures pictures", pictures > 20)
        assertTrue("$name is drawn ${draws - before} times for $pictures pictures", draws - before <= 10)
    }

    @Test fun monitor() = check("Monitor") { vm -> MonitorScreen(vm, false, {}, PaddingValues(0.dp)) {} }
    @Test fun capture() = check("Capture") { vm -> CaptureScreen(vm, PaddingValues(0.dp), {}) {} }
    @Test fun control() = check("Control") { vm -> ControlScreen(vm, PaddingValues(0.dp)) {} }
}
