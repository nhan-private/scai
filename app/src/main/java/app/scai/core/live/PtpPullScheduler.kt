package app.scai.core.live

import app.scai.core.ptp.PtpRc
import java.util.zip.CRC32

/**
 * Reply classes of a PTP live-view request (GetObject 0xFFFFC002), live-view design §7.1.
 * Every class is counted, so real bodies show in the diagnostics export what they actually send.
 */
enum class ReplyClass {
    /** OK, a JPEG was found and it differs from the previous one. */
    FRAME_NEW,
    /** OK, but the same JPEG as the previous reply (fingerprint match). */
    FRAME_DUP,
    /** OK, but no JPEG could be located in the data. */
    NO_JPEG,
    /** DeviceBusy (0x2019). */
    BUSY,
    /** Any other non-OK response code: treated as "no frame yet", never as fatal. */
    NOT_READY,
    /** Transport exception or timeout, or SessionNotOpen. */
    HARD,
    ;

    val isEmpty: Boolean get() = this == FRAME_DUP || this == NO_JPEG || this == BUSY || this == NOT_READY

    companion object {
        fun ofCode(code: Int): ReplyClass = when (code) {
            PtpRc.DeviceBusy -> BUSY
            PtpRc.SessionNotOpen -> HARD
            else -> NOT_READY
        }
    }
}

/**
 * Cheap identity of a JPEG: its length plus a CRC32 of its first and last 256 bytes. Two different
 * camera frames practically never share it (sensor noise changes the entropy-coded tail); the
 * same frame returned twice always does.
 */
object FrameFingerprint {
    private const val EDGE = 256

    fun of(buf: ByteArray, off: Int, len: Int): Long {
        if (len <= 0) return 0L
        val crc = CRC32()
        val head = minOf(EDGE, len)
        crc.update(buf, off, head)
        if (len > head) {
            val tail = minOf(EDGE, len - head)
            crc.update(buf, off + len - tail, tail)
        }
        return (len.toLong() shl 32) xor crc.value
    }
}

/**
 * Adaptive pacing of PTP live-view requests (live-view design §7.2). Pure and clock-free: the
 * caller passes `System.nanoTime()` values, so the behaviour is unit-tested with synthetic time.
 *
 * - After a new frame the next request is sent immediately (bodies that block in GetObject until
 *   the next frame are served at their own rate).
 * - After an empty reply (duplicate, no JPEG, busy, other code) the first wait aims just before the
 *   next frame is due (95 % of the learned frame period [tcamMs]); later waits start at
 *   [MIN_WAIT_MS] and double up to a cap of half a frame period (4–50 ms).
 * - With no new frame for [IDLE_AFTER_MS] the cap rises to [IDLE_WAIT_MS] (a camera in playback or a
 *   menu is probed a few times per second, like before, not hammered).
 * - Transport failures back off 100 → 1600 ms; the caller ends the stream after [MAX_HARD].
 *
 * Replaces the fixed 60 ms (Busy) / 250 ms (any other code) waits, which capped live view at
 * exactly 4.0 fps whenever a body answered early requests with a non-Busy code (simulator E7), and
 * the zero-wait retry after a reply without JPEG (busy loop). All constants are starting values
 * [EST], not tuned on hardware.
 */
class PtpPullScheduler {
    /** Learned interval between new frames (EWMA), null until two new frames were seen. */
    var tcamMs: Double? = null
        private set
    var consecutiveHard = 0
        private set
    private var lastNewNs = 0L
    private var waitMs = MIN_WAIT_MS
    private var emptiesSinceNew = 0
    private var startNs = 0L
    /** Time requests waited for the session lock (other commands) since the last new frame. */
    private var lockWaitSinceNewNs = 0L

    /**
     * Delay in ms before the next request, after a reply of class [c] received at [nowNs].
     * [lockWaitNs] is how long this request waited for the session lock (a property read or a user
     * command): an interval stretched by such waits says nothing about the camera's frame rate and is
     * not learned (otherwise every slow property read made live view slower for a while).
     */
    fun onReply(c: ReplyClass, nowNs: Long, lockWaitNs: Long = 0L): Long {
        if (startNs == 0L) startNs = nowNs
        lockWaitSinceNewNs += lockWaitNs.coerceAtLeast(0L)
        return when (c) {
            ReplyClass.FRAME_NEW -> {
                if (lastNewNs != 0L) {
                    val ivNs = nowNs - lastNewNs
                    val iv = ivNs / 1e6
                    val stretched = lockWaitSinceNewNs > ivNs * MAX_LOCK_SHARE
                    if (iv in 0.5..MAX_PERIOD_MS && !stretched) tcamMs = tcamMs?.let { it * (1 - ALPHA) + iv * ALPHA } ?: iv
                }
                lastNewNs = nowNs; waitMs = MIN_WAIT_MS; emptiesSinceNew = 0; consecutiveHard = 0; lockWaitSinceNewNs = 0L
                0L
            }
            ReplyClass.HARD -> {
                consecutiveHard++
                minOf(HARD_BASE_MS shl (consecutiveHard - 1).coerceAtMost(4), HARD_MAX_MS)
            }
            else -> {
                consecutiveHard = 0
                emptiesSinceNew++
                val t = tcamMs
                if (emptiesSinceNew == 1 && t != null && lastNewNs != 0L) {
                    val untilDue = (lastNewNs + (t * DUE_FRACTION * 1e6).toLong() - nowNs) / 1_000_000L
                    if (untilDue >= MIN_WAIT_MS) return minOf(untilDue, MAX_WAIT_MS)
                }
                val d = waitMs
                waitMs = minOf(waitMs * 2, cap(nowNs))
                minOf(d, cap(nowNs))
            }
        }
    }

    private fun cap(nowNs: Long): Long {
        val since = (nowNs - (if (lastNewNs != 0L) lastNewNs else startNs)) / 1_000_000L
        if (since > IDLE_AFTER_MS) return IDLE_WAIT_MS
        return tcamMs?.let { (it / 2).toLong().coerceIn(4L, MAX_WAIT_MS) } ?: MAX_WAIT_MS
    }

    companion object {
        const val MIN_WAIT_MS = 2L
        const val MAX_WAIT_MS = 50L
        const val IDLE_AFTER_MS = 2_000L
        const val IDLE_WAIT_MS = 250L
        const val HARD_BASE_MS = 100L
        const val HARD_MAX_MS = 1_600L
        const val MAX_HARD = 5
        /** Minimum spacing of request starts: at most 200 requests per second. */
        const val MIN_INTERVAL_NS = 5_000_000L
        /** A repeated frame is still shown this often, so a static image is not mistaken for a stall. */
        const val DUP_KEEPALIVE_NS = 250_000_000L
        private const val ALPHA = 0.2
        private const val DUE_FRACTION = 0.95
        private const val MAX_PERIOD_MS = 1_000.0
        /** Intervals in which more than this share was spent waiting for the lock are not learned [EST]. */
        private const val MAX_LOCK_SHARE = 0.25
    }
}
