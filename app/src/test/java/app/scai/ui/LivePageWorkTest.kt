package app.scai.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.domain.TestCameraSession
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How much of a page is built anew while the live picture runs. A picture must only be drawn, and the frame rate, written twice a second,
 * must only change its own few letters: until build 080b both of them, and every read of the camera's settings, built the whole Monitor page
 * again (seen in samples of the main thread on an emulator).
 */
@OptIn(InternalComposeTracingApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LivePageWorkTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var cam: TestCameraSession

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }

    /** Counts how often each of SCAI's composables runs. */
    private class Counter : CompositionTracer {
        val runs = ConcurrentHashMap<String, AtomicInteger>()
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { runs.getOrPut(info) { AtomicInteger() }.incrementAndGet() }
        override fun traceEventEnd() {}
        override fun isTraceInProgress() = true
        fun of(function: String) = runs.entries.filter { it.key.startsWith("app.scai.") && it.key.substringBefore(" (").substringAfterLast('.') == function }.sumOf { it.value.get() }
        fun print(page: String) = runs.entries.filter { it.key.startsWith("app.scai.") }.sortedByDescending { it.value.get() }.take(14).forEach { println("$page: ${it.value} x ${it.key}") }
    }

    /** What runs in about four seconds of a live picture on the page that is open now. */
    private fun count(page: String, during: (Int) -> Unit = {}): Pair<Counter, Long> {
        val graph = (compose.activity.application as ScaiApplication).graph
        settle(1500); settle()
        val counter = Counter(); val before = graph.pipeline.counters().displayed
        Composer.setTracer(counter)
        try { repeat(40) { during(it); Thread.sleep(100); compose.waitForIdle() } } finally { Composer.setTracer(null) }
        val pictures = graph.pipeline.counters().displayed - before
        println("$page: $pictures pictures"); counter.print(page)
        return counter to pictures
    }

    @Test fun aRunningPictureDoesNotBuildThePageAnew() {
        val graph = (compose.activity.application as ScaiApplication).graph
        cam = ScriptedCamera.session()
        compose.runOnIdle { graph.connection.attachForTest(cam) }
        val (monitor, pictures) = count("Monitor")
        assertTrue("the picture runs: $pictures", pictures > 20)
        assertTrue("the frame rate is written: ${monitor.of("FrameRate")}", monitor.of("FrameRate") in 2..20)
        assertEquals("the page", 0, monitor.of("Monitor"))
        assertEquals("its bar", 0, monitor.of("InfoBar"))

        // The small picture of the other two pages.
        listOf("Capture", "Control").forEach { page ->
            compose.tab(page).performClick()
            val (c, n) = count(page)
            assertTrue("the picture runs on $page: $n", n > 20)
            assertEquals("$page is built anew: ${c.runs}", 0, c.runs.filterKeys { it.startsWith("app.scai.ui.screens.") }.size)
        }
    }
}
