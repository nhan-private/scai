package app.scai.core.live

import app.scai.core.diag.RollingStats
import app.scai.core.ptp.PtpRc

/** Width/height from a JPEG's SOF marker (no decoding). Null if the header cannot be read. */
object JpegInfo {
    fun dimensions(buf: ByteArray, off: Int = 0, len: Int = buf.size - off): Pair<Int, Int>? {
        val end = off + len
        if (len < 4 || (buf[off].toInt() and 0xFF) != 0xFF || (buf[off + 1].toInt() and 0xFF) != 0xD8) return null
        var i = off + 2
        while (i + 3 < end) {
            if ((buf[i].toInt() and 0xFF) != 0xFF) { i++; continue }
            val marker = buf[i + 1].toInt() and 0xFF
            if (marker == 0xFF) { i++; continue }
            if (marker == 0xD8 || marker in 0xD0..0xD7 || marker == 0x01) { i += 2; continue }
            if (marker == 0xD9 || marker == 0xDA) return null // end of image / start of scan before any SOF
            val segLen = ((buf[i + 2].toInt() and 0xFF) shl 8) or (buf[i + 3].toInt() and 0xFF)
            // SOF0..SOF15 except DHT (C4), JPG (C8) and DAC (CC).
            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                if (i + 8 >= end) return null
                val h = ((buf[i + 5].toInt() and 0xFF) shl 8) or (buf[i + 6].toInt() and 0xFF)
                val w = ((buf[i + 7].toInt() and 0xFF) shl 8) or (buf[i + 8].toInt() and 0xFF)
                return if (w > 0 && h > 0) w to h else null
            }
            if (segLen < 2) return null
            i += 2 + segLen
        }
        return null
    }
}

/**
 * Measurements of the camera live-view request loop (diagnostics only; nothing here changes
 * behaviour). Thread-safe: updated by the live-view loop, read by the diagnostics report.
 */
class LiveViewMetrics(private val label: String = "PTP live view", private val pushed: Boolean = false) {
    private var startedAtMillis = 0L
    private var requests = 0L
    private var frames = 0L
    private var nonJpeg = 0L
    private var exceptions = 0L
    private val nonOk = LinkedHashMap<String, Long>()
    private var lockWaitTotalMicros = 0L
    private var lockWaitMaxMicros = 0L
    private var requestTotalMicros = 0L
    private var bytesTotal = 0L
    private var bytesMin = Long.MAX_VALUE
    private var bytesMax = 0L
    private var firstSize: Pair<Int, Int>? = null
    private var lastSize: Pair<Int, Int>? = null
    private var lastSizeCheckFrame = -1L
    private var retryWaitTotalMicros = 0L
    private var pacingWaitTotalMicros = 0L
    private val replies = LongArray(ReplyClass.entries.size)
    private var tcamMs: Double? = null
    private var propertyReads = 0L
    private var propertyReadMicros = 0L
    private var propertyDeferred = 0L
    private val requestStats = RollingStats()
    private val lockWaitStats = RollingStats()

    @Synchronized fun reset() {
        startedAtMillis = System.currentTimeMillis(); requests = 0; frames = 0; nonJpeg = 0; exceptions = 0; nonOk.clear()
        lockWaitTotalMicros = 0; lockWaitMaxMicros = 0; requestTotalMicros = 0; bytesTotal = 0; bytesMin = Long.MAX_VALUE; bytesMax = 0
        firstSize = null; lastSize = null; lastSizeCheckFrame = -1
        retryWaitTotalMicros = 0; pacingWaitTotalMicros = 0; replies.fill(0); tcamMs = null
        propertyReads = 0; propertyReadMicros = 0; propertyDeferred = 0; pool = null
        requestStats.reset(); lockWaitStats.reset()
    }

    /** One request: time spent waiting for the session lock and in the transaction. */
    @Synchronized fun request(lockWaitMicros: Long, requestMicros: Long) {
        if (startedAtMillis == 0L) startedAtMillis = System.currentTimeMillis()
        requests++
        lockWaitTotalMicros += lockWaitMicros; lockWaitMaxMicros = maxOf(lockWaitMaxMicros, lockWaitMicros)
        requestTotalMicros += requestMicros
        requestStats.add(requestMicros); lockWaitStats.add(lockWaitMicros)
    }

    /** Time the loop spent in its back-off delay after a failed request (measured, not assumed). */
    @Synchronized fun retryWait(micros: Long) { retryWaitTotalMicros += micros }

    /** Time spent holding to the minimum request spacing (not a retry). */
    @Synchronized fun pacingWait(micros: Long) { pacingWaitTotalMicros += micros }

    @Volatile private var pool: FrameBufferPool? = null

    /** The receive-buffer pool of the running stream (its counters appear in [counters]). */
    fun attachPool(p: FrameBufferPool) { pool = p }

    /** A full property-table read made while live view was running. */
    @Synchronized fun propertyRead(micros: Long) { propertyReads++; propertyReadMicros += micros }

    /** An event-driven property refresh that was held back to keep live view flowing. */
    @Synchronized fun propertyRefreshDeferred() { propertyDeferred++ }

    /** One classified reply; [tcamMs] is the scheduler's current frame-period estimate. */
    @Synchronized fun reply(c: ReplyClass, tcamMs: Double?) { replies[c.ordinal]++; this.tcamMs = tcamMs }

    @Synchronized fun counters(): LiveViewCounters? {
        if (requests == 0L) return null
        val size = lastSize ?: firstSize
        return LiveViewCounters(
            elapsedMillis = (System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0),
            requests = requests, frames = frames, nonJpeg = nonJpeg, notOk = nonOk.values.sum(), exceptions = exceptions,
            lockWaitTotalMicros = lockWaitTotalMicros, requestTotalMicros = requestTotalMicros, retryWaitTotalMicros = retryWaitTotalMicros,
            requestP50Micros = requestStats.percentile(50.0), requestP95Micros = requestStats.percentile(95.0),
            lockWaitP95Micros = lockWaitStats.percentile(95.0),
            meanObjectBytes = if (frames + nonJpeg > 0) bytesTotal / (frames + nonJpeg) else 0,
            frameWidth = size?.first ?: 0, frameHeight = size?.second ?: 0,
            replies = ReplyClass.entries.associateWith { replies[it.ordinal] }.filterValues { it > 0 },
            pacingWaitTotalMicros = pacingWaitTotalMicros, framePeriodMs = tcamMs,
            propertyReads = propertyReads, propertyReadTotalMicros = propertyReadMicros, propertyRefreshesDeferred = propertyDeferred,
            receiveBuffersAllocated = pool?.allocated ?: 0, receiveBuffersReused = pool?.reused ?: 0,
            pushed = pushed,
        )
    }

    @Synchronized fun exception() { exceptions++ }

    @Synchronized fun notOk(code: Int) {
        val k = "0x%04X %s".format(code, PtpRc.name(code)); nonOk[k] = (nonOk[k] ?: 0L) + 1
    }

    /** Data arrived but contained no JPEG the parser could locate. */
    @Synchronized fun noJpeg(bytes: Int) { nonJpeg++; bytesTotal += bytes }

    /** A frame was extracted: [bytes] of the whole object; the JPEG size is read occasionally. */
    @Synchronized fun frame(buf: ByteArray, objectBytes: Int, jpegOff: Int, jpegLen: Int) {
        frames++
        bytesTotal += objectBytes; bytesMin = minOf(bytesMin, objectBytes.toLong()); bytesMax = maxOf(bytesMax, objectBytes.toLong())
        // Reading the SOF header is cheap; do it for the first frame and then every 100th.
        if (firstSize == null || frames - lastSizeCheckFrame >= 100) {
            lastSizeCheckFrame = frames
            JpegInfo.dimensions(buf, jpegOff, jpegLen)?.let { if (firstSize == null) firstSize = it; lastSize = it }
        }
    }

    /** One line for the in-app Info card. */
    @Synchronized fun summary(): String? {
        if (requests == 0L) return null
        val size = (lastSize ?: firstSize)?.let { "${it.first}×${it.second}" } ?: "?"
        return "$label: JPEG $size · request %.1f ms (lock wait %.1f ms) · non-JPEG %d · not-OK %d"
            .format(requestTotalMicros / requests / 1000.0, lockWaitTotalMicros / requests / 1000.0, nonJpeg, nonOk.values.sum())
    }

    @Synchronized fun report(): String = buildString {
        if (requests == 0L) { appendLine("  (no live-view requests yet)"); return@buildString }
        val secs = ((System.currentTimeMillis() - startedAtMillis) / 1000.0).coerceAtLeast(0.001)
        appendLine("  requests %d · frames %d (%.1f/s over %.0f s) · non-JPEG replies %d · not-OK replies %s · exceptions %d"
            .format(requests, frames, frames / secs, secs, nonJpeg, if (nonOk.isEmpty()) "0" else nonOk.toString(), exceptions))
        appendLine("  per request: mean lock wait %d µs (max %d µs) · mean transaction %d µs (p50 %s, p95 %s µs) · retry wait total %d ms"
            .format(lockWaitTotalMicros / requests, lockWaitMaxMicros, requestTotalMicros / requests,
                requestStats.percentile(50.0) ?: "?", requestStats.percentile(95.0) ?: "?", retryWaitTotalMicros / 1000))
        if (replies.any { it > 0 }) appendLine("  reply classes: " + ReplyClass.entries.filter { replies[it.ordinal] > 0 }.joinToString(" · ") { "${it.name} ${replies[it.ordinal]}" } +
            (tcamMs?.let { " · learned frame period %.1f ms".format(it) } ?: "") + " · pacing wait total %d ms".format(pacingWaitTotalMicros / 1000))
        if (propertyReads > 0) appendLine("  property-table reads during live view %d (total %d ms) · coalesced %d".format(propertyReads, propertyReadMicros / 1000, propertyDeferred))
        if (frames > 0) appendLine("  object bytes min/mean/max %d/%d/%d · JPEG size first %s, latest %s"
            .format(bytesMin, bytesTotal / (frames + nonJpeg), bytesMax, firstSize?.let { "${it.first}×${it.second}" } ?: "?", lastSize?.let { "${it.first}×${it.second}" } ?: "?"))
    }
}
