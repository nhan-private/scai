package app.scai.core.analysis

import app.scai.settings.InputProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Phase 17.5: false colour on an S-Log3 signal is placed by scene stops (ARRI "LogC False Color" method),
 * using Sony's S-Log3 curve (constants cross-checked with colour-science, BSD-3, citing Sony's technical summary).
 */
class LogFalseColorTest {
    /** S-Log3 8-bit code of scene reflectance [x] (Sony: 420 + log10((x+0.01)/0.19)·261.5 on a 1023 scale). */
    private fun slog3Code(x: Double) = ((420 + log10((x + 0.01) / 0.19) * 261.5) / 1023 * 255).roundToInt()

    private fun colourOf(label: String, curve: InputProfile) = FalseColorTool.bandsFor(curve).first { it.label == label }.color

    @Test fun slog3MidGreyAndPlusOneStopLandInTheirZones() {
        val t = FalseColorTool.tableFor(InputProfile.SLog3)
        assertEquals(colourOf("Mid grey (18 %)", InputProfile.SLog3), t[slog3Code(0.18)])
        assertEquals(colourOf("+1 stop", InputProfile.SLog3), t[slog3Code(0.36)])
        // Half a stop away from either is not coloured.
        val green = colourOf("Mid grey (18 %)", InputProfile.SLog3); val pink = colourOf("+1 stop", InputProfile.SLog3)
        assertTrue(t[slog3Code(0.18 * 1.414)] != green && t[slog3Code(0.18 * 1.414)] != pink)
        assertTrue(t[slog3Code(0.18 / 1.414)] != green)
    }

    @Test fun rec709BandsMisplaceSlog3AndTheLogTableFixesIt() {
        // The display-referred "+1 stop" band (52–58 %) is about 1.5 stops too bright on S-Log3.
        val plusOne = slog3Code(0.36)
        assertNotEquals(FalseColorTool.bands.first { it.label == "Skin / +1 stop" }.color, FalseColorTool.color(plusOne))
        assertEquals(FalseColorTool.bands.first { it.label == "Skin / +1 stop" }.color, FalseColorTool.color(slog3Code(0.18 * 2.83)))
    }

    @Test fun blackAndClipZonesAndRec709Unchanged() {
        val t = FalseColorTool.tableFor(InputProfile.SLog3)
        assertEquals(colourOf("No scene light (black)", InputProfile.SLog3), t[(95.0 / 1023 * 255).toInt()])
        assertEquals(colourOf("Signal clipped", InputProfile.SLog3), t[255])
        assertEquals(FalseColorTool.bands, FalseColorTool.bandsFor(InputProfile.Rec709))
        for (l in 0..255) assertEquals(FalseColorTool.color(l), FalseColorTool.tableFor(InputProfile.Rec709)[l])
        assertTrue(FalseColorTool.bandsFor(InputProfile.Hlg).any { it.label == "Mid grey (18 %)" })
    }
}
