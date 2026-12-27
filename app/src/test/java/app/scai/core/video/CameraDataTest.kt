package app.scai.core.video

import android.app.Application
import app.scai.core.frames.MovieDetails
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

/** What a Sony camera records beside picture and sound goes along into the finished video. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CameraDataTest {
    @get:Rule val folder = TemporaryFolder()
    private fun clip(name: String) = File(javaClass.getResource("/video/$name")!!.toURI())
    private fun copy(from: File, to: File) = RandomAccessFile(from, "r").use { a -> RandomAccessFile(to, "rw").use { b -> CameraData.copy(a.channel, b.channel) } }
    private fun details(f: File) = RandomAccessFile(f, "r").use { MovieDetails(it.channel).read() }

    /** The same file with its index in front of the data, as Media3 writes short videos: index, free room, data. */
    private fun indexFirst(f: File): File {
        val all = f.readBytes(); val b = java.nio.ByteBuffer.wrap(all); val boxes = ArrayList<Triple<String, Int, Int>>(); var at = 0
        while (at + 8 <= all.size) { val n = b.getInt(at); boxes += Triple(String(all, at + 4, 4), at, n); at += n }
        val moov = boxes.first { it.first == "moov" }; val first = boxes.first(); val room = moov.third + 64
        val index = all.copyOfRange(moov.second, moov.second + moov.third)
        // Everything behind the index moves by its length and that of the free room.
        fun shift(type: String) { val t = String(index, Charsets.ISO_8859_1); var i = t.indexOf(type); while (i >= 0) { val o = java.nio.ByteBuffer.wrap(index); for (k in 0 until o.getInt(i + 8)) o.putInt(i + 12 + 4 * k, o.getInt(i + 12 + 4 * k) + room); i = t.indexOf(type, i + 4) } }
        shift("stco")
        return folder.newFile().also { it.writeBytes(all.copyOfRange(0, first.third) + index + SonyMovie.box("free", ByteArray(56)) + all.copyOfRange(first.third, moov.second)) }
    }

    private fun check(target: File, inMoov: Boolean) {
        val source = folder.newFile("source$inMoov.mp4"); SonyMovie.make(clip("plain.mp4"), source, 100, inMoov = inMoov)
        val before = source.readBytes(); val picture = target.readBytes()
        val r = copy(source, target); assertEquals(100, r.pictures); assertTrue(r.text)
        assertArrayEquals("the recording itself is only read", before, source.readBytes())
        val i = details(target)!!
        assertEquals("ILME-FX30", i.model); assertEquals("E PZ 18-105mm F4 G OSS", i.lens); assertEquals(850, i.iso); assertEquals(8.0, i.aperture!!, .01); assertEquals(1 / 125.0, i.exposure!!, 1e-6); assertEquals(35.0, i.focal!!, .01)
        val s = String(target.readBytes(), Charsets.ISO_8859_1)
        assertTrue("CaptureGammaEquation" in s); assertFalse("the place stays at home", "10:45:45.670" in s); assertFalse("ExifGPS" in s); assertFalse("WGS-84" in s)
        // Every single picture has its own entries, the last ones too.
        for (k in intArrayOf(0, 1, 30, 98, 99)) assertTrue("$k", String(SonyMovie.entries(k, false), Charsets.ISO_8859_1).substring(0, 60) in s)
        // Picture and sound were not touched.
        val mdat = String(picture, Charsets.ISO_8859_1).indexOf("mdat"); assertArrayEquals(picture.copyOfRange(mdat, mdat + 20_000), target.readBytes().copyOfRange(mdat, mdat + 20_000))
        if (System.getenv("SCAI_KEEP") != null) target.copyTo(File(System.getenv("SCAI_KEEP"), "camera_$inMoov.mp4"), true)
    }

    @Test fun `the index of the finished video is at the end`() = check(folder.newFile().also { clip("plain.mp4").copyTo(it, true) }, true)
    @Test fun `the index of the finished video is at the beginning`() = check(indexFirst(clip("plain.mp4")), false)

    /** All samples of the only sound track of a file, as Media3's reader hands them out, and how it describes them. */
    private fun sound(f: File): Pair<android.media.MediaFormat, ByteArray> {
        val x = androidx.media3.inspector.MediaExtractorCompat(org.robolectric.RuntimeEnvironment.getApplication()); x.setDataSource(android.net.Uri.fromFile(f), 0)
        try {
            val i = (0 until x.trackCount).single { x.getTrackFormat(it).getString("mime")!!.startsWith("audio/") }; x.selectTrack(i); val out = java.io.ByteArrayOutputStream(); val b = java.nio.ByteBuffer.allocateDirect(1 shl 20)
            while (true) { b.clear(); val n = x.readSampleData(b, 0); if (n < 0) break; val a = ByteArray(n); b.position(0); b.get(a); out.write(a); x.advance() }
            return x.getTrackFormat(i) to out.toByteArray()
        } finally { x.release() }
    }
    /** What is inside the sound track of a QuickTime file, read without any library: all chunks one after the other. [frame]: bytes for one moment of all channels. */
    private fun raw(f: File, frame: Int): ByteArray = RandomAccessFile(f, "r").use { r ->
        val out = java.io.ByteArrayOutputStream(); val all = f.readBytes(); val t = String(all, Charsets.ISO_8859_1); val b = java.nio.ByteBuffer.wrap(all)
        val from = t.indexOf("soun", t.indexOf("moov"))
        val stsc = t.indexOf("stsc", from); val runs = List(b.getInt(stsc + 8)) { b.getInt(stsc + 12 + it * 12) to b.getInt(stsc + 16 + it * 12) }; val stco = t.indexOf("stco", from); r.length()
        for (c in 0 until b.getInt(stco + 8)) { val n = runs.last { it.first <= c + 1 }.second; out.write(all, b.getInt(stco + 12 + c * 4), n * frame) }
        out.toByteArray()
    }

    /** A video without its sound, as Media3 writes it when the sound is one that it cannot write. */
    private fun silent(name: String): File {
        val f = folder.newFile(); clip(name).copyTo(f, true)
        // The sound track gets a type that nothing knows; its data stays where it is and means nothing any more.
        val all = f.readBytes(); val t = String(all, Charsets.ISO_8859_1); val at = t.indexOf("soun", t.indexOf("moov")); val trak = t.lastIndexOf("trak", at); "free".toByteArray().copyInto(all, trak); f.writeBytes(all); return f
    }

    @Test fun `sound that Media3 cannot write goes along bit by bit`() {
        for ((name, channels, bits) in listOf(Triple("sound24.mov", 4, 24), Triple("intra422.mov", 1, 16), Triple("prores.mov", 1, 16))) {
            val source = clip(name); val target = silent("plain.mp4"); val before = source.readBytes()
            val r = RandomAccessFile(source, "r").use { a -> RandomAccessFile(target, "rw").use { b -> CameraData.copy(a.channel, b.channel, camera = true, sound = true) } }
            assertEquals(name, 1, r.sounds); assertArrayEquals(before, source.readBytes())
            val (f, heard) = sound(target); assertEquals(name, "audio/raw", f.getString("mime")); assertEquals(name, channels, f.getInteger("channel-count")); assertEquals(name, 48000, f.getInteger("sample-rate"))
            val there = raw(source, channels * bits / 8); assertTrue("$name ${there.size}", there.size > 48000 * .38 * channels * bits / 8)
            // The reader turns values with the high byte first around, if it has to.
            val big = f.getInteger("exo-pcm-encoding-int") in intArrayOf(androidx.media3.common.C.ENCODING_PCM_16BIT_BIG_ENDIAN, androidx.media3.common.C.ENCODING_PCM_24BIT_BIG_ENDIAN)
            assertEquals(name, name == "intra422.mov", big); assertArrayEquals(name, there, heard)
            val i = RandomAccessFile(target, "r").use { Mp4Index.read(it.channel)!! }; assertEquals(name, channels, i.sounds.single().channels); assertEquals(name, 48000L * channels * bits, i.sounds.single().bitrate)
            if (System.getenv("SCAI_KEEP") != null) target.copyTo(File(System.getenv("SCAI_KEEP"), "sound_${name.substringBefore('.')}.mp4"), true)
        }
    }

    @Test fun `a stop in the middle ends the copying`() {
        val target = silent("plain.mp4"); val e = runCatching { RandomAccessFile(clip("sound24.mov"), "r").use { a -> RandomAccessFile(target, "rw").use { b -> CameraData.copy(a.channel, b.channel, sound = true) { true } } } }.exceptionOrNull()
        assertEquals("Cancelled", e?.message)
    }

    @Test fun `a recording without such data changes nothing`() {
        val target = folder.newFile(); clip("plain.mp4").copyTo(target, true); val r = copy(clip("hevc422.mp4"), target)
        assertFalse(r.any); assertArrayEquals(clip("plain.mp4").readBytes(), target.readBytes())
    }

    @Test fun `the place is taken out of the text and the boxes stay right`() {
        val t = SonyMovie.box("meta", ByteArray(4), SonyMovie.box("xml ", ByteArray(4), SonyMovie.text(true).toByteArray())); val u = CameraData.withoutPlace(t)
        val same = SonyMovie.box("meta", ByteArray(4), SonyMovie.box("xml ", ByteArray(4), SonyMovie.text(false).toByteArray()))
        assertArrayEquals(same, u); assertTrue(CameraData.withoutPlace(same) === same)
    }
}
