package app.scai.core.sony

import app.scai.core.camera.CameraSession
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.ValueTag
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Recording commands and state synchronisation, and video settings, end to end against the
 * simulated Sony camera. The simulator's recording-state values (0x10 idle / 0x20 recording) are
 * arbitrary on purpose: SCAI must not assume any meaning, only learn it from its own commands.
 */
class VideoProtocolTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cams = mutableListOf<SonyPtpCamera>()
    private val sims = mutableListOf<SimulatedSonyCamera>()
    private val messages = CopyOnWriteArrayList<String>()

    /** Learned mappings live for the app run; each test starts without one (same simulated body). */
    @org.junit.Before fun forgetLearnedMapping() = app.scai.core.camera.MovieStateTracker.forget("ILCE-7M4#SIM0001")

    @After fun tearDown() { cams.forEach { runCatching { runBlocking { it.close() } } }; sims.forEach { it.close() }; scope.cancel() }

    private fun sim(state: Boolean = true, video: Boolean = false) = SimulatedSonyCamera(recordingStateProp = state, videoProps = video).also { sims += it }

    private fun connect(sim: SimulatedSonyCamera): SonyPtpCamera = runBlocking {
        SonyPtpCamera(PtpSession(PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)),
            ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 })
            .also { it.start(); cams += it }
            .also { c -> scope.launch(start = CoroutineStart.UNDISPATCHED) { c.events.collect { e -> if (e is SessionEvent.Message) messages += e.text } } }
    }

    private fun SonyPtpCamera.await(timeoutMs: Long = 6000, cond: (app.scai.core.camera.CameraStatus) -> Boolean) =
        runBlocking { withTimeout(timeoutMs) { status.first(cond) } }

    @Test fun startAndStopAreConfirmedByTheCamera() {
        val s = sim()
        val cam = connect(s)
        assertTrue(cam.status.value.recordingStateReported)
        runBlocking { cam.startRecording() }
        assertTrue(s.recording)
        cam.await { it.recording && it.recordingConfirmed }
        runBlocking { cam.stopRecording() }
        cam.await { !it.recording && it.recordingConfirmed }
        assertFalse(s.recording)
    }

    @Test fun recButtonOnTheCameraIsFollowedAfterLearning() {
        val s = sim()
        val cam = connect(s)
        s.cameraRec(true) // before SCAI knows what the values mean
        runBlocking { withTimeout(5000) { while (messages.none { it.startsWith("Recording was started or stopped on the camera") }) kotlinx.coroutines.delay(20) } }
        assertFalse("no guessing", cam.status.value.recording)
        s.cameraRec(false)
        // One start/stop from SCAI teaches the meaning…
        runBlocking { cam.startRecording() }; cam.await { it.recording && it.recordingConfirmed }
        runBlocking { cam.stopRecording() }; cam.await { !it.recording && it.recordingConfirmed }
        // …after which the camera's own REC button is followed.
        s.cameraRec(true)
        cam.await { it.recording && it.recordingConfirmed }
        s.cameraRec(false)
        cam.await { !it.recording && it.recordingConfirmed }
        assertTrue(messages.any { it.startsWith("Recording started on the camera") })
    }

    @Test fun toggleButtonSemanticsAreDetectedAsNotConfirmed() {
        val s = sim().apply { movieButtonToggles = true }
        val cam = connect(s)
        runBlocking { cam.startRecording() }
        cam.await { it.recording && it.recordingConfirmed } // press toggled recording on
        runBlocking { cam.stopRecording() }                  // value 1 = release: a toggling camera ignores it
        val st = cam.await(8000) { it.recordingIssue != null }
        assertTrue("camera actually still recording", s.recording)
        assertTrue("SCAI shows the real state", st.recording && st.recordingConfirmed)
        assertTrue(st.recordingIssue!!.contains("did not confirm"))
    }

    @Test fun cameraWithoutRecordingStateStillRecordsUnconfirmed() {
        val s = sim(state = false)
        val cam = connect(s)
        assertFalse(cam.status.value.recordingStateReported)
        runBlocking { cam.startRecording() }
        assertTrue(s.recording)
        val st = cam.status.value
        assertTrue(st.recording); assertFalse(st.recordingConfirmed)
    }

    @Test fun reconnectionKnowsTheCameraIsStillRecording() {
        val s = sim()
        val a = connect(s)
        runBlocking { a.startRecording() }; a.await { it.recordingConfirmed && it.recording } // learns the mapping
        s.dropLink()
        runBlocking { a.close() }
        Thread.sleep(300)
        val b = connect(s) // new session, camera kept recording
        b.await { it.recording && it.recordingConfirmed }
    }

    // ------------------------------------------------------------------ video settings

    private fun controls(cam: SonyPtpCamera): CameraControlsController {
        val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        return CameraControlsController(store, ErrorReporter(), scope, verifyTimeoutMs = 3000).also { c ->
            runBlocking { withTimeout(5000) { c.videoControls.first { it.isNotEmpty() } } }
        }
    }
    private fun CameraControlsController.v(s: PhotoSetting): PhotoControl = videoControls.value.first { it.setting == s }
    private fun CameraControlsController.awaitV(s: PhotoSetting, cond: (PhotoControl) -> Boolean) =
        runBlocking { withTimeout(6000) { videoControls.first { l -> l.firstOrNull { it.setting == s }?.let(cond) == true } } }

    @Test fun movieAndSlowQuickModesArePresentedAndSettable() {
        val s = sim(video = true)
        val c = controls(connect(s))
        val m = c.v(PhotoSetting.EXPOSURE_MODE)
        assertEquals("Movie M", m.prop.valueLabel)
        assertEquals(listOf("Still", "Movie", "S&Q (slow and quick)"), m.groups.map { it.title })
        assertTrue(m.notOffered.isEmpty())
        runBlocking { withTimeout(8000) { c.select(m, m.prop.options.first { it.tag == ValueTag.EXPO_SQ_A }.key)!!.join() } }
        assertEquals(0x8085L, s.setCalls.last { it.first == SonyCode.ExposureProgram }.second)
        c.awaitV(PhotoSetting.EXPOSURE_MODE) { it.prop.currentTag == ValueTag.EXPO_SQ_A }
    }

    @Test fun thirtyTwoBitExposureModesAreEncodedWithFourBytes() {
        val s = sim(video = true)
        val i = s.props.indexOfFirst { it.code == SonyCode.ExposureProgram }
        s.props[i] = SimulatedSonyCamera.SimProp(SonyCode.ExposureProgram, PtpType.UINT32, 0x00010002,
            listOf(0x00010002, 0x00020003, 0x00078050, 0x00078053, 0x00098059))
        val c = controls(connect(s))
        val m = c.v(PhotoSetting.EXPOSURE_MODE)
        assertEquals(ValueTag.EXPO_P, m.prop.currentTag)
        runBlocking { withTimeout(8000) { c.select(m, m.prop.options.first { it.tag == ValueTag.EXPO_MOVIE_M }.key)!!.join() } }
        assertEquals(0x00078053L, s.setCalls.last { it.first == SonyCode.ExposureProgram }.second)
        c.awaitV(PhotoSetting.EXPOSURE_MODE) { it.prop.valueLabel == "Movie M" }
    }

    @Test fun recordingSettingsUseTheCamerasOwnCodes() {
        val s = sim(video = true)
        val c = controls(connect(s))
        val fmt = c.v(PhotoSetting.MOVIE_FORMAT)
        assertEquals(listOf("Code 0x0", "Code 0x1", "Code 0x2"), fmt.prop.options.map { it.label })
        assertTrue(fmt.note!!, fmt.note!!.contains("SCAI does not know their names"))
        runBlocking { withTimeout(8000) { c.select(fmt, fmt.prop.options[2].key)!!.join() } }
        assertEquals(0x02L, s.setCalls.last { it.first == SonyCode.FileFormatMovie }.second)
        val rs = c.v(PhotoSetting.MOVIE_RECORDING)
        runBlocking { withTimeout(8000) { c.select(rs, rs.prop.options.last().key)!!.join() } }
        assertEquals(0x0201L, s.setCalls.last { it.first == SonyCode.RecordingSettingMovie }.second)
        assertTrue(c.videoControls.value.any { it.setting == PhotoSetting.PICTURE_PROFILE })
        assertTrue(c.videoControls.value.any { it.setting == PhotoSetting.AF_TRACKING })
        // Photo-only settings are not in the video panel.
        assertFalse(c.videoControls.value.any { it.setting == PhotoSetting.DRIVE_MODE })
    }

    @Test fun recordingSettingTheCameraLocksIsNotSent() {
        val s = sim(video = true)
        s.prop(SonyCode.RecordingSettingMovie).writable = false
        val c = controls(connect(s))
        val rs = c.v(PhotoSetting.MOVIE_RECORDING)
        assertEquals(Availability.READ_ONLY, rs.availability)
        assertTrue(rs.note!!.contains("cannot be changed from the phone"))
        assertEquals(null, c.select(rs, rs.prop.options.last().key))
        assertFalse(s.setCalls.any { it.first == SonyCode.RecordingSettingMovie })
    }

    @Test fun videoFocusModesAfcAndMf() {
        val s = sim(video = true)
        val c = controls(connect(s))
        val f = c.v(PhotoSetting.FOCUS_MODE)
        assertTrue("video expects AF-C and MF only", f.notOffered.isEmpty())
        runBlocking { withTimeout(8000) { c.select(f, f.prop.options.first { it.tag == ValueTag.FOCUS_MF }.key)!!.join() } }
        assertEquals(0x0001L, s.setCalls.last { it.first == SonyCode.FocusMode }.second)
    }
}
