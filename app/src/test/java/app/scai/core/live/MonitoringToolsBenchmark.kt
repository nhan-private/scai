package app.scai.core.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.LiveFrame
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random

/**
 * Phase 09 benchmark: cost of each monitoring tool and of tool combinations in SCAI's real live-view
 * pipeline (MonitorPipeline: real JPEG decode, scaling, tools, scope worker, bitmap pools).
 *
 * The frame source is a paced in-process flow (no camera, no USB): it isolates what the tools cost.
 * HOST JVM ONLY, 4-core build computer. Not a phone, not a camera: on a phone the numbers will differ,
 * and composition guides (drawn by the UI) and GPU work are not part of this measurement.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MonitoringToolsBenchmark {
    private val out = StringBuilder()
    private fun line(s: String = "") { out.appendLine(s); println(s) }

    private fun photoJpeg(w: Int, h: Int, quality: Int, seed: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h); val r = Random(seed)
        for (y in 0 until h) for (x in 0 until w) {
            val n = r.nextInt(-10, 11)
            px[y * w + x] = Color.rgb(((x * 255 / w) + n).coerceIn(0, 255), ((y * 255 / h) + n).coerceIn(0, 255), (128 + n + (x xor y and 31)).coerceIn(0, 255))
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
        val c = Canvas(b)
        c.drawCircle(w / 2f, h / 2f, h / 4f, Paint().apply { color = Color.WHITE }) // clipped highlight
        c.drawRect(0f, h * 0.8f, w * 0.2f, h.toFloat(), Paint().apply { color = Color.BLACK }) // crushed shadow
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    }

    private val frames by lazy { (1..4).map { photoJpeg(1024, 680, 80, it) } }

    /** Paced source: a new frame every [periodMs] (0 = as fast as the pipeline takes them). */
    private fun source(periodMs: Long): Flow<LiveFrame> = flow {
        var i = 0
        while (true) {
            val j = frames[i++ % frames.size]
            emit(LiveFrame(j, 0, j.size, System.nanoTime()))
            if (periodMs > 0) delay(periodMs)
        }
    }

    // ---- JVM measurement helpers (reflection: android.jar has no java.lang.management)
    private val mf = Class.forName("java.lang.management.ManagementFactory")
    private val threads = mf.getMethod("getThreadMXBean").invoke(null)
    private val tCls = Class.forName("com.sun.management.ThreadMXBean")
    private fun usage(): Pair<Long, Long> {
        var cpu = 0L; var alloc = 0L
        for (t in Thread.getAllStackTraces().keys.filter { it.name.startsWith("DefaultDispatcher") || it.name.startsWith("lv-") }) {
            cpu += (tCls.getMethod("getThreadCpuTime", Long::class.javaPrimitiveType).invoke(threads, t.id) as Long).coerceAtLeast(0)
            alloc += (tCls.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType).invoke(threads, t.id) as Long).coerceAtLeast(0)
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

    private class Sample(val fps: Double, val latP50: Double, val latP95: Double, val procMean: Double, val procP95: Double,
                         val cpu: Double, val allocMBs: Double, val gcCount: Long, val gcMs: Long, val scopeRuns: Long, val scopeSkips: Long,
                         val scopeMs: Float, val bitmapsDuring: Long, val corrupt: Long, val lutMs: Float = 0f)

    private fun measure(m: MonitorSettings, periodMs: Long, seconds: Double, lut: app.scai.core.analysis.Lut? = null): Sample {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx)
        settings.updateMonitor { m }
        val pipeline = MonitorPipeline(settings) { lut }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val lat = CopyOnWriteArrayList<Double>(); val proc = CopyOnWriteArrayList<Double>()
            val measuringFlag = java.util.concurrent.atomic.AtomicBoolean(false)
            scope.launch {
                var last = -1L
                pipeline.frames.collect { f ->
                    if (f != null && f.sequence != last) {
                        last = f.sequence
                        if (measuringFlag.get()) { lat += (System.nanoTime() - f.receivedNanos) / 1e6; proc += (f.decodeMillis + f.analysisMillis).toDouble() }
                    }
                }
            }
            scope.launch { pipeline.runJpeg(source(periodMs)) }
            runBlocking { delay(1200) } // warm-up (JIT, pools)
            val c0 = pipeline.counters(); val u0 = usage(); val g0 = gc()
            val t0 = System.nanoTime(); measuringFlag.set(true)
            runBlocking { delay((seconds * 1000).toLong()) }
            measuringFlag.set(false)
            val dt = (System.nanoTime() - t0) / 1e9
            val c1 = pipeline.counters(); val u1 = usage(); val g1 = gc()
            return Sample((c1.displayed - c0.displayed) / dt, pct(lat, 0.5), pct(lat, 0.95), proc.average(), pct(proc, 0.95),
                (u1.first - u0.first) / 1e9 / dt * 100, (u1.second - u0.second) / 1e6 / dt, g1.first - g0.first, g1.second - g0.second,
                c1.scopeRuns - c0.scopeRuns, c1.scopeSkips - c0.scopeSkips, c1.lastScopeMillis, c1.bitmapAllocations - c0.bitmapAllocations,
                c1.corrupt, pipeline.lutMillis)
        } finally { scope.cancel(); pipeline.release() }
    }

    private val base = MonitorSettings(tools = 0, scopes = 0)
    private val scenarios: List<Pair<String, MonitorSettings>> = listOf(
        "B0  no tools" to base,
        "S1  zebra 95 %" to base.copy(tools = 1),
        "S2  focus peaking (noise filter on)" to base.copy(tools = 4),
        "S3  focus peaking (noise filter off)" to base.copy(tools = 4, peakingNoiseFilter = false),
        "S4  false colour" to base.copy(tools = 2),
        "S5  highlight & shadow warning" to base.copy(clipWarning = true),
        "S6  luma histogram" to base.copy(scopes = 1),
        "S7  RGB histogram" to base.copy(rgbHistogram = true),
        "S8  waveform (luma)" to base.copy(scopes = 2),
        "S9  waveform (RGB parade)" to base.copy(scopes = 2, scopeMode = ScopeMode.RGB_PARADE),
        "S10 vectorscope" to base.copy(scopes = 4),
        "S11 exposure meter" to base.copy(exposureMeter = true),
        "S12 display sharpening 50 %" to base.copy(sharpen = 0.5f),
        "S13 S-Log3 → Rec.709 view" to base.copy(profile = InputProfile.SLog3),
        "M1  peaking + zebra + histogram" to base.copy(tools = 1 or 4, scopes = 1),
        "M2  peaking + zebra + warning + false colour + histogram + RGB + waveform" to
            base.copy(tools = 7, scopes = 3, clipWarning = true, rgbHistogram = true),
        "H1  everything: all overlays + all scopes (parade) + exposure + sharpening + S-Log3" to
            base.copy(tools = 7, scopes = 7, clipWarning = true, rgbHistogram = true, exposureMeter = true, scopeMode = ScopeMode.RGB_PARADE,
                sharpen = 0.5f, profile = InputProfile.SLog3),
    )

    @Test fun report() {
        line("MONITORING TOOLS BENCHMARK (Phase 09) — SCAI's MonitorPipeline with real JPEG decode, host JVM")
        line("NOT a phone or camera measurement. Source: in-process 1024×680 JPEG frames (4 variants, ~${frames.first().size / 1024} KB).")
        line("Host: ${Runtime.getRuntime().availableProcessors()} cores. Processing width: 960 px (app default). CPU/alloc = pipeline threads.")
        line("Paced = new frame every 33 ms (30 fps source). Max = frames offered as fast as the pipeline takes them.")
        line("proc = decode + tools on the frame thread for the frames displayed (scopes run on their own worker: 'scope ms').")
        line()
        line("%-80s | %6s %6s %6s | %6s %6s | %5s %6s | %4s | %8s | %6s".format("scenario", "fps", "p50ms", "p95ms", "proc", "p95", "CPU%", "MB/s", "GC", "scopes", "max fps"))
        for ((name, m) in scenarios) {
            val paced = measure(m, 33, 4.0)
            val max = measure(m, 0, 2.5)
            line("%-80s | %6.1f %6.1f %6.1f | %6.1f %6.1f | %5.0f %6.1f | %4d | %3d/%-4d | %6.1f".format(name,
                paced.fps, paced.latP50, paced.latP95, paced.procMean, paced.procP95, paced.cpu, paced.allocMBs, paced.gcCount,
                paced.scopeRuns, paced.scopeSkips, max.fps))
            assertEquals("$name: no corrupt frames", 0, paced.corrupt + max.corrupt)
            assertTrue("$name: no bitmap allocation in steady state (${paced.bitmapsDuring})", paced.bitmapsDuring == 0L)
        }
        line()
        line("scopes = scope analyses run / frames whose scopes were skipped because the worker was busy (paced run).")
        val dir = File("build/reports").apply { mkdirs() }
        File(dir, "scai-monitoring-tools.txt").writeText(out.toString())
    }

    /** A 33³ creative LUT (contrast S-curve, warm shift, saturation +20 %): a realistic 3D workload. */
    private val creativeLut by lazy {
        val n = 33
        val sb = StringBuilder("TITLE \"bench creative\"\nLUT_3D_SIZE $n\n")
        fun s(x: Double) = (x * x * (3 - 2 * x)).coerceIn(0.0, 1.0)
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            val rr = r / 32.0; val gg = g / 32.0; val bb = b / 32.0
            val y = 0.2126 * rr + 0.7152 * gg + 0.0722 * bb
            fun sat(c: Double) = (y + (c - y) * 1.2).coerceIn(0.0, 1.0)
            sb.append(String.format(java.util.Locale.US, "%.5f %.5f %.5f\n", s(sat(rr) * 1.03), s(sat(gg)), s(sat(bb) * 0.95)))
        }
        app.scai.core.analysis.Lut.parse(sb.toString().toByteArray())
    }

    private val phase10: List<Triple<String, MonitorSettings, Boolean>> = listOf(
        Triple("P0  no scopes, no LUT", base, false),
        Triple("P1  waveform (luma)", base.copy(scopes = 2), false),
        Triple("P2  waveform (red channel)", base.copy(scopes = 2, scopeMode = ScopeMode.RED), false),
        Triple("P3  vectorscope", base.copy(scopes = 4), false),
        Triple("P4  vectorscope 2× + hue/saturation", base.copy(scopes = 4, vectorscopeZoom = 2, hueSatPanel = true), false),
        Triple("P5  waveform (parade) + vectorscope", base.copy(scopes = 6, scopeMode = ScopeMode.RGB_PARADE), false),
        Triple("P6  LUT 33³ only", base.copy(lutEnabled = true), true),
        Triple("P7  LUT 33³ + waveform + vectorscope", base.copy(lutEnabled = true, scopes = 6, scopeMode = ScopeMode.RGB_PARADE), true),
        Triple("P8  LUT + scopes + hue/sat + peaking + zebra + histogram", base.copy(lutEnabled = true, scopes = 7, hueSatPanel = true, tools = 5), true),
        Triple("P9  everything: LUT + all scopes + all overlays + warnings + sharpening", base.copy(lutEnabled = true, scopes = 7, hueSatPanel = true,
            tools = 7, clipWarning = true, rgbHistogram = true, exposureMeter = true, scopeMode = ScopeMode.RGB_PARADE, sharpen = 0.5f), true),
    )

    @Test fun phase10Report() {
        line("SCOPES & LUT BENCHMARK (Phase 10) — SCAI's MonitorPipeline with real JPEG decode, host JVM")
        line("NOT a phone or camera measurement. Source: in-process 1024×680 JPEG frames. Host: ${Runtime.getRuntime().availableProcessors()} cores.")
        line("LUT = 33³ 3D .cube (creative S-curve + saturation), trilinear, applied at the 960 px processing width.")
        line()
        line("%-72s | %6s %6s %6s | %6s %6s | %6s | %5s %6s | %8s | %6s".format("scenario", "fps", "p50ms", "p95ms", "proc", "p95", "LUT ms", "CPU%", "MB/s", "scopes", "max fps"))
        for ((name, m, useLut) in phase10) {
            val lut = if (useLut) creativeLut else null
            val paced = measure(m, 33, 4.0, lut)
            val max = measure(m, 0, 2.5, lut)
            line("%-72s | %6.1f %6.1f %6.1f | %6.1f %6.1f | %6.2f | %5.0f %6.1f | %3d/%-4d | %6.1f".format(name,
                paced.fps, paced.latP50, paced.latP95, paced.procMean, paced.procP95, paced.lutMs, paced.cpu, paced.allocMBs,
                paced.scopeRuns, paced.scopeSkips, max.fps))
            assertEquals("$name: no corrupt frames", 0, paced.corrupt + max.corrupt)
            assertTrue("$name: no bitmap allocation in steady state (${paced.bitmapsDuring})", paced.bitmapsDuring == 0L)
        }
        line()
        // LUT pass alone: one thread vs two row bands (what the pipeline does on ≥ 4 cores).
        val w = 960; val h = 638; val src = IntArray(w * h) { i -> val x = i % w; val y = i / w; (0xFF shl 24) or ((x * 255 / w) shl 16) or ((y * 255 / h) shl 8) or ((x xor y) and 0xFF) }
        val px = IntArray(w * h); val lut = creativeLut
        fun time(runs: Int, block: () -> Unit): Double { repeat(5) { block() }; val t0 = System.nanoTime(); repeat(runs) { block() }; return (System.nanoTime() - t0) / 1e6 / runs }
        val one = time(30) { System.arraycopy(src, 0, px, 0, px.size); lut.apply(px, px.size, 1f) }
        val ex = java.util.concurrent.Executors.newSingleThreadExecutor()
        val two = time(30) {
            System.arraycopy(src, 0, px, 0, px.size); val mid = px.size / 2
            val f = ex.submit { lut.apply(px, mid, px.size, 1f) }; lut.apply(px, 0, mid, 1f); f.get()
        }
        ex.shutdown()
        line("LUT 33³ on 960×638 (incl. 2.4 MB copy): one thread %.2f ms, two row bands %.2f ms".format(one, two))
        val dir = File("build/reports").apply { mkdirs() }
        File(dir, "scai-scopes-lut.txt").writeText(out.toString())
    }

    /**
     * Phase 14: the heavy scenarios, each measured [REPEATS] times in interleaved order (so a slow
     * spell of the host hits every scenario alike), reported as the median of the repeats. Single-run
     * numbers of earlier phases moved by up to ×3 when the build ran other tasks at the same time.
     */
    @Test fun phase14Report() {
        val scenarios = listOf(
            Triple("B0  no tools", base, false),
            Triple("S2  focus peaking (noise filter on)", base.copy(tools = 4), false),
            Triple("S12 display sharpening 50 %", base.copy(sharpen = 0.5f), false),
            Triple("T1  S-Log3 view + sharpening 50 %", base.copy(profile = InputProfile.SLog3, sharpen = 0.5f), false),
            Triple("T2  LUT 33³ + sharpening 50 %", base.copy(lutEnabled = true, sharpen = 0.5f), true),
            Triple("T3  peaking + zebra + sharpening 50 %", base.copy(tools = 5, sharpen = 0.5f), false),
            scenarios.last().let { Triple("H1  everything (Phase 09 H1)", it.second, false) },
            phase10.last().let { Triple("P9  everything + LUT (Phase 10 P9)", it.second, true) },
        )
        line("PHASE 14 PIPELINE BENCHMARK — median of $REPEATS interleaved runs per scenario, host JVM (NOT a phone or camera)")
        line("Source: in-process 1024×680 JPEG frames. Host: ${Runtime.getRuntime().availableProcessors()} cores. Paced = 33 ms source; max = unpaced.")
        line()
        line("%-40s | %6s %6s %6s | %6s %6s | %5s | %7s | %s".format("scenario", "fps", "p50ms", "p95ms", "proc", "p95", "CPU%", "max fps", "proc of each run"))
        val runs = scenarios.associate { it.first to ArrayList<Pair<Sample, Sample>>() }
        repeat(REPEATS) {
            for ((name, m, useLut) in scenarios) {
                val lut = if (useLut) creativeLut else null
                val paced = measure(m, 33, 3.0, lut); val max = measure(m, 0, 2.0, lut)
                assertEquals("$name: no corrupt frames", 0, paced.corrupt + max.corrupt)
                assertTrue("$name: no bitmap allocation in steady state", paced.bitmapsDuring == 0L)
                runs.getValue(name) += paced to max
            }
        }
        fun med(l: List<Double>) = l.sorted()[l.size / 2]
        for ((name, _, _) in scenarios) {
            val r = runs.getValue(name)
            line("%-40s | %6.1f %6.1f %6.1f | %6.1f %6.1f | %5.0f | %7.1f | %s".format(name,
                med(r.map { it.first.fps }), med(r.map { it.first.latP50 }), med(r.map { it.first.latP95 }),
                med(r.map { it.first.procMean }), med(r.map { it.first.procP95 }), med(r.map { it.first.cpu }), med(r.map { it.second.fps }),
                r.joinToString(" / ") { "%.1f".format(it.first.procMean) }))
        }
        File(File("build/reports").apply { mkdirs() }, "scai-phase14-pipeline.txt").writeText(out.toString())
    }

    /** Fixed costs around the tools, on the frame thread (host Skia, not a phone). */
    @Test fun stageCosts() {
        val full = android.graphics.BitmapFactory.decodeByteArray(frames[0], 0, frames[0].size)
        val w = full.width; val h = full.height; val pw = 960; val ph = h * pw / w
        val small = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h); val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val opts = android.graphics.BitmapFactory.Options().apply { inMutable = true; inBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        fun time(runs: Int = 40, block: () -> Unit): Double { repeat(8) { block() }; val t0 = System.nanoTime(); repeat(runs) { block() }; return (System.nanoTime() - t0) / 1e6 / runs }
        val r = linkedMapOf(
            "JPEG decode 1024×680 (into reused bitmap)" to time { android.graphics.BitmapFactory.decodeByteArray(frames[0], 0, frames[0].size, opts) },
            "scale 1024→960 (Canvas.drawBitmap, filtered)" to time { Canvas(small).drawBitmap(full, null, android.graphics.Rect(0, 0, pw, ph), paint) },
            "getPixels 960 px wide" to time { small.getPixels(px, 0, pw, 0, 0, pw, ph) },
            "getPixels 1024 px wide (full frame)" to time { full.getPixels(px, 0, w, 0, 0, w, h) },
            "setPixels 960 px wide (overlay layer)" to time { small.setPixels(px, 0, pw, 0, 0, pw, ph) },
            "copy to scope worker (System.arraycopy)" to time { System.arraycopy(px, 0, IntArray(0).let { px }, 0, pw * ph) },
        )
        val text = "Frame-thread stage costs (host JVM + host Skia; relative only, not a phone):\n" +
            r.entries.joinToString("\n") { "  %-48s %6.2f ms".format(it.key, it.value) }
        println(text)
        File(File("build/reports").apply { mkdirs() }, "scai-monitoring-stages.txt").writeText(text + "\n")
    }

    /**
     * Lifecycle / leak check: switching tools on and off every 100 ms while frames flow. No frame may
     * fail, and a steady configuration afterwards must allocate nothing (pools of 3, re-allocated only
     * when sizes change).
     */
    @Test fun togglingToolsWhileRunningStaysBounded() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx)
        val pipeline = MonitorPipeline(settings) { null }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            scope.launch { pipeline.runJpeg(source(10)) }
            runBlocking {
                repeat(60) { i ->
                    settings.updateMonitor { scenarios[i % scenarios.size].second }
                    delay(100)
                }
            }
            val c = pipeline.counters()
            // Then hold one configuration: a steady state must allocate no bitmap and no analysis buffer.
            settings.updateMonitor { scenarios.last().second }
            runBlocking { delay(800) }
            val s0 = pipeline.counters(); val a0 = pipeline.analysisAllocations
            runBlocking { delay(1500) }
            val s1 = pipeline.counters()
            println("Toggle test: received ${c.received}, displayed ${c.displayed}, corrupt ${c.corrupt}, bitmaps allocated while toggling ${c.bitmapAllocations}, " +
                "analysis buffers ${pipeline.analysisAllocations}; steady state after toggling: ${s1.displayed - s0.displayed} frames, ${s1.bitmapAllocations - s0.bitmapAllocations} bitmaps")
            assertEquals(0, s1.corrupt)
            assertTrue("frames kept flowing", c.displayed > 100 && s1.displayed - s0.displayed > 30)
            // Bitmaps are re-allocated only when a pool's size changes (e.g. sharpening switches between the full
            // frame and the processing-size image); a steady configuration allocates none.
            assertEquals(0, s1.bitmapAllocations - s0.bitmapAllocations)
            assertEquals(a0, pipeline.analysisAllocations)
            assertTrue("analysis buffers ${pipeline.analysisAllocations}", pipeline.analysisAllocations <= 6)
        } finally { scope.cancel(); pipeline.release() }
    }

    // The full build runs one pass (about 75 s); SCAI_BENCH_REPEATS=5 gives the medians in the Phase 14 report.
    private companion object { val REPEATS = System.getenv("SCAI_BENCH_REPEATS")?.toIntOrNull()?.coerceIn(1, 9) ?: 1 }
}
