package app.scai.core.sony

import app.scai.core.camera.CameraSession
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.ModeKind
import app.scai.core.camera.SessionEvent
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
import app.scai.core.sony.SimulatedSonyCamera.SimProp
import app.scai.domain.CameraControlsController
import app.scai.domain.CameraStateStore
import app.scai.domain.ShootingModeController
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The mode dial against the simulated camera, over the real protocol code. The lists are those recorded from other bodies of
 * the same generation; no recording of an FX30 or a ZV-E1 is known, so this proves the code and not the camera.
 */
class ShootingModeSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Before fun forget() { SonyPtpCamera.onlyOlderProtocol.clear(); SonyPtpCamera.lostInNewest.clear() }
    @After fun tearDown() { scope.cancel(); forget() }

    /** Auto, P, A, S and M for photos, movies, S&Q and Interval REC, as an α1 II lists them. */
    private val newest = listOf(0x48000L, 0x10002L, 0x20003L, 0x30004L, 0x1L, 0x78054L, 0x78050L, 0x78051L, 0x78052L, 0x78053L, 0x9805DL, 0x98059L, 0x9805AL, 0x9805BL, 0x9805CL, 0xC8097L)

    private inner class Rig(val sim: SimulatedSonyCamera) {
        val cam = SonyPtpCamera(PtpSession(PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "mode-test", port = sim.port)), ConnectionKind.WIFI_PTP_IP,
            SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 }, pollIntervalMs = { 60_000 }).also { runBlocking { withTimeout(20_000) { it.start() } } }
        val errors = ErrorReporter(); val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        val modes = ShootingModeController(store, CameraControlsController(store, errors, scope), errors, scope)
        val messages = CopyOnWriteArrayList<String>()
        init { scope.launch(start = CoroutineStart.UNDISPATCHED) { cam.events.collect { if (it is SessionEvent.Message) messages += it.text } } }
        fun dial() = runBlocking { withTimeout(5000) { modes.dial.first { it != null }!! } }
        fun tap(kind: ModeKind) = runBlocking { withTimeout(20_000) { modes.choose(dial().positions.first { it.kind == kind })!!.join(); modes.dial.first { it?.current?.kind == kind }!! } }
        fun close() = runBlocking { cam.close() }
    }

    @Test fun aNewCameraHandsOverAndGetsItsDialBack() = SimulatedSonyCamera(model = "ILME-FX30").use { sim ->
        val mode = SimProp(SonyCode.ExposureProgram, PtpType.UINT32, 0x78053, newest, writable = false, enabled = 2)
        sim.props += mode; sim.props += SimProp(SonyCode.PriorityMode, PtpType.UINT8, 0, listOf(0, 1))
        sim.onSet = { code, v -> if (code == SonyCode.PriorityMode) { mode.writable = v == 1L; mode.enabled = if (v == 1L) 1 else 2 } }
        val r = Rig(sim); val d = r.dial()
        assertEquals(ModeKind.MOVIE, d.current!!.kind); assertTrue(d.changeable)
        assertEquals("Interval REC is on its list though its guide does not name it", listOf(ModeKind.AUTO, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M, ModeKind.MOVIE, ModeKind.SQ, ModeKind.INTERVAL, ModeKind.RECALL), d.positions.map { it.kind })
        r.tap(ModeKind.SQ)
        assertEquals(listOf(SonyCode.PriorityMode to 1L, SonyCode.ExposureProgram to 0x9805CL), sim.setCalls.filter { it.first == SonyCode.PriorityMode || it.first == SonyCode.ExposureProgram })
        r.tap(ModeKind.AUTO); assertEquals(0x48000L, mode.current)
        r.close(); assertEquals("the dial of the camera counts again", SonyCode.PriorityMode to 0L, sim.setCalls.last())
    }

    @Test fun aCameraThatListsNoModesGetsThoseOfItsGuide() = SimulatedSonyCamera(knowsNewest = false, model = "ZV-E10M2").use { sim ->
        val mode = SimProp(SonyCode.ExposureProgram, PtpType.UINT16, 0x8000, emptyList()); sim.props += mode
        val r = Rig(sim); val d = r.dial()
        assertEquals(listOf(ModeKind.AUTO, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M, ModeKind.SCENE, ModeKind.MOVIE, ModeKind.SQ, ModeKind.RECALL), d.positions.map { it.kind })
        assertEquals(5, d.positions.first { it.kind == ModeKind.MOVIE }.choices.size)
        r.close()
    }

    @Test fun noPhotoInAVideoModeIsExplained() = SimulatedSonyCamera(model = "ILME-FX30").use { sim ->
        sim.props += SimProp(SonyCode.ExposureProgram, PtpType.UINT32, 0x78053, newest); sim.refuseShutter = false; sim.noPhotos = true
        val r = Rig(sim)
        runBlocking { withTimeout(25_000) { r.cam.capture() } }
        assertEquals(listOf("The camera took no photo in this video mode. Choose a photo mode first."), r.messages.toList())
        r.close()
    }
}
