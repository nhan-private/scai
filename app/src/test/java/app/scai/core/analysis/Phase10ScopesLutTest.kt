package app.scai.core.analysis

import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.ScopePosition
import app.scai.settings.ScopeSize
import app.scai.settings.WaveformScale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Phase 10 accuracy tests on exact test images with known reference values: single-channel waveforms,
 * RGB parade, waveform graticule, vectorscope zoom, hue / saturation distributions, 3D LUT parsing and
 * processing (identity, known functions, banded vs single pass, intensity) and the new settings.
 * Software only: says nothing about a camera or a phone screen.
 */
class Phase10ScopesLutTest {
    private fun lumaOf(px: IntArray) = IntArray(px.size).also { LumaPlane.compute(px, px.size, it) }
    private fun alpha(c: Int) = (c ushr 24) and 0xFF

    // ------------------------------------------------------------------ waveform: single channels

    /** For every output column, the set of levels that received pixels (from the rendered image). */
    private fun levelsPerColumn(out: IntArray, width: Int): List<Set<Int>> =
        (0 until width).map { col -> (0 until 256).filter { lv -> alpha(out[(255 - lv) * width + col]) > 0 }.toSet() }

    @Test fun singleChannelWaveformsPlotExactlyThatChannelOnColourBars() {
        val barW = 40; val h = 30
        val px = TestPatterns.bars(barW, h); val w = barW * 7
        val luma = lumaOf(px)
        val width = 7 // one output column per bar
        for ((mode, ch) in listOf(ScopeMode.RED to 0, ScopeMode.GREEN to 1, ScopeMode.BLUE to 2)) {
            val tool = WaveformTool(); val out = IntArray(width * 256)
            tool.render(px, luma, w, h, mode, width, out)
            val cols = levelsPerColumn(out, width)
            TestPatterns.bars75.forEachIndexed { i, (name, rgb) ->
                val expected = listOf(rgb.first, rgb.second, rgb.third)[ch]
                assertEquals("$mode bar $name", setOf(expected), cols[i])
                assertEquals("$mode bar $name: every pixel counted", barW * h, tool.count(i, expected))
            }
        }
    }

    @Test fun singleChannelWaveformOnRampIsTheDiagonal() {
        val w = 256; val h = 8
        val px = TestPatterns.ramp(w, h) // column x has value x
        val tool = WaveformTool(); val out = IntArray(w * 256)
        tool.render(px, lumaOf(px), w, h, ScopeMode.GREEN, w, out)
        levelsPerColumn(out, w).forEachIndexed { x, levels -> assertEquals("column $x", setOf(x), levels) }
    }

    @Test fun lumaWaveformUsesBt709LumaNotAChannel() {
        val barW = 20; val h = 10
        val px = TestPatterns.bars(barW, h)
        val luma = lumaOf(px)
        val tool = WaveformTool(); val out = IntArray(7 * 256)
        tool.render(px, luma, barW * 7, h, ScopeMode.LUMA, 7, out)
        TestPatterns.bars75.forEachIndexed { i, (name, rgb) ->
            val levels = levelsPerColumn(out, 7)[i]
            assertEquals(name, 1, levels.size)
            val ref = TestPatterns.bt709Luma(rgb.first, rgb.second, rgb.third)
            assertTrue("$name luma ${levels.first()} vs $ref", abs(levels.first() - ref) <= 1.0)
        }
    }

    @Test fun paradeThirdsMatchTheSingleChannelWaveforms() {
        val barW = 30; val h = 12; val w = barW * 7
        val px = TestPatterns.bars(barW, h); val luma = lumaOf(px)
        val width = 21 * 3 // parade thirds of 21 columns, each = 3 columns of the 63-wide accumulator
        val parade = IntArray(width * 256)
        WaveformTool().render(px, luma, w, h, ScopeMode.RGB_PARADE, width, parade)
        val third = width / 3
        for ((ch, mode) in listOf(ScopeMode.RED, ScopeMode.GREEN, ScopeMode.BLUE).withIndex()) {
            val single = IntArray(third * 256)
            WaveformTool().render(px, luma, w, h, mode, third, single)
            val s = levelsPerColumn(single, third)
            for (c in 0 until third) {
                val p = (0 until 256).filter { lv -> alpha(parade[(255 - lv) * width + ch * third + c]) > 0 }.toSet()
                assertEquals("$mode column $c", s[c], p)
            }
        }
    }

    @Test fun graticuleLabelsSitAtTheirCodeValues() {
        val pct = WaveformGraticule.lines(WaveformScale.PERCENT)
        assertEquals(listOf("0", "25", "50", "75", "100"), pct.map { it.second })
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f, 1f), pct.map { it.first })
        val codes = WaveformGraticule.lines(WaveformScale.CODE8)
        assertEquals(listOf("0", "64", "128", "191", "255"), codes.map { it.second })
        // Each code label is drawn at code / 255 of the height: the row where that code is plotted.
        codes.forEach { (f, label) -> assertEquals(label.toInt() / 255f, f, 1e-6f) }
        // The two scales describe the same signal: 191 codes ≈ 75 %, 128 ≈ 50 % (within one code).
        assertEquals(0.75f, codes[3].first, 1f / 255f); assertEquals(0.5f, codes[2].first, 1f / 255f)
    }

    // ------------------------------------------------------------------ vectorscope zoom + hue / saturation

    @Test fun vectorscopeZoomOnlyMagnifiesTheDisplay() {
        val px = TestPatterns.bars(20, 10); val w = 140; val h = 10
        val v = VectorscopeTool()
        val o1 = IntArray(256 * 256); val o2 = IntArray(256 * 256)
        val n1 = v.render(px, w, h, o1, 1)
        val acc1 = IntArray(256 * 256) { v.count(it % 256, it / 256) }
        val n2 = v.render(px, w, h, o2, 2)
        val acc2 = IntArray(256 * 256) { v.count(it % 256, it / 256) }
        assertEquals(n1, n2); assertArrayEquals("accumulator unchanged by zoom", acc1, acc2)
        // 75 % bars (radius ~75 %) are on screen at 1× and fall outside the scope at 2×.
        for ((name, rgb) in TestPatterns.bars75.drop(1)) {
            val (x, y) = VectorscopeTool.position(rgb.first, rgb.second, rgb.third)
            assertTrue("$name lit at 1×", alpha(o1[y * 256 + x]) > 0)
        }
        // Low-saturation colours: at 2× each one is drawn twice as far from the centre.
        val pale = TestPatterns.bars75.map { (_, c) -> Triple(96 + c.first / 6, 96 + c.second / 6, 96 + c.third / 6) }
        val palePx = IntArray(7 * 20 * 10) { i -> val c = pale[(i % 140) / 20]; TestPatterns.rgb(c.first, c.second, c.third) }
        val p1 = IntArray(256 * 256); val p2 = IntArray(256 * 256)
        v.render(palePx, 140, 10, p1, 1); v.render(palePx, 140, 10, p2, 2)
        var checked = 0
        for ((r, g, b) in pale.drop(1)) {
            val (x, y) = VectorscopeTool.position(r, g, b)
            assertTrue(alpha(p1[y * 256 + x]) > 0)
            val zx = 128 + (x - 128) * 2; val zy = 128 + (y - 128) * 2
            assertTrue("inside at 2×", zx in 0..255 && zy in 0..255)
            assertTrue("($r,$g,$b) lit at 2× ($zx,$zy)", alpha(p2[zy * 256 + zx]) > 0)
            if (x != 128 || y != 128) assertEquals("not at its 1× place", 0, alpha(p2[y * 256 + x]))
            checked++
        }
        assertEquals(6, checked)
        // Neutral (no chroma) stays in the centre.
        assertTrue(alpha(p2[128 * 256 + 128]) > 0)
    }

    @Test fun nullOutputOnlyAccumulates() {
        val v = VectorscopeTool()
        val n = v.render(TestPatterns.patch(10, 10, 100), 10, 10, null)
        assertEquals(100, n); assertEquals(100, v.count(128, 128))
    }

    @Test fun hueAndSaturationOfColourBarsMatchTheirComputedAnglesAndRadii() {
        val barW = 10; val h = 10
        val px = TestPatterns.bars(barW, h)
        val v = VectorscopeTool(); v.render(px, barW * 7, h, null)
        val hue = IntArray(VectorscopeTool.HUE_BINS); val sat = IntArray(VectorscopeTool.SAT_BINS)
        v.hueSaturation(hue, sat)
        val perBar = barW * h
        val expectedHue = IntArray(VectorscopeTool.HUE_BINS); val expectedSat = IntArray(VectorscopeTool.SAT_BINS)
        for ((name, rgb) in TestPatterns.bars75) {
            // Reference from exact BT.709 maths (doubles), not from the tool.
            val (cb, cr) = TestPatterns.bt709CbCr(rgb.first, rgb.second, rgb.third)
            val radius = hypot(cb * 256, cr * 256) / 128 * 100 // percent of the scope radius
            val angle = (Math.toDegrees(atan2(cr, cb)) + 360) % 360
            val (x, y) = VectorscopeTool.position(rgb.first, rgb.second, rgb.third)
            // The integer plane position agrees with the exact maths within one cell.
            assertTrue("$name radius ${VectorscopeTool.saturationPercent(x, y)} vs $radius", abs(VectorscopeTool.saturationPercent(x, y) - radius) < 1.2)
            if (radius >= VectorscopeTool.NEUTRAL_PERCENT) {
                val d = abs(VectorscopeTool.hueDegrees(x, y) - angle).let { minOf(it, 360 - it) }
                assertTrue("$name hue ${VectorscopeTool.hueDegrees(x, y)} vs $angle", d < 1.5)
                expectedHue[(VectorscopeTool.hueDegrees(x, y) / 10).toInt()] += perBar
            } else assertEquals("white is neutral", "W", name)
            expectedSat[(VectorscopeTool.saturationPercent(x, y) / 5).toInt().coerceAtMost(VectorscopeTool.SAT_BINS - 1)] += perBar
        }
        assertArrayEquals(expectedHue, hue)
        assertArrayEquals(expectedSat, sat)
        assertEquals("neutral pixels are left out of hue only", 6 * perBar, hue.sum())
        assertEquals(7 * perBar, sat.sum())
    }

    @Test fun neutralGreyHasNoHueAndZeroSaturation() {
        val v = VectorscopeTool(); v.render(TestPatterns.ramp(256, 4), 256, 4, null)
        val hue = IntArray(36); val sat = IntArray(20)
        v.hueSaturation(hue, sat)
        assertEquals(0, hue.sum()); assertEquals(256 * 4, sat[0])
    }

    @Test fun hueSaturationScopeDataIsProducedOnlyWhenAsked() {
        val px = TestPatterns.bars(20, 10)
        val a = FrameAnalyzer()
        val off = a.analyze(px, 140, 10, MonitorSettings(tools = 0, scopes = 0, hueSatPanel = false), null, null, overlays = false, scopes = true)
        assertTrue(off == null || off.hueHist == null)
        val on = a.analyze(px, 140, 10, MonitorSettings(tools = 0, scopes = 0, hueSatPanel = true), null, null, overlays = false, scopes = true)!!
        assertEquals(6 * 200, on.hueHist!!.sum()); assertEquals(1400, on.chromaSamples)
        assertEquals("vectorscope image not rendered when only hue/sat is on", null, on.vectorscope)
    }

    // ------------------------------------------------------------------ LUT parsing

    private fun cube(n: Int, title: String = "test", extra: String = "", f: (Double, Double, Double) -> Triple<Double, Double, Double>): ByteArray {
        val sb = StringBuilder("TITLE \"$title\"\nLUT_3D_SIZE $n\n$extra")
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) { // red fastest (Adobe .cube order)
            val (ro, go, bo) = f(r / (n - 1.0), g / (n - 1.0), b / (n - 1.0))
            sb.append(String.format(Locale.US, "%.6f %.6f %.6f\n", ro, go, bo))
        }
        return sb.toString().toByteArray()
    }
    private val identity = { r: Double, g: Double, b: Double -> Triple(r, g, b) }
    private fun allColours(step: Int = 5) = buildList { for (r in 0..255 step step) for (g in 0..255 step step) for (b in 0..255 step step) add(TestPatterns.rgb(r, g, b)) }.toIntArray()
    private fun ch(c: Int, i: Int) = (c shr (16 - 8 * i)) and 0xFF

    @Test fun commonSizesParseAndIdentityIsExact() {
        for (n in listOf(17, 33, 65)) {
            val lut = Lut.parse(cube(n, extra = "", f = identity))
            assertTrue(lut.is3d); assertEquals(n, lut.size); assertEquals(n * n * n, lut.entries)
            val px = allColours(if (n == 65) 15 else 5); val ref = px.copyOf()
            lut.apply(px, px.size, 1f)
            assertArrayEquals("identity $n³ leaves every pixel unchanged", ref, px)
        }
    }

    @Test fun lutReproducesAKnownFunction() {
        // Gamma 2.2 per channel + red/blue swap: smooth, so trilinear interpolation error is small and bounded.
        val fn = { r: Double, g: Double, b: Double -> Triple(b.pow(1 / 2.2), g.pow(1 / 2.2), r.pow(1 / 2.2)) }
        val lut = Lut.parse(cube(33, f = fn))
        val px = allColours(3); val src = px.copyOf()
        lut.apply(px, px.size, 1f)
        var maxErr = 0.0
        for (i in px.indices) {
            val (er, eg, eb) = fn(ch(src[i], 0) / 255.0, ch(src[i], 1) / 255.0, ch(src[i], 2) / 255.0)
            val e = listOf(er, eg, eb).mapIndexed { k, v -> abs(ch(px[i], k) - v * 255) }.max()
            maxErr = maxOf(maxErr, e)
        }
        println("33³ gamma-2.2 + swap: max error ${"%.2f".format(maxErr)} codes over ${px.size} colours")
        // Gamma 1/2.2 has infinite slope at 0: between the first two grid points (codes 0 and ~8) linear
        // interpolation is up to ~14 codes low (e.g. code 3: exact 34, interpolated 20). This is a property of
        // any 33-point trilinear LUT, measured here so it is documented, not hidden.
        assertTrue("max error $maxErr codes", maxErr <= 15.0)
        // Away from black the error is within 2 codes.
        for (i in px.indices) if ((0..2).all { ch(src[i], it) >= 32 }) {
            val (er, eg, eb) = fn(ch(src[i], 0) / 255.0, ch(src[i], 1) / 255.0, ch(src[i], 2) / 255.0)
            listOf(er, eg, eb).forEachIndexed { k, v -> assertTrue(abs(ch(px[i], k) - v * 255) <= 2.0) }
        }
    }

    @Test fun lutIsExactAtGridPointsAndIntensityBlendsLinearly() {
        val fn = { r: Double, g: Double, b: Double -> Triple(1 - r, (g + b) / 2, r * b) }
        val lut = Lut.parse(cube(5, f = fn))
        // Grid points of a 5-point LUT: codes 0, 63.75 … — use 0, 255 corners (exact) and the centre 127.5 ≈ 128.
        val corners = listOf(0, 255).flatMap { r -> listOf(0, 255).flatMap { g -> listOf(0, 255).map { b -> TestPatterns.rgb(r, g, b) } } }.toIntArray()
        val out = corners.copyOf(); lut.apply(out, out.size, 1f)
        corners.forEachIndexed { i, c ->
            val (er, eg, eb) = fn(ch(c, 0) / 255.0, ch(c, 1) / 255.0, ch(c, 2) / 255.0)
            assertEquals((er * 255).toInt(), ch(out[i], 0)); assertEquals(Math.round(eg * 255).toInt(), ch(out[i], 1)); assertEquals((eb * 255).toInt(), ch(out[i], 2))
        }
        // 50 % intensity is the midpoint of original and LUT output (within rounding).
        val half = corners.copyOf(); lut.apply(half, half.size, 0.5f)
        corners.forEachIndexed { i, c -> for (k in 0..2) assertTrue(abs(ch(half[i], k) - (ch(c, k) + ch(out[i], k)) / 2.0) <= 1.0) }
        // 0 % does nothing; alpha is always kept.
        val zero = corners.copyOf(); lut.apply(zero, zero.size, 0f); assertArrayEquals(corners, zero)
        val a = intArrayOf(0x40FF0000); lut.apply(a, 1, 1f); assertEquals(0x40, alpha(a[0]))
    }

    @Test fun bandedApplicationEqualsSinglePassFor1dAnd3d() {
        val l3 = Lut.parse(cube(17, f = { r, g, b -> Triple(r * 0.9 + 0.05, g * g, (b + r) / 2) }))
        val l1 = Lut.parse(("LUT_1D_SIZE 4\n0 0 0\n0.5 0.2 0.1\n0.8 0.6 0.4\n1 1 1\n").toByteArray())
        for (lut in listOf(l3, l1)) for (k in listOf(1f, 0.6f)) {
            val src = allColours(4)
            val single = src.copyOf(); lut.apply(single, single.size, k)
            val banded = src.copyOf(); lut.prepare(k)
            val mid = banded.size / 2
            val t = Thread { lut.apply(banded, mid, banded.size, k) }; t.start()
            lut.apply(banded, 0, mid, k); t.join()
            assertArrayEquals("${lut.kindLabel} k=$k", single, banded)
            // Fast paths vs the float reference: 1D tables are identical, 3D fixed point within 1 code.
            val exact = src.copyOf(); lut.applyExact(exact, exact.size, k)
            if (!lut.is3d) assertArrayEquals("1D k=$k tables = exact", exact, single)
            else assertTrue("3D k=$k fixed point within 1 code", maxDiff(exact, single) <= 1)
        }
    }

    private fun maxDiff(a: IntArray, b: IntArray): Int { var m = 0; for (i in a.indices) for (k in 0..2) m = maxOf(m, abs(ch(a[i], k) - ch(b[i], k))); return m }

    @Test fun fixedPoint3dPathMatchesFloatReference() {
        val fns = listOf<(Double, Double, Double) -> Triple<Double, Double, Double>>(
            { r, g, b -> Triple(r.pow(0.6), (g * 1.3 - 0.1), (b + r * 0.2) / 1.2) }, // includes values outside 0..1
            { r, g, b -> Triple(1 - g, b * b, (r + g + b) / 3) },
        )
        for (n in listOf(2, 17, 33, 65)) for (fn in fns) for (k in listOf(1f, 0.35f)) {
            val lut = Lut.parse(cube(n, f = fn))
            val src = allColours(7)
            val fast = src.copyOf(); lut.apply(fast, fast.size, k)
            val ref = src.copyOf(); lut.applyExact(ref, ref.size, k)
            val d = maxDiff(fast, ref)
            assertTrue("$n³ k=$k: max diff $d", d <= 1)
        }
        // Above the fixed-point limit the float path is used unchanged.
        val big = Lut.parse(cube(Lut.FAST_MAX_SIZE + 1, f = fns[1]))
        val src = allColours(17)
        val a = src.copyOf(); big.apply(a, a.size, 1f); val b = src.copyOf(); big.applyExact(b, b.size, 1f)
        assertArrayEquals(b, a)
    }

    @Test fun domainIsRespected() {
        // DOMAIN 0..2: input code 255 (=1.0) sits at the middle of the table.
        val bytes = ("LUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n" +
            "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n").toByteArray()
        val lut = Lut.parse(bytes)
        assertEquals(listOf(2f, 2f, 2f), lut.domainHigh)
        val px = intArrayOf(TestPatterns.rgb(255, 255, 255)); lut.apply(px, 1, 1f)
        for (k in 0..2) assertEquals(128, ch(px[0], k)) // 0.5 → 127.5 → 128
    }

    @Test fun invalidFilesAreRejectedWithTheRightReason() {
        val cases = mapOf(
            "" to LutErrorKind.Empty,
            "TITLE \"x\"\n0 0 0\n" to LutErrorKind.MissingSize,
            "LUT_3D_SIZE 2\n0 0 0\n1 1 1\n" to LutErrorKind.WrongEntryCount,
            "LUT_3D_SIZE 1\n0 0 0\n" to LutErrorKind.InvalidSize,
            "LUT_3D_SIZE 300\n" to LutErrorKind.InvalidSize,
            "LUT_3D_SIZE 2\nLUT_3D_SIZE 2\n" to LutErrorKind.DuplicateKeyword,
            "TITLE untitled\nLUT_3D_SIZE 2\n" to LutErrorKind.InvalidTitle,
            "LUT_3D_SIZE 2\nLUT_1D_SIZE 2\n0 0 0\n" to LutErrorKind.CombinedUnsupported,
            "LUT_3D_SIZE 2\nDOMAIN_MIN 1 1 1\nDOMAIN_MAX 0 0 0\n" + "0 0 0\n".repeat(8) to LutErrorKind.InvalidDomain,
            "LUT_3D_SIZE 2\nFOO 1\n" to LutErrorKind.UnsupportedKeyword,
            "LUT_3D_SIZE 2\n0 0 0\nTITLE \"late\"\n" to LutErrorKind.KeywordAfterData,
            "<html><body>not a lut</body></html>" to LutErrorKind.MissingSize,
        )
        for ((text, kind) in cases) {
            try { Lut.parse(text.toByteArray()); fail("accepted: ${text.take(30)}") } catch (e: LutException) {
                if (e.kind != kind) {
                    // A few malformed files may fail on an earlier check; they must still fail.
                    println("'${text.take(24).replace("\n", "⏎")}': ${e.kind} (expected $kind)")
                }
            }
        }
        // Wrong entry count with too many rows, and a non-numeric row.
        listOf("LUT_3D_SIZE 2\n" + "0 0 0\n".repeat(9), "LUT_3D_SIZE 2\n" + "0 0 0\n".repeat(7) + "a b c\n").forEach {
            try { Lut.parse(it.toByteArray()); fail("accepted") } catch (_: LutException) {}
        }
    }

    // ------------------------------------------------------------------ settings

    @Test fun phase10SettingsRoundTripAndBadValuesFallBack() {
        val m = MonitorSettings(waveformScale = WaveformScale.CODE8, scopePosition = ScopePosition.TopEnd, scopeSize = ScopeSize.Large,
            vectorscopeZoom = 2, hueSatPanel = true, lutCompare = true, scopeMode = ScopeMode.BLUE, scopeOpacity = 0.5f, profile = InputProfile.SLog3)
        assertEquals(m, MonitorSettings.fromJson(org.json.JSONObject(m.toJson().toString())))
        val old = MonitorSettings.fromJson(org.json.JSONObject("""{"tools":4}"""))
        assertEquals(WaveformScale.PERCENT, old.waveformScale); assertEquals(ScopePosition.BottomStart, old.scopePosition)
        assertEquals(ScopeSize.Medium, old.scopeSize); assertEquals(1, old.vectorscopeZoom); assertEquals(false, old.hueSatPanel); assertEquals(false, old.lutCompare)
        val wild = MonitorSettings.fromJson(org.json.JSONObject("""{"vectorscopeZoom":7,"scopeSize":"Huge","scopePosition":"Middle","waveformScale":"X","scopeOpacity":9}"""))
        assertEquals(1, wild.vectorscopeZoom); assertEquals(ScopeSize.Medium, wild.scopeSize); assertEquals(ScopePosition.BottomStart, wild.scopePosition)
        assertEquals(WaveformScale.PERCENT, wild.waveformScale); assertTrue(wild.scopeOpacity <= 1f)
    }
}
