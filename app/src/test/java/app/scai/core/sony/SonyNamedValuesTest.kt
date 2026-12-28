package app.scai.core.sony

import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Phase 17.5: value tables taken from libgphoto2 config.c; unknown values stay hex. */
class SonyNamedValuesTest {
    private fun f(code: Int, v: Long) = SonyFormat.format(code, PtpValue.Num(v, PtpType.UINT8))

    @Test fun documentedTablesAreNamed() {
        assertEquals("Electronic", f(SonyCode.ShutterType, 3))
        assertEquals("On", f(SonyCode.SilentMode, 2))
        assertEquals("Off", f(SonyCode.SensorCrop, 1))
        assertEquals("Off", f(SonyCode.LiveViewSettingEffect, 2)) // libgphoto2: 1 = On, 2 = Off
        assertEquals("Fastest", f(SonyCode.ShutterLagTiming, 3))
        assertEquals("Extra fine", f(SonyCode.JpegQuality, 1))
        assertEquals("RAW + JPEG", f(SonyCode.StillFileFormat, 2))
        assertEquals("HEIF only", f(SonyCode.PcSaveImageFormat, 5))
        assertEquals("Focus locked", f(SonyCode.FocusFound, 2))
        assertEquals("On", f(SonyCode.ImageStabilization, 2))
    }

    @Test fun unknownValuesAreShownAsHexNotGuessed() {
        assertEquals("0x9", f(SonyCode.ShutterType, 9))
        assertEquals("0x7", f(SonyCode.StillFileFormat, 7))
    }

    @Test fun valuesWithoutAKnownNameStayCodes() {
        for (c in listOf(SonyCode.PictureProfile, SonyCode.FileFormatMovie, SonyCode.RecordingSettingMovie, SonyCode.CreativeLook))
            assertEquals("Code 0x30", f(c, 0x30))
        assertFalse(SonyCode.ShutterType in SonyCode.rawValueCodes)
    }
}
