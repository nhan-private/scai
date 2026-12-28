package app.scai.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Phase 17.5: ARW sensor-data decoding, checked against synthetic files built to the documented layout.
 * No real camera file is reachable from this environment, so decoding real FX30 ARW files is NOT VERIFIED.
 */
class ArwDecoderTest {

    // ------------------------------------------------------------------ cRAW block codec

    /** Encodes 16 values the way the decoder reads them (inverse of dcraw's sony_arw2_load_raw block). */
    private fun encodeBlock(p: IntArray): ByteArray {
        val mx = p.max(); val mn = p.min()
        val imax = p.indexOf(mx); var imin = p.indexOf(mn); if (imin == imax) imin = (imax + 1) % 16
        var sh = 0; while (sh < 4 && (0x80 shl sh) <= mx - mn) sh++
        val bits = java.math.BigInteger.ZERO.let { var b = it
            b = b.or(java.math.BigInteger.valueOf(mx.toLong()))
            b = b.or(java.math.BigInteger.valueOf(mn.toLong()).shiftLeft(11))
            b = b.or(java.math.BigInteger.valueOf(imax.toLong()).shiftLeft(22))
            b = b.or(java.math.BigInteger.valueOf(imin.toLong()).shiftLeft(26))
            var bit = 30
            for (i in 0 until 16) if (i != imax && i != imin) {
                b = b.or(java.math.BigInteger.valueOf(((p[i] - mn) shr sh).toLong()).shiftLeft(bit)); bit += 7
            }
            b
        }
        val le = bits.toByteArray().reversedArray()
        return ByteArray(16) { if (it < le.size) le[it] else 0 }
    }

    /** One cRAW row of [width] photosites from a function of the column. */
    private fun encodeRow(width: Int, v: (Int) -> Int): ByteArray {
        val out = ByteArrayOutputStream()
        var base = 0
        while (base < width) {
            out.write(encodeBlock(IntArray(16) { v(base + it * 2) }))     // even columns
            out.write(encodeBlock(IntArray(16) { v(base + 1 + it * 2) })) // odd columns
            base += 32
        }
        return out.toByteArray()
    }

    /** The block's step: values other than min/max lose this many low bits (dcraw's `sh`). */
    private fun shift(range: Int): Int { var sh = 0; while (sh < 4 && (0x80 shl sh) <= range) sh++; return sh }

    @Test fun crawBlocksRoundTripWithinTheirPrecision() {
        val rnd = Random(7)
        val identity = ArwDecoder.toneCurve(null)
        repeat(200) {
            val lo = rnd.nextInt(0, 1900); val span = listOf(100, 120, 300, 900, 2000).random(rnd).coerceAtMost(0x7FF - lo)
            val vals = IntArray(64) { lo + rnd.nextInt(0, span + 1) }
            val out = IntArray(64)
            ArwDecoder.decodeCrawRow(encodeRow(64) { vals[it] }, 64, identity, out)
            for (i in 0 until 64) {
                // Each block's min/max are exact; other values lose (span >> 7) low bits.
                val err = kotlin.math.abs(out[i] - identity[vals[i] shl 1])
                assertTrue("col $i: ${out[i]} vs ${vals[i]} (span $span)", err <= 2 * ((1 shl shift(span)) - 1))
            }
        }
    }

    @Test fun toneCurveFollowsTheFourKneePoints() {
        val c = ArwDecoder.toneCurve(intArrayOf(8000, 10400, 12900, 14100)) // ILCE-9 values (lclevy/sony_raw)
        assertEquals(2000, c[2000])                 // slope 1 up to the first knee
        assertEquals(2000 + 600 * 2, c[2600])       // slope 2
        assertEquals(3200 + 625 * 4, c[3225])       // slope 4
        assertEquals(5700 + 300 * 8, c[3525])       // slope 8
        assertEquals(8100 + 570 * 16, c[4095])      // slope 16
    }

    // ------------------------------------------------------------------ whole files

    private class Tag(val id: Int, val type: Int, val values: IntArray)

    /** Little-endian TIFF: IFD0 (orientation + SubIFD pointer) → raw IFD → raw data. */
    private fun arw(width: Int, height: Int, rawTags: List<Tag>, data: ByteArray, orientation: Int = 1): File {
        val ifd0At = 8; val ifd0Size = 2 + 2 * 12 + 4
        val rawAt = ifd0At + ifd0Size
        val extraAt = rawAt + 2 + (rawTags.size + 2) * 12 + 4
        val extra = ByteArrayOutputStream()
        val dataAt = extraAt + 4096
        val all = rawTags + Tag(0x0111, 4, intArrayOf(dataAt)) + Tag(0x0117, 4, intArrayOf(data.size))
        val buf = ByteBuffer.allocate(dataAt + data.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("II".toByteArray()).putShort(42).putInt(ifd0At)
        fun entry(t: Tag) {
            val size = when (t.type) { 1, 7 -> 1; 3 -> 2; else -> 4 }
            buf.putShort(t.id.toShort()).putShort(t.type.toShort()).putInt(t.values.size)
            val bytes = ByteBuffer.allocate(size * t.values.size).order(ByteOrder.LITTLE_ENDIAN)
            t.values.forEach { when (size) { 1 -> bytes.put(it.toByte()); 2 -> bytes.putShort(it.toShort()); else -> bytes.putInt(it) } }
            if (bytes.capacity() <= 4) { buf.put(bytes.array()); repeat(4 - bytes.capacity()) { buf.put(0) } }
            else { buf.putInt(extraAt + extra.size()); extra.write(bytes.array()) }
        }
        buf.position(ifd0At); buf.putShort(2)
        entry(Tag(0x0112, 3, intArrayOf(orientation))); entry(Tag(0x014A, 4, intArrayOf(rawAt))); buf.putInt(0)
        buf.position(rawAt); buf.putShort(all.size.toShort()); all.sortedBy { it.id }.forEach { entry(it) }; buf.putInt(0)
        buf.position(extraAt); buf.put(extra.toByteArray())
        buf.position(dataAt); buf.put(data)
        return File.createTempFile("scai", ".arw").apply { writeBytes(buf.array()); deleteOnExit() }
    }

    private fun baseTags(w: Int, h: Int, bps: Int, comp: Int) = listOf(
        Tag(0x0100, 4, intArrayOf(w)), Tag(0x0101, 4, intArrayOf(h)), Tag(0x0102, 3, intArrayOf(bps)),
        Tag(0x0103, 3, intArrayOf(comp)), Tag(0x0106, 3, intArrayOf(32803)),
        Tag(0x828D, 3, intArrayOf(2, 2)), Tag(0x828E, 1, intArrayOf(0, 1, 1, 2)),
        Tag(0x7310, 3, intArrayOf(512, 512, 512, 512)), Tag(0xC61D, 3, intArrayOf(16383)),
    )

    private fun decode(f: File, maxEdge: Int = 3000) = RandomAccessFile(f, "r").use { ArwDecoder.decode(it.channel, maxEdge) }

    private fun uncompressed(w: Int, h: Int, v: (x: Int, y: Int) -> Int): ByteArray {
        val b = ByteBuffer.allocate(w * h * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (y in 0 until h) for (x in 0 until w) b.putShort(v(x, y).toShort())
        return b.array()
    }

    private fun srgb8(x: Double) = (255.0 * (if (x <= 0.0031308) 12.92 * x else 1.055 * Math.pow(x, 1 / 2.4) - 0.055) + 0.5).toInt()

    @Test fun uncompressed14BitNeutralGreyDecodesToTheExpectedLevel() {
        val level = 512 + 4000
        val img = decode(arw(64, 48, baseTags(64, 48, 14, 1), uncompressed(64, 48) { _, _ -> level }, orientation = 6))
        assertEquals(32, img.width); assertEquals(24, img.height); assertEquals(6, img.orientation)
        val want = srgb8(4000.0 / (16383 - 512))
        for (p in img.argb) {
            assertEquals(want.toDouble(), ((p shr 16) and 0xFF).toDouble(), 2.0)
            assertEquals(want.toDouble(), ((p shr 8) and 0xFF).toDouble(), 2.0)
            assertEquals(want.toDouble(), (p and 0xFF).toDouble(), 2.0)
        }
    }

    @Test fun cfaPositionsAndGreyWorldBalanceAreApplied() {
        // Red photosites twice as bright as green, blue half: grey world must bring the frame back to neutral,
        // and a bright left half must stay brighter than the right half.
        val img = decode(arw(64, 32, baseTags(64, 32, 14, 1), uncompressed(64, 32) { x, y ->
            val scene = if (x < 32) 6000 else 2000
            val f = when ((y % 2) * 2 + x % 2) { 0 -> 2.0; 3 -> 0.5; else -> 1.0 }
            512 + (scene * f).toInt()
        }))
        val left = img.argb[img.width * 4 + 2]; val right = img.argb[img.width * 4 + img.width - 3]
        fun ch(p: Int, s: Int) = (p shr s) and 0xFF
        assertTrue(ch(left, 8) > ch(right, 8))
        for (p in listOf(left, right)) {
            assertEquals(ch(p, 8).toDouble(), ch(p, 16).toDouble(), 3.0)
            assertEquals(ch(p, 8).toDouble(), ch(p, 0).toDouble(), 3.0)
        }
    }

    @Test fun compressedCrawFileDecodesThroughTheToneCurve() {
        val w = 64; val h = 16
        val rows = ByteArrayOutputStream(); repeat(h) { rows.write(encodeRow(w) { 1500 }) }
        val tags = baseTags(w, h, 8, 32767) + Tag(0x7010, 3, intArrayOf(8000, 10400, 12900, 14100))
        val img = decode(arw(w, h, tags, rows.toByteArray()))
        assertEquals(32, img.width)
        assertTrue(img.info.contains("cRAW"))
        val curve = ArwDecoder.toneCurve(intArrayOf(8000, 10400, 12900, 14100))
        val v = curve[1500 shl 1]           // 14-bit scale, as LibRaw stores it
        val white = minOf(curve[0xFFE], 16383)
        val want = srgb8((v - 512).toDouble() / (white - 512))
        assertEquals(want.toDouble(), ((img.argb[0] shr 8) and 0xFF).toDouble(), 2.0)
    }

    @Test fun sonyCropTagsAreReadAsLeftTopThenWidthHeight() {
        // Left 32 columns bright, the rest dark; 0x74C7 = (left 32, top 0), 0x74C8 = (width 64, height 32).
        val tags = baseTags(96, 32, 14, 1) + Tag(0x74C7, 4, intArrayOf(32, 0)) + Tag(0x74C8, 4, intArrayOf(64, 32))
        val img = decode(arw(96, 32, tags, uncompressed(96, 32) { x, _ -> if (x < 32) 12000 else 2000 }))
        assertEquals(32, img.width); assertEquals(16, img.height)
        val first = img.argb[0]
        assertTrue(img.argb.all { it == first }) // only the dark area remains
        assertTrue(((first shr 8) and 0xFF) < 200)
    }

    @Test fun largeFramesAreReducedToTheRequestedEdge() {
        val img = decode(arw(256, 128, baseTags(256, 128, 14, 1), uncompressed(256, 128) { _, _ -> 3000 }), maxEdge = 40)
        assertTrue(img.width <= 40 && img.height <= 40 && img.width > 0)
    }

    @Test fun tiledLosslessAndForeignFilesAreRefusedNotGuessed() {
        val tiled = baseTags(64, 48, 14, 7) + Tag(0x0142, 4, intArrayOf(32)) + Tag(0x0144, 4, intArrayOf(0))
        for (f in listOf(arw(64, 48, tiled, ByteArray(100)), arw(64, 48, baseTags(64, 48, 12, 1), ByteArray(64 * 48 * 3 / 2)),
            File.createTempFile("scai", ".arw").apply { writeBytes(ByteArray(200) { 0x41 }); deleteOnExit() })) {
            try { decode(f); fail("should refuse ${f.length()} bytes") } catch (e: ArwDecoder.Unsupported) { assertTrue(e.message!!.isNotEmpty()) }
        }
    }

    /** Opt-in timing (SCAI_BENCH_ARW=1): a 6240 × 4160 uncompressed 14-bit frame, the FX30's photo size. Host JVM only. */
    @Test fun fullSizeTiming() {
        org.junit.Assume.assumeTrue(System.getenv("SCAI_BENCH_ARW") == "1")
        val w = 6240; val h = 4160
        val f = arw(w, h, baseTags(w, h, 14, 1), uncompressed(w, h) { x, y -> 512 + ((x * 3 + y * 5) % 12000) })
        repeat(2) { decode(f) } // warm-up
        val t = LongArray(5) { val s = System.nanoTime(); decode(f); (System.nanoTime() - s) / 1_000_000 }
        println("ARW_BENCH 6240x4160 uncompressed -> ${decode(f).width}px wide; ms per decode: ${t.joinToString()}")
    }
}
