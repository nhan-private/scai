package app.scai.core.frames

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import android.net.Uri
import app.scai.HostVideo
import app.scai.core.error.UserFacingException
import app.scai.core.video.MovieCheck
import app.scai.core.video.MovieStill
import app.scai.core.video.SonyMovie
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.File
import kotlin.math.abs

/** Opening videos. Android has no decoders here, so that every picture comes from SCAI's own one, as on a phone that knows a format badly. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MovieLoaderTest {
    @get:Rule val folder = TemporaryFolder()
    private val loader get() = MovieLoader(RuntimeEnvironment.getApplication())
    private fun clip(name: String) = File(javaClass.getResource("/video/$name")!!.toURI())
    private fun open(f: File, name: String = f.name) = loader.open(Uri.fromFile(f), name)

    @Test fun `what the videos are made of`() {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        val a = open(clip("intra422.mov")); val m = a.movie!!; assertEquals(320, a.width); assertEquals(180, a.height)
        assertEquals(30000 / 1001.0, m.fps, 1e-6); assertEquals(12, m.pictures); assertEquals(400L, m.millis); assertEquals("video/avc", m.mime); assertTrue(m.tenBit && m.intra && m.soft && m.indexed); assertEquals(2, m.chroma)
        assertEquals("audio/raw", m.sound); assertEquals(1, m.channels); assertEquals(16, m.soundBits); assertEquals(768_000L, m.soundBitrate); assertFalse(m.hdr || m.camera)
        val h = open(clip("hlg.mp4")).movie!!; assertTrue(h.hdr && h.tenBit && !h.pq); assertEquals("video/hevc", h.mime); assertEquals(1, h.chroma)
        val p = open(clip("prores.mov")).movie!!; assertEquals(MovieLoader.PRORES, p.mime); assertTrue(p.soft && p.tenBit && p.intra); assertEquals(2, p.chroma)
        val s = open(clip("sound24.mov")).movie!!; assertEquals(4, s.channels); assertEquals(24, s.soundBits); assertEquals(48000L * 4 * 24, s.soundBitrate)
        val o = open(clip("plain.mp4")).movie!!; assertFalse(o.tenBit || o.intra); assertEquals("audio/mp4a-latm", o.sound); assertTrue("${o.bitrate}", o.bitrate in 100_000..3_000_000)
    }

    @Test fun `the picture is the right one and stands upright`() {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        val u = open(clip("upright.mp4")); assertEquals(180, u.width); assertEquals(320, u.height); assertEquals(180, u.small.width); assertEquals(320, u.small.height)
        val should = BitmapFactory.decodeFile(clip("upright.mp4.png").path).copy(Bitmap.Config.ARGB_8888, false); val off = MovieCheck.difference(should, u.small)
        // Turned the wrong way round the difference would be much larger.
        val wrong = Bitmap.createBitmap(should, 0, 0, 180, 320, android.graphics.Matrix().apply { postRotate(180f) }, true); u.small.compress(Bitmap.CompressFormat.PNG, 100, File("build/screenshots/movie_upright.png").also { it.parentFile!!.mkdirs() }.outputStream()); val far = MovieCheck.difference(wrong, u.small)
        println("upright: $off, upside down: $far, at ${u.movie!!.stillAt}"); assertTrue("$off", off < 3); assertTrue("$far", far > 30)
    }

    private fun decoder(mime: String, vararg profiles: Int) = MediaCodecInfoBuilder.newBuilder().setName("c2.phone.${mime.substringAfter('/')}.${profiles.size}").setIsEncoder(false).setCapabilities(
        MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setIsEncoder(false).setMediaFormat(MediaFormat().apply { setString(MediaFormat.KEY_MIME, mime) })
            .setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible))
            .setProfileLevels(profiles.map { p -> CodecProfileLevel().apply { profile = p; level = CodecProfileLevel.HEVCHighTierLevel52 } }.toTypedArray()).build()).build()

    /**
     * Emulated phones with Android 13 to 15 play ten bits, but their frame reader refuses them. SCAI took that for a missing decoder: it would
     * not play the video in its frame, and read all of it on the processor when saving.
     */
    @Test fun `a phone without a still picture but with a decoder uses its decoder`() {
        assumeTrue("no libraries for this computer", HostVideo.ready); fun soft(n: String) = open(clip(n)).movie!!.soft
        // Android reads its list of decoders once, so that every phone here starts with an empty one.
        fun phone(vararg d: MediaCodecInfo) { ShadowMediaCodecList.reset(); d.forEach(ShadowMediaCodecList::addCodec) }
        try {
            phone(); assertTrue("no decoder at all", soft("hlg.mp4") && soft("plain.mp4"))
            phone(decoder("video/hevc", CodecProfileLevel.HEVCProfileMain)); assertTrue("eight bits only", soft("hlg.mp4")); assertTrue("none for H.264", soft("plain.mp4"))
            phone(decoder("video/hevc", CodecProfileLevel.HEVCProfileMain, CodecProfileLevel.HEVCProfileMain10)); assertFalse(soft("hlg.mp4"))
            assertTrue("4:2:2 is never left to the phone", soft("hevc422.mp4") && soft("intra422.mov") && soft("prores.mov"))
        } finally { ShadowMediaCodecList.reset() }
    }

    /** Phones show 4:2:2 and ProRes in wrong colours or not at all, and the library asked only them for its small pictures. */
    @Test fun `small pictures of unusual videos come from SCAI's own decoder`() = runBlocking {
        assumeTrue("no libraries for this computer", HostVideo.ready); val app = RuntimeEnvironment.getApplication()
        for (n in listOf("intra422.mov", "hevc422.mp4", "prores.mov")) {
            val b = MovieStill.poster(app, Uri.fromFile(clip(n)), n, 160)!!; assertEquals(n, 160 to 90, b.width to b.height)
            val off = MovieCheck.difference(open(clip(n)).small, b); assertTrue("$n: $off", off < 3)
        }
        for (n in listOf("plain.mp4", "hlg.mp4")) {
            assertNull("$n: Android knows it", MovieStill.poster(app, Uri.fromFile(clip(n)), n, 160))
            val off = MovieCheck.difference(open(clip(n)).small, MovieStill.poster(app, Uri.fromFile(clip(n)), n, 160, any = true)!!); assertTrue("$n: Android gave none: $off", off < 3)
        }
        for (any in listOf(false, true)) assertNull(MovieStill.poster(app, Uri.fromFile(File(folder.root, "gone.mov")), "gone.mov", 160, any))
        assertNull("not a video", MovieStill.poster(app, Uri.fromFile(folder.newFile("noise.mp4").apply { writeBytes(ByteArray(5000) { (it * 31).toByte() }) }), "noise.mp4", 160, any = true))
    }

    @Test fun `what the camera noted is found`() {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        val f = folder.newFile("C0001.MP4"); SonyMovie.make(clip("plain.mp4"), f, 12, inMoov = false); val p = open(f); assertTrue(p.movie!!.camera); assertEquals(806, p.info.iso); assertEquals("ILME-FX30", p.info.model)
    }

    @Test fun `HDR light becomes ordinary light`() {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        val b = open(clip("hlg.mp4")).small; val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }; val mean = px.map { (it shr 8 and 255) }.average(); println("HLG mean green $mean"); assertTrue("$mean", mean in 40.0..200.0)
    }

    @Test fun `files that cannot be read are named honestly`() {
        val broken = folder.newFile("broken.mp4"); broken.writeBytes(clip("plain.mp4").readBytes().copyOf(20_000)); assertEquals(MovieLoader.UNREADABLE, (runCatching { open(broken) }.exceptionOrNull() as? UserFacingException)?.message)
        // The four letters of ProRes RAW in place of those of ProRes.
        val raw = folder.newFile("raw.mov"); val all = clip("prores.mov").readBytes(); val t = String(all, Charsets.ISO_8859_1); var i = t.indexOf("apch"); while (i >= 0) { "aprn".toByteArray().copyInto(all, i); i = t.indexOf("apch", i + 4) }
        raw.writeBytes(all); assertEquals(MovieLoader.IS_RAW, (runCatching { open(raw) }.exceptionOrNull() as? UserFacingException)?.message); assertTrue(abs(1) == 1)
    }
}
