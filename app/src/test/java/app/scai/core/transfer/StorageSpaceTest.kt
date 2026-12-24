package app.scai.core.transfer

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import app.scai.core.media.LocalMediaRepository
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.sony.SonyPtpCamera
import app.scai.settings.SettingsRepository
import app.scai.settings.StorageDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Phone storage running out (Phase 08). The free space is injected; the transfer pipeline,
 * private-library writer and (in the last test) the PTP capture path are SCAI's real code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StorageSpaceTest {
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var writer: MediaWriter
    @Volatile private var free: Long? = 10L * 1024 * 1024
    private lateinit var tm: TransferManager
    private val cam = CameraIdentity("Sony", "ILCE-7M4", "3.00", "SER1")

    @Before fun setUp() {
        runCatching {
            val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (f.get(null) as MutableMap<*, *>).clear()
        }
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsRepository(ctx)
        settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
        writer = MediaWriter(ctx)
        writer.privateDir.listFiles()?.forEach { it.delete() }
        tm = TransferManager(settings, TransferDatabase(ctx), writer, scope, freeSpace = { free })
    }

    @After fun tearDown() = scope.cancel()

    private fun open(name: String, size: Long, onlyCopy: Boolean) =
        tm.open(IncomingFile(name, size, MediaKind.fromName(name), TransferOrigin.REMOTE_CAPTURE, cam, "ptp:$name", onlyCopy = onlyCopy))

    @Test fun lowSpaceWithACardCopyIsNotSavedAndSaysWhere() {
        val h = open("DSC00001.JPG", 20_000_000, onlyCopy = false)
        assertFalse(h.keep)
        h.complete(0)
        val r = tm.items.value.first { it.name == "DSC00001.JPG" }
        assertEquals(TransferState.FAILED, r.state)
        assertTrue(r.error, r.error!!.startsWith(TransferManager.NOT_ENOUGH_STORAGE) && r.error!!.contains("camera card"))
        assertTrue(writer.privateDir.listFiles()!!.isEmpty())
    }

    @Test fun lowSpaceWithTheOnlyCopyRefusesToReadIt() {
        try { open("DSC00002.ARW", 25_000_000, onlyCopy = true); fail("must not accept the only copy without room") }
        catch (e: InsufficientStorageException) { assertTrue(e.message!!.contains("MB free")) }
        assertTrue("nothing recorded as saved", tm.items.value.none { it.state == TransferState.SAVED })
    }

    @Test fun enoughSpaceOrUnknownSpaceSavesNormally() {
        free = null // e.g. a chosen SAF folder: unknown, never blocks
        val jpeg = SimulatedSonyCamera.fakeJpeg(50_000)
        open("DSC00003.JPG", jpeg.size.toLong(), onlyCopy = true).apply { output.write(jpeg); complete(jpeg.size.toLong()) }
        free = 1L shl 40
        open("DSC00004.JPG", jpeg.size.toLong(), onlyCopy = true).apply { output.write(jpeg.copyOf().also { it[100] = 1 }); complete(jpeg.size.toLong()) }
        assertEquals(listOf(TransferState.SAVED, TransferState.SAVED),
            listOf("DSC00003.JPG", "DSC00004.JPG").map { n -> tm.items.value.first { it.name == n }.state })
    }

    /**
     * End to end: "phone only" capture with a full phone. The camera's object must stay in its
     * buffer (not read into nothing), and it is saved once there is room again.
     */
    @Test fun onlyCopyStaysInTheCameraBufferUntilThereIsRoom() = SimulatedSonyCamera().use { sim ->
        sim.saveDest = 0x0001
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "storage-test", port = sim.port)
        val camera = SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, tm, scope, { 0x0001 }, pollIntervalMs = { 300 })
        runBlocking { camera.start() }
        free = 1L * 1024 * 1024
        try { runBlocking { camera.capture() }; fail("capture must report the storage problem") }
        catch (e: InsufficientStorageException) { /* expected */ }
        assertEquals("both files still waiting in the camera", 2, sim.pending.size)
        assertTrue(sim.delivered.isEmpty())
        free = 1L shl 40
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end && writer.privateDir.listFiles()!!.count { !it.name.startsWith(".") } < 2) Thread.sleep(50)
        assertEquals(setOf("DSC00001.ARW", "DSC00001.JPG"), writer.privateDir.listFiles()!!.filter { !it.name.startsWith(".") }.map { it.name }.toSet())
        assertTrue(sim.pending.isEmpty())
        runBlocking { camera.close() }
    }

    @Test fun organiseByDateIsStoredAndUsesDateFolders() {
        settings.updateTransfer { it.copy(organizeByDate = true) }
        val reloaded = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        assertTrue(reloaded.current.transfer.organizeByDate)
        val millis = java.util.GregorianCalendar(2026, 11, 9, 23, 30).timeInMillis
        assertEquals("2026-12-09", MediaWriter.dateFolder(millis))
        assertTrue(LocalMediaRepository.DATE_DIR.matches(MediaWriter.dateFolder(millis)))
        assertFalse(LocalMediaRepository.DATE_DIR.matches("Raw"))
    }
}
