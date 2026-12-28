package app.scai.core.analysis

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.LiveFrame
import app.scai.core.error.ErrorReporter
import app.scai.core.live.MonitorPipeline
import app.scai.core.uvc.ExternalVideoSource
import app.scai.core.uvc.UsbAudioMeter
import app.scai.domain.MonitoringController
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.File

/**
 * Phase 10 LUT library (rename, favourite, category, search, persistence, delete), quick switching and
 * reset, and the pipeline's colour order (a LUT replaces the tone conversion; never both). Robolectric:
 * app storage and the real MonitorPipeline with real JPEG decode. No camera, no phone screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class Phase10LutLibraryTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private val dir get() = File(ctx.filesDir, "luts")

    private fun cube(title: String, n: Int = 2, f: (Int, Int, Int) -> String = { r, g, b -> "$r $g $b" }): String {
        val sb = StringBuilder("TITLE \"$title\"\nLUT_3D_SIZE $n\n")
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) sb.append(f(r, g, b)).append('\n')
        return sb.toString()
    }
    /** Inverts every channel (a 2-point 3D LUT is exact for this). */
    private val invert = cube("Invert") { r, g, b -> "${1 - r} ${1 - g} ${1 - b}" }

    @Before fun clean() { dir.deleteRecursively(); dir.mkdirs() }

    private fun store(vararg files: Pair<String, String>): LutStore {
        files.forEach { (n, t) -> File(dir, n).writeText(t) }
        return LutStore(ctx).also { runBlocking { it.refresh() } }
    }

    @Test fun renameFavouriteAndCategoryPersistAndNeverTouchTheFile() = runBlocking {
        val s = store("b.cube" to cube("Beta"), "a.cube" to cube("Alpha"), "c.cube" to cube(""))
        val before = File(dir, "b.cube").readBytes()
        assertEquals(listOf("Alpha", "Beta", "c"), s.luts.value.map { it.title }) // file TITLE, else file name
        s.rename("b.cube", "  My S-Log3 look  ")
        s.setFavorite("c.cube", true)
        s.setCategory("a.cube", "Creative"); s.setCategory("b.cube", "S-Log3")
        // Favourites first, then by name.
        assertEquals(listOf("c", "Alpha", "My S-Log3 look"), s.luts.value.map { it.title })
        assertArrayEquals("stored LUT file unchanged", before, File(dir, "b.cube").readBytes())
        assertEquals("Beta", s.luts.value.first { it.fileName == "b.cube" }.fileTitle)
        assertEquals(listOf("Creative", "S-Log3"), s.categories())

        // A new store (= app restart) reads the same library.
        val again = LutStore(ctx); again.refresh()
        assertEquals(s.luts.value, again.luts.value)

        // Blank name goes back to the file's own title; long names are cut.
        again.rename("b.cube", " "); assertEquals("Beta", again.luts.value.first { it.fileName == "b.cube" }.title)
        again.rename("b.cube", "x".repeat(200)); assertEquals(LutStore.MAX_NAME, again.luts.value.first { it.fileName == "b.cube" }.title.length)
        // Unknown files are ignored (no metadata invented).
        again.setFavorite("missing.cube", true); assertFalse(again.luts.value.any { it.fileName == "missing.cube" })
    }

    @Test fun searchMatchesNameFileTitleAndCategory() = runBlocking {
        val s = store("one.cube" to cube("Rec709 Base"), "two.cube" to cube("Film"))
        s.setCategory("two.cube", "Creative")
        val l = s.luts.value
        assertEquals(listOf("one.cube"), l.filter { it.matches("rec709") }.map { it.fileName })
        assertEquals(listOf("two.cube"), l.filter { it.matches("CREAT") }.map { it.fileName })
        assertEquals(listOf("two.cube"), l.filter { it.matches("two") }.map { it.fileName })
        assertEquals(2, l.count { it.matches("  ") })
    }

    @Test fun deleteRemovesOnlyScaiCopyAndItsLibraryEntry() = runBlocking {
        val original = File(ctx.cacheDir, "picked-by-user.cube").apply { writeText(invert) }
        val s = store("inv.cube" to original.readText(), "keep.cube" to cube("Keep"))
        s.setFavorite("inv.cube", true); s.select("inv.cube")
        assertNotNull(s.active)
        s.delete("inv.cube")
        assertFalse(File(dir, "inv.cube").exists())
        assertTrue("the user's own file is never touched", original.exists() && original.readText() == invert)
        assertNull(s.active)
        assertFalse(File(dir, "library.json").readText().contains("inv.cube"))
        assertEquals(listOf("keep.cube"), s.luts.value.map { it.fileName })
    }

    @Test fun damagedLibraryFileLosesOnlyTheExtras() = runBlocking {
        val s = store("a.cube" to cube("A")); s.setFavorite("a.cube", true)
        File(dir, "library.json").writeText("{ not json")
        val again = LutStore(ctx); again.refresh()
        assertEquals(listOf("A"), again.luts.value.map { it.title }); assertFalse(again.luts.value.single().favorite)
    }

    @Test fun invalidFileInTheFolderIsNotListed() = runBlocking {
        val s = store("good.cube" to cube("Good"), "bad.cube" to "LUT_3D_SIZE 2\n0 0 0\n")
        assertEquals(listOf("good.cube"), s.luts.value.map { it.fileName })
    }

    @Test fun previewAppliesTheLutToTheGivenFrameOrTheReferenceChart() = runBlocking {
        val s = store("inv.cube" to invert)
        val base = IntArray(4) { TestPatterns.rgb(10, 100, 250) }
        val p = s.preview("inv.cube", base, 2, 2)!!
        assertEquals(TestPatterns.rgb(245, 155, 5), p[0])
        assertEquals("input not modified", TestPatterns.rgb(10, 100, 250), base[0])
        val chart = LutStore.referenceChart(64, 36)
        val pc = s.preview("inv.cube", null, 64, 36)!!
        for (i in chart.indices) assertEquals(chart[i] xor 0x00FFFFFF, pc[i])
        assertNull(s.preview("missing.cube", base, 2, 2))
    }

    // ------------------------------------------------------------------ quick switch + reset

    @Test fun stepLutCyclesInLibraryOrderAndResetRestoresTheReceivedPicture() = runBlocking {
        store("a.cube" to cube("A"), "b.cube" to cube("B"), "c.cube" to cube("C"))
        val settings = SettingsRepository(ctx)
        settings.updateMonitor { it.copy(lutFile = null, lutEnabled = false, profile = InputProfile.SLog3, lutCompare = true, sharpen = 0.4f) }
        val luts = LutStore(ctx)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val c = MonitoringController(settings, luts, ExternalVideoSource(ctx), UsbAudioMeter(ctx), ErrorReporter(), scope)
            luts.refresh()
            c.stepLut(true); assertEquals("a.cube", settings.current.monitor.lutFile); assertTrue(settings.current.monitor.lutEnabled)
            c.stepLut(true); c.stepLut(true); assertEquals("c.cube", settings.current.monitor.lutFile)
            c.stepLut(true); assertEquals("wraps", "a.cube", settings.current.monitor.lutFile)
            c.stepLut(false); assertEquals("c.cube", settings.current.monitor.lutFile)
            c.resetView()
            val m = settings.current.monitor
            assertFalse(m.lutEnabled); assertEquals(InputProfile.Rec709, m.profile); assertFalse(m.lutCompare); assertEquals(0f, m.sharpen)
            assertEquals("the selected LUT is kept for next time", "c.cube", m.lutFile)
        } finally { scope.cancel() }
    }

    // ------------------------------------------------------------------ pipeline colour order

    private fun jpeg(color: Int, w: Int = 320, h: Int = 180): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(color)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    private fun centre(m: MonitorSettings, lut: Lut?): Pair<Int, Boolean> {
        val settings = SettingsRepository(ctx); settings.updateMonitor { m }
        val pipeline = MonitorPipeline(settings) { lut }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val j = jpeg(Color.rgb(60, 120, 200))
            scope.launch { pipeline.runJpeg(flow { while (true) { emit(LiveFrame(j, 0, j.size, System.nanoTime())); delay(20) } }) }
            val f = runBlocking { withTimeout(10_000) { pipeline.frames.first { it != null && it.sequence > 2 } } }!!
            val c = f.image!!.let { it.getPixel(it.width / 2, it.height / 2) }
            val origOk = f.original != null && f.original!!.getPixel(f.original!!.width / 2, f.original!!.height / 2).let {
                abs(Color.red(it) - 60) <= 3 && abs(Color.green(it) - 120) <= 3 && abs(Color.blue(it) - 200) <= 3
            }
            return c to (if (f.original == null) false else origOk)
        } finally { scope.cancel(); pipeline.release() }
    }
    private fun abs(x: Int) = kotlin.math.abs(x)

    @Test fun lutReplacesToneConversionAndOriginalIsKeptForCompare() {
        val inv = Lut.parse(invert.toByteArray())
        val base = MonitorSettings(tools = 0, scopes = 0)
        // No transform: no original kept (nothing to compare).
        val (plain, _) = centre(base.copy(profile = InputProfile.Rec709), null)
        assertTrue(abs(Color.red(plain) - 60) <= 3)
        // LUT + S-Log3 selected: the result is the LUT alone (inverted), not LUT ∘ tone curve.
        val (c, orig) = centre(base.copy(profile = InputProfile.SLog3, lutEnabled = true, lutIntensity = 1f), inv)
        assertTrue("red ${Color.red(c)}", abs(Color.red(c) - 195) <= 3)
        assertTrue("green ${Color.green(c)}", abs(Color.green(c) - 135) <= 3)
        assertTrue("blue ${Color.blue(c)}", abs(Color.blue(c) - 55) <= 3)
        assertTrue("decoded frame kept untouched for before/after", orig)
        // LUT disabled with S-Log3: tone conversion only (differs from the input and from the LUT).
        val (t, _) = centre(base.copy(profile = InputProfile.SLog3, lutEnabled = false), inv)
        assertTrue(abs(Color.red(t) - 195) > 20 && abs(Color.red(t) - 60) > 3)
    }
}
