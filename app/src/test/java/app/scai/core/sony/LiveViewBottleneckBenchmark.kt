package app.scai.core.sony

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import kotlin.random.Random

/**
 * Live-view bottleneck measurements with SCAI's real code (SonyPtpCamera, PtpSession, PtpIpTransport,
 * JpegLocator, MonitorPipeline with real BitmapFactory decoding). The "camera" is the test simulator
 * with an explicit, configurable per-frame delay, so these runs show how SCAI's architecture
 * *responds to* a camera of a given speed. They are NOT FX30 measurements, and the decode numbers are
 * from the build host's JVM, not from a phone CPU. The report states this at the top.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LiveViewBottleneckBenchmark {
    private val out = StringBuilder()
    private fun line(s: String = "") { out.appendLine(s); println(s) }

    /** A photo-like JPEG (gradients + noise texture) so the size is realistic, not a flat colour. */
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

    /** (collections, total ms) of all JVM collectors; via reflection because android.jar has no java.lang.management. */
    private fun gc(): Pair<Long, Long> = runCatching {
        val beans = Class.forName("java.lang.management.ManagementFactory").getMethod("getGarbageCollectorMXBeans").invoke(null) as List<*>
        var n = 0L; var t = 0L
        for (b in beans) {
            val c = b!!.javaClass
            n += (Class.forName("java.lang.management.GarbageCollectorMXBean").getMethod("getCollectionCount").invoke(b) as Long).coerceAtLeast(0)
            t += (Class.forName("java.lang.management.GarbageCollectorMXBean").getMethod("getCollectionTime").invoke(b) as Long).coerceAtLeast(0)
        }
        n to t
    }.getOrDefault(0L to 0L)

    private fun pct(l: List<Double>, p: Double) = l.sorted().let { it[((it.size - 1) * p).toInt()] }

    private val noReceiver = object : CaptureReceiver {
        override fun open(request: IncomingFile) = object : IncomingHandle {
            override val keep = false
            override val output: OutputStream = ByteArrayOutputStream()
            override fun progress(bytes: Long, total: Long) {}
            override fun complete(bytesWritten: Long) {}
            override fun fail(reason: String) {}
        }
    }

    @Test fun report() {
        line("LIVE VIEW BOTTLENECK MEASUREMENTS (SCAI code, simulated camera, host JVM)")
        line("NOT an FX30 measurement. Camera delay is an explicit input. Decode times are host-CPU, not phone-CPU.")
        line("Host: ${Runtime.getRuntime().availableProcessors()} cores, ${System.getProperty("os.arch")}")
        line()

        // ---- E1: phone-side stages per frame (real BitmapFactory), by frame size
        line("E1  Decode cost per frame (BitmapFactory, ARGB_8888, inBitmap reuse) — host CPU")
        line("    size        JPEG bytes   decode ms (mean / p95)   allocated MB/s @30fps")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        for ((w, h) in listOf(640 to 424, 1024 to 680, 1920 to 1080, 3840 to 2160)) {
            val jpg = photoJpeg(w, h, 80)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val o = BitmapFactory.Options().apply { inMutable = true; inBitmap = bmp }
            repeat(15) { BitmapFactory.decodeByteArray(jpg, 0, jpg.size, o) } // warm-up
            val ms = (0 until 60).map { val t = System.nanoTime(); BitmapFactory.decodeByteArray(jpg, 0, jpg.size, o); (System.nanoTime() - t) / 1e6 }
            line("    %4dx%-5d %9d   %6.1f / %-6.1f           %.1f".format(w, h, jpg.size, ms.average(), pct(ms, .95), jpg.size * 30 / 1e6))
        }
        line()

        // ---- E2..E4 share a real SonyPtpCamera against the simulator
        val jpg = photoJpeg(1024, 680, 80)
        line("Frame used for E2–E4: 1024x680 JPEG, ${jpg.size} bytes")
        line()

        fun run(frameDelay: Long, propDelay: Long, pollMs: Long, seconds: Int = 6, tools: Boolean = false, newFrameEvery: Long = 0, notReady: Int = 0x2019): String {
            SimulatedSonyCamera(photoProps = true).use { sim ->
                sim.liveNewFrameEveryMs = newFrameEvery; sim.liveNotReadyCode = notReady; sim.liveUniqueFrames = true
                sim.liveJpeg = jpg; sim.liveFrameDelayMs = frameDelay; sim.propertyDelayMs = propDelay
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
                try {
                    val settings = SettingsRepository(ctx)
                    settings.updateMonitor { it.copy(tools = if (tools) 3 else 0, scopes = if (tools) 7 else 0) }
                    val pipeline = MonitorPipeline(settings) { null }
                    val cam = runBlocking {
                        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "bench", port = sim.port)
                        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, noReceiver, scope, { 0x0011 }, pollIntervalMs = { pollMs }).also { it.start() }
                    }
                    val job = scope.launch { pipeline.runJpeg(cam.liveView()) }
                    runBlocking { delay(1500) } // warm-up
                    val c0 = pipeline.counters(); val served0 = sim.liveFramesServed.get(); val polls0 = sim.propertyPolls.get(); val g0 = gc()
                    val alloc0 = (Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() })
                    val t0 = System.nanoTime()
                    runBlocking { delay(seconds * 1000L) }
                    val dt = (System.nanoTime() - t0) / 1e9
                    val c1 = pipeline.counters(); val g1 = gc()
                    val served = sim.liveFramesServed.get() - served0; val polls = sim.propertyPolls.get() - polls0
                    val summary = cam.liveViewSummary() ?: "-"
                    job.cancel()
                    runBlocking { cam.close() }
                    val recv = (c1.received - c0.received) / dt; val shown = (c1.displayed - c0.displayed) / dt
                    return "camera-served %.1f/s  received %.1f/s  displayed %.1f/s  drops %.0f%%  polls %.1f/s  GC %d (%d ms)  | %s".format(
                        served / dt, recv, shown, if (recv > 0) 100 * (1 - shown / recv) else 0.0, polls / dt, g1.first - g0.first, g1.second - g0.second, summary)
                } finally { scope.cancel() }
            }
        }

        line("E2  Software overhead floor: camera answers instantly (delay 0 ms), property polls every 700 ms (SCAI default)")
        line("    " + run(0, 0, 700))
        line()
        line("E3  Response of SCAI's loop to camera frame-production time (polls every 700 ms, instant)")
        for (d in listOf(10L, 33L, 66L, 100L, 150L, 250L)) line("    camera %3d ms/frame → ".format(d) + run(d, 0, 700))
        line()
        line("E4  Property-poll contention at a 33 ms camera: how long one 0x9209 table read blocks live view (poll every 700 ms)")
        for (p in listOf(0L, 40L, 100L, 250L, 500L)) line("    table read %3d ms → ".format(p) + run(33, p, 700))
        line()
        line("E5  Same, with polls every 120 ms (the capture-drain cadence)")
        for (p in listOf(40L, 100L)) line("    table read %3d ms → ".format(p) + run(33, p, 120))
        line()
        line("E6  Monitoring tools on (zebra+peaking+false colour+scopes) vs off, 33 ms camera")
        line("    tools off → " + run(33, 0, 700))
        line("    tools on  → " + run(33, 0, 700, tools = true))

        line()
        line("E7  Camera that makes a new frame every N ms and answers an early request with a not-ready code (HYPOTHETICAL behaviour; tests SCAI's retry handling)")
        for (n in listOf(33L, 66L)) {
            line("    new frame every %d ms, early request → DeviceBusy 0x2019 → ".format(n) + run(0, 0, 700, newFrameEvery = n, notReady = 0x2019))
            line("    new frame every %d ms, early request → GeneralError 0x2002 → ".format(n) + run(0, 0, 700, newFrameEvery = n, notReady = 0x2002))
        }
        File("build/reports").mkdirs()
        File("build/reports/scai-liveview-bottleneck.txt").writeText(out.toString())
    }
}
