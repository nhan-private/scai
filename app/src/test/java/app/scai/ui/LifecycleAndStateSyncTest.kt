package app.scai.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.domain.LiveViewPhase
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** STEP 9: Android lifecycle (background/foreground) and recording-state consistency in the UI. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LifecycleAndStateSyncTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(what: String, ms: Long = 8000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(50); compose.waitForIdle() }
        assertTrue("timed out: $what", cond())
    }

    @Test fun liveViewStopsInTheBackgroundAndResumesInTheForeground() {
        val graph = (compose.activity.application as ScaiApplication).graph
        val cam = ScriptedCamera.session()
        compose.runOnIdle { graph.connection.attachForTest(cam) }
        waitFor("live view running") { graph.liveView.holders > 0 && graph.liveView.status.value.phase == LiveViewPhase.LIVE }

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED) // home button: onStop
        waitFor("released in background") { graph.liveView.holders == 0 && graph.liveView.status.value.phase == LiveViewPhase.OFF }

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED) // back to the app
        waitFor("live view resumed") { graph.liveView.holders > 0 && graph.liveView.status.value.phase == LiveViewPhase.LIVE }
    }
}
