package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.FocusState
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.sony.SonyPtpCameraSimulationTest.RecordingReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * How long SCAI holds the camera's shutter. A camera set to focus priority takes no photo when the button comes up before it
 * has focused; the simulated camera behaves the same way. It shows SCAI's part only, not that a real body does the same.
 */
class ShutterHoldTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rx = RecordingReceiver()
    private val messages = CopyOnWriteArrayList<String>()

    @After fun tearDown() { scope.cancel() }

    private fun connect(sim: SimulatedSonyCamera): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, rx, scope, { 0x0011 }, pollIntervalMs = { 150 }).also { cam ->
            scope.launch { cam.events.collect { if (it is SessionEvent.Message) messages += it.text } }
            cam.start()
        }
    }

    private fun waitFor(ms: Long, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(20) }
        return cond()
    }

    private fun released(sim: SimulatedSonyCamera) {
        assertFalse(sim.shutterHeld)
        assertEquals("both buttons come up, the shutter first", listOf(SonyCode.ShutterButton to 1, SonyCode.AutoFocusButton to 1), sim.buttonCalls.takeLast(2))
    }

    @Test fun theShutterStaysPressedUntilTheCameraHasFocused() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(600)
        val cam = connect(sim)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals("RAW and JPEG of the one photo", 2, rx.files.size)
        assertTrue("held for ${sim.shutterHeldMs}", sim.shutterHeldMs.single() in 600L..1900L)
        released(sim)
        assertTrue("$messages", messages.isEmpty())
        runBlocking { cam.close() }
    }

    @Test fun aCameraThatDoesNotReportFocusGetsTheTimeToo() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(500, silent = true)
        val cam = connect(sim)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals(2, rx.files.size)
        assertTrue("the photo ends the press, held for ${sim.shutterHeldMs}", sim.shutterHeldMs.single() in 500L..1800L)
        released(sim)
        runBlocking { cam.close() }
    }

    @Test fun withoutFocusTheUserLearnsItSoon() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(300, fails = true)
        val cam = connect(sim)
        val t0 = System.nanoTime()
        runBlocking { withTimeout(20_000) { cam.capture() } }
        val ms = (System.nanoTime() - t0) / 1_000_000L
        assertTrue("no photo arrives", rx.files.isEmpty())
        assertTrue("told after $ms ms", ms < 9000)
        assertTrue("$messages", waitFor(1000) { messages.singleOrNull()?.startsWith("The camera could not focus") == true })
        assertTrue("held for ${sim.shutterHeldMs}", sim.shutterHeldMs.single() < 1500)
        released(sim)
        runBlocking { cam.close() }
    }

    @Test fun inManualFocusTheShutterComesUpAtOnce() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(5000)
        sim.prop(SonyCode.FocusMode).current = 1
        val cam = connect(sim)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals(2, rx.files.size)
        assertTrue("held for ${sim.shutterHeldMs}", sim.shutterHeldMs.single() < 500)
        released(sim)
        runBlocking { cam.close() }
    }

    @Test fun oneTapWhileTheCameraShootsContinuouslyStaysShort() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.produceRawPlusJpeg = false
        sim.prop(SonyCode.DriveMode).current = 0x0002
        sim.frameIntervalMs = 150
        sim.addAutofocus(200)
        val cam = connect(sim)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertTrue("photos: ${rx.files.size}, held for ${sim.shutterHeldMs}", rx.files.size in 1..4)
        released(sim)
        runBlocking { cam.close() }
    }

    @Test fun aPhotoThatStillWaitsInTheCameraDoesNotEndThePress() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.produceRawPlusJpeg = false
        sim.addAutofocus(600)
        val cam = connect(sim)
        sim.failGetObject.set(1000)
        sim.bodyShutter()
        assertTrue(waitFor(5000) { sim.failGetObject.get() < 1000 }) // SCAI knows of it and could not fetch it
        val shot = scope.launch { runCatching { cam.capture() } }
        assertTrue(waitFor(5000) { sim.shutterHeldMs.isNotEmpty() })
        assertTrue("held for ${sim.shutterHeldMs}", sim.shutterHeldMs.single() >= 600)
        sim.failGetObject.set(0)
        assertTrue("both photos arrive", waitFor(20_000) { rx.files.count { it.failed == null && it.completedWith > 0 } == 2 })
        runBlocking { shot.join(); cam.close() }
    }

    @Test fun aCancelledPressLetsGoOfTheShutter() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(5000)
        val cam = connect(sim)
        val shot = scope.launch { cam.capture() }
        assertTrue(waitFor(3000) { sim.shutterHeld })
        runBlocking { withTimeout(5000) { shot.cancelAndJoin() } }
        released(sim)
        runBlocking { cam.close() }
    }

    @Test fun disconnectingDuringABurstLetsGoOfTheShutter() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.produceRawPlusJpeg = false
        sim.prop(SonyCode.DriveMode).current = 0x0002
        val cam = connect(sim)
        runBlocking { cam.startContinuous() }
        assertTrue(sim.shutterHeld)
        runBlocking { withTimeout(5000) { cam.close() } }
        released(sim)
    }

    @Test fun disconnectingWithNothingPressedSendsNoButton() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        val calls = sim.buttonCalls.size
        runBlocking { cam.close() }
        assertEquals(calls, sim.buttonCalls.size)
    }

    @Test fun photosThatStayOnTheCardAreNotWaitedFor() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        sim.saveDest = 0x0010 // chosen on the camera after connecting
        assertTrue(waitFor(5000) { cam.properties.value.firstOrNull { it.id == PropId.SAVE_DESTINATION }?.valueLabel == "Camera card only" })
        val t0 = System.nanoTime()
        runBlocking { withTimeout(20_000) { cam.capture(); cam.capture() } }
        val ms = (System.nanoTime() - t0) / 1_000_000L
        assertTrue("two photos took $ms ms", ms < 9000)
        assertTrue(rx.files.isEmpty())
        assertTrue("$messages", waitFor(1000) { messages.isNotEmpty() })
        assertEquals("told once", listOf(SonyPtpCamera.CARD_ONLY), messages.toList())
        runBlocking { cam.close() }
    }

    @Test fun theFocusStateFollowsTheCameraWhileTheShutterIsPressed() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.addAutofocus(300, fails = true)
        val cam = connect(sim)
        val seen = CopyOnWriteArrayList<FocusState>()
        scope.launch { cam.status.collect { seen += it.focus } }
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertTrue("$seen", FocusState.FAILED in seen)
        runBlocking { cam.close() }
    }
}
