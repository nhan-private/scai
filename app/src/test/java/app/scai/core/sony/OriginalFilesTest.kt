package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.SessionEvent
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.sony.SonyPtpCameraSimulationTest.RecordingReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
 * "Original file" in SCAI has to mean the original. A new FX30 sends small 2M copies of the JPEG only (Help Guide, "List of
 * default setting values"), so SCAI asks the camera for the files the user chose, and says so when only a small copy came.
 */
class OriginalFilesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val messages = CopyOnWriteArrayList<String>()
    @Volatile private var wanted: WantedFiles? = WantedFiles()
    @Volatile private var destination = 0x0011

    @After fun tearDown() { scope.cancel() }

    private fun connect(sim: SimulatedSonyCamera, rx: RecordingReceiver = RecordingReceiver()): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, rx, scope, { destination }, pollIntervalMs = { 150 }, wantedFiles = { wanted }).also { cam ->
            cam.start()
            // As in the app: the listener comes after the connection is set up.
            scope.launch { cam.events.collect { if (it is SessionEvent.Message) messages += it.text } }
        }
    }

    private fun until(what: String, ok: () -> Boolean) = runBlocking { withTimeout(8_000) { while (!ok()) delay(20) }; assertTrue(what, ok()) }

    private fun SimulatedSonyCamera.size() = prop(SonyCode.PcSaveImageSize).current
    private fun SimulatedSonyCamera.types() = prop(SonyCode.PcSaveImageFormat).current
    private fun camera() = SimulatedSonyCamera(model = "ILME-FX30").apply { addSavingSettings() }

    @Test fun aNewCameraIsAskedForTheOriginals() = camera().use { sim ->
        val rx = RecordingReceiver()
        val cam = connect(sim, rx)
        assertEquals("original size", 1L, sim.size())
        assertEquals("RAW and JPEG", 1L, sim.types())
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals(listOf("DSC00001.ARW" to sim.rawBytes, "DSC00001.JPG" to sim.jpegBytes), rx.files.map { it.req.name to it.bytes.size })
        assertTrue("not marked as small copies", rx.files.none { it.req.reducedPostview })
        until("the user is told once what SCAI changed on the camera") { messages.count { "2M" in it } == 1 }
        runBlocking { cam.close() }
    }

    @Test fun aCameraThatKeepsItsSettingIsReportedHonestly() = camera().use { sim ->
        sim.prop(SonyCode.PcSaveImageSize).ignoreSets = true
        sim.produceRawPlusJpeg = false
        val rx = RecordingReceiver()
        val cam = connect(sim, rx)
        repeat(2) { runBlocking { withTimeout(20_000) { cam.capture() } } }
        assertEquals(listOf(sim.smallJpegBytes, sim.smallJpegBytes), rx.files.map { it.bytes.size })
        assertTrue("both are marked as small copies", rx.files.all { it.req.reducedPostview })
        until("one message says where to change it on the camera") { messages.count { "Save Image Size" in it } == 1 }
        assertTrue("nothing claims that originals come now", messages.none { "now sends the original" in it })
        runBlocking { cam.close() }
    }

    /** In movie mode the still settings can be locked; they are sent as soon as the camera allows it. */
    @Test fun lockedSettingsAreSentLater() = SimulatedSonyCamera(model = "ILME-FX30").apply { addSavingSettings(enabled = 0) }.use { sim ->
        val cam = connect(sim)
        runBlocking { delay(500) }
        assertEquals("still locked", 2L, sim.size())
        sim.prop(SonyCode.PcSaveImageSize).enabled = 1
        sim.prop(SonyCode.PcSaveImageFormat).enabled = 1
        until("sent after the switch to stills") { sim.size() == 1L && sim.types() == 1L }
        runBlocking { cam.close() }
    }

    @Test fun whatIsChosenOnTheCameraAfterwardsStays() = camera().use { sim ->
        sim.produceRawPlusJpeg = false
        val rx = RecordingReceiver()
        val cam = connect(sim, rx)
        assertEquals(1L, sim.size())
        sim.prop(SonyCode.PcSaveImageSize).current = 2 // the user picks 2M on the camera body
        runBlocking { delay(700) }
        assertEquals("SCAI does not argue with the camera", 2L, sim.size())
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertTrue("but the file is marked as a small copy", rx.files.single().req.reducedPostview)
        runBlocking { cam.close() }
    }

    @Test fun aChangeInScaiReachesTheCameraWhileConnected() = camera().use { sim ->
        wanted = WantedFiles(original = false, raw = false)
        val cam = connect(sim)
        runBlocking { delay(400) }
        assertEquals("a small copy is what the user wants", 2L, sim.size())
        assertEquals(2L, sim.types())
        wanted = WantedFiles(original = true, raw = true, picture = false)
        cam.savingChanged()
        until("originals, RAW only") { sim.size() == 1L && sim.types() == 3L }
        destination = 0x0001
        cam.savingChanged()
        until("phone only") { sim.saveDest == 0x0001L }
        runBlocking { cam.close() }
    }

    @Test fun theCameraIsLeftAloneWhenScaiSavesNothing() = camera().use { sim ->
        wanted = null
        val cam = connect(sim)
        runBlocking { delay(500) }
        assertEquals(2L, sim.size()); assertEquals(2L, sim.types())
        assertTrue(messages.isEmpty())
        runBlocking { cam.close() }
    }

    /** With "phone only" the camera sends the original by itself (Help Guide, "Remote Shoot Setting"). */
    @Test fun phoneOnlyNeedsNoChange() = camera().use { sim ->
        destination = 0x0001
        sim.produceRawPlusJpeg = false
        val rx = RecordingReceiver()
        val cam = connect(sim, rx)
        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals(2L, sim.size())
        assertEquals(sim.jpegBytes, rx.files.single().bytes.size)
        assertFalse(rx.files.single().req.reducedPostview)
        runBlocking { cam.close() }
    }

    @Test fun theRightTypeIsPickedFromTheCamerasList() {
        val all = WantedFiles(); val jpeg = WantedFiles(raw = false); val raw = WantedFiles(picture = false)
        val withJpeg = listOf(1L, 2L, 3L); val withHeif = listOf(4L, 5L, 3L)
        assertEquals(1L, SonySaving.format(2, withJpeg, all))
        assertEquals(4L, SonySaving.format(5, withHeif, all))
        assertEquals("RAW only, the list says which pair fits", 4L, SonySaving.format(3, withHeif, all))
        assertEquals(1L, SonySaving.format(3, withJpeg, all))
        assertEquals(3L, SonySaving.format(2, withJpeg, raw))
        assertEquals(2L, SonySaving.format(3, withJpeg, jpeg))
        assertEquals(5L, SonySaving.format(3, withHeif, jpeg))
        assertNull("already sends both, SCAI leaves out the RAW file", SonySaving.format(1, withJpeg, jpeg))
        assertNull(SonySaving.format(2, withJpeg, jpeg))
        assertNull("0 = off, as libgphoto2 names it", SonySaving.format(0, withJpeg, all))
        assertNull("the camera offers nothing better", SonySaving.format(2, listOf(2L), all))
        assertEquals("no list given", 1L, SonySaving.format(2, emptyList(), all))
        assertNull(SonySaving.size(1, listOf(1, 2), all))
        assertEquals(1L, SonySaving.size(2, listOf(1, 2), all))
        assertNull("not offered", SonySaving.size(2, listOf(2), all))
        assertNull(SonySaving.size(2, listOf(1, 2), WantedFiles(original = false)))
    }
}
