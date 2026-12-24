package app.scai.core.log

import app.scai.core.ptp.PtpDataSink
import app.scai.core.ptp.PtpEventData
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpResponse
import app.scai.core.ptp.PtpTransport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One PTP transaction or event, as seen on the wire. */
data class TraceEntry(
    val timeMillis: Long,
    val direction: Direction,
    val code: Int,
    val params: List<Long>,
    val responseCode: Int?,
    val bytesOut: Int,
    val bytesIn: Long,
    val durationMicros: Long,
    val error: String? = null,
) {
    enum class Direction { TRANSACTION, EVENT }

    override fun toString(): String = buildString {
        append(SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timeMillis))).append(' ')
        if (direction == Direction.EVENT) {
            append("EVT 0x%04X".format(code))
            if (params.isNotEmpty()) append(params.joinToString(",", " [", "]") { "0x%X".format(it) })
            return@buildString
        }
        append("OP  0x%04X".format(code))
        if (params.isNotEmpty()) append(params.joinToString(",", "(", ")") { "0x%X".format(it) })
        append(" -> ").append(responseCode?.let { PtpRc.name(it) } ?: "—")
        if (bytesOut > 0) append(" out=").append(bytesOut)
        if (bytesIn > 0) append(" in=").append(bytesIn)
        append(" ").append(durationMicros / 1000.0).append("ms")
        if (error != null) append(" ERROR ").append(error)
    }
}

/**
 * Ring buffer of PTP traffic for field debugging on real cameras (e.g. FX30 bring-up).
 * High-rate polling (live-view frames, property polls) would flood the buffer, so repeated
 * successful transactions of a [summarised] operation are only counted, never dropped silently:
 * the count appears in [summary].
 */
/**
 * Running statistics for one operation (all transactions, including summarised repeats).
 * Durations are kept in a bounded window of recent samples for percentiles.
 */
class OpStats(val key: String) {
    var count = 0L; private set
    var failures = 0L; private set
    /** Response codes other than OK (or "exception") → count. */
    val failureCodes = LinkedHashMap<String, Long>()
    var totalMicros = 0L; private set
    var minMicros = Long.MAX_VALUE; private set
    var maxMicros = 0L; private set
    var totalBytesIn = 0L; private set
    var minBytesIn = Long.MAX_VALUE; private set
    var maxBytesIn = 0L; private set
    private var firstAtMillis = 0L
    private var lastAtMillis = 0L
    private val recent = LongArray(WINDOW)
    private var recentCount = 0

    fun add(e: TraceEntry) {
        count++
        val failed = e.error != null || (e.responseCode != null && e.responseCode != PtpRc.OK)
        if (failed) {
            failures++
            val k = e.error?.let { "exception" } ?: "0x%04X %s".format(e.responseCode, PtpRc.name(e.responseCode!!))
            failureCodes[k] = (failureCodes[k] ?: 0L) + 1
        }
        totalMicros += e.durationMicros
        minMicros = minOf(minMicros, e.durationMicros); maxMicros = maxOf(maxMicros, e.durationMicros)
        totalBytesIn += e.bytesIn
        minBytesIn = minOf(minBytesIn, e.bytesIn); maxBytesIn = maxOf(maxBytesIn, e.bytesIn)
        if (firstAtMillis == 0L) firstAtMillis = e.timeMillis
        lastAtMillis = e.timeMillis
        recent[recentCount % WINDOW] = e.durationMicros
        recentCount++
    }

    val meanMicros: Long get() = if (count > 0) totalMicros / count else 0
    val meanBytesIn: Long get() = if (count > 0) totalBytesIn / count else 0

    /** Percentile (0..100) of the recent window of durations. */
    fun percentileMicros(p: Int): Long {
        val n = minOf(recentCount, WINDOW)
        if (n == 0) return 0
        val sorted = recent.copyOf(n).also { it.sort() }
        return sorted[((p / 100.0) * (n - 1)).toInt().coerceIn(0, n - 1)]
    }

    /** Mean time between consecutive completions (≈ the period of a repeated operation such as live view). */
    val meanIntervalMillis: Long get() = if (count > 1) (lastAtMillis - firstAtMillis) / (count - 1) else 0

    fun line(): String = buildString {
        append("  %-22s n=%-6d".format(key, count))
        append(" time µs min/mean/p95/max %d/%d/%d/%d".format(if (count > 0) minMicros else 0, meanMicros, percentileMicros(95), maxMicros))
        if (totalBytesIn > 0) append(" · in B min/mean/max %d/%d/%d".format(minBytesIn, meanBytesIn, maxBytesIn))
        if (count > 1) append(" · every %d ms".format(meanIntervalMillis))
        if (failures > 0) append(" · failures %d %s".format(failures, failureCodes))
    }

    companion object { const val WINDOW = 512 }
}

class ProtocolTrace(private val capacity: Int = 2000) {
    private val lock = Any()
    private val ring = ArrayDeque<TraceEntry>(capacity)
    private val counts = HashMap<String, Long>()
    private val stats = LinkedHashMap<String, OpStats>()

    @Volatile var enabled: Boolean = true

    /** (opcode, first param) pairs whose successful repeats are counted instead of stored. */
    private val summarised = HashSet<Pair<Int, Long?>>()

    fun summarise(op: Int, firstParam: Long? = null) = synchronized(lock) { summarised += op to firstParam }

    fun record(e: TraceEntry) {
        if (!enabled) return
        synchronized(lock) {
            // Statistics cover every transaction, including the summarised repeats below.
            if (e.direction == TraceEntry.Direction.TRANSACTION) {
                val sk = "0x%04X%s".format(e.code, e.params.firstOrNull()?.let { "(0x%X)".format(it) } ?: "")
                stats.getOrPut(sk) { OpStats(sk) }.add(e)
            }
            val key = e.code to e.params.firstOrNull()
            val quiet = e.direction == TraceEntry.Direction.TRANSACTION && e.error == null && e.responseCode == PtpRc.OK &&
                (key in summarised || (e.code to null) in summarised)
            if (quiet) {
                val k = "0x%04X%s".format(e.code, e.params.firstOrNull()?.let { "(0x%X)".format(it) } ?: "")
                val n = (counts[k] ?: 0L) + 1
                counts[k] = n
                if (n > 1) return // keep the first occurrence for reference
            }
            if (ring.size >= capacity) ring.removeFirst()
            ring.addLast(e)
        }
    }

    fun snapshot(): List<TraceEntry> = synchronized(lock) { ring.toList() }

    fun summary(): Map<String, Long> = synchronized(lock) { HashMap(counts) }

    fun clear() = synchronized(lock) { ring.clear(); counts.clear(); stats.clear() }

    /** Statistics snapshot as text lines (one per operation, most frequent first). */
    fun statsLines(): List<String> = synchronized(lock) { stats.values.sortedByDescending { it.count }.map { it.line() } }

    /** Statistics of one operation (e.g. live view: GetObject with the live-view handle), or null. */
    fun stats(op: Int, firstParam: Long? = null): OpStats? = synchronized(lock) {
        stats["0x%04X%s".format(op, firstParam?.let { "(0x%X)".format(it) } ?: "")]
    }

    fun dump(): String = buildString {
        val lines = statsLines()
        if (lines.isNotEmpty()) {
            appendLine("Per-operation statistics (all transactions):")
            lines.forEach { appendLine(it) }
        }
        val s = summary()
        if (s.isNotEmpty()) {
            appendLine("Repeated successful operations (counted, first one kept):")
            s.entries.sortedByDescending { it.value }.forEach { appendLine("  ${it.key} × ${it.value}") }
        }
        snapshot().forEach { appendLine(it.toString()) }
    }
}

/** Decorator that records every transaction/event of [inner] into [trace]. Behaviour is unchanged. */
class TracingPtpTransport(private val inner: PtpTransport, private val trace: ProtocolTrace) : PtpTransport {
    override val description: String get() = inner.description
    override val isOpen: Boolean get() = inner.isOpen
    override val linkInfo: String? get() = inner.linkInfo
    override val linkSpeed: app.scai.core.ptp.LinkSpeed get() = inner.linkSpeed

    override fun transaction(op: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
        val start = System.nanoTime()
        var bytesIn = 0L
        val countingSink = sink?.let { s ->
            object : PtpDataSink {
                override fun begin(totalLength: Long) = s.begin(totalLength)
                override fun write(buf: ByteArray, off: Int, len: Int) { bytesIn += len; s.write(buf, off, len) }
            }
        }
        try {
            val r = inner.transaction(op, params, dataOut, countingSink, timeoutMs)
            trace.record(TraceEntry(System.currentTimeMillis(), TraceEntry.Direction.TRANSACTION, op, params.toList(), r.code,
                dataOut?.size ?: 0, bytesIn, (System.nanoTime() - start) / 1000))
            return r
        } catch (e: Exception) {
            trace.record(TraceEntry(System.currentTimeMillis(), TraceEntry.Direction.TRANSACTION, op, params.toList(), null,
                dataOut?.size ?: 0, bytesIn, (System.nanoTime() - start) / 1000, e.message ?: e.javaClass.simpleName))
            throw e
        }
    }

    override fun pollEvent(timeoutMs: Int): PtpEventData? {
        val ev = inner.pollEvent(timeoutMs) ?: return null
        trace.record(TraceEntry(System.currentTimeMillis(), TraceEntry.Direction.EVENT, ev.code, ev.params.toList(), null, 0, 0, 0))
        return ev
    }

    override fun resetTransactions() = inner.resetTransactions()
    override fun close() = inner.close()
}
