package app.scai.core.frames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Names of cameras and lenses as they stand in photos, and what a frame makes of them. */
class GearTest {
    private fun lens(name: String) = GearDatabase.lensNamed(name)?.code

    @Test fun `every lens is found under its own name and has numbers`() {
        GearDatabase.lenses.forEach { l ->
            assertEquals(l.label, l.code, lens(l.label))
            assertTrue(l.label, l.wide > 0 && l.tele >= l.wide && l.aperture != null)
        }
        assertEquals(GearDatabase.lenses.size, GearDatabase.lenses.map { it.code }.toSet().size)
    }

    @Test fun `short and unusual spellings are understood`() {
        assertEquals("BATIS-85", lens("ZEISS Batis 1.8/85")); assertEquals("BATIS-40", lens("ZEISS Batis 2/40 CF")); assertEquals("LOXIA-35", lens("ZEISS Loxia 2/35"))
        assertEquals("SEL16F28", lens("E16mm F2.8")); assertEquals("SEL2470GM2", lens("FE 24-70mm f/2.8 GM II")); assertEquals("SEL55F18Z", lens("FE 55mm F1.8 ZA"))
    }

    @Test fun `another maker's lens never turns into a Sony lens`() {
        listOf("24-70mm F2.8 DG DN | Art 019", "35mm F1.4 DG DN | Art 012", "E 28-75mm F2.8-2.8 A036", "E 17-28mm F2.8-2.8 A046", "Sigma 50mm F1.4", "TAMRON E 70-180mm F2.8 A056", "E 30mm F1.4 DC DN | Contemporary 016",
            "Voigtlander NOKTON 35mm F1.4", "50mm F1.8", "24-70mm F2.8", "----", "").forEach { assertNull(it, lens(it)) }
    }

    @Test fun `the line of a lens follows from its name`() {
        fun line(code: String) = GearDatabase.lens(code)!!.line
        assertEquals(LensLine.G_MASTER, line("SEL2470GM2")); assertEquals(LensLine.G, line("SEL1224G")); assertEquals(LensLine.ZEISS, line("SEL55F18Z")); assertEquals(LensLine.ZEISS, line("BATIS-25"))
        assertEquals(LensLine.SONY, line("SEL50F18F")); assertEquals(LensLine.ZEISS, line("SAL2470Z"))
    }

    @Test fun `cameras are named as on their body`() {
        assertEquals("FX30", GearDatabase.body("ILME-FX30")!!.label); assertEquals("α7 IV", GearDatabase.body("ILCE-7M4")!!.label); assertEquals("FR7", GearDatabase.body("ILME-FR7")!!.label)
        assertNull(GearDatabase.body("Canon EOS R5")); assertNull(GearDatabase.body("")); assertNull(GearDatabase.body(null))
        assertTrue(GearDatabase.body("DSC-RX100M7")!!.zeissLens)
        GearDatabase.bodies.forEach { assertNotNull(it.code, GearDatabase.body(it.code)) }
    }

    @Test fun `cinema cameras stand in the frames under their own names`() {
        fun name(model: String) = GearDatabase.body(model)?.label
        assertEquals("FX9", name("PXW-FX9")); assertEquals("FX9", name("ILME-FX9")); assertEquals("FX9", name("PXW-FX9K")); assertEquals("FX6", name("ILME-FX6V"))
        assertEquals("VENICE 2", name("MPC-3628")); assertEquals("VENICE 2", name("MPC-3626")); assertEquals("VENICE", name("MPC-3610")); assertEquals("BURANO", name("MPC-2610")); assertEquals("BURANO", name("BURANO")); assertEquals("VENICE 2", name("Venice 2"))
        fun mark(model: String) = GearDatabase.body(model)!!.mark
        listOf("MPC-3628", "MPC-3610", "MPC-2610", "PMW-F55", "PMW-F5").forEach { assertEquals(it, Mark.CINE_ALTA, mark(it)) }
        listOf("ILME-FX2", "ILME-FX3", "ILME-FX30", "ILME-FX5", "ILME-FX6V", "PXW-FX9", "ILME-FR7").forEach { assertEquals(it, Mark.CINEMA_LINE, mark(it)) }
        assertEquals(Mark.SONY, mark("PXW-FS7")); assertEquals(Mark.SONY, mark("ILCE-7M4"))
        // SCAI has no connection for these: they never stand among the cameras it knows how to control.
        listOf("PXW-FX9", "MPC-3628", "MPC-3610", "MPC-2610", "PMW-F55").forEach { assertNull(it, app.scai.core.compat.CameraDatabase.models.find { m -> m.code == it }) }
    }

    @Test fun `a row of cameras or lenses keeps its groups together`() {
        listOf(GearDatabase.bodies, GearDatabase.lenses).forEach { row ->
            val runs = row.map { it.group }.fold(emptyList<GearGroup>()) { all, g -> if (all.lastOrNull() == g) all else all + g }
            assertEquals(runs.toSet().size, runs.size); assertEquals(runs.sorted(), runs)
            assertEquals(row.size, row.map { it.code }.toSet().size)
        }
        assertEquals(listOf("FX2", "FX3A", "FX3", "FX30", "FX5", "FX6", "FX9", "FR7"), GearDatabase.bodies.filter { it.group == GearGroup.FX }.take(8).map { it.label })
        assertEquals(listOf("VENICE 2", "VENICE", "BURANO", "F55", "F5"), GearDatabase.bodies.filter { it.group == GearGroup.CINE_ALTA }.map { it.label })
    }

    @Test fun `a cinema lens is marked with T-stops`() { assertEquals("T", GearDatabase.lens("SELC1635G")!!.stop); assertEquals("f/", GearDatabase.lens("SEL2470GM2")!!.stop) }

    @Test fun `shutter speeds read as on the camera`() {
        assertEquals("1/250", PhotoInfo.shutter(.004)); assertEquals("1/50", PhotoInfo.shutter(.02)); assertEquals("1/8000", PhotoInfo.shutter(.000125)); assertEquals("1/60", PhotoInfo.shutter(.0166667))
        assertEquals("30″", PhotoInfo.shutter(30.0)); assertEquals("0.5″", PhotoInfo.shutter(.5)); assertEquals("1/3", PhotoInfo.shutter(.3333)); assertEquals("0.4″", PhotoInfo.shutter(.4)); assertEquals("1″", PhotoInfo.shutter(1.0))
        assertEquals("2.8", PhotoInfo.number(2.8)); assertEquals("35", PhotoInfo.number(35.0)); assertEquals("5.6", PhotoInfo.number(5.6))
    }

    @Test fun `a bar code has the right structure and check`() {
        val bars = Barcode.encode("PJJ123C")
        // Start, seven characters, check: six widths of eleven units each; then the stop mark of seven widths and thirteen units.
        assertEquals(9 * 6 + 7, bars.size); assertEquals(9 * 11 + 13, bars.sum())
        assertEquals(listOf(2, 1, 1, 2, 1, 4), bars.take(6)) // start B
        assertEquals(listOf(2, 3, 3, 1, 1, 1, 2), bars.takeLast(7))
    }

    @Test fun `a product comes off its white ground and keeps its white parts`() {
        // A white block with a grey outline (a white lens), a black block, a caption, all on white.
        val w = 200; val h = 120; val px = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) px[y * w + x] = c }
        fill(20, 20, 100, 90, 0xFF808080.toInt()); fill(23, 23, 97, 87, 0xFFFFFFFF.toInt()); fill(130, 30, 180, 80, 0xFF101010.toInt()); fill(60, 108, 70, 112, 0xFF000000.toInt())
        val parts = CutOut.parts(px, w, h)
        assertEquals(2, parts.size)
        assertEquals(80, parts[0].width); assertEquals(70, parts[0].height)
        assertEquals(0xFFFFFFFF.toInt(), parts[0].pixels[35 * 80 + 40]) // still white inside
        assertEquals(50, parts[1].width)
        assertTrue(CutOut.parts(IntArray(w * h) { 0xFFFFFFFF.toInt() }, w, h).isEmpty())
    }

    @Test fun `openings and the shadow on the floor let the ground through`() {
        // A frame with an opening below its handle, on a floor with a soft shadow.
        val w = 200; val h = 140; val white = 0xFFFFFFFF.toInt(); val px = IntArray(w * h) { white }
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) px[y * w + x] = c }
        fill(40, 20, 160, 110, 0xFF202020.toInt()); fill(80, 40, 120, 70, white); fill(40, 110, 160, 118, 0xFFC0C0C0.toInt())
        fun at(p: CutOut.Part, x: Int, y: Int) = p.pixels[(y - 20) * p.width + (x - 40)]
        val closed = CutOut.parts(px, w, h).single(); assertEquals(white, at(closed, 100, 55))
        val open = CutOut.parts(px, w, h, floor = 110, open = true).single()
        assertEquals("the opening", 0, at(open, 100, 55) ushr 24); assertEquals("the camera", 0xFF202020.toInt(), at(open, 60, 90))
        val shade = at(open, 100, 114); assertEquals("the shadow is black", 0, shade and 0xFFFFFF); assertEquals("and as strong as it was", 0xFF - 0xC0, shade ushr 24)
    }

    @Test fun `the rings of the strap are open, white letters stay`() {
        val w = 400; val h = 200; val white = 0xFFFFFFFF.toInt(); val px = IntArray(w * h) { white }
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) px[y * w + x] = c }
        fill(40, 20, 360, 180, 0xFF202020.toInt()); fill(28, 50, 42, 64, 0xFF808080.toInt()); fill(31, 53, 39, 61, white); fill(190, 30, 198, 38, white)
        fun at(p: CutOut.Part, x: Int, y: Int) = p.pixels[(y - 20) * p.width + (x - 28)]
        val p = CutOut.parts(px, w, h, rings = true).single(); assertEquals(0, at(p, 35, 57) ushr 24); assertEquals(white, at(p, 194, 34))
        assertEquals(white, at(CutOut.parts(px, w, h).single(), 35, 57))
    }
}
