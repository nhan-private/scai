package app.scai.core.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.ConnectionKind
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.sony.SonyPtpCamera
import app.scai.core.sony.SonyPtpCameraSimulationTest
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Phase 14 long-session check. SIMULATOR ONLY (PTP/IP simulator on localhost, host JVM) — it proves that
 * SCAI's own code releases what it takes, not how a camera or phone behaves over an hour.
 *
 * 25 sessions back to back, each: connect → live view with every monitoring tool on → disconnect
 * (as an unplugged cable or a reconnect cycle would do). Afterwards the number of threads and open files
 * must be back to where it was, the heap must not grow session after session, and every session must
 * have shown frames.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LongSessionSoakTest {
    private fun jpeg(): ByteArray {
        val w = 640; val h = 424
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        b.setPixels(IntArray(w * h) { i -> val x = i % w; val y = i / w; Color.rgb(x * 255 / w, y * 255 / h, if ((x / 20 + y / 20) % 2 == 0) 30 else 220) }, 0, w, 0, 0, w, h)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    private fun threads() = File("/proc/self/task").list()?.size ?: Thread.activeCount()
    private fun files() = File("/proc/self/fd").list()?.size ?: -1
    private fun heapMb(): Double { repeat(3) { System.gc(); Thread.sleep(50) }; val r = Runtime.getRuntime(); return (r.totalMemory() - r.freeMemory()) / 1048576.0 }

    @Test fun repeatedSessionsReleaseThreadsFilesAndMemory() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx)
        settings.updateMonitor {
            MonitorSettings(tools = 7, scopes = 7, clipWarning = true, rgbHistogram = true, exposureMeter = true,
                scopeMode = ScopeMode.RGB_PARADE, sharpen = 0.5f, profile = InputProfile.SLog3)
        }
        // One pipeline for the whole app lifetime, as in AppGraph.
        val pipeline = MonitorPipeline(settings) { null }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val frame = jpeg()
        val report = StringBuilder("LONG-SESSION SOAK (Phase 14) — 25 connect / live view / disconnect cycles, PTP/IP simulator, host JVM\n")
        try {
            SimulatedSonyCamera(photoProps = true).use { sim ->
                sim.liveJpeg = frame
                sim.liveNewFrameEveryMs = 33
                sim.liveUniqueFrames = true // a new picture every 33 ms (COM-stamped), as a moving scene
                val firstFrameMs = ArrayList<Double>(); val connectMs = ArrayList<Double>()
                fun cycle(): Long = runBlocking {
                    val c0 = System.nanoTime()
                    val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "soak", port = sim.port)
                    val cam = SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
                        pollIntervalMs = { 60_000 }).also { it.start() }
                    val before = pipeline.counters().displayed
                    val l0 = System.nanoTime()
                    val job = scope.launch { pipeline.runJpeg(cam.liveView()) }
                    while (pipeline.counters().displayed == before && System.nanoTime() - l0 < 3_000_000_000L) delay(2)
                    firstFrameMs += (System.nanoTime() - l0) / 1e6
                    connectMs += (l0 - c0) / 1e6
                    delay(600)
                    job.cancelAndJoin()
                    cam.close()
                    pipeline.release()
                    pipeline.counters().displayed - before
                }
                // Warm-up session: class loading, JIT, the pipeline's helper thread and the simulator's threads.
                cycle(); cycle(); firstFrameMs.clear(); connectMs.clear()
                val t0 = threads(); val f0 = files(); val h0 = heapMb()
                val shown = ArrayList<Long>(); val heap = ArrayList<Double>()
                repeat(25) { i ->
                    shown += cycle()
                    if (i % 5 == 4) heap += heapMb()
                }
                Thread.sleep(300) // let closed sockets and finished threads go
                val t1 = threads(); val f1 = files(); val h1 = heapMb()
                report.appendLine("threads $t0 → $t1 · open files $f0 → $f1 · heap after GC %.1f → %.1f MB (every 5 cycles: %s)"
                    .format(h0, h1, heap.joinToString(" ") { "%.1f".format(it) }))
                fun med(l: List<Double>) = l.sorted()[l.size / 2]
                report.appendLine("frames shown per session (first frame + 0.6 s): ${shown.joinToString(" ")}")
                report.appendLine("connect + session open: median %.0f ms, max %.0f ms · live view start → first frame shown: median %.0f ms, max %.0f ms"
                    .format(med(connectMs), connectMs.max(), med(firstFrameMs), firstFrameMs.max()))
                report.appendLine("pipeline counters: ${pipeline.counters()} · analysis allocations ${pipeline.analysisAllocations}")
                println(report)
                File(File("build/reports").apply { mkdirs() }, "scai-soak.txt").writeText(report.toString())
                // 0.6 s of a 30 fps source: at least ~half the frames must be shown in every session.
                assertTrue("every session showed frames: $shown", shown.all { it >= 9 })
                assertEquals("no corrupt frames", 0, pipeline.counters().corrupt)
                assertTrue("threads $t0 → $t1", t1 <= t0 + 3)
                if (f0 >= 0) assertTrue("open files $f0 → $f1", f1 <= f0 + 4)
                assertTrue("heap $h0 → $h1 MB", h1 - h0 < 24.0)
                // The analysis buffers are sized once; sessions do not add more.
                assertTrue("analysis allocations ${pipeline.analysisAllocations}", pipeline.analysisAllocations <= 8)
            }
        } finally { scope.cancel(); pipeline.release() }
    }
}
