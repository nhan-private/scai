package app.scai.core.sony

import app.scai.core.camera.ValueTag
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins SCAI's Sony value labels/meanings to libgphoto2 (camlibs/ptp2/config.c, Sony rows), the
 * public reference SCAI follows. Several 0.4.0 labels were wrong (self-timer durations, movie and
 * S&Q exposure modes, bracket encodings); these tests prevent regressions.
 */
class SonyValueTablesTest {
    private fun fmt(code: Int, raw: Long, type: Int = PtpType.UINT16) = SonyFormat.format(code, PtpValue.Num(raw, type))
    private fun tag(code: Int, raw: Long, type: Int = PtpType.UINT16) = SonyFormat.tag(code, PtpValue.Num(raw, type))

    @Test fun selfTimerDurations() {
        assertEquals("Self-timer 2 s", fmt(SonyCode.DriveMode, 0x8005))
        assertEquals("Self-timer 5 s", fmt(SonyCode.DriveMode, 0x8003))
        assertEquals("Self-timer 10 s", fmt(SonyCode.DriveMode, 0x8004))
        assertEquals("Self-timer 2 s ×5", fmt(SonyCode.DriveMode, 0x800F))
        listOf(0x8003L, 0x8004L, 0x8005L, 0x800CL).forEach { assertEquals(ValueTag.DRIVE_SELF_TIMER, tag(SonyCode.DriveMode, it)) }
    }

    @Test fun exposureBracketEncoding() {
        assertEquals("Bracket C 0.3 EV ×3", fmt(SonyCode.DriveMode, 0x8337))
        assertEquals("Bracket S 0.3 EV ×3", fmt(SonyCode.DriveMode, 0x8336))
        assertEquals("Bracket C 0.5 EV ×5", fmt(SonyCode.DriveMode, 0x8557))
        assertEquals("Bracket C 1.0 EV ×9", fmt(SonyCode.DriveMode, 0x8911))
        assertEquals("Bracket S 3.0 EV ×5", fmt(SonyCode.DriveMode, 0x8530))
        assertEquals("0x8931", fmt(SonyCode.DriveMode, 0x8931)) // 3.0 EV ×9 is not in libgphoto2's table
        assertEquals(ValueTag.DRIVE_BRACKET_EXPOSURE, tag(SonyCode.DriveMode, 0x8336))
        assertEquals(ValueTag.DRIVE_BRACKET_WB, tag(SonyCode.DriveMode, 0x8028))
        assertEquals(ValueTag.DRIVE_BRACKET_DRO, tag(SonyCode.DriveMode, 0x8019))
        assertEquals(ValueTag.DRIVE_CONTINUOUS, tag(SonyCode.DriveMode, 0x8014))
    }

    @Test fun exposureModesSixteenBit() {
        assertEquals("Macro", fmt(SonyCode.ExposureProgram, 0x8015))           // was wrongly "Movie P"
        assertEquals("Anti Motion Blur", fmt(SonyCode.ExposureProgram, 0x8018)) // was wrongly "Movie M"
        assertEquals("Sweep Panorama", fmt(SonyCode.ExposureProgram, 0x8041))   // was wrongly "S&Q P"
        assertEquals("Movie M", fmt(SonyCode.ExposureProgram, 0x8053))
        assertEquals("S&Q A", fmt(SonyCode.ExposureProgram, 0x8085))
        assertNull(tag(SonyCode.ExposureProgram, 0x8015))
        assertEquals(ValueTag.EXPO_MOVIE_M, tag(SonyCode.ExposureProgram, 0x8053))
        assertEquals(ValueTag.EXPO_SQ_A, tag(SonyCode.ExposureProgram, 0x8085))
        assertEquals(ValueTag.EXPO_HFR, tag(SonyCode.ExposureProgram, 0x8081))
    }

    @Test fun exposureModesThirtyTwoBit() {
        val t = PtpType.UINT32
        assertEquals("P", fmt(SonyCode.ExposureProgram, 0x00010002, t))
        assertEquals(ValueTag.EXPO_P, tag(SonyCode.ExposureProgram, 0x00010002, t))
        assertEquals(ValueTag.EXPO_S, tag(SonyCode.ExposureProgram, 0x00030004, t))
        assertEquals("Movie A", fmt(SonyCode.ExposureProgram, 0x00078051, t))
        assertEquals(ValueTag.EXPO_MOVIE_A, tag(SonyCode.ExposureProgram, 0x00078051, t))
        assertEquals(ValueTag.EXPO_SQ_P, tag(SonyCode.ExposureProgram, 0x00098059, t))
        assertEquals(ValueTag.EXPO_SQ_M, tag(SonyCode.ExposureProgram, 0x00088087, t))
        assertEquals("Movie F mode", fmt(SonyCode.ExposureProgram, 0x00078090, t))
    }

    @Test fun droAndHdrLevels() {
        assertEquals("DRO", fmt(SonyCode.DRangeOptimize, 0x02, PtpType.UINT8))
        assertEquals("DRO+", fmt(SonyCode.DRangeOptimize, 0x10, PtpType.UINT8))
        assertEquals("HDR 3.0 EV", fmt(SonyCode.DRangeOptimize, 0x23, PtpType.UINT8))
        assertEquals(ValueTag.HDR, tag(SonyCode.DRangeOptimize, 0x26, PtpType.UINT8))
        assertEquals(ValueTag.DRO_LEVEL + 5, tag(SonyCode.DRangeOptimize, 0x15, PtpType.UINT8))
    }

    @Test fun focusAreaIncludesLockOn() {
        assertEquals("Lock-on AF: Flexible Spot M", fmt(SonyCode.FocusArea, 0x0205))
        assertEquals("Expand Flexible Spot", fmt(SonyCode.FocusArea, 0x0104))
    }

    @Test fun undocumentedMovieValuesAreShownAsCodes() {
        assertEquals("Code 0x3", fmt(SonyCode.FileFormatMovie, 3, PtpType.UINT8))
        assertEquals("Code 0x102", fmt(SonyCode.RecordingSettingMovie, 0x102))
        assertEquals("Code 0x7", fmt(SonyCode.PictureProfile, 7, PtpType.UINT8))
        assertNull(tag(SonyCode.RecordingSettingMovie, 0x102))
        assertEquals("Application", fmt(SonyCode.PriorityMode, 1, PtpType.UINT8))
        assertTrue(SonyCode.name(SonyCode.MovieRecordingState).contains("recording"))
    }
}
