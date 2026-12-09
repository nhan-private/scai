package app.scai.core.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.LiveFrame
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
