package app.scai.core.frames

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/** One design of a frame. [title] is English and is translated where it is shown. */
class FrameTemplate internal constructor(
    val id: String, val title: String, val category: Category, val ground: Ground,
    val uses: Set<Control>, val badge: Badge? = null, val texts: Map<Slot, String> = emptyMap(),
    internal val compose: Kit.() -> Comp,
) {
    fun style() = FrameStyle(id)
}

/** A sheet on which a frame is put together; [on] is where the photo lies. */
internal class Sheet(val kit: Kit, val w: Float, val h: Float, val on: RectF) {
    private val items = ArrayList<Placed>()
    var back: (Canvas.(RectF) -> Unit)? = kit.back
    /** Puts [b] so that its point ([ax], [ay]) (0 = left or top, .5 = middle, 1 = right or bottom) lies at [x], [y]. */
    fun put(b: Block, x: Float, y: Float, ax: Float = 0f, ay: Float = 0f) { if (b.w > 0 && b.h > 0) items += Placed(b, x - b.w * ax, y - b.h * ay) }
    fun done() = Comp(w, h, back, items)
}

object FrameTemplates {
    private val INFO = setOf(Control.MARK, Control.FIELDS, Control.TEXT_SIZE)
    private val LOOK = setOf(Control.GROUND, Control.CORNER, Control.MARGIN)
    private val ALL = INFO + LOOK + Control.SHADOW

    /** The photo with room around it. */
    private fun Kit.around(l: Float, t: Float, r: Float, b: Float, corner: Float = 0f, shadow: Float = 0f, f: Sheet.() -> Unit): Comp {
        val s = Sheet(this, l + pw + r, t + ph + b, RectF(l, t, l + pw, t + ph))
        s.put(photo(corner = corner(corner), shadow = shadow), l, t); s.f(); return s.done()
    }

    /** The photo fills the picture. */
    private fun Kit.full(f: Sheet.() -> Unit) = around(0f, 0f, 0f, 0f, f = f).let { if (style.corner == null || style.corner == 0f) it else Comp(it.w, it.h, back, it.items) }

    /** A bar of [height] below the photo; the middle of the bar is given to [f]. */
    private fun Kit.bar(height: Float, side: Float = 0f, f: Sheet.(mid: Float, l: Float, r: Float) -> Unit) =
        around(margin(side), margin(side), margin(side), height) { f(on.bottom + height / 2, on.left + 40f - min(on.left, 30f), on.right - 40f + min(on.left, 30f)) }

    // ------------------------------------------------------------------ parts

    /** F, ISO and S, each in a small box with its value below. */
    private fun Kit.boxes(size: Float, ink: Int = this.ink, soft: Int = this.soft, gap: Float = size * 1.5f, column: Boolean = false, solid: Boolean = false): Block {
        fun one(name: String, value: String?): Block = if (value == null) Nothing else {
            val label = Txt(name, size * .62f * textScale, if (solid) (if (Shade.luminance(ink) > .5f) 0xFF141518.toInt() else Color.WHITE) else soft, faces.bold, .04f)
            Col(listOf(Pad(label, size * .42f, size * .1f, back = if (solid) panel(ink, size * .26f) else outline(soft, size * .26f, max(1.5f, size * .055f))), txt(value, size, ink, faces.bold)), size * .3f)
        }
        val i = listOf(one("F", aperture), one("ISO", iso), one("S", shutter?.removeSuffix("″")?.let { if (shutter!!.endsWith("″")) "$it\"" else it }), one("MM", focal?.removeSuffix("mm")))
        return if (column) Col(i, gap) else Row(i, gap)
    }

    private fun Kit.settingsLine(size: Float, color: Int = ink, face: android.graphics.Typeface = faces.medium, join: String = "  ") = line(settings, size, color, face, join)

    /** Name of the camera, large, with the lens or the date in a small line below it. */
    private fun Kit.names(size: Float, color: Int = ink, second: Int = soft, align: Align = Align.START, under: List<String?> = listOf(lens ?: dateTime)) =
        Col(listOf(txt(camera, size, color, faces.bold), line(under, size * .6f, second, join = "  ·  ")), size * .22f, align)

    private fun Kit.dots(count: Int, d: Float, gap: Float, codes: Float = 0f): Block =
        Row(palette.take(count).map { s -> Col(listOf(Shape(d, d) { x, y -> drawCircle(x + d / 2, y + d / 2, d / 2, paint(s.color)); drawCircle(x + d / 2, y + d / 2, d / 2 - 1, paint(0x22000000) { style = Paint.Style.STROKE; strokeWidth = 1.6f }) },
            if (codes > 0) txt(Shade.hex(s.color), codes, soft, faces.medium) else Nothing), d * .22f) }, gap)

    private fun Kit.lensMark(h: Float, color: Int = ink) = mark(h, color, aboutLens = true)

    private fun Kit.zeissNames(size: Float, color: Int): Block {
        val name = lens ?: camera ?: return Nothing
        // "T*" is always red, as on the lens.
        val at = name.indexOf("T*"); if (at < 0) return txt(name, size, color, faces.medium)
        return Row(listOf(txt(name.substring(0, at).trim(), size, color, faces.medium), txt("T*", size, Kit.T_RED, faces.bold), txt(name.substring(at + 2).trim(), size, color, faces.medium)), size * .28f)
    }

    private fun Kit.title(size: Float, color: Int = ink, face: android.graphics.Typeface = faces.serifItalic) = txt(slot(Slot.TITLE), size, color, face)

    /** Black or white, whichever can be read on this part of the photo. */
    private fun Kit.over(l: Float, t: Float, r: Float, b: Float): Int = if (brightness(RectF(l, t, r, b)) > .62f) 0xFF101114.toInt() else Color.WHITE

    private fun t(id: String, title: String, c: Category, g: Ground = Ground.WHITE, uses: Set<Control> = ALL, badge: Badge? = null, texts: Map<Slot, String> = emptyMap(), f: Kit.() -> Comp) = FrameTemplate(id, title, c, g, uses, badge, texts, f)

    // ------------------------------------------------------------------ the frames

    val all: List<FrameTemplate> = buildList {
        // ---- camera and lens: made for Sony and ZEISS products
        val gear = ALL + Control.DEVICE
        add(t("gear_pair", "Camera and lens", Category.GEAR, uses = gear, badge = Badge.HOT) {
            val m = margin(44f)
            val room = pw - 2 * m
            around(m, m, m, 300f, corner = 10f) {
                val body = Row(listOf(device(210f, 170f, Device.BODY), Col(listOf(mark(22f), txt(camera, 38f, ink, faces.bold), line(listOf(dateTime), 20f, soft)), 9f, Align.START)), 30f)
                val glass = if (info.lensName == null || style.device in setOf(Device.LENS, Device.NONE, Device.OWN)) Nothing else Row(listOf(kit.lens(120f * deviceScale)?.fit(200f * deviceScale) ?: Nothing,
                    Col(listOf(if (info.glass?.line in setOf(null, LensLine.SONY)) Nothing else brand(when (info.glass!!.line) { LensLine.G_MASTER -> Mark.G_MASTER; LensLine.G -> Mark.G; else -> Mark.ZEISS }, 20f * markScale), txt(lens, 25f, ink, faces.bold), settingsLine(20f, soft)), 9f, Align.START)), 26f)
                val both = glass.w > 0
                if (both) { put(body.fit(room * .46f, 220f), on.left + room * .02f, on.bottom + 150f, 0f, .5f); put(rule(130f, 2f, faint), on.left + pw * .49f, on.bottom + 150f, .5f, .5f); put(glass.fit(room * .48f, 220f), on.left + pw * .52f, on.bottom + 150f, 0f, .5f) }
                else put(Row(listOf(body, settingsLine(24f, soft)), 60f).fit(pw * .94f, 220f), on.centerX(), on.bottom + 150f, .5f, .5f)
            }
        })
        add(t("gear_lens", "Lens portrait", Category.GEAR, uses = gear, badge = Badge.NEW) {
            val m = margin(44f)
            around(m, m, m, 290f, corner = 10f) {
                val pic = device(330f, 210f, Device.LENS)
                val text = Col(listOf(lensMark(28f), zeissNames(34f, ink), line(listOf(camera, settings.joinToString("  ").ifEmpty { null }), 23f, soft, join = "   ·   ")), 16f, Align.START)
                put(Row(listOf(pic, text), 50f).fit(pw * .96f, 250f), on.centerX(), on.bottom + 146f, .5f, .5f)
            }
        })
        add(t("gear_master", "G Master stripe", Category.GEAR, Ground.BLACK, gear) {
            around(0f, 0f, 0f, 190f) {
                put(Shape(w, 6f) { x, y -> drawRect(x, y, x + this@around.w, y + 6f, paint(Kit.G_ORANGE)) }, 0f, on.bottom)
                val pic = device(230f, 140f, Device.LENS)
                put(Row(listOf(pic, Col(listOf(lensMark(26f), txt(lens ?: camera, 27f, ink, faces.medium)), 14f, Align.START)), 36f).fit(pw * .56f, 160f), 44f, on.bottom + 99f, 0f, .5f)
                put(Col(listOf(txt(camera.takeIf { lens != null }, 30f, ink, faces.bold), settingsLine(23f, soft)), 10f, Align.END).fit(pw * .36f), w - 44f, on.bottom + 99f, 1f, .5f)
            }
        })
        add(t("gear_zeiss", "ZEISS blue", Category.GEAR, uses = gear, badge = Badge.HOT) {
            around(0f, 0f, 0f, 180f) {
                put(Shape(14f, 180f) { x, y -> drawRect(x, y, x + 14f, y + 180f, paint(Kit.ZEISS_BLUE)) }, 0f, on.bottom)
                val badge = if (style.mark == Mark.AUTO) brand(Mark.ZEISS, 48f * markScale) else mark(30f)
                put(Row(listOf(badge, Col(listOf(zeissNames(32f, ink), line(listOf(camera, settings.joinToString("  ").ifEmpty { null }), 22f, soft, join = "   ·   ")), 12f, Align.START)), 32f).fit(pw * .68f, 150f), 54f, on.bottom + 90f, 0f, .5f)
                put(device(250f, 140f, Device.LENS).fit(pw * .25f, 160f), w - 40f, on.bottom + 90f, 1f, .5f)
            }
        })
        add(t("gear_cinema", "Cinema Line", Category.GEAR, Ground.BLACK, gear) {
            val b = max(96f, ph * .12f)
            around(0f, b, 0f, b + 60f) {
                put(brand(if (style.mark == Mark.AUTO) Mark.CINEMA_LINE else style.mark, 19f * markScale, 0xFFE6E7EA.toInt()), 44f, b / 2, 0f, .5f)
                put(line(listOf(date("yyyy.MM.dd"), time()), 20f, 0xFF9EA2AA.toInt(), faces.mono), w - 44f, b / 2, 1f, .5f)
                val y = on.bottom + (b + 60f) / 2
                put(Row(listOf(device(180f, 124f, Device.BODY), Col(listOf(txt(camera, 40f, ink, faces.bold), txt(lens, 21f, soft)), 8f, Align.START)), 30f).fit(pw * .56f, b + 40f), 44f, y, 0f, .5f)
                put(boxes(26f, gap = 32f).fit(pw * .36f, b), w - 44f, y, 1f, .5f)
            }
        })
        add(t("gear_alpha", "Alpha orange", Category.GEAR, uses = gear) {
            around(0f, 0f, 0f, 160f) {
                val a = if (style.mark == Mark.AUTO) Txt("α", 150f * markScale, Kit.ALPHA_ORANGE, faces.bold, line = .74f).fit(200f, 150f) else mark(32f)
                val name = camera?.removePrefix("α")?.trim()
                put(Row(listOf(a, Col(listOf(txt(name, 46f, ink, faces.bold), txt(lens, 21f, soft)), 6f, Align.START)), 26f).fit(pw * .52f, 140f), 44f, on.bottom + 80f, 0f, .5f)
                put(Row(listOf(Col(listOf(settingsLine(25f, ink, faces.bold), txt(dateTime, 20f, soft)), 10f, Align.END), device(170f, 120f, Device.BODY)), 28f).fit(pw * .44f, 140f), w - 40f, on.bottom + 80f, 1f, .5f)
            }
        })

        // ---- white border
        add(t("white_settings", "Border and details", Category.WHITE, badge = Badge.HOT) {
            val m = margin(46f)
            around(m, m, m, m) { put(onPhoto(Col(listOf(mark(28f, Color.WHITE), settingsLine(23f, Color.WHITE)), 14f)).fit(pw * .8f), on.centerX(), on.bottom - 40f, .5f, 1f) }
        })
        add(t("white_plain", "Border only", Category.WHITE, uses = LOOK + Control.SHADOW) { val m = margin(52f); around(m, m, m, m) {} })
        add(t("white_mark", "Border and logo", Category.WHITE, uses = LOOK + Control.MARK) {
            val m = margin(46f)
            around(m, m, m, m) { put(onPhoto(mark(32f, Color.WHITE)), on.centerX(), on.bottom - 44f, .5f, 1f) }
        })
        add(t("white_line", "Border and settings", Category.WHITE, uses = LOOK + Control.FIELDS + Control.TEXT_SIZE) {
            val m = margin(46f)
            around(m, m, m, m) { put(onPhoto(settingsLine(25f, Color.WHITE, join = "   ")).fit(pw * .86f), on.centerX(), on.bottom - 40f, .5f, 1f) }
        })

        // ---- blurred background
        add(t("blur_date", "Simple date", Category.BLUR, Ground.BLUR_LIGHT, badge = Badge.HOT) {
            val m = margin(72f)
            around(m, m, m, m + 120f, corner = 22f, shadow = .5f) {
                put(Col(listOf(Row(listOf(mark(26f), txt(camera, 34f, ink, faces.bold)), 18f), txt(dateTime, 22f, soft)), 14f).fit(pw), on.centerX(), on.bottom + (h - on.bottom) / 2 + 6f, .5f, .5f)
            }
        })
        add(t("blur_details", "Blurred background", Category.BLUR, Ground.BLUR_DARK, badge = Badge.HOT) {
            val m = margin(72f)
            around(m, m, m, m + 130f, corner = 22f, shadow = .6f) {
                put(Col(listOf(Row(listOf(mark(28f), txt(camera, 36f, ink, faces.bold)), 18f), settingsLine(24f, ink), txt(lens, 19f, soft)), 13f).fit(pw), on.centerX(), on.bottom + (h - on.bottom) / 2 + 4f, .5f, .5f)
            }
        })
        add(t("blur_plain", "Blurred border", Category.BLUR, Ground.BLUR_DARK, LOOK + Control.SHADOW) { val m = margin(84f); around(m, m, m, m, corner = 22f, shadow = .6f) {} })

        // ---- with the camera
        add(t("device_viewfinder", "Viewfinder", Category.DEVICE, Ground.PHOTO, ALL, badge = Badge.NEW) {
            val top = 430f
            around(0f, top, 0f, 0f) {
                val cam = DrawnGear.back(290f, info.body) { c, d ->
                    val fit = min(d.width() / pw, d.height() / ph); val pic = photo(pw, ph, 0f)
                    c.save(); c.translate(d.centerX() - pw * fit / 2, d.centerY() - ph * fit / 2); c.scale(fit, fit); pic.draw(c, 0f, 0f); c.restore()
                }
                val text = Col(listOf(mark(26f), txt(camera, 52f, ink, faces.bold), txt(lens, 21f, soft), Gap(1f, 6f), settingsLine(26f, ink), txt(dateTime, 21f, soft)), 13f, Align.START)
                put(Row(listOf(Shadowed(cam, 20f, 12f, .45f), rule(250f, 2f, faint), text), 46f).fit(pw * .92f, top - 60f), w / 2, top / 2, .5f, .5f)
            }
        })
        add(t("device_below", "Camera below", Category.DEVICE, uses = gear, badge = Badge.HOT) {
            val m = margin(60f)
            around(m, m, m, 300f, corner = 14f, shadow = .45f) { put(Col(listOf(device(260f, 160f), settingsLine(25f, ink, join = " · ")), 26f).fit(pw, 260f), on.centerX(), on.bottom + 156f, .5f, .5f) }
        })
        add(t("device_stand", "Camera stand", Category.DEVICE, uses = gear, badge = Badge.HOT) {
            val m = margin(50f)
            around(m, m, m, 250f, corner = 10f) { put(Row(listOf(device(250f, 170f), rule(120f, 2f, faint), boxes(32f, gap = 50f)), 50f).fit(pw * .94f, 210f), on.centerX(), on.bottom + 128f, .5f, .5f) }
        })
        fun side(left: Boolean): Kit.() -> Comp = {
            val m = margin(50f); val room = 280f
            around(if (left) room else m, m, if (left) m else room, m, corner = 10f) {
                val x = if (left) (room) / 2 else on.right + room / 2
                put(Col(listOf(device(210f, 170f), txt(camera, 32f, ink, faces.bold), rule(60f, 2f, faint, false), boxes(28f, gap = 30f, column = true)), 32f).fit(room - 40f, ph * .96f), x, on.centerY(), .5f, .5f)
            }
        }
        add(t("device_right", "Camera on the right", Category.DEVICE, uses = gear, f = side(false)))
        add(t("device_left", "Camera on the left", Category.DEVICE, uses = gear, f = side(true)))
        add(t("device_both_sides", "Camera and settings", Category.DEVICE, uses = gear) {
            val m = margin(50f); val room = 250f
            around(room, m, room, m, corner = 10f) {
                put(Col(listOf(device(200f, 160f), txt(camera, 28f, ink, faces.bold), txt(lens, 16f, soft).fit(room - 40f)), 22f).fit(room - 36f, ph), room / 2, on.centerY(), .5f, .5f)
                put(boxes(28f, gap = 34f, column = true).fit(room - 60f, ph * .94f), on.right + room / 2, on.centerY(), .5f, .5f)
            }
        })

        // ---- picture frames
        add(t("image_space", "Classic space", Category.IMAGE, texts = mapOf(Slot.TITLE to ""), badge = Badge.HOT) {
            val m = margin(50f)
            around(m, m, m, 250f) {
                val head = if (style.texts[Slot.TITLE].isNullOrBlank()) mark(38f) else title(48f)
                put(Col(listOf(head, line(listOf(camera, lens, settings.joinToString("  ").ifEmpty { null }), 21f, soft, join = "  |  ").fit(pw)), 24f), on.centerX(), on.bottom + 128f, .5f, .5f)
            }
        })
        add(t("image_centre", "In the picture", Category.IMAGE, Ground.BLACK, INFO) {
            full { val c = over(.25f, .84f, .75f, .97f); put(onPhoto(Col(listOf(mark(34f, c), txt(camera, 27f, c, faces.bold), settingsLine(21f, c)), 13f), if (c == Color.WHITE) .55f else 0f).fit(pw * .8f), on.centerX(), on.bottom - 46f, .5f, 1f) }
        })
        add(t("image_gradient", "Gradient border", Category.IMAGE, Ground.GRADIENT, badge = Badge.NEW) {
            val m = margin(70f)
            around(m, m, m, m + 80f, corner = 18f, shadow = .4f) { put(Row(listOf(mark(26f), settingsLine(23f, ink)), 26f).fit(pw), on.centerX(), on.bottom + (h - on.bottom) / 2 + 4f, .5f, .5f) }
        })

        // ---- liquid glass
        add(t("glass_bar", "Liquid glass", Category.GLASS, Ground.BLUR_DARK, INFO, badge = Badge.HOT) {
            full {
                val gw = pw - 80f; val gh = 124f; val dark = brightness(RectF(.04f, .82f, .96f, .97f)) < .5f
                val c = if (dark) Color.WHITE else 0xFF101114.toInt(); val s = if (dark) 0xFFE0E3E9.toInt() else 0xFF3A3D43.toInt()
                val left = Col(listOf(txt(camera, 32f, c, faces.bold), txt(dateTime, 19f, s)), 8f, Align.START).fit(gw * .32f, 96f)
                val right = Col(listOf(settingsLine(23f, c, faces.bold), txt(coordinates ?: lens, 18f, s)), 9f, Align.START).fit(gw * .4f, 96f)
                val m = mark(24f, c).fit(gw * .17f, 80f)
                val inner = Shape(gw, gh) { x, y ->
                    left.draw(this, x + 38f, y + (gh - left.h) / 2); right.draw(this, x + gw - 38f - right.w, y + (gh - right.h) / 2)
                    if (m.w > 0) { m.draw(this, x + gw - 38f - right.w - 36f - m.w, y + (gh - m.h) / 2); rule(56f, 2f, Shade.alpha(c, .4f)).draw(this, x + gw - 38f - right.w - 19f, y + (gh - 56f) / 2) }
                }
                if (left.w + right.w + m.w > 0) put(glass(inner, gw, gh, 40f, on, dark), on.centerX(), on.bottom - 38f, .5f, 1f)
            }
        })
        add(t("glass_travel", "Travel glass", Category.GLASS, Ground.BLUR_DARK, INFO, texts = mapOf(Slot.PLACE to "Hà Nội", Slot.LINE to "Việt Nam")) {
            full {
                val dark = brightness(RectF(.04f, .7f, .5f, .97f)) < .5f; val c = if (dark) Color.WHITE else 0xFF101114.toInt(); val s = if (dark) 0xFFE0E3E9.toInt() else 0xFF3A3D43.toInt()
                val inner = Col(listOf(txt(place ?: camera, 58f, c, faces.serif), txt(slot(Slot.LINE), 23f, s), rule(70f, 3f, Kit.ALPHA_ORANGE, false), txt(dateTime, 22f, c), txt(coordinates, 18f, s), Row(listOf(mark(19f, c), settingsLine(18f, s)), 16f)), 13f, Align.START).fit(pw * .6f, ph * .6f)
                if (inner.w > 0) put(glass(inner, inner.w + 84f, inner.h + 70f, 38f, on, dark), 44f, on.bottom - 44f, 0f, 1f)
            }
        })
        add(t("glass_minimal", "Minimal glass", Category.GLASS, Ground.BLUR_DARK, INFO, badge = Badge.NEW) {
            full {
                val dark = brightness(RectF(.2f, .85f, .8f, .97f)) < .5f; val c = if (dark) Color.WHITE else 0xFF101114.toInt()
                val inner = Row(listOf(mark(22f, c), settingsLine(23f, c, faces.bold)), 26f).fit(pw * .8f)
                if (inner.w > 0) put(glass(inner, inner.w + 76f, 78f, 39f, on, dark), on.centerX(), on.bottom - 42f, .5f, 1f)
            }
        })
        add(t("glass_three", "Three columns", Category.GLASS, Ground.BLUR_DARK, INFO) {
            full {
                val gw = pw - 80f; val gh = 160f; val dark = brightness(RectF(.04f, .8f, .96f, .97f)) < .5f; val c = if (dark) Color.WHITE else 0xFF101114.toInt(); val s = if (dark) 0xFFD5D9E1.toInt() else 0xFF3A3D43.toInt()
                fun cell(name: String, value: String?) = if (value == null) null else Col(listOf(txt(value, 34f, c, faces.bold), txt(name, 15f, s, faces.medium, .08f)), 6f)
                val cells = listOfNotNull(cell("APERTURE", aperture?.let { "f/$it" }), cell("SHUTTER", shutter), cell("ISO", iso))
                val inner = Shape(gw, gh) { x, y ->
                    val head = Row(listOf(mark(17f, c), txt(camera, 21f, c, faces.bold)), 14f).fit(gw * .8f); head.draw(this, x + (gw - head.w) / 2, y + 20f)
                    cells.forEachIndexed { i, b -> val cw = (gw - 60f) / cells.size; val f = b.fit(cw - 20f, 76f); f.draw(this, x + 30f + cw * i + (cw - f.w) / 2, y + 62f); if (i > 0) rule(56f, 1.6f, Shade.alpha(c, .35f)).draw(this, x + 30f + cw * i, y + 72f) }
                }
                if (cells.isNotEmpty()) put(glass(inner, gw, gh, 38f, on, dark), on.centerX(), on.bottom - 38f, .5f, 1f)
            }
        })
        add(t("glass_palette", "Glass palette", Category.GLASS, Ground.BLUR_DARK, INFO - Control.FIELDS, badge = Badge.NEW) {
            full {
                val dark = brightness(RectF(.1f, .75f, .9f, .97f)) < .5f; val c = if (dark) Color.WHITE else 0xFF101114.toInt()
                val d = 74f
                val cells = palette.take(6).map { s -> Col(listOf(Shape(d, d) { x, y -> drawRoundRect(RectF(x, y, x + d, y + d), 20f, 20f, paint(s.color)); drawRoundRect(RectF(x + 1, y + 1, x + d - 1, y + d - 1), 19f, 19f, paint(0x59FFFFFF) { style = Paint.Style.STROKE; strokeWidth = 2f }) }, txt(Shade.hex(s.color), 15f, c, faces.medium)), 10f) }
                val inner = Col(listOf(Row(cells, 26f), mark(18f, c)), 20f).fit(pw * .84f)
                put(glass(inner, inner.w + 72f, inner.h + 58f, 38f, on, dark), on.centerX(), on.bottom - 40f, .5f, 1f)
            }
        })

        // ---- information bar
        add(t("bar_two_lines", "Classic, two lines", Category.BAR, badge = Badge.HOT) {
            bar(132f) { mid, l, r ->
                put(names(32f).fit(pw * .4f, 100f), l, mid, 0f, .5f)
                val right = Col(listOf(settingsLine(27f, ink, faces.bold), txt(dateTime, 20f, soft)), 9f, Align.START).fit(pw * .36f, 100f)
                put(Row(listOf(mark(27f).fit(pw * .16f, 70f), rule(62f, 2f, faint), right), 22f), r, mid, 1f, .5f)
            }
        })
        add(t("bar_both_sides", "Both sides", Category.BAR) {
            bar(118f, 24f) { mid, l, r ->
                put(mark(32f), l, mid - margin(24f) * .3f, 0f, .5f)
                put(Row(listOf(txt(camera, 26f, ink, faces.bold), rule(34f, 2f, faint), settingsLine(23f, soft)), 20f).fit(pw * .62f), r, mid - margin(24f) * .3f, 1f, .5f)
            }
        })
        add(t("bar_one_line", "One line", Category.BAR) {
            bar(96f) { mid, l, r ->
                put(txt(camera, 27f, ink, faces.bold).fit(pw * .32f), l, mid, 0f, .5f); put(mark(26f).fit(pw * .24f, 70f), on.centerX(), mid, .5f, .5f); put(settingsLine(22f, soft).fit(pw * .34f), r, mid, 1f, .5f)
            }
        })
        add(t("bar_mark", "Logo only", Category.BAR, uses = LOOK + Control.MARK) { bar(130f) { mid, _, _ -> put(mark(40f), on.centerX(), mid, .5f, .5f) } })
        add(t("bar_on_photo", "On the photo", Category.BAR, Ground.BLACK, INFO) {
            full {
                val c = over(0f, .88f, 1f, 1f); val k = if (c == Color.WHITE) .55f else 0f; val s = if (c == Color.WHITE) 0xFFE6E8EC.toInt() else 0xFF33363B.toInt()
                put(onPhoto(names(30f, c, s), k).fit(pw * .42f), 44f, on.bottom - 40f, 0f, 1f)
                put(onPhoto(Col(listOf(mark(26f, c), settingsLine(22f, c)), 14f, Align.END), k).fit(pw * .46f), on.right - 44f, on.bottom - 40f, 1f, 1f)
            }
        })

        // ---- beside the photo
        fun beside(onLeft: Boolean): Sheet.() -> Unit = {
            val room = if (onLeft) on.left else w - on.right
            with(kit) { put(Col(listOf(mark(30f), txt(camera, 26f, ink, faces.bold), rule(50f, 2f, faint, false), boxes(26f, gap = 30f, column = true)), 30f).fit(room - 50f, ph * .96f), if (onLeft) room / 2 else on.right + room / 2, on.centerY(), .5f, .5f) }
        }
        add(t("side_glass", "Frosted side", Category.SIDE, Ground.BLUR_LIGHT, badge = Badge.HOT) { val m = margin(60f); around(270f, m, m, m, corner = 20f, shadow = .5f, f = beside(true)) })
        add(t("side_left", "Space on the left", Category.SIDE) { val m = margin(46f); around(260f, m, m, m, f = beside(true)) })
        add(t("side_classic", "Logo left, settings right", Category.SIDE) {
            val m = margin(46f); val room = 230f
            around(room, m, room, m) {
                put(Col(listOf(mark(30f), txt(camera, 22f, soft)), 16f).fit(room - 40f), room / 2, on.centerY(), .5f, .5f)
                put(boxes(27f, gap = 34f, column = true).fit(room - 60f, ph * .94f), on.right + room / 2, on.centerY(), .5f, .5f)
            }
        })
        add(t("side_right", "Space on the right", Category.SIDE) { val m = margin(46f); around(m, m, 260f, m, f = beside(false)) })
        add(t("side_strip", "Three boxes", Category.SIDE) {
            bar(150f) { mid, l, r ->
                put(names(34f).fit(pw * .4f, 110f), l, mid, 0f, .5f)
                put(Row(listOf(mark(28f), rule(70f, 2f, faint), boxes(26f, gap = 32f)), 28f).fit(pw * .54f, 116f), r, mid, 1f, .5f)
            }
        })

        // ---- cards
        add(t("card_classic", "Classic card", Category.CARD) { val m = margin(40f); around(m, m, m, 190f, corner = 16f) { put(Col(listOf(mark(34f), settingsLine(24f, soft, join = "   ")), 20f).fit(pw), on.centerX(), on.bottom + 96f, .5f, .5f) } })
        add(t("card_mark", "Card with logo", Category.CARD, uses = LOOK + Control.MARK) { val m = margin(40f); around(m, m, m, 160f, corner = 16f) { put(mark(40f), on.centerX(), on.bottom + 81f, .5f, .5f) } })
        add(t("card_settings", "Card with settings", Category.CARD) { val m = margin(40f); around(m, m, m, 160f, corner = 16f) { put(settingsLine(31f, ink, faces.bold, "    ").fit(pw), on.centerX(), on.bottom + 81f, .5f, .5f) } })
        add(t("card_row", "Card with camera name", Category.CARD, badge = Badge.HOT) { val m = margin(40f); around(m, m, m, 160f, corner = 16f) { put(Row(listOf(mark(34f), rule(44f, 2.4f, faint), txt(camera, 42f, ink, faces.bold)), 28f).fit(pw), on.centerX(), on.bottom + 81f, .5f, .5f) } })

        // ---- colours of the photo
        val color = LOOK + INFO
        add(t("color_classic", "Classic colours", Category.COLOR, uses = color, badge = Badge.HOT) { val m = margin(40f); around(m, m, m, 220f) { put(dots(5, 82f, 56f, 19f).fit(pw * .96f), on.centerX(), on.bottom + 112f, .5f, .5f) } })
        add(t("color_fine", "Fine colours", Category.COLOR, uses = color) {
            val m = margin(40f)
            around(m, m, m, 180f) { put(Col(listOf(mark(26f), txt(camera, 22f, soft)), 12f, Align.START).fit(pw * .36f), on.left + 8f, on.bottom + 90f, 0f, .5f); put(dots(5, 58f, 30f, 14f).fit(pw * .56f), on.right - 8f, on.bottom + 90f, 1f, .5f) }
        })
        add(t("color_base", "Colour strip", Category.COLOR, uses = color) {
            val s = palette.take(6)
            around(0f, 0f, 0f, 190f) {
                put(Shape(w, 110f) { x, y -> val cw = this@around.w / s.size; s.forEachIndexed { i, c -> drawRect(x + cw * i, y, x + cw * (i + 1) + .5f, y + 110f, paint(c.color)) } }, 0f, on.bottom)
                put(Row(s.map { c -> Boxed(txt(Shade.hex(c.color), 19f, soft, faces.medium), w / s.size, 40f) }, 0f), 0f, on.bottom + 130f)
            }
        })
        add(t("color_art", "Art colour card", Category.COLOR, Ground.PAPER, color, badge = Badge.NEW, texts = mapOf(Slot.TITLE to "Poetry of light")) {
            val m = margin(56f)
            around(m, 210f, m, 190f) {
                put(title(66f).fit(pw * .74f), on.left, 105f, 0f, .5f); put(txt(date("MMMM yyyy") ?: "", 22f, soft, faces.serif).fit(pw * .24f), on.right, 118f, 1f, .5f)
                val s = palette.take(5)
                put(Row(s.map { c -> Shape(76f, 46f) { x, y -> drawRect(x, y, x + 76.5f, y + 46f, paint(c.color)) } }, 0f).fit(pw * .42f), on.left, on.bottom + 95f, 0f, .5f)
                put(Col(listOf(Row(listOf(mark(20f), txt(camera, 25f, ink, faces.bold)), 14f), settingsLine(20f, soft)), 9f, Align.END).fit(pw * .52f), on.right, on.bottom + 95f, 1f, .5f)
            }
        })

        // ---- travel tickets
        add(t("ticket_classic", "Old ticket", Category.TICKET, Ground.COLOR, INFO + setOf(Control.GROUND, Control.SHADOW), badge = Badge.HOT, texts = mapOf(Slot.PLACE to "HÀ NỘI", Slot.LINE to "Việt Nam")) {
            val m = 70f; val stub = 250f; val notch = 24f; val white = 0xFFFDFCF8.toInt(); val dark = 0xFF1B2430.toInt(); val grey = 0xFF6B7480.toInt()
            val s = Sheet(this, pw + 2 * m, ph + stub + 2 * m, RectF(m, m, m + pw, m + ph))
            val form = Path().apply { addRoundRect(RectF(m, m, m + pw, m + ph + stub), 26f, 26f, Path.Direction.CW); op(Path().apply { addCircle(m, m + ph + 2f, notch, Path.Direction.CW); addCircle(m + pw, m + ph + 2f, notch, Path.Direction.CW) }, Path.Op.DIFFERENCE) }
            s.put(Shadowed(Shape(s.w, s.h) { x, y -> save(); translate(x, y); drawPath(form, paint(white)); restore() }, 26f, 14f, .32f * style.shadow * 2), 0f, 0f)
            s.put(Shape(s.w, s.h) { x, y -> save(); translate(x, y); clipPath(form); photo(corner = 0f).draw(this, m, m); restore() }, 0f, 0f)
            s.put(Shape(pw, 3f) { x, y -> var i = x + notch + 14; while (i < x + pw - notch - 20) { drawCircle(i, y + 1.5f, 2.6f, paint(0xFFB9BEC5.toInt())); i += 14f } }, m, m + ph + 1f)
            val no = "No. " + photo.name.filter { it.isDigit() }.takeLast(6).ifEmpty { "000001" }
            s.put(Col(listOf(txt(place ?: camera, 68f, dark, faces.narrow, .03f), txt(slot(Slot.LINE), 24f, grey), Row(listOf(txt(date("dd.MM.yyyy"), 22f, dark, faces.mono), txt(no, 22f, dark, faces.mono)), 30f)), 15f, Align.START).fit(pw * .56f, stub - 50f), m + 44f, m + ph + stub / 2 + 4f, 0f, .5f)
            s.put(Col(listOf(Barcode((camera ?: "SONY").filter { it.code in 32..126 }.ifBlank { "SONY" } + " " + (date("yyyyMMdd") ?: ""), 300f, 84f, dark), Row(listOf(mark(17f, dark), txt(camera, 18f, dark, faces.bold)), 12f), settingsLine(17f, grey, faces.mono)), 14f, Align.END).fit(pw * .36f, stub - 56f), m + pw - 44f, m + ph + stub / 2 + 4f, 1f, .5f)
            s.done()
        })
        add(t("ticket_train", "Train ticket", Category.TICKET, Ground.COLOR, INFO + setOf(Control.GROUND, Control.SHADOW), texts = mapOf(Slot.PLACE to "ĐÀ LẠT", Slot.LINE to "Lâm Đồng")) {
            val m = 80f; val stub = 330f; val notch = 22f; val cream = 0xFFF7F1E1.toInt(); val dark = 0xFF1F3B32.toInt(); val x0 = m + 26f; val y0 = m + 26f
            val w = 26f + pw + 26f + stub; val h = ph + 52f; val cut = m + pw + 52f
            val s = Sheet(this, w + 2 * m, h + 2 * m, RectF(x0, y0, x0 + pw, y0 + ph))
            val form = Path().apply { addRoundRect(RectF(m, m, m + w, m + h), 24f, 24f, Path.Direction.CW); op(Path().apply { addCircle(cut, m, notch, Path.Direction.CW); addCircle(cut, m + h, notch, Path.Direction.CW) }, Path.Op.DIFFERENCE) }
            s.put(Shadowed(Shape(s.w, s.h) { x, y -> save(); translate(x, y); drawPath(form, paint(cream)); restore() }, 26f, 14f, .45f * style.shadow * 2), 0f, 0f)
            s.put(photo(corner = 8f), x0, y0)
            s.put(Shape(3f, h) { x, y -> var i = y + notch + 12; while (i < y + h - notch - 16) { drawRect(x, i, x + 3f, i + 10f, paint(0x661F3B32)); i += 20f } }, cut - 1.5f, m)
            val text = Col(listOf(mark(22f, dark), txt(place ?: camera, 62f, dark, faces.narrow, .03f), txt(slot(Slot.LINE), 23f, 0xFF5B7369.toInt()), rule(200f, 2.4f, dark, false), txt(date("dd/MM/yyyy"), 25f, dark, faces.mono), txt(time(), 25f, dark, faces.mono), txt(camera, 23f, dark, faces.bold), settingsLine(17f, 0xFF5B7369.toInt(), faces.mono), Gap(1f, 6f), Barcode("SCAI " + (date("yyyyMMdd") ?: "00000000"), 230f, 70f, dark)), 15f, Align.START)
            s.put(text.fit(stub - 70f, h - 70f), cut + (stub - 26f) / 2 + 6f, m + h / 2, .5f, .5f)
            s.done()
        })

        // ---- light and colour
        add(t("light_four", "Four colours", Category.LIGHT, Ground.BLACK, setOf(Control.MARK), badge = Badge.NEW) {
            full {
                val chosen = palette.sortedByDescending { it.share * (.2f + Shade.lab(it.color).let { l -> kotlin.math.hypot(l[1], l[2]) }) }.take(4)
                // A ring marks the place that each colour comes from; the same colours stand in a column.
                chosen.forEach { s -> put(Shadowed(Shape(44f, 44f) { x, y -> drawCircle(x + 22f, y + 22f, 22f, paint(Color.WHITE)); drawCircle(x + 22f, y + 22f, 17.5f, paint(s.color)) }, 9f, 3f, .45f), (s.x * pw).coerceIn(50f, pw - 50f), (s.y * ph).coerceIn(50f, ph - 50f), .5f, .5f) }
                put(Col(chosen.map { s -> Row(listOf(Shape(58f, 58f) { x, y -> drawCircle(x + 29f, y + 29f, 29f, paint(Color.WHITE)); drawCircle(x + 29f, y + 29f, 25f, paint(s.color)) }, onPhoto(txt(Shade.hex(s.color), 19f, Color.WHITE, faces.medium))), 14f) }, 16f, Align.START), 44f, on.bottom - 42f, 0f, 1f)
                put(onPhoto(mark(26f, Color.WHITE)), on.right - 44f, on.bottom - 42f, 1f, 1f)
            }
        })
        add(t("light_walk", "Colour walk", Category.LIGHT, Ground.PHOTO, INFO + Control.GROUND, badge = Badge.HOT, texts = mapOf(Slot.TITLE to "Color Walk", Slot.PLACE to "Hà Nội")) {
            val top = ph * .62f
            around(0f, top, 0f, 0f) {
                put(Col(listOf(title(84f, ink, faces.serif), line(listOf(place, dateTime), 26f, ink, join = "   ·   ")), 20f, Align.START).fit(pw * .86f, top * .6f), 56f, top - 50f, 0f, 1f)
                put(txt(Shade.hex(base), 23f, ink, faces.mono), 56f, 54f); put(mark(24f), w - 56f, 58f, 1f, 0f)
            }
        })

        // ---- in the corner
        fun cornerText(right: Boolean, bottom: Boolean): Kit.() -> Comp = {
            full {
                val l = if (right) .7f else 0f; val u = if (bottom) .68f else 0f; val c = over(l, u, l + .3f, u + .32f)
                val lines = listOfNotNull(focal, aperture?.let { "F$it" }, shutter, iso?.let { "ISO $it" })
                val b = Col(listOf(mark(24f, c), Gap(1f, 4f)) + lines.map { txt(it, 44f, c, faces.technical, line = 1.08f) } + listOf(txt(camera, 25f, c, faces.technical)), 5f, if (right) Align.END else Align.START)
                put(onPhoto(b, if (c == Color.WHITE) .5f else 0f).fit(pw * .4f, ph * .5f), if (right) on.right - 52f else 52f, if (bottom) on.bottom - 48f else 48f, if (right) 1f else 0f, if (bottom) 1f else 0f)
            }
        }
        add(t("corner_top_left", "Top left", Category.CORNER, Ground.BLACK, INFO, f = cornerText(false, false)))
        add(t("corner_top_right", "Top right", Category.CORNER, Ground.BLACK, INFO, f = cornerText(true, false)))
        add(t("corner_bottom_left", "Bottom left", Category.CORNER, Ground.BLACK, INFO, badge = Badge.HOT, f = cornerText(false, true)))
        add(t("corner_bottom_right", "Bottom right", Category.CORNER, Ground.BLACK, INFO, f = cornerText(true, true)))

        // ---- film subtitles
        val movie = setOf(Control.MARK, Control.TEXT_SIZE, Control.FIELDS)
        add(t("movie_subtitles", "Film subtitles", Category.MOVIE, Ground.BLACK, movie, badge = Badge.HOT, texts = mapOf(Slot.TITLE to "Có những ngày chỉ cần đi thật chậm", Slot.LINE to "Some days are made for walking slowly")) {
            val b = ph * .11f
            around(0f, b, 0f, b) {
                put(onPhoto(Col(listOf(txt(slot(Slot.TITLE), 40f, Color.WHITE, faces.medium), txt(slot(Slot.LINE), 26f, 0xFFF1E7B8.toInt(), faces.medium)), 10f)).fit(pw * .88f), on.centerX(), on.bottom - 34f, .5f, 1f)
                put(Row(listOf(mark(17f, 0xFFB9BDC5.toInt()), txt(camera, 18f, 0xFF8B9099.toInt())), 14f), w - 40f, h - b / 2, 1f, .5f)
            }
        })
        add(t("movie_wide", "Wide screen", Category.MOVIE, Ground.BLACK, movie, texts = mapOf(Slot.TITLE to "Ánh sáng cuối ngày", Slot.LINE to "The last light of the day")) {
            // 2.39:1 as in the cinema; a photo that is higher than that loses its upper and lower edge in this frame only.
            val crop = middle(2.39f); val vh = ph * crop.height(); val vw = pw * crop.width(); val b = vh * .17f
            val s = Sheet(this, vw, vh + 2 * b, RectF(0f, b, vw, b + vh))
            s.put(photo(vw, vh, 0f, crop = crop), 0f, b)
            s.put(onPhoto(Col(listOf(txt(slot(Slot.TITLE), 40f, Color.WHITE, faces.medium), txt(slot(Slot.LINE), 24f, 0xFFE9EAED.toInt(), faces.medium)), 9f)).fit(vw * .88f), vw / 2, b + vh - 28f, .5f, 1f)
            s.put(Row(listOf(mark(15f, 0xFFB9BDC5.toInt()), txt(camera, 16f, 0xFF8B9099.toInt())), 12f), 36f, b + vh + b / 2, 0f, .5f)
            s.put(settingsLine(16f, 0xFF8B9099.toInt()), vw - 36f, b + vh + b / 2, 1f, .5f)
            s.done()
        })

        // ---- with your name
        val person = ALL + Control.AVATAR
        val me = mapOf(Slot.AUTHOR to "Đắc Nhân")
        add(t("author_card", "Name card", Category.AUTHOR, uses = person, badge = Badge.HOT, texts = me) {
            bar(150f) { mid, l, r ->
                put(Row(listOf(avatar(90f), Col(listOf(txt(author ?: camera, 32f, ink, faces.bold), txt(dateTime, 20f, soft)), 9f, Align.START)), 24f).fit(pw * .42f, 110f), l, mid, 0f, .5f)
                put(Row(listOf(Col(listOf(txt(camera.takeIf { author != null }, 27f, ink, faces.bold), settingsLine(21f, soft)), 9f, Align.END), rule(62f, 2f, faint), mark(26f)), 22f).fit(pw * .5f, 110f), r, mid, 1f, .5f)
            }
        })
        add(t("author_top", "Name above", Category.AUTHOR, uses = person, texts = me) {
            val m = margin(44f)
            around(m, 170f, m, 130f, corner = 14f) {
                put(Row(listOf(avatar(86f), Col(listOf(txt(author ?: camera, 32f, ink, faces.bold), line(listOf(place, dateTime), 20f, soft, join = "  ·  ")), 9f, Align.START)), 24f).fit(pw * .8f), on.left, 88f, 0f, .5f)
                put(Row(listOf(mark(26f), settingsLine(22f, soft)), 24f).fit(pw), on.centerX(), on.bottom + 66f, .5f, .5f)
            }
        })
        add(t("author_simple", "Simple name", Category.AUTHOR, uses = person, texts = me) {
            val m = margin(44f)
            around(m, m, m, 230f, corner = 14f) { put(Col(listOf(avatar(92f), txt(author ?: camera, 30f, ink, faces.bold), settingsLine(20f, soft)), 14f).fit(pw, 210f), on.centerX(), on.bottom + 118f, .5f, .5f) }
        })
        add(t("author_inside", "Name in the photo", Category.AUTHOR, Ground.BLACK, INFO + Control.AVATAR, texts = me) {
            full {
                val c = over(0f, .85f, .5f, 1f); val k = if (c == Color.WHITE) .55f else 0f
                put(Row(listOf(avatar(78f), onPhoto(Col(listOf(txt(author ?: camera, 28f, c, faces.bold), settingsLine(20f, c)), 8f, Align.START), k)), 20f).fit(pw * .7f), 44f, on.bottom - 42f, 0f, 1f)
                put(onPhoto(mark(26f, over(.7f, .85f, 1f, 1f)), k), on.right - 44f, on.bottom - 66f, 1f, 1f)
            }
        })
        add(t("author_immersive", "Blurred with name", Category.AUTHOR, Ground.BLUR_DARK, person, badge = Badge.NEW, texts = me) {
            val m = margin(80f)
            around(m, m + 110f, m, m + 90f, corner = 24f, shadow = .6f) {
                put(Row(listOf(avatar(80f), Col(listOf(txt(author ?: camera, 30f, ink, faces.bold), txt(dateTime, 20f, soft)), 8f, Align.START)), 22f).fit(pw), on.left, on.top - 72f, 0f, .5f)
                put(Row(listOf(mark(26f), rule(30f, 2f, faint), txt(camera.takeIf { author != null }, 24f, ink, faces.bold), settingsLine(22f, ink)), 20f).fit(pw), on.centerX(), on.bottom + (h - on.bottom) / 2, .5f, .5f)
            }
        })

        // ---- graduation
        add(t("graduation_script", "Graduation, handwritten", Category.GRADUATION, uses = ALL, badge = Badge.NEW, texts = mapOf(Slot.TITLE to "Tốt nghiệp", Slot.LINE to "Thanh xuân của chúng mình")) {
            val m = margin(44f)
            around(m, m, m, 230f, corner = 10f) {
                put(Col(listOf(txt(slot(Slot.LINE), 25f, ink, faces.medium), line(listOf(place, date("dd.MM.yyyy")), 21f, soft, join = "  ·  "), Row(listOf(mark(18f), txt(camera, 19f, soft)), 12f)), 12f, Align.START).fit(pw * .46f, 190f), on.left + 6f, on.bottom + 116f, 0f, .5f)
                put(Tilted(txt(slot(Slot.TITLE), 104f, Shade.mix(deep, Color.BLACK, .1f).let { if (Shade.contrast(it, base) < 2.6f) ink else it }, faces.script), -5f).fit(pw * .48f, 170f), on.right - 6f, on.bottom + 112f, 1f, .5f)
            }
        })
        add(t("graduation_year", "Graduation year", Category.GRADUATION, Ground.PAPER, ALL, texts = mapOf(Slot.TITLE to "Lễ tốt nghiệp", Slot.LINE to "Hẹn gặp lại nhé")) {
            val m = margin(56f); val year = info.taken?.year?.toString().orEmpty()
            around(m, m, m, 250f, shadow = .3f) {
                put(txt(year, 168f, Shade.mix(base, deep, .3f), faces.serif, .02f).fit(pw * .5f, 220f), on.right, on.bottom + 128f, 1f, .5f)
                put(Col(listOf(title(54f), txt(slot(Slot.LINE), 24f, soft), Row(listOf(mark(18f), settingsLine(18f, soft)), 14f)), 16f, Align.START).fit(pw * .6f, 210f), on.left, on.bottom + 128f, 0f, .5f)
            }
        })
    }

    private val byId = all.associateBy { it.id }
    operator fun get(id: String): FrameTemplate = byId[id] ?: all.first()
    fun of(c: Category) = all.filter { it.category == c }
}
