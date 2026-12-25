package app.scai.domain

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorReporter
import app.scai.core.error.NotAppliedException
import app.scai.core.error.ScaiError
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DomainModulesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val link = MutableStateFlow<LinkState>(LinkState.Idle)
    private val session = MutableStateFlow<CameraSession?>(null)
    private val errors = ErrorReporter()
    private val reported = CopyOnWriteArrayList<ScaiError>()
    private val store = CameraStateStore(link, session, scope)

    init { scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { errors.errors.collect { reported += it } } }

    @After fun tearDown() = scope.cancel()

    private val iso = CameraProp(PropId.ISO, "0xD21E", "ISO", "400", "400",
        listOf(PropOption("100", "100"), PropOption("400", "400"), PropOption("800", "800")), writable = true, enabled = true)
    private val quality = CameraProp(PropId.IMAGE_QUALITY, "0x5004", "Quality", "Fine", "3", listOf(PropOption("3", "Fine")), true, true)
    private val movie = CameraProp(PropId.MOVIE_FORMAT, "0xD241", "Movie format", "XAVC S", "1", listOf(PropOption("1", "XAVC S")), true, true)

    private fun connect(s: TestCameraSession): TestCameraSession {
        session.value = s; link.value = LinkState.Connected(s)
        runBlocking { withTimeout(2000) { store.state.first { it.session === s && it.properties == s.properties.value } } }
        return s
    }

    private fun waitReported(n: Int = 1) = runBlocking { withTimeout(3000) { while (reported.size < n) kotlinx.coroutines.delay(10) } }

    // ---------------------------------------------------------------- state store

    @Test fun stateStoreFollowsTheCurrentSession() = runBlocking {
        assertFalse(store.state.value.connected)
        val s = connect(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso)))
        assertEquals("400", store.state.value.prop(PropId.ISO)!!.valueLabel)
        s.properties.value = listOf(iso.copy(currentKey = "800", valueLabel = "800"))
        withTimeout(2000) { store.state.first { it.prop(PropId.ISO)?.valueLabel == "800" } }
        session.value = null; link.value = LinkState.Idle
        withTimeout(2000) { store.state.first { !it.connected && it.properties.isEmpty() } }
        Unit
    }

    @Test fun requireCapabilityExplainsWhatIsMissing() {
        try { store.requireSession(); fail() } catch (_: app.scai.core.error.NotConnectedException) {}
        connect(TestCameraSession(emptySet()))
        try { store.requireCapability(Capability.MOVIE_RECORD, "Movie recording"); fail() }
        catch (e: app.scai.core.camera.UnsupportedByCameraException) { assertEquals("The camera does not offer this on the current connection.", e.message) }
    }

    // ---------------------------------------------------------------- controls

    @Test fun settingIsConfirmedByCameraReadBack() = runBlocking {
        val s = connect(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso)))
        val c = CameraControlsController(store, errors, scope)
        c.setAndVerify(iso, "800")
        assertEquals(listOf("set 0xD21E=800"), s.calls)
        assertEquals("800", store.state.value.prop(PropId.ISO)!!.currentKey)
    }

    @Test fun settingTheCameraIgnoresIsReportedAsNotApplied() = runBlocking {
        connect(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso), applySets = false))
        val c = CameraControlsController(store, errors, scope, verifyTimeoutMs = 300)
        try { c.setAndVerify(iso, "800"); fail() } catch (e: NotAppliedException) { assertTrue(e.message!!.contains("kept 400")) }
        c.setProperty(iso, "800").join()
        waitReported()
        assertEquals(ErrorCategory.NOT_APPLIED, reported.single().category)
        assertEquals("ISO", reported.single().action)
    }

    @Test fun valuesTheCameraDoesNotOfferAreRefusedLocally() = runBlocking {
        val s = connect(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso)))
        CameraControlsController(store, errors, scope).setProperty(iso, "12800").join()
        waitReported()
        assertEquals(ErrorCategory.UNSUPPORTED, reported.single().category)
        assertTrue("nothing sent to the camera", s.calls.isEmpty())
    }

    @Test fun photoAndVideoControlsAreSeparated() = runBlocking {
        connect(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso, quality, movie)))
        val c = CameraControlsController(store, errors, scope)
        withTimeout(2000) { c.photoProperties.first { it.size == 2 } }
        assertEquals(listOf("ISO", "Quality"), c.photoProperties.value.map { it.label })
        withTimeout(2000) { c.videoProperties.first { it.size == 2 } }
        assertEquals(listOf("ISO", "Movie format"), c.videoProperties.value.map { it.label })
    }

    // ---------------------------------------------------------------- shooting

    private fun shooting(): ShootingController {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return ShootingController(store, SettingsRepository(ctx), errors, scope)
    }

    @Test fun captureIsRefusedWhenTheCameraDoesNotReportAShutter() = runBlocking {
        val s = connect(TestCameraSession(setOf(Capability.LIVE_VIEW)))
        shooting().capture()!!.join()
        waitReported()
        assertEquals(ErrorCategory.UNSUPPORTED, reported.single().category)
        assertEquals(0, s.captures.get())
    }

    @Test fun concurrentShutterPressesTriggerOneCapture() = runBlocking {
        val s = connect(TestCameraSession(setOf(Capability.STILL_CAPTURE), captureDelayMs = 200))
        val sh = shooting()
        val first = sh.capture()!!
        assertNull("second press while capturing is ignored", sh.capture())
        first.join()
        assertEquals(1, s.captures.get())
        assertFalse(sh.capturing.value)
    }

    @Test fun recordingToggleFollowsCameraStatus() = runBlocking {
        val s = connect(TestCameraSession(setOf(Capability.MOVIE_RECORD)))
        val sh = shooting()
        sh.toggleRecording()!!.join()
        withTimeout(2000) { while (!sh.recordingState.value.recording) kotlinx.coroutines.delay(10) }
        sh.toggleRecording()!!.join()
        assertEquals(listOf("rec start", "rec stop"), s.calls)
    }

    @Test fun actionsWithoutACameraReportNotConnected() = runBlocking {
        shooting().toggleRecording()!!.join()
        waitReported()
        assertEquals(ErrorCategory.NOT_CONNECTED, reported.single().category)
    }
}
