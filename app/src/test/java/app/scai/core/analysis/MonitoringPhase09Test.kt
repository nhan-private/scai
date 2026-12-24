package app.scai.core.analysis

import app.scai.core.live.Box
import app.scai.core.live.GuideGeometry
import app.scai.settings.AspectGuide
import app.scai.settings.HistogramChannels
import app.scai.settings.MonitorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 09 tools on exact, controlled test images: highlight / shadow warning, the peaking noise
 * filter, display sharpening, the combined overlay pass, custom frame guide and the new settings.
 * Software only; says nothing about a camera.
 */
class MonitoringPhase09Test {
    private fun lumaOf(px: IntArray) = IntArray(px.size).also { LumaPlane.compute(px, px.size, it) }

    // ------------------------------------------------------------------ highlight / shadow warning

    @Test fun clipWarningMarksExactlyThePixelsAtOrBeyondTheLevels() {
        val w = 256; val h = 4
        val px = TestPatterns.ramp(w, h) // column x has value x (w = 256)
        val luma = lumaOf(px)
        val ov = IntArray(w * h)
        ClipWarningTool.render(luma, w, h, 98, 2, ov)
        val hi = ClipWarningTool.level(98); val lo = ClipWarningTool.level(2)
        assertEquals(250, hi); assertEquals(5, lo)
        for (i in 0 until w * h) {
            val l = luma[i]
            val expected = when { l >= hi -> ClipWarningTool.HIGH; l <= lo -> ClipWarningTool.LOW; else -> 0 }
            assertEquals("luma $l", expected, ov[i])
        }
        assertEquals((256 - 250) * h, ov.count { it == ClipWarningTool.HIGH })
        assertEquals((5 + 1) * h, ov.count { it == ClipWarningTool.LOW })
    }

    @Test fun shadowWarningOffAtZeroAndPixelsInBetweenAreUntouched() {
        val w = 256; val h = 2
        val luma = lumaOf(TestPatterns.ramp(w, h))
        val ov = IntArray(w * h) { 0x12345678 }
        ClipWarningTool.render(luma, w, h, 100, 0, ov)
        assertEquals(h, ov.count { it == ClipWarningTool.HIGH }) // only 255
        assertEquals(0, ov.count { it == ClipWarningTool.LOW })
        assertEquals(w * h - h, ov.count { it == 0x12345678 }) // left as they were
    }

    // ------------------------------------------------------------------ peaking noise filter

    private fun peakCount(px: IntArray, w: Int, h: Int, sens: Float, filtered: Boolean): Int {
        val ov = IntArray(w * h)
        val luma = lumaOf(px)
        if (filtered) PeakingTool.renderFiltered(luma, w, h, sens, 0xFF0000, ov, ByteArray(w * h))
        else PeakingTool.render(luma, w, h, sens, 0xFF0000, ov)
        return ov.count { it != 0 }
    }

    @Test fun noiseFilterKeepsEveryMarkOfARealEdge() {
        val w = 200; val h = 120
        for ((lo, hi) in listOf(40 to 200, 90 to 150, 20 to 70)) {
            val px = TestPatterns.edge(w, h, lo, hi)
            for (s in listOf(0.3f, 0.6f, 1f)) {
                val raw = peakCount(px, w, h, s, false)
                val filtered = peakCount(px, w, h, s, true)
                assertEquals("edge $lo→$hi s=$s", raw, filtered)
            }
        }
    }

    @Test fun noiseFilterRemovesMostIsolatedNoiseMarks() {
        val w = 320; val h = 200
        val lines = StringBuilder("Peaking marks on flat noise (${w}×$h, no real edge), unfiltered → filtered:\n")
        for (amp in listOf(8, 12, 16, 20)) {
            val px = TestPatterns.noise(w, h, 128, amp, seed = amp)
            for (s in listOf(0.5f, 1f)) {
                val raw = peakCount(px, w, h, s, false)
                val filtered = peakCount(px, w, h, s, true)
                lines.append("  ±$amp, sensitivity ${(s * 100).toInt()} %: $raw → $filtered\n")
                assertTrue("filter never adds marks", filtered <= raw)
                // Only assert a reduction where isolated specks dominate (dense noise forms clusters).
                if (raw in 1..(w * h / 50)) assertTrue("±$amp s=$s: $raw → $filtered", filtered * 2 <= raw)
            }
        }
        // Gaussian noise: only the tails cross the threshold, so marks are sparse specks (the usual case).
        lines.append("Gaussian noise (σ), same image size:\n")
        for (sigma in listOf(5.0, 7.0, 9.0)) {
            val r = java.util.Random(sigma.toLong())
            val px = IntArray(w * h) { val v = (128 + r.nextGaussian() * sigma).toInt().coerceIn(0, 255); TestPatterns.rgb(v, v, v) }
            for (s in listOf(0.5f, 1f)) {
                val raw = peakCount(px, w, h, s, false)
                val filtered = peakCount(px, w, h, s, true)
                lines.append("  σ $sigma, sensitivity ${(s * 100).toInt()} %: $raw → $filtered\n")
                assertTrue(filtered <= raw)
                if (raw in 1..(w * h / 50)) assertTrue("σ $sigma s=$s: $raw → $filtered", filtered * 2 <= raw)
            }
        }
        println(lines)
    }

    @Test fun filteredPeakingIsIdenticalOnOneAndTwoBands() {
        val w = 300; val h = 200
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w; val v = if ((x / 30 + y / 30) % 2 == 0) 60 else 190; TestPatterns.rgb(v, v, v) }
            .also { base -> val n = TestPatterns.noise(w, h, 0, 14, 3); for (i in base.indices) { val v = ((base[i] and 0xFF) + (n[i] and 0xFF) - 0).coerceIn(0, 255); base[i] = TestPatterns.rgb(v, v, v) } }
        val s = MonitorSettings(tools = 4, scopes = 0, peakingSensitivity = 0.8f, peakingNoiseFilter = true)
        val ov1 = IntArray(w * h); val ov2 = IntArray(w * h)
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            FrameAnalyzer().analyze(px, w, h, s, ov1, null, overlays = true, scopes = false)
            FrameAnalyzer(pool).analyze(px, w, h, s, ov2, null, overlays = true, scopes = false)
        } finally { pool.shutdown() }
        assertTrue(ov1.any { it != 0 })
        assertTrue(ov1.contentEquals(ov2))
        // And equal to the single-thread reference.
        val ref = IntArray(w * h)
        PeakingTool.renderFiltered(lumaOf(px), w, h, 0.8f, s.peakingColor, ref, ByteArray(w * h))
        assertTrue(ov1.contentEquals(ref))
    }

    // ------------------------------------------------------------------ combined overlay layer

    @Test fun overlayLayerOrderIsZebraThenClipWarningThenPeaking() {
        val w = 256; val h = 64
        // Left half a ramp, right half a hard edge from 0 to 255 at x = 192.
        val px = IntArray(w * h) { i -> val x = i % w; val v = if (x < 128) x * 2 else if (x < 192) 0 else 255; TestPatterns.rgb(v, v, v) }
        val luma = lumaOf(px)
        val s = MonitorSettings(tools = 1 or 4, scopes = 0, zebraLevel = 90, clipWarning = true, highlightWarnLevel = 98, shadowWarnLevel = 0, peakingNoiseFilter = false)
        val ov = IntArray(w * h)
        FrameAnalyzer().analyze(px, w, h, s, ov, null, overlays = true, scopes = false)
        val y = h / 2
        // Pure 255 away from the edge: clip warning wins over zebra stripes.
        assertEquals(ClipWarningTool.HIGH, ov[y * w + 230])
        // The edge itself: peaking on top.
        assertEquals(s.peakingColor or -0x1000000, ov[y * w + 192])
        // 92 % level (not clipped): only zebra stripes, never the clip colour.
        val x92 = (0 until 128).first { luma[it] >= 235 }
        val row = (0 until h).map { ov[it * w + x92] }
        assertTrue(row.all { it == 0 || it == ZebraTool.HIGH })
        assertTrue(row.any { it == ZebraTool.HIGH })
    }

    @Test fun clipWarningAloneTurnsOnTheOverlayLayer() {
        val s = MonitorSettings(tools = 0, scopes = 0, clipWarning = true)
        assertTrue(FrameAnalyzer.wantsOverlays(s)); assertTrue(FrameAnalyzer.wantsOverlayLayer(s))
        val w = 32; val h = 8
        val ov = IntArray(w * h) { 7 }
        FrameAnalyzer().analyze(TestPatterns.patch(w, h, 255), w, h, s, ov, null, overlays = true, scopes = false)
        assertTrue(ov.all { it == ClipWarningTool.HIGH })
        FrameAnalyzer().analyze(TestPatterns.patch(w, h, 128), w, h, s, ov, null, overlays = true, scopes = false)
        assertTrue("stale marks cleared", ov.all { it == 0 })
    }

    // ------------------------------------------------------------------ sharpening

    @Test fun sharpeningLeavesFlatAreasAndAmountZeroUnchanged() {
        val w = 40; val h = 30
        val flat = TestPatterns.patch(w, h, 117)
        val out = IntArray(w * h)
        SharpenTool.apply(flat, out, w, h, 1f)
        assertTrue(flat.contentEquals(out))
        val ramp = TestPatterns.ramp(w, h)
        SharpenTool.apply(ramp, out, w, h, 0f)
        assertTrue(ramp.contentEquals(out))
    }

    @Test fun sharpeningOvershootsAnEdgeByTheExpectedAmount() {
        val w = 10; val h = 5
        val px = TestPatterns.edge(w, h, 100, 160) // x < 5 → 100, x ≥ 5 → 160
        val out = IntArray(w * h)
        SharpenTool.apply(px, out, w, h, 0.5f)
        val y = 2
        fun v(x: Int) = out[y * w + x] and 0xFF
        // Laplacian at x = 4: 4·100 − 100 − 100 − 100 − 160 = −60 → 100 + 0.5·(−60) = 70.
        assertEquals(70, v(4)); assertEquals(190, v(5)) // 160 + 0.5·60
        assertEquals(100, v(2)); assertEquals(160, v(7))
        assertTrue(out.all { (it ushr 24) == 0xFF })
        // Clamped at full scale.
        val hard = TestPatterns.edge(w, h, 0, 255)
        SharpenTool.apply(hard, out, w, h, 1f)
        assertEquals(0, out[y * w + 4] and 0xFF); assertEquals(255, out[y * w + 5] and 0xFF)
    }

    @Test fun sharpeningOnBandsMatchesOnePass() {
        val w = 64; val h = 48
        val px = TestPatterns.noise(w, h, 128, 40, 5)
        val a = IntArray(w * h); val b = IntArray(w * h)
        SharpenTool.apply(px, a, w, h, 0.7f)
        SharpenTool.apply(px, b, w, h, 0.7f, 0, 20); SharpenTool.apply(px, b, w, h, 0.7f, 20, h)
        assertTrue(a.contentEquals(b))
    }

    // ------------------------------------------------------------------ guides and settings

    @Test fun customFrameGuideUsesTheCustomRatio() {
        val frame = Box(0f, 0f, 1600f, 900f)
        val g = GuideGeometry.compute(frame, MonitorSettings(aspect = AspectGuide.Custom, customAspect = 2.4f))
        assertEquals(1600f / 2.4f, g.area.height, 0.5f)
        val dci = GuideGeometry.compute(frame, MonitorSettings(aspect = AspectGuide.Dci))
        assertEquals(1600f * 135f / 256f, dci.area.height, 0.5f)
        val none = GuideGeometry.compute(frame, MonitorSettings(aspect = AspectGuide.None))
        assertEquals(900f, none.area.height, 0.01f)
    }

    @Test fun phase09SettingsSurviveJsonAndAreClamped() {
        val m = MonitorSettings(clipWarning = true, highlightWarnLevel = 95, shadowWarnLevel = 5, peakingNoiseFilter = false,
            histogramChannels = HistogramChannels.GREEN, sharpen = 0.4f, guideColor = 0xFF64D2FF.toInt(), aspect = AspectGuide.Custom, customAspect = 2.2f)
        val back = MonitorSettings.fromJson(org.json.JSONObject(m.toJson().toString()))
        assertEquals(m, back)
        val old = MonitorSettings.fromJson(org.json.JSONObject("""{"tools":4,"aspect":"Scope"}"""))
        assertEquals(false, old.clipWarning); assertEquals(true, old.peakingNoiseFilter); assertEquals(0f, old.sharpen)
        assertEquals(0xFFFFFFFF.toInt(), old.guideColor); assertEquals(2.39f, old.aspectRatio!!, 0.001f)
        val wild = MonitorSettings.fromJson(org.json.JSONObject("""{"highlightWarnLevel":10,"shadowWarnLevel":90,"sharpen":7,"customAspect":40}"""))
        assertEquals(80, wild.highlightWarnLevel); assertEquals(20, wild.shadowWarnLevel)
        assertEquals(1f, wild.sharpen); assertEquals(MonitorSettings.MAX_CUSTOM_ASPECT, wild.customAspect)
    }

    @Test fun processingWidthNeverScalesUpAndSkipsNearlyEqualSizes() {
        val f = app.scai.core.live.MonitorPipeline::processingWidthFor
        assertEquals(640, f(640, 960))   // smaller frame: its own size, never enlarged
        assertEquals(1024, f(1024, 960)) // within 10 %: own size, no scaling pass
        assertEquals(1056, f(1056, 960)) // exactly 10 %
        assertEquals(960, f(1280, 960))  // larger: scaled to the processing width
        assertEquals(640, f(1024, 640))
    }

    @Test fun diagnosticsListOnlyTheToolsThatAreOn() {
        assertTrue(FrameAnalyzer.activeTools(MonitorSettings(tools = 0, scopes = 0)).isEmpty())
        val all = FrameAnalyzer.activeTools(MonitorSettings(tools = 7, scopes = 7, clipWarning = true, rgbHistogram = true, exposureMeter = true, sharpen = 0.3f))
        assertEquals(10, all.size)
        assertTrue(all.any { it.startsWith("peaking") && it.contains("noise filter") })
    }
}
