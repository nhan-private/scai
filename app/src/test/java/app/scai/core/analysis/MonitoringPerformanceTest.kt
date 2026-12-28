package app.scai.core.analysis

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Per-tool cost at a realistic processing size, and the effect of live-view JPEG compression on
 * the tools (real JPEG encode/decode through Android's codec, native graphics).
 * Timings are JVM numbers — a relative baseline, not phone performance.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MonitoringPerformanceTest {
    private val w = 960; private val h = 640

    private fun natural(): IntArray {
        // Structured content: bars + ramp + edges, so every tool has work to do.
        val bars = TestPatterns.bars(w / 7 + 1, h)
        val bw = (w / 7 + 1) * 7
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            if (y < h / 2) bars[y * bw + x] else { val v = (x * 255 / (w - 1) + (if ((x / 40 + y / 40) % 2 == 0) 0 else 30)).coerceAtMost(255); TestPatterns.rgb(v, v, v) }
        }
    }

    private fun time(runs: Int = 30, block: () -> Unit): Double {
        repeat(5) { block() } // warm-up (JIT)
        val t0 = System.nanoTime(); repeat(runs) { block() }
        return (System.nanoTime() - t0) / 1e6 / runs
    }

    @Test fun perToolCostAtProcessingResolution() {
        val px = natural(); val n = w * h
        val luma = IntArray(n); val ov = IntArray(n); val fc = IntArray(n)
        val wave = WaveformTool(); val waveOut = IntArray(360 * 256)
        val vec = VectorscopeTool(); val vecOut = IntArray(256 * 256)
        val hist = IntArray(256); val r = IntArray(256); val g = IntArray(256); val b = IntArray(256)
        LumaPlane.compute(px, n, luma)
        val results = linkedMapOf(
            "luma plane" to time { LumaPlane.compute(px, n, luma) },
            "histogram" to time { HistogramTool.luma(luma, n, hist) },
            "RGB histogram" to time { HistogramTool.rgb(px, n, r, g, b) },
            "waveform (luma)" to time { wave.render(px, luma, w, h, ScopeMode.LUMA, 360, waveOut) },
            "waveform (RGB parade)" to time { wave.render(px, luma, w, h, ScopeMode.RGB_PARADE, 360, waveOut) },
            "vectorscope" to time { vec.render(px, w, h, vecOut) },
            "false colour" to time { FalseColorTool.render(luma, n, fc) },
            "zebra" to time { ZebraTool.render(luma, w, h, 95, 0, 0, ov) },
            "peaking" to time { PeakingTool.render(luma, w, h, 0.5f, 0xFF0000, ov) },
            "exposure" to time { ExposureTool.measure(hist, n) },
        )
        val analyzer = FrameAnalyzer()
        val all = MonitorSettings(tools = 7, scopes = 7, rgbHistogram = true, exposureMeter = true)
        val everything = time { analyzer.analyze(px, w, h, all, ov, fc) }
        val report = results.entries.joinToString("\n") { "  %-22s %6.2f ms".format(it.key, it.value) } +
            "\n  %-22s %6.2f ms".format("ALL tools (analyzer)", everything)
        println("Monitoring tools, ${w}×${h} px (JVM, not a phone):\n$report")
        assertTrue(report, everything < 250.0)
    }

    /** Frame-thread overlay pass (luma + zebra + peaking + false colour), one band vs two bands. */
    @Test fun overlayPassOnTwoBands() {
        val px = natural(); val n = w * h
        val ov1 = IntArray(n); val fc1 = IntArray(n); val ov2 = IntArray(n); val fc2 = IntArray(n)
        val s = MonitorSettings(tools = 7, scopes = 0)
        val one = FrameAnalyzer()
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val two = FrameAnalyzer(pool)
            val t1 = time(60) { one.analyze(px, w, h, s, ov1, fc1, overlays = true, scopes = false) }
            val t2 = time(60) { two.analyze(px, w, h, s, ov2, fc2, overlays = true, scopes = false) }
            println("Overlay pass ${w}×${h} (JVM, not a phone): one band %.2f ms, two bands %.2f ms".format(t1, t2))
            // Same frame count on both analyzers, so the zebra phase matches: outputs must be identical.
            assertTrue("overlay identical", ov1.contentEquals(ov2))
            assertTrue("false colour identical", fc1.contentEquals(fc2))
        } finally { pool.shutdown() }
    }

    /** T-LV-6 (analysis part): with every tool on, a steady-state frame allocates (almost) nothing. */
    @Test fun analysisDoesNotAllocatePerFrame() {
        val bean = runCatching { Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null) }.getOrNull()
        val m = runCatching { Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType) }.getOrNull()
        org.junit.Assume.assumeTrue("per-thread allocation counter unavailable on this JVM", bean != null && m != null)
        fun allocated() = m!!.invoke(bean, Thread.currentThread().id) as Long
        val px = natural(); val n = w * h
        val ov = IntArray(n); val fc = IntArray(n)
        val analyzer = FrameAnalyzer()
        val all = MonitorSettings(tools = 7, scopes = 7, rgbHistogram = true, exposureMeter = true)
        repeat(5) { analyzer.analyze(px, w, h, all, ov, fc) }
        val a0 = allocated()
        repeat(20) { analyzer.analyze(px, w, h, all, ov, fc) }
        val perFrameKb = (allocated() - a0) / 20 / 1024.0
        println("Analysis allocation, all tools, ${w}×${h}: %.1f KB per frame".format(perFrameKb))
        // Was ~2,400 KB per frame before Phase 06 (vectorscope allocated a Pair per pixel).
        assertTrue("allocated $perFrameKb KB per frame", perFrameKb < 16.0)
    }

    private fun jpegRoundTrip(px: IntArray, width: Int, height: Int, quality: Int): IntArray {
        val bmp = Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
        val jpg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        val back = BitmapFactory.decodeByteArray(jpg, 0, jpg.size)
        return IntArray(width * height).also { back.getPixels(it, 0, width, 0, 0, width, height) }
    }

    @Test fun liveViewJpegCompressionEffectOnTheTools() {
        val barW = 64; val bh = 64; val bw = barW * 7
        val exact = TestPatterns.bars(barW, bh)
        val lines = StringBuilder("Effect of JPEG compression on scopes (75 % bars, ${bw}×$bh):\n")
        for (q in listOf(90, 75, 50)) {
            val jpg = jpegRoundTrip(exact, bw, bh, q)
            // Luma error at bar centres (away from chroma-subsampled edges).
            var worstLuma = 0
            var spread = 0
            for ((i, bar) in TestPatterns.bars75.withIndex()) {
                val (cr, cg, cb) = bar.second
                val c = jpg[(bh / 2) * bw + i * barW + barW / 2]
                worstLuma = maxOf(worstLuma, abs(LumaPlane.luma(c) - LumaPlane.luma(TestPatterns.rgb(cr, cg, cb))))
                val (x0, y0) = VectorscopeTool.position(cr, cg, cb)
                val (x1, y1) = VectorscopeTool.position((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                spread = maxOf(spread, maxOf(abs(x1 - x0), abs(y1 - y0)))
            }
            // Peaking false positives inside flat bars (block / ringing artefacts).
            val luma = IntArray(bw * bh).also { LumaPlane.compute(jpg, it.size, it) }
            val ov = IntArray(bw * bh); PeakingTool.render(luma, bw, bh, 1f, 0xFF0000, ov)
            val inside = (0 until bw * bh).count { i -> val x = i % bw; val xb = x % barW; ov[i] != 0 && xb in 8 until barW - 8 }
            val ovf = IntArray(bw * bh); PeakingTool.renderFiltered(luma, bw, bh, 1f, 0xFF0000, ovf, ByteArray(bw * bh))
            val insideF = (0 until bw * bh).count { i -> val x = i % bw; val xb = x % barW; ovf[i] != 0 && xb in 8 until barW - 8 }
            val edgeRaw = ov.count { it != 0 } - inside; val edgeF = ovf.count { it != 0 } - insideF
            lines.append("  quality $q: luma error at bar centres ≤ $worstLuma code(s), vectorscope offset ≤ $spread px, " +
                "peaking marks inside flat bars at max sensitivity: $inside (noise filter: $insideF); marks near bar edges $edgeRaw (filter: $edgeF)\n")
            assertTrue("filter never adds marks", insideF <= inside)
            assertTrue("q$q luma", worstLuma <= 6)
        }
        println(lines)
    }
}
