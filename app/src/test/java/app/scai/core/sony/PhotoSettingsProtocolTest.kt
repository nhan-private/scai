package app.scai.core.sony

import app.scai.core.camera.CameraSession
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.ValueTag
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorReporter
import app.scai.core.error.ScaiError
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.domain.Availability
import app.scai.domain.CameraControlsController
import app.scai.domain.CameraStateStore
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Each photography setting tested on its own, end to end: simulated Sony camera (PTP/IP) →
 * SonyPtpCamera → CameraStateStore → PhotoControls/CameraControlsController. Verifies what the
 * camera receives (code and value encoding) and that the UI value only changes when the camera
 * reports it. The simulator uses libgphoto2's value tables, so labels are as SCAI expects; a real
 * FX30 may report a different subset (unverified).
 */
class PhotoSettingsProtocolTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sim = SimulatedSonyCamera(photoProps = true)
    private val reported = CopyOnWriteArrayList<ScaiError>()
    private lateinit var cam: SonyPtpCamera
    private lateinit var controls: CameraControlsController

    @After fun tearDown() { runCatching { runBlocking { cam.close() } }; sim.close(); scope.cancel() }

    private fun start() {
        cam = runBlocking {
            SonyPtpCamera(PtpSession(PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)),
                ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 }).also { it.start() }
        }
        val session = MutableStateFlow<CameraSession?>(cam)
        val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), session, scope)
        val errors = ErrorReporter()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { errors.errors.collect { reported += it } }
        controls = CameraControlsController(store, errors, scope, verifyTimeoutMs = 3000)
        runBlocking { withTimeout(5000) { controls.photoControls.first { it.isNotEmpty() } } }
    }

    private fun c(s: PhotoSetting): PhotoControl = controls.photoControls.value.first { it.setting == s }

    private fun await(s: PhotoSetting, cond: (PhotoControl) -> Boolean): PhotoControl = runBlocking {
        withTimeout(6000) { controls.photoControls.first { l -> l.firstOrNull { it.setting == s }?.let(cond) == true } }.first { it.setting == s }
    }

    private fun run(job: kotlinx.coroutines.Job?) = runBlocking { withTimeout(8000) { job!!.join() } }

    private fun lastSet(code: Int) = sim.setCalls.last { it.first == code }.second

    @Test fun exposureModePASM() {
        start()
        val m = c(PhotoSetting.EXPOSURE_MODE)
        assertEquals(ValueTag.EXPO_M, m.prop.currentTag)
        assertEquals(listOf("P", "A", "S", "M", "Intelligent Auto"), m.prop.options.map { it.label })
        assertTrue(m.notOffered.isEmpty())
        run(controls.select(m, m.prop.options.first { it.tag == ValueTag.EXPO_A }.key))
        assertEquals(0x0003L, lastSet(SonyCode.ExposureProgram))
        assertEquals(ValueTag.EXPO_A, await(PhotoSetting.EXPOSURE_MODE) { it.prop.currentTag == ValueTag.EXPO_A }.prop.currentTag)
    }

    @Test fun isoStepsAndAutoToggle() {
        start()
        val iso = c(PhotoSetting.ISO)
        assertEquals("400", iso.prop.valueLabel)
        run(controls.step(iso, +1))
        assertEquals(800L, lastSet(SonyCode.Iso))
        val at800 = await(PhotoSetting.ISO) { it.prop.valueLabel == "800" }
        run(controls.setAuto(at800, true))
        assertEquals(0x00FFFFFFL, lastSet(SonyCode.Iso))
        val auto = await(PhotoSetting.ISO) { it.isAuto }
        run(controls.setAuto(auto, false))
        assertEquals("manual value restored", 800L, lastSet(SonyCode.Iso))
        await(PhotoSetting.ISO) { it.prop.valueLabel == "800" }
    }

    @Test fun apertureAndShutterFromTheCameraList() {
        start()
        val ap = c(PhotoSetting.APERTURE)
        assertEquals(listOf("F2.8", "F4.0", "F5.6"), ap.scale.map { it.label })
        run(controls.step(ap, -1))
        assertEquals(280L, lastSet(SonyCode.FNumber))
        await(PhotoSetting.APERTURE) { it.prop.valueLabel == "F2.8" }
        val sh = c(PhotoSetting.SHUTTER)
        run(controls.step(sh, +1))
        assertEquals((1L shl 16) or 250, lastSet(SonyCode.ShutterSpeed))
        await(PhotoSetting.SHUTTER) { it.prop.valueLabel == "1/250" }
    }

    @Test fun exposureCompensationNegativeValuesAreEncodedAsInt16() {
        start()
        val ec = c(PhotoSetting.EXPOSURE_COMP)
        assertEquals(listOf("-1.0", "-0.7", "-0.3", "±0.0", "+0.3", "+0.7", "+1.0"), ec.scale.map { it.label })
        assertTrue(ec.showSlider)
        run(controls.select(ec, ec.scale.first().key))
        assertEquals((-1000L) and 0xFFFF, lastSet(SonyCode.ExposureBias))
        await(PhotoSetting.EXPOSURE_COMP) { it.prop.valueLabel == "-1.0" }
    }

    @Test fun focusModesAndArea() {
        start()
        val f = c(PhotoSetting.FOCUS_MODE)
        assertEquals(listOf("AF-S", "AF-A", "AF-C", "DMF", "MF"), f.prop.options.map { it.label })
        assertTrue(f.notOffered.isEmpty())
        run(controls.select(f, f.prop.options.first { it.tag == ValueTag.FOCUS_AFC }.key))
        assertEquals(0x8004L, lastSet(SonyCode.FocusMode))
        await(PhotoSetting.FOCUS_MODE) { it.prop.currentTag == ValueTag.FOCUS_AFC }
        val area = c(PhotoSetting.FOCUS_AREA)
        assertEquals(listOf("Wide", "Zone", "Center Fix", "Spot S", "Spot M", "Spot L"), area.prop.options.map { it.label })
        run(controls.select(area, area.prop.options[4].key))
        assertEquals(0x0102L, lastSet(SonyCode.FocusArea))
    }

    @Test fun whiteBalancePresetsAndKelvin() {
        start()
        val wb = c(PhotoSetting.WHITE_BALANCE)
        assertTrue(wb.isAuto)
        assertTrue(wb.notOffered.isEmpty())
        assertEquals(Availability.INACTIVE, c(PhotoSetting.COLOR_TEMP).availability)
        run(controls.select(wb, wb.prop.options.first { it.tag == ValueTag.WB_COLOR_TEMP }.key))
        assertEquals(0x8012L, lastSet(SonyCode.WhiteBalance))
        val k = await(PhotoSetting.COLOR_TEMP) { it.availability == Availability.ADJUSTABLE }
        assertEquals("5500K", k.prop.valueLabel)
        assertEquals(75, k.scale.size) // 2500..9900 step 100, as reported by the camera's range
        assertTrue(k.showSlider)
        run(controls.select(k, k.scale.first { it.label == "3200K" }.key))
        assertEquals(3200L, lastSet(SonyCode.ColorTemp))
        await(PhotoSetting.COLOR_TEMP) { it.prop.valueLabel == "3200K" }
        // Back to Auto WB with the toggle.
        run(controls.setAuto(c(PhotoSetting.WHITE_BALANCE), true))
        assertEquals(0x0002L, lastSet(SonyCode.WhiteBalance))
    }

    @Test fun whiteBalanceShiftSignedSteps() {
        start()
        val ab = c(PhotoSetting.WB_SHIFT_AB)
        assertEquals(listOf("-2", "-1", "0", "+1", "+2"), ab.scale.map { it.label })
        run(controls.step(ab, -1))
        assertEquals(0xFFFFL, lastSet(SonyCode.AbFilter))
        await(PhotoSetting.WB_SHIFT_AB) { it.prop.valueLabel == "-1" }
        val gm = c(PhotoSetting.WB_SHIFT_GM)
        run(controls.step(gm, +1))
        assertEquals(1L, lastSet(SonyCode.CcFilter))
    }

    @Test fun meteringModes() {
        start()
        val m = c(PhotoSetting.METERING)
        assertEquals(listOf(ValueTag.METER_MULTI, ValueTag.METER_CENTER, ValueTag.METER_ENTIRE, ValueTag.METER_SPOT, ValueTag.METER_HIGHLIGHT),
            m.prop.options.map { it.tag })
        assertTrue(m.notOffered.isEmpty())
        run(controls.select(m, m.prop.options.first { it.tag == ValueTag.METER_HIGHLIGHT }.key))
        assertEquals(0x8006L, lastSet(SonyCode.MeteringMode))
        await(PhotoSetting.METERING) { it.prop.currentTag == ValueTag.METER_HIGHLIGHT }
    }

    @Test fun dynamicRangeOptimizerLevels() {
        start()
        val d = c(PhotoSetting.DRO)
        assertEquals(listOf("Off", "DRO Auto", "DRO Lv1", "DRO Lv2", "DRO Lv3", "DRO Lv4", "DRO Lv5", "Auto HDR"), d.prop.options.map { it.label })
        assertTrue(d.notOffered.isEmpty())
        run(controls.select(d, d.prop.options.first { it.tag == ValueTag.DRO_LEVEL + 3 }.key))
        assertEquals(0x13L, lastSet(SonyCode.DRangeOptimize)) // UINT8
        await(PhotoSetting.DRO) { it.prop.valueLabel == "DRO Lv3" }
    }

    @Test fun driveModesGroupedIncludingBracketing() {
        start()
        val d = c(PhotoSetting.DRIVE_MODE)
        assertEquals(listOf("Single shooting", "Continuous shooting", "Self-timer", "Exposure bracketing",
            "White balance bracketing", "DRO bracketing", "Other modes on this camera"), d.groups.map { it.title })
        assertEquals("0x9999", d.groups.last().options.single().label) // unknown value kept, shown raw
        run(controls.select(d, d.prop.options.first { it.tag == ValueTag.DRIVE_BRACKET_EXPOSURE }.key))
        assertEquals(0x8337L, lastSet(SonyCode.DriveMode))
        await(PhotoSetting.DRIVE_MODE) { it.prop.currentTag == ValueTag.DRIVE_BRACKET_EXPOSURE }
    }

    @Test fun exposureIndexShownWhenReportedAndReadOnly() {
        sim.props += SimulatedSonyCamera.SimProp(SonyCode.ExposeIndex, app.scai.core.ptp.PtpType.UINT16, 800, listOf(800, 3200), writable = false)
        start()
        val ei = c(PhotoSetting.EXPOSURE_INDEX)
        assertEquals(Availability.READ_ONLY, ei.availability)
        assertNull(controls.step(ei, 1)) // nothing is sent for a read-only setting
        assertFalse(sim.setCalls.any { it.first == SonyCode.ExposeIndex })
    }

    @Test fun readOnlyInCurrentModeIsNotSent() {
        sim.prop(SonyCode.FNumber).writable = false
        sim.prop(SonyCode.ExposureProgram).current = 0x0004 // S mode
        start()
        val ap = c(PhotoSetting.APERTURE)
        assertEquals(Availability.READ_ONLY, ap.availability)
        assertTrue(ap.note!!.contains("S mode"))
        assertNull(controls.step(ap, 1))
        assertFalse(sim.setCalls.any { it.first == SonyCode.FNumber })
    }

    @Test fun ignoredChangeIsReportedAsNotApplied() {
        sim.prop(SonyCode.MeteringMode).ignoreSets = true
        start()
        val m = c(PhotoSetting.METERING)
        run(controls.select(m, m.prop.options.first { it.tag == ValueTag.METER_SPOT }.key))
        runBlocking { withTimeout(3000) { while (reported.isEmpty()) delay(20) } }
        assertEquals(ErrorCategory.NOT_APPLIED, reported.single().category)
        assertTrue(controls.feedback.value.getValue(m.code).contains("kept Multi"))
        assertEquals(ValueTag.METER_MULTI, c(PhotoSetting.METERING).prop.currentTag)
    }

    @Test fun refusedValueIsReportedAsCameraRefused() {
        start()
        // The camera's list changes underneath (e.g. lens change): SCAI's last list still offers F5.6.
        sim.prop(SonyCode.FNumber).let { sim.props[sim.props.indexOf(it)] = SimulatedSonyCamera.SimProp(SonyCode.FNumber, it.type, 400, listOf(400)) }
        run(controls.select(c(PhotoSetting.APERTURE), "560"))
        runBlocking { withTimeout(3000) { while (reported.isEmpty()) delay(20) } }
        assertEquals(ErrorCategory.CAMERA_REFUSED, reported.first().category)
    }

    @Test fun stepOnlyBodyUsesRelativeSteps() {
        sim.close(); sim = SimulatedSonyCamera(photoProps = true, knowsNewest = false) // only bodies in protocol 2.00 step
        val idx = sim.props.indexOfFirst { it.code == SonyCode.Iso }
        sim.props[idx] = SimulatedSonyCamera.SimProp(SonyCode.Iso, app.scai.core.ptp.PtpType.UINT32, 400, stepList = listOf(100L, 200L, 400L, 800L))
        start()
        val iso = c(PhotoSetting.ISO)
        assertTrue(iso.prop.stepOnly); assertTrue(iso.canNext && iso.canPrev)
        run(controls.step(iso, +1))
        assertEquals(SonyCode.Iso to 1, sim.stepCalls.last())
        await(PhotoSetting.ISO) { it.prop.valueLabel == "800" }
    }

    @Test fun focusArea_whiteBalance_metering_dro_drive_areIndependent() {
        // Changing one setting never changes another (each setting is its own camera property).
        start()
        val before = sim.props.associate { it.code to it.current }
        val wb = c(PhotoSetting.WHITE_BALANCE)
        run(controls.select(wb, wb.prop.options.first { it.tag == ValueTag.WB_SHADE }.key))
        val after = sim.props.associate { it.code to it.current }
        assertEquals(before - SonyCode.WhiteBalance, after - SonyCode.WhiteBalance)
    }
}
