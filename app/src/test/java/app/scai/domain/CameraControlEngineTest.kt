package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.PropId
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.ui.ScriptedCamera
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 07 controller rules (logic only, in-memory test session; says nothing about any camera):
 * a change is successful only when the camera reports it back; when the camera's settings cannot be
 * read, the user is told the change is unconfirmed instead of "the camera kept its value".
 */
class CameraControlEngineTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun tearDown() = scope.cancel()

    private fun setup(cam: TestCameraSession): CameraControlsController {
        val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        runBlocking { withTimeout(2000) { store.state.first { it.session === cam && it.properties.isNotEmpty() } } }
        return CameraControlsController(store, ErrorReporter(), scope, verifyTimeoutMs = 400)
    }

    private fun stepIso(): CameraProp = CameraProp(PropId.ISO, "0xD21E", "ISO", "400", "400", emptyList(), writable = true, enabled = true, stepOnly = true)

    @Test fun ignoredChangeWithReadableSettingsSaysTheCameraKeptItsValue() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), ScriptedCamera.props(), applySets = false)
        val c = setup(cam)
        val iso = cam.properties.value.first { it.code == "0xD21E" }
        val key = iso.options.first { it.key != iso.currentKey }.key
        runBlocking { c.setProperty(iso, key).join() }
        assertTrue(c.feedback.value["0xD21E"].orEmpty(), c.feedback.value["0xD21E"].orEmpty().contains("kept"))
    }

    @Test fun unreadableSettingsMakeTheChangeUnconfirmedNotFailedOrApplied() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), ScriptedCamera.props(), applySets = false)
        val c = setup(cam)
        cam.status.update { it.copy(propertiesStale = true) }
        val iso = cam.properties.value.first { it.code == "0xD21E" }
        val key = iso.options.first { it.key != iso.currentKey }.key
        runBlocking { c.setProperty(iso, key).join() }
        val msg = c.feedback.value["0xD21E"].orEmpty()
        assertTrue(msg, msg.contains("could not be read back"))
        assertTrue(c.pending.value.isEmpty())
    }

    @Test fun relativeStepIsVerifiedLikeAbsoluteChanges() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(stepIso()))
        val c = setup(cam)
        // Camera ignores the step: reported as not applied, not silently accepted.
        runBlocking { c.stepProperty(cam.properties.value.first(), +1).join() }
        assertTrue(c.feedback.value.toString(), c.feedback.value["0xD21E"].orEmpty().contains("kept"))
        // Camera applies the step: success clears the message.
        cam.stepsApply = true
        runBlocking { c.stepProperty(cam.properties.value.first(), +1).join() }
        assertEquals("401", cam.properties.value.first().currentKey)
        assertTrue(c.feedback.value.toString(), c.feedback.value.isEmpty())
        assertTrue(c.pending.value.isEmpty())
    }
}
