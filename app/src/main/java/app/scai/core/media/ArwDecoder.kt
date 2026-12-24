package app.scai.core.media

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Phase 17.5: a basic decoder for the Sony ARW sensor data itself (not the embedded JPEG preview).
 *
 * What it decodes (layouts documented by lclevy/sony_raw and implemented the same way in dcraw/LibRaw):
 *  - **Uncompressed ARW** — Compression = 1, CFA data stored as one little-endian 16-bit word per photosite
 *    (12- or 14-bit values).
 *  - **Compressed ARW 2.x ("cRAW")** — Compression = 32767, 8 bits per photosite on average: every 16 bytes
 *    hold 16 photosites of one colour row-interleaved by 2 (11-bit max, 11-bit min, 4-bit index of each,
 *    then 14 × 7-bit deltas shifted by the block's range), followed by the camera's tone curve (tag 0x7010).
 *
 * What it refuses with a reason (the viewer then keeps the embedded preview):
 *  - tiled data (ARW 4.0+ lossless-compressed RAW, α1 and later), packed 12-bit, YUV / "lightweight" raw,
 *    anything whose byte count does not match the layout above.
 *
 * Output: a half-resolution (or smaller) RGB image built from 2 × 2 CFA blocks ("superpixel": no
 * interpolation), grey-world white balance, no camera colour matrix, sRGB transfer curve. It is a
 * **basic, uncalibrated** rendering — colours will not match Sony's or Adobe's. The file is only read.
 */
object ArwDecoder {

    class Unsupported(message: String) : IOException(message)

    data class Image(val width: Int, val height: Int, val argb: IntArray, val orientation: Int, val info: String)

    /** Raw-data description read from the TIFF structure. */
    data class RawIfd(
        val width: Int, val height: Int, val bitsPerSample: Int, val compression: Int,
        val dataOffset: Long, val dataBytes: Long, val cfa: IntArray, val black: Int, val white: Int,
        val toneCurve: IntArray?, val tiled: Boolean, val cropLeft: Int, val cropTop: Int, val cropWidth: Int, val cropHeight: Int,
    )

    private const val T_WIDTH = 0x0100; private const val T_HEIGHT = 0x0101; private const val T_BPS = 0x0102
    private const val T_COMPRESSION = 0x0103; private const val T_PHOTOMETRIC = 0x0106; private const val T_STRIP_OFFSETS = 0x0111
    private const val T_ORIENTATION = 0x0112; private const val T_STRIP_BYTES = 0x0117; private const val T_TILE_WIDTH = 0x0142
    private const val T_TILE_OFFSETS = 0x0144; private const val T_SUBIFDS = 0x014A
    private const val T_CFA_DIM = 0x828D; private const val T_CFA_PATTERN = 0x828E
    private const val T_SONY_CURVE = 0x7010; private const val T_SONY_BLACK = 0x7310; private const val T_WHITE = 0xC61D
    private const val T_CROP_TOPLEFT = 0x74C7; private const val T_CROP_SIZE = 0x74C8
    private const val PHOTOMETRIC_CFA = 32803
    private const val COMPRESSION_NONE = 1; private const val COMPRESSION_SONY_ARW2 = 32767

    /** Decodes [channel] (the whole .ARW file) to an image whose long edge is at most [maxEdge] pixels. */
    fun decode(channel: FileChannel, maxEdge: Int = 3000): Image {
        val tiff = Tiff(channel)
        val raw = findRaw(tiff) ?: throw Unsupported("No CFA raw image found in this file")
        val orientation = tiff.ifd0[T_ORIENTATION]?.let { tiff.ints(it).firstOrNull() } ?: 1
        return render(channel, raw, maxEdge, orientation)
    }

    fun findRaw(tiff: Tiff): RawIfd? {
        val seen = HashSet<Long>()
        val queue = ArrayDeque<Long>().apply { addAll(tiff.ifdChain) }
        while (queue.isNotEmpty()) {
            val off = queue.removeFirst()
            if (!seen.add(off) || seen.size > 32) continue
            val ifd = tiff.readIfd(off) ?: continue
            ifd[T_SUBIFDS]?.let { e -> tiff.longs(e).forEach { queue.add(it) } }
            val photometric = ifd[T_PHOTOMETRIC]?.let { tiff.ints(it).firstOrNull() }
            if (photometric != PHOTOMETRIC_CFA) continue
            val w = ifd[T_WIDTH]?.let { tiff.ints(it).firstOrNull() } ?: continue
            val h = ifd[T_HEIGHT]?.let { tiff.ints(it).firstOrNull() } ?: continue
            val bps = ifd[T_BPS]?.let { tiff.ints(it).firstOrNull() } ?: 16
            val comp = ifd[T_COMPRESSION]?.let { tiff.ints(it).firstOrNull() } ?: 1
            val tiled = ifd.containsKey(T_TILE_WIDTH) || ifd.containsKey(T_TILE_OFFSETS)
            val offs = ifd[T_STRIP_OFFSETS]?.let { tiff.longs(it) }.orEmpty()
            val counts = ifd[T_STRIP_BYTES]?.let { tiff.longs(it) }.orEmpty()
            val cfa = ifd[T_CFA_PATTERN]?.let { tiff.bytes(it).map { b -> b.toInt() and 0xFF }.toIntArray() }
                ?.takeIf { it.size == 4 && ifd[T_CFA_DIM]?.let { d -> tiff.ints(d) == listOf(2, 2) } != false }
                ?: intArrayOf(0, 1, 1, 2) // RGGB, as on every ARW documented by lclevy/sony_raw
            val black = ifd[T_SONY_BLACK]?.let { tiff.ints(it) }?.takeIf { it.isNotEmpty() }?.min() ?: 0
            val white = ifd[T_WHITE]?.let { tiff.ints(it).firstOrNull() }
            val curve = ifd[T_SONY_CURVE]?.let { tiff.ints(it) }?.takeIf { it.size == 4 }?.toIntArray()
            val tl = ifd[T_CROP_TOPLEFT]?.let { tiff.ints(it) }
            val sz = ifd[T_CROP_SIZE]?.let { tiff.ints(it) }
            val crop = tl != null && sz != null && tl.size == 2 && sz.size == 2 &&
                tl[0] >= 0 && tl[1] >= 0 && sz[0] > 0 && sz[1] > 0 && tl[0] + sz[0] <= w && tl[1] + sz[1] <= h
            return RawIfd(
                w, h, bps, comp, offs.firstOrNull() ?: -1, if (offs.size == 1) counts.firstOrNull() ?: -1 else -1, cfa, black,
                white ?: ((1 shl bps.coerceIn(8, 16)) - 1), curve, tiled,
                // 0x74C7 = (left, top), 0x74C8 = (width, height), the order LibRaw's tiff.cpp reads them in.
                if (crop) tl!![0] else 0, if (crop) tl!![1] else 0, if (crop) sz!![0] else w, if (crop) sz!![1] else h,
            )
        }
        return null
    }

    /** Reads raw rows as 16-bit values on a common scale; [Row.read] fills one sensor row. */
    private interface RowSource { val black: Int; val white: Int; fun read(row: Int, out: IntArray) }

    private fun rowSource(ch: FileChannel, r: RawIfd): RowSource {
        if (r.tiled) throw Unsupported("Tiled RAW data (ARW 4.0+ lossless compression) is not decoded yet")
        if (r.dataOffset < 0 || r.dataBytes < 0) throw Unsupported("RAW data in several strips is not supported")
        val w = r.width; val h = r.height
        return when {
            r.compression == COMPRESSION_NONE && r.dataBytes == w.toLong() * h * 2 && r.bitsPerSample in 12..16 -> object : RowSource {
                override val black = r.black; override val white = r.white
                private val buf = ByteBuffer.allocate(w * 2).order(ByteOrder.LITTLE_ENDIAN)
                override fun read(row: Int, out: IntArray) {
                    readFully(ch, buf, r.dataOffset + row.toLong() * w * 2)
                    val sb = buf.asShortBuffer()
                    for (x in 0 until w) out[x] = sb.get(x).toInt() and 0xFFFF
                }
            }
            r.compression == COMPRESSION_SONY_ARW2 && r.bitsPerSample == 8 && r.dataBytes == w.toLong() * h && w % 32 == 0 -> {
                val curve = toneCurve(r.toneCurve)
                object : RowSource {
                    // Values stay on the 14-bit scale of the tone curve (as LibRaw's sony_arw2_load_raw stores
                    // curve[pix << 1]), so the 14-bit black (0x7310) and white (0xC61D) tags apply directly.
                    override val black = r.black
                    override val white = min(curve[0xFFE], r.white).coerceAtLeast(black + 1)
                    private val buf = ByteBuffer.allocate(w)
                    override fun read(row: Int, out: IntArray) {
                        readFully(ch, buf, r.dataOffset + row.toLong() * w)
                        decodeCrawRow(buf.array(), w, curve, out)
                    }
                }
            }
            else -> throw Unsupported("Unsupported ARW layout (compression ${r.compression}, ${r.bitsPerSample} bits, ${r.dataBytes} bytes for ${w}×$h)")
        }
    }

    /** Sony's tone curve from tag 0x7010 (4 knee points, 14-bit scale), as an 4096-entry table; identity without the tag. */
    fun toneCurve(knees: IntArray?): IntArray {
        val curve = IntArray(0x1000) { it }
        if (knees == null) return curve
        val k = intArrayOf(0, 0, 0, 0, 0, 4095)
        for (c in 0 until 4) k[c + 1] = (knees[c] shr 2) and 0xFFF
        for (i in 0 until 5) {
            var j = k[i] + 1
            while (j <= k[i + 1] && j < curve.size) { curve[j] = curve[j - 1] + (1 shl i); j++ }
        }
        return curve
    }

    /** One cRAW row: 32 bytes per 32 photosites (even columns from the first block, odd from the second). */
    fun decodeCrawRow(data: ByteArray, width: Int, curve: IntArray, out: IntArray) {
        val pix = IntArray(16)
        var dp = 0
        var col = 0
        while (col < width - 30 && dp + 16 <= data.size) {
            val v = le32(data, dp)
            val mx = v and 0x7FF
            val mn = (v ushr 11) and 0x7FF
            val imax = (v ushr 22) and 0x0F
            val imin = (v ushr 26) and 0x0F
            var sh = 0
            while (sh < 4 && (0x80 shl sh) <= mx - mn) sh++
            var bit = 30
            for (i in 0 until 16) {
                pix[i] = when (i) {
                    imax -> mx
                    imin -> mn
                    else -> {
                        val p = (((le16(data, dp + (bit shr 3)) ushr (bit and 7)) and 0x7F) shl sh) + mn
                        bit += 7
                        min(p, 0x7FF)
                    }
                }
            }
            for (i in 0 until 16) { if (col < width) out[col] = curve[pix[i] shl 1]; col += 2 }
            col -= if (col and 1 != 0) 1 else 31
            dp += 16
        }
    }

    private fun render(ch: FileChannel, r: RawIfd, maxEdge: Int, orientation: Int): Image {
        val src = rowSource(ch, r)
        // Superpixel grid over the crop area (even-aligned so the CFA phase is known), averaged k × k.
        val left = r.cropLeft and 1.inv(); val top = r.cropTop and 1.inv()
        val spW = r.cropWidth / 2; val spH = r.cropHeight / 2
        val k = max(1, ceil(max(spW, spH).toDouble() / maxEdge).toInt())
        val outW = spW / k; val outH = spH / k
        if (outW <= 0 || outH <= 0) throw Unsupported("RAW image too small")
        val rgb = FloatArray(outW * outH * 3)
        val rowA = IntArray(r.width); val rowB = IntArray(r.width)
        val range = (src.white - src.black).coerceAtLeast(1).toFloat()
        val acc = FloatArray(outW * 4) // R, G, B, count
        for (oy in 0 until outH) {
            acc.fill(0f)
            for (sy in 0 until k) {
                val y = top + (oy * k + sy) * 2
                if (y + 1 >= r.height) break
                src.read(y, rowA); src.read(y + 1, rowB)
                for (ox in 0 until outW) {
                    var rs = 0f; var gs = 0f; var bs = 0f
                    for (sx in 0 until k) {
                        val x = left + (ox * k + sx) * 2
                        if (x + 1 >= r.width) break
                        for (c in 0 until 4) {
                            val q = when (c) { 0 -> rowA[x]; 1 -> rowA[x + 1]; 2 -> rowB[x]; else -> rowB[x + 1] }
                            val v = ((q - src.black) / range).coerceIn(0f, 1f)
                            when (r.cfa[c]) { 0 -> rs += v; 1 -> gs += v * 0.5f; else -> bs += v }
                        }
                    }
                    val a = ox * 4
                    acc[a] += rs; acc[a + 1] += gs; acc[a + 2] += bs; acc[a + 3] += k.toFloat()
                }
            }
            for (ox in 0 until outW) {
                val a = ox * 4; val n = acc[a + 3].coerceAtLeast(1f); val o = (oy * outW + ox) * 3
                rgb[o] = acc[a] / n; rgb[o + 1] = acc[a + 1] / n; rgb[o + 2] = acc[a + 2] / n
            }
        }
        val (gr, gb) = greyWorld(rgb)
        val gamma = IntArray(4096) { i -> (255.0 * srgb(i / 4095.0) + 0.5).toInt().coerceIn(0, 255) }
        val argb = IntArray(outW * outH)
        for (i in argb.indices) {
            val o = i * 3
            val rr = gamma[(min(1f, rgb[o] * gr) * 4095f).toInt()]
            val gg = gamma[(min(1f, rgb[o + 1]) * 4095f).toInt()]
            val bb = gamma[(min(1f, rgb[o + 2] * gb) * 4095f).toInt()]
            argb[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
        val kind = if (r.compression == COMPRESSION_SONY_ARW2) "compressed ARW (cRAW)" else "uncompressed ARW, ${r.bitsPerSample}-bit"
        return Image(outW, outH, argb, orientation, "$kind · ${r.cropWidth}×${r.cropHeight} → ${outW}×$outH")
    }

    /** Grey-world gains (R, B relative to G) from unclipped pixels, limited to 0.5–4. */
    fun greyWorld(rgb: FloatArray): Pair<Float, Float> {
        var r = 0.0; var g = 0.0; var b = 0.0
        var i = 0
        while (i + 2 < rgb.size) {
            if (rgb[i] < 0.98f && rgb[i + 1] < 0.98f && rgb[i + 2] < 0.98f) { r += rgb[i]; g += rgb[i + 1]; b += rgb[i + 2] }
            i += 3
        }
        if (r <= 0 || g <= 0 || b <= 0) return 1f to 1f
        return (g / r).toFloat().coerceIn(0.5f, 4f) to (g / b).toFloat().coerceIn(0.5f, 4f)
    }

    private fun srgb(x: Double) = if (x <= 0.0031308) 12.92 * x else 1.055 * x.pow(1 / 2.4) - 0.055

    private fun le32(b: ByteArray, i: Int) =
        (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) or ((b[i + 2].toInt() and 0xFF) shl 16) or ((b[i + 3].toInt() and 0xFF) shl 24)

    private fun le16(b: ByteArray, i: Int) =
        (b[i].toInt() and 0xFF) or ((if (i + 1 < b.size) b[i + 1].toInt() and 0xFF else 0) shl 8)

    private fun readFully(ch: FileChannel, buf: ByteBuffer, pos: Long) {
        buf.clear()
        var p = pos
        while (buf.hasRemaining()) { val n = ch.read(buf, p); if (n < 0) throw IOException("Unexpected end of RAW data"); p += n }
        buf.flip()
    }

    /** Minimal read-only TIFF reader (both byte orders), enough for the tags above. */
    class Tiff(private val ch: FileChannel) {
        class Entry(val type: Int, val count: Long, val valueOrOffset: Long, val inline: ByteArray)

        val order: ByteOrder
        val ifd0: Map<Int, Entry>
        val ifdChain = ArrayList<Long>()

        init {
            val head = read(0, 8)
            order = when {
                head[0] == 'I'.code.toByte() && head[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
                head[0] == 'M'.code.toByte() && head[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
                else -> throw Unsupported("Not a TIFF-based RAW file")
            }
            val bb = ByteBuffer.wrap(head).order(order)
            if (bb.getShort(2).toInt() != 42) throw Unsupported("Not a TIFF-based RAW file")
            var off = bb.getInt(4).toLong() and 0xFFFFFFFFL
            while (off in 8 until ch.size() && ifdChain.size < 8 && off !in ifdChain) {
                ifdChain += off
                off = nextIfd(off)
            }
            ifd0 = ifdChain.firstOrNull()?.let { readIfd(it) } ?: throw Unsupported("TIFF without IFD")
        }

        private fun read(pos: Long, n: Int): ByteArray {
            if (pos < 0 || n < 0 || n > 1 shl 20 || pos + n > ch.size()) throw IOException("TIFF structure out of range")
            val buf = ByteBuffer.allocate(n)
            readFully(ch, buf, pos)
            return buf.array()
        }

        private fun nextIfd(off: Long): Long {
            val n = ByteBuffer.wrap(read(off, 2)).order(order).short.toInt() and 0xFFFF
            return ByteBuffer.wrap(read(off + 2 + n * 12L, 4)).order(order).int.toLong() and 0xFFFFFFFFL
        }

        fun readIfd(off: Long): Map<Int, Entry>? = runCatching {
            val n = ByteBuffer.wrap(read(off, 2)).order(order).short.toInt() and 0xFFFF
            if (n == 0 || n > 1000) return null
            val bb = ByteBuffer.wrap(read(off + 2, n * 12)).order(order)
            val out = HashMap<Int, Entry>()
            repeat(n) { i ->
                val p = i * 12
                val tag = bb.getShort(p).toInt() and 0xFFFF
                val type = bb.getShort(p + 2).toInt() and 0xFFFF
                val count = bb.getInt(p + 4).toLong() and 0xFFFFFFFFL
                val inline = ByteArray(4).also { System.arraycopy(bb.array(), p + 8, it, 0, 4) }
                out[tag] = Entry(type, count, bb.getInt(p + 8).toLong() and 0xFFFFFFFFL, inline)
            }
            out
        }.getOrNull()

        private fun size(type: Int) = when (type) { 1, 2, 6, 7 -> 1; 3, 8 -> 2; 4, 9, 11, 13 -> 4; 5, 10, 12 -> 8; else -> 0 }

        private fun data(e: Entry): ByteBuffer? {
            val len = size(e.type) * e.count
            if (len <= 0 || len > 1 shl 20) return null
            val bytes = if (len <= 4) e.inline.copyOf(len.toInt()) else read(e.valueOrOffset, len.toInt())
            return ByteBuffer.wrap(bytes).order(order)
        }

        fun bytes(e: Entry): ByteArray = data(e)?.array() ?: ByteArray(0)

        fun longs(e: Entry): List<Long> {
            val b = data(e) ?: return emptyList()
            return List(e.count.toInt()) { i ->
                when (e.type) {
                    1, 7 -> b.get(i).toLong() and 0xFF
                    3 -> b.getShort(i * 2).toLong() and 0xFFFF
                    8 -> b.getShort(i * 2).toLong()
                    4, 13 -> b.getInt(i * 4).toLong() and 0xFFFFFFFFL
                    9 -> b.getInt(i * 4).toLong()
                    else -> return emptyList()
                }
            }
        }

        fun ints(e: Entry): List<Int> = longs(e).map { it.toInt() }
    }
}
