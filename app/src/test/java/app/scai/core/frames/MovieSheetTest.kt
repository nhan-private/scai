package app.scai.core.frames

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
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
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** A frame for a video is the same frame as for a photo: taken apart into what stands still and what moves, and put together again, nothing has changed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MovieSheetTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val renderer = FrameRenderer(ctx, Pictures.None) { Locale("vi") }
    private val vivid = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(Kit.VIVIDNESS) })
    private val filter = Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG

    /** Puts the parts together in the way the graphics chip does it, with one picture. */
    private fun together(s: MovieSheet, photo: FramePhoto): Bitmap {
        val out = Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(Color.BLACK)
        for (p in s.parts) when (p) {
            is MovieSheet.Ground -> c.drawBitmap(photo.ground, null, p.to, Paint(filter).apply { colorFilter = vivid })
            is MovieSheet.Window -> {
                val b = photo.small; val src = Rect((p.crop.left * b.width).roundToInt(), (p.crop.top * b.height).roundToInt(), (p.crop.right * b.width).roundToInt(), (p.crop.bottom * b.height).roundToInt())
                c.saveLayer(null, null); c.drawBitmap(b, src, p.to, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
                s.mask?.let { c.drawBitmap(full(it), 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }) }
                c.restore()
            }
            is MovieSheet.Pane -> {
                fun shape(inset: Float) = Path().apply { addRoundRect(RectF(p.at).apply { inset(inset, inset) }, p.corner - inset, p.corner - inset, Path.Direction.CW) }
                fun behind(b: Bitmap, f: Float, part: Float = 1f) = c.drawBitmap(b, Matrix().apply { setRectToRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), p.on, Matrix.ScaleToFit.FILL); postScale(f, f, p.at.centerX(), p.at.centerY()) }, Paint(filter).apply { alpha = (part * 255).roundToInt(); colorFilter = vivid })
                // The video itself, cut to whole pixels of the picture as for photos.
                fun itself(part: Float) {
                    val at = p.at; val on = p.on; val b = photo.small; val w = on.width() * Kit.HAZE; val h = on.height() * Kit.HAZE; val left = at.centerX() - (at.centerX() - on.left) * Kit.HAZE; val top = at.centerY() - (at.centerY() - on.top) * Kit.HAZE
                    val src = Rect(((at.left - left) / w * b.width).roundToInt(), ((at.top - top) / h * b.height).roundToInt(), ((at.right - left) / w * b.width).roundToInt(), ((at.bottom - top) / h * b.height).roundToInt())
                    c.drawBitmap(b, src, at, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply { alpha = (part * 255).roundToInt() })
                }
                // Clear glass: a finer copy over the soft one, and the video itself over both.
                c.save(); c.clipPath(shape(0f)); behind(photo.haze, Kit.HAZE); behind(photo.mist, Kit.HAZE, minOf(p.clear * 2, 1f)); if (p.clear > .5f) itself(p.clear * 2 - 1); c.restore()
                for (i in 0 until 5) { c.save(); c.clipPath(shape(p.rim * i / 5)); c.clipOutPath(shape(p.rim * (i + 1) / 5)); behind(photo.mist, Kit.RIM + i * Kit.RIM_STEP); c.restore() }
            }
        }
        c.drawBitmap(s.still, 0f, 0f, null)
        return out
    }
    /** With all colours: a bitmap that has only a mask touches nothing where it is empty, so it could not take anything away. */
    private fun full(mask: Bitmap) = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(mask, 0f, 0f, null) }
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    private fun off(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))

    private fun compare(t: FrameTemplate, style: FrameStyle, what: String, thinly: Int = 250): String? {
        val photo = SamplePhoto.of(ctx, t); val c = renderer.compose(photo, style); val at = c.photo!!; val f = 560f / c.w.coerceAtLeast(c.h)
        // A size in which the photo has whole pixels, as a video always has: otherwise its last line would be mixed with the ground in another way.
        val whole = (0..400).map { ((at.width() * f).roundToInt() + it) / at.width() }.first { abs(at.height() * it - (at.height() * it).roundToInt()) < .03f }
        val fit = Fit.of(c, whole, 2, 2)
        val one = Bitmap.createBitmap(fit.w, fit.h, Bitmap.Config.ARGB_8888); c.before(); renderer.draw(Canvas(one), c, fit)
        val s = renderer.movie(photo, style, fit); val two = together(s, photo)
        assertTrue("${t.id} $what has no place for the video", s.windows.isNotEmpty())
        assertEquals(s.parts.any { it is MovieSheet.Ground }, s.mask != null)
        // Along the edge of the video one line of pixels is mixed a little differently, because two layers meet there; anything wider is a mistake.
        val a = px(one); val b = px(two); val w = fit.w; val differs = BooleanArray(a.size) { off(a[it], b[it]) > 6 }; val most = a.indices.maxOf { off(a[it], b[it]) }
        val wrong = (1 until fit.h - 1).sumOf { y -> (1 until w - 1).count { x -> (-1..1).all { j -> (-1..1).all { i -> differs[(y + j) * w + x + i] } } } }; val thin = differs.count { it }
        if (wrong > 0 || thin > a.size / thinly) { File("build/screenshots/movie").mkdirs(); for ((n, x) in listOfNotNull("photo" to one, "video" to two, "still" to s.still, s.mask?.let { m -> "mask" to Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(-16777216); drawBitmap(m, 0f, 0f, Paint().apply { color = -1 }) } } })) File("build/screenshots/movie/${t.id}_${what}_$n.png").outputStream().use { x.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return if (wrong > 0 || thin > a.size / thinly) "${t.id} $what: $wrong of ${a.size} pixels lie in a place that is wrong, $thin differ, at most by $most" else null
    }
    private fun all(change: (FrameStyle) -> FrameStyle, what: String) { val bad = FrameTemplates.all.mapNotNull { compare(it, change(it.style()), what) }; assertTrue(bad.joinToString("\n"), bad.isEmpty()) }

    @Test fun `every frame as it is designed`() = all({ it }, "designed")
    @Test fun `every frame on a blurred dark ground`() = all({ it.copy(ground = Ground.BLUR_DARK) }, "dark")
    @Test fun `every frame on a blurred light ground, upright, with round corners and a strong shadow`() = all({ it.copy(ground = Ground.BLUR_LIGHT, corner = .6f, shadow = 1f, ratio = Ratio.STORY) }, "light")

    /** From .75 on the picture itself is seen through the glass; there every edge in it shows a shift by part of a pixel. */
    @Test fun `glass of every clearness`() = listOf(0f, .3f, .7f, .75f, .85f, 1f).forEach { g ->
        val bad = FrameTemplates.all.filter { Control.GLASS in it.uses }.mapNotNull { compare(it, it.style().copy(glass = g), "glass $g", if (g > .75f) 40 else 250) }; assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun `in full size the video lies on whole pixels and is not resized`() {
        for (t in FrameTemplates.all) for (step in listOf(2, 16)) {
            val sample = SamplePhoto.of(ctx, t); val wide = sample.width >= sample.height
            val photo = FramePhoto(sample.key, sample.name, sample.small, if (wide) 3840 else 2160, if (wide) 2160 else 3840, sample.info)
            val c = renderer.compose(photo, t.style()); val f = Kit.unit(photo.width, photo.height); val fit = Fit.of(c, f, step, step); val at = c.photo!!
            assertEquals(t.id, 0, fit.w % step); assertEquals(t.id, 0, fit.h % step)
            val left = at.left * f + fit.dx; val top = at.top * f + fit.dy
            assertEquals("${t.id} left", left.roundToInt().toFloat(), left, .02f); assertEquals("${t.id} top", top.roundToInt().toFloat(), top, .02f)
            assertEquals("${t.id} width", photo.width.toFloat(), at.width() * f, .05f)
            // Where the picture reaches the edge there is no line of ground beside it.
            if (at.left < .01f) assertTrue("${t.id} $step: $left", left < .02f && left > -step); if (at.top < .01f) assertTrue("${t.id} $step: $top", top < .02f && top > -step)
            if (c.w - at.right < .01f) assertTrue("${t.id} $step right", at.right * f + fit.dx > fit.w - .02f); if (c.h - at.bottom < .01f) assertTrue("${t.id} $step bottom", at.bottom * f + fit.dy > fit.h - .02f)
            // And nothing else of the design is pushed off the sheet.
            assertTrue("${t.id} $step", abs(fit.w - c.w * f) <= step && abs(fit.h - c.h * f) <= step)
        }
    }

    @Test fun `a mask is made only where the ground moves too`() {
        val t = FrameTemplates["bar_two_lines"]; val photo = SamplePhoto.of(ctx, t); val c = renderer.compose(photo, t.style()); val fit = Fit.of(c, .3f, 2, 2)
        assertNull(renderer.movie(photo, t.style(), fit).mask)
        val blurred = t.style().copy(ground = Ground.BLUR_DARK); val m = renderer.movie(photo, blurred, Fit.of(renderer.compose(photo, blurred), .3f, 2, 2)); assertNotNull(m.mask)
        // The mask is full in the middle of the video and empty at the edge of the sheet below it.
        val w = m.windows.single().to; val mask = m.mask!!
        assertEquals(255, Color.alpha(mask.getPixel(w.centerX().toInt(), w.centerY().toInt()))); assertEquals(0, Color.alpha(mask.getPixel(m.width / 2, m.height - 2)))
        assertEquals(0, Color.alpha(m.still.getPixel(w.centerX().toInt(), w.centerY().toInt())))
        assertTrue(min(m.width, m.height) > 0)
    }
}
