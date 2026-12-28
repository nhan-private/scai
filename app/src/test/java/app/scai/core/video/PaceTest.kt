package app.scai.core.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Fewer pictures per second: even times, never away from the sound, none twice. */
class PaceTest {
    private fun run(from: Double, wanted: Int, seconds: Double, start: Long = 1_000_000_000_000L): List<Pair<Long, Long>> {
        val p = Pace(from, Pace.of(from, wanted)); return (0 until (seconds * from).toInt()).mapNotNull { i -> val t = Math.round(i * 1e6 / from); p.keep(start + t)?.let { t to it - start } }
    }

    @Test fun `every rate from one to the video's own`() {
        for (from in listOf(24000 / 1001.0, 25.0, 30000 / 1001.0, 50.0, 60000 / 1001.0, 100.0, 120000 / 1001.0)) for (w in 1..Pace.most(from)) {
            val r = run(from, w, 10.0); val to = Pace.of(from, w); assertEquals("$from $w", (10 * from).toInt() * to / from, r.size.toDouble(), 1.01)
            r.forEachIndexed { i, (old, new) -> assertEquals("$from $w $i", i * 1e6 / to, new.toDouble(), 1.0); assertTrue("$from $w: $old $new", abs(old - new) <= .5e6 / from + 2) }
            assertEquals(r.size, r.map { it.first }.distinct().size)
        }
    }

    @Test fun `half of 59,94 is 29,97, picture by picture`() {
        assertEquals(30000 / 1001.0, Pace.of(60000 / 1001.0, 30), 1e-9); assertEquals(listOf(0L, 33367L, 66733L, 100100L), run(60000 / 1001.0, 30, 1.0).take(4).map { it.first })
        assertEquals(60, Pace.most(60000 / 1001.0)); assertEquals(120, Pace.most(120000 / 1001.0)); assertEquals(25, Pace.most(25.0)); assertEquals(24, Pace.most(24000 / 1001.0))
        assertEquals(25.0, Pace.of(25.0, 60), 0.0); assertEquals(24000 / 1001.0, Pace.of(24000 / 1001.0, 24), 0.0); assertEquals(24.0, Pace.of(50.0, 24), 0.0)
        // The numbers that people know: 25 stays 25, and every fourth picture of 59.94 is 14.985.
        for (from in listOf(30000 / 1001.0, 60000 / 1001.0, 120000 / 1001.0)) { assertEquals(25.0, Pace.of(from, 25), 0.0); assertEquals(24000 / 1001.0, Pace.of(from, 24), 1e-9); assertEquals(15 / 1.001, Pace.of(from, 15), 1e-9) }
        assertEquals(12.0, Pace.of(30000 / 1001.0, 25 - 13), 0.0); assertEquals(12 / 1.001, Pace.of(60000 / 1001.0, 12), 1e-9); assertEquals(50.0, Pace.of(60000 / 1001.0, 50), 0.0)
    }

    @Test fun `a gap in the recording stays a gap`() {
        val p = Pace(30.0, 10.0); val t = (0L until 30).map { it * 33_333 } + (0L until 30).map { 5_000_000 + it * 33_333 }
        val r = t.mapNotNull { x -> p.keep(x)?.let { x to it } }; assertEquals(20, r.size); assertTrue(r.all { abs(it.first - it.second) < 60_000 }); assertTrue(r.zipWithNext().all { it.first.second < it.second.second })
    }
}
