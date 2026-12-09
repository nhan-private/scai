package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.PropId
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * SIMULATOR measurement (Phase 07 brief §5/§6): camera settings sent while live view runs.
 * Reports live-view frames per second without commands and during a burst of consecutive ISO
 * changes, and each command's time until the camera reports the new value. SCAI's real
 * `SonyPtpCamera` over PTP/IP against `SimulatedSonyCamera`; the camera's timing is an input.
 * Not a measurement of any Sony body.
 */
class ControlDuringLiveViewSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    class Result(val idleFps: Double, val burstFps: Double, val latenciesMs: List<Double>, val applied: Int, val commands: Int, val readsPerCommand: Double) {
        fun pct(p: Double) = latenciesMs.sorted().let { it[((it.size - 1) * p).toInt()] }
        override fun toString() = "fps idle %.1f · during commands %.1f · command p50 %.0f ms · max %.0f ms · table reads/command %.1f · applied %d/%d"
            .format(idleFps, burstFps, pct(0.5), latenciesMs.max(), readsPerCommand, applied, commands)
    }

    private fun run(propertyDelayMs: Long, eventAfterSetMs: Long = -1, commands: Int = 10): Result = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.liveUniqueFrames = true
        sim.liveNewFrameEveryMs = 33
        sim.propertyDelayMs = propertyDelayMs
        sim.eventAfterSetMs = eventAfterSetMs
        val cam = runBlocking {
            val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "control-test", port = sim.port)
            SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
                pollIntervalMs = { 700 }).also { it.start() }
        }
        val emitted = AtomicInteger()
        val job = scope.launch { cam.liveView().collect { emitted.incrementAndGet() } }
        runBlocking { delay(1000) }
        val i0 = emitted.get(); val t0 = System.nanoTime()
        runBlocking { delay(2000) }
        val idle = (emitted.get() - i0) / ((System.nanoTime() - t0) / 1e9)

        val isoValues = listOf(100L, 200L, 400L, 800L, 1600L)
        val lat = ArrayList<Double>(); var applied = 0
        val b0 = emitted.get(); val tb = System.nanoTime(); val p0 = sim.propertyPolls.get()
        runBlocking {
            repeat(commands) { i ->
                val v = isoValues[(i + 1) % isoValues.size]
                val key = cam.properties.value.first { it.id == PropId.ISO }.options.first { o -> o.key == v.toString() }.key
                val s = System.nanoTime()
                cam.setProperty(PropId.ISO, "0x%04X".format(SonyCode.Iso), key)
                if (cam.properties.value.first { it.id == PropId.ISO }.currentKey == key) applied++
                lat += (System.nanoTime() - s) / 1e6
            }
        }
        val burst = (emitted.get() - b0) / ((System.nanoTime() - tb) / 1e9)
        runBlocking { delay(600) } // let refreshes triggered by the last command's event finish
        val reads = (sim.propertyPolls.get() - p0).toDouble() / commands
        job.cancel()
        runBlocking { cam.close() }
        Result(idle, burst, lat, applied, commands, reads)
    }

    @Test fun settingsChangeWhileLiveViewRuns() {
        val fast = run(propertyDelayMs = 0)
        val slow = run(propertyDelayMs = 100)
        val evt = run(propertyDelayMs = 100, eventAfterSetMs = 30)
        val label = System.getProperty("scai.bench.label") ?: "current code"
        val report = buildString {
            appendLine("CAMERA CONTROL DURING LIVE VIEW ($label) — simulator, host JVM; NOT a camera measurement")
            appendLine("Camera: new live-view frame every 33 ms; 10 consecutive ISO changes, each awaited until the camera reports it")
            appendLine("C1 property-table read instant : $fast")
            appendLine("C2 property-table read 100 ms  : $slow")
            appendLine("C3 C2 + camera event 30 ms after each change : $evt")
        }
        println(report)
        File("build/reports").mkdirs(); File("build/reports/scai-control-liveview.txt").writeText(report)
        assertEquals(fast.commands, fast.applied)
        assertEquals(slow.commands, slow.applied)
        assertEquals(evt.commands, evt.applied)
        assertTrue("live view keeps running during commands: $fast", fast.burstFps > 10)
    }
}
