package app.scai.core.media

import android.content.ContentResolver
import android.net.Uri
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The finished JPEG inside a Sony RAW file. The camera stores one or more of them beside the sensor data (tags JPEGInterchangeFormat
 * and JPEGInterchangeFormatLength); how large the largest one is depends on the camera: about 1616 × 1080 on many, full size on some.
 */
object RawPicture {
    private const val OFFSET = 0x0201; private const val LENGTH = 0x0202; private const val SUB_IFDS = 0x014A
    private const val MOST = 80_000_000L

    fun largest(resolver: ContentResolver, uri: Uri): ByteArray? = runCatching {
        resolver.openFileDescriptor(uri, "r")?.use { fd -> FileInputStream(fd.fileDescriptor).channel.use(::largest) }
    }.getOrNull()

    fun largest(ch: FileChannel): ByteArray? {
        val tiff = runCatching { ArwDecoder.Tiff(ch) }.getOrNull() ?: return null
        val places = tiff.ifdChain + (tiff.ifd0[SUB_IFDS]?.let { runCatching { tiff.longs(it) }.getOrNull() }.orEmpty())
        val found = places.distinct().mapNotNull { at ->
            val d = tiff.readIfd(at) ?: return@mapNotNull null
            val from = d[OFFSET]?.let { tiff.longs(it).firstOrNull() } ?: return@mapNotNull null
            val length = d[LENGTH]?.let { tiff.longs(it).firstOrNull() } ?: return@mapNotNull null
            if (from <= 0 || length !in 100..MOST || from + length > ch.size()) null else from to length.toInt()
        }.sortedByDescending { it.second }
        for ((from, length) in found) {
            val head = read(ch, from, 2) ?: continue
            if (head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()) return read(ch, from, length)
        }
        return null
    }

    private fun read(ch: FileChannel, from: Long, length: Int): ByteArray? {
        val b = ByteBuffer.allocate(length); var p = from
        while (b.hasRemaining()) { val n = ch.read(b, p); if (n < 0) return null; p += n }
        return b.array()
    }
}
