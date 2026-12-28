package app.scai.core.transfer

import app.scai.forgetFileProviderPaths
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.settings.FormatFilter
import app.scai.settings.SettingsRepository
import app.scai.settings.StorageDestination
import app.scai.settings.TransferSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import java.io.File

/**
 * Runs the real transfer pipeline (TransferManager → MediaWriter → SQLite history) under
 * Robolectric, saving to SCAI's private library so files can be inspected byte-for-byte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TransferManagerTest {
    private lateinit var scope: CoroutineScope
    private lateinit var tm: TransferManager
    private lateinit var writer: MediaWriter
    private lateinit var settings: SettingsRepository
    private val cam = CameraIdentity("Sony", "ILCE-7M4", "3.00", "SER1")

    @Before fun setUp() {
        forgetFileProviderPaths()
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsRepository(ctx)
        settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE, formatFilter = FormatFilter.ALL) }
        writer = MediaWriter(ctx)
        writer.privateDir.listFiles()?.forEach { it.delete() }
        TransferDatabase(ctx).writableDatabase // two that open a file which is not there yet would both create it; the app has only one
        tm = TransferManager(settings, TransferDatabase(ctx), writer, scope)
    }

    @After fun tearDown() = scope.cancel()

    private fun send(name: String, bytes: ByteArray, expected: Long = bytes.size.toLong(), source: String = "ptp:$name", kind: MediaKind = MediaKind.fromName(name)): TransferRecord {
        val h = tm.open(IncomingFile(name, expected, kind, TransferOrigin.REMOTE_CAPTURE, cam, source))
        if (h.keep) h.output.write(bytes)
        h.complete(bytes.size.toLong())
        return tm.items.value.first { it.name == name && it.sourceId == source }
    }

    private fun waitFor(cond: () -> Boolean) { val end = System.currentTimeMillis() + 5000; while (!cond() && System.currentTimeMillis() < end) Thread.sleep(20) }

    @Test fun verifiedCaptureIsSavedByteForByte() {
        val jpeg = SimulatedSonyCamera.fakeJpeg(200_000)
        val r = send("DSC00001.JPG", jpeg)
        assertEquals(r.error, TransferState.SAVED, r.state)
        assertNotNull(r.sha256)
        val f = File(writer.privateDir, "DSC00001.JPG")
        assertTrue(f.exists())
        assertArrayEquals(jpeg, f.readBytes())
        assertFalse("no partial files left", writer.privateDir.listFiles()!!.any { it.name.endsWith(".part") })
    }

    @Test fun incompleteTransferIsNeverMarkedSaved() {
        val jpeg = SimulatedSonyCamera.fakeJpeg(100_000)
        val r = send("DSC00002.JPG", jpeg.copyOf(60_000), expected = 100_000)
        assertEquals(TransferState.FAILED, r.state)
        assertTrue(r.error!!.startsWith(TransferManager.INCOMPLETE))
        waitFor { writer.privateDir.listFiles()!!.isEmpty() }
        assertTrue(writer.privateDir.listFiles()!!.isEmpty())
    }

    /** The camera gave no exact size (4 GB or more), and the movie ends before its own structure does. */
    @Test fun movieThatEndsTooEarlyIsNeverMarkedSaved() {
        fun box(type: String, body: Int) = java.nio.ByteBuffer.allocate(8 + body).putInt(8 + body).put(type.toByteArray()).array()
        val movie = box("ftyp", 20) + box("mdat", 90_000) + box("moov", 700)
        val cut = send("C0010.MP4", movie.copyOf(80_000), expected = 0)
        assertEquals(TransferState.FAILED, cut.state); assertEquals(TransferManager.INCOMPLETE, cut.error)
        assertEquals("nothing is left behind", 0, writer.privateDir.listFiles()?.count { it.name.startsWith("C0010") } ?: 0)
        assertEquals(TransferState.SAVED, send("C0011.MP4", movie, expected = 0).state)
    }

    @Test fun truncatedJpegFailsFormatCheck() {
        val jpeg = SimulatedSonyCamera.fakeJpeg(50_000).copyOf(40_000)
        val r = send("DSC00003.JPG", jpeg) // size "matches" what the camera claimed, but EOI is missing
        assertEquals(TransferState.FAILED, r.state)
    }

    @Test fun identicalContentIsDetectedAsDuplicate() {
        val jpeg = SimulatedSonyCamera.fakeJpeg(80_000)
        assertEquals(TransferState.SAVED, send("DSC00010.JPG", jpeg).state)
        val dup = send("DSC00010_copy.JPG", jpeg, source = "other")
        assertEquals(TransferState.DUPLICATE, dup.state)
        assertEquals(1, writer.privateDir.listFiles()!!.size)
    }

    @Test fun sameCameraFileIsNotTransferredTwice() {
        val jpeg = SimulatedSonyCamera.fakeJpeg(80_000)
        assertEquals(TransferState.SAVED, send("DSC00020.JPG", jpeg, source = "card:DSC00020.JPG:1").state)
        val h = tm.open(IncomingFile("DSC00020.JPG", jpeg.size.toLong(), MediaKind.PHOTO, TransferOrigin.CARD_IMPORT, cam, "card:DSC00020.JPG:1"))
        assertFalse(h.keep)
    }

    @Test fun jpegOnlyFilterSkipsRawButStillAcceptsJpeg() {
        settings.updateTransfer { it.copy(formatFilter = FormatFilter.JPEG_ONLY) }
        val raw = tm.open(IncomingFile("DSC00030.ARW", 1000, MediaKind.RAW, TransferOrigin.REMOTE_CAPTURE, cam, "x"))
        assertFalse(raw.keep)
        assertEquals(TransferState.SAVED, send("DSC00030.JPG", SimulatedSonyCamera.fakeJpeg(30_000)).state)
        assertEquals(TransferState.SKIPPED, tm.items.value.first { it.name == "DSC00030.ARW" }.state)
    }

    @Test fun rawFilesAreSavedWithTiffSignature() {
        val arw = SimulatedSonyCamera.fakeArw(120_000)
        val r = send("DSC00040.ARW", arw)
        assertEquals(TransferState.SAVED, r.state)
        assertArrayEquals(arw, File(writer.privateDir, "DSC00040.ARW").readBytes())
    }

    // ---- B1: never discard the only copy of a capture -------------------------------------

    private fun sendOnlyCopy(name: String, bytes: ByteArray, origin: TransferOrigin = TransferOrigin.REMOTE_CAPTURE): TransferRecord {
        val h = tm.open(IncomingFile(name, bytes.size.toLong(), MediaKind.fromName(name), origin, cam, "ptp:$name", onlyCopy = true))
        assertTrue("a file the camera did not keep must be kept", h.keep)
        h.output.write(bytes)
        h.complete(bytes.size.toLong())
        return tm.items.value.first { it.name == name }
    }

    @Test fun onlyCopyRawIsKeptDespiteJpegOnlyFilter() {
        settings.updateTransfer { it.copy(formatFilter = FormatFilter.JPEG_ONLY) }
        val arw = SimulatedSonyCamera.fakeArw(90_000)
        val r = sendOnlyCopy("DSC00050.ARW", arw)
        assertEquals(r.error, TransferState.SAVED, r.state)
        assertTrue(r.error!!.contains("kept no copy"))
        assertArrayEquals(arw, File(writer.privateDir, "DSC00050.ARW").readBytes())
    }

    @Test fun onlyCopyIsKeptWhenAutoTransferIsOff() {
        settings.updateTransfer { it.copy(autoTransfer = false) }
        val r = sendOnlyCopy("DSC00051.JPG", SimulatedSonyCamera.fakeJpeg(40_000), TransferOrigin.AUTO_IMPORT)
        assertEquals(TransferState.SAVED, r.state)
    }

    @Test fun onlyCopyRawIsKeptAsOriginalInOptimizedPreviewMode() {
        settings.updateTransfer { it.copy(size = TransferSize.OPTIMIZED_PREVIEW) }
        val arw = SimulatedSonyCamera.fakeArw(60_000)
        val r = sendOnlyCopy("DSC00052.ARW", arw)
        assertEquals(TransferState.SAVED, r.state)
        assertFalse(r.preview)
        assertArrayEquals(arw, File(writer.privateDir, "DSC00052.ARW").readBytes())
    }

    @Test fun filteredFileWithCardCopyIsStillSkipped() {
        settings.updateTransfer { it.copy(formatFilter = FormatFilter.JPEG_ONLY) }
        val h = tm.open(IncomingFile("DSC00053.ARW", 1000, MediaKind.RAW, TransferOrigin.REMOTE_CAPTURE, cam, "y", onlyCopy = false))
        assertFalse(h.keep)
    }

    // ---- startup races (history load vs. a transfer that starts immediately) -----------------

    @Test fun startupCleanupOnlyFailsTransfersFromPreviousRuns() {
        val db = TransferDatabase(ApplicationProvider.getApplicationContext<Application>())
        fun rec(name: String, created: Long) = db.insert(TransferRecord(name = name, kind = MediaKind.PHOTO, origin = TransferOrigin.REMOTE_CAPTURE,
            cameraModel = "m", cameraSerial = "s", sourceId = name, expectedSize = 1, state = TransferState.RECEIVING, createdAt = created))
        val old = rec("OLD.JPG", 1_000)
        val current = rec("NOW.JPG", System.currentTimeMillis() + 60_000)
        db.failInterrupted(before = System.currentTimeMillis())
        val rows = db.recent(400).associateBy { it.id }
        assertEquals(TransferState.FAILED, rows.getValue(old.id).state)
        assertEquals(TransferState.RECEIVING, rows.getValue(current.id).state)
    }

    /** The clock that dates files is a little behind the clock of the app; a file being written at the start must survive. */
    @Test fun partialFilesOfThisRunAreNotCleanedUpAtTheStart() {
        val now = System.currentTimeMillis()
        val fresh = File(writer.privateDir, ".FRESH.JPG.part").apply { writeBytes(ByteArray(10)); setLastModified(now - 10) }
        val old = File(writer.privateDir, ".OLD.JPG.part").apply { writeBytes(ByteArray(10)); setLastModified(now - 60_000) }
        TransferManager(settings, TransferDatabase(ApplicationProvider.getApplicationContext<Application>()), writer, scope)
        val end = now + 5000
        while (old.exists() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertFalse("a file of an earlier run is removed", old.exists())
        assertTrue("a file of this run stays", fresh.exists())
    }

    @Test fun transferStartedDuringStartupIsNotOverwrittenByHistory() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        repeat(15) { i ->
            val manager = TransferManager(settings, TransferDatabase(ctx), writer, scope)
            val name = "RACE%03d.JPG".format(i)
            val size = 20_000 + i // unique content: identical bytes would (correctly) be a duplicate
            val h = manager.open(IncomingFile(name, size.toLong(), MediaKind.PHOTO, TransferOrigin.REMOTE_CAPTURE, cam, "ptp:$name"))
            h.output.write(SimulatedSonyCamera.fakeJpeg(size)); h.complete(size.toLong())
            fun state() = manager.items.value.first { it.name == name }.state
            val end = System.currentTimeMillis() + 5000 // saving takes longer on a busy computer
            while (state() != TransferState.SAVED && System.currentTimeMillis() < end) Thread.sleep(10)
            Thread.sleep(150) // let the history load finish
            assertEquals("iteration $i", TransferState.SAVED, state())
        }
    }
}
