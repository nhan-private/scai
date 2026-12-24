package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SonyCapabilityDetectorTest {
    private val remoteOps = setOf(
        PtpOp.GetDeviceInfo, PtpOp.OpenSession, PtpOp.GetObjectInfo, PtpOp.GetObject,
        PtpOp.SonySdioConnect, PtpOp.SonyGetSdioExtDeviceInfo, PtpOp.SonySetControlDeviceA, PtpOp.SonySetControlDeviceB,
    )

    @Test fun parsesVendorInfoWithPropertiesAndControls() {
        val data = PtpWriter().u16(300).u32(2).u16(SonyCode.Iso).u16(SonyCode.ObjectInMemory)
            .u32(2).u16(SonyCode.ShutterButton).u16(SonyCode.MovieButton).toByteArray()
        val v = SonyVendorInfo.parse(data)
        assertEquals(300, v.protocolVersion)
        assertEquals(setOf(SonyCode.Iso, SonyCode.ObjectInMemory), v.propertyCodes)
        assertEquals(setOf(SonyCode.ShutterButton, SonyCode.MovieButton), v.controlCodes)
    }

    @Test fun parsesVendorInfoWithoutControlList() {
        val v = SonyVendorInfo.parse(PtpWriter().u16(200).u32(1).u16(SonyCode.Iso).toByteArray())
        assertEquals(200, v.protocolVersion)
        assertTrue(v.controlCodes.isEmpty())
        assertEquals(SonyVendorInfo.EMPTY, SonyVendorInfo.parse(ByteArray(1)))
    }

    @Test fun grantsOnlyWhatTheCameraReports() {
        val vendor = SonyVendorInfo(300, setOf(SonyCode.Iso, SonyCode.ObjectInMemory), setOf(SonyCode.ShutterButton, SonyCode.AutoFocusButton))
        val r = SonyCapabilityDetector.detect(remoteOps, emptySet(), vendor, setOf(SonyCode.Iso, SonyCode.ObjectInMemory, SonyCode.BatteryLevel))
        val c = r.capabilities
        assertTrue(Capability.STILL_CAPTURE in c)
        assertTrue(Capability.HALF_PRESS in c)
        assertTrue(Capability.DIRECT_TRANSFER_ORIGINAL in c)
        assertTrue(Capability.LIVE_VIEW in c)
        assertTrue(Capability.PROPERTY_CONTROL in c)
        assertTrue(Capability.BATTERY_INFO in c)
        // Not reported → not offered.
        assertFalse(Capability.MOVIE_RECORD in c)
        assertFalse(Capability.TOUCH_AF in c)
        assertFalse(Capability.MANUAL_FOCUS_DRIVE in c)
        assertFalse(Capability.CONTINUOUS_SHOOTING in c)
        assertFalse(Capability.FOCUS_MAGNIFY in c)
        assertFalse(Capability.FOCUS_MAGNIFY_MOVE in c)
        // Every decision is explained (Phase 13 added the two magnifier decisions).
        assertEquals(12, r.evidence.size)
        assertTrue(r.evidence.getValue(Capability.MOVIE_RECORD).contains("not reported"))
    }

    @Test fun mtpOnlyCameraGetsNoRemoteCapabilities() {
        val ops = setOf(PtpOp.GetDeviceInfo, PtpOp.OpenSession, PtpOp.GetObject, PtpOp.GetObjectInfo)
        val r = SonyCapabilityDetector.detect(ops, emptySet(), SonyVendorInfo.EMPTY, emptySet())
        assertTrue(r.capabilities.isEmpty())
    }

    @Test fun movieOnlyWhenMovieControlReportedAndButtonsSupported() {
        val vendor = SonyVendorInfo(300, emptySet(), setOf(SonyCode.MovieButton))
        assertTrue(Capability.MOVIE_RECORD in SonyCapabilityDetector.detect(remoteOps, emptySet(), vendor, setOf(SonyCode.Iso)).capabilities)
        val noB = remoteOps - PtpOp.SonySetControlDeviceB
        assertFalse(Capability.MOVIE_RECORD in SonyCapabilityDetector.detect(noB, emptySet(), vendor, setOf(SonyCode.Iso)).capabilities)
    }

    @Test fun burstNeedsDriveModeProperty() {
        val vendor = SonyVendorInfo(300, emptySet(), setOf(SonyCode.ShutterButton))
        val table = setOf(SonyCode.ObjectInMemory, SonyCode.DriveMode)
        assertTrue(Capability.CONTINUOUS_SHOOTING in SonyCapabilityDetector.detect(remoteOps, emptySet(), vendor, table).capabilities)
    }
}
