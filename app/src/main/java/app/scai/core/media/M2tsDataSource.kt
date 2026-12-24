package app.scai.core.media

import android.media.MediaDataSource
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Phase 17.5: plays AVCHD `.MTS` / `.M2TS` files with Android's own MPEG-TS extractor.
 *
 * Blu-ray/AVCHD transport streams use 192-byte packets: a 4-byte TP_extra_header (arrival time stamp)
 * followed by a standard 188-byte MPEG-2 TS packet (ISO/IEC 13818-1). Android's platform extractor
 * recognises MPEG-2 TS (developer.android.com "Supported media formats") but only with 188-byte packets.
 * This data source presents the file as a plain 188-byte TS **on the fly**: byte `p` of the virtual TS
 * maps to `(p / 188) * 192 + 4 + p % 188` in the file. No copy, no temp file, nothing written.
 *
 * Plain 188-byte TS files are passed through unchanged. The H.264 video inside AVCHD is decoded by the
 * phone's MediaCodec; whether a given phone decodes it is NOT VERIFIED.
 */
class M2tsDataSource(private val channel: FileChannel, private val layout: TsLayout) : MediaDataSource() {

    override fun getSize(): Long = layout.virtualSize(channel.size())

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        val total = getSize()
        if (position >= total) return -1
        var done = 0
        var pos = position
        val want = minOf(size.toLong(), total - position).toInt()
        while (done < want) {
            val inPacket = (pos % TS).toInt()
            val n = minOf(want - done, TS - inPacket)
            val src = layout.sourceOffset(pos)
            val bb = ByteBuffer.wrap(buffer, offset + done, n)
            var read = 0
            while (read < n) {
                val r = channel.read(bb, src + read)
                if (r < 0) break
                read += r
            }
            if (read <= 0) break
            done += read
            pos += read
            if (read < n) break
        }
        return if (done == 0) -1 else done
    }

    override fun close() { runCatching { channel.close() } }

    /** How the file's packets are laid out. */
    data class TsLayout(val packetSize: Int, val headerSize: Int, val firstPacket: Long) {
        fun virtualSize(fileSize: Long): Long = ((fileSize - firstPacket).coerceAtLeast(0) / packetSize) * TS
        fun sourceOffset(virtual: Long): Long = firstPacket + (virtual / TS) * packetSize + headerSize + virtual % TS
    }

    companion object {
        const val TS = 188
        const val M2TS = 192
        private const val SYNC = 0x47

        /**
         * Detects 192-byte (M2TS) or 188-byte (TS) packets from the start of a file: at least 5 consecutive
         * sync bytes (0x47) at the packet spacing. Null when the data is neither.
         */
        fun detect(head: ByteArray, length: Int = head.size): TsLayout? {
            fun syncs(start: Int, step: Int): Boolean {
                val available = if (length <= start) 0 else (length - start - 1) / step + 1
                val need = minOf(5, available)
                if (need == 0) return false
                for (k in 0 until need) if (head[start + k * step].toInt() and 0xFF != SYNC) return false
                return true
            }
            return when {
                length >= M2TS + 5 && syncs(4, M2TS) -> TsLayout(M2TS, 4, 0)
                length >= TS + 1 && syncs(0, TS) -> TsLayout(TS, 0, 0)
                else -> null
            }
        }

        @Throws(IOException::class)
        fun open(channel: FileChannel): M2tsDataSource? {
            val head = ByteBuffer.allocate(M2TS * 6)
            channel.read(head, 0)
            val layout = detect(head.array(), head.position()) ?: return null
            return M2tsDataSource(channel, layout)
        }
    }
}
