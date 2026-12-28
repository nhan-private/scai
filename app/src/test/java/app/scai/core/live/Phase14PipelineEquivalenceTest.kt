package app.scai.core.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.analysis.Lut
import app.scai.core.analysis.SharpenTool
import app.scai.core.analysis.ToneCurves
import app.scai.core.camera.LiveFrame
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopesSource
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Phase 14: the pipeline no longer reads the picture back from a bitmap before sharpening, and no longer
 * fills a transformed image that sharpening replaces. The picture shown must be exactly what the
 * straightforward chain gives: decode → (tone view or LUT) → sharpen, for every combination, on the JPEG
 * path and on the ARGB (UVC) path.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class Phase14PipelineEquivalenceTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()

    private fun jpeg(w: Int, h: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val r = Random(3)
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w; val n = r.nextInt(-20, 21)
            Color.rgb(((x * 255 / w) + n).coerceIn(0, 255), ((y * 255 / h) + n).coerceIn(0, 255), (if ((x / 16 + y / 16) % 2 == 0) 40 else 210) + n / 2) }
        b.setPixels(px, 0, w, 0, 0, w, h)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    private val lut by lazy {
        val n = 17; val sb = StringBuilder("LUT_3D_SIZE $n\n")
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n)
            sb.append(String.format(java.util.Locale.US, "%.5f %.5f %.5f\n", (r / 16.0) * 0.9 + 0.05, Math.sqrt(g / 16.0), (b / 16.0) * (b / 16.0)))
        Lut.parse(sb.toString().toByteArray())
    }

    /** What the user should see: the plain chain, computed without the pipeline. */
    private fun reference(pixels: IntArray, w: Int, h: Int, m: MonitorSettings, useLut: Boolean): IntArray {
        val p = pixels.copyOf()
        if (useLut && m.lutEnabled) lut.apply(p, p.size, m.lutIntensity)
        else if (m.profile != InputProfile.Rec709) ToneCurves.applyTable(p, p.size, ToneCurves.table(m.profile)!!)
        if (m.sharpen <= 0f) return p
        return IntArray(p.size).also { SharpenTool.apply(p, it, w, h, m.sharpen) }
    }

    private fun pixelsOf(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private val base = MonitorSettings(tools = 0, scopes = 0)
    private val cases = listOf(
        "sharpening only" to (base.copy(sharpen = 0.5f) to false),
        "S-Log3 view, no sharpening" to (base.copy(profile = InputProfile.SLog3) to false),
        "S-Log3 view + sharpening" to (base.copy(profile = InputProfile.SLog3, sharpen = 0.6f) to false),
        "S-Log3 view + sharpening, scopes on camera signal" to (base.copy(profile = InputProfile.SLog3, sharpen = 0.6f, scopes = 3, tools = 1, scopesSource = ScopesSource.Signal) to false),
        "peaking + zebra + sharpening" to (base.copy(tools = 5, sharpen = 0.3f) to false),
        "LUT 80 % + sharpening + scopes" to (base.copy(lutEnabled = true, lutIntensity = 0.8f, sharpen = 1f, scopes = 7) to true),
        "LUT, no sharpening" to (base.copy(lutEnabled = true) to true),
    )

    @Test fun jpegPathShowsExactlyTheReferenceChain() {
        val w = 640; val h = 424
        val j = jpeg(w, h)
        val decoded = pixelsOf(BitmapFactory.decodeByteArray(j, 0, j.size).copy(Bitmap.Config.ARGB_8888, false))
        for ((name, c) in cases) {
            val (m, useLut) = c
            val settings = SettingsRepository(ctx); settings.updateMonitor { m }
            val pipeline = MonitorPipeline(settings) { if (useLut) lut else null }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                scope.launch { pipeline.runJpeg(flow { emit(LiveFrame(j, 0, j.size, System.nanoTime())); awaitCancellation() }) }
                val f = runBlocking { withTimeout(10_000) { pipeline.frames.first { it != null } } }!!
                val img = assertNotNull(name, f.image).let { f.image!! }
                assertEquals(name, w, img.width)
                assertArrayEquals(name, reference(decoded, w, h, m, useLut), pixelsOf(img))
            } finally { scope.cancel(); pipeline.release() }
        }
    }

    @Test fun argbPathShowsExactlyTheReferenceChain() {
        val w = 320; val h = 240
        val src = IntArray(w * h) { i -> val x = i % w; val y = i / w; Color.rgb(x * 255 / w, y * 255 / h, (x xor y) and 0xFF) }
        for ((name, c) in cases.filter { it.second.first.profile != InputProfile.Rec709 || it.second.second }) {
            val (m, useLut) = c
            val settings = SettingsRepository(ctx); settings.updateMonitor { m }
            val pipeline = MonitorPipeline(settings) { if (useLut) lut else null }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                pipeline.startArgbWorker(scope)
                pipeline.submitArgb(ArgbFrame(src.copyOf(), w, h, w, h))
                val f = runBlocking { withTimeout(10_000) { pipeline.frames.first { it != null } } }!!
                assertArrayEquals(name, reference(src, w, h, m, useLut), pixelsOf(f.image!!))
            } finally { scope.cancel(); pipeline.release() }
        }
    }
}
