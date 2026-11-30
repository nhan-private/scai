package app.scai.core.analysis

import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

class AnalysisTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun histogramAndClippingOnHalfBlackHalfWhite() {
        val w = 100; val h = 50
        val px = IntArray(w * h) { i -> if (i % w < 50) argb(0, 0, 0) else argb(255, 255, 255) }
        val s = MonitorSettings(scopes = 1, exposureMeter = true)
        val d = FrameAnalyzer().analyze(px, w, h, s, null, null)!!
        assertEquals(2500, d.lumaHist[0])
        assertEquals(2500, d.lumaHist[255])
        assertEquals(50.0, d.clippedPercent, 0.01)
        assertEquals(50.0, d.crushedPercent, 0.01)
    }

    @Test fun zebraMarksOnlyAreasAboveThreshold() {
        val w = 64; val h = 64
        val px = IntArray(w * h) { i -> if (i / w < 32) argb(250, 250, 250) else argb(100, 100, 100) }
        val overlay = IntArray(w * h)
        FrameAnalyzer().analyze(px, w, h, MonitorSettings(tools = 1, zebraLevel = 95, scopes = 0), overlay, null)
        val top = (0 until 32 * w).count { overlay[it] != 0 }
        val bottom = (32 * w until w * h).count { overlay[it] != 0 }
        assertTrue("zebra stripes expected on bright half", top > 300)
        assertEquals(0, bottom)
    }

    @Test fun peakingFindsEdgesNotFlatAreas() {
        val w = 80; val h = 40
        val px = IntArray(w * h) { i -> if (i % w < 40) argb(20, 20, 20) else argb(230, 230, 230) }
        val overlay = IntArray(w * h)
        FrameAnalyzer().analyze(px, w, h, MonitorSettings(tools = 4, scopes = 0), overlay, null)
        for (y in 1 until h - 1) {
            assertTrue(overlay[y * w + 39] != 0 || overlay[y * w + 40] != 0)
            assertEquals(0, overlay[y * w + 10])
            assertEquals(0, overlay[y * w + 70])
        }
    }

    @Test fun falseColourBands() {
        assertEquals(0xFFEF4444.toInt(), FrameAnalyzer.falseColor(255))
        assertEquals(0xFF22C55E.toInt(), FrameAnalyzer.falseColor(105)) // ~41 IRE
        assertEquals(0xFF6B2FA8.toInt(), FrameAnalyzer.falseColor(2))
    }

    @Test fun vectorscopePlacesRedTowardsRedTarget() {
        val w = 32; val h = 32
        val px = IntArray(w * h) { argb(191, 0, 0) }
        val d = FrameAnalyzer().analyze(px, w, h, MonitorSettings(scopes = 4), null, null)!!
        val v = d.vectorscope!!
        val target = FrameAnalyzer.vectorTargets().first { it.first == "R" }
        val idx = target.third.toInt() * 256 + target.second.toInt()
        val near = (-2..2).flatMap { dy -> (-2..2).map { dx -> idx + dy * 256 + dx } }.any { (v[it] ushr 24) > 0 }
        assertTrue(near)
    }

    @Test fun exposureOffsetIsZeroAtMiddleGrey() {
        // Rec.709 encoded 18 % grey ≈ 0.409 → code 104
        assertTrue(abs(ToneCurves.evFromMeanLuma(104.3)) < 0.05)
        assertTrue(ToneCurves.evFromMeanLuma(200.0) > 1.5)
    }

    @Test fun slog3MiddleGreyMapsNearRec709MiddleGrey() {
        val t = ToneCurves.table(InputProfile.SLog3)!!
        val code = (420.0 / 1023 * 255).toInt() // S-Log3 18 % grey
        assertTrue("got ${t[code]}", t[code] in 98..112)
    }

    @Test fun identityLutLeavesPixelsUnchangedAndInvertLutInverts() {
        val id = "LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"
        val lut = Lut.parse(id.toByteArray())
        val px = intArrayOf(argb(10, 128, 250), argb(0, 0, 0), argb(255, 255, 255))
        val copy = px.copyOf()
        lut.apply(px, px.size, 1f)
        for (i in px.indices) {
            for (sh in listOf(16, 8, 0)) assertTrue(abs(((px[i] shr sh) and 0xFF) - ((copy[i] shr sh) and 0xFF)) <= 1)
        }
        val inv = "TITLE \"invert\"\nLUT_3D_SIZE 2\n1 1 1\n0 1 1\n1 0 1\n0 0 1\n1 1 0\n0 1 0\n1 0 0\n0 0 0\n"
        val l2 = Lut.parse(inv.toByteArray())
        assertEquals("invert", l2.title)
        val p2 = intArrayOf(argb(0, 255, 0))
        l2.apply(p2, 1, 1f)
        assertEquals(argb(255, 0, 255), p2[0])
    }

    @Test fun oneDimensionalLutWithDomainAndComments() {
        val text = "# comment\nLUT_1D_SIZE 3\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 1 1 1\n0 0 0\n0.25 0.25 0.25 # mid\n1 1 1\n"
        val lut = Lut.parse(text.toByteArray())
        val px = intArrayOf(argb(128, 128, 128))
        lut.apply(px, 1, 1f)
        val v = (px[0] shr 16) and 0xFF
        assertTrue("got $v", v in 62..66)
    }

    private fun expectError(text: String, kind: LutErrorKind) {
        try { Lut.parse(text.toByteArray()); fail("expected $kind") } catch (e: LutException) { assertEquals(kind, e.kind) }
    }

    @Test fun rejectsMalformedLuts() {
        expectError("", LutErrorKind.Empty)
        expectError("0 0 0\n", LutErrorKind.MissingSize)
        expectError("LUT_3D_SIZE 2\n0 0 0\n", LutErrorKind.WrongEntryCount)
        expectError("LUT_3D_SIZE 1\n", LutErrorKind.InvalidSize)
        expectError("TITLE noquotes\nLUT_3D_SIZE 2\n", LutErrorKind.InvalidTitle)
        expectError("LUT_3D_SIZE 2\nLUT_3D_SIZE 2\n", LutErrorKind.DuplicateKeyword)
        expectError("LUT_3D_SIZE 2\n0 0\n", LutErrorKind.InvalidData)
        expectError("LUT_3D_SIZE 2\n0 0 0\nTITLE \"x\"\n", LutErrorKind.KeywordAfterData)
        expectError("LUT_3D_SIZE 2\nFOO 1\n", LutErrorKind.UnsupportedKeyword)
        expectError("LUT_3D_SIZE 2\nDOMAIN_MIN 1 1 1\nDOMAIN_MAX 0 0 0\n" + "0 0 0\n".repeat(8), LutErrorKind.InvalidDomain)
        expectError("LUT_1D_SIZE 2\nLUT_3D_SIZE 2\n0 0 0\n", LutErrorKind.CombinedUnsupported)
    }

    @Test fun waveformHasDataForGradient() {
        val w = 256; val h = 10
        val px = IntArray(w * h) { i -> val v = i % w; argb(v, v, v) }
        val d = FrameAnalyzer().analyze(px, w, h, MonitorSettings(scopes = 2), null, null)
        assertNotNull(d!!.waveform)
        assertTrue(d.waveform!!.count { (it ushr 24) > 0 } >= 200)
    }
}
