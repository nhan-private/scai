package app.scai.core.analysis

import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Phase 14 profiling: each monitoring kernel timed on its own (one thread, after JIT warm-up), on a
 * 960 × 638 frame of the same synthetic "photo" content the pipeline benchmarks use (gradients, ±10
 * noise, a clipped disc, a crushed block). It answers "where do the milliseconds of a tool go" without
 * the decode, scaling, bitmap and thread hand-over costs that the pipeline benchmarks include.
 *
 * HOST JVM ONLY (4-core build computer). Relative numbers, not phone numbers.
 */
class ToolKernelBenchmark {
    private val w = 960; private val h = 638; private val n = w * h

    private fun photo(seed: Int): IntArray {
        val r = Random(seed)
        val px = IntArray(n)
        for (y in 0 until h) for (x in 0 until w) {
            val d = r.nextInt(-10, 11)
            var rr = ((x * 255 / w) + d).coerceIn(0, 255); var gg = ((y * 255 / h) + d).coerceIn(0, 255)
            var bb = (128 + d + (x xor y and 31)).coerceIn(0, 255)
            val dx = x - w / 2; val dy = y - h / 2
            if (dx * dx + dy * dy < (h / 4) * (h / 4)) { rr = 255; gg = 255; bb = 255 }
            if (x < w / 5 && y > h * 8 / 10) { rr = 0; gg = 0; bb = 0 }
            px[y * w + x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
        return px
    }

    private fun time(runs: Int = 60, block: () -> Unit): Double {
        repeat(40) { block() } // JIT warm-up
        val samples = DoubleArray(runs)
        for (i in 0 until runs) { val t0 = System.nanoTime(); block(); samples[i] = (System.nanoTime() - t0) / 1e6 }
        samples.sort()
        return samples[runs / 2] // median
    }

    @Test fun report() {
        val px = photo(1); val luma = IntArray(n); LumaPlane.compute(px, n, luma)
        val ov = IntArray(n); val fc = IntArray(n); val mask = ByteArray(n); val dst = IntArray(n)
        val lut = Lut.parse(cube(33)); lut.prepare(1f)
        val work = px.copyOf()
        val edges = run { PeakingTool.mask(luma, w, h, 0.5f, mask, 0, h); mask.count { it.toInt() != 0 } }
        val rows = linkedMapOf(
            "luma plane" to time { LumaPlane.compute(px, n, luma) },
            "zebra 95 % (writes every pixel)" to time { ZebraTool.render(luma, w, h, 95, 0, 0, ov) },
            "overlay clear (fill 0)" to time { ov.fill(0) },
            "highlight/shadow warning" to time { ClipWarningTool.render(luma, w, h, 95, 3, ov) },
            "false colour" to time { FalseColorTool.render(luma, n, fc) },
            "peaking, unfiltered (render)" to time { PeakingTool.render(luma, w, h, 0.5f, 0xFF0000, ov) },
            "peaking pass 1 (mask)" to time { PeakingTool.mask(luma, w, h, 0.5f, mask, 0, h) },
            "peaking pass 2 (draw, noise filter)" to time { PeakingTool.draw(mask, w, h, 0xFF0000, ov, 0, h) },
            "sharpening 50 %" to time { SharpenTool.apply(px, dst, w, h, 0.5f) },
            "LUT 33³, intensity 100 %" to time { System.arraycopy(px, 0, work, 0, n); lut.apply(work, n, 1f) },
            "LUT 33³, intensity 60 %" to time { System.arraycopy(px, 0, work, 0, n); lut.apply(work, n, 0.6f) },
            "arraycopy (reference)" to time { System.arraycopy(px, 0, work, 0, n) },
        )
        // The same tools through FrameAnalyzer.analyze (what the frame thread calls), 1 and 2 threads.
        val helper = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "bench-helper").apply { isDaemon = true } }
        val base = app.scai.settings.MonitorSettings(tools = 0, scopes = 0)
        val cases = listOf(
            "zebra" to base.copy(tools = 1),
            "peaking (noise filter on)" to base.copy(tools = 4),
            "peaking (noise filter off)" to base.copy(tools = 4, peakingNoiseFilter = false),
            "zebra + peaking + false colour + warning" to base.copy(tools = 7, clipWarning = true),
        )
        try {
            for ((name, m) in cases) for ((label, ex) in listOf("1 thread" to null, "2 bands" to helper)) {
                val a = FrameAnalyzer(ex)
                rows["analyze: $name, $label"] = time { a.analyze(px, w, h, m, ov, fc, overlays = true, scopes = false) }
            }
        } finally { helper.shutdownNow() }
        val sb = StringBuilder()
        sb.appendLine("MONITORING KERNELS, ONE THREAD, ${w}×$h, median of 60 after 40 warm-up runs (host JVM, not a phone)")
        sb.appendLine("Edge pixels at peaking sensitivity 0.5: $edges of $n (${"%.1f".format(edges * 100.0 / n)} %)")
        for ((k, v) in rows) sb.appendLine("  %-40s %7.2f ms".format(k, v))
        println(sb)
        File("build/reports").apply { mkdirs() }.resolve("scai-tool-kernels.txt").writeText(sb.toString())
    }

    private fun cube(size: Int): ByteArray {
        val sb = StringBuilder("LUT_3D_SIZE $size\n")
        val m = size - 1.0
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            fun s(x: Double) = (x * x * (3 - 2 * x)).coerceIn(0.0, 1.0)
            sb.append(String.format(java.util.Locale.US, "%.5f %.5f %.5f\n", s(r / m * 1.03), s(g / m), s(b / m * 0.95)))
        }
        return sb.toString().toByteArray()
    }
}
