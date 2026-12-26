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
}
