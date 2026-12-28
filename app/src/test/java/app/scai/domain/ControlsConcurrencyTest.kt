package app.scai.domain

import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.ui.ScriptedCamera
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quick successive changes to one setting must leave the camera on the user's last choice. */
class ControlsConcurrencyTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun tearDown() = scope.cancel()

    private fun setup(cam: TestCameraSession): Pair<CameraStateStore, CameraControlsController> {
        val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        runBlocking { withTimeout(2000) { store.state.first { it.session === cam && it.properties.isNotEmpty() } } }
        return store to CameraControlsController(store, ErrorReporter(), scope)
    }

    private fun iso(c: CameraControlsController) = runBlocking { withTimeout(2000) { c.photoControls.first { l -> l.any { it.setting == PhotoSetting.ISO } } } }
        .first { it.setting == PhotoSetting.ISO }

    @Test fun theLastChoiceWinsEvenIfAnEarlierRequestIsSlower() {
        // The first request (400) is slow on the link; the second (3200) is fast.
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), ScriptedCamera.props()).apply {
            setLatencyMs = { k -> if (k == "400") 250 else 30 }
        }
        val (_, c) = setup(cam)
        val start = iso(c)
        val jobs = listOfNotNull(c.select(start, "400"), c.select(start, "3200"))
        runBlocking { jobs.joinAll() }
        assertEquals("3200", cam.properties.value.first { it.code == "0xD21E" }.currentKey)
        assertTrue("no false failure: ${c.feedback.value}", c.feedback.value.isEmpty())
        assertTrue(c.pending.value.isEmpty())
    }

    @Test fun quickStepsAccumulate() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), ScriptedCamera.props()).apply { setLatencyMs = { 120 } }
        val (_, c) = setup(cam)
        val start = iso(c) // ISO 800 in the scripted camera
        val jobs = (1..3).mapNotNull { c.step(start, +1) }
        runBlocking { jobs.joinAll() }
        assertEquals("three steps from 800", start.scale[start.index + 3].key, cam.properties.value.first { it.code == "0xD21E" }.currentKey)
        assertTrue(c.feedback.value.isEmpty())
    }
}
