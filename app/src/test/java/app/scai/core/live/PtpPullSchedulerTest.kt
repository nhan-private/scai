package app.scai.core.live

import app.scai.core.ptp.PtpRc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure scheduler tests with synthetic time (ms → ns). */
class PtpPullSchedulerTest {
    private fun ms(v: Long) = v * 1_000_000L

    @Test fun codesAreClassified() {
        assertEquals(ReplyClass.BUSY, ReplyClass.ofCode(PtpRc.DeviceBusy))
        assertEquals(ReplyClass.NOT_READY, ReplyClass.ofCode(PtpRc.GeneralError))
        assertEquals(ReplyClass.NOT_READY, ReplyClass.ofCode(0xA123))
        assertEquals(ReplyClass.HARD, ReplyClass.ofCode(PtpRc.SessionNotOpen))
    }

    @Test fun newFrameMeansAskAgainImmediately() {
        val s = PtpPullScheduler()
        assertEquals(0L, s.onReply(ReplyClass.FRAME_NEW, ms(1000)))
        assertEquals(0L, s.onReply(ReplyClass.FRAME_NEW, ms(1033)))
        assertEquals(33.0, s.tcamMs!!, 0.01)
    }

    @Test fun emptyRepliesWithoutAPeriodDoubleFromTwoToFifty() {
        val s = PtpPullScheduler()
        s.onReply(ReplyClass.FRAME_NEW, ms(1000))
        val waits = (1..7).map { s.onReply(ReplyClass.NOT_READY, ms(1000L + it)) }
        assertEquals(listOf(2L, 4L, 8L, 16L, 32L, 50L, 50L), waits)
    }

    @Test fun firstEmptyWaitAimsJustBeforeTheNextFrame() {
        val s = PtpPullScheduler()
        var t = 1000L
        repeat(5) { s.onReply(ReplyClass.FRAME_NEW, ms(t)); t += 33 }
        val lastNew = t - 33
        // Early request answered 1 ms after the frame: wait until 95 % of the period.
        val w = s.onReply(ReplyClass.NOT_READY, ms(lastNew + 1))
        assertEquals(30L, w) // 0.95 × 33 = 31.35 ms after the frame, minus the 1 ms already passed
        // Then short steps, capped at half the period.
        assertEquals(listOf(2L, 4L, 8L, 16L, 16L), (1..5).map { s.onReply(ReplyClass.BUSY, ms(lastNew + 31 + it)) })
    }

    @Test fun anyEmptyClassUsesTheSamePacing() {
        for (c in listOf(ReplyClass.FRAME_DUP, ReplyClass.NO_JPEG, ReplyClass.BUSY, ReplyClass.NOT_READY)) {
            val s = PtpPullScheduler(); s.onReply(ReplyClass.FRAME_NEW, ms(1000))
            assertEquals(c.name, 2L, s.onReply(c, ms(1001)))
            assertTrue(c.isEmpty)
        }
    }

    @Test fun idleCameraIsProbedSlowly() {
        val s = PtpPullScheduler(); s.onReply(ReplyClass.FRAME_NEW, ms(1000))
        var last = 0L
        for (i in 1..40) last = s.onReply(ReplyClass.NOT_READY, ms(4000L + i))
        assertEquals(PtpPullScheduler.IDLE_WAIT_MS, last)
        // A new frame resets everything.
        assertEquals(0L, s.onReply(ReplyClass.FRAME_NEW, ms(5000)))
        assertEquals(2L, s.onReply(ReplyClass.NOT_READY, ms(5001)))
    }

    @Test fun hardFailuresBackOffAndCount() {
        val s = PtpPullScheduler()
        val waits = (1..6).map { s.onReply(ReplyClass.HARD, ms(1000L * it)) }
        assertEquals(listOf(100L, 200L, 400L, 800L, 1600L, 1600L), waits)
        assertEquals(6, s.consecutiveHard)
        s.onReply(ReplyClass.NOT_READY, ms(9000))
        assertEquals(0, s.consecutiveHard)
    }

    /** Phase 07: a frame interval stretched by a property read holding the session lock is not learned. */
    @Test fun lockWaitsDoNotStretchTheLearnedPeriod() {
        val s = PtpPullScheduler()
        var t = 1000L
        repeat(10) { s.onReply(ReplyClass.FRAME_NEW, ms(t)); t += 33 }
        val before = s.tcamMs!!
        // Next frame arrives 133 ms later because the request waited 100 ms for a property read.
        s.onReply(ReplyClass.FRAME_NEW, ms(t + 100), lockWaitNs = ms(100))
        assertEquals(before, s.tcamMs!!, 0.001)
        // An ordinary longer interval (camera slowed down) is still learned.
        s.onReply(ReplyClass.FRAME_NEW, ms(t + 166), lockWaitNs = ms(1))
        assertTrue(s.tcamMs!! > before)
    }

    @Test fun longPausesDoNotCorruptThePeriod() {
        val s = PtpPullScheduler()
        s.onReply(ReplyClass.FRAME_NEW, ms(1000))
        s.onReply(ReplyClass.FRAME_NEW, ms(5000)) // 4 s gap (e.g. capture download)
        assertNull(s.tcamMs)
    }

    @Test fun fingerprintSeparatesFramesAndMatchesRepeats() {
        val a = ByteArray(4000) { (it * 7).toByte() }
        val b = a.copyOf().also { it[3990] = 1 }
        assertEquals(FrameFingerprint.of(a, 0, a.size), FrameFingerprint.of(a.copyOf(), 0, a.size))
        assertNotEquals(FrameFingerprint.of(a, 0, a.size), FrameFingerprint.of(b, 0, b.size))
        assertNotEquals(FrameFingerprint.of(a, 0, 3000), FrameFingerprint.of(a, 0, 3001))
        assertEquals(0L, FrameFingerprint.of(a, 0, 0))
    }
}
