package app.scai.integration

import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.connection.LinkState
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferState
import app.scai.domain.LiveViewPhase
import app.scai.settings.StorageDestination
import app.scai.ui.ScriptedCamera
import kotlinx.coroutines.runBlocking
import org.junit.After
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
 * Phase 17 cross-module QA over the real application graph and the simulated Sony PTP/IP camera
 * (port 15740). Combinations the earlier suites only covered one module at a time:
 *  1. every monitoring tool + every scope + a LUT + a remote capture, then a switch to another camera body;
 *  2. the link dropping while a capture is being transferred.
 * Software evidence only: says nothing about how a real body behaves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CrossModuleQaTest {
    private lateinit var app: ScaiApplication
    private var sim: SimulatedSonyCamera? = null
    private val graph get() = app.graph

    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(50) }
        assertTrue("timed out waiting for: $what", cond())
    }

    private fun camera(model: String) = SimulatedSonyCamera(photoProps = true, recordingStateProp = true, listenPort = 15740, model = model).also {
        it.liveJpeg = ScriptedCamera.sceneJpeg(640, 360); it.liveUniqueFrames = true; sim = it
    }

    private fun connect() {
        runBlocking { graph.connection.connectWifi(DiscoveredCamera("127.0.0.1", "Simulated camera", "ILCE-SIM", null, true, "ptpip://127.0.0.1")) }
        waitFor("connected") { graph.connection.state.value is LinkState.Connected }
        waitFor("properties") { graph.camera.properties.value.isNotEmpty() }
    }

    private fun model() = (graph.connection.state.value as? LinkState.Connected)?.session?.identity?.model

    @Before fun setUp() {
        runCatching {
            val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (f.get(null) as MutableMap<*, *>).clear()
        }
        app = ApplicationProvider.getApplicationContext()
        graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
        MediaWriter.privateDir(app).listFiles()?.forEach { it.delete() }
    }

    @After fun tearDown() {
        runBlocking { graph.connection.disconnect() }
        graph.liveView.release()
        graph.settings.updateMonitor { it.copy(tools = 0, scopes = 0, lutFile = null) }
        sim?.close()
    }

    @Test fun allToolsScopesLutAndCaptureThenSwitchCameraBody() {
        // A 2-point identity-ish LUT that inverts red, so a transformed frame is detectable.
        val dir = File(app.filesDir, "luts").apply { mkdirs() }
        File(dir, "qa.cube").writeText("TITLE \"QA\"\nLUT_3D_SIZE 2\n" +
            (0 until 8).joinToString("\n") { i -> val r = i and 1; val g = (i shr 1) and 1; val b = (i shr 2) and 1; "${1 - r} $g $b" })
        runBlocking { graph.luts.refresh() }
        // Same path as the UI: the monitoring controller follows the selected LUT in the settings.
        graph.settings.updateMonitor { it.copy(tools = 1 or 2 or 4, scopes = 1 or 2 or 4, lutEnabled = true, lutFile = "qa.cube") }
        waitFor("LUT loaded") { graph.luts.active != null }

        camera("ILCE-7M4"); connect()
        assertEquals("ILCE-7M4", model())
        graph.liveView.acquire()
        waitFor("live") { graph.liveView.status.value.phase == LiveViewPhase.LIVE }
        waitFor("analysed, transformed frame") { graph.liveView.frames.value?.let { it.transformed && it.scopes != null && it.overlay != null } == true }
        val f = graph.liveView.frames.value!!
        assertNotNull("untouched camera picture kept for before/after and LUT previews", f.original)
        assertNotNull("waveform", f.scopes!!.waveform); assertNotNull("vectorscope", f.scopes!!.vectorscope)
        assertNotNull("false colour", f.falseColor)
        val c0 = graph.pipeline.counters(); Thread.sleep(2000); val c1 = graph.pipeline.counters()
        assertTrue("frames keep flowing with everything on: ${c1.displayed - c0.displayed}", c1.displayed - c0.displayed >= 5)
        assertEquals(0L, c1.mainThreadFrames); assertEquals(0L, c1.corrupt)

        // Capture while all of the above runs: files saved byte-exact, live view survives.
        runBlocking { graph.shooting.capture()!!.join() }
        waitFor("capture saved") { graph.transfers.items.value.count { it.state == TransferState.SAVED } >= 2 }
        for (d in sim!!.delivered) assertTrue(d.name, File(MediaWriter.privateDir(app), d.name).readBytes().contentEquals(d.bytes))

        // Switch to another body with the tools still on: identity, controls and live view follow the new camera.
        runBlocking { graph.connection.disconnect() }
        waitFor("disconnected") { graph.connection.state.value !is LinkState.Connected }
        sim!!.close()
        camera("ILCE-1"); connect()
        assertEquals("ILCE-1", model())
        waitFor("live again on the new body", 20_000) { graph.liveView.status.value.phase == LiveViewPhase.LIVE }
        val seq = graph.liveView.frames.value?.sequence ?: 0
        waitFor("new transformed, analysed frames") { graph.liveView.frames.value?.let { it.sequence > seq && it.transformed && it.scopes != null } == true }
        assertTrue("monitoring settings kept across the switch", graph.settings.settings.value.monitor.let { it.zebra && it.waveform && it.vectorscope })
    }

    @Test fun linkDropDuringTransferIsNeverReportedAsSaved() {
        val cam = camera("ILCE-7M4")
        cam.produceRawPlusJpeg = false
        cam.jpegBytes = 4_000_000
        cam.objectBytesPerSecond = 1_000_000 // 4 s transfer
        connect()
        graph.liveView.acquire()
        waitFor("live") { graph.liveView.status.value.phase == LiveViewPhase.LIVE }
        runBlocking { graph.shooting.capture() }
        waitFor("transfer running") { graph.transfers.items.value.any { it.state == TransferState.RECEIVING && it.bytes > 0 } }
        cam.dropLink()
        waitFor("transfer ended", 30_000) { graph.transfers.items.value.none { it.state == TransferState.RECEIVING || it.state == TransferState.QUEUED || it.state == TransferState.VERIFYING } }
        val rec = graph.transfers.items.value.first()
        assertFalse("a cut transfer is never shown as saved: $rec", rec.state == TransferState.SAVED)
        assertEquals("cut transfer reported as failed: $rec", TransferState.FAILED, rec.state)
        assertTrue("it had really started: ${rec.bytes}", rec.bytes in 1 until 4_000_000)
        assertTrue("no partial file published", MediaWriter.privateDir(app).listFiles().orEmpty().none { !it.name.startsWith(".") && it.length() in 1 until 4_000_000 })
    }
}
