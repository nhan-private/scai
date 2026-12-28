package app.scai.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveViewHealthTest {
    private fun phase(
        wanted: Boolean = true, connected: Boolean = true, supported: Boolean = true, external: Boolean = false,
        now: Long = 10_000, started: Long = 9_000, last: Long? = 9_900, recovering: Boolean = false, failed: Boolean = false, photo: Long? = null,
    ) = LiveViewHealth.phase(wanted, connected, supported, external, now, started, last, recovering, failed, photo)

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

    @Test fun aPhotoOnTheSameLinkPausesThePictureInsteadOfStallingIt() {
        assertEquals("a small photo passes unnoticed", LiveViewPhase.LIVE, phase(now = 60_000, last = 59_500, photo = 60_000))
        assertEquals(LiveViewPhase.PAUSED, phase(now = 60_000, last = 59_100, photo = 60_000))
        assertEquals("a RAW file over Wi-Fi", LiveViewPhase.PAUSED, phase(now = 60_000, last = 44_400, photo = 60_000))
        assertEquals("between the RAW and the JPEG file", LiveViewPhase.PAUSED, phase(now = 60_000, last = 44_400, photo = 58_500))
        assertEquals("the picture does not come back", LiveViewPhase.STALLED, phase(now = 60_000, last = 44_400, photo = 60_000 - LiveViewHealth.STALL_MS - 1))
        assertEquals("it is back", LiveViewPhase.LIVE, phase(now = 60_000, last = 59_900, photo = 59_000))
        assertEquals("what stops it later is not the photo", LiveViewPhase.LIVE, phase(now = 60_000, last = 59_200, photo = 59_000))
        assertEquals("no picture yet", LiveViewPhase.STARTING, phase(now = 60_000, started = 50_000, last = null, photo = 60_000))
        assertEquals("real trouble is still named", LiveViewPhase.RECOVERING, phase(now = 60_000, last = 44_400, photo = 60_000, recovering = true))
    }
}
