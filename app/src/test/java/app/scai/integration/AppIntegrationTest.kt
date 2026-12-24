package app.scai.integration

import app.scai.domain.ApplyStatus
import app.scai.domain.PresetKind
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.camera.Capability
import app.scai.core.camera.FocusState
import app.scai.core.camera.PropId
import app.scai.core.camera.ValueTag
import app.scai.core.connection.LinkState
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.sony.SonyCode
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferState
import app.scai.domain.LiveViewPhase
import app.scai.domain.PhotoSetting
import app.scai.settings.StorageDestination
import app.scai.ui.ScriptedCamera
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * STEP 9 system integration: the real application graph (ConnectionManager, CameraStateStore,
 * LiveViewController + MonitorPipeline, CameraControlsController, ShootingController,
 * VideoController, TransferManager, MediaWriter) connected over PTP/IP on port 15740 to the
 * simulated Sony PC Remote camera, exactly as it would connect to a camera on Wi-Fi.
 *
 * This proves the modules work together and stay in sync with the camera's state. It does not
 * prove a real body (FX30) behaves like the simulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppIntegrationTest {
    private lateinit var app: ScaiApplication
    private lateinit var sim: SimulatedSonyCamera
    private val graph get() = app.graph

    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(50) }
        assertTrue("timed out waiting for: $what", cond())
    }

    @Before fun setUp() {
        runCatching {
            val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (f.get(null) as MutableMap<*, *>).clear()
        }
        app = ApplicationProvider.getApplicationContext()
        graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
        MediaWriter.privateDir(app).listFiles()?.forEach { it.delete() }
        sim = SimulatedSonyCamera(photoProps = true, recordingStateProp = true, listenPort = 15740)
        sim.liveJpeg = ScriptedCamera.sceneJpeg(640, 360)
        sim.liveUniqueFrames = true
    }

    @After fun tearDown() {
        runBlocking { graph.connection.disconnect() }
        sim.close()
    }

    private fun connect() {
        runBlocking { graph.connection.connectWifi(DiscoveredCamera("127.0.0.1", "Simulated camera", "ILCE-SIM", null, true, "ptpip://127.0.0.1")) }
        waitFor("connected") { graph.connection.state.value is LinkState.Connected }
        waitFor("state store has properties") { graph.camera.properties.value.isNotEmpty() }
    }

    private fun control(s: PhotoSetting) = graph.controls.photoControls.value.first { it.setting == s }

    /** Selects an option through the same path as the UI, then checks camera and app agree. */
    private fun selectAndVerify(s: PhotoSetting, code: Int, raw: Long) {
        val c = control(s)
        val opt = c.prop.options.first { it.key == "0x%X".format(raw) || it.key == raw.toString() || it.key.equals("0x%04X".format(raw), true) }
        runBlocking { graph.controls.select(c, opt.key)?.join() }
        waitFor("$s set on camera") { sim.prop(code).current == raw }
        waitFor("$s synchronised in the app") { control(s).prop.currentKey == opt.key }
        assertTrue("no failure shown for $s", graph.controls.feedback.value[c.code] == null)
    }

    /**
     * Phase 11 presets over the real graph and the simulated PTP/IP camera: save the camera's values,
     * change two of them, apply the preset, and every value reported as applied is what the camera
     * now reports. Says nothing about a real body.
     */
    @Test fun presetSaveAndApplyRoundTripsThroughTheCamera() {
        connect()
        val saved = graph.presets.saveCurrent("Integration", PresetKind.PHOTO)
        assertNotNull("preset saved from the camera's values", saved)
        val iso0 = sim.prop(SonyCode.Iso).current
        val wb0 = sim.prop(SonyCode.WhiteBalance).current
        selectAndVerify(PhotoSetting.ISO, SonyCode.Iso, if (iso0 == 800L) 400 else 800)
        selectAndVerify(PhotoSetting.WHITE_BALANCE, SonyCode.WhiteBalance, if (wb0 == 0x0004L) 0x0002 else 0x0004)
        val plan = graph.presets.plan(saved!!)
        assertTrue(plan.items.toString(), plan.toSend >= 2 && plan.blockedReason == null)
        val r = runBlocking { graph.presets.apply(saved) }
        assertTrue(r.items.toString(), r.blockedReason == null)
        waitFor("ISO restored on camera") { sim.prop(SonyCode.Iso).current == iso0 }
        waitFor("WB restored on camera") { sim.prop(SonyCode.WhiteBalance).current == wb0 }
        for (i in r.items.filter { it.status == ApplyStatus.APPLIED }) {
            assertEquals("${i.value.label} reported as applied", i.value.key, graph.camera.properties.value.first { it.code == i.value.code }.currentKey)
        }
        assertEquals("complete only if nothing failed or was skipped", r.items.all { it.status == ApplyStatus.APPLIED || it.status == ApplyStatus.ALREADY }, r.complete)
        File("build/reports/scai-preset-apply-sample.txt").apply { parentFile.mkdirs() }.writeText(
            r.items.joinToString("\n") { "${it.status} ${it.value.label} -> ${it.value.valueLabel} ${it.detail.orEmpty()}" } + "\ncomplete=${r.complete}\n")
    }

    @Test fun cameraConnectionLiveViewControlsShootingRecordingAndRecovery() {
        // ---- connection
        connect()
        val session = (graph.connection.state.value as LinkState.Connected).session
        assertTrue(Capability.LIVE_VIEW in session.capabilities.value)
        assertTrue(Capability.STILL_CAPTURE in session.capabilities.value)

        // ---- live view (decoded and analysed frames reach the pipeline)
        graph.liveView.acquire()
        waitFor("live view frames") { graph.liveView.frames.value?.image != null }
        waitFor("live phase") { graph.liveView.status.value.phase == LiveViewPhase.LIVE }
        // Performance / memory: steady-state live view reuses its buffers and never decodes on the main thread.
        graph.settings.updateMonitor { it.withScope(1, true).withScope(2, true).withTool(1, true).withTool(4, true) }
        Thread.sleep(1500)
        val c0 = graph.pipeline.counters(); val a0 = graph.pipeline.analysisAllocations
        Thread.sleep(3000)
        val c1 = graph.pipeline.counters(); val a1 = graph.pipeline.analysisAllocations
        assertTrue("frames flowing: ${c1.displayed - c0.displayed}", c1.displayed - c0.displayed >= 10)
        assertEquals("no bitmap allocations in steady state", c0.bitmapAllocations, c1.bitmapAllocations)
        assertEquals("no analysis buffer allocations in steady state", a0, a1)
        assertEquals("nothing decoded on the main thread", 0L, c1.mainThreadFrames)
        assertEquals("no corrupt frames", 0L, c1.corrupt)
        // Phase 1 diagnostics: the support report explains live view and the link (read-only).
        val report = app.graph.diagnosticsReport()
        for (needle in listOf("--- camera probe ---", "Link: TCP", "DeviceInfo:", "Sony SDIO: protocol", "Property table:",
            "Live-view loop", "JPEG size first 640×360", "--- live view (phone side) ---", "Pipeline counters:",
            "Per-operation statistics", "0x1009(0xFFFFC002)", "0x9209", "LUT last", "Colour view: ", "--- workflow (Phase 11) ---", "photo modes offered:", "Presets: ")) {
            assertTrue("report contains '$needle'", report.contains(needle))
        }
        assertNotNull(session.liveViewSummary())
        File("build/reports/scai-diagnostics-sample.txt").apply { parentFile.mkdirs() }.writeText(report) // for review

        // ---- photography controls: values come from the camera, changes round-trip
        selectAndVerify(PhotoSetting.ISO, SonyCode.Iso, 800)
        selectAndVerify(PhotoSetting.WHITE_BALANCE, SonyCode.WhiteBalance, 0x0004)
        selectAndVerify(PhotoSetting.METERING, SonyCode.MeteringMode, 0x8004)
        selectAndVerify(PhotoSetting.DRO, SonyCode.DRangeOptimize, 0x12)
        selectAndVerify(PhotoSetting.FOCUS_MODE, SonyCode.FocusMode, 0x8004)
        selectAndVerify(PhotoSetting.DRIVE_MODE, SonyCode.DriveMode, 0x0001)
        // A change made on the camera body appears in the app (state synchronisation).
        sim.prop(SonyCode.Iso).current = 1600
        waitFor("camera-side change reflected") { control(PhotoSetting.ISO).prop.valueLabel == "1600" }
        // The camera refusing a value is shown, never reported as success.
        sim.prop(SonyCode.FNumber).ignoreSets = true
        val ap = control(PhotoSetting.APERTURE)
        val other = ap.scale.first { it.key != ap.prop.currentKey }
        runBlocking { graph.controls.select(ap, other.key)?.join() }
        waitFor("refusal reported") { graph.controls.feedback.value[ap.code] != null }
        assertEquals(ap.prop.currentKey, control(PhotoSetting.APERTURE).prop.currentKey)
        sim.prop(SonyCode.FNumber).ignoreSets = false

        // ---- autofocus (half-press through the shooting controller)
        runBlocking { graph.shooting.halfPress(true).join(); graph.shooting.halfPress(false).join() }
        assertTrue(sim.buttonCalls.contains(SonyCode.AutoFocusButton to 2))
        assertTrue(graph.camera.state.value.status.focus != FocusState.FAILED)

        // ---- remote shooting → automatic local saving
        val before = sim.delivered.size
        runBlocking { graph.shooting.capture()!!.join() }
        waitFor("captures saved") { graph.transfers.items.value.count { it.state == TransferState.SAVED } >= 2 }
        for (f in sim.delivered.drop(before)) {
            val saved = File(MediaWriter.privateDir(app), f.name)
            assertTrue("${f.name} on the phone", saved.exists())
            assertArrayEquals("${f.name} byte-for-byte", f.bytes, saved.readBytes())
        }
        assertTrue("live view survived the capture", graph.liveView.status.value.phase == LiveViewPhase.LIVE ||
            graph.liveView.status.value.phase == LiveViewPhase.STARTING)

        // ---- recording (start/stop confirmed by the camera's recording-state property)
        runBlocking { graph.video.toggle()!!.join() }
        waitFor("recording on camera") { sim.recording }
        waitFor("recording in app") { graph.camera.state.value.status.recording }
        runBlocking { graph.video.toggle()!!.join() }
        waitFor("recording stopped") { !sim.recording && !graph.camera.state.value.status.recording }

        // ---- connection recovery: link drops, the app reconnects and live view resumes
        val connections = sim.connections
        sim.dropLink()
        waitFor("reconnected", 30_000) { sim.connections > connections && graph.connection.state.value is LinkState.Connected }
        waitFor("live view resumed", 20_000) { graph.liveView.status.value.phase == LiveViewPhase.LIVE }
        waitFor("controls synchronised after reconnect") { graph.camera.properties.value.isNotEmpty() }

        // ---- lifecycle: releasing the last holder stops live view
        graph.liveView.release()
        waitFor("live view off") { graph.liveView.status.value.phase == LiveViewPhase.OFF }
        val framesAtStop = sim.liveFramesServed.get()
        Thread.sleep(800)
        assertTrue("no live view traffic after release", sim.liveFramesServed.get() - framesAtStop <= 1)
    }
}
