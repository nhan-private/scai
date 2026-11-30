package app.scai.core.camera

import app.scai.core.camera.MovieStateTracker.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieStateTrackerTest {
    private var now = 1_000L
    private fun MovieStateTracker.see(v: Long?, advance: Long = 100): Event? { now += advance; return observe(v, now) }

    @Test fun learnsTheMappingFromSCAIsOwnCommands() {
        val t = MovieStateTracker()
        assertNull(t.see(0x10))
        t.commandSent(start = true, nowMs = now)
        assertNull(t.see(0x10)) // not changed yet
        assertEquals(Event.CONFIRMED_START, t.see(0x20))
        assertEquals(MovieStateTracker.Mapping(idle = 0x10, recording = 0x20), t.mapping)
        assertEquals(true, t.recordingNow)
        t.commandSent(start = false, nowMs = now)
        assertEquals(Event.CONFIRMED_STOP, t.see(0x10))
        assertEquals(false, t.recordingNow)
    }

    @Test fun cameraButtonIsFollowedOnlyAfterLearning() {
        val t = MovieStateTracker()
        t.see(0)
        assertEquals("meaning unknown yet", Event.UNKNOWN_CHANGE, t.see(1))
        assertNull(t.recordingNow)
        t.see(0)
        t.commandSent(true, now); t.see(1)
        t.commandSent(false, now); t.see(0)
        assertEquals(Event.CAMERA_STARTED, t.see(1))
        assertEquals(Event.CAMERA_STOPPED, t.see(0))
        assertEquals(Event.UNKNOWN_CHANGE, t.see(7)) // a third value is never guessed
    }

    @Test fun unchangedValueAfterACommandIsNotConfirmed() {
        val t = MovieStateTracker(confirmTimeoutMs = 1000)
        t.see(0x10)
        t.commandSent(true, now)
        assertNull(t.see(0x10, advance = 500))
        assertEquals(Event.NOT_CONFIRMED, t.see(0x10, advance = 600))
        assertFalse(t.learned)
    }

    @Test fun cameraWithoutThePropertyCanNeverConfirm() {
        val t = MovieStateTracker(confirmTimeoutMs = 1000)
        t.commandSent(true, now)
        assertNull(t.see(null))
        assertEquals(Event.NOT_CONFIRMED, t.see(null, advance = 2000))
        assertNull(t.recordingNow)
    }

    @Test fun learnedMappingSurvivesReconnectionForTheSameCamera() {
        val key = "ILME-FX30#TEST${System.nanoTime()}"
        val a = MovieStateTracker(cameraKey = key)
        a.see(3); a.commandSent(true, now); a.see(9)
        val b = MovieStateTracker(cameraKey = key) // new session after reconnect
        assertTrue(b.learned)
        b.see(9)
        assertEquals("camera still recording at reconnect", true, b.recordingNow)
        assertFalse(MovieStateTracker(cameraKey = "$key-other").learned)
        MovieStateTracker.forget(key)
    }

    @Test fun alreadyInTargetStateConfirmsImmediately() {
        val key = "K${System.nanoTime()}"
        val a = MovieStateTracker(cameraKey = key); a.see(0); a.commandSent(true, now); a.see(1)
        val b = MovieStateTracker(cameraKey = key)
        b.see(1)
        b.commandSent(true, now)
        assertEquals(Event.CONFIRMED_START, b.see(1))
        MovieStateTracker.forget(key)
    }
}
