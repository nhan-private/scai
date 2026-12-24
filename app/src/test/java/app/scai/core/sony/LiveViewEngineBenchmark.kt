package app.scai.core.sony

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CaptureReceiver
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.IncomingHandle
import app.scai.core.live.MonitorPipeline
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random

/**
 * Phase 06 before/after benchmark of the whole PTP live-view path with SCAI's real code
 * (SonyPtpCamera → PtpSession → PtpIpTransport → MonitorPipeline with real BitmapFactory decoding)
 * against the scripted test simulator. SIMULATOR + HOST JVM ONLY: it shows how SCAI's code responds
 * to camera behaviours given as inputs. It is not a measurement of any Sony camera or phone.
 *
 * Every scenario reports the same columns so runs before and after a change can be compared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LiveViewEngineBenchmark {
    private val out = StringBuilder()
    private fun line(s: String = "") { out.appendLine(s); println(s) }

    private fun photoJpeg(w: Int, h: Int, quality: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h); val r = Random(7)
        for (y in 0 until h) for (x in 0 until w) {
            val n = r.nextInt(-14, 15)
            px[y * w + x] = Color.rgb(((x * 255 / w) + n).coerceIn(0, 255), ((y * 255 / h) + n).coerceIn(0, 255), (128 + n + (x xor y and 31)).coerceIn(0, 255))
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
        Canvas(b).drawCircle(w / 2f, h / 2f, h / 4f, Paint().apply { color = Color.WHITE })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    }

    private val noReceiver = object : CaptureReceiver {
        override fun open(request: IncomingFile) = object : IncomingHandle {
            override val keep = false
            override val output: OutputStream = ByteArrayOutputStream()
            override fun progress(bytes: Long, total: Long) {}
            override fun complete(bytesWritten: Long) {}
            override fun fail(reason: String) {}
        }
    }

    // ---- JVM measurement helpers (reflection: android.jar has no java.lang.management)
    private val mf = Class.forName("java.lang.management.ManagementFactory")
    private val threads = mf.getMethod("getThreadMXBean").invoke(null)
    private val tCls = Class.forName("com.sun.management.ThreadMXBean")
    private fun clientThreadIds(): List<Long> = Thread.getAllStackTraces().keys
        .filter { it.name.startsWith("DefaultDispatcher") || it.name.startsWith("lv-") || it.name.startsWith("ptp-") }.map { it.id }
    /** CPU ns and allocated bytes of SCAI's coroutine/worker threads (the simulator runs on its own threads). */
    private fun clientUsage(): Pair<Long, Long> {
        var cpu = 0L; var alloc = 0L
        for (id in clientThreadIds()) {
            cpu += (tCls.getMethod("getThreadCpuTime", Long::class.javaPrimitiveType).invoke(threads, id) as Long).coerceAtLeast(0)
            alloc += (tCls.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType).invoke(threads, id) as Long).coerceAtLeast(0)
        }
        return cpu to alloc
    }
    private fun gc(): Pair<Long, Long> = runCatching {
        val beans = mf.getMethod("getGarbageCollectorMXBeans").invoke(null) as List<*>
        val g = Class.forName("java.lang.management.GarbageCollectorMXBean")
        var n = 0L; var t = 0L
        for (b in beans) { n += (g.getMethod("getCollectionCount").invoke(b) as Long).coerceAtLeast(0); t += (g.getMethod("getCollectionTime").invoke(b) as Long).coerceAtLeast(0) }
        n to t
    }.getOrDefault(0L to 0L)
    private fun pct(l: List<Double>, p: Double) = if (l.isEmpty()) Double.NaN else l.sorted().let { it[((it.size - 1) * p).toInt()] }

    data class Scenario(
        val id: String, val what: String,
        val newFrameEveryMs: Long = 0, val frameDelayMs: Long = 0,
        val early: SimulatedSonyCamera.LiveEarly = SimulatedSonyCamera.LiveEarly.CODE, val earlyCode: Int = PtpRc.DeviceBusy,
        val propertyDelayMs: Long = 0, val pollMs: Long = 700, val eventEveryMs: Long = 0, val tools: Boolean = false,
    )

    private fun run(sc: Scenario, jpg: ByteArray, seconds: Int = 5): String {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.liveJpeg = jpg; sim.liveUniqueFrames = true
            sim.liveNewFrameEveryMs = sc.newFrameEveryMs; sim.liveFrameDelayMs = sc.frameDelayMs
            sim.liveEarly = sc.early; sim.liveNotReadyCode = sc.earlyCode
            sim.propertyDelayMs = sc.propertyDelayMs; sim.propertyEventEveryMs = sc.eventEveryMs
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val settings = SettingsRepository(ctx)
                settings.updateMonitor { it.copy(tools = if (sc.tools) 3 else 0, scopes = if (sc.tools) 7 else 0) }
                val pipeline = MonitorPipeline(settings) { null }
                val cam = runBlocking {
                    val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "bench", port = sim.port)
                    SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, noReceiver, scope, { 0x0011 }, pollIntervalMs = { sc.pollMs }).also { it.start() }
                }
                val latencies = CopyOnWriteArrayList<Double>()
                var measuring = false
                val watch = scope.launch {
                    var last = -1L
                    pipeline.frames.collect { f ->
                        if (f != null && f.sequence != last) { last = f.sequence; if (measuring && f.receivedNanos > 0) latencies += (System.nanoTime() - f.receivedNanos) / 1e6 }
                    }
                }
                val job = scope.launch { pipeline.runJpeg(cam.liveView()) }
                runBlocking { delay(1500) } // warm-up
                val c0 = pipeline.counters(); val served0 = sim.liveFramesServed.get(); val req0 = sim.liveRequests.get()
                val polls0 = sim.propertyPolls.get(); val g0 = gc(); val u0 = clientUsage()
                val t0 = System.nanoTime(); measuring = true
                runBlocking { delay(seconds * 1000L) }
                measuring = false
                val dt = (System.nanoTime() - t0) / 1e9
                val c1 = pipeline.counters(); val g1 = gc(); val u1 = clientUsage()
                val served = (sim.liveFramesServed.get() - served0) / dt; val reqs = (sim.liveRequests.get() - req0) / dt
                val polls = (sim.propertyPolls.get() - polls0) / dt
                val loop = cam.liveViewSummary() ?: "-"
                val lc = cam.liveViewCounters()
                job.cancel(); watch.cancel()
                runBlocking { cam.close() }
                val recv = (c1.received - c0.received) / dt; val shown = (c1.displayed - c0.displayed) / dt
                val cpu = (u1.first - u0.first) / 1e9 / dt * 100; val alloc = (u1.second - u0.second) / 1e6 / dt
                return "%-4s served %6.1f/s · requests %7.1f/s · received %6.1f/s · displayed %6.1f/s · drop %3.0f%% · latency p50 %5.1f p95 %5.1f ms · client CPU %4.0f%% · alloc %6.1f MB/s · GC %d (%d ms) · polls %.1f/s · bitmaps %d\n       %s\n       buffers: receive allocated %d / reused %d · mailbox drops %d · scopes run %d / skipped %d (last %.1f ms)"
                    .format(sc.id, served, reqs, recv, shown, if (recv > 0) 100 * (1 - shown / recv) else 0.0, pct(latencies, 0.5), pct(latencies, 0.95),
                        cpu, alloc, g1.first - g0.first, g1.second - g0.second, polls, c1.bitmapAllocations, loop,
                        lc?.receiveBuffersAllocated ?: 0, lc?.receiveBuffersReused ?: 0, c1.mailboxDrops, c1.scopeRuns, c1.scopeSkips, c1.lastScopeMillis)
            } finally { scope.cancel() }
        }
    }

    @Test fun report() {
        val label = System.getProperty("scai.bench.label") ?: "current code"
        line("LIVE VIEW ENGINE BENCHMARK ($label) — SCAI code against the scripted simulator, host JVM")
        line("NOT a camera or phone measurement. Camera behaviour is an input. CPU/alloc = SCAI's coroutine threads only.")
        line("Host: ${Runtime.getRuntime().availableProcessors()} cores, ${System.getProperty("os.arch")}")
        val jpg = photoJpeg(1024, 680, 80)
        line("Frame: 1024x680 JPEG, ${jpg.size} bytes, unique per served frame")
        line()
        val scenarios = listOf(
            Scenario("L1", "instant camera (always a new frame, no delay)"),
            Scenario("L2", "camera takes 33 ms per GetObject (blocking)", frameDelayMs = 33),
            Scenario("L3", "new frame every 33 ms; early request → DeviceBusy", newFrameEveryMs = 33, earlyCode = PtpRc.DeviceBusy),
            Scenario("L4", "new frame every 33 ms; early request → GeneralError 0x2002", newFrameEveryMs = 33, earlyCode = PtpRc.GeneralError),
            Scenario("L5", "new frame every 66 ms; early request → GeneralError 0x2002", newFrameEveryMs = 66, earlyCode = PtpRc.GeneralError),
            Scenario("L6", "new frame every 33 ms; early request → previous frame again (duplicate)", newFrameEveryMs = 33, early = SimulatedSonyCamera.LiveEarly.DUPLICATE),
            Scenario("L7", "new frame every 33 ms; early request → OK without JPEG", newFrameEveryMs = 33, early = SimulatedSonyCamera.LiveEarly.NO_JPEG),
            Scenario("L8", "33 ms blocking camera + 100 ms property-table reads, 700 ms poll", frameDelayMs = 33, propertyDelayMs = 100),
            Scenario("L9", "33 ms blocking camera + 100 ms table reads + property event every 100 ms", frameDelayMs = 33, propertyDelayMs = 100, eventEveryMs = 100),
            Scenario("L10", "33 ms blocking camera, all monitoring tools + scopes on", frameDelayMs = 33, tools = true),
            Scenario("L11", "instant camera, all monitoring tools + scopes on", tools = true),
        )
        for (sc in scenarios) { line("${sc.id}  ${sc.what}"); line("    " + run(sc, jpg)); line() }
        val dir = File("build/reports").apply { mkdirs() }
        File(dir, "scai-liveview-engine.txt").writeText(out.toString())
    }
}
