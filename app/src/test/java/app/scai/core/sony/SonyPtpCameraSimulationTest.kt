package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.camera.CaptureReceiver
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.IncomingHandle
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.TransferOrigin
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** End-to-end protocol test of SCAI's Sony PC Remote client against [SimulatedSonyCamera]. */
class SonyPtpCameraSimulationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    class RecordingReceiver(private val keepKind: (MediaKind) -> Boolean = { true }) : CaptureReceiver {
        data class Got(val req: IncomingFile, val bytes: ByteArray, var completedWith: Long = -1, var failed: String? = null, val keep: Boolean)
        val files = CopyOnWriteArrayList<Got>()
        override fun open(request: IncomingFile): IncomingHandle {
            val buf = ByteArrayOutputStream()
            val keep = keepKind(request.kind)
            val g = Got(request, ByteArray(0), keep = keep)
            return object : IncomingHandle {
                override val keep = keep
                override val output = buf
                override fun progress(bytes: Long, total: Long) {}
                override fun complete(bytesWritten: Long) { files += g.copy(bytes = buf.toByteArray(), completedWith = bytesWritten) }
                override fun fail(reason: String) { files += g.copy(failed = reason) }
            }
        }
    }

    @After fun tearDown() { scope.cancel() }

    private fun connect(sim: SimulatedSonyCamera, receiver: CaptureReceiver, dest: Int = 0x0011): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, receiver, scope, { dest }).also { it.start() }
    }

    @Test fun handshakeExposesIdentityPropertiesAndSetsSaveDestination() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim, RecordingReceiver())
            assertEquals("ILCE-7M4", cam.identity.model)
            assertEquals("SIM0001", cam.identity.serial)
            val props = cam.properties.value
            val iso = props.first { it.id == PropId.ISO }
            assertEquals("400", iso.valueLabel)
            assertTrue(iso.options.any { it.label == "AUTO" })
            assertEquals("F4.0", props.first { it.id == PropId.APERTURE }.valueLabel)
            assertEquals("1/125", props.first { it.id == PropId.SHUTTER }.valueLabel)
            assertEquals(77, cam.status.value.batteryPercent)
            // SCAI must make the camera hand captures to the phone (phone + card).
            assertEquals(0x0011L, sim.saveDest)
            runBlocking { cam.close() }
        }
    }

    @Test fun setPropertySendsAbsoluteValueAndRefreshes() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim, RecordingReceiver())
            val iso = cam.properties.value.first { it.id == PropId.ISO }
            val target = iso.options.first { it.label == "1600" }
            runBlocking { cam.setProperty(iso.id, iso.code, target.key) }
            assertTrue(sim.setCalls.contains(SonyCode.Iso to 1600L))
            assertEquals("1600", cam.properties.value.first { it.id == PropId.ISO }.valueLabel)
            runBlocking { cam.close() }
        }
    }

    @Test fun captureDeliversRawAndJpegOriginalsByteForByte() {
        SimulatedSonyCamera().use { sim ->
            val rx = RecordingReceiver()
            val cam = connect(sim, rx)
            runBlocking { withTimeout(20_000) { cam.capture() } }
            assertEquals(2, rx.files.size)
            val names = rx.files.map { it.req.name }.toSet()
            assertEquals(setOf("DSC00001.ARW", "DSC00001.JPG"), names)
            for (g in rx.files) {
                val original = sim.delivered.first { it.name == g.req.name }.bytes
                assertEquals(original.size.toLong(), g.req.expectedSize)
                assertEquals(original.size.toLong(), g.completedWith)
                assertArrayEquals(original, g.bytes)
                assertEquals(TransferOrigin.REMOTE_CAPTURE, g.req.origin)
            }
            assertEquals(MediaKind.RAW, rx.files.first { it.req.name.endsWith("ARW") }.req.kind)
            // Shutter sequence: AF press, shutter press, shutter release, AF release.
            assertEquals(listOf(SonyCode.AutoFocusButton to 2, SonyCode.ShutterButton to 2, SonyCode.ShutterButton to 1, SonyCode.AutoFocusButton to 1), sim.buttonCalls.take(4))
            assertTrue(sim.pending.isEmpty())
            runBlocking { cam.close() }
        }
    }

    @Test fun filteredFilesAreStillDrainedFromCameraBuffer() {
        SimulatedSonyCamera().use { sim ->
            val rx = RecordingReceiver(keepKind = { it != MediaKind.RAW })
            val cam = connect(sim, rx)
            runBlocking { withTimeout(20_000) { cam.capture() } }
            assertTrue("camera buffer must be empty", sim.pending.isEmpty())
            assertEquals(2, sim.delivered.size)
            assertEquals(0, rx.files.first { it.req.kind == MediaKind.RAW }.bytes.size)
            assertTrue(rx.files.first { it.req.kind == MediaKind.PHOTO }.bytes.isNotEmpty())
            runBlocking { cam.close() }
        }
    }

    @Test fun liveViewYieldsJpegFrames() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim, RecordingReceiver())
            val f = runBlocking { withTimeout(10_000) { cam.liveView().first() } }
            assertArrayEquals(sim.liveJpeg, f.jpeg.copyOfRange(f.offset, f.offset + f.length))
            runBlocking { cam.close() }
        }
    }

    @Test fun movieRecordStartStop() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim, RecordingReceiver())
            runBlocking { cam.startRecording() }
            assertTrue(sim.recording); assertTrue(cam.status.value.recording)
            runBlocking { cam.stopRecording() }
            assertTrue(!sim.recording); assertTrue(!cam.status.value.recording)
            runBlocking { cam.close() }
        }
    }

    @Test fun worksWithProtocol300PropertyLayout() {
        SimulatedSonyCamera(twoEnumLists = true).use { sim ->
            val cam = connect(sim, RecordingReceiver())
            assertEquals("400", cam.properties.value.first { it.id == PropId.ISO }.valueLabel)
            runBlocking { cam.close() }
        }
    }

    @Test fun capabilitiesComeFromWhatTheCameraReports() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim, RecordingReceiver())
            val c = cam.capabilities.value
            // Reported by the simulated body (vendor control list / property table / operations).
            listOf(Capability.STILL_CAPTURE, Capability.HALF_PRESS, Capability.MOVIE_RECORD, Capability.LIVE_VIEW,
                Capability.DIRECT_TRANSFER_ORIGINAL, Capability.PROPERTY_CONTROL, Capability.BATTERY_INFO).forEach {
                assertTrue("$it expected", it in c)
            }
            // Not reported by the simulated body → not offered (previously hard-coded as available).
            listOf(Capability.CONTINUOUS_SHOOTING, Capability.TOUCH_AF, Capability.MANUAL_FOCUS_DRIVE).forEach {
                assertFalse("$it must not be assumed", it in c)
            }
            assertTrue(cam.capabilityEvidence.getValue(Capability.TOUCH_AF).contains("not reported"))
            assertFalse("PTP recording state is never claimed as camera-confirmed", cam.status.value.recordingConfirmed)
            runBlocking { cam.close() }
        }
    }

    @Test fun capturesAreMarkedOnlyCopyWhenCameraSavesToPhoneOnly() {
        SimulatedSonyCamera().use { sim ->
            val rx = RecordingReceiver()
            val cam = connect(sim, rx, dest = 0x0001)
            assertEquals(0x0001L, sim.saveDest)
            runBlocking { withTimeout(20_000) { cam.capture() } }
            assertEquals(2, rx.files.size)
            assertTrue(rx.files.all { it.req.onlyCopy })
            runBlocking { cam.close() }
        }
        SimulatedSonyCamera().use { sim ->
            val rx = RecordingReceiver()
            val cam = connect(sim, rx, dest = 0x0011)
            runBlocking { withTimeout(20_000) { cam.capture() } }
            assertTrue(rx.files.none { it.req.onlyCopy })
            runBlocking { cam.close() }
        }
    }

    @Test fun propertyPollIsSlowerInTheBackground() {
        fun polls(intervalMs: Long): Int = SimulatedSonyCamera().use { sim ->
            val cam = runBlocking {
                val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
                SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, RecordingReceiver(), scope, { 0x0011 }, pollIntervalMs = { intervalMs }).also { it.start() }
            }
            val before = sim.propertyPolls.get()
            Thread.sleep(5000)
            val n = sim.propertyPolls.get() - before
            runBlocking { cam.close() }
            n
        }
        val fg = polls(SonyPtpCamera.POLL_FOREGROUND_MS)
        val bg = polls(SonyPtpCamera.POLL_BACKGROUND_MS)
        assertTrue("foreground $fg vs background $bg polls in 5 s", bg * 2 < fg && bg >= 1)
    }
}
