package app.scai.core.sony

import app.scai.core.camera.PropGroup
import app.scai.core.camera.PropId
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.SonyAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** From the camera's table to the settings on the screen, and the values between two notches of a dial. No camera involved. */
class SonyPropListTest {
    private fun n(v: Long, t: Int) = PtpValue.Num(v, t)
    private fun values(code: Int, type: Int, now: Long, list: List<Long> = emptyList(), known: List<Long> = emptyList(), writable: Boolean = true, enabled: Int = 1) =
        PtpPropDesc(code, type, writable, enabled, n(now, type), n(now, type), if (list.isEmpty() && known.isEmpty()) PtpPropDesc.FORM_NONE else PtpPropDesc.FORM_ENUM,
            enumValues = list.map { n(it, type) }, knownValues = known.map { n(it, type) })
    private fun limits(code: Int, type: Int, now: Long, min: Long, max: Long, step: Long = 1) =
        PtpPropDesc(code, type, true, 1, n(now, type), n(now, type), PtpPropDesc.FORM_RANGE, rangeMin = n(min, type), rangeMax = n(max, type), rangeStep = n(step, type))
    private fun table(vararg d: PtpPropDesc) = d.associateBy { it.code }
    private fun s(num: Int, den: Int) = (num.toLong() shl 16) or den.toLong()
    private val new = SonyAccess.LEVEL_3
    private val old = SonyAccess.LEVEL_2

    // --- the usual values between the limits a camera states

    /** The limits a real α7 IV states in 2.00 (libgphoto2: cameras/sony-a7m4.txt). */
    @Test fun shutterSpeedsBetweenTheLimits() {
        val d = limits(SonyCode.ShutterSpeed, PtpType.UINT32, s(1, 50), s(1, 8000), s(30, 1))
        val labels = SonyNotches.scale(d).map { SonyFormat.format(d.code, it) }
        assertEquals(55, labels.size)
        assertEquals(listOf("30\"", "25\"", "20\""), labels.take(3)); assertEquals(listOf("1/5000", "1/6400", "1/8000"), labels.takeLast(3))
        assertEquals("tenths of a second", listOf("3.2\"", "2.5\"", "2\"", "1.6\"", "1.3\"", "1\"", "0.8\"", "0.6\"", "0.5\"", "0.4\"", "1/3"), labels.subList(10, 21))
        assertEquals(labels.distinct(), labels)
    }

    @Test fun aValueBesideTheTableIsKept() {
        val d = limits(SonyCode.FNumber, PtpType.UINT16, 340, 280, 2200)
        val scale = SonyNotches.scale(d).map { it.asLong }
        assertEquals(listOf(280L, 320, 340, 350, 400), scale.take(5)); assertEquals(2200L, scale.last())
    }

    @Test fun limitsWithoutMeaningGiveNoValues() {
        assertTrue(SonyNotches.scale(limits(SonyCode.ShutterSpeed, PtpType.UINT32, s(1, 50), 0, 0xFFFFFFFFL)).isEmpty())
        assertTrue(SonyNotches.scale(limits(SonyCode.FNumber, PtpType.UINT16, 280, 0, 0xFFFF)).isEmpty())
        assertTrue(SonyNotches.scale(limits(SonyCode.Iso, PtpType.UINT32, 800, 100, 51200)).isEmpty())
    }

    @Test fun howFarAndWhichWay() {
        val shutter = limits(SonyCode.ShutterSpeed, PtpType.UINT32, s(1, 60), s(1, 8000), s(30, 1))
        assertEquals(3, SonyNotches.distance(shutter, s(1, 60), s(1, 125))); assertEquals(-3, SonyNotches.distance(shutter, s(1, 125), s(1, 60)))
        assertEquals("the same time, written differently", 0, SonyNotches.distance(shutter, s(20, 10), s(2, 1)))
        assertEquals("Bulb is behind the longest time", -1, SonyNotches.distance(shutter, s(30, 1), 0))
        val iso = values(SonyCode.Iso, PtpType.UINT32, 100, listOf(0xFFFFFF, 100, 200, 400))
        assertEquals(-2, SonyNotches.distance(iso, 200, 0xFFFFFF)); assertEquals(2, SonyNotches.distance(iso, 100, 400))
        val aperture = limits(SonyCode.FNumber, PtpType.UINT16, 280, 280, 2200)
        assertEquals("one by one", 1, SonyNotches.distance(aperture, 280, 800)); assertEquals(-1, SonyNotches.distance(aperture, 800, 280))
    }

    @Test fun onlyFourSettingsAreTurnedAndOnlyInTheOlderProtocol() {
        for (c in listOf(SonyCode.Iso, SonyCode.ShutterSpeed, SonyCode.FNumber, SonyCode.ExposureBias)) {
            assertTrue(SonyNotches.applies(c, old)); assertFalse(SonyNotches.applies(c, new))
        }
        assertFalse(SonyNotches.applies(SonyCode.WhiteBalance, old))
    }

    // --- settings on the screen

    /** The table comes up to three times a second with more than 300 entries: what did not change is not built again. */
    @Test fun whatDidNotChangeIsKept() {
        val list = SonyPropList()
        val wb = values(SonyCode.WhiteBalance, PtpType.UINT16, 2, listOf(2, 4, 0x8012))
        val iso = values(SonyCode.Iso, PtpType.UINT32, 400, listOf(100, 200, 400), listOf(100, 200, 400, 800))
        val first = list.build(table(wb, iso), new).associateBy { it.id }
        // The same content in new objects, as each reading brings it; only ISO has another value.
        val again = list.build(table(wb.copy(), iso.copy(current = n(200, PtpType.UINT32))), new).associateBy { it.id }
        assertSame(first[PropId.WHITE_BALANCE], again[PropId.WHITE_BALANCE])
        assertEquals("200", again.getValue(PropId.ISO).currentKey)
        assertSame("the same values to choose from", first.getValue(PropId.ISO).options, again.getValue(PropId.ISO).options)
        // Another list, or a setting that got locked, is built again.
        val more = list.build(table(wb, iso.copy(enumValues = listOf(100, 200).map { n(it.toLong(), PtpType.UINT32) })), new).first { it.id == PropId.ISO }
        assertNotSame(first.getValue(PropId.ISO).options, more.options); assertEquals(listOf("100", "200"), more.options.map { it.key })
        assertFalse(list.build(table(wb.copy(writable = false, enabled = 0)), new).single().writable)
    }

    /** A value that lies beside the usual ones is part of the choice, so with limits the choice is made anew. */
    @Test fun withLimitsTheCurrentValueIsAlwaysInTheList() {
        val list = SonyPropList()
        fun at(v: Long) = list.build(table(limits(SonyCode.FNumber, PtpType.UINT16, v, 280, 2200)), old).single()
        for (v in listOf(280L, 340, 360, 560)) at(v).let { p -> assertTrue("$v", p.options.any { it.key == p.currentKey } && p.writable && !p.stepOnly) }
    }

    @Test fun aLockedSettingShowsItsValuesWithoutAChoice() {
        val p = SonyPropList().build(table(values(SonyCode.ExposureProgram, PtpType.UINT32, 0x10002, emptyList(), listOf(0x10002, 0x20003), writable = false, enabled = 2)), new).single()
        assertFalse(p.writable); assertTrue("shown, not greyed out", p.enabled); assertEquals(listOf("P", "A"), p.options.map { it.label })
    }

    @Test fun buttonsAndStatesAreNoSettings() {
        val t = table(values(SonyCode.ShutterButton, PtpType.UINT16, 1, listOf(1, 2)), values(SonyCode.ObjectInMemory, PtpType.UINT16, 0),
            values(SonyCode.FocusFound, PtpType.UINT8, 1), values(SonyCode.FocusMagnifierSetting, PtpType.UINT64, 0, listOf(0)), values(SonyCode.MovieRecordingState, PtpType.UINT8, 1), values(SonyCode.Iso, PtpType.UINT32, 100, listOf(100)))
        assertEquals(listOf(PropId.ISO), SonyPropList().build(t, new).map { it.id })
    }

    /** 0 to 4294967295 is no choice: listing it would fill the memory of the phone. */
    @Test fun endlessRangesAreNotListed() {
        val p = SonyPropList().build(table(limits(SonyCode.ColorTemp, PtpType.UINT32, 5500, 0, 0xFFFFFFFFL)), new).single()
        assertTrue(p.options.isEmpty()); assertFalse(p.writable)
        val kelvin = SonyPropList().build(table(limits(SonyCode.ColorTemp, PtpType.UINT16, 5500, 2500, 9900, 100)), new).single()
        assertEquals(75, kelvin.options.size); assertTrue(kelvin.writable)
    }

    @Test fun namedSettingsComeInTheOrderOfTheScreenAndUnnamedOnesLast() {
        val t = table(values(0xD1F0, PtpType.UINT8, 1, listOf(1, 2)), values(SonyCode.DriveMode, PtpType.UINT32, 1, listOf(1)), values(SonyCode.Iso, PtpType.UINT32, 100, listOf(100)))
        val l = SonyPropList().build(t, new)
        assertEquals(listOf(PropId.ISO, PropId.DRIVE_MODE, PropId.OTHER), l.map { it.id })
        assertEquals("Property 0xD1F0", l.last().label); assertFalse(l.last().known)
    }

    /** What the screen leaves to the folded list at the end: no name, or a state that is only a number to everybody. */
    @Test fun onlyWhatNobodyExplainedIsUnexplained() {
        val t = table(values(0xD1F0, PtpType.UINT8, 1), values(SonyCode.MediaSlot1Status, PtpType.UINT8, 2, writable = false), values(SonyCode.AeLockIndication, PtpType.UINT8, 1, writable = false),
            values(SonyCode.ExposeIndex, PtpType.UINT8, 1, listOf(1, 2)), values(SonyCode.MediaSlot1RemainingShots, PtpType.UINT32, 850, writable = false),
            values(SonyCode.ZoomSetting, PtpType.UINT8, 1, listOf(1, 3, 4)), values(SonyCode.RecordingSettingMovie, PtpType.UINT16, 0x3F, writable = false, enabled = 2),
            values(SonyCode.LookContrast, PtpType.INT8, 0, listOf(-1, 0, 1)), values(SonyCode.JpegQuality, PtpType.UINT8, 2, listOf(1, 2, 3)))
        val (folded, shown) = SonyPropList().build(t, new).partition { it.unexplained }
        assertEquals(setOf("Property 0xD1F0", "Property 0xD216", "Slot 1 status", "AE lock indication"), folded.map { it.label }.toSet())
        assertEquals("beside the setting they belong to", mapOf("Creative Look: contrast" to PropGroup.COLOR, "Movie recording setting" to PropGroup.FILE, "JPEG quality" to PropGroup.FILE,
            "Slot 1 remaining shots" to PropGroup.FILE, "Zoom setting" to PropGroup.ADVANCED), shown.associate { it.label to it.group })
    }

    // --- the support report

    /** Names an owner can type in stay on the phone; the report says only how long they are. */
    @Test fun theReportKeepsTextsToItself() {
        fun text(code: Int, v: String) = PtpPropDesc(code, PtpType.STR, false, 1, PtpValue.Str(""), PtpValue.Str(v), PtpPropDesc.FORM_NONE)
        val line = SonyTableText.line(text(0xD0C1, "Private name"))
        assertFalse(line, line.contains("Private")); assertTrue(line, line.contains("text of 12"))
        assertTrue(SonyTableText.line(text(SonyCode.LensName, "E 35mm F1.8")).contains("\"E 35mm F1.8\""))
        val long = SonyTableText.line(values(SonyCode.Iso, PtpType.UINT32, 100, (1L..500L).map { it * 100 }))
        assertTrue(long, long.length < 900 && long.contains("… 500"))
    }
}
