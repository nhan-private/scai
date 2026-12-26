package app.scai.core.transfer

import app.scai.core.camera.MediaKind
import app.scai.settings.MonitorSettings
import app.scai.settings.AspectGuide
import app.scai.settings.InputProfile
import app.scai.settings.SignalFormat
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlin.random.Random

class VerificationTest {
    @Test fun verifyingStreamHashesCountsAndSamples() {
        val data = Random(7).nextBytes(1_000_003)
        val sink = ByteArrayOutputStream()
        val v = VerifyingOutputStream(sink)
        var off = 0
        while (off < data.size) { val n = minOf(65_537, data.size - off); v.write(data, off, n); off += n }
        v.close()
        assertEquals(data.size.toLong(), v.count)
        assertEquals(MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }, v.sha256())
        assertTrue(data.copyOf(32).contentEquals(v.head))
        assertTrue(data.copyOfRange(data.size - 32, data.size).contentEquals(v.tail()))
        assertTrue(sink.toByteArray().contentEquals(data))
    }

    @Test fun formatChecksCatchTruncationAndWrongContent() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + ByteArray(100) + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        assertNull(FormatCheck.check("A.JPG", jpeg.copyOf(32), jpeg.copyOfRange(jpeg.size - 32, jpeg.size), jpeg.size.toLong()))
        val truncated = jpeg.copyOf(80)
        assertNotNull(FormatCheck.check("A.JPG", truncated.copyOf(32), truncated.copyOfRange(48, 80), 80))
        val arw = byteArrayOf(0x49, 0x49, 0x2A, 0x00) + ByteArray(28)
        assertNull(FormatCheck.check("A.ARW", arw, arw, 32))
        assertNotNull(FormatCheck.check("A.ARW", jpeg.copyOf(32), arw, 32))
        val mp4 = byteArrayOf(0, 0, 0, 0x18) + "ftypXAVC".toByteArray() + ByteArray(20)
        assertNull(FormatCheck.check("C0001.MP4", mp4, mp4, 32))
        assertNotNull(FormatCheck.check("C0001.MP4", ByteArray(32), ByteArray(32), 32))
        assertNotNull(FormatCheck.check("X.JPG", ByteArray(0), ByteArray(0), 0))
    }

    private fun box(type: String, body: Int, wide: Boolean = false): ByteArray {
        val total = body + if (wide) 16 else 8
        val b = java.nio.ByteBuffer.allocate(total).putInt(if (wide) 1 else total).put(type.toByteArray(Charsets.ISO_8859_1))
        if (wide) b.putLong(total.toLong())
        while (b.hasRemaining()) b.put((b.position() * 31).toByte())
        return b.array()
    }

    private fun missing(file: ByteArray, piece: Int): Long? = BoxChain().run {
        var off = 0
        while (off < file.size) { val n = minOf(piece, file.size - off); add(file, off, n); off += n }
        missing()
    }

    /** The camera cannot tell the size of a movie from 4 GB on; the movie's own structure still shows whether all of it came. */
    @Test fun aMovieThatLacksDataIsNoticedWithoutItsSize() {
        val movie = box("ftyp", 20) + box("uuid", 140) + box("mdat", 70_000, wide = true) + box("moov", 900)
        for (piece in listOf(1, 7, 8, 9, 512, 4096, 100_000)) {
            assertNull("complete, pieces of $piece", missing(movie, piece))
            assertEquals("cut off, pieces of $piece", 500L, missing(movie.copyOf(movie.size - 500), piece))
            assertEquals("cut off inside the pictures", movie.size - 50_000L - 908, missing(movie.copyOf(50_000), piece))
        }
        // Pieces lost in the middle: the box behind the pictures is not where it should be.
        val hole = movie.copyOfRange(0, 30_000) + movie.copyOfRange(35_120, movie.size)
        assertNotNull(missing(hole, 4096))
        // Nothing can be said about these, so nothing is claimed.
        assertNull("a last box without a size reaches to the end", missing(box("ftyp", 20) + byteArrayOf(0, 0, 0, 0) + "mdat".toByteArray() + ByteArray(5000), 512))
        assertNull("something behind the movie that is no box", missing(movie + ByteArray(700), 512))
        assertNull(missing(ByteArray(0), 512))
    }

    @Test fun aMovieBeyond4GBIsFollowedToItsEnd() {
        val pictures = 5_000_000_000L
        fun feed(bytes: Long): Long? = BoxChain().run {
            val start = box("ftyp", 20) + java.nio.ByteBuffer.allocate(16).putInt(1).put("mdat".toByteArray()).putLong(pictures + 16).array()
            add(start, 0, start.size)
            val piece = ByteArray(1 shl 20); var left = bytes
            while (left > 0) { val n = minOf(left, piece.size.toLong()).toInt(); add(piece, 0, n); left -= n }
            if (bytes == pictures) box("moov", 5000).let { add(it, 0, it.size) }
            missing()
        }
        assertNull(feed(pictures))
        assertEquals(1_000_000L, feed(pictures - 1_000_000))
    }

    @Test fun whatArrivedIsComparedWithTheSizeTheCameraGave() {
        val more = 0xFFFFFFFFL
        assertTrue(SizeCheck.complete(1000, 1000)); assertTrue(!SizeCheck.complete(999, 1000)); assertTrue(!SizeCheck.complete(1001, 1000))
        assertTrue("no size given", SizeCheck.complete(1000, 0))
        assertTrue("4 GB or more", SizeCheck.complete(5_000_000_000, more)); assertTrue(!SizeCheck.complete(3_000_000_000, more))
        assertTrue("exact beyond 4 GB", SizeCheck.complete(5_000_000_000, 5_000_000_000)); assertTrue(!SizeCheck.complete(4_999_999_999, 5_000_000_000))
        assertTrue("only the lower 32 bits were given", SizeCheck.complete(5_000_000_000, 5_000_000_000 and more))
        assertTrue(SizeCheck.exact(1000)); assertTrue(!SizeCheck.exact(0)); assertTrue(!SizeCheck.exact(more)); assertTrue(SizeCheck.exact(more + 1))
    }

    @Test fun mimeTypes() {
        assertEquals("image/x-sony-arw", FormatCheck.mime("DSC1.ARW", MediaKind.RAW))
        assertEquals("image/heif", FormatCheck.mime("DSC1.HIF", MediaKind.PHOTO))
        assertEquals("video/mp4", FormatCheck.mime("C0001.MP4", MediaKind.VIDEO))
        assertEquals(MediaKind.RAW, MediaKind.fromName("DSC00001.ARW"))
        assertEquals(MediaKind.VIDEO, MediaKind.fromName("00001.MTS"))
    }

    /** Settings written by SCAI 0.3.0 must load unchanged (same JSON keys and enum names). */
    @Test fun readsSettingsWrittenBy030() {
        val v030 = JSONObject("""{"lutFile":"Slog3toRec709.cube","lutIntensity":0.8,"tools":5,"scopes":3,"profile":"SLog3",
            "signal":"Bt709Legal","grid":true,"safeAreas":false,"centerMark":true,"aspect":"Scope","extraRotation":5,"mirror":true}""")
        val m = MonitorSettings.fromJson(v030)
        assertEquals("Slog3toRec709.cube", m.lutFile)
        assertEquals(0.8f, m.lutIntensity, 0.001f)
        assertTrue(m.zebra); assertTrue(m.peaking); assertTrue(!m.falseColor)
        assertTrue(m.histogram); assertTrue(m.waveform); assertTrue(!m.vectorscope)
        assertEquals(InputProfile.SLog3, m.profile)
        assertEquals(SignalFormat.Bt709Legal, m.signal)
        assertEquals(AspectGuide.Scope, m.aspect)
        assertEquals(1, m.extraRotation)
        assertTrue(m.mirror && m.grid && m.centerMark)
        val round = MonitorSettings.fromJson(JSONObject(m.toJson().toString()))
        assertEquals(m, round)
    }

    /** Phase 08: HEIF (.HIF, as Sony names it) and AVCHD/MTS signatures. */
    @Test fun heifAndMtsSignaturesAreChecked() {
        val hif = ByteArray(32).also { "ftypheix".toByteArray().copyInto(it, 4) }
        assertNull(FormatCheck.check("DSC00001.HIF", hif, hif, 32))
        assertNotNull(FormatCheck.check("DSC00001.HIF", ByteArray(32), ByteArray(32), 32))
        val ts = ByteArray(192).also { it[4] = 0x47 }
        assertNull(FormatCheck.check("00000.MTS", ts, ts, 192))
        assertNotNull(FormatCheck.check("00000.MTS", ByteArray(192), ByteArray(192), 192))
        assertEquals(MediaKind.PHOTO, MediaKind.fromName("DSC00001.HIF"))
    }
}
