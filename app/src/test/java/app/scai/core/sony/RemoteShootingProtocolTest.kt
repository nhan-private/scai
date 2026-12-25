package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.sony.SonyPtpCameraSimulationTest.RecordingReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * STEP 7: remote shooting modes against the simulated Sony PC Remote camera (protocol level).
 * The simulator implements Sony's documented shutter behaviour per drive mode; it proves SCAI's
 * command sequences and buffer handling, not that a specific body (FX30) behaves identically.
 */
class RemoteShootingProtocolTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() { scope.cancel() }

    private fun connect(sim: SimulatedSonyCamera, rx: RecordingReceiver): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, rx, scope, { 0x0011 }).also { it.start() }
    }

    private fun waitFor(ms: Long, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(50) }
        return cond()
    }

    @Test fun drivePlansComeFromTheCameraValue() {
        assertEquals(DrivePlan(1, false, DrivePlan.Kind.SINGLE), SonyDrive.plan(0x0001))
        assertEquals(DrivePlan(3, true, DrivePlan.Kind.BRACKET_CONTINUOUS), SonyDrive.plan(0x8337))
        assertEquals(DrivePlan(1, false, DrivePlan.Kind.BRACKET_SINGLE), SonyDrive.plan(0x8336))
        assertEquals(DrivePlan(5, true, DrivePlan.Kind.BRACKET_CONTINUOUS), SonyDrive.plan(0x8511))
        assertEquals(DrivePlan(9, true, DrivePlan.Kind.BRACKET_CONTINUOUS), SonyDrive.plan(0x8977))
        assertEquals(3, SonyDrive.plan(0x8018).frames)
        assertEquals(3, SonyDrive.plan(0x8029).frames)
        assertEquals(5, SonyDrive.plan(0x800D).frames)
        assertEquals(DrivePlan.Kind.UNKNOWN, SonyDrive.plan(0x9999).kind) // unknown values are never guessed
        assertEquals(DrivePlan.Kind.UNKNOWN, SonyDrive.plan(null).kind)
        assertEquals(8L, SonyDrive.exposureMs((1L shl 16) or 125))
        assertEquals(30_000L, SonyDrive.exposureMs((300L shl 16) or 10))
        assertEquals(61_000L, SonyDrive.quietMs(30_000))
        assertEquals(1500L, SonyDrive.quietMs(8))
    }

    @Test fun continuousBracketHoldsTheShutterUntilTheWholeSetArrived() {
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.prop(SonyCode.DriveMode).current = 0x8337 // Bracket C 0.3 EV ×3
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            runBlocking { withTimeout(30_000) { cam.capture() } }
            assertEquals("3 frames × RAW+JPEG", 6, rx.files.size)
            assertTrue(rx.files.all { it.req.origin == TransferOrigin.REMOTE_CAPTURE && it.failed == null })
            val shutter = sim.buttonCalls.filter { it.first == SonyCode.ShutterButton }.map { it.second }
            assertEquals("pressed once, released once", listOf(2, 1), shutter)
            assertFalse(sim.shutterHeld)
            runBlocking { cam.close() }
        }
    }

    @Test fun wbBracketDeliversAllThreeImagesAsOneCapture() {
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.prop(SonyCode.DriveMode).current = 0x8018 // WB bracket Lo
            sim.produceRawPlusJpeg = false
            sim.frameIntervalMs = 900 // the camera writes each bracket image ~1 s apart
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            runBlocking { withTimeout(30_000) { cam.capture() } }
            assertEquals(3, rx.files.size)
            assertTrue("all three belong to this capture", rx.files.all { it.req.origin == TransferOrigin.REMOTE_CAPTURE })
            runBlocking { cam.close() }
        }
    }

    @Test fun burstHoldsTheShutterAndDrainsEverythingAfterRelease() {
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.prop(SonyCode.DriveMode).current = 0x0002
            sim.produceRawPlusJpeg = false
            sim.frameIntervalMs = 200
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            runBlocking {
                cam.startContinuous()
                kotlinx.coroutines.delay(1000)
                cam.stopContinuous()
            }
            assertFalse(sim.shutterHeld)
            assertTrue("burst produced ${rx.files.size}", rx.files.size >= 3)
            assertEquals(sim.delivered.size, rx.files.size)
            assertTrue(sim.pending.isEmpty())
            assertTrue(rx.files.all { it.req.origin == TransferOrigin.REMOTE_CAPTURE })
            runBlocking { cam.close() }
        }
    }

    @Test fun refusedShutterIsReleasedAndAutoTransferKeepsWorking() {
        SimulatedSonyCamera(photoProps = true).use { sim ->
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            sim.refuseShutter = true
            try { runBlocking { cam.startContinuous() }; fail("refused shutter must throw") } catch (_: Exception) {}
            assertEquals("AF released after the failure", SonyCode.AutoFocusButton to 1, sim.buttonCalls.last())
            sim.refuseShutter = false
            // A photo taken with the camera's own button must still be transferred.
            sim.produceRawPlusJpeg = false
            sim.bodyShutter()
            assertTrue("auto-transfer stalled after a failed burst", waitFor(8000) { rx.files.size == 1 })
            assertEquals(TransferOrigin.AUTO_IMPORT, rx.files.single().req.origin)
            runBlocking { cam.close() }
        }
    }

    @Test fun aDownloadThatKeepsFailingIsRetriedWithBackoffNotInALoop() {
        SimulatedSonyCamera().use { sim ->
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            val messages = CopyOnWriteArrayList<String>()
            scope.launch { cam.events.collect { if (it is SessionEvent.Message) messages += it.text } }
            sim.produceRawPlusJpeg = false
            sim.failGetObject.set(1000)
            sim.bodyShutter()
            Thread.sleep(8000)
            val attempts = sim.getObjectCalls.get()
            assertTrue("attempts in 8 s: $attempts (was one every poll)", attempts in 3..5)
            assertTrue(messages.any { it.startsWith("A photo has not arrived yet.") })
            assertEquals("the photo stays in the camera buffer", 1, sim.pending.size)
            // Once the camera can deliver again, the photo is transferred.
            sim.failGetObject.set(0)
            assertTrue(waitFor(25_000) { rx.files.any { it.failed == null && it.completedWith > 0 } })
            runBlocking { cam.close() }
        }
    }
}
