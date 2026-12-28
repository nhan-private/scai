package app.scai.core.frames

import android.app.Application
import android.graphics.RectF
import android.net.Uri
import app.scai.core.frames.MoviePlan.Note
import app.scai.core.frames.MoviePlan.Sound
import app.scai.core.video.Encoder
import app.scai.core.video.Encoders
import app.scai.core.video.MovieSettings
import app.scai.core.video.MovieSettings.Codec
import app.scai.core.video.MovieSettings.Mode
import app.scai.core.video.MovieSettings.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** What is planned for a framed video. The limits of the encoders are invented, in the form in which Android tells them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MoviePlanTest {
    private val avc = "video/avc"; private val hevc = "video/hevc"
    private fun encoder(mime: String, most: Int, wide: Int, high: Int, blocks: Int = Int.MAX_VALUE, step: Int = 2, hardware: Boolean = true, hdr: Boolean = false, deep: Boolean = false) =
        Encoder("${if (hardware) "chip" else "soft"}.$mime", mime, hardware, most, step, step, hdr, hdr, deep) { w, h -> w <= wide && h <= high && w % step == 0 && h % step == 0 && (w + 15) / 16 * ((h + 15) / 16) <= blocks }
    private val phone = Encoders { if (it == hevc) listOf(encoder(hevc, 160_000_000, 8192, 4352, hdr = true), encoder(hevc, 10_000_000, 512, 512, hardware = false)) else listOf(encoder(avc, 240_000_000, 4096, 2304, 36_864), encoder(avc, 12_000_000, 2048, 2048, hardware = false)) }

    /** A frame with a margin of 40 units on three sides and 150 below. */
    private fun margin(w: Int, h: Int): Comp { val u = Kit.unit(w, h); val pw = w / u; val ph = h / u; return Comp(pw + 80, ph + 190, null, emptyList(), RectF(40f, 40f, 40 + pw, 40 + ph)) }
    /** A frame that only writes on the picture. */
    private fun over(w: Int, h: Int): Comp { val u = Kit.unit(w, h); return Comp(w / u, h / u, null, emptyList(), RectF(0f, 0f, w / u, h / u)) }
    private fun plan(m: Movie, w: Int, h: Int, c: Comp, s: MovieSettings = MovieSettings(), e: Encoders = phone) = MoviePlan.of(m, w, h, c, s, e)!!
    private fun small(size: Size = Size.SAME, codec: Codec = Codec.HEVC, mbps: Double? = null, fps: Int? = null) = MovieSettings(Mode.SMALLER, size, codec, mbps, fps)

    private val long = Movie(60_000, 60000 / 1001.0, 100_000_000, avc, 760_000_000, sound = "audio/raw", channels = 2, soundBitrate = 1_536_000)
    /** XAVC S-I 4K of an FX30: 4:2:2, 10 bits, all intra. */
    private val intra = Movie(60_000, 30000 / 1001.0, 300_000_000, avc, 2_300_000_000, tenBit = true, chroma = 2, intra = true, soft = true, sound = "audio/raw", channels = 2, soundBitrate = 1_536_000, camera = true)

    @Test fun `straight keeps size, format, bitrate, pictures and sound`() {
        val p = plan(long, 3840, 2160, over(3840, 2160)); assertEquals(avc, p.encoder.mime); assertTrue(p.encoder.hardware); assertEquals(3840, p.fit.w); assertEquals(2160, p.fit.h); assertEquals(1f, p.scale, 1e-4f)
        assertEquals(100_000_000, p.bitrate); assertEquals(long.fps, p.fps, 0.0); assertEquals(Sound.SAME, p.sound); assertFalse(p.intra); assertEquals(emptySet<Note>(), p.notes); assertEquals((100_000_000L + 1_536_000) * 60 / 8 + MoviePlan.HEAD, p.bytes); assertTrue(p.exact)
    }

    @Test fun `with a margin every pixel of the video stays, so the format changes if it has to`() {
        val p = plan(long, 3840, 2160, margin(3840, 2160)); assertEquals("H264 ends at 4096 pixels", hevc, p.encoder.mime); assertEquals(1f, p.scale, 1e-4f); assertEquals(setOf(Note.CODEC), p.notes)
        assertEquals(0, p.fit.w % 16); assertEquals(0, p.fit.h % 16); assertEquals(3840 + 80.0 * Kit.unit(3840, 2160), p.fit.w.toDouble(), 8.0)
        // Without such an encoder the picture becomes a little smaller, by whole steps.
        val q = plan(long, 3840, 2160, margin(3840, 2160), e = { if (it == avc) phone.of(avc) else emptyList() }); assertEquals(avc, q.encoder.mime); assertTrue(Note.SIZE in q.notes); assertTrue(q.fit.w <= 4096 && q.fit.h <= 2304)
        val width = q.scale * 3840; assertEquals(0.0, width.toDouble() % 16, .02); assertTrue("$width", width in 3200f..3840f)
    }

    @Test fun `bitrates that no phone can write`() {
        val p = plan(intra, 3840, 2160, over(3840, 2160)); assertEquals("HEVC with 160 Mbps shows more than H264 with 240", hevc, p.encoder.mime.takeIf { 160 * 1.5 > 240 } ?: hevc)
        assertTrue(p.bitrate < 300_000_000); assertFalse("fewer bits: a chain of pictures looks better", p.intra); assertTrue(p.notes.containsAll(setOf(Note.BITRATE, Note.INTRA, Note.CHROMA, Note.BITS, Note.SOFT)))
        val q = plan(intra.copy(bitrate = 222_000_000), 1920, 1080, over(1920, 1080)); assertEquals(avc, q.encoder.mime); assertEquals(222_000_000, q.bitrate); assertTrue(q.intra); assertFalse(Note.INTRA in q.notes || Note.BITRATE in q.notes)
    }

    @Test fun `upright videos and encoders that need steps of sixteen`() {
        val e = Encoders { listOf(encoder(it, 100_000_000, 4096, 2176, step = 16)) }
        val p = plan(long, 2160, 3840, margin(2160, 3840), e = e); assertTrue(p.fit.h > p.fit.w); assertEquals(0, p.fit.w % 16); assertEquals(0, p.fit.h % 16); assertTrue(p.fit.h <= 4096 && p.fit.w <= 2176)
        // 1080 is no multiple of 16: a few lines at the edge are given up, never more than one step.
        val q = plan(long, 1920, 1080, over(1920, 1080), e = e); assertEquals(1920, q.fit.w); assertEquals(1072, q.fit.h); assertEquals(1f, q.scale, 1e-4f)
    }

    @Test fun `smaller - size, format, bitrate and pictures as chosen`() {
        val p = plan(long, 3840, 2160, margin(3840, 2160), small(Size.FHD, Codec.AVC, 12.5, 24)); assertEquals(avc, p.encoder.mime); assertEquals(1080, p.fit.h); assertEquals(0, p.fit.w % 2); assertEquals(12_500_000, p.bitrate); assertEquals(24 / 1.001, p.fps, 1e-9)
        assertEquals(Sound.AAC, p.sound); assertEquals(emptySet<Note>(), p.notes); assertEquals((12_500_000L + 256_000) * 60 / 8 + MoviePlan.HEAD, p.bytes); assertFalse(p.exact)
        val u = plan(long, 2160, 3840, margin(2160, 3840), small(Size.HD)); assertEquals(720, u.fit.w); assertTrue(u.fit.h > 1200)
        // Never larger than the recording.
        assertEquals(1f, plan(long, 1280, 720, over(1280, 720), small(Size.UHD)).scale, 1e-4f)
        assertEquals("H264 was chosen: rather a little smaller", avc, plan(long, 3840, 2160, margin(3840, 2160), small(codec = Codec.AVC)).encoder.mime)
    }

    @Test fun `smaller - the picture counts more than H265, the choice of H264 more than the picture`() {
        // Seen in emulators from Android 11 on: they write H.265 only up to 512 x 512, and a video with 1280 x 720 pixels became one with 510 x 314.
        val soft = Encoders { listOf(if (it == hevc) encoder(hevc, 10_000_000, 512, 512, hardware = false) else encoder(avc, 12_000_000, 2048, 2048, hardware = false)) }
        val p = plan(long, 1280, 720, margin(1280, 720), small(), soft); assertEquals(avc, p.encoder.mime); assertEquals(1f, p.scale, 1e-4f); assertEquals(setOf(Note.CODEC), p.notes)
        // A phone without any encoder for H.265 says so too.
        val none = plan(long, 1920, 1080, over(1920, 1080), small(), { if (it == avc) phone.of(avc) else emptyList() }); assertEquals(avc, none.encoder.mime); assertEquals(setOf(Note.CODEC), none.notes)
        // A few pixels less are no reason for another format.
        val tight = Encoders { if (it == hevc) listOf(encoder(hevc, 160_000_000, 3840, 2160)) else listOf(encoder(avc, 240_000_000, 4096, 2304)) }
        val q = plan(long, 3840, 2160, margin(3840, 2160), small(), tight); assertEquals(hevc, q.encoder.mime); assertEquals(setOf(Note.SIZE), q.notes)
        val low = Encoders { if (it == avc) listOf(encoder(avc, 50_000_000, 1920, 1088)) else phone.of(hevc) }
        val h = plan(long, 3840, 2160, over(3840, 2160), small(codec = Codec.AVC), low); assertEquals("chosen to open everywhere", avc, h.encoder.mime); assertEquals(setOf(Note.SIZE), h.notes)
    }

    @Test fun `suggested bitrates`() {
        fun mbps(w: Int, h: Int, fps: Double, mime: String, have: Long = 900_000_000) = MoviePlan.suggested(long.copy(bitrate = have), w, h, fps, mime) / 1e6
        assertEquals(18.0, mbps(1920, 1080, 30.0, avc), .5); assertEquals(26.0, mbps(1920, 1080, 60.0, avc), 1.0); assertEquals(50.0, mbps(3840, 2160, 30.0, avc), 1.0); assertEquals(73.0, mbps(3840, 2160, 60.0, avc), 2.0); assertEquals(33.5, mbps(3840, 2160, 30.0, hevc), 1.0)
        assertEquals("never more than there is", 9.0, mbps(3840, 2160, 30.0, hevc, 9_000_000), 0.0); assertTrue(mbps(1280, 720, 1.0, hevc) >= 1)
    }

    @Test fun `sound`() {
        fun sound(m: Movie, s: MovieSettings = MovieSettings(), hears: Boolean = true) = plan(m, 1920, 1080, over(1920, 1080), s, object : Encoders { override fun of(mime: String) = phone.of(mime); override fun hears(mime: String) = hears }).let { it.sound to (Note.SILENT in it.notes) }
        assertEquals(Sound.SAME to false, sound(long.copy(sound = "audio/mp4a-latm"), small())); assertEquals(Sound.COPIED to false, sound(long.copy(soundBits = 24, channels = 4))); assertEquals(Sound.COPIED to false, sound(long.copy(soundBits = 24, channels = 4), small())); assertEquals(Sound.SAME to false, sound(long.copy(channels = 4), small()))
        assertEquals("every track of a recorder", Sound.COPIED to false, sound(long.copy(soundTracks = 4), small())); assertEquals(Sound.COPIED to false, sound(long.copy(sound = "audio/x-unknown")))
        assertEquals(Sound.AAC to false, sound(long.copy(sound = "audio/ac3", indexed = false))); assertEquals(Sound.NONE to true, sound(long.copy(sound = "audio/ac3", indexed = false), hears = false)); assertEquals(Sound.NONE to false, sound(long.copy(sound = null)))
    }

    @Test fun `light for HDR screens`() {
        val h = long.copy(mime = hevc, hdr = true, tenBit = true, bitrate = 90_000_000); val p = plan(h, 3840, 2160, over(3840, 2160)); assertTrue(p.hdr); assertEquals(emptySet<Note>(), p.notes)
        val sdr = plan(h, 3840, 2160, over(3840, 2160), small(codec = Codec.AVC)); assertFalse(sdr.hdr); assertTrue(Note.HDR in sdr.notes && Note.BITS !in sdr.notes)
        assertFalse(plan(h.copy(soft = true, chroma = 2), 3840, 2160, over(3840, 2160)).hdr)
    }

    @Test fun `ten bits of S-Log3 are kept where the phone can write them`() {
        val new = Encoders { if (it == hevc) listOf(encoder(hevc, 160_000_000, 8192, 4352, hdr = true, deep = true), encoder(hevc, 10_000_000, 512, 512, hardware = false)) else phone.of(it) }
        val log = long.copy(mime = hevc, tenBit = true); val p = plan(log, 3840, 2160, margin(3840, 2160), e = new); assertTrue(p.deep); assertFalse(p.hdr); assertEquals(emptySet<Note>(), p.notes); assertEquals(100_000_000, p.bitrate)
        val old = plan(log, 3840, 2160, margin(3840, 2160)); assertFalse(old.deep); assertEquals(setOf(Note.BITS), old.notes)
        // H.264 with ten bits becomes HEVC, because phones write H.264 only with eight.
        val h = plan(long.copy(tenBit = true, chroma = 2, soft = true), 3840, 2160, over(3840, 2160), e = new); assertTrue(h.deep); assertEquals(hevc, h.encoder.mime); assertEquals(setOf(Note.CODEC, Note.CHROMA, Note.SOFT), h.notes)
        val i = plan(intra.copy(bitrate = 150_000_000), 1920, 1080, over(1920, 1080), e = new); assertTrue(i.deep && i.intra); assertEquals(150_000_000, i.bitrate)
        // The person's own choice of a format counts more.
        val s = plan(log, 3840, 2160, over(3840, 2160), small(codec = Codec.AVC), new); assertFalse(s.deep); assertTrue(Note.BITS in s.notes); assertTrue(plan(log, 3840, 2160, over(3840, 2160), small(), new).deep)
        assertFalse("HDR has a way of its own", plan(log.copy(hdr = true), 3840, 2160, over(3840, 2160), e = new).deep); assertFalse(plan(long, 3840, 2160, over(3840, 2160), e = new).deep)
        assertTrue(p.with(encoder(hevc, 160_000_000, 8192, 4352)).let { !it.deep && Note.BITS in it.notes })
    }

    @Test fun `only what comes out as less than announced is told afterwards`() {
        val new = Encoders { if (it == hevc) listOf(encoder(hevc, 160_000_000, 8192, 4352, hdr = true, deep = true)) else phone.of(it) }
        fun less(p: MoviePlan, mime: String = p.encoder.mime, intra: Boolean = p.intra, mbps: Int = p.bitrate, vararg more: Note) =
            MovieExporter.Saved(Uri.EMPTY, "C0001_SCAI.mp4", "", p.fit.w, p.fit.h, p.bytes, mbps.toLong(), p.fps, mime, intra, false, p.notes + more, planned = p).less
        val log = plan(long.copy(mime = hevc, tenBit = true), 3840, 2160, over(3840, 2160), e = new); assertTrue(log.deep)
        assertEquals(emptySet<Note>(), less(log)); assertEquals(setOf(Note.BITS), less(log, more = arrayOf(Note.BITS)))
        assertEquals(setOf(Note.CODEC, Note.BITS), less(log, avc, more = arrayOf(Note.BITS, Note.CODEC)))
        assertEquals("a phone's encoder is never exact", emptySet<Note>(), less(log, mbps = 93_000_000)); assertEquals(setOf(Note.BITRATE), less(log, mbps = 60_000_000))
        val hdr = plan(long.copy(mime = hevc, hdr = true, tenBit = true), 3840, 2160, over(3840, 2160), e = new); assertTrue(hdr.hdr); assertEquals(setOf(Note.HDR), less(hdr, more = arrayOf(Note.HDR)))
        val all = plan(intra.copy(bitrate = 150_000_000), 1920, 1080, over(1920, 1080), e = new); assertTrue(all.intra); assertEquals(setOf(Note.INTRA), less(all, intra = false, more = arrayOf(Note.INTRA)))
        // The dialog before saving has told this already.
        val old = plan(long.copy(mime = hevc, tenBit = true), 3840, 2160, over(3840, 2160)); assertEquals(setOf(Note.BITS), old.notes); assertEquals(emptySet<Note>(), less(old))
        // With a bitrate of one's own the encoder may stay below it.
        assertEquals(emptySet<Note>(), less(plan(long, 3840, 2160, over(3840, 2160), small(mbps = 40.0)), mbps = 20_000_000))
    }

    @Test fun `no encoder at all, and the next one after a refusal`() {
        assertNull(MoviePlan.of(long, 1920, 1080, over(1920, 1080), MovieSettings(), { emptyList() }))
        val p = plan(intra.copy(bitrate = 100_000_000), 1920, 1080, over(1920, 1080)); assertTrue(p.intra); val q = p.with(encoder(hevc, 50_000_000, 4096, 4096)); assertEquals(50_000_000, q.bitrate); assertFalse(q.intra); assertTrue(q.notes.containsAll(setOf(Note.CODEC, Note.BITRATE, Note.INTRA)))
        assertTrue(abs(q.scale - p.scale) < 1e-6)
    }
}
