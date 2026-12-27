package app.scai.core.video

import app.scai.core.video.SoftDecoder.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

/** The numbers of a video as they stand in its own index; the expected ones come from ffprobe. */
class Mp4IndexTest {
    @get:Rule val folder = TemporaryFolder()
    private fun clip(name: String) = File(javaClass.getResource("/video/$name")!!.toURI())
    private fun read(f: File) = RandomAccessFile(f, "r").use { Mp4Index.read(it.channel) }
    private fun check(name: String, entry: String, kind: Kind, chroma: Int, bits: Int, intra: Boolean, sound: String, pcm: Boolean): Mp4Index {
        val i = read(clip(name))!!; val v = i.video!!
        assertEquals(entry, v.entry); assertEquals(320, v.width); assertEquals(180, v.height); assertEquals(12, v.pictures); assertEquals(30000 / 1001.0, v.fps, 1e-6); assertEquals(12 * 1001 / 30000.0, v.seconds, 1e-6)
        assertEquals(kind, v.coding.kind); assertEquals(chroma, v.coding.chroma); assertEquals(bits, v.coding.bits); assertEquals(intra, v.intra)
        assertEquals(entry, RandomAccessFile(clip(name), "r").use { String(it.channel.bytes(v.entryAt, 4)) })
        assertTrue(v.largest > v.bytes / 12); assertTrue(v.bytes < clip(name).length())
        val s = i.sounds.single(); assertEquals(sound, s.entry); assertEquals(1, s.channels); assertEquals(48000, s.rate); if (pcm) assertEquals(768_000.0, s.bitrate.toDouble(), 2000.0) else assertTrue("${s.bitrate}", s.bitrate in 30_000..100_000)
        assertFalse(i.camera); return i
    }

    @Test fun `H264 All-Intra 4-2-2`() { val v = check("intra422.mov", "avc1", Kind.AVC, 2, 10, true, "twos", true).video!!; assertTrue(v.coding.unusual); assertTrue("${v.bitrate}", v.bitrate in 8_000_000..12_000_000) }
    @Test fun `HEVC 4-2-2`() { val v = check("hevc422.mp4", "hvc1", Kind.HEVC, 2, 10, false, "mp4a", false).video!!; assertTrue(v.coding.unusual) }
    @Test fun `ordinary H264`() { val v = check("plain.mp4", "avc1", Kind.AVC, 1, 8, false, "mp4a", false).video!!; assertFalse(v.coding.unusual); assertTrue(v.peak >= v.bitrate) }
    @Test fun `HEVC for HDR`() { assertFalse(check("hlg.mp4", "hvc1", Kind.HEVC, 1, 10, false, "mp4a", false).video!!.coding.unusual) }
    @Test fun `ProRes`() { assertTrue(check("prores.mov", "apch", Kind.PRORES, 2, 10, true, "sowt", true).video!!.coding.unusual) }

    @Test fun `Sony's data is found, a broken file is none`() {
        val f = folder.newFile(); SonyMovie.make(clip("plain.mp4"), f, 12); assertTrue(read(f)!!.camera)
        // A recording that was cut off has no index.
        val cut = folder.newFile().also { it.writeBytes(f.readBytes().copyOf(40_000)) }; assertNull(read(cut))
        assertNull(read(folder.newFile().also { it.writeBytes(ByteArray(5000) { i -> (i * 31).toByte() }) }))
    }

    @Test fun `parameters of H264 with the byte that avoids a false start`() {
        // High 4:2:2 Intra, 10 bits, as in XAVC S-I: profile 122, constraint 3; chroma 2, depth 2.
        assertEquals(2 to 10, Coding.avcSet(byteArrayOf(0x67, 122, 0x10, 51, 0b1_011_011_0.toByte(), 0b11_00000_0.toByte())).let { it.chroma to it.bits })
        assertEquals(1 to 8, Coding.avcSet(byteArrayOf(0x67, 77, 0, 40, 0)).let { it.chroma to it.bits })
        assertEquals(2 to 10, Coding.avc(byteArrayOf(1, 122, 16, 51, -1, -32, 0)).let { it.chroma to it.bits })
    }
}
