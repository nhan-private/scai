package app.scai.core.transfer

import app.scai.forgetFileProviderPaths
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * STEP 7: captured photos end up as verified files in Android storage, survive an app restart,
 * honour the Auto Transfer settings, are never lost when the chosen destination fails, and
 * interrupted transfers recover. Real TransferManager + MediaWriter + SQLite under Robolectric,
 * saving to SCAI's private library (MediaStore/Gallery needs a device: see docs/MEDIA.md).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MediaPersistenceTest {
    private lateinit var scope: CoroutineScope
    private lateinit var ctx: Application
    private lateinit var settings: SettingsRepository
    private lateinit var writer: MediaWriter
    private val cam = CameraIdentity("Sony", "ILCE-FX30", "1.00", "FX30SER")

    @Before fun setUp() {
        forgetFileProviderPaths()
        ctx = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsRepository(ctx)
        settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE, autoTransfer = true, overUsb = true, overWifi = true) }
        writer = MediaWriter(ctx)
        writer.privateDir.listFiles()?.forEach { it.delete() }
        TransferDatabase(ctx).writableDatabase // as in TransferManagerTest
    }

    @After fun tearDown() = scope.cancel()

    private fun manager() = TransferManager(settings, TransferDatabase(ctx), writer, scope)

    private fun waitFor(ms: Long = 8000, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(25) }
        return cond()
    }

    private fun send(tm: TransferManager, name: String, bytes: ByteArray, link: ConnectionKind? = null, onlyCopy: Boolean = false): TransferRecord {
        val h = tm.open(IncomingFile(name, bytes.size.toLong(), MediaKind.fromName(name), TransferOrigin.REMOTE_CAPTURE, cam, "ptp:$name",
            onlyCopy = onlyCopy, connection = link))
        if (h.keep) h.output.write(bytes)
        h.complete(bytes.size.toLong())
        return tm.items.value.first { it.sourceId == "ptp:$name" }
    }

    // ------------------------------------------------------------------ end to end

    @Test fun capturedPhotosAreSavedToThePhoneAndSurviveAnAppRestart() {
        val tm = manager()
        SimulatedSonyCamera().use { sim ->
            val camera = runBlocking {
                val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "SCAI test", port = sim.port)
                SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, tm, scope, { 0x0011 }).also { it.start() }
            }
            runBlocking { withTimeout(30_000) { camera.capture() } }
            assertEquals(2, sim.delivered.size)
            for (f in sim.delivered) {
                val saved = File(writer.privateDir, f.name)
                assertTrue("${f.name} saved", saved.exists())
                assertArrayEquals("${f.name} byte-for-byte", f.bytes, saved.readBytes())
            }
            runBlocking { camera.close() }
        }
        assertFalse("nothing left only in temporary storage", File(ctx.cacheDir, "transfer").listFiles().orEmpty().isNotEmpty() ||
            writer.privateDir.listFiles()!!.any { it.name.endsWith(".part") })
        // "Restart": a new manager over the same database and storage.
        val after = manager()
        assertTrue(waitFor { after.items.value.count { it.state == TransferState.SAVED } >= 2 })
        after.items.value.filter { it.state == TransferState.SAVED }.forEach { assertTrue("${it.name} still exists", writer.exists(it.destUri)) }
    }

    // ------------------------------------------------------------------ Auto Transfer settings

    @Test fun autoTransferOffSkipsCapturesButNeverDropsTheOnlyCopy() {
        settings.updateTransfer { it.copy(autoTransfer = false) }
        val tm = manager()
        val notices = CopyOnWriteArrayList<String>()
        scope.launch { tm.notices.collect { notices += it } }
        Thread.sleep(100)
        val skipped = send(tm, "DSC01001.JPG", SimulatedSonyCamera.fakeJpeg(30_000))
        assertEquals(TransferState.SKIPPED, skipped.state)
        assertFalse(File(writer.privateDir, "DSC01001.JPG").exists())
        assertTrue("the user is told", waitFor(2000) { notices.any { it.contains("Saving right after shooting is off") } })
        val kept = send(tm, "DSC01002.JPG", SimulatedSonyCamera.fakeJpeg(30_001), onlyCopy = true)
        assertEquals(TransferState.SAVED, kept.state)
    }

    @Test fun autoTransferCanBeLimitedToOneLink() {
        settings.updateTransfer { it.copy(overUsb = false, overWifi = true) }
        val tm = manager()
        assertEquals(TransferState.SKIPPED, send(tm, "USB.JPG", SimulatedSonyCamera.fakeJpeg(20_000), ConnectionKind.USB_PTP_REMOTE).state)
        assertEquals(TransferState.SAVED, send(tm, "WIFI.JPG", SimulatedSonyCamera.fakeJpeg(20_001), ConnectionKind.WIFI_PTP_IP).state)
    }

    // ------------------------------------------------------------------ storage failure

    @Test fun aFailingDestinationFallsBackToTheScaiLibraryInsteadOfLosingThePhoto() {
        settings.updateTransfer { it.copy(destination = StorageDestination.FOLDER,
            folderUri = "content://com.android.externalstorage.documents/tree/primary%3ARevoked", folderLabel = "Revoked") }
        val tm = manager()
        val jpeg = SimulatedSonyCamera.fakeJpeg(50_000)
        val r = send(tm, "DSC01100.JPG", jpeg)
        assertEquals(r.error, TransferState.SAVED, r.state)
        assertTrue(r.error!!.contains("the file was kept in SCAI"))
        assertArrayEquals(jpeg, File(writer.privateDir, "DSC01100.JPG").readBytes())
    }

    // ------------------------------------------------------------------ interrupted transfers

    @Test fun partialFilesFromAKilledRunAreRemovedOnStartup() {
        val old = System.currentTimeMillis() - 60_000
        val part = File(writer.privateDir, ".DSC09999.JPG.part").apply { writeBytes(ByteArray(10)); setLastModified(old) }
        val temp = File(File(ctx.cacheDir, "transfer").apply { mkdirs() }, "123_DSC09998.JPG").apply { writeBytes(ByteArray(10)); setLastModified(old) }
        val published = File(writer.privateDir, "KEEP.JPG").apply { writeBytes(SimulatedSonyCamera.fakeJpeg(1000)); setLastModified(old) }
        manager()
        assertTrue(waitFor { !part.exists() && !temp.exists() })
        assertTrue("published files are never touched", published.exists())
    }

    /** TEST DOUBLE: a camera card (MTP-like) that can list and stream files. */
    private class CardSession(val files: Map<RemoteMediaItem, ByteArray>, private val failMidway: (() -> Unit)? = null) : CameraSession {
        override val kind = ConnectionKind.USB_MTP
        override val identity = CameraIdentity("Sony", "ILCE-FX30", "1.00", "FX30SER")
        override val capabilities = MutableStateFlow(setOf(Capability.CONTENT_BROWSE, Capability.CONTENT_TRANSFER))
        override val status = MutableStateFlow(CameraStatus())
        override val properties = MutableStateFlow<List<CameraProp>>(emptyList())
        override val events = MutableSharedFlow<SessionEvent>()
        override fun liveView(): Flow<LiveFrame> = emptyFlow()
        override suspend fun listMedia() = files.keys.toList()
        override suspend fun download(item: RemoteMediaItem, out: OutputStream, onProgress: (Long, Long) -> Unit): Long {
            val b = files.getValue(item)
            if (failMidway != null) { out.write(b, 0, b.size / 2); failMidway.invoke(); throw IOException("USB link lost") }
            out.write(b); onProgress(b.size.toLong(), b.size.toLong()); return b.size.toLong()
        }
        override suspend fun setProperty(id: PropId, code: String, key: String) {}
        override suspend fun stepProperty(id: PropId, code: String, delta: Int) {}
        override suspend fun halfPress(pressed: Boolean) {}
        override suspend fun capture() {}
        override suspend fun startRecording() {}
        override suspend fun stopRecording() {}
        override suspend fun touchFocus(x: Float, y: Float) {}
        override suspend fun driveFocus(step: Int) {}
        override suspend fun close() {}
    }

    private val item = RemoteMediaItem("42", "C0001.MP4", 0, 1_764_500_000_000, MediaKind.VIDEO)
    private fun mp4(size: Int) = ByteArray(size).also { it[4] = 'f'.code.toByte(); it[5] = 't'.code.toByte(); it[6] = 'y'.code.toByte(); it[7] = 'p'.code.toByte() }

    @Test fun aCardImportCutByADisconnectResumesWhenTheCameraReconnects() {
        val bytes = mp4(300_000)
        val file = item.copy(size = bytes.size.toLong())
        val tm = manager()
        lateinit var first: CardSession
        first = CardSession(mapOf(file to bytes)) { tm.session = null } // the link drops mid-transfer
        tm.session = first
        assertEquals(1, tm.enqueue(listOf(file), TransferOrigin.CARD_IMPORT))
        assertTrue(waitFor { tm.items.value.firstOrNull { it.name == "C0001.MP4" }?.error == TransferManager.DISCONNECTED })
        assertFalse(File(writer.privateDir, "C0001.MP4").exists())
        tm.session = CardSession(mapOf(file to bytes)) // reconnect (new session, same camera)
        assertTrue(waitFor { tm.items.value.first { it.name == "C0001.MP4" }.state == TransferState.SAVED })
        assertArrayEquals(bytes, File(writer.privateDir, "C0001.MP4").readBytes())
    }

    /** When not a byte is left on the phone, SCAI's own list cannot be written either: copying goes on, and nothing closes the app. */
    @Test fun aListThatCannotBeWrittenStopsNothing() {
        val list = TransferDatabase(ctx)
        list.insert(TransferRecord(name = "OLD.JPG", kind = MediaKind.PHOTO, origin = TransferOrigin.CARD_IMPORT,
            cameraModel = cam.model, cameraSerial = cam.serial, sourceId = "old", expectedSize = 10, state = TransferState.SAVED))
        list.writableDatabase.execSQL("PRAGMA query_only=1")
        val tm = TransferManager(settings, list, writer, scope)
        val a = send(tm, "DSC00031.JPG", SimulatedSonyCamera.fakeJpeg(50_000)); val b = send(tm, "DSC00032.JPG", SimulatedSonyCamera.fakeJpeg(60_000))
        assertEquals(listOf(TransferState.SAVED, TransferState.SAVED), listOf(a.state, b.state))
        assertTrue("an entry for each", a.id != b.id)
        val bytes = mp4(100_000); val file = item.copy(size = bytes.size.toLong())
        tm.session = CardSession(mapOf(file to bytes))
        assertEquals(1, tm.enqueue(listOf(file), TransferOrigin.CARD_IMPORT))
        assertTrue("files from the card are still copied", waitFor { tm.items.value.firstOrNull { it.name == file.name }?.state == TransferState.SAVED })
        tm.remove(b.id); assertEquals(listOf(file.name, a.name), tm.items.value.map { it.name })
        tm.clearFinished(); assertTrue(tm.items.value.isEmpty())
    }

    @Test fun aCardImportInterruptedByClosingTheAppResumesAfterRestart() {
        val bytes = mp4(200_000)
        val file = item.copy(name = "C0002.MP4", size = bytes.size.toLong())
        // The previous run was killed while receiving this file.
        TransferDatabase(ctx).insert(TransferRecord(name = file.name, kind = MediaKind.VIDEO, origin = TransferOrigin.CARD_IMPORT,
            cameraModel = cam.model, cameraSerial = cam.serial, sourceId = TransferManager.cardSourceId(file), expectedSize = file.size,
            bytes = 90_000, state = TransferState.RECEIVING, retryable = true, createdAt = System.currentTimeMillis() - 60_000))
        val tm = manager()
        assertTrue(waitFor { tm.items.value.firstOrNull { it.name == file.name }?.error == TransferManager.INTERRUPTED })
        tm.session = CardSession(mapOf(file to bytes))
        assertTrue(waitFor { tm.items.value.first { it.name == file.name }.state == TransferState.SAVED })
        assertArrayEquals(bytes, File(writer.privateDir, file.name).readBytes())
        assertEquals("resumed into the same history entry", 1, tm.items.value.count { it.name == file.name })
    }
}
