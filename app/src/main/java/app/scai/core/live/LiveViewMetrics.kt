package app.scai.core.live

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
class LiveViewMetrics {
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

    @Synchronized fun reset() {
        startedAtMillis = System.currentTimeMillis(); requests = 0; frames = 0; nonJpeg = 0; exceptions = 0; nonOk.clear()
        lockWaitTotalMicros = 0; lockWaitMaxMicros = 0; requestTotalMicros = 0; bytesTotal = 0; bytesMin = Long.MAX_VALUE; bytesMax = 0
        firstSize = null; lastSize = null; lastSizeCheckFrame = -1
    }

    /** One request: time spent waiting for the session lock and in the transaction. */
    @Synchronized fun request(lockWaitMicros: Long, requestMicros: Long) {
        if (startedAtMillis == 0L) startedAtMillis = System.currentTimeMillis()
        requests++
        lockWaitTotalMicros += lockWaitMicros; lockWaitMaxMicros = maxOf(lockWaitMaxMicros, lockWaitMicros)
        requestTotalMicros += requestMicros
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
        return "PTP live view: JPEG $size · request %.1f ms (lock wait %.1f ms) · non-JPEG %d · not-OK %d"
            .format(requestTotalMicros / requests / 1000.0, lockWaitTotalMicros / requests / 1000.0, nonJpeg, nonOk.values.sum())
    }

    @Synchronized fun report(): String = buildString {
        if (requests == 0L) { appendLine("  (no live-view requests yet)"); return@buildString }
        val secs = ((System.currentTimeMillis() - startedAtMillis) / 1000.0).coerceAtLeast(0.001)
        appendLine("  requests %d · frames %d (%.1f/s over %.0f s) · non-JPEG replies %d · not-OK replies %s · exceptions %d"
            .format(requests, frames, frames / secs, secs, nonJpeg, if (nonOk.isEmpty()) "0" else nonOk.toString(), exceptions))
        appendLine("  per request: mean lock wait %d µs (max %d µs) · mean transaction %d µs"
            .format(lockWaitTotalMicros / requests, lockWaitMaxMicros, requestTotalMicros / requests))
        if (frames > 0) appendLine("  object bytes min/mean/max %d/%d/%d · JPEG size first %s, latest %s"
            .format(bytesMin, bytesTotal / (frames + nonJpeg), bytesMax, firstSize?.let { "${it.first}×${it.second}" } ?: "?", lastSize?.let { "${it.first}×${it.second}" } ?: "?"))
    }
}
