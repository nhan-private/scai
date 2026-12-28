package app.scai.core.frames

import android.app.Application
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import app.scai.RealImageDecoder
import app.scai.RealRegionDecoder
import app.scai.core.error.ErrorReporter
import app.scai.core.error.UserFacingException
import app.scai.core.media.RawPicture
import app.scai.core.transfer.MediaWriter
import app.scai.domain.FrameSaving
import app.scai.domain.FrameStore
import app.scai.domain.FramesController
import app.scai.forgetFileProviderPaths
import app.scai.settings.SettingsRepository
import app.scai.settings.StorageDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/** From a photo to a framed file, the pictures of cameras and lenses, and what SCAI remembers about frames. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, shadows = [RealImageDecoder::class, RealRegionDecoder::class])
class FrameFilesTest {
    private lateinit var ctx: Application
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private lateinit var writer: MediaWriter
    private lateinit var dir: File

    @Before fun setUp() {
        forgetFileProviderPaths()
        ctx = ApplicationProvider.getApplicationContext(); scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = SettingsRepository(ctx); settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
        writer = MediaWriter(ctx); writer.privateDir.listFiles()?.forEach { it.delete() }
        dir = File(ctx.cacheDir, "photos").apply { deleteRecursively(); mkdirs() }; File(ctx.filesDir, "frames").deleteRecursively()
    }
    @After fun tearDown() = scope.cancel()

    private fun jpeg(b: Bitmap, q: Int = 95) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
    /** Four colours: red and green above, blue and yellow below. */
    private fun quarters(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW).forEachIndexed { i, col -> val x = (i % 2) * w / 2f; val y = (i / 2) * h / 2f; c.drawRect(x, y, x + w / 2f, y + h / 2f, Paint().apply { color = col }) }
    }
    private fun photo(name: String, w: Int = 1500, h: Int = 1000, turn: Int = ExifInterface.ORIENTATION_NORMAL, details: Boolean = true) = File(dir, name).apply {
        writeBytes(jpeg(quarters(w, h)))
        if (details) ExifInterface(this).run {
            setAttribute(ExifInterface.TAG_MAKE, "SONY"); setAttribute(ExifInterface.TAG_MODEL, "ILME-FX30"); setAttribute(ExifInterface.TAG_LENS_MODEL, "E 11mm F1.8")
            setAttribute(ExifInterface.TAG_F_NUMBER, "2.8"); setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.004"); setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "800"); setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "11/1")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:26 17:30:00"); setAttribute(ExifInterface.TAG_ORIENTATION, "$turn"); setLatLong(21.03, 105.85); saveAttributes()
        }
    }
    private fun controller(pictures: GearPictures = GearPictures(ctx), store: FrameStore = FrameStore(File(ctx.filesDir, "frames/frames.json"))) = FramesController(ctx, settings, writer, ErrorReporter(), scope, store, pictures)
    private fun waitFor(what: String, ms: Long = 20_000, f: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!f()) { if (System.currentTimeMillis() > end) fail("waited for: $what"); Thread.sleep(20) } }
    private fun near(expected: Int, b: Bitmap, x: Float, y: Float, what: String) {
        val p = b.getPixel((x * b.width).toInt(), (y * b.height).toInt())
        assertTrue("$what: ${Integer.toHexString(p)} instead of ${Integer.toHexString(expected)}", listOf(16, 8, 0).all { abs((p shr it and 255) - (expected shr it and 255)) < 40 })
    }

    @Test fun aSavedFrameKeepsTheSizeAndTheDetailsButNotThePlace() {
        val f = photo("DSC01234.JPG"); val before = f.readBytes()
        val c = controller(); val loaded = c.loader.open(Uri.fromFile(f))
        assertEquals("DSC01234.JPG", loaded.name); assertEquals("FX30", loaded.info.body?.label?.substringAfterLast(' ')); assertEquals("1/250", loaded.info.exposureText); assertNotNull(loaded.info.latitude)
        val s = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }.save(loaded, FrameTemplates["bar_two_lines"].style(), room = 50_000_000)
        assertFalse(s.smaller); assertEquals("DSC01234_SCAI.jpg", s.name)
        val out = File(writer.privateDir, s.name); val b = BitmapFactory.decodeFile(out.path)
        assertEquals("the photo keeps its own width", 1500, b.width); assertTrue(b.height > 1000)
        near(Color.RED, b, .2f, .15f, "top left"); near(Color.GREEN, b, .8f, .15f, "top right"); near(Color.BLUE, b, .2f, .6f, "bottom left")
        val e = ExifInterface(out)
        assertEquals("ILME-FX30", e.getAttribute(ExifInterface.TAG_MODEL)); assertEquals("E 11mm F1.8", e.getAttribute(ExifInterface.TAG_LENS_MODEL)); assertEquals("2026:12:26 17:30:00", e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertNull("no place", e.latLong); assertNull(e.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertArrayEquals("the photo was only read", before, f.readBytes())
        assertTrue("no temporary files stay", ctx.cacheDir.listFiles().orEmpty().none { it.name.startsWith("frame") })
    }

    @Test fun aPhotoHeldUprightComesOutUpright() {
        // Stored lying down, to be shown a quarter turn clockwise: red then lies at the top right.
        val f = photo("DSC1.JPG", turn = ExifInterface.ORIENTATION_ROTATE_90); val c = controller()
        val p = c.loader.open(Uri.fromFile(f)); assertEquals(1000 to 1500, p.width to p.height)
        val s = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }.save(p, FrameTemplates["bar_one_line"].style(), 50_000_000)
        val out = File(writer.privateDir, s.name); val b = BitmapFactory.decodeFile(out.path)
        assertEquals(1000, b.width)
        near(Color.BLUE, b, .2f, .15f, "top left"); near(Color.RED, b, .8f, .15f, "top right"); near(Color.YELLOW, b, .2f, .7f, "bottom left")
        assertEquals("not turned again by the viewer", ExifInterface.ORIENTATION_NORMAL, ExifInterface(out).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
    }

    @Test fun littleMemoryGivesASmallerPictureAndSaysSo() {
        val c = controller(); val p = c.loader.open(Uri.fromFile(photo("DSC2.JPG")))
        val s = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }.save(p, FrameTemplates["bar_two_lines"].style(), room = 400_000)
        assertTrue(s.smaller); assertTrue("${s.width} × ${s.height}", s.width * s.height in 300_000..410_000)
    }

    /** A photo must not become softer because a frame lies around it. Noise shows the smallest shift; it is dark, so that no letters on it need a shade. */
    @Test fun inFullSizeEveryPixelStaysWhatItIs() {
        val random = java.util.Random(5); val noise = IntArray(1203 * 801) { Color.rgb(random.nextInt(100), random.nextInt(100), random.nextInt(100)) }; val c = controller()
        val picture = Bitmap.createBitmap(noise, 1203, 801, Bitmap.Config.ARGB_8888); val lying = File(dir, "lying.png").apply { outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        assertEquals("", softened(c, c.loader.open(Uri.fromFile(lying))) { x, y -> noise[y * 1203 + x] })
        // Stored lying down, to be shown a quarter turn clockwise.
        val turned = File(dir, "upright.jpg").apply { writeBytes(jpeg(picture, 100)) }; val stored = BitmapFactory.decodeFile(turned.path); ExifInterface(turned).run { setAttribute(ExifInterface.TAG_ORIENTATION, "${ExifInterface.ORIENTATION_ROTATE_90}"); saveAttributes() }
        val upright = c.loader.open(Uri.fromFile(turned)); assertEquals(801 to 1203, upright.width to upright.height)
        assertEquals("", softened(c, upright) { x, y -> stored.getPixel(y, 800 - x) })
    }
    /** The frames in which pixels in the middle of the photo are not those of the [original]. */
    private fun softened(c: FramesController, p: FramePhoto, original: (Int, Int) -> Int): String {
        val w = p.width; val h = p.height; val x = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }; val full = Kit.unit(w, h)
        return FrameTemplates.all.mapNotNull { t ->
            val sheet = c.renderer.compose(p, t.style()); val fit = Fit.of(sheet, full); val b = x.draw(p, t.style(), sheet, full); val at = sheet.photo ?: return@mapNotNull "${t.id}: the photo has no place"
            val left = (at.left * full + fit.dx).roundToInt(); val top = (at.top * full + fit.dy).roundToInt()
            // The part that a frame leaves of the photo, and how much it cuts off on the left and above.
            val cw = (at.width() * full).roundToInt(); val ch = (at.height() * full).roundToInt(); val cx = (w - cw) / 2; val cy = (h - ch) / 2
            // The middle of that part, away from letters, glass and round corners.
            val other = (0 until 200).count { n -> val px = cw * 3 / 10 + cw * n / 801; val py = ch * 3 / 10 + ch * n / 801; b.getPixel(left + px, top + py) != original(cx + px, cy + py) }
            b.recycle(); if (other == 0) null else "${t.id}: $other of 200 pixels changed"
        }.joinToString("\n")
    }

    @Test fun everyFrameCanBeSaved() {
        val c = controller(); val p = c.loader.open(Uri.fromFile(photo("DSC3.JPG", 600, 400))); val x = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }
        FrameTemplates.all.forEach { t -> val s = x.save(p, t.style(), 700_000); assertTrue(t.id, s.width > 100 && s.height > 100) }
        assertEquals("a name is never used twice", FrameTemplates.all.size, writer.privateDir.listFiles().orEmpty().count { it.name.endsWith(".jpg") })
    }

    @Test fun aDamagedFileIsReportedInPlainWords() {
        val f = File(dir, "broken.jpg").apply { writeBytes(ByteArray(5000) { it.toByte() }) }
        try { controller().loader.open(Uri.fromFile(f)); fail() } catch (e: UserFacingException) { assertEquals(PhotoLoader.UNREADABLE, e.message) }
    }

    @Test fun theLargestJpegInARawFileIsUsed() {
        val small = jpeg(quarters(160, 120)); val large = jpeg(quarters(900, 600))
        val f = File(dir, "DSC9.ARW")
        // A TIFF header, IFD0 with the small picture and a pointer to a second directory with the large one.
        val b = ByteBuffer.allocate(400 + small.size + large.size).order(ByteOrder.LITTLE_ENDIAN)
        fun entry(tag: Int, type: Int, count: Int, value: Int) { b.putShort(tag.toShort()).putShort(type.toShort()).putInt(count).putInt(value) }
        b.put("II".toByteArray()).putShort(42).putInt(8)
        b.putShort(4); entry(0x0112, 3, 1, 1); entry(0x014A, 4, 1, 100); entry(0x0201, 4, 1, 400); entry(0x0202, 4, 1, small.size); b.putInt(0)
        b.position(100); b.putShort(2); entry(0x0201, 4, 1, 400 + small.size); entry(0x0202, 4, 1, large.size); b.putInt(0)
        b.position(400); b.put(small); b.put(large); f.writeBytes(b.array())
        assertArrayEquals(large, RandomAccessFile(f, "r").use { RawPicture.largest(it.channel) })
        val c = controller(); val p = c.loader.open(Uri.fromFile(f)); assertEquals(900 to 600, p.width to p.height)
        val s = FrameExporter(ctx, c.loader, c.renderer, writer) { settings.current.transfer }.save(p, FrameTemplates["bar_two_lines"].style(), 50_000_000)
        assertEquals("DSC9_SCAI.jpg", s.name); near(Color.RED, BitmapFactory.decodeFile(File(writer.privateDir, s.name).path), .2f, .15f, "from the RAW file")
        // Nothing to find: no crash.
        f.writeBytes(ByteArray(64)); assertNull(RandomAccessFile(f, "r").use { RawPicture.largest(it.channel) })
    }

    // ------------------------------------------------------------------ pictures of cameras and lenses

    private fun shopPicture() = jpeg(Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).also { b -> val c = Canvas(b); c.drawColor(Color.WHITE); c.drawRect(40f, 60f, 330f, 340f, Paint().apply { color = 0xFF222222.toInt() }); c.drawRect(400f, 120f, 560f, 300f, Paint().apply { color = 0xFF7A1F2B.toInt() }) })

    @Test fun picturesComeOnceAndStayOnThePhone() = runBlocking {
        val asked = ArrayList<String>(); val fx30 = GearDatabase.body("ILME-FX30")!!; val lens = GearDatabase.lens("SEL50F18")!!
        val g = GearPictures(ctx, { u, _ -> asked += "$u"; Reply(u, if ("SEL50F18" in "$u") 404 else 200, "image/jpeg", shopPicture()) })
        assertEquals(GearPicture.Unknown, g.state(fx30)); assertNull(g.of(fx30)); assertTrue("nothing is fetched before somebody asks", asked.isEmpty())
        g.fetch(fx30); g.fetch(fx30)
        assertEquals(listOf("https://www.sony.jp/products/picture/ILME-FX30.jpg"), asked)
        assertEquals("camera and the thing beside it", GearPicture.Ready(2), g.state(fx30))
        val b = g.of(fx30)!!; assertTrue("cut out: ${b.width} × ${b.height}", b.width in 285..300 && b.height in 275..290); assertEquals(255, Color.alpha(b.getPixel(b.width / 2, b.height / 2)))
        g.choose(fx30, "1"); assertTrue(g.of(fx30)!!.width in 155..170)
        g.fetch(lens); assertEquals(GearPicture.None, g.state(lens))
        // The next start finds the picture and the choice.
        val next = GearPictures(ctx, { _, _ -> throw IOException("offline") })
        assertEquals(GearPicture.Ready(2), next.state(fx30)); assertTrue(next.of(fx30)!!.width in 155..170)
        next.forgetFetched(); assertEquals(GearPicture.Unknown, next.state(fx30)); assertNull(next.part(fx30, 0))
    }

    @Test fun withoutInternetSonyIsAskedAgainOnlyOnRequest() = runBlocking {
        var calls = 0; var page = false; var works = false; val fx3 = GearDatabase.body("ILME-FX3")!!
        val g = GearPictures(ctx, { u, _ -> calls++; if (works) Reply(u, 200, "image/jpeg", shopPicture()) else if (page) Reply(u, 200, "text/html", "sign in".toByteArray()) else throw IOException("offline") })
        g.fetch(fx3); assertTrue(g.state(fx3) is GearPicture.Failed); val first = calls; assertTrue("both servers were tried", first >= 2)
        g.fetch(fx3); assertEquals("no new try right away", first, calls)
        page = true; g.fetch(fx3, again = true); assertTrue("the sign-in page of a public network is no picture", g.state(fx3) is GearPicture.Failed)
        works = true; g.fetch(fx3, again = true); assertTrue(g.state(fx3) is GearPicture.Ready)
    }

    @Test fun theSecondServerStepsInForTheFirst() = runBlocking {
        val asked = ArrayList<String>(); val fx30 = GearDatabase.body("ILME-FX30")!!; val a7 = GearDatabase.body("ILCE-7M4")!!
        val g = GearPictures(ctx, { u, _ -> asked += u.host; when { asked.size == 1 -> Reply(u, 404, "text/html", ByteArray(0)); asked.size == 3 -> throw IOException("reset"); else -> Reply(u, 200, "image/jpeg", shopPicture()) } })
        g.fetch(fx30); assertTrue(g.state(fx30) is GearPicture.Ready); assertEquals(listOf("www.sony.jp", "sony.scene7.com"), asked)
        asked += "x"; asked.removeAt(2); g.fetch(a7); assertTrue(g.state(a7) is GearPicture.Ready); assertEquals("the large picture first", listOf("sony.scene7.com", "www.sony.jp"), asked.drop(2))
    }

    @Test fun theBackOfACameraComesWithItsDisplay() = runBlocking {
        val asked = ArrayList<String>(); val fx30 = GearDatabase.body("ILME-FX30")!!; val old = GearDatabase.body("ILCE-7M4")!!
        val g = GearPictures(ctx, { u, _ -> asked += u.path; Reply(u, 200, "image/jpeg", shopPicture()) })
        g.fetch(fx30); assertNull(g.back(fx30)); val before = g.stamp(fx30, null); val other = g.stamp(old, null)
        g.fetch(fx30, back = true); assertEquals("the picture from the front is not loaded twice", 2, asked.size)
        val b = g.back(fx30)!!; assertTrue(b.screen.width() > 0f && b.screen.height() > 0f)
        assertTrue("frames with this camera are drawn again", g.stamp(fx30, null) != before); assertEquals("and no others", other, g.stamp(old, null))
        // The next start finds it, too.
        assertEquals(b.screen, GearPictures(ctx, { _, _ -> throw IOException("offline") }).back(fx30)!!.screen)
    }

    @Test fun everyPictureLiesOnTheSiteOfItsMaker() {
        val home = mapOf(Maker.ZEISS to "www.zeiss.com", Maker.SIGMA to "www.sigma-global.com", Maker.TAMRON to "www.tamron.com", Maker.VILTROX to "viltrox.com", Maker.ARRI to "www.arri.com")
        GearDatabase.lenses.filter { it.maker != Maker.SONY }.also { assertTrue(it.size > 300) }.forEach { l ->
            assertTrue("Sony is not asked for it: ${l.code}", GearSource.looks(l).isEmpty())
            OtherLenses.shots(l.pictured).forEach { s -> assertTrue(s.address, s.address.startsWith("https://")); assertEquals(l.code, home[l.maker], URL(s.address).host) }
        }
        assertFalse(GearSource.exists(GearDatabase.body("ZV-1A")!!))
        (GearDatabase.bodies + GearDatabase.lenses).filter { it.maker == Maker.SONY }.filter(GearSource::exists).also { assertTrue(it.size > 200) }.forEach { g ->
            val names = GearSource.looks(g) + listOfNotNull(GearSource.back(g)?.name); assertTrue(g.code, names.isNotEmpty())
            names.flatMap(GearSource::addresses).forEach { assertTrue(it, it.startsWith("https://www.sony.jp/products/picture/") || it.startsWith("https://sony.scene7.com/is/image/sonyglobalsolutions/")) }
        }
    }

    @Test fun nothingIsLoadedWhenThePersonTurnedItOff() {
        val asked = java.util.concurrent.atomic.AtomicInteger(); val c = controller(GearPictures(ctx, { u, _ -> asked.incrementAndGet(); Reply(u, 200, "image/jpeg", shopPicture()) })); val fx30 = GearDatabase.body("ILME-FX30")!!
        settings.setGearPictures(false); c.fetch(fx30, back = true); c.fetchExamples(); Thread.sleep(300); assertEquals(0, asked.get())
        settings.setGearPictures(true); c.fetch(fx30); waitFor("the picture") { c.pictures.state(fx30) is GearPicture.Ready }
        c.fetchExamples(); waitFor("the examples") { SamplePhoto.gear.all { (g, _) -> c.pictures.state(g) is GearPicture.Ready } }
        assertTrue("only what the examples show: ${SamplePhoto.gear.map { it.first.code }}", SamplePhoto.gear.size in 5..14)
    }

    @Test fun otherMakersAreAskedOnlyAfterThePersonAgreed() {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>()); val c = controller(GearPictures(ctx, { u, _ -> asked += "$u"; Reply(u, 200, "image/jpeg", shopPicture()) }))
        // One of every maker, with a picture that does not need an outline of its own.
        val lenses = Maker.entries.filter { it != Maker.SONY }.map { m -> GearDatabase.lenses.first { l -> l.maker == m && OtherLenses.shots(l.pictured).let { it.size == 1 && it[0].outline == null } } }
        assertFalse("off until somebody agrees", settings.current.makerPictures); assertTrue("Sony's come by themselves", settings.current.gearPictures)
        lenses.forEach { c.fetch(it, again = true) }; Thread.sleep(300); assertTrue("$asked", asked.isEmpty()); assertEquals(GearPicture.Unknown, c.pictures.state(lenses[0]))
        settings.setMakerPictures(true); lenses.forEach { c.fetch(it) }; waitFor("the pictures") { lenses.all { c.pictures.state(it) is GearPicture.Ready } }
        assertEquals("one address for each", lenses.size, asked.size); assertTrue(asked.none { "sony" in it }); lenses.forEach { assertNotNull(it.code, c.pictures.of(it)) }
        assertTrue("remembered", SettingsRepository(ctx).current.makerPictures)
    }

    @Test fun aLensWithoutAPictureOfItsOwnBorrowsOneOfItsLine() = runBlocking {
        var calls = 0; val g = GearPictures(ctx, { u, _ -> calls++; Reply(u, 200, "image/jpeg", shopPicture()) }); val borrower = GearDatabase.lenses.first { it.like != null }; val owner = GearDatabase.lens(borrower.like)!!
        val before = g.stamp(borrower); g.fetch(borrower); assertTrue(g.state(owner) is GearPicture.Ready); assertTrue(g.state(borrower) is GearPicture.Ready); assertTrue("frames with it are drawn again", g.stamp(borrower) != before)
        g.fetch(owner); assertEquals("loaded once for both", 1, calls); assertTrue(g.of(borrower)!!.sameAs(g.of(owner)!!))
        // An own picture for one of them leaves the other as it is.
        val name = g.add(Uri.fromFile(File(dir, "mine.jpg").apply { writeBytes(shopPicture()) }), cut = false); g.choose(borrower, GearPictures.OWN + name); assertEquals(600, g.of(borrower)!!.width); assertTrue(g.of(owner)!!.width < 400)
    }

    @Test fun ownPicturesLoseTheirWhiteGroundAndCanBeRemoved() {
        val f = File(dir, "mine.jpg").apply { writeBytes(shopPicture()) }; val g = GearPictures(ctx); val fx30 = GearDatabase.body("ILME-FX30")!!
        val name = g.add(Uri.fromFile(f), cut = true); assertEquals(listOf(name), g.own.value); assertTrue(g.own(name)!!.width in 285..300)
        val portrait = g.add(Uri.fromFile(f), cut = false); assertEquals(600, g.own(portrait)!!.width)
        g.choose(fx30, GearPictures.OWN + name); assertNotNull(g.of(fx30))
        g.remove(name); assertNull(g.own(name)); assertNull("nothing is drawn in its place", g.of(fx30)); assertEquals(listOf(portrait), GearPictures(ctx).own.value)
        assertNull("no way out of the folder", g.own("../frames"))
    }

    // ------------------------------------------------------------------ editor

    @Test fun severalPhotosAreSavedAndADamagedOneIsNamed() {
        val c = controller(); val good = listOf(photo("A1.JPG"), photo("A2.JPG", details = false)); val bad = File(dir, "A3.JPG").apply { writeBytes(ByteArray(300)) }
        c.open((good + bad).map { Uri.fromFile(it) }, "white_settings"); waitFor("the editor") { c.draft.value != null }
        assertEquals(listOf("A1.JPG", "A2.JPG", "A3.JPG"), c.draft.value!!.photos.map { it.name })
        c.save(all = true); waitFor("the files") { c.saving.value is FrameSaving.Done }
        val d = c.saving.value as FrameSaving.Done
        assertEquals(2, d.saved.size); assertEquals(1, d.failed.size); assertTrue(d.failed[0].startsWith("A3.JPG: ")); assertTrue(File(writer.privateDir, "A1_SCAI.jpg").exists())
    }

    /**
     * What this Android does not have is missing with an Error, which is no Exception. In 0.8.0, before it was handed over, a framed video could not
     * be saved on Android 10 for such a reason, and the page just went back to the editor.
     */
    @Test fun whateverGoesWrongWhileSavingIsSaid() {
        var sick = false
        val phone = object : ContextWrapper(ctx) { override fun getFilesDir(): File = if (sick) throw NoClassDefFoundError("android/media/metrics/LogSessionId") else super.getFilesDir() }
        val c = FramesController(ctx, settings, MediaWriter(phone), ErrorReporter(), scope, FrameStore(File(ctx.filesDir, "frames/frames.json")), GearPictures(ctx))
        c.open(listOf(Uri.fromFile(photo("E1.JPG")))); waitFor("the editor") { c.draft.value != null }
        sick = true; c.save(all = false); waitFor("an answer") { c.saving.value is FrameSaving.Done }
        val d = c.saving.value as FrameSaving.Done; assertEquals(0, d.saved.size); assertEquals(listOf("E1.JPG: The file could not be read or written."), d.failed)
        assertTrue("no temporary files stay", ctx.cacheDir.listFiles().orEmpty().none { it.name.startsWith("frame") })
        sick = false; c.savingSeen(); c.save(all = false); waitFor("the second try") { (c.saving.value as? FrameSaving.Done)?.saved?.size == 1 }
    }

    @Test fun stylesFavouritesAndTheNameAreRemembered() {
        val c = controller(); c.open(listOf(Uri.fromFile(photo("B1.JPG")))); waitFor("the editor") { c.draft.value != null }
        c.switchTo("ticket_classic"); c.author("Trần Đắc Nhân"); c.edit { it.copy(margin = .8f, hidden = setOf(Field.ISO)) }; c.saveRecipe("Du lịch"); c.favorite("ticket_classic")
        waitFor("the style") { c.memory.value.recipes.size == 1 && c.memory.value.favorites.isNotEmpty() && c.memory.value.author.isNotEmpty() }
        c.switchTo("white_settings"); assertEquals("what is hidden stays hidden", setOf(Field.ISO), c.draft.value!!.style.hidden); assertEquals(.5f, c.draft.value!!.style.margin)
        c.applyRecipe(c.memory.value.recipes[0]); assertEquals(.8f, c.draft.value!!.style.margin)
        c.close(); assertNull(c.draft.value); waitFor("the last style") { c.memory.value.last != null }
        Thread.sleep(300)
        val next = controller(); waitFor("the file") { next.memory.value.recipes.isNotEmpty() }
        assertEquals("Du lịch", next.memory.value.recipes[0].name); assertEquals(.8f, next.memory.value.recipes[0].style.margin); assertEquals("Trần Đắc Nhân", next.memory.value.author)
        next.open(listOf(Uri.fromFile(photo("B2.JPG")))); waitFor("the editor") { next.draft.value != null }
        assertEquals("the last frame comes first", "ticket_classic", next.draft.value!!.style.template); assertEquals("Trần Đắc Nhân", next.draft.value!!.style.texts[Slot.AUTHOR])
        next.deleteRecipe(next.memory.value.recipes[0].id); waitFor("deleted") { next.memory.value.recipes.isEmpty() }
    }

    @Test fun photosCanBeAddedTakenOutAndDescribed() {
        val c = controller(); c.open(listOf(Uri.fromFile(photo("C1.JPG")), Uri.fromFile(photo("C2.JPG")))); waitFor("the editor") { c.draft.value != null }
        c.addPhotos(listOf(Uri.fromFile(photo("C2.JPG")), Uri.fromFile(photo("C3.JPG")))); waitFor("the third") { c.draft.value!!.photos.size == 3 }
        assertEquals("the new one is shown", "C3.JPG", c.draft.value!!.photo.name)
        c.details(PhotoInfo(model = "ILME-FX3")); c.show(0); assertNull(c.draft.value!!.photo.info); c.show(2); assertEquals("ILME-FX3", runBlocking { c.photo(c.draft.value!!.photo) }.info.model)
        c.removePhoto(0); assertEquals("C3.JPG", c.draft.value!!.photo.name); c.removePhoto(1); c.removePhoto(0); assertEquals("one always stays", 1, c.draft.value!!.photos.size)
    }

    @Test fun oneCameraAndOneLensForAllPhotos() {
        val c = controller(); c.open(listOf(photo("D1.JPG"), photo("D2.JPG", details = false), photo("D3.JPG")).map { Uri.fromFile(it) }); waitFor("the editor") { c.draft.value != null }
        c.show(2); c.details(PhotoInfo(model = "ILME-FX3", iso = 400)); c.show(0)
        val file = runBlocking { c.photo(c.draft.value!!.photo) }.file; val shown = file.with(GearDatabase.body("ILCE-1M2")!!, file).with(GearDatabase.lens("SEL50150GM")!!, file); c.details(shown.copy(lensText = "Ống của tôi"))
        var told = 0; c.toAll(shown, lens = false) { told = it }; waitFor("the camera") { told == 3 }
        fun info(i: Int) = runBlocking { c.photo(c.draft.value!!.photos[i]) }.info
        assertEquals(listOf("α1 II", "α1 II", "α1 II"), (0..2).map { info(it).cameraName }); assertEquals("the lens of the others stays", "E 11mm F1.8", c.draft.value!!.photos[1].info?.lens ?: "E 11mm F1.8"); assertEquals("own words stay", 400, info(2).iso)
        told = 0; c.toAll(shown.copy(lensText = "Ống của tôi"), lens = true) { told = it }; waitFor("the lens") { told == 3 }
        assertEquals(listOf("Ống của tôi", "Ống của tôi", "Ống của tôi"), (0..2).map { info(it).lensName }); assertEquals(GearDatabase.lens("SEL50150GM"), info(1).glass); assertNull("no aperture is made up", info(1).aperture)
        c.show(0); c.details(null); assertEquals("FX30", info(0).cameraName); assertEquals("only the photo on the screen goes back", "α1 II", info(1).cameraName)
    }

    @Test fun anUnreadableListIsKeptAside() {
        val f = File(ctx.filesDir, "frames/frames.json").apply { parentFile!!.mkdirs(); writeText("{ not json") }
        assertEquals(app.scai.domain.FrameMemory(), FrameStore(f).load()); assertTrue(File(f.path + ".unreadable").exists())
    }
}
