package app.scai.core.frames

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.roundToInt

/** No camera and no lens may sink into the ground of a frame, whatever its colour; and nothing but the ground may change for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LiftTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()

    /** A camera seen from the front: grip on the left, body, lens mount; [grip] and [body] are its colours. */
    private class Make(val name: String, val grip: Int, val body: Int) : Pictures {
        private val front = Bitmap.createBitmap(600, 420, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = body; c.drawRoundRect(20f, 60f, 580f, 410f, 40f, 40f, p); c.drawRoundRect(220f, 10f, 380f, 120f, 20f, 20f, p)
            p.color = grip; c.drawRoundRect(10f, 50f, 170f, 415f, 50f, 50f, p)
            p.color = 0xFF9A9CA2.toInt(); c.drawCircle(340f, 240f, 120f, p); p.color = 0xFF20304A.toInt(); c.drawCircle(340f, 240f, 100f, p)
        }
        override fun of(gear: Gear) = front
        override fun back(gear: Gear) = Back(front, RectF(.3f, .3f, .8f, .8f))
        override fun own(name: String?): Bitmap? = null
    }
    private val makes = listOf(
        Make("black", 0xFF131316.toInt(), 0xFF17171A.toInt()), Make("dark grey", 0xFF26262A.toInt(), 0xFF303035.toInt()), Make("black and grey", 0xFF151518.toInt(), 0xFF54565C.toInt()),
        Make("middle grey", 0xFF606268.toInt(), 0xFF6C6E74.toInt()), Make("silver", 0xFF1A1A1D.toInt(), 0xFFB9BBC0.toInt()), Make("white", 0xFFF1F1EE.toInt(), 0xFFF6F6F3.toInt()), Make("blue", 0xFF232C40.toInt(), 0xFF2B3550.toInt()))
    private val frames = FrameTemplates.all.filter { it.id.startsWith("gear_") || it.id.startsWith("device_") }
    private val colours = listOf(0xFF1E2A44, 0xFF2F5D50, 0xFF8A3B2E, 0xFF5A5A5E, 0xFF7A8594, 0xFFC8B79A, 0xFFB9C4D0, 0xFFE8D7C6, 0xFF3A3A3D, 0xFF9A9A9A).map { it.toInt() }

    private fun photo(t: FrameTemplate) = SamplePhoto.of(ctx, t)
    private fun drawn(r: FrameRenderer, c: Comp, w: Int): Bitmap { val h = (w * c.h / c.w).roundToInt(); return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { r.paint(Canvas(it), c, w, h) } }
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    @Test fun `every product can be seen on every ground`() {
        val grounds = Ground.entries.filter { it != Ground.COLOR }.map { it.name to { s: FrameStyle -> s.copy(ground = it) } } + colours.map { Shade.hex(it) to { s: FrameStyle -> s.copy(ground = Ground.COLOR, color = it) } }
        val lost = ArrayList<String>(); var least = 1f to ""; var helped = 0; var n = 0
        makes.forEachIndexed { i, m -> val r = FrameRenderer(ctx, m) { Locale("vi") }
            // Every camera meets every ground, every frame meets every camera and every ground, but not all three with each other: that would take minutes.
            frames.forEachIndexed { j, t -> for ((k, ground) in grounds.withIndex()) { if ((i + j + k) % 4 != 0) continue; val (name, change) = ground
                val c = r.compose(photo(t), change(t.style())); assertTrue(t.id, c.products.isNotEmpty()); val w = 480; val with = drawn(r, c, w)
                val all = c.products; c.products = emptyList(); val without = drawn(r, c, w)
                for (l in all) {
                    // Where it lies in this drawing; the small drawing that the light comes from is never larger than 480 pixels.
                    val z = w / (c.w * minOf(1f, 480f / maxOf(c.w, c.h))); val at = l.place!!.let { RectF(it.left * z, it.top * z, it.right * z, it.bottom * z) }
                    val o = Contour(l.inner); val before = o.shown(without, at); val after = o.shown(with, at); n++
                    if (after > before + .1f) helped++
                    if (after < least.first) least = after to "${m.name} ${t.id} $name"
                    if (after < .55f) lost += "${m.name} ${t.id} $name: %.2f, without a light %.2f".format(Locale.US, after, before)
                }
                with.recycle(); without.recycle()
            } }
        }
        println("$n products on grounds, $helped helped by a light; least seen: $least")
        assertTrue(lost.joinToString("\n"), lost.isEmpty()); assertTrue(helped > 40)
    }

    @Test fun `only the ground changes, not the photo, the product or the letters`() {
        for (t in frames) for (m in listOf(makes[0], makes[5])) for (g in listOf(Ground.BLACK, Ground.WHITE, Ground.GREY, Ground.PHOTO)) {
            val r = FrameRenderer(ctx, m) { Locale("vi") }; val c = r.compose(photo(t), t.style().copy(ground = g)); val with = drawn(r, c, 700); val all = c.products; c.products = emptyList(); val without = drawn(r, c, 700)
            if (all.all { it.light == null }) { assertTrue(t.id, px(with).contentEquals(px(without))); continue }
            // Where the photo and the products lie, every pixel is the same.
            val f = 700 / c.w; val p = c.photo!!; val a = px(with); val b = px(without)
            for (y in 0 until with.height step 3) for (x in 0 until 700 step 3) {
                val inside = x / f > p.left + 3 && x / f < p.right - 3 && y / f > p.top + 3 && y / f < p.bottom - 3
                if (inside) assertEquals("${t.id} $g photo at $x,$y", b[y * 700 + x], a[y * 700 + x])
            }
            for (l in all) {
                val at = l.place!!; val k = 700 / (c.w * minOf(1f, 480f / maxOf(c.w, c.h)))
                val x = (at.centerX() * k).roundToInt(); val y = (at.top + at.height() * .85f).let { it * k }.roundToInt()
                assertEquals("${t.id} $g product", b[y * 700 + x], a[y * 700 + x])
            }
        }
    }

    @Test fun `the file gets the same light as the preview`() {
        val r = FrameRenderer(ctx, makes[0]) { Locale("vi") }
        for (t in frames) {
            val s = t.style().copy(ground = Ground.BLACK); val a = r.compose(photo(t), s); val b = r.compose(photo(t), s) { c, to, _ -> c.drawRect(to, Paint().apply { color = Color.RED }) }
            drawn(r, a, 300); drawn(r, b, 1100)
            assertEquals(t.id, a.products.map { it.light?.run { color to strength } }, b.products.map { it.light?.run { color to strength } }); assertNotNull(t.id, a.products.first().light)
        }
    }

    @Test fun `black on white, grey on white and white on a colour stay as they are`() {
        fun light(m: Make, s: (FrameStyle) -> FrameStyle) = FrameTemplates["device_below"].let { t -> val r = FrameRenderer(ctx, m) { Locale("vi") }; val c = r.compose(photo(t), s(t.style())); drawn(r, c, 400); c.products.single().light }
        assertNull(light(makes[0]) { it.copy(ground = Ground.WHITE) }); assertNull(light(makes[3]) { it.copy(ground = Ground.WHITE) }); assertNull(light(makes[0]) { it.copy(ground = Ground.GREY) })
        assertNull(light(makes[5]) { it.copy(ground = Ground.COLOR, color = 0xFF8A3B2E.toInt()) }); assertNull(light(makes[5]) { it.copy(ground = Ground.COLOR, color = 0xFF5A5A5E.toInt()) })
        // Bright behind black, a shadow behind white; never stronger than a gentle light.
        val bright = light(makes[0]) { it.copy(ground = Ground.BLACK) }!!; assertTrue(Shade.luminance(bright.color) > .6f); assertTrue(bright.strength <= .38f)
        val shadow = light(makes[5]) { it.copy(ground = Ground.WHITE) }!!; assertTrue(Shade.luminance(shadow.color) < .05f); assertTrue(shadow.strength <= .22f)
        // It has a touch of the colour of the ground.
        val blue = light(makes[0]) { it.copy(ground = Ground.COLOR, color = 0xFF1E2A44.toInt()) }!!; assertTrue(Color.blue(blue.color) > Color.red(blue.color) + 15)
    }
}
