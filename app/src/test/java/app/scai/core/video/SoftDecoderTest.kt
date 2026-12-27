package app.scai.core.video

import android.app.Application
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.abs

/**
 * The software decoders give the same pictures as FFmpeg itself. The clips were made with FFmpeg from one of the example photographs.
 * Needs the libraries for this computer: `tools/ffmpeg/build.sh <folder> host`, then -Dscai.video.libs=<folder>/host/lib.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SoftDecoderTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private fun file(name: String) = File(javaClass.getResource("/video/$name")!!.toURI())

    @Before fun libraries() = assumeTrue("no libraries for this computer", System.getProperty("scai.video.libs") != null && SoftDecoder.available)

    private class Clip(val format: MediaFormat, val samples: List<Pair<Long, ByteArray>>) {
        fun int(key: String) = format.getInteger(key)
        /** Parameter sets, one after the other. */
        val setup: ByteArray? = listOf("csd-0", "csd-1", "csd-2").mapNotNull { format.getByteBuffer(it)?.let { b -> ByteArray(b.remaining()).also { a -> b.duplicate().get(a) } } }.takeIf { it.isNotEmpty() }?.reduce { a, b -> a + b }
    }
    private fun clip(name: String): Clip = MovieSource.of(ctx, Uri.fromFile(file(name)), RandomAccessFile(file(name), "r").channel, name).use { m ->
        val x = m.extractor()
        try {
            val i = (0 until x.trackCount).first { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }; x.selectTrack(i)
            val out = ArrayList<Pair<Long, ByteArray>>(); val b = ByteBuffer.allocateDirect(4 shl 20)
            while (true) {
                b.clear(); val n = x.readSampleData(b, 0); if (n < 0) break
                val data = ByteArray(n); b.position(0); b.get(data); out += Pair(x.sampleTime, data)
                if (!x.advance()) break
            }
            Clip(x.getTrackFormat(i), out)
        } finally { x.release() }
    }
    private fun decode(d: SoftDecoder, samples: List<Pair<Long, ByteArray>>, each: (Int, SoftDecoder.Picture) -> Unit): Int {
        var n = 0; fun take() { while (true) { val p = d.next() ?: return; each(n++, p) } }
        for ((t, data) in samples) { val b = ByteBuffer.allocateDirect(data.size); b.put(data); b.flip(); while (!d.send(b, data.size, t)) take(); take() }
        d.finish(); take(); assertTrue(d.ended); return n
    }

    private fun compare(name: String, kind: SoftDecoder.Kind, halfY: Int, bits: Int, sum: String, clip: Clip = clip(name), tag: Int = 0, mean: Double = .8) {
        val c = clip; val times = ArrayList<Long>(); val md = MessageDigest.getInstance("MD5"); assertEquals(12, c.samples.size)
        val want = BitmapFactory.decodeFile(file("$name.png").path); var off = 0.0
        SoftDecoder(kind, c.setup, c.int(MediaFormat.KEY_WIDTH), c.int(MediaFormat.KEY_HEIGHT), tag, threads = 3, matrix = 1).use { d ->
            assertEquals(12, decode(d, c.samples) { i, p ->
                times += p.timeUs; assertEquals(320, p.width); assertEquals(180, p.height); assertEquals(1, p.halfX); assertEquals(halfY, p.halfY); assertEquals(bits, p.bits); assertEquals(1, p.matrix)
                assertTrue(!p.full && !p.damaged)
                // Every number of every plane, line by line.
                for (k in 0..2) { val w = (if (k == 0) 320 else 160) * (if (bits > 8) 2 else 1); val line = ByteArray(w); for (y in 0 until (if (k > 0 && halfY == 1) 90 else 180)) { p.planes[k].position(y * p.strides[k]); p.planes[k].get(line); md.update(line) }; p.planes[k].position(0) }
                if (i == 7) {
                    val out = ByteBuffer.allocateDirect(320 * 180 * 4); d.rgba(p, out); var all = 0L
                    for (y in 0 until 180) for (x in 0 until 320) { val w = want.getPixel(x, y); val o = (y * 320 + x) * 4
                        for ((k, v) in intArrayOf(Color.red(w), Color.green(w), Color.blue(w)).withIndex()) all += abs((out.get(o + k).toInt() and 255) - v)
                        assertEquals(255, out.get(o + 3).toInt() and 255) }
                    off = all / (320.0 * 180 * 3)
                }
            })
        }
        // In the order of showing, one every 33.4 ms.
        for (i in times.indices) assertTrue("$name $times", abs(times[i] - times[0] - Math.round(i * 1001e6 / 30000)) <= 1)
        assertEquals("$name: the same numbers as FFmpeg's own", sum, md.digest().joinToString("") { "%02x".format(it) })
        println("$name: mean difference in RGB %.3f".format(off)); assertTrue("$name: $off", off < mean)
    }

    @Test fun `H264 All-Intra in 4-2-2 with 10 bits`() = compare("intra422.mov", SoftDecoder.Kind.AVC, 0, 10, "ef8a029c6a133d464900e0b4490022a1")
    @Test fun `HEVC in 4-2-2 with 10 bits`() = compare("hevc422.mp4", SoftDecoder.Kind.HEVC, 0, 10, "94b496a4faa4a35b1a70fb44ab2eb7e7")
    @Test fun `H264 with pictures out of order`() = compare("plain.mp4", SoftDecoder.Kind.AVC, 1, 8, "bfd7c6929c1df050f3542ae22d1d4d27")
    @Test fun `ProRes`() = compare("prores.mov", SoftDecoder.Kind.PRORES, 0, 10, "c4730d5d4f802d5981ce7d223eda06fc", tag = 0x68637061) // "apch"

    @Test fun `a jump to another place and a damaged picture`() {
        val c = clip("intra422.mov")
        SoftDecoder(SoftDecoder.Kind.AVC, c.setup, 320, 180, threads = 1).use { d ->
            assertEquals(3, decode(d, c.samples.take(3)) { _, _ -> }); d.flush()
            val bad = c.samples.drop(6).mapIndexed { i, s -> if (i == 1) s.first to s.second.copyOf().also { b -> for (k in b.size / 3 until b.size) b[k] = 0x55 } else s }
            val got = ArrayList<Boolean>(); decode(d, bad) { _, p -> got += p.damaged }
            assertTrue("$got", got.size >= 5 && got.count { !it } >= 5)
        }
    }

    @Test fun `how many threads`() { assertEquals(4, SoftDecoder.threads(3840, 2460, 8)); assertEquals(8, SoftDecoder.threads(3840, 2160, 8)); assertEquals(8, SoftDecoder.threads(1920, 1080, 12)); assertEquals(1, SoftDecoder.threads(1920, 1080, 1)) }
}
