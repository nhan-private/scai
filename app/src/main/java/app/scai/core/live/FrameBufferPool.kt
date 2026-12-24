package app.scai.core.live

import app.scai.core.ptp.PtpDataSink
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Reusable receive buffers for live-view objects (design §6, WP5).
 *
 * Each [acquire] returns a new [Lease] over a pooled byte array that the PTP data phase is written
 * into directly (no ByteArrayOutputStream, no toByteArray copy). Ownership rules:
 * - Exactly one party owns a lease at a time: the receive loop until it hands the frame on, then the
 *   pipeline until the frame is decoded or dropped.
 * - [Lease.release] returns the array to the pool. It is idempotent per lease, so a late or repeated
 *   release can never hand the same array to two owners.
 * - A lease that is never released (a consumer that does not know about pooling) is simply garbage
 *   collected; the pool then allocates a new array. The pool never blocks and never runs dry.
 */
class FrameBufferPool(private val keep: Int = DEFAULT_KEEP) {
    private val free = ArrayDeque<ByteArray>()
    private val allocations = AtomicLong()
    private val reuses = AtomicLong()

    /** Arrays allocated so far (flat in steady state when consumers release). */
    val allocated: Long get() = allocations.get()

    /** Acquisitions served from the pool. */
    val reused: Long get() = reuses.get()

    fun acquire(): Lease {
        val arr = synchronized(free) { free.removeLastOrNull() }
        if (arr != null) reuses.incrementAndGet()
        return Lease(arr ?: ByteArray(INITIAL_BYTES).also { allocations.incrementAndGet() })
    }

    private fun giveBack(arr: ByteArray) {
        synchronized(free) { if (free.size < keep) free.addLast(arr) }
    }

    /** One use of a pooled array; also the [PtpDataSink] the data phase writes into. */
    inner class Lease internal constructor(arr: ByteArray) : PtpDataSink {
        private val released = AtomicBoolean(false)
        /** Current backing array (may be replaced by a larger one while receiving). */
        var bytes: ByteArray = arr; private set
        /** Valid bytes in [bytes]. */
        var length: Int = 0; private set

        override fun begin(totalLength: Long) {
            length = 0
            if (totalLength in 1..MAX_BYTES && totalLength > bytes.size) grow(totalLength.toInt())
        }

        override fun write(buf: ByteArray, off: Int, len: Int) {
            check(!released.get()) { "write after release" }
            if (length + len > bytes.size) grow(maxOf(length + len, bytes.size * 2).coerceAtMost(MAX_BYTES.toInt()).coerceAtLeast(length + len))
            System.arraycopy(buf, off, bytes, length, len)
            length += len
        }

        private fun grow(min: Int) {
            allocations.incrementAndGet()
            bytes = bytes.copyOf(min)
        }

        val isReleased: Boolean get() = released.get()

        /**
         * For readers that fill the array themselves (e.g. the Remote API stream parser): returns an
         * array of at least [n] bytes and sets [length] to [n]. Contents are not preserved.
         */
        fun ensureCapacity(n: Int): ByteArray {
            check(!released.get()) { "use after release" }
            if (bytes.size < n) { allocations.incrementAndGet(); bytes = ByteArray(n) }
            length = n
            return bytes
        }

        /** Returns the array to the pool; later calls do nothing. */
        fun release() {
            if (released.compareAndSet(false, true)) giveBack(bytes)
        }
    }

    companion object {
        /** Arrays kept for reuse: one being received, one waiting, one being decoded (+1 spare). */
        const val DEFAULT_KEEP = 4
        /** Typical Sony live-view object is 60–400 KB [EST]; arrays grow on demand. */
        const val INITIAL_BYTES = 256 * 1024
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}
