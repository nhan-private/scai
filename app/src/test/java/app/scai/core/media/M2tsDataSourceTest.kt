package app.scai.core.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

/** Phase 17.5: AVCHD (192-byte M2TS) → 188-byte TS repacking, checked byte for byte with synthetic packets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class M2tsDataSourceTest {

    /** A TS packet: sync byte, then a payload that encodes the packet index so every byte is identifiable. */
    private fun tsPacket(i: Int) = ByteArray(188) { b -> if (b == 0) 0x47 else ((i * 31 + b) and 0xFF).toByte() }

    private fun m2ts(packets: Int): Pair<ByteArray, ByteArray> {
        val file = java.io.ByteArrayOutputStream(); val ts = java.io.ByteArrayOutputStream()
        repeat(packets) { i ->
            file.write(byteArrayOf(0x12, 0x34, (i shr 8).toByte(), i.toByte())) // 4-byte arrival time stamp
            val p = tsPacket(i); file.write(p); ts.write(p)
        }
        return file.toByteArray() to ts.toByteArray()
    }

    private fun write(bytes: ByteArray): File = File.createTempFile("scai", ".mts").apply { writeBytes(bytes); deleteOnExit() }

    @Test fun detectsM2tsTsAndRejectsOtherData() {
        assertEquals(M2tsDataSource.TsLayout(192, 4, 0), M2tsDataSource.detect(m2ts(8).first))
        val plain = (0 until 8).fold(ByteArray(0)) { a, i -> a + tsPacket(i) }
        assertEquals(M2tsDataSource.TsLayout(188, 0, 0), M2tsDataSource.detect(plain))
        assertNull(M2tsDataSource.detect(ByteArray(2000) { 1 }))
        assertNull(M2tsDataSource.detect(ByteArray(10)))
    }

    @Test fun virtualStreamEqualsTheTsPacketsExactly() {
        val (file, expected) = m2ts(50)
        RandomAccessFile(write(file), "r").use { raf ->
            val src = M2tsDataSource.open(raf.channel)!!
            assertEquals(expected.size.toLong(), src.size)
            // Read in awkward chunk sizes that straddle packet boundaries.
            val out = java.io.ByteArrayOutputStream(); var pos = 0L; val buf = ByteArray(1000); var step = 7
            while (true) {
                val n = src.readAt(pos, buf, 0, minOf(step, buf.size)); if (n < 0) break
                out.write(buf, 0, n); pos += n; step = (step * 3 + 11) % 997 + 1
            }
            assertArrayEquals(expected, out.toByteArray())
            assertEquals(-1, src.readAt(expected.size.toLong(), buf, 0, 10))
        }
    }

    @Test fun trailingPartialPacketIsIgnored() {
        val (file, expected) = m2ts(10)
        RandomAccessFile(write(file + ByteArray(100)), "r").use { raf ->
            val src = M2tsDataSource.open(raf.channel)!!
            assertEquals(expected.size.toLong(), src.size)
            val buf = ByteArray(188)
            assertEquals(188, src.readAt(188L * 9, buf, 0, 188))
            assertArrayEquals(tsPacket(9), buf)
        }
    }
}
