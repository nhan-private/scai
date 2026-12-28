package app.scai.core.ptp

import app.scai.core.sony.SonyCode
import app.scai.core.sony.SonyFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PtpParsingTest {

    private fun deviceInfo(): ByteArray = PtpWriter()
        .u16(100).u32(0x11).u16(100).string("Sony PTP Extensions").u16(0)
        .u32(3).u16(PtpOp.GetDeviceInfo).u16(PtpOp.SonySdioConnect).u16(PtpOp.SonyGetAllDevicePropData)
        .u32(1).u16(0xC201)
        .u32(2).u16(0x5007).u16(0xD21E)
        .u32(0).u32(1).u16(PtpFormat.ExifJpeg)
        .string("Sony Corporation").string("ILCE-7M4").string("2.01").string("0123456789")
        .toByteArray()

    @Test fun parsesDeviceInfo() {
        val d = PtpDeviceInfo.parse(deviceInfo())
        assertEquals("ILCE-7M4", d.model)
        assertEquals("Sony Corporation", d.manufacturer)
        assertEquals("2.01", d.deviceVersion)
        assertEquals("0123456789", d.serialNumber)
        assertEquals(0x11L, d.vendorExtensionId)
        assertTrue(d.supports(PtpOp.SonySdioConnect))
        assertTrue(0xD21E in d.properties)
    }

    @Test fun stringRoundTripIncludingUnicodeAndEmpty() {
        val w = PtpWriter().string("α7 IV – ILCE").string("")
        val r = PtpReader(w.toByteArray())
        assertEquals("α7 IV – ILCE", r.string())
        assertEquals("", r.string())
        assertEquals(0, r.remaining)
    }

    @Test fun parsesObjectInfo() {
        val data = PtpWriter().u32(0x10001).u16(PtpFormat.ExifJpeg).u16(0).u32(12_345_678).u16(PtpFormat.ExifJpeg).u32(9000)
            .u32(160).u32(120).u32(7008).u32(4672).u32(24).u32(0).u16(0).u32(0).u32(0)
            .string("DSC01234.JPG").string("20261130T101500").string("20261130T101500").string("").toByteArray()
        val o = PtpObjectInfo.parse(data)
        assertEquals("DSC01234.JPG", o.filename)
        assertEquals(12_345_678L, o.compressedSize)
        assertEquals(7008L, o.imageWidth)
        assertEquals("20261130T101500", o.captureDate)
    }

    private fun sonyProp(w: PtpWriter, code: Int, type: Int, cur: Long, enumVals: List<Long>, second: List<Long>?) {
        w.u16(code).u16(type).u8(1).u8(1)
        w.value(PtpValue.Num(cur, type), type).value(PtpValue.Num(cur, type), type)
        w.u8(2).u16(enumVals.size); enumVals.forEach { w.value(PtpValue.Num(it, type), type) }
        if (second != null) { w.u16(second.size); second.forEach { w.value(PtpValue.Num(it, type), type) } }
    }

    private fun allProps(twoLists: Boolean): ByteArray {
        val w = PtpWriter().u32(3).u32(0)
        sonyProp(w, SonyCode.Iso, PtpType.UINT32, 400, listOf(100, 200, 400, 0x00FFFFFF), if (twoLists) listOf(100, 400) else null)
        sonyProp(w, SonyCode.FNumber, PtpType.UINT16, 280, listOf(280, 400, 560), if (twoLists) listOf(280, 400, 560) else null)
        // Range property: colour temperature 2500..9900 step 100
        w.u16(SonyCode.ColorTemp).u16(PtpType.UINT16).u8(1).u8(1).u16(5500).u16(5600).u8(1).u16(2500).u16(9900).u16(100)
        return w.toByteArray()
    }

    @Test fun parsesSonyPropertiesV200() {
        val table = SonyPropParser.parse(allProps(false), SonyAccess.LEVEL_2)
        val m = table.entries
        assertEquals(3, m.size); assertEquals(3, table.announced); assertNull(table.error)
        assertEquals(400L, m[SonyCode.Iso]!!.current.asLong)
        assertEquals(4, m[SonyCode.Iso]!!.enumValues.size)
        assertEquals(5600L, m[SonyCode.ColorTemp]!!.current.asLong)
        assertEquals(9900L, m[SonyCode.ColorTemp]!!.rangeMax!!.asLong)
    }

    /** 3.00 sends two lists: first what can be set right now, then everything the camera knows. */
    @Test fun theFirstListIsWhatCanBeSetNow() {
        val iso = SonyPropParser.parse(allProps(true), SonyAccess.LEVEL_3).entries[SonyCode.Iso]!!
        assertEquals(listOf(100L, 200L, 400L, 0x00FFFFFFL), iso.choices.map { it.asLong })
        assertEquals(listOf(100L, 400L), iso.knownValues.map { it.asLong })
    }

    @Test fun aLockedSettingStillNamesItsValues() {
        val w = PtpWriter().u32(1).u32(0)
        w.u16(SonyCode.ExposureProgram).u16(PtpType.UINT32).u8(1).u8(0).u32(1).u32(1).u8(2).u16(0).u16(2).u32(1).u32(2)
        val d = SonyPropParser.parse(w.toByteArray(), SonyAccess.LEVEL_3).entries.values.single()
        assertEquals(false, d.writable)
        assertEquals(listOf(1L, 2L), d.choices.map { it.asLong })
    }

    @Test fun twoListsAreReadWhateverWasAskedFor() {
        val m = SonyPropParser.parse(allProps(true), SonyAccess.LEVEL_2).entries
        assertEquals(3, m.size)
        assertEquals(280L, m[SonyCode.FNumber]!!.current.asLong)
    }

    @Test fun whatWasReadBeforeAnUnreadableEntryIsKept() {
        val w = PtpWriter().u32(5).u32(0).bytes(allProps(true).copyOfRange(8, allProps(true).size)).u16(0xD0FF).u16(0x0077).u8(1).u8(1).u32(5)
        val table = SonyPropParser.parse(w.toByteArray(), SonyAccess.LEVEL_3)
        assertEquals(3, table.entries.size); assertEquals(5, table.announced)
        assertTrue(table.error, table.error!!.contains("0xD0FF") || table.error!!.contains("0x0077"))
    }

    /** Whether a setting can be changed is said with two bytes, and older bodies fill them differently. */
    @Test fun whatCanBeChanged() {
        fun three(getSet: Int, enabled: Int) = SonyAccess.writable(SonyCode.Iso, getSet, enabled, SonyAccess.LEVEL_3)
        assertTrue(three(1, 1)); assertEquals(false, three(1, 0)); assertEquals(false, three(0, 1)); assertEquals(false, three(1, 2))
        fun two(code: Int, getSet: Int, enabled: Int) = SonyAccess.writable(code, getSet, enabled, SonyAccess.LEVEL_2)
        assertTrue(two(SonyCode.Iso, 1, 1)); assertTrue("getSet 0, but an ordinary setting", two(SonyCode.Iso, 0, 1))
        assertEquals(false, two(SonyCode.Iso, 1, 0)); assertEquals("a state", false, two(SonyCode.BatteryLevel, 0, 1))
    }

    @Test fun formatsSonyValues() {
        assertEquals("1/250", SonyFormat.shutter((1L shl 16) or 250))
        assertEquals("2.5\"", SonyFormat.shutter((25L shl 16) or 10))
        assertEquals("30\"", SonyFormat.shutter((30L shl 16) or 1))
        assertEquals("BULB", SonyFormat.shutter(0))
        assertEquals("F2.8", SonyFormat.fNumber(280))
        assertEquals("F11", SonyFormat.fNumber(1100))
        assertEquals("AUTO", SonyFormat.iso(0x00FFFFFF))
        assertEquals("3200", SonyFormat.iso(3200))
        assertEquals("+0.7", SonyFormat.ev(700))
        assertEquals("-1.3", SonyFormat.ev(-1300))
        assertEquals("±0.0", SonyFormat.ev(0))
    }

    @Test fun locatesJpegInSonyLiveViewObject() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
        val buf = PtpWriter().u32(16).u32(jpeg.size.toLong()).u32(0).u32(0).bytes(jpeg).bytes(ByteArray(10)).toByteArray()
        val r = JpegLocator.locate(buf)!!
        assertArrayEquals(jpeg, buf.copyOfRange(r.first, r.last + 1))
    }

    @Test fun locatesJpegByMarkersWhenNoHeader() {
        val buf = byteArrayOf(9, 9, 9, 0xFF.toByte(), 0xD8.toByte(), 5, 0xFF.toByte(), 0xD9.toByte(), 0, 0)
        val r = JpegLocator.locate(buf)!!
        assertEquals(3, r.first); assertEquals(7, r.last)
        assertNull(JpegLocator.locate(byteArrayOf(1, 2, 3, 4)))
    }
}
