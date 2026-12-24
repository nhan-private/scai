package app.scai.core.diag

/**
 * Last-N sample window with percentiles (diagnostics only). Thread-safe. Values are whatever unit
 * the caller records (µs for request times).
 */
class RollingStats(private val capacity: Int = 256) {
    init { require(capacity > 0) }
    private val values = LongArray(capacity)
    private var size = 0
    private var next = 0
    private var total = 0L

    @Synchronized fun add(v: Long) {
        values[next] = v; next = (next + 1) % capacity
        if (size < capacity) size++
        total++
    }

    @Synchronized fun reset() { size = 0; next = 0; total = 0 }

    /** Samples recorded since the last reset (not only those still in the window). */
    @Synchronized fun count(): Long = total

    /** Nearest-rank percentile of the window, [p] in 0..100; null when empty. */
    @Synchronized fun percentile(p: Double): Long? {
        if (size == 0) return null
        val sorted = values.copyOf(size).also { it.sort() }
        val rank = kotlin.math.ceil(p.coerceIn(0.0, 100.0) / 100.0 * size).toInt().coerceIn(1, size)
        return sorted[rank - 1]
    }
}
