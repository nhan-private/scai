package app.scai.core.sony

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.ConnectionKind
import app.scai.core.live.MonitorPipeline
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * T-LV-6 (SIMULATOR): SCAI's PTP live-view loop + pipeline reuse receive buffers and bitmaps in
 * steady state (no per-frame buffer allocation). Proves SCAI's buffer handling, not camera behaviour.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LiveViewMemorySimTest {
    private fun jpeg(): ByteArray {
        val b = Bitmap.createBitmap(1024, 680, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(Color.rgb(90, 120, 150))
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    @Test fun receiveBuffersAndBitmapsAreReusedInSteadyState() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.liveJpeg = jpeg(); sim.liveUniqueFrames = true; sim.liveFrameDelayMs = 33
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val settings = SettingsRepository(ctx).apply { updateMonitor { it.copy(tools = 0, scopes = 0) } }
                val pipeline = MonitorPipeline(settings) { null }
                val cam = runBlocking {
                    val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "mem-test", port = sim.port)
                    SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
                        pollIntervalMs = { 60_000 }).also { it.start() }
                }
                val job = scope.launch { pipeline.runJpeg(cam.liveView()) }
                runBlocking { delay(1000) }
                val warm = cam.liveViewCounters()!!.receiveBuffersAllocated
                val bitmapsWarm = pipeline.counters().bitmapAllocations
                runBlocking { delay(3000) }
                val c = cam.liveViewCounters()!!
                val p = pipeline.counters()
                job.cancel()
                runBlocking { cam.close() }
                println("T-LV-6 (simulator): frames ${c.frames}, receive buffers allocated ${c.receiveBuffersAllocated} (after warm-up $warm), reused ${c.receiveBuffersReused}, bitmaps ${p.bitmapAllocations}")
                assertTrue("frames ${c.frames}", c.frames > 60)
                assertEquals("no receive buffer allocated after warm-up", warm, c.receiveBuffersAllocated)
                assertTrue("receive buffers allocated ${c.receiveBuffersAllocated}", c.receiveBuffersAllocated <= 4)
                assertTrue("reused ${c.receiveBuffersReused}", c.receiveBuffersReused >= c.frames - 4)
                assertEquals("no bitmap allocated after warm-up", bitmapsWarm, p.bitmapAllocations)
            } finally { scope.cancel() }
        }
    }
}
