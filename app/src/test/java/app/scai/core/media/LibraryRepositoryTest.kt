package app.scai.core.media

import app.scai.forgetFileProviderPaths
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import app.scai.HostVideo
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import app.scai.core.frames.MovieLoader
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferDatabase
import app.scai.core.transfer.TransferRecord
import app.scai.core.transfer.TransferState
import app.scai.core.video.MovieCheck
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.security.MessageDigest

/**
 * Phase 12: the real LocalMediaRepository + TransferDatabase on SCAI's private library under
 * Robolectric. The JPEG files are made in the test with real EXIF tags; no camera is involved,
 * so these results say nothing about files from a real FX30 (NOT VERIFIED on hardware).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LibraryRepositoryTest {
    private lateinit var ctx: Application
    private lateinit var db: TransferDatabase
    private lateinit var repo: LocalMediaRepository
    private lateinit var dir: File

    @Before fun setUp() {
        forgetFileProviderPaths()
        ctx = ApplicationProvider.getApplicationContext()
        db = TransferDatabase(ctx)
        repo = LocalMediaRepository(ctx, SettingsRepository(ctx), db)
        dir = MediaWriter.privateDir(ctx)
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    @After fun tearDown() { db.close() }

    private fun jpeg(name: String, model: String = "ILCE-FX30"): File {
        val f = File(dir, name)
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 80, 40)) }
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(f).apply {
            setAttribute(ExifInterface.TAG_MAKE, "SONY")
            setAttribute(ExifInterface.TAG_MODEL, model)
            setAttribute(ExifInterface.TAG_LENS_MODEL, "E 16-55mm F2.8 G")
            setAttribute(ExifInterface.TAG_F_NUMBER, "2.8")
            setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.02")
            setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "800")
            setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "35/1")
            setAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, "-7/10")
            setAttribute(ExifInterface.TAG_WHITE_BALANCE, "1")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:01 10:20:30")
            saveAttributes()
        }
        return f
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes())

    private fun record(m: LocalMedia, model: String = "ILCE-FX30") = db.insert(TransferRecord(
        name = m.name, savedName = m.name, kind = MediaKind.PHOTO, origin = TransferOrigin.CARD_IMPORT, cameraModel = model,
        cameraSerial = "SER", sourceId = "card:${m.name}:0", expectedSize = m.size, bytes = m.size, state = TransferState.SAVED,
        destUri = m.key, destLabel = "SCAI private", sha256 = "ab".repeat(32)))

    @Test fun incompleteAndHiddenFilesAreNeverListed() = runBlocking {
        jpeg("DSC00001.JPG")
        File(dir, ".DSC00002.JPG.part").writeBytes(ByteArray(1000))
        File(dir, "notes.txt").writeText("x")
        repo.refresh(false)
        assertEquals(listOf("DSC00001.JPG"), repo.items.value.map { it.name })
    }

    @Test fun metadataIsLabelledByWhereItCameFrom() = runBlocking {
        jpeg("DSC00001.JPG")
        repo.refresh(false)
        val m = repo.items.value.single()
        record(m)
        repo.refresh(false)
        val withModel = repo.items.value.single()
        assertEquals("ILCE-FX30", withModel.cameraModel)
        val rows = repo.details(withModel).rows
        fun v(label: String, src: MetaSource) = rows.firstOrNull { it.label == label && it.source == src }?.value
        assertEquals("ILCE-FX30", v("Camera", MetaSource.FILE))
        assertEquals("E 16-55mm F2.8 G", v("Lens", MetaSource.FILE))
        assertEquals("f/2.8", v("Aperture", MetaSource.FILE))
        assertEquals("1/50", v("Shutter speed", MetaSource.FILE))
        assertEquals("800", v("ISO", MetaSource.FILE))
        assertEquals("35 mm", v("Focal length", MetaSource.FILE))
        assertEquals("-0.7 EV", v("Exposure compensation", MetaSource.FILE))
        assertEquals("Manual", v("White balance", MetaSource.FILE))
        assertEquals("DSC00001.JPG", v("File", MetaSource.ANDROID))
        assertTrue(v("Format", MetaSource.ANDROID)!!.startsWith("JPEG"))
        assertTrue(v("Received from", MetaSource.TRANSFER)!!.startsWith("ILCE-FX30"))
        // Nothing is guessed: no picture profile row (not in standard EXIF), no GPS row (not in the file).
        assertTrue(rows.none { it.label.contains("Picture profile", true) || it.label == "GPS" })
    }

    @Test fun renameKeepsBytesMetadataFavouritesAndTransferRecord() = runBlocking {
        val f = jpeg("DSC00001.JPG"); val before = sha(f)
        jpeg("Taken.JPG")
        repo.refresh(false)
        val m = repo.items.value.first { it.name == "DSC00001.JPG" }
        record(m)
        repo.setFavorite(listOf(m), true)

        assertTrue(repo.rename(m, "a/b") is RenameResult.Invalid)
        assertTrue(repo.rename(m, "Taken") is RenameResult.Invalid) // refuses to overwrite
        assertTrue(File(dir, "Taken.JPG").exists() && f.exists())

        val r = repo.rename(m, "Wedding 01") as RenameResult.Done
        assertEquals("Wedding 01.JPG", r.media.name)
        val renamed = File(dir, "Wedding 01.JPG")
        assertFalse(f.exists()); assertTrue(renamed.exists())
        assertArrayEquals(before, sha(renamed))
        assertEquals("ILCE-FX30", ExifInterface(renamed).getAttribute(ExifInterface.TAG_MODEL))
        assertTrue(r.media.key in repo.favorites.value); assertFalse(m.key in repo.favorites.value)
        assertNotNull(db.findByUri(r.media.key)); assertNull(db.findByUri(m.key))
        assertEquals("Wedding 01.JPG", db.findByUri(r.media.key)!!.savedName)
        repo.refresh(false)
        assertEquals("ILCE-FX30", repo.items.value.first { it.name == "Wedding 01.JPG" }.cameraModel)
        // The extension typed by the user is not doubled.
        val r2 = repo.rename(r.media, "Final.JPG") as RenameResult.Done
        assertEquals("Final.JPG", r2.media.name)
    }

    @Test fun deleteRemovesOnlyTheChosenPhoneFiles() = runBlocking {
        jpeg("A.JPG"); jpeg("B.JPG")
        repo.refresh(false)
        val a = repo.items.value.first { it.name == "A.JPG" }
        repo.setFavorite(listOf(a), true)
        repo.delete(listOf(a)).let { assertEquals(0, it.failed); assertNull(it.question) }
        assertFalse(File(dir, "A.JPG").exists()); assertTrue(File(dir, "B.JPG").exists())
        assertFalse(a.key in db.favorites())
        assertEquals(listOf("B.JPG"), repo.items.value.map { it.name })
    }

    /** What an FX30 records in 4:2:2 and 10 bits: an emulated phone made green and red stripes of it. */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun smallPicturesOfUnusualVideosAreTheVideosOwn() = runBlocking {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        val f = File(dir, "C0001.MOV").apply { writeBytes(LibraryRepositoryTest::class.java.getResource("/video/intra422.mov")!!.readBytes()) }; repo.refresh(false)
        val m = repo.items.value.single(); assertEquals(MediaKind.VIDEO, m.kind); val should = MovieLoader(ctx).open(Uri.fromFile(f), f.name).small
        for (b in listOf(repo.thumbnail(m), repo.poster(m), repo.thumbnail(m.uri.buildUpon().fragment("again").build(), MediaKind.VIDEO))) { val off = MovieCheck.difference(should, b!!); println("${b.width} × ${b.height}: $off"); assertTrue("$off", off < 8) }
    }

    /** Seen in emulators with Android 13, 14 and 15: their reader refuses ten bits (what an FX30 records in HEVC), and the tile stayed without a picture. */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aVideoThatAndroidsReaderRefusesHasItsPictureAllTheSame() = runBlocking {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        for (n in listOf("hlg.mp4", "plain.mp4")) {
            val f = File(dir, n).apply { writeBytes(LibraryRepositoryTest::class.java.getResource("/video/$n")!!.readBytes()) }; repo.refresh(false)
            val m = repo.items.value.single { it.name == n }; val should = MovieLoader(ctx).open(Uri.fromFile(f), n).small
            for (b in listOf(repo.thumbnail(m), repo.poster(m), repo.thumbnail(m.uri.buildUpon().fragment("again").build(), MediaKind.VIDEO))) { val off = MovieCheck.difference(should, b!!); println("$n ${b.width} × ${b.height}: $off"); assertTrue("$n: $off", off < 8) }
            assertTrue(f.delete())
        }
    }

    /** Seen in an emulator: Android's reader gave up on the frame of a private video, and its tile stayed without a picture. */
    @Test fun aFrameThatAndroidFindsLateIsShownAllTheSame() = runBlocking {
        val f = File(dir, "C0001.MP4").apply { writeBytes(ByteArray(2000)) }
        repo.refresh(false)
        val m = repo.items.value.single(); val late = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888)
        val picture = async { repo.thumbnail(m, 320) }
        delay(200); assertTrue("the first answer was: nothing", picture.isActive)
        ShadowMediaMetadataRetriever.addScaledFrame(DataSource.toDataSource(ctx, m.uri), -1, 320, 320, late)
        assertSame(late, withTimeout(5000) { picture.await() })
        assertSame("kept for the next time", late, repo.cachedThumb(m.key))
        assertTrue(f.exists())
    }

    @Test fun clearCacheNeverTouchesMediaOrRunningTransfers() = runBlocking {
        val photo = jpeg("Keep.JPG")
        val transferDir = File(ctx.cacheDir, "transfer").apply { mkdirs() }
        val partial = File(transferDir, "123.tmp").apply { writeBytes(ByteArray(50_000)) }
        val junk = File(ctx.cacheDir, "thumbs/x.bin").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(20_000)) }
        val junk2 = File(ctx.cacheDir, "lut-preview.png").apply { writeBytes(ByteArray(5_000)) }
        repo.refresh(false)
        repo.thumbnail(repo.items.value.single())

        val report = repo.storageReport()
        assertEquals(1, report.libraryCount)
        assertEquals(photo.length(), report.libraryBytes)
        assertEquals(50_000L, report.transferTempBytes)
        assertTrue(report.cacheBytes >= 25_000)
        assertTrue(report.thumbnailMemoryMaxBytes <= 48L * 1024 * 1024)
        assertEquals("JPEG", report.byFormat.single().first)

        val freed = repo.clearCaches()
        assertTrue(freed >= 25_000)
        assertFalse(junk.exists()); assertFalse(junk2.exists())
        assertTrue(partial.exists()); assertTrue(photo.exists())
        assertEquals(0L, repo.storageReport().thumbnailMemoryBytes)
        repo.refresh(false)
        assertEquals(listOf("Keep.JPG"), repo.items.value.map { it.name })
    }

    @Test fun lowSpaceThreshold() {
        fun r(free: Long) = StorageReport(free, 100L shl 30, 0, 0, emptyList(), emptyList(), 0, 0, 0, 0)
        assertTrue(r(500L shl 20).lowSpace)
        assertFalse(r(2L shl 30).lowSpace)
        assertFalse(r(-1).lowSpace) // unknown is not reported as low
    }
}
