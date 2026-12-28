package app.scai.core.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.analysis.ScopeData
import app.scai.core.camera.LiveFrame
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 06 pipeline hand-offs (WP5) with real JPEG decoding: the latest-frame mailbox releases
 * every receive buffer exactly once, failures still reach the caller, and scopes run on their own
 * worker without holding frames back (present before analyse).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LiveViewHandoffTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()

    private fun jpeg(w: Int = 640, h: Int = 424, shade: Int = 128): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(Color.rgb(shade, shade, shade))
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    /** Tracks releases per frame; a second release of the same frame is a failure. */
    private class Releases {
        val count = ConcurrentHashMap<Int, AtomicInteger>()
        fun frame(id: Int, bytes: ByteArray) = LiveFrame(bytes, 0, bytes.size, System.nanoTime(),
            onRelease = { count.getOrPut(id) { AtomicInteger() }.incrementAndGet() })
        fun assertEachOnce(n: Int) {
            assertEquals("frames released", n, count.size)
            count.forEach { (id, c) -> assertEquals("frame $id released ${c.get()}×", 1, c.get()) }
        }
    }

    /** The camera goes, or the page closes, while a picture is being made: it must not come onto the screen afterwards and stay there. */
    @Test fun aPictureInTheMakingIsNotShownAfterItsStreamHasEnded() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
        val begun = java.util.concurrent.CountDownLatch(1); val goOn = java.util.concurrent.CountDownLatch(1)
        val p = MonitorPipeline(settings) { begun.countDown(); goOn.await(); null }
        val r = Releases(); val bytes = jpeg()
        runBlocking {
            val job = launch(Dispatchers.Default) { p.runJpeg(flow { emit(r.frame(0, bytes)); awaitCancellation() }) }
            withContext(Dispatchers.IO) { begun.await() }
            job.cancel(); p.clear(); goOn.countDown(); job.join()
        }
        assertNull(p.frames.value); assertEquals(0L, p.counters().displayed)
        r.assertEachOnce(1)
    }

    @Test fun everyFrameIsReleasedExactlyOnceDecodedOrDropped() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
        val p = MonitorPipeline(settings) { null }
        val bytes = jpeg()
        val r = Releases()
        val n = 300
        runBlocking { p.runJpeg(flow { repeat(n) { emit(r.frame(it, bytes)) } }) } // as fast as possible
        r.assertEachOnce(n)
        val c = p.counters()
        assertEquals(n.toLong(), c.received)
        assertEquals("decoded + dropped = received", c.received, c.displayed + c.mailboxDrops + c.corrupt)
    }

    @Test fun sourceFailureIsRethrownAndBuffersReleased() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
        val p = MonitorPipeline(settings) { null }
        val bytes = jpeg()
        val r = Releases()
        try {
            runBlocking { p.runJpeg(flow { repeat(20) { emit(r.frame(it, bytes)); delay(2) }; throw IllegalStateException("link lost") }) }
            fail("expected the stream failure")
        } catch (e: IllegalStateException) {
            assertEquals("link lost", e.message)
        }
        r.assertEachOnce(20)
    }

    @Test fun scopesRunOffTheFrameThreadAndArriveWithLaterFrames() {
        val settings = SettingsRepository(ctx).apply {
            updateMonitor { it.copy(tools = 7, scopes = 7, rgbHistogram = true, exposureMeter = true) }
            setProcessingWidth(960)
        }
        val p = MonitorPipeline(settings) { null }
        val bytes = jpeg(1024, 683)
        runBlocking {
            p.runJpeg(flow {
                repeat(60) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(10) }
            })
        }
        val f = p.frames.value!!
        val c = p.counters()
        assertNotNull("overlays are made with the frame itself", f.overlay)
        assertNotNull(f.falseColor)
        assertNotNull("newest finished scopes travel with the frame", f.scopes)
        assertTrue("scope worker ran (${c.scopeRuns})", c.scopeRuns > 0)
        // Each analysed frame either handed its pixels over or skipped (the last hand-over may be cancelled).
        assertTrue("runs ${c.scopeRuns} + skips ${c.scopeSkips} vs displayed ${c.displayed}", c.scopeRuns + c.scopeSkips in (c.displayed - 1)..c.displayed)
        println("Present before analyse (JVM, not a phone): displayed %d, scopes run %d, skipped %d, last scope %.1f ms, overlay pass %.1f ms"
            .format(c.displayed, c.scopeRuns, c.scopeSkips, c.lastScopeMillis, f.analysisMillis))
    }

    @Test fun scopesSwitchedOffAreNotShownStale() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 7) } }
        val p = MonitorPipeline(settings) { null }
        val bytes = jpeg()
        runBlocking {
            p.runJpeg(flow {
                repeat(30) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(10) }
                settings.updateMonitor { it.copy(scopes = 0) }
                repeat(5) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(10) }
            })
        }
        assertNull(p.frames.value!!.scopes)
    }

    /** Feeds pictures of one shade until [count] of them have been published, the last one included. */
    private fun MonitorPipeline.show(shade: Int, count: Int = 12) {
        val bytes = jpeg(shade = shade); val until = counters().displayed + count
        runBlocking { withTimeout(20_000) { runJpeg(flow { while (counters().displayed < until) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(1) } }) } }
    }

    /** What the four layers of a picture look like in the middle: the picture, the camera's own one, the drawn layer and the false colours. */
    private fun MonitorFrame.look() = listOf(image, original, overlay, falseColor).map { b -> b?.let { it.getPixel(it.width / 2, it.height / 2) to it.getPixel(it.width / 2, it.height - 2) } }

    @Test fun aPictureThatIsStillOnTheScreenIsNotWrittenAgain() {
        // A busy phone: the page draws one picture and comes to the next one only many pictures later.
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 7, scopes = 0, profile = app.scai.settings.InputProfile.SLog3) } }
        val p = MonitorPipeline(settings) { null }
        val page = p.Viewer()
        p.show(40)
        val first = page.take()!!; page.drew(first); val firstLook = first.look()
        assertTrue("the test covers every layer", firstLook.all { it != null })
        p.show(120)
        assertEquals("on the screen", firstLook, first.look())
        val second = page.take()!!; val secondLook = second.look()
        assertTrue("a different picture", secondLook[1] != firstLook[1])
        p.show(200)
        assertEquals("still on the screen", firstLook, first.look()); assertEquals("next in line", secondLook, second.look())
        page.drew(second) // Android may be drawing it right now and still show the first one
        p.show(80)
        assertEquals("the drawing may not be over", firstLook, first.look()); assertEquals("on the screen now", secondLook, second.look())

        // A page that keeps up needs no new memory; one that has gone keeps nothing.
        repeat(10) { page.drew(page.take()); p.show(60 + it, 2) }
        val warm = p.counters().bitmapAllocations
        repeat(30) { page.drew(page.take()); p.show(100 + it, 2) }
        assertEquals("bitmaps are used again", warm, p.counters().bitmapAllocations)
        page.close(); p.show(150, 20)
        assertEquals(warm, p.counters().bitmapAllocations)
    }

    @Test fun scopesThatAreStillOnTheScreenAreNotWrittenAgain() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 7, rgbHistogram = true, hueSatPanel = true) } }
        val p = MonitorPipeline(settings) { null }
        val page = p.Viewer()
        fun show(shade: Int, runs: Int) { val until = p.counters().scopeRuns + runs; while (p.counters().scopeRuns < until) p.show(shade, 3) }
        fun ScopeData.arrays() = listOf(lumaHist, rHist, gHist, bHist, waveform!!, vectorscope!!, hueHist!!, satHist!!)
        show(40, 3)
        val first = page.take()!!; page.drew(first); val scopes = first.scopes!!; val before = scopes.arrays().map { it.copyOf() }
        assertTrue("one shade, in bin 40", scopes.lumaHist[40] > 0)
        show(200, 12)
        before.zip(scopes.arrays()).forEach { (was, now) -> assertArrayEquals(was, now) }
        val next = page.take()!!.scopes!!
        assertTrue("the next ones belong to the new pictures", next.lumaHist[200] > 0 && next.lumaHist[40] == 0)
        // While the page keeps up, one brightness plane and six sets of scopes (each with its waveform) are all there ever is.
        repeat(40) { page.drew(page.take()); show(60 + it, 1) }
        assertTrue("used again: ${p.scopeAllocations}", p.scopeAllocations <= 1 + 2 * 6)
    }

    @Test fun moreThanTheUsualBitmapsAreOnlyMadeForAPageThatFallsBehind() {
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
        val p = MonitorPipeline(settings) { null }
        p.show(40, 30)
        assertEquals("nobody looks", 3L, p.counters().bitmapAllocations)
        // Pages that take a picture each and never draw: their pictures stay whole, whatever that costs.
        val taken = (1..6).map { n -> p.show(40 + 20 * n, 3); p.Viewer().take()!!.let { it to it.look() } }
        p.show(250, 10)
        taken.forEach { (frame, look) -> assertEquals(look, frame.look()) }
    }

    @Test fun frameSizeChangesMidStream() {
        // T-LV-7: the camera switches live-view size; buffers follow without corrupt frames.
        val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
        val p = MonitorPipeline(settings) { null }
        val small = jpeg(640, 424); val big = jpeg(1024, 680)
        runBlocking {
            withTimeout(20_000) {
                p.runJpeg(flow {
                    repeat(20) { emit(LiveFrame(small, 0, small.size, System.nanoTime())); delay(5) }
                    repeat(20) { emit(LiveFrame(big, 0, big.size, System.nanoTime())); delay(5) }
                })
            }
        }
        val f = p.frames.value!!
        assertEquals(1024, f.sourceWidth); assertEquals(680, f.sourceHeight)
        assertEquals(1024, f.image!!.width)
        assertEquals(0L, p.counters().corrupt)
    }
}
