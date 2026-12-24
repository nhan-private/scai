package app.scai.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveViewHealthTest {
    private fun phase(
        wanted: Boolean = true, connected: Boolean = true, supported: Boolean = true, external: Boolean = false,
        now: Long = 10_000, started: Long = 9_000, last: Long? = 9_900, recovering: Boolean = false, failed: Boolean = false,
    ) = LiveViewHealth.phase(wanted, connected, supported, external, now, started, last, recovering, failed)

    @Test fun phases() {
        assertEquals(LiveViewPhase.OFF, phase(wanted = false))
        assertEquals(LiveViewPhase.EXTERNAL, phase(external = true))
        assertEquals(LiveViewPhase.NO_CAMERA, phase(connected = false))
        assertEquals(LiveViewPhase.UNSUPPORTED, phase(supported = false))
        assertEquals(LiveViewPhase.FAILED, phase(failed = true))
        assertEquals(LiveViewPhase.RECOVERING, phase(recovering = true))
        assertEquals(LiveViewPhase.LIVE, phase())
    }

    @Test fun staleFrameIsStalledNotLive() {
        assertEquals(LiveViewPhase.LIVE, phase(started = 5_000, last = 10_000 - LiveViewHealth.STALL_MS + 1))
        assertEquals(LiveViewPhase.STALLED, phase(started = 5_000, last = 10_000 - LiveViewHealth.STALL_MS - 1))
    }

    @Test fun waitingForFirstFrameTimesOutToStalled() {
        assertEquals(LiveViewPhase.STARTING, phase(last = null, started = 9_000))
        // A frame from before this start does not count.
        assertEquals(LiveViewPhase.STARTING, phase(last = 8_000, started = 9_000))
        assertEquals(LiveViewPhase.STALLED, phase(last = null, started = 10_000 - LiveViewHealth.FIRST_FRAME_MS - 1))
    }
}
