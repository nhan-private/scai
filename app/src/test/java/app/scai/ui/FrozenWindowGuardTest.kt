package app.scai.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window of Android 10 that is announced as drawn but never drawn again. The real thing is checked on an emulated phone. */
class FrozenWindowGuardTest {
    private var time = 0L
    private val waiting = ArrayList<Pair<Long, () -> Unit>>()
    private var visible = true
    private var renewed = 0
    private val guard = FrozenWindowGuard(now = { time }, later = { ms, run -> waiting += (time + ms) to run }, visible = { visible }, renew = { renewed++ })

    private fun pass(ms: Long) {
        val end = time + ms
        while (true) {
            val next = waiting.filter { it.first <= end }.minByOrNull { it.first } ?: break
            waiting -= next; time = maxOf(time, next.first); next.second()
        }
        time = end
    }

    @Test fun aWindowThatIsDrawnIsLeftAlone() {
        repeat(600) { guard.announced(); guard.drawn(); pass(16); assertTrue("one check waits at a time", waiting.size <= 1) }
        pass(5_000)
        assertEquals(0, renewed)
        assertEquals("nothing goes on at rest", 0, waiting.size)
    }

    @Test fun aWindowThatIsNoLongerDrawnGetsANewSurface() {
        repeat(60) { guard.announced(); guard.drawn(); pass(16) }
        guard.announced() // Android announces the next drawing and leaves it out, once: nothing asks again while a drawing is outstanding
        pass(FrozenWindowGuard.LIMIT_MS * 2)
        assertEquals(1, renewed)
        guard.announced(); guard.drawn(); pass(5_000)
        assertEquals("drawn again", 1, renewed)
    }

    @Test fun itIsTriedAgainWhenTheFirstNewSurfaceDidNotHelp() {
        repeat(4) { guard.announced(); pass(600) }
        assertEquals(4, renewed)
    }

    @Test fun aWindowThatNobodySeesIsNotTouched() {
        visible = false
        guard.announced(); pass(5_000)
        assertEquals(0, renewed)
        visible = true
        pass(5_000)
        assertEquals("only a new announcement counts", 0, renewed)
    }

    @Test fun aDrawingThatComesLateIsNoReason() {
        guard.announced(); pass(FrozenWindowGuard.LIMIT_MS - 100); guard.drawn()
        guard.announced(); pass(200) // the check of the first one is due now
        guard.drawn(); pass(5_000)
        assertEquals(0, renewed)
    }
}
