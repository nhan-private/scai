package app.scai.core.analysis

import app.scai.core.analysis.TestPatterns.bars
import app.scai.core.analysis.TestPatterns.bars75
import app.scai.core.live.LiveViewGeometry
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Accuracy of every monitoring tool against exact test images, with expected values computed from
 * the BT.709 / Rec.709 definitions (not from SCAI's code).
 */
class MonitoringAccuracyTest {
    private fun lumaOf(px: IntArray) = IntArray(px.size).also { LumaPlane.compute(px, px.size, it) }

    // ---------------------------------------------------------------- luma, histograms

    @Test fun lumaMatchesBt709WithinHalfACode() {
        val r = Random(7)
        repeat(20_000) {
            val (cr, cg, cb) = Triple(r.nextInt(256), r.nextInt(256), r.nextInt(256))
            val l = LumaPlane.luma(TestPatterns.rgb(cr, cg, cb))
            assertTrue("($cr,$cg,$cb) → $l", abs(l - TestPatterns.bt709Luma(cr, cg, cb)) <= 0.51) // rounding + coefficient quantisation (≈0.003)
        }
    }

    @Test fun histogramsOfColourBarsAreExact() {
        val barW = 40; val h = 30
        val px = bars(barW, h); val luma = lumaOf(px)
        val hist = IntArray(256); HistogramTool.luma(luma, px.size, hist)
        // Every bar's pixels land in one bin at its BT.709 luma (±1).
        for ((_, c) in bars75) {
            val exact = TestPatterns.bt709Luma(c.first, c.second, c.third)
            val bin = Math.round(exact).toInt()
            assertTrue(hist[bin] >= barW * h)
        }
        assertEquals(px.size, hist.sum())
        val r = IntArray(256); val g = IntArray(256); val b = IntArray(256)
        HistogramTool.rgb(px, px.size, r, g, b)
        assertEquals(4 * barW * h, r[191]); assertEquals(3 * barW * h, r[0])   // W Yl Mg R / Cy G B
        assertEquals(4 * barW * h, g[191]); assertEquals(4 * barW * h, b[191])
    }

    // ---------------------------------------------------------------- waveform

    @Test fun waveformOfARampIsADiagonal() {
        val w = 256; val h = 20
        val px = TestPatterns.ramp(w, h)
        val tool = WaveformTool(); val out = IntArray(w * 256)
        tool.render(px, lumaOf(px), w, h, ScopeMode.LUMA, w, out)
        for (x in 0 until w) {
            val level = x * 255 / (w - 1)
            assertEquals("column $x", h, tool.count(x, level))
            assertTrue("drawn at row ${255 - level}", out[(255 - level) * w + x] != 0)
        }
    }

    @Test fun waveformOfAStepWedgeShowsElevenLevels() {
        val w = 330; val h = 10
        val px = IntArray(w * h) { i -> val v = ((i % w) / 30) * 255 / 10; TestPatterns.rgb(v, v, v) }
        val tool = WaveformTool(); val out = IntArray(w * 256)
        tool.render(px, lumaOf(px), w, h, ScopeMode.LUMA, w, out)
        for (step in 0..10) assertEquals(h, tool.count(step * 30 + 15, step * 255 / 10))
    }

    @Test fun paradeSeparatesChannels() {
        val px = bars(30, 10); val w = 210
        val out = IntArray(w * 256)
        WaveformTool().render(px, lumaOf(px), w, 10, ScopeMode.RGB_PARADE, w, out)
        val third = w / 3
        // Red parade third: red bars (W Yl Mg R) at 191, others at 0; never at any other level.
        for (c in 0 until third) for (lv in 1 until 256) if (lv != 191) assertEquals(0, out[(255 - lv) * w + c])
    }

    // ---------------------------------------------------------------- vectorscope

    @Test fun vectorscopePlacesBarsOnTheirBt709Targets() {
        val barW = 20; val h = 10
        val px = bars(barW, h)
        val tool = VectorscopeTool(); val out = IntArray(256 * 256)
        tool.render(px, barW * 7, h, out)
        for ((name, c) in bars75) {
            val (cb, cr) = TestPatterns.bt709CbCr(c.first, c.second, c.third)
            val ex = 128 + cb * 256; val ey = 128 - cr * 256
            val (x, y) = VectorscopeTool.position(c.first, c.second, c.third)
            assertTrue("$name x $x vs $ex", abs(x - ex) <= 1.5); assertTrue("$name y $y vs $ey", abs(y - ey) <= 1.5)
            assertEquals(name, barW * h, tool.count(x, y))
        }
        // White/grey has no chroma: the centre.
        assertEquals(128 to 128, VectorscopeTool.position(191, 191, 191))
        // UI targets are the same points.
        VectorscopeTool.targets().forEach { (n, x, y) ->
            val c = bars75.first { it.first == n }.second
            assertEquals(VectorscopeTool.position(c.first, c.second, c.third), x.toInt() to y.toInt())
        }
    }

    // ---------------------------------------------------------------- false colour, zebra

    @Test fun falseColourBandsFollowTheScale() {
        fun at(percent: Int) = FalseColorTool.color((percent * 255 + 50) / 100)
        val band = { label: String -> FalseColorTool.bands.first { it.label == label }.color }
        assertEquals(band("Crushed black"), at(1))
        assertEquals(band("Near black"), at(6))
        assertEquals(band("Mid grey (18 %)"), at(41))
        assertEquals(band("Skin / +1 stop"), at(55))
        assertEquals(band("Near clip"), at(95))
        assertEquals(band("Clipped"), at(100))
        // Outside the bands the grey level is kept (dimmed), not recoloured.
        val mid = FalseColorTool.color(180)
        assertEquals((mid shr 16) and 0xFF, mid and 0xFF)
        // 18 % grey in Rec.709 (code ≈ 104 = 41 %) is in the 18 % band.
        assertEquals(band("Mid grey (18 %)"), FalseColorTool.color(TestPatterns.rec709Code(0.18)))
        // Bands never overlap.
        FalseColorTool.bands.zipWithNext().forEach { (a, b) -> assertTrue(a.toPercent < b.fromPercent) }
    }

    @Test fun zebraMarksOnlyAtOrAboveTheLevel() {
        val w = 64; val h = 64; val ov = IntArray(w * h)
        fun share(v: Int, level: Int, low: Int = 0): Double {
            ZebraTool.render(lumaOf(TestPatterns.patch(w, h, v)), w, h, level, low, 0, ov)
            return ov.count { it != 0 } / (w * h).toDouble()
        }
        assertEquals(0.0, share(239, 95), 0.0)        // 93.7 % < 95 %
        assertEquals(3.0 / 8, share(243, 95), 0.02)   // 95.3 % ≥ 95 %: 3 of every 8 diagonals striped
        assertEquals(0.0, share(128, 70), 0.0)
        assertEquals(3.0 / 8, share(10, 95, low = 5), 0.02) // low zebra (shadows)
    }

    // ---------------------------------------------------------------- peaking

    @Test fun peakingFindsHardEdgesNotSoftOnesOrNoise() {
        val w = 120; val h = 40; val ov = IntArray(w * h)
        fun marks(px: IntArray, s: Float): Int { ov.fill(0); PeakingTool.render(lumaOf(px), w, h, s, 0xFF0000, ov); return ov.count { it != 0 } }
        val hard = TestPatterns.edge(w, h, 40, 200)
        val soft = TestPatterns.edge(w, h, 40, 200, blur = 40)
        val noise = TestPatterns.noise(w, h, 128, 4)
        assertTrue("hard edge detected", marks(hard, 0.5f) >= (h - 2) * 2)
        assertEquals("soft focus not marked", 0, marks(soft, 0.5f))
        assertEquals("sensor-like noise not marked", 0, marks(noise, 0.5f))
        // Higher sensitivity marks softer detail too (monotonic).
        val gentle = TestPatterns.edge(w, h, 40, 200, blur = 4)
        assertTrue(marks(gentle, 1f) >= marks(gentle, 0.5f))
        assertTrue(marks(gentle, 0.5f) >= marks(gentle, 0f))
    }

    // ---------------------------------------------------------------- exposure

    @Test fun exposureIsZeroAtMiddleGreyAndCountsStops() {
        fun ev(linear: Double, profile: InputProfile = InputProfile.Rec709): Double {
            val code = when (profile) {
                InputProfile.Rec709 -> TestPatterns.rec709Code(linear)
                else -> error("n/a")
            }
            val hist = IntArray(256).also { it[code] = 1000 }
            return ExposureTool.measure(hist, 1000, profile).evOffset
        }
        assertEquals(0.0, ev(0.18), 0.05)
        assertEquals(1.0, ev(0.36), 0.06)
        assertEquals(-2.0, ev(0.045), 0.08)
    }

    @Test fun exposureAveragesLinearLightNotCodeValues() {
        // Half the frame at 0.09, half at 0.36 linear: true mean 0.225 → +0.32 EV.
        val hist = IntArray(256)
        hist[TestPatterns.rec709Code(0.09)] = 500; hist[TestPatterns.rec709Code(0.36)] = 500
        val ev = ExposureTool.measure(hist, 1000).evOffset
        assertEquals(kotlin.math.ln(0.225 / 0.18) / kotlin.math.ln(2.0), ev, 0.06)
        // The 0.4.0 method (invert the curve of the mean code value) reads lower:
        val mean = (TestPatterns.rec709Code(0.09) + TestPatterns.rec709Code(0.36)) / 2.0
        assertTrue(ToneCurves.evFromMeanLuma(mean) < ev - 0.05)
    }

    @Test fun exposureOnSLog3SignalUsesTheSLog3Curve() {
        // S-Log3 18 % grey = code 420/1023 (Sony S-Log3 definition) ≈ 104.7/255.
        val code = (420.0 / 1023 * 255).roundToInt()
        val hist = IntArray(256).also { it[code] = 100 }
        assertEquals(0.0, ExposureTool.measure(hist, 100, InputProfile.SLog3).evOffset, 0.05)
        assertEquals("S-Log3", ExposureTool.measure(hist, 100, InputProfile.SLog3).curve)
    }

    @Test fun clippedAndCrushedShares() {
        val hist = IntArray(256).also { it[255] = 30; it[0] = 20; it[128] = 50 }
        val r = ExposureTool.measure(hist, 100)
        assertEquals(30.0, r.clippedPercent, 0.01); assertEquals(20.0, r.crushedPercent, 0.01)
    }

    // ---------------------------------------------------------------- LUTs

    @Test fun oneDimensionalLutFastPathIsIdenticalToReference() {
        val cube = buildString { append("LUT_1D_SIZE 17\n"); for (i in 0 until 17) { val v = (i / 16.0).let { it * it }; append("$v ${1 - i / 16.0} ${i / 16.0}\n") } }
        val lut = Lut.parse(cube.toByteArray())
        val r = Random(3)
        for (k in listOf(1f, 0.5f, 0.25f)) {
            val a = IntArray(5000) { r.nextInt() or -0x1000000 }; val b = a.copyOf()
            lut.apply(a, a.size, k); lut.applyExact(b, b.size, k)
            assertTrue("intensity $k", a.contentEquals(b))
        }
    }

    @Test fun threeDimensionalLutMatchesTheFunctionItSamples() {
        val n = 33
        fun f(v: Double) = v.pow(0.8)
        val cube = buildString {
            append("LUT_3D_SIZE $n\n")
            for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) append("${f(r / 32.0)} ${f(g / 32.0)} ${f(b / 32.0)}\n")
        }
        val lut = Lut.parse(cube.toByteArray())
        val r = Random(9); var worst = 0
        repeat(5000) {
            val (cr, cg, cb) = Triple(r.nextInt(256), r.nextInt(256), r.nextInt(256))
            val px = intArrayOf(TestPatterns.rgb(cr, cg, cb)); lut.apply(px, 1, 1f)
            val got = (px[0] shr 16) and 0xFF
            worst = maxOf(worst, abs(got - (f(cr / 255.0) * 255).roundToInt()))
        }
        assertTrue("worst error $worst codes", worst <= 2)
    }

    private fun Double.pow(e: Double) = Math.pow(this, e)

    // ---------------------------------------------------------------- desqueeze, magnification

    @Test fun anamorphicDesqueezeWidensTheDisplayedFrame() {
        assertEquals(16f / 9f * 1.33f, LiveViewGeometry.displayAspect(1920, 1080, 1.33f, 0), 0.01f)
        assertEquals(16f / 9f * 2f, LiveViewGeometry.displayAspect(1920, 1080, 2f, 0), 0.01f)
    }

    // ---------------------------------------------------------------- analyzer: modules, memory

    @Test fun onlyEnabledToolsRunAndBuffersAreReused() {
        val w = 320; val h = 200
        val px = bars(w / 7, h).copyOf(w * h)
        val a = FrameAnalyzer()
        val ov = IntArray(w * h); val fc = IntArray(w * h)
        assertEquals(null, a.analyze(px, w, h, MonitorSettings(tools = 0, scopes = 0), null, null))
        val all = MonitorSettings(tools = 7, scopes = 7, rgbHistogram = true, exposureMeter = true, scopeMode = ScopeMode.RGB_PARADE)
        repeat(5) { a.analyze(px, w, h, all, ov, fc) }
        val warm = a.allocations.get()
        val seen = HashSet<IntArray>()
        repeat(60) { a.analyze(px, w, h, all, ov, fc)!!.let { d -> seen += d.lumaHist } }
        assertEquals("no allocations after warm-up", warm, a.allocations.get())
        assertEquals("three result slots in rotation", 3, seen.size)
        val onlyHist = a.analyze(px, w, h, MonitorSettings(tools = 0, scopes = 1), null, null)!!
        assertEquals(null, onlyHist.waveform); assertEquals(null, onlyHist.vectorscope)
    }
}
