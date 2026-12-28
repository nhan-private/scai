package app.scai.core.video

import app.scai.core.log.ScaiLog
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A video decoder that runs on the processor instead of the video chip: FFmpeg's decoders for H.264, HEVC and ProRes (see tools/ffmpeg).
 * It is slower, but reads what most phones cannot: 4:2:2 with 10 bits, All-Intra and ProRes. To be used from one thread at a time.
 */
internal class SoftDecoder(
    kind: Kind, setup: ByteArray?, width: Int, height: Int, tag: Int = 0, threads: Int = threads(width, height),
    /** What the file around the pictures says about their colours, for pictures that say nothing themselves. */
    private val matrix: Int = NOT_SAID, private val transfer: Int = NOT_SAID,
) : Closeable {
    enum class Kind { AVC, HEVC, PRORES }

    /** One picture. Its [planes] belong to the decoder and are valid only until the next call of [next], [flush] or [close]. */
    class Picture(
        val timeUs: Long, val width: Int, val height: Int,
        /** 1 where the colours have half as many pixels as the brightness. */
        val halfX: Int, val halfY: Int,
        val bits: Int,
        /** Bytes from one line to the next. */
        val strides: IntArray, val planes: List<ByteBuffer>,
        /** Black is 0 and white the largest number; otherwise there is room below and above, as usual for video. */
        val full: Boolean,
        /** The numbers of H.273 for matrix, primaries and transfer; 2 = not said. */
        val matrix: Int, val primaries: Int, val transfer: Int,
        val key: Boolean, val damaged: Boolean,
    )

    private var handle = open(kind.ordinal, setup, width, height, tag, threads)
    private val info = LongArray(16)
    var ended = false; private set

    init { if (handle == 0L) throw IOException("no software decoder for $kind") }

    /** Hands over one coded picture; false when the decoder is full: take a picture out first. */
    fun send(data: ByteBuffer, size: Int, timeUs: Long): Boolean {
        check(handle != 0L)
        val r = send(handle, data, data.position(), size, timeUs)
        // A damaged picture is no reason to stop: the next one can be fine.
        if (r < 0) ScaiLog.w("Video", "Software decoder: ${name(r)} at ${timeUs / 1000} ms")
        return r != 0
    }

    /** Nothing more is coming; [next] gives the last pictures. */
    fun finish() { check(handle != 0L); finish(handle) }

    /** The next picture in the order of showing, or null when more data is needed or, with [ended], when there is none left. */
    fun next(): Picture? {
        check(handle != 0L); if (ended) return null
        for (attempt in 0..MOST_DAMAGED) when (val r = receive(handle, info)) {
            1 -> {
                val p = info
                return Picture(p[0], p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].toInt(), intArrayOf(p[6].toInt(), p[7].toInt(), p[8].toInt()),
                    List(3) { plane(handle, it)!!.order(ByteOrder.nativeOrder()) }, p[9] == 1L, p[10].toInt().let { if (it == NOT_SAID) matrix else it }, p[11].toInt(), p[12].toInt().let { if (it == NOT_SAID) transfer else it }, p[13] == 1L, p[14] != 0L || p[15] != 0L)
            }
            0 -> return null
            2 -> { ended = true; return null }
            else -> if (attempt == MOST_DAMAGED) throw IOException("software decoder: ${name(r)}") else ScaiLog.w("Video", "Software decoder: ${name(r)}")
        }
        return null
    }

    /** The picture that [next] gave last, as 8-bit red, green, blue and opacity in a direct buffer of width × height × 4 bytes. */
    fun rgba(p: Picture, out: ByteBuffer) { val r = rgba(handle, out, colours(p)); if (r < 0) throw IOException("software decoder: ${name(r)}") }

    fun flush() { check(handle != 0L); flush(handle); ended = false }
    override fun close() { if (handle != 0L) { close(handle); handle = 0L } }

    companion object {
        private const val MOST_DAMAGED = 60
        const val NOT_SAID = 2

        /** Null when the libraries are not there, for example on a phone with another kind of processor. */
        val version: String? by lazy {
            runCatching {
                val from = System.getProperty("scai.video.libs") // only for tests on a computer
                if (from != null) System.load("$from/libscaivideo.so") else { System.loadLibrary("avutil"); System.loadLibrary("avcodec"); System.loadLibrary("scaivideo") }
                version()
            }.onFailure { ScaiLog.w("Video", "No software decoders: ${it.message}") }.getOrNull()
        }
        val available: Boolean get() = version != null

        /** Every thread keeps a whole picture in memory, so a large one gets fewer of them. */
        internal fun threads(w: Int, h: Int, cores: Int = Runtime.getRuntime().availableProcessors()): Int = cores.coerceIn(1, if (w.toLong() * h > 9_000_000) 4 else 8)

        private fun name(r: Int): String { val v = -r; val s = (0..3).map { (v shr (8 * it) and 255).toChar() }; return if (s.all { it in ' '..'~' }) s.joinToString("") else "error $r" }

        /** From the numbers of a picture to red, green and blue between 0 and 1: for each of them the parts of the three planes and an offset. */
        fun colours(p: Picture): FloatArray = colours(p.matrix, p.full, p.bits, p.height)
        fun colours(matrix: Int, full: Boolean, bits: Int, height: Int): FloatArray {
            // Without a note, small pictures follow BT.601 and all others BT.709.
            val (kr, kb) = when (matrix) { 9, 10 -> .2627 to .0593; 5, 6 -> .299 to .114; 1 -> .2126 to .0722; 4 -> .30 to .11; 7 -> .212 to .087; else -> if (height in 1..576) .299 to .114 else .2126 to .0722 }
            val kg = 1 - kr - kb; val one = ((1 shl bits) - 1).toDouble(); val step = (1 shl (bits - 8)).toDouble()
            val black = if (full) 0.0 else 16 * step; val y = if (full) 1 / one else 1 / (219 * step); val c = if (full) 1 / one else 1 / (224 * step); val mid = 128 * step
            fun row(u: Double, v: Double) = doubleArrayOf(y, u * c, v * c, -black * y - mid * c * (u + v))
            return (row(0.0, 2 * (1 - kr)) + row(-2 * (1 - kb) * kb / kg, -2 * (1 - kr) * kr / kg) + row(2 * (1 - kb), 0.0)).map { it.toFloat() }.toFloatArray()
        }

        @JvmStatic private external fun open(kind: Int, setup: ByteArray?, width: Int, height: Int, tag: Int, threads: Int): Long
        @JvmStatic private external fun send(handle: Long, data: ByteBuffer, offset: Int, size: Int, time: Long): Int
        @JvmStatic private external fun finish(handle: Long): Int
        @JvmStatic private external fun receive(handle: Long, info: LongArray): Int
        @JvmStatic private external fun plane(handle: Long, i: Int): ByteBuffer?
        @JvmStatic private external fun flush(handle: Long)
        @JvmStatic private external fun close(handle: Long)
        @JvmStatic private external fun rgba(handle: Long, out: ByteBuffer, matrix: FloatArray): Int
        @JvmStatic private external fun version(): String
    }
}
