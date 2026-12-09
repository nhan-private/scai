package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.live.ReplyClass
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * SIMULATOR acceptance gates T-LV-1..3 (testing strategy §4) for the adaptive PTP pull scheduler.
 * They prove SCAI's request scheduling against scripted camera behaviours; they do not show how
 * any real Sony body behaves. Frames are counted where the client emits them (no decoding here).
 */
class LiveViewSchedulingSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private class Result(val emittedPerSec: Double, val servedPerSec: Double, val requestsPerSec: Double, val replies: Map<ReplyClass, Long>,
                         val propertyReadsPerSec: Double = 0.0)

    private fun measure(configure: SimulatedSonyCamera.() -> Unit, seconds: Double = 4.0, pollMs: Long = 60_000,
                        during: suspend (SonyPtpCamera, SimulatedSonyCamera) -> Unit = { _, _ -> }): Result = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.liveUniqueFrames = true
        sim.configure()
        val cam = runBlocking {
            val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "sched-test", port = sim.port)
            SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
                pollIntervalMs = { pollMs }).also { it.start() }
        }
        val emitted = AtomicInteger()
        val job = scope.launch { cam.liveView().collect { emitted.incrementAndGet() } }
        runBlocking { delay(1000) } // warm-up: the scheduler learns the frame period
        val e0 = emitted.get(); val s0 = sim.liveFramesServed.get(); val r0 = sim.liveRequests.get(); val p0 = sim.propertyPolls.get()
        val t0 = System.nanoTime()
        runBlocking { during(cam, sim); delay((seconds * 1000).toLong()) }
        val dt = (System.nanoTime() - t0) / 1e9
        val res = Result((emitted.get() - e0) / dt, (sim.liveFramesServed.get() - s0) / dt, (sim.liveRequests.get() - r0) / dt,
            cam.liveViewCounters()?.replies ?: emptyMap(), (sim.propertyPolls.get() - p0) / dt)
        job.cancel()
        runBlocking { cam.close() }
        res
    }

    /** T-LV-1: 30 fps camera answering early requests with a non-Busy error; was exactly 4.0 fps. */
    @Test fun nonBusyErrorNoLongerCapsAtFourFps() {
        val r = measure({ liveNewFrameEveryMs = 33; liveNotReadyCode = PtpRc.GeneralError })
        assertTrue("emitted ${r.emittedPerSec}/s, served ${r.servedPerSec}/s", r.emittedPerSec >= 27.0)
        assertTrue((r.replies[ReplyClass.NOT_READY] ?: 0) > 0)
    }

    /** T-LV-2: same with DeviceBusy (was 16.3 fps), and with a 66 ms camera (was 8.2 / 4.0 fps). */
    @Test fun busyAnd66msCamerasReachNinetyPercentOfTheirRate() {
        val busy = measure({ liveNewFrameEveryMs = 33; liveNotReadyCode = PtpRc.DeviceBusy })
        assertTrue("busy 33 ms: ${busy.emittedPerSec}/s", busy.emittedPerSec >= 27.0)
        val slow = measure({ liveNewFrameEveryMs = 66; liveNotReadyCode = PtpRc.GeneralError })
        assertTrue("0x2002 66 ms: ${slow.emittedPerSec}/s", slow.emittedPerSec >= 0.9 * 1000.0 / 66)
    }

    /** T-LV-3: duplicates / replies without JPEG no longer cause a busy loop, and cost no frames. */
    @Test fun duplicatesAndEmptyRepliesArePaced() {
        val dup = measure({ liveNewFrameEveryMs = 33; liveEarly = SimulatedSonyCamera.LiveEarly.DUPLICATE })
        assertTrue("dup requests ${dup.requestsPerSec}/s", dup.requestsPerSec <= 210)
        assertTrue("dup served ${dup.servedPerSec}/s", dup.servedPerSec >= 27.0)
        assertTrue((dup.replies[ReplyClass.FRAME_DUP] ?: 0) > 0)
        val none = measure({ liveNewFrameEveryMs = 33; liveEarly = SimulatedSonyCamera.LiveEarly.NO_JPEG })
        assertTrue("no-JPEG requests ${none.requestsPerSec}/s", none.requestsPerSec <= 210)
        assertTrue("no-JPEG emitted ${none.emittedPerSec}/s", none.emittedPerSec >= 27.0)
        val instant = measure({ })
        assertTrue("instant camera requests ${instant.requestsPerSec}/s", instant.requestsPerSec <= 210)
    }

    /** A static scene (every reply a duplicate) is still re-shown, so health does not report a stall. */
    @Test fun staticPictureKeepsBeingShown() {
        val r = measure({ liveNewFrameEveryMs = 60_000; liveEarly = SimulatedSonyCamera.LiveEarly.DUPLICATE }, seconds = 2.0)
        assertTrue("keep-alive ${r.emittedPerSec}/s", r.emittedPerSec >= 2.0)
    }

    /**
     * T-LV-4 (simulator): 100 ms property-table reads and a property-changed event every 100 ms.
     * Before P6-2 every event caused a full read, holding the session ~99 % of the time (7.4 fps).
     * Reads are now coalesced while live view runs, but still happen.
     */
    @Test fun propertyEventStormNoLongerStarvesLiveView() {
        val r = measure({ liveFrameDelayMs = 33; propertyDelayMs = 100; propertyEventEveryMs = 100 }, pollMs = 700)
        assertTrue("emitted ${r.emittedPerSec}/s under an event storm", r.emittedPerSec >= 18.0)
        assertTrue("property reads ${r.propertyReadsPerSec}/s", r.propertyReadsPerSec in 1.0..4.0)
    }

    /** A user action (half-press) still refreshes properties at once, even right after a coalesced read. */
    @Test fun userActionRefreshIsNotDelayed() {
        var latencyMs = Long.MAX_VALUE
        measure({ liveNewFrameEveryMs = 33; propertyDelayMs = 20 }, seconds = 0.5) { cam, sim ->
            delay(2_100) // past the first backup poll; next backup poll is ~2 s away
            val before = sim.propertyPolls.get()
            val t0 = System.nanoTime()
            cam.halfPress(true)
            while (sim.propertyPolls.get() == before && System.nanoTime() - t0 < 1_500_000_000L) delay(5)
            latencyMs = (System.nanoTime() - t0) / 1_000_000
            cam.halfPress(false)
        }
        assertTrue("refresh after half-press took $latencyMs ms", latencyMs < 250)
    }
}
