package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

/**
 * SIMULATOR tests of the Phase 07 camera control engine rules with SCAI's real `SonyPtpCamera` over
 * PTP/IP. The camera's behaviour (busy replies, events, failures, dropped link) is scripted; these
 * tests prove how SCAI reacts, not how any Sony body behaves.
 */
class CameraControlEngineSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private fun connect(sim: SimulatedSonyCamera, pollMs: Long = 60_000): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "control-engine-test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
            pollIntervalMs = { pollMs }).also { it.start() }
    }

    private val isoCode = "0x%04X".format(SonyCode.Iso)
    private fun SonyPtpCamera.iso() = properties.value.first { it.id == PropId.ISO }.currentKey

    @Test fun busyCameraIsRetriedAFewTimesThenTheChangeApplies() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        sim.busySets.set(2)
        runBlocking { cam.setProperty(PropId.ISO, isoCode, "1600") }
        assertEquals("1600", cam.iso())
        assertEquals("1 request + 2 retries", 3, sim.setCalls.count { it.first == SonyCode.Iso })
        assertEquals(2L, cam.busyRetries)
        runBlocking { cam.close() }
    }

    @Test fun retriesAreBoundedWhenTheCameraStaysBusy() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        sim.busySets.set(100)
        val t0 = System.nanoTime()
        try {
            runBlocking { cam.setProperty(PropId.ISO, isoCode, "1600") }
            fail("a camera that stays busy must not be reported as applied")
        } catch (e: PtpException) {
            assertEquals(PtpRc.DeviceBusy, e.responseCode)
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals("4 attempts in total", 4, sim.setCalls.count { it.first == SonyCode.Iso })
        assertTrue("bounded wait: $ms ms", ms < 2000)
        assertEquals("400", cam.iso())
        sim.busySets.set(0)
        runBlocking { cam.close() }
    }

    @Test fun changeMadeOnTheCameraBodyShowsUpWhileLiveViewRuns() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val cam = connect(sim, pollMs = 700)
        val frames = java.util.concurrent.atomic.AtomicInteger()
        val job = scope.launch { cam.liveView().collect { frames.incrementAndGet() } }
        runBlocking { delay(500) }
        sim.prop(SonyCode.Iso).current = 1600 // turned on the body
        sim.propertyEventEveryMs = 200        // the body announces property changes
        val t0 = System.nanoTime()
        runBlocking { withTimeout(3000) { cam.properties.first { l -> l.firstOrNull { it.id == PropId.ISO }?.currentKey == "1600" } } }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("Body change seen after $ms ms during live view (simulator)")
        sim.propertyEventEveryMs = 0
        assertTrue("live view kept running: ${frames.get()} frames", frames.get() > 10)
        job.cancel()
        runBlocking { cam.close() }
    }

    @Test fun ownChangeIsReadOnceEvenWhenTheCameraAnnouncesIt() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        sim.eventAfterSetMs = 20
        runBlocking { delay(300) }
        val p0 = sim.propertyPolls.get()
        runBlocking { cam.setProperty(PropId.ISO, isoCode, "800"); delay(800) }
        assertEquals("800", cam.iso())
        assertEquals("one read-back, no second read for the camera's own event", 1, sim.propertyPolls.get() - p0)
        // A later event for a change SCAI did not make is still read.
        runBlocking {
            sim.prop(SonyCode.Iso).current = 200
            sim.propertyEventEveryMs = 150
            withTimeout(3000) { cam.properties.first { l -> l.firstOrNull { it.id == PropId.ISO }?.currentKey == "200" } }
            sim.propertyEventEveryMs = 0
        }
        runBlocking { cam.close() }
    }

    @Test fun failedSettingsReadMarksValuesAsOutOfDateUntilTheNextGoodRead() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim, pollMs = 150)
        assertFalse(cam.status.value.propertiesStale)
        sim.failPropertyReads.set(2)
        runBlocking { withTimeout(3000) { cam.status.first { it.propertiesStale } } }
        runBlocking { withTimeout(3000) { cam.status.first { !it.propertiesStale } } }
        runBlocking { cam.close() }
    }

    /** Every page of the app follows the status and the settings: what has not changed must not wake them. */
    @Test fun aReadThatFindsNothingNewAndARunningPictureTellTheAppNothing() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val cam = connect(sim, pollMs = 50)
        runBlocking { delay(500) }
        val statuses = java.util.concurrent.atomic.AtomicInteger(); val lists = java.util.concurrent.atomic.AtomicInteger(); val pictures = java.util.concurrent.atomic.AtomicInteger()
        val jobs = listOf(scope.launch { cam.status.collect { statuses.incrementAndGet() } }, scope.launch { cam.properties.collect { lists.incrementAndGet() } },
            scope.launch { cam.liveView().collect { pictures.incrementAndGet(); it.release() } })
        val p0 = sim.propertyPolls.get()
        sim.propertyEventEveryMs = 100 // the body announces changes all the time, but nothing is different
        runBlocking { delay(3000) }
        sim.propertyEventEveryMs = 0
        jobs.forEach { it.cancel() }
        assertTrue("reads: ${sim.propertyPolls.get() - p0}, pictures: $pictures", sim.propertyPolls.get() - p0 >= 5 && pictures.get() > 40)
        assertEquals("the status, once at the beginning", 1, statuses.get())
        assertEquals("the settings, once at the beginning", 1, lists.get())
        runBlocking { cam.close() }
    }

    @Test fun linkLostWhileSendingACommandFailsTheCommandAndEndsTheSession() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim, pollMs = 200)
        val disconnected = scope.async { withTimeout(10_000) { cam.events.first { it is SessionEvent.Disconnected } } }
        sim.dropLinkOnSet = true
        val t0 = System.nanoTime()
        val r = runCatching { runBlocking { withTimeout(8000) { cam.setProperty(PropId.ISO, isoCode, "1600") } } }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("command must fail, not report success", r.isFailure)
        assertTrue("failed within $ms ms", ms < 8000)
        runBlocking { disconnected.await() }
        runBlocking { cam.close() }
    }
}
