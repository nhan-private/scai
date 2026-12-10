package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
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
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Measurement (Phase 08): what a remote capture's file transfer does to live view on Sony PTP.
 * SCAI's real capture and live-view code against the simulator; the camera's file sizes and the
 * link speed are ASSUMPTIONS, not FX30 values. Records the longest live-view gap and the time from
 * shutter to the last byte.
 */
class CaptureDuringLiveViewSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private data class Result(val gapMaxMs: Double, val fpsDuring: Double, val shutterToFilesMs: Double, val files: Int, val bytes: Long) {
        override fun toString() = "longest live-view gap %.0f ms · live view during capture %.1f fps · shutter → last byte %.0f ms · files %d (%.1f MB)"
            .format(gapMaxMs, fpsDuring, shutterToFilesMs, files, bytes / 1_048_576.0)
    }

    private fun run(rawBytes: Int, jpegBytes: Int, bytesPerSecond: Long): Result = SimulatedSonyCamera().use { sim ->
        sim.liveUniqueFrames = true
        sim.liveNewFrameEveryMs = 33
        sim.rawBytes = rawBytes; sim.jpegBytes = jpegBytes
        sim.objectBytesPerSecond = bytesPerSecond
        val receiver = SonyPtpCameraSimulationTest.RecordingReceiver()
        val cam = runBlocking {
            val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "capture-lv-test", port = sim.port)
            SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, receiver, scope, { 0x0011 }, pollIntervalMs = { 2000 }).also { it.start() }
        }
        val stamps = CopyOnWriteArrayList<Long>()
        val job = scope.launch { cam.liveView().collect { stamps += System.nanoTime() } }
        runBlocking { delay(1200) }
        val t0 = System.nanoTime()
        runBlocking { cam.capture() }
        val t1 = System.nanoTime()
        runBlocking { delay(300) }
        job.cancel()
        runBlocking { cam.close() }
        val window = stamps.filter { it in t0..t1 }
        val around = (listOf(stamps.lastOrNull { it < t0 } ?: t0) + window + listOf(stamps.firstOrNull { it > t1 } ?: t1))
        val gap = around.zipWithNext { a, b -> (b - a) / 1e6 }.maxOrNull() ?: 0.0
        Result(gap, window.size / ((t1 - t0) / 1e9), (t1 - t0) / 1e6, receiver.files.size, receiver.files.sumOf { it.bytes.size.toLong() })
    }

    @Test fun captureTransferWhileLiveViewRuns() {
        val small = run(250_000, 180_000, 0)
        val usb = run(24_000_000, 8_000_000, 35L * 1024 * 1024)
        val wifi = run(24_000_000, 8_000_000, 8L * 1024 * 1024)
        val report = buildString {
            appendLine("CAPTURE TRANSFER DURING LIVE VIEW — simulator, host JVM; NOT a camera measurement")
            appendLine("Camera: new live-view frame every 33 ms; one RAW+JPEG shot; sizes and link speeds are assumptions")
            appendLine("T0 0.4 MB shot, unpaced loopback   : $small")
            appendLine("T1 24 MB ARW + 8 MB JPEG @ 35 MB/s : $usb")
            appendLine("T2 24 MB ARW + 8 MB JPEG @ 8 MB/s  : $wifi")
        }
        println(report)
        File("build/reports").mkdirs(); File("build/reports/scai-capture-liveview.txt").writeText(report)
        assertEquals(2, small.files); assertEquals(2, usb.files); assertEquals(2, wifi.files)
    }
}
