package app.scai.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.exifinterface.media.ExifInterface
import app.scai.HostVideo
import app.scai.MainActivity
import app.scai.RealImageDecoder
import app.scai.RealRegionDecoder
import app.scai.ScaiApplication
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.error.ErrorCategory
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.GearShelf
import app.scai.core.transfer.MediaWriter
import app.scai.domain.TestCameraSession
import app.scai.forgetFileProviderPaths
import app.scai.settings.StorageDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random

/**
 * A TOOL, skipped unless asked for: uses whatever the pages offer, in any order, and looks for exceptions and for errors that SCAI itself
 * calls unexpected. The background work of the app is not repeatable to the millisecond, so the same seed need not take the same way twice.
 *
 *     SCAI_RANDOM_SEEDS=1-8 SCAI_RANDOM_STEPS=250 ./gradlew :app:testDebugUnitTest --tests '*RandomUseTest'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi", shadows = [RealImageDecoder::class, RealRegionDecoder::class])
class RandomUseTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as ScaiApplication
    private val frames get() = app.graph.frames
    private val steps = System.getenv("SCAI_RANDOM_STEPS")?.toInt() ?: 250
    private val seeds = System.getenv("SCAI_RANDOM_SEEDS")?.let { s -> s.substringBefore('-').toLong()..s.substringAfter('-').toLong() }
    private val done = ArrayDeque<String>()

    @Before fun asked() { assumeTrue("set SCAI_RANDOM_SEEDS to use the app at random", seeds != null); GearShelf.open() }
    @After fun unplug() = GearShelf.close()

    // The recording light never stops blinking, so the clock is moved by hand.
    private fun settle(ms: Long = 60) { compose.mainClock.autoAdvance = false; Thread.sleep(ms); compose.waitForIdle(); repeat(5) { compose.mainClock.advanceTimeBy(100); compose.waitForIdle() } }
    private fun say(what: String) { done += what; while (done.size > 40) done.removeFirst() }

    private fun label(n: SemanticsNode): String {
        fun of(x: SemanticsNode) = (x.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: x.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: x.config.getOrNull(SemanticsProperties.EditableText)?.text ?: "").take(50)
        return of(n).ifEmpty { n.children.joinToString(" ") { of(it) }.take(50) }.ifEmpty { "#${n.id}" }
    }

    /** Everything that can be used now. While a dialog or a menu is open, only what is in it. */
    private fun controls(): List<SemanticsNode> {
        val usable = SemanticsMatcher("something to use") { n -> SemanticsProperties.Disabled !in n.config && ACTIONS.any { it in n.config } }
        val nodes = compose.onAllNodes(usable).fetchSemanticsNodes().filter { it.boundsInRoot.width > 1 && it.boundsInRoot.height > 1 }
        return if (nodes.mapNotNull { it.root }.distinct().size > 1) nodes.filter { it.root === nodes.last().root } else nodes
    }

    private fun use(n: SemanticsNode, r: Random) {
        val c = n.config; fun ui(block: () -> Unit) = compose.runOnUiThread(block)
        val what = when {
            SemanticsActions.SetProgress in c -> { val range = c.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range ?: 0f..1f; val to = listOf(range.start, range.endInclusive, range.start + r.nextFloat() * (range.endInclusive - range.start)).random(r); ui { c[SemanticsActions.SetProgress].action?.invoke(to) }; "slide to $to" }
            SemanticsActions.SetText in c -> { val text = TYPED.random(r); ui { c[SemanticsActions.SetText].action?.invoke(AnnotatedString(text)) }; "type «${text.take(20)}»" }
            SemanticsActions.ScrollBy in c && SemanticsActions.OnClick !in c -> { val by = r.nextInt(-900, 900).toFloat(); ui { c[SemanticsActions.ScrollBy].action?.invoke(by, by) }; "scroll $by" }
            SemanticsActions.OnLongClick in c && r.nextInt(4) == 0 -> { ui { c[SemanticsActions.OnLongClick].action?.invoke() }; "hold" }
            else -> { ui { c.getOrNull(SemanticsActions.OnClick)?.action?.invoke() }; "press" }
        }
        say("$what: ${label(n)}")
    }

    private fun turn(r: Random) { val q = SCREENS.random(r); say("screen $q"); RuntimeEnvironment.setQualifiers(q); compose.activityRule.scenario.recreate(); settle(600) }

    private fun walk(what: String, begin: (Random) -> Unit, step: (Int, Random) -> Unit) {
        forgetFileProviderPaths(); MediaWriter.privateDir(app).listFiles()?.forEach { it.delete() }
        app.graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }; app.graph.settings.setLanguage("vi"); settle()
        val errors = app.graph.errors.errors; val unexpected = CopyOnWriteArrayList<String>()
        val listener = CoroutineScope(Dispatchers.Default).launch { errors.collect { if (it.category == ErrorCategory.UNKNOWN) unexpected += "${it.display}: ${it.detail}" } }
        for (seed in seeds!!) {
            val r = Random(seed); done.clear(); say("$what with seed $seed"); begin(r); settle(900)
            try { for (i in 1..steps) { step(i, r); check(!compose.activity.isFinishing) { "the app was left" } } } catch (e: Throwable) { throw AssertionError("after: ${done.joinToString(" | ")}", e) }
            assertEquals("after: ${done.joinToString(" | ")}", emptyList<String>(), unexpected.toList()); println("$what with seed $seed: $steps steps")
        }
        listener.cancel()
    }

    private fun photo(i: Int): Uri {
        val colours = if (i == 1) intArrayOf(0xFF1D3F66.toInt(), 0xFFE9B07B.toInt(), 0xFF6B3A2E.toInt()) else intArrayOf(0xFFFFFFFF.toInt(), 0xFFF2F2F2.toInt(), 0xFF101010.toInt())
        val w = if (i == 1) 900 else 600; val h = if (i == 1) 600 else 900
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w * .2f, h.toFloat(), colours, null, Shader.TileMode.CLAMP) })
        val f = File(MediaWriter.privateDir(app), "DSC0100$i.JPG"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        // The second one names no camera, like a file from a messenger.
        if (i == 1) ExifInterface(f).run {
            setAttribute(ExifInterface.TAG_MAKE, "SONY"); setAttribute(ExifInterface.TAG_MODEL, "ILME-FX30"); setAttribute(ExifInterface.TAG_LENS_MODEL, "Sonnar T* FE 55mm F1.8 ZA")
            setAttribute(ExifInterface.TAG_F_NUMBER, "2.8"); setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.004"); setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "800"); saveAttributes()
        }
        return Uri.fromFile(f)
    }

    private fun video() = File(MediaWriter.privateDir(app), "C0001.MP4").also { f -> javaClass.getResourceAsStream("/video/plain.mp4")!!.use { i -> f.outputStream().use(i::copyTo) } }.let(Uri::fromFile)

    @Test fun theFrameEditor() {
        var files = emptyList<Uri>()
        fun open(r: Random) { frames.open(files, FrameTemplates.all.random(r).id); compose.waitUntil(60_000) { Thread.sleep(20); frames.draft.value != null }; settle(600) }
        walk("frame editor", begin = { r -> frames.close(); settle(); files = if (r.nextBoolean() && HostVideo.ready) listOf(video(), photo(1)) else listOf(photo(1), photo(2)); open(r) }) { i, r ->
            if (frames.draft.value == null) open(r)
            controls().randomOrNull(r)?.let { use(it, r) }; settle(if (i % 10 == 0) 500 else 60)
            // Whatever was chosen has to give a picture.
            if (i % 8 == 0) frames.draft.value?.let { d ->
                // On another thread while the main one goes on: the editor may still be opening the photo and needs the main thread for that.
                val f = frames; val made = CoroutineScope(Dispatchers.Default).async { f.renderer.preview(f.photo(d.photo), d.style, 360, 360) }; val until = System.nanoTime() + 60_000_000_000
                while (!made.isCompleted) { check(System.nanoTime() < until) { "no picture after a minute" }; settle(20) }
                val b = runBlocking { made.await() }; check(b.width > 20 && b.height > 20) { "a picture of ${b.width} × ${b.height}" } }
            if (r.nextInt(60) == 0) turn(r)
        }
    }

    @Test fun theWholeAppWithACamera() {
        var cam = TestCameraSession(emptySet())
        fun attach(r: Random) {
            val model = listOf("ILME-FX30", "ZV-E10", "ILCE-7M4", "ZV-E1").random(r)
            cam = if (model == "ILCE-7M4") ScriptedCamera.session(model = model) else ScriptedCamera.withoutDial(model, if (model == "ZV-E1") "expo.movie.M" else "expo.M")
            cam.capabilities.value = Capability.entries.toSet() - Capability.ZOOM; cam.captureDelayMs = 200; cam.stepsApply = true
            cam.card = { delay(300); if (r.nextInt(5) == 0) throw IOException("the card does not answer") else CARD }
            compose.runOnIdle { app.graph.connection.attachForTest(cam) }; settle(500)
        }
        walk("whole app", begin = { r -> photo(1); attach(r) }) { i, r ->
            val nodes = controls(); val pages = nodes.filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
            (if (pages.isNotEmpty() && r.nextInt(10) == 0) pages.random(r) else nodes.randomOrNull(r))?.let { use(it, r) } ?: compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            settle(if (i % 10 == 0) 500 else 60)
            when (r.nextInt(120)) {
                0, 1 -> turn(r)
                2, 3 -> { say("another camera"); attach(r) }
                4 -> { say("disconnected"); runBlocking { app.graph.connection.disconnect() }; settle(500); attach(r) }
                5, 6 -> { say("recording on the camera"); cam.status.value = cam.status.value.let { it.copy(recording = !it.recording) }; settle() }
                7, 8, 9 -> { say("mode on the camera"); cam.properties.value.firstOrNull { it.id == PropId.EXPOSURE_MODE }?.let { m -> val o = m.options.random(r); cam.properties.value = cam.properties.value.map { if (it.code == m.code) it.copy(currentKey = o.key, valueLabel = o.label, currentTag = o.tag) else it } }; settle() }
                10, 11 -> if (compose.activity.onBackPressedDispatcher.hasEnabledCallbacks()) { say("back"); compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(200) }
                12 -> { say("fewer values"); cam.properties.value = cam.properties.value.shuffled(r).take(r.nextInt(2, 9)); settle() }
            }
        }
    }

    private companion object {
        val ACTIONS = listOf(SemanticsActions.OnClick, SemanticsActions.OnLongClick, SemanticsActions.SetProgress, SemanticsActions.SetText, SemanticsActions.ScrollBy)
        val TYPED = listOf("", "50", "Trần Đắc Nhân", "0", "-1", "1/8000", "999.999.1.1", "ä😀\n".repeat(12), "99999999999", "35mm F1.8 ", "DSC")
        val SCREENS = listOf("+w393dp-h851dp-port", "+w851dp-h393dp-land", "+w320dp-h568dp-port", "+w1280dp-h800dp-land", "+w800dp-h360dp-land")
        val CARD = (1..7).map { RemoteMediaItem("$it", "DSC0000$it.${if (it == 7) "MP4" else if (it % 2 == 0) "ARW" else "JPG"}", 1000L * it, 1_700_000_000_000L + it, if (it == 7) MediaKind.VIDEO else if (it % 2 == 0) MediaKind.RAW else MediaKind.PHOTO) }
    }
}
