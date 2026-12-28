package app.scai.core.live

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameBufferPoolTest {
    private fun FrameBufferPool.Lease.fill(bytes: ByteArray, chunk: Int = 1000) {
        begin(bytes.size.toLong())
        var o = 0
        while (o < bytes.size) { val n = minOf(chunk, bytes.size - o); write(bytes, o, n); o += n }
    }

    @Test fun releasedArraysAreReused() {
        val pool = FrameBufferPool()
        val a = pool.acquire(); val arr = a.bytes
        a.fill(ByteArray(5000) { it.toByte() })
        a.release()
        val b = pool.acquire()
        assertSame(arr, b.bytes)
        assertEquals(0, b.length.also { b.begin(10) })
        assertEquals(1L, pool.allocated); assertEquals(1L, pool.reused)
    }

    @Test fun releaseIsIdempotentPerLease() {
        val pool = FrameBufferPool()
        val a = pool.acquire()
        a.release(); a.release(); a.release()
        val b = pool.acquire(); val c = pool.acquire()
        // A repeated release must not put the same array in the pool twice (two owners).
        assertNotSame(b.bytes, c.bytes)
    }

    @Test fun growsForLargeObjectsAndKeepsData() {
        val pool = FrameBufferPool()
        val a = pool.acquire()
        val big = ByteArray(FrameBufferPool.INITIAL_BYTES * 3) { (it * 7).toByte() }
        a.begin(-1) // unknown total length: grows while writing
        var o = 0
        while (o < big.size) { val n = minOf(4096, big.size - o); a.write(big, o, n); o += n }
        assertEquals(big.size, a.length)
        assertArrayEquals(big, a.bytes.copyOf(a.length))
    }

    @Test fun neverBlocksAndKeepsAtMostKeepArrays() {
        val pool = FrameBufferPool(keep = 2)
        val leases = List(6) { pool.acquire() } // nothing released yet: all new
        assertEquals(6L, pool.allocated)
        leases.forEach { it.release() }
        repeat(6) { pool.acquire() }
        assertEquals("only 2 kept for reuse", 2L, pool.reused)
    }

    @Test fun writeAfterReleaseFails() {
        val a = FrameBufferPool().acquire()
        a.release()
        val r = runCatching { a.write(ByteArray(4), 0, 4) }
        assertTrue(r.isFailure)
    }
}
