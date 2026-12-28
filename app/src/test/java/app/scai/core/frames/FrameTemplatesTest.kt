package app.scai.core.frames

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

/** Draws every frame for real; the sheets are written to build/screenshots/frames_*.png for people to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class FrameTemplatesTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val renderer = FrameRenderer(ctx, Pictures.None) { Locale("vi") }

    private fun sheet(name: String, pictures: List<Pair<String, Bitmap>>, columns: Int, cell: Int) {
        val rows = pictures.chunked(columns); val heights = rows.map { r -> r.maxOf { it.second.height } + 26 }
        val out = Bitmap.createBitmap(columns * (cell + 12), heights.sum(), Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(0xFF8A8D92.toInt())
        val p = Paint().apply { textSize = 15f; color = Color.WHITE; isAntiAlias = true }
        var y = 0
        rows.forEachIndexed { i, r -> r.forEachIndexed { k, (n, b) -> c.drawText(n, k * (cell + 12) + 4f, y + 17f, p); c.drawBitmap(b, k * (cell + 12) + 4f, y + 22f, null) }; y += heights[i] }
        File("build/screenshots").mkdirs(); File("build/screenshots/$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `every frame is drawn`() {
        FrameTemplates.all.chunked(16).forEachIndexed { n, part ->
            sheet("frames_${n + 1}", part.map { t -> t.id to renderer.preview(SamplePhoto.of(ctx, t), t.style(), 460, 460) }, 4, 460)
        }
        assertEquals(FrameTemplates.all.size, FrameTemplates.all.map { it.id }.toSet().size)
    }

    @Test fun `a photo without details still gets a clean frame`() {
        val s = SamplePhoto.of(ctx, FrameTemplates["blur_date"])
        val bare = s.with(PhotoInfo())
        sheet("frames_bare", FrameTemplates.all.map { it.id to renderer.preview(bare, it.style(), 220, 220) }, 8, 220)
        // No detail is made up: no camera, no settings.
        assertNull(bare.info.cameraName); assertTrue(!bare.info.hasSettings)
    }

    /** One picture for every product: only whether something changes counts here, not what it looks like. */
    private val stand = object : Pictures {
        private val b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.DKGRAY) }
        override fun of(gear: Gear) = b; override fun back(gear: Gear) = Back(b, RectF(.2f, .2f, .8f, .8f)); override fun own(name: String?): Bitmap? = b.takeIf { name != null }
    }
    private fun FrameRenderer.pixels(p: FramePhoto, s: FrameStyle) = preview(p, s, 300, 300).let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }

    /** Photos that came through a messenger name no camera. The editor says so in exactly those frames that then lack a name, a mark or a picture. */
    @Test fun `a frame that lacks the camera says so`() {
        val r = FrameRenderer(ctx, stand) { Locale("vi") }
        for (bare in listOf(PhotoInfo(), PhotoInfo(focal = 35.0, aperture = 2.8, exposure = .008, iso = 400))) {
            val fx30 = bare.copy(make = "SONY", model = "ILME-FX30")
            val changes = FrameTemplates.all.filter { t -> val p = SamplePhoto.of(ctx, t); !r.pixels(p.with(bare), t.style()).contentEquals(r.pixels(p.with(fx30), t.style())) }.map { it.id }
            assertEquals(changes, FrameTemplates.all.filter { r.nameless(SamplePhoto.of(ctx, it).with(bare), it.style()) }.map { it.id })
            assertTrue(FrameTemplates.all.none { r.nameless(SamplePhoto.of(ctx, it).with(fx30), it.style()) })
        }
        // Nothing is missing any more when the person hides the name or chooses a mark.
        assertTrue(r.nameless(SamplePhoto.of(ctx, FrameTemplates["white_mark"]).with(PhotoInfo()), FrameStyle("white_mark")))
        assertTrue(!r.nameless(SamplePhoto.of(ctx, FrameTemplates["white_mark"]).with(PhotoInfo()), FrameStyle("white_mark", mark = Mark.SONY)))
    }

    /** A tool that changes nothing makes the editor look broken, and one that is missing hides what the frame can do. */
    @Test fun `every tool that a frame offers changes it`() {
        val r = FrameRenderer(ctx, stand) { Locale("vi") }
        fun FrameTemplate.tried(c: Control): List<FrameStyle> = style().let { s ->
            when (c) {
                Control.MARK -> listOf(s.copy(mark = Mark.VILTROX)); Control.DEVICE -> listOf(s.copy(device = Device.NONE), s.copy(device = Device.BODY)); Control.FIELDS -> listOf(s.copy(hidden = Field.entries.toSet()))
                Control.GROUND -> listOf(s.copy(ground = Ground.COLOR)); Control.SHADOW -> listOf(s.copy(shadow = 0f), s.copy(shadow = 1f)); Control.CORNER -> listOf(s.copy(corner = 0f), s.copy(corner = 1f)); Control.MARGIN -> listOf(s.copy(margin = 1f))
                Control.TEXT_SIZE -> listOf(s.copy(textSize = 1f)); Control.AVATAR -> listOf(s.copy(avatar = "me")); Control.SPOT -> listOf(s.copy(spot = Spot.TOP_LEFT), s.copy(spot = Spot.BOTTOM_RIGHT))
                Control.LETTERS -> listOf(s.copy(letters = Letters.WHITE), s.copy(letters = Letters.BLACK)); Control.GLASS -> listOf(s.copy(glass = 0f))
            }
        }
        // Ground, corners, margins and shadow stay away from a photo that fills its frame; that is a matter of the design.
        val designed = setOf(Control.GROUND, Control.CORNER, Control.MARGIN, Control.SHADOW)
        val wrong = FrameTemplates.all.mapNotNull { t ->
            val p = SamplePhoto.of(ctx, t); val before = r.pixels(p, t.style())
            val works = Control.entries.filter { c -> t.tried(c).any { !r.pixels(p, it).contentEquals(before) } }.toSet()
            listOfNotNull((t.uses - works).takeIf { it.isNotEmpty() }?.let { "changes nothing: $it" }, (works - t.uses - designed).takeIf { it.isNotEmpty() }?.let { "is not offered: $it" }).takeIf { it.isNotEmpty() }?.joinToString("; ", "${t.id} ")
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun `very wide, very high and square photos fit`() {
        val t = FrameTemplates["blur_date"]; val info = SamplePhoto.of(ctx, t).info.copy(lens = "FE 100-400mm F4.5-5.6 GM OSS with a very long name that goes on and on")
        for ((w, h) in listOf(1200 to 300, 300 to 1200, 600 to 600)) {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF557788.toInt()) }
            val photo = FramePhoto("x", "x.jpg", b, w * 4, h * 4, info)
            FrameTemplates.all.forEach { val out = renderer.preview(photo, it.style(), 300, 300); assertTrue(it.id, out.width in 1..300 && out.height in 1..300) }
        }
    }

    @Test fun `the chosen shape is kept without cutting anything`() {
        val t = FrameTemplates["bar_two_lines"]; val p = SamplePhoto.of(ctx, t)
        Ratio.entries.filter { it.value != null }.forEach { r -> val s = renderer.shape(p, t.style().copy(ratio = r)); assertTrue("$r $s", abs(s - r.value!!) < .01f) }
    }

    @Test fun `changes are visible and the preview does not depend on its size`() {
        val t = FrameTemplates["bar_two_lines"]; val p = SamplePhoto.of(ctx, t); val s = t.style()
        fun px(style: FrameStyle, w: Int = 500) = renderer.preview(p, style, w).let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }
        val base = px(s)
        listOf(s.copy(mark = Mark.NONE), s.copy(mark = Mark.ZEISS), s.copy(ground = Ground.BLACK), s.copy(markSize = 1f), s.copy(textSize = 0f), s.copy(margin = 1f), s.copy(hidden = setOf(Field.MODEL)), s.copy(corner = 1f), s.copy(ratio = Ratio.SQUARE)).forEachIndexed { i, c ->
            if (i != 5) assertTrue("change $i", !px(c).contentEquals(base))
        }
        assertEquals(renderer.preview(p, s, 1000).run { width.toFloat() / height }, renderer.preview(p, s, 250).run { width.toFloat() / height }, .01f)
    }

    @Test fun `a style survives being saved, and an unknown one is refused`() {
        val s = FrameStyle("gear_zeiss", Mark.OWN, Device.LENS, setOf(Field.DATE, Field.ISO), Ground.COLOR, 0xFF123456.toInt(), .2f, .9f, .1f, .7f, .8f, .3f, Ratio.PORTRAIT, mapOf(Slot.TITLE to "Chào \"bạn\"", Slot.PLACE to "Huế"), "a.png", "b.png", "c.png")
        assertEquals(s, FrameStyle.of(org.json.JSONObject(s.toJson().toString())))
        FrameTemplates.all.forEach { assertEquals(it.style(), FrameStyle.of(it.style().toJson())) }
        assertNull(FrameStyle.of(org.json.JSONObject("{\"template\":\"gone\"}"))); assertNull(FrameStyle.of(org.json.JSONObject()))
        val odd = FrameStyle.of(org.json.JSONObject("{\"template\":\"bar_mark\",\"mark\":\"NEWER\",\"margin\":7,\"ground\":\"X\"}"))!!
        assertEquals(Mark.AUTO, odd.mark); assertEquals(1f, odd.margin); assertNull(odd.ground)
    }

    @Test fun `a word fills its box from the first to the last letter`() {
        // With Android 15 the bounds of a word still counted half of the letter spacing that is no longer drawn: the word stood too far to the left.
        for (spacing in listOf(0f, .04f, .16f, .4f)) {
            val t = Txt("Hin LineH", 60f, Color.BLACK, Typeface.SANS_SERIF, spacing); val b = Bitmap.createBitmap(900, 120, Bitmap.Config.ARGB_8888); t.draw(Canvas(b), 50f, 30f)
            val inked = (0 until b.width).filter { x -> (0 until b.height).any { y -> Color.alpha(b.getPixel(x, y)) > 100 } }
            assertEquals("start, spacing $spacing", 50f, inked.first().toFloat(), 1.5f); assertEquals("end, spacing $spacing", 50f + t.w, inked.last() + 1f, 1.5f)
        }
    }

    @Test fun `the main colours are those of the picture`() {
        val b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(0xFF204080.toInt()); c.drawRect(0f, 0f, 100f, 200f, Paint().apply { color = 0xFFE07020.toInt() }); c.drawRect(250f, 150f, 300f, 200f, Paint().apply { color = 0xFF30B060.toInt() })
        val found = Palette.of(b, 5)
        for (want in listOf(0xFF204080.toInt(), 0xFFE07020.toInt(), 0xFF30B060.toInt())) assertTrue(Shade.hex(want) + " in " + found.map { Shade.hex(it.color) }, found.any { s -> listOf(16, 8, 0).all { abs((s.color shr it and 255) - (want shr it and 255)) < 14 } })
        val green = found.first { Color.green(it.color) > 150 && Color.red(it.color) < 90 }
        assertTrue(green.x > .8f && green.y > .7f)
        assertEquals(found, Palette.of(b, 5)); assertNotEquals(0, found.size)
    }
}
