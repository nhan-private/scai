package app.scai.core.frames

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The camera's name on the photo or video itself: at nine places, readable on every ground, and only what the file says. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ShotOnTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val renderer = FrameRenderer(ctx, Pictures.None) { Locale("vi") }
    private val frames = FrameTemplates.all.filter { it.category == Category.SHOT_ON }
    private val info = PhotoInfo(model = "ILME-FX30", lens = "E 11mm F1.8", focal = 11.0, aperture = 4.0, exposure = 1 / 50.0, iso = 800, taken = LocalDateTime.of(2026, 12, 24, 17, 42))

    private fun photo(w: Int = 1200, h: Int = 800, info: PhotoInfo = this.info, movie: Movie? = null, paint: (Canvas) -> Unit) = FramePhoto("x", "C0001.MP4", Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { paint(Canvas(it)) }, w, h, info, movie = movie)
    private fun plain(color: Int, w: Int = 1200, h: Int = 800, movie: Movie? = null) = photo(w, h, movie = movie) { it.drawColor(color) }
    private val moving = Movie(millis = 4000, fps = 59.94, bitrate = 100_000_000, mime = "video/hevc", bytes = 50_000_000)

    private fun linear(v: Int) = (v / 255.0).let { if (it <= .04045) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }
    private fun light(c: Int): Double = .2126 * linear(Color.red(c)) + .7152 * linear(Color.green(c)) + .0722 * linear(Color.blue(c))
    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    private fun contrast(a: Double, b: Double) = (max(a, b) + .05) / (min(a, b) + .05)
    private fun box(b: Bitmap, ink: (Double) -> Boolean): Rect? {
        var r: Rect? = null; val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        for (y in 0 until b.height) for (x in 0 until b.width) if (ink(light(px[y * b.width + x]))) r = r?.apply { union(x, y) } ?: Rect(x, y, x, y)
        return r
    }
    private fun sheet(name: String, all: List<Pair<String, Bitmap>>, columns: Int) {
        val cell = all.maxOf { it.second.width }; val rows = all.chunked(columns); val out = Bitmap.createBitmap(columns * (cell + 12), rows.sumOf { r -> r.maxOf { it.second.height } + 28 }, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(0xFF8A8D92.toInt())
        val p = Paint().apply { textSize = 16f; color = Color.WHITE; isAntiAlias = true }; var y = 0
        rows.forEach { r -> r.forEachIndexed { k, (n, b) -> c.drawText(n, k * (cell + 12) + 4f, y + 18f, p); c.drawBitmap(b, k * (cell + 12) + 4f, y + 24f, null) }; y += r.maxOf { it.second.height } + 28 }
        File("build/screenshots").mkdirs(); File("build/screenshots/$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `nine frames, each with nine places for its mark`() {
        assertEquals(9, frames.size); val ground = light(0xFF5A5F66.toInt()); val made = ArrayList<Pair<String, Bitmap>>()
        for (t in frames) for (upright in listOf(false, true)) for (s in Spot.entries) {
            val p = if (upright) plain(0xFF5A5F66.toInt(), 800, 1200) else plain(0xFF5A5F66.toInt()); val b = renderer.preview(p, t.style().copy(spot = s), 600, 600); val name = "${t.id} $s ${if (upright) "upright" else ""}"
            val r = box(b) { abs(it - ground) > .04 }; assertTrue("$name: no mark", r != null); r!!; val left = r.left; val right = b.width - 1 - r.right; val top = r.top; val below = b.height - 1 - r.bottom
            assertTrue("$name reaches the edge: $r of ${b.width}x${b.height}", minOf(left, right, top, below) >= 8)
            when { s.x < .4f -> assertTrue("$name $r", left <= right); s.x > .6f -> assertTrue("$name $r", right <= left); else -> assertTrue("$name $r", abs(left - right) <= b.width * .04f) }
            when { s.y < .4f -> assertTrue("$name $r", top < below); s.y > .6f -> assertTrue("$name $r", below < top); else -> assertTrue("$name $r", abs(top - below) <= b.height * .06f) }
            if (!upright && t.id in setOf("shot_classic", "shot_camera", "shot_time")) made += name to renderer.preview(p, t.style().copy(spot = s), 360, 360)
        }
        sheet("frames_shot_places", made, 9)
    }

    private val grounds = listOf("white" to plain(Color.WHITE), "black" to plain(Color.BLACK), "grey" to plain(0xFF808080.toInt()), "light grey" to plain(0xFFC8C8C8.toInt()), "sky" to plain(0xFF9CC4E8.toInt()), "sun" to plain(0xFFFFD54A.toInt()),
        "stripes" to photo { c -> val p = Paint(); for (i in 0 until 60) { p.color = if (i % 2 == 0) Color.WHITE else 0xFF303030.toInt(); c.drawRect(i * 20f, 0f, i * 20f + 20, 800f, p) } },
        "white video" to plain(Color.WHITE, movie = moving), "black video" to plain(Color.BLACK, movie = moving))

    /** The pixels inside the letters, and those of the ground beside them with its shade and the soft edge of the letters. */
    private class Where(val inside: IntArray, val beside: IntArray)
    /** Found on black, where the letters are white; only on the photo. Null for a frame that writes nothing there. */
    private fun where(t: FrameTemplate): Where? {
        val black = plain(Color.BLACK); val style = t.style().let { if (Control.LETTERS in t.uses) it.copy(letters = Letters.WHITE) else it }; val b = renderer.preview(black, style, SIDE, SIDE); val c = renderer.compose(black, style); val f = b.width / c.w
        val on = c.photo?.let { Rect((it.left * f).toInt() + 14, (it.top * f).toInt() + 14, (it.right * f).toInt() - 14, (it.bottom * f).toInt() - 14) } ?: Rect(6, 6, b.width - 6, b.height - 6); if (!on.intersect(6, 6, b.width - 6, b.height - 6)) return null
        val px = pixels(b); val w = b.width; val mask = BooleanArray(px.size); val mark = Rect(w, b.height, 0, 0)
        for (y in on.top until on.bottom) for (x in on.left until on.right) if (light(px[y * w + x]) > .22) { mask[y * w + x] = true; mark.union(x, y) }
        if (mark.isEmpty) return null
        // The portrait is a picture of its own; only the letters beside it count.
        if (t.id == "shot_name") mark.left += mark.height() + 12
        // Below the four colours, which are those of the photo, stands the mark.
        if (t.id == "light_four") mark.top = mark.bottom - mark.height() / 5
        val inside = ArrayList<Int>(); val beside = ArrayList<Int>()
        for (y in mark.top - 5..mark.bottom + 5) for (x in mark.left - 5..mark.right + 5) {
            fun any(r: Int): Boolean { for (v in -r..r) for (u in -r..r) if (mask[(y + v) * w + x + u]) return true; return false }
            fun all(): Boolean { for (v in -1..1) for (u in -1..1) if (!mask[(y + v) * w + x + u]) return false; return true }
            val i = y * w + x; if (mask[i]) { if (all()) inside += i } else if (any(5) && !any(1)) beside += i
        }
        return Where(inside.toIntArray(), beside.toIntArray())
    }
    /** How light the letters are, and how light the least favourable tenth of the ground beside them is. */
    private fun lights(b: Bitmap, at: Where): Pair<Double, Double> {
        val px = pixels(b); val core = at.inside.map { light(px[it]) }.sorted(); val ring = at.beside.map { light(px[it]) }.sorted(); val ink = core[core.size / 2]
        return ink to ring[if (ink > .5) ring.size * 9 / 10 else ring.size / 10]
    }

    @Test fun `letters can be read on every ground, also when the picture moves`() {
        val made = ArrayList<Pair<String, Bitmap>>(); val lowest = LinkedHashMap<String, Double>()
        for (t in frames) {
            val at = where(t)!!; assertTrue("${t.id}: nothing written", at.inside.size > 20 && at.beside.size > 20)
            for ((name, p) in grounds) for (l in Letters.entries) {
                if (l != Letters.AUTO && name != "grey") continue
                val style = t.style().copy(letters = l); val (ink, worst) = lights(renderer.preview(p, style, SIDE, SIDE), at); val c = contrast(ink, worst); lowest[t.id] = min(lowest[t.id] ?: 99.0, c)
                assertTrue("${t.id} on $name ($l): letters $ink on $worst, contrast $c", c >= 3)
                if (l == Letters.AUTO) made += "${t.id} $name" to renderer.preview(p, style, 300, 300)
                if (p.movie != null && t.id != "shot_glass") assertTrue("${t.id}: letters on a video are white, $ink", ink > .75)
            }
        }
        sheet("frames_shot_grounds", made, grounds.size)
        println("lowest contrast of the letters: " + lowest.entries.joinToString { "${it.key} ${"%.1f".format(Locale.US, it.value)}" })
    }

    @Test fun `the other frames that write on the photo can be read as well`() {
        val made = ArrayList<Pair<String, Bitmap>>(); val low = ArrayList<String>(); val lowest = LinkedHashMap<String, Double>()
        for (t in FrameTemplates.all) {
            // A ticket is paper, and the portrait has a colour of its own: neither writes on the photo.
            if (t.category == Category.SHOT_ON || t.category == Category.TICKET || t.id == "author_simple") continue; val at = where(t)?.takeIf { it.inside.size > 20 && it.beside.size > 20 } ?: continue
            for ((name, p) in grounds) {
                val (ink, worst) = lights(renderer.preview(p, t.style(), SIDE, SIDE), at); val c = contrast(ink, worst); lowest[t.id] = min(lowest[t.id] ?: 99.0, c)
                if (c < 3) low += "${t.id} on $name: letters ${"%.2f".format(Locale.US, ink)} on ${"%.2f".format(Locale.US, worst)}, contrast ${"%.1f".format(Locale.US, c)}"
                made += "${t.id} $name" to renderer.preview(p, t.style(), 300, 300)
            }
        }
        sheet("frames_letters_on_photo", made, grounds.size); println("on the photo: " + lowest.entries.joinToString { "${it.key} ${"%.1f".format(Locale.US, it.value)}" })
        assertEquals("", low.joinToString("\n"))
    }

    @Test fun `a file that names no camera gets no "Shot on" without a camera`() {
        fun written(t: FrameTemplate, i: PhotoInfo, style: FrameStyle = t.style()): Rect? = box(renderer.preview(photo(info = i) { it.drawColor(0xFF5A5F66.toInt()) }, style, 600, 600)) { it > .6 }
        val taken = info.taken; sheet("frames_shot_bare", listOf(PhotoInfo(), PhotoInfo(taken = taken), PhotoInfo(make = "SONY"), PhotoInfo(make = "Apple", model = "iPhone 17 Pro")).flatMap { i -> frames.map { it.id to renderer.preview(photo(info = i) { c -> c.drawColor(0xFF5A5F66.toInt()) }, it.style(), 330, 330) } }, 9)
        for (t in frames) {
            // The portrait and the date are known without a camera; nothing else is written.
            if (t.id != "shot_name") assertEquals("${t.id}: nothing to say", null, written(t, PhotoInfo()))
            val named = written(t, PhotoInfo(cameraText = "FX30")); assertTrue("${t.id}: $named", named != null)
            if (t.id != "shot_format") assertTrue("${t.id}: the person's own words", written(t, PhotoInfo(), t.style().copy(texts = mapOf(Slot.TITLE to "Đà Lạt"))) != null)
        }
        assertTrue(written(FrameTemplates["shot_time"], PhotoInfo(taken = taken)) != null)
    }

    @Test fun `on an upright picture the mark is as large as on a lying one`() {
        for (t in frames.filter { it.id in setOf("shot_classic", "shot_camera", "shot_glass", "shot_cinema") }) {
            fun part(w: Int, h: Int) = box(renderer.preview(plain(0xFF303236.toInt(), w, h), t.style(), 700, 700)) { it > .6 }!!.width() / (700f * min(w, h) / max(w, h))
            val lying = part(1920, 1080); val upright = part(1080, 1920); assertTrue("${t.id}: $lying of the short side, upright $upright", abs(upright / lying - 1) < .12f)
        }
    }

    @Test fun `place and colour of the letters are kept in a style`() {
        for (s in Spot.entries) for (l in Letters.entries) { val a = FrameTemplates["shot_classic"].style().copy(spot = s, letters = l); val b = FrameStyle.of(a.toJson())!!; assertEquals(s, b.spot); assertEquals(l, b.letters) }
        val old = FrameTemplates["shot_line"].style(); val b = FrameStyle.of(old.toJson())!!; assertEquals("the place of the design", null, b.spot); assertEquals(Letters.AUTO, b.letters)
    }

    private companion object { /** Large enough that the strokes of the smallest letters are some pixels wide. */ const val SIDE = 1500 }
}
