package app.scai.domain

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.FocusFrame
import app.scai.core.camera.FocusFrameKind
import app.scai.core.camera.LiveFrame
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.core.live.MonitorPipeline
import app.scai.core.uvc.ExternalVideoSource
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Live view end to end without hardware: real JPEG frames → CameraSession.liveView() →
 * LiveViewController → MonitorPipeline (real BitmapFactory decode, native graphics). Verifies
 * frame delivery, newest-frame-wins latency behaviour, stall detection, recovery after stream
 * failures, clearing on session loss, bounded memory and that no frame is processed on the
 * main thread.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LiveViewPipelineTest {
    private lateinit var scope: CoroutineScope
    private val link = MutableStateFlow<LinkState>(LinkState.Idle)
    private val session = MutableStateFlow<CameraSession?>(null)
    private lateinit var pipeline: MonitorPipeline
    private lateinit var controller: LiveViewController

    @Volatile private var photoArriving = false

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val settings = SettingsRepository(ctx)
        settings.updateMonitor { it.copy(tools = 0, scopes = 0) } // decode-only path
        pipeline = MonitorPipeline(settings) { null }
        val store = CameraStateStore(link, session, scope)
        controller = LiveViewController(store, pipeline, ExternalVideoSource(ctx), settings, ErrorReporter(), scope, photoArriving = { photoArriving })
    }

    @After fun tearDown() { controller.reset(); scope.cancel() }

    private fun jpeg(w: Int = 640, h: Int = 424, shade: Int = 128): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(Color.rgb(shade, shade, shade))
        Canvas(b).drawRect(10f, 10f, 100f, 100f, Paint().apply { color = Color.RED })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    private fun connect(s: TestCameraSession) {
        session.value = s; link.value = LinkState.Connected(s)
    }

    private fun waitFor(timeoutMs: Long = 8000, cond: () -> Boolean) = runBlocking {
        withTimeout(timeoutMs) { while (!cond()) delay(20) }
    }

    @Test fun framesAreDeliveredAndStatusIsLive() {
        val bytes = jpeg()
        val ff = listOf(FocusFrame(0.4f, 0.4f, 0.6f, 0.6f, FocusFrameKind.PHASE_AF, focused = true, main = true))
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow { while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime(), ff)); delay(33) } }
        }))
        controller.acquire()
        waitFor { controller.status.value.phase == LiveViewPhase.LIVE && controller.status.value.fps > 5f }
        val f = pipeline.frames.value!!
        assertEquals(640, f.sourceWidth); assertEquals(424, f.sourceHeight)
        assertNotNull(f.image)
        assertEquals(ff, f.focusFrames)
        val st = controller.status.value
        assertEquals(640, st.frameWidth)
        assertTrue("latency ${st.pipelineLatencyMillis}", st.pipelineLatencyMillis in 0f..500f)
        assertEquals("never on the main thread", 0L, pipeline.counters().mainThreadFrames)
    }

    /** The page and the connection each start live view. In the same moment that must not become two streams beside each other, of which one never ends. */
    @Test fun aPageThatOpensWhileTheCameraConnectsStartsOneStream() {
        val open = AtomicInteger(); val most = AtomicInteger()
        repeat(400) { n ->
            val cam = TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
                flow { most.accumulateAndGet(open.incrementAndGet(), ::maxOf); try { awaitCancellation() } finally { open.decrementAndGet() } }
            })
            val together = java.util.concurrent.CyclicBarrier(2)
            val page = kotlin.concurrent.thread {
                together.await(); val at = System.nanoTime() + n % 40 * 10_000L; while (System.nanoTime() < at) Thread.onSpinWait()
                controller.acquire()
            }
            together.await(); connect(cam); page.join()
            waitFor { open.get() > 0 }
            controller.release()
            session.value = null; link.value = LinkState.Idle
            runCatching { waitFor(2000) { open.get() == 0 } }.onFailure { throw AssertionError("a stream goes on after the page is closed, try $n") }
        }
        assertEquals("streams at the same time", 1, most.get())
    }

    /** What a stream that is being replaced still has to say is about the past. */
    @Test fun startingAgainForgetsTheFailure() {
        val bytes = jpeg(); val broken = java.util.concurrent.atomic.AtomicBoolean(true)
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow { if (broken.get()) throw java.io.IOException("read failed"); while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) } }
        }))
        controller.acquire()
        waitFor { controller.status.value.phase == LiveViewPhase.RECOVERING }
        broken.set(false); controller.retry()
        waitFor { controller.status.value.phase == LiveViewPhase.LIVE }
        assertEquals(0, controller.status.value.recoveryAttempt); assertNull(controller.status.value.message)
        controller.release()
        assertEquals("said at once", LiveViewPhase.OFF, controller.status.value.phase)
    }

    @Test fun newestFrameWinsAndMemoryStaysBounded() {
        val frames = (0 until 4).map { jpeg(shade = 40 + it * 40) }
        val emitted = AtomicInteger()
        var lastStamp = 0L
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow {
                repeat(400) { i ->
                    val b = frames[i % 4]; val t = System.nanoTime(); lastStamp = t
                    emit(LiveFrame(b, 0, b.size, t)); emitted.incrementAndGet()
                }
                awaitCancellation()
            }
        }))
        controller.acquire()
        waitFor { emitted.get() == 400 && pipeline.frames.value?.receivedNanos == lastStamp }
        val c = pipeline.counters()
        assertEquals(400L, c.received)
        assertTrue("displayed ${c.displayed} ≤ received", c.displayed in 1..400)
        // Buffers are reused: a fixed pool, not one bitmap per frame.
        assertTrue("allocations ${c.bitmapAllocations}", c.bitmapAllocations <= 3)
        assertEquals(0L, c.corrupt)
    }

    @Test fun stoppedStreamIsReportedAsStalledNotLive() {
        val bytes = jpeg()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow { repeat(10) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) }; awaitCancellation() }
        }))
        controller.acquire()
        waitFor { controller.status.value.phase == LiveViewPhase.LIVE }
        waitFor(LiveViewHealth.STALL_MS + 3000) { controller.status.value.phase == LiveViewPhase.STALLED }
        assertTrue(controller.status.value.frameAgeMillis >= LiveViewHealth.STALL_MS)
    }

    @Test fun aPhotoThatArrivesPausesThePictureAndAStallIsNamedOnlyAfterIt() {
        val bytes = jpeg()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow { while (true) { if (!photoArriving) emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) } }
        }))
        val seen = java.util.concurrent.CopyOnWriteArrayList<LiveViewPhase>()
        val watch = scope.launch { controller.status.collect { seen += it.phase } }
        controller.acquire()
        waitFor { controller.status.value.phase == LiveViewPhase.LIVE }
        photoArriving = true
        waitFor { controller.status.value.phase == LiveViewPhase.PAUSED }
        Thread.sleep(LiveViewHealth.STALL_MS + 1200) // a large photo
        assertEquals(LiveViewPhase.PAUSED, controller.status.value.phase)
        photoArriving = false
        waitFor { controller.status.value.phase == LiveViewPhase.LIVE }
        assertTrue("$seen", LiveViewPhase.STALLED !in seen)
        watch.cancel()
    }

    @Test fun streamFailuresAreRecovered() {
        val bytes = jpeg()
        val calls = AtomicInteger()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            val n = calls.incrementAndGet()
            flow {
                repeat(5) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(20) }
                if (n < 3) throw java.io.IOException("USB read timed out or failed") // first two streams break
                while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) }
            }
        }))
        controller.acquire()
        waitFor(15_000) { calls.get() >= 3 && controller.status.value.phase == LiveViewPhase.LIVE }
        assertEquals(2, controller.status.value.recoveryAttempt)
        assertNull(controller.status.value.message)
    }

    /** T-LV-9: interruptions spread over a long session never use up the retry budget. */
    @Test fun recoveredStreamsStartAFreshRetryBudget() {
        val bytes = jpeg()
        val calls = AtomicInteger()
        val interruptions = LiveViewController.MAX_ATTEMPTS + 2
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            val n = calls.incrementAndGet()
            flow {
                // Each stream runs healthily for a while, then the link drops (cable wiggle, Wi-Fi blip).
                repeat(15) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(10) }
                if (n <= interruptions) throw java.io.IOException("USB read timed out or failed")
                while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) }
            }
        }))
        controller.acquire()
        waitFor(30_000) { calls.get() > interruptions && controller.status.value.phase == LiveViewPhase.LIVE }
        assertTrue("never failed", controller.status.value.phase != LiveViewPhase.FAILED)
        assertEquals("each interruption is a first attempt", 1, controller.status.value.recoveryAttempt)
    }

    @Test fun permanentFailureEndsInFailedWithRetry() {
        val calls = AtomicInteger()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            calls.incrementAndGet(); flow<LiveFrame> { throw java.io.IOException("Live view object not available") }
        }))
        controller.acquire()
        waitFor(20_000) { controller.status.value.phase == LiveViewPhase.FAILED }
        assertEquals(LiveViewController.MAX_ATTEMPTS, calls.get())
        assertEquals(app.scai.core.error.ErrorMapper.PICTURE, controller.status.value.message) // the technical text stays in the log
        controller.retry()
        waitFor { calls.get() > LiveViewController.MAX_ATTEMPTS }
    }

    @Test fun lostSessionClearsTheImage() {
        val bytes = jpeg()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow { while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) } }
        }))
        controller.acquire()
        waitFor { pipeline.frames.value != null }
        session.value = null; link.value = LinkState.Reconnecting(app.scai.core.camera.ConnectionKind.USB_PTP_REMOTE, 1, "lost")
        waitFor { pipeline.frames.value == null }
        waitFor { controller.status.value.phase == LiveViewPhase.NO_CAMERA }
    }

    @Test fun cameraWithoutLiveViewIsUnsupportedAndNotStarted() {
        val calls = AtomicInteger()
        connect(TestCameraSession(setOf(Capability.STILL_CAPTURE), liveFrames = { calls.incrementAndGet(); flow { } }))
        controller.acquire()
        waitFor { controller.status.value.phase == LiveViewPhase.UNSUPPORTED }
        assertEquals(0, calls.get())
    }

    @Test fun releasingStopsTheStreamAndFreesBuffers() = runBlocking {
        val bytes = jpeg()
        val active = AtomicInteger()
        connect(TestCameraSession(setOf(Capability.LIVE_VIEW), liveFrames = {
            flow {
                active.incrementAndGet()
                try { while (true) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(30) } } finally { active.decrementAndGet() }
            }
        }))
        controller.acquire(); controller.acquire() // two screens
        waitFor { pipeline.frames.value != null }
        controller.release()
        assertEquals("still one holder", 1, active.get())
        controller.release()
        waitFor { active.get() == 0 }
        assertNull(pipeline.frames.value)
        withTimeout(3000) { controller.status.first { it.phase == LiveViewPhase.OFF } }
        Unit
    }

    @Test fun processingCostWithAllToolsIsMeasured() {
        // 1024×683 is a typical Sony PC Remote live view size; all analysis tools on at 960 px.
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx).apply {
            updateMonitor { it.copy(tools = 7, scopes = 7, exposureMeter = true, profile = app.scai.settings.InputProfile.SLog3) }
            setProcessingWidth(960)
        }
        val p = MonitorPipeline(settings) { null }
        val bytes = jpeg(1024, 683)
        val n = 40
        runBlocking {
            p.runJpeg(flow { repeat(n) { emit(LiveFrame(bytes, 0, bytes.size, System.nanoTime())); delay(5) } })
        }
        val f = p.frames.value!!
        assertNotNull(f.scopes); assertNotNull(f.overlay); assertNotNull(f.falseColor)
        println("Live view processing (JVM/Robolectric, not a phone): decode %.1f ms, analysis %.1f ms per frame, %d bitmap allocations for %d frames"
            .format(f.decodeMillis, f.analysisMillis, p.counters().bitmapAllocations, p.counters().displayed))
        assertTrue("bounded buffers", p.counters().bitmapAllocations <= 12)
        assertTrue("analysis ${f.analysisMillis} ms", f.analysisMillis < 1000f)
    }
}
