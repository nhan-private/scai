package app.scai.core.frames

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One design of a frame. [title] is English and is translated where it is shown. */
class FrameTemplate internal constructor(
    val id: String, val title: String, val category: Category, val ground: Ground,
    val uses: Set<Control>, val badge: Badge? = null, val texts: Map<Slot, String> = emptyMap(),
    /** How light a ground in a colour of the photo is, 0..1. */
    internal val tone: Float = .88f,
    /** Where the mark lies as designed, in a frame whose mark can be moved ([Control.SPOT]). */
    val spot: Spot = Spot.BOTTOM_LEFT,
    /** The corners of the photo in units and the strength of its shadow, as designed. */
    internal val corner: Float = 0f, internal val shadow: Float = 0f,
    internal val compose: Kit.() -> Comp,
) {
    fun style() = FrameStyle(id)
    /** The same as positions of the sliders, 0..1. */
    val round: Float get() = corner / Kit.ROUND
    val shade: Float get() = shadow / Kit.STRONG
    /** Shows the camera from behind with the photo on its display. */
    val showsBack: Boolean get() = id == "device_viewfinder"
}

/** A sheet on which a frame is put together; [on] is where the photo lies. */
internal class Sheet(val kit: Kit, val w: Float, val h: Float, val on: RectF) {
    private val items = ArrayList<Placed>()
    /** The part of the photo that lies there; all of it in nearly every frame. */
    var seen = RectF(0f, 0f, 1f, 1f)
    /** Where [r] lies in the photo, as parts of its width and height. */
    fun inPhoto(r: RectF): RectF {
        fun x(v: Float) = seen.left + ((v - on.left) / on.width()).coerceIn(0f, 1f) * seen.width()
        fun y(v: Float) = seen.top + ((v - on.top) / on.height()).coerceIn(0f, 1f) * seen.height()
        return RectF(x(r.left), y(r.top), x(r.right), y(r.bottom))
    }
    var back: (Canvas.(RectF) -> Unit)? = kit.back
    /** Puts [b] so that its point ([ax], [ay]) (0 = left or top, .5 = middle, 1 = right or bottom) lies at [x], [y]. */
    fun put(b: Block, x: Float, y: Float, ax: Float = 0f, ay: Float = 0f) { if (b.w > 0 && b.h > 0) items += Placed(b, x - b.w * ax, y - b.h * ay) }
    fun done() = Comp(w, h, back, items, on)
}

/**
 * The designs. Their proportions follow the photo-frame app 光影边框, which the owner of SCAI chose as the model: a lot of white, small
 * letters in two weights, one mark, and the maker's own picture of the camera. All sizes are parts of 1250, the width of the photo.
 */
object FrameTemplates {
    private val INFO = setOf(Control.MARK, Control.FIELDS, Control.TEXT_SIZE)
    /** For a photo from edge to edge with a bar: there is no room for a shadow. */
    private val BAR = setOf(Control.GROUND, Control.CORNER, Control.MARGIN)
    /** For a photo with ground on all sides. */
    private val LOOK = BAR + Control.SHADOW
    private val ALL = INFO + LOOK
    private val PANE = INFO + setOf(Control.GLASS, Control.LETTERS)

    // Sizes of letters
    private const val HEAD = 28f
    private const val TEXT = 21f
    private const val TINY = 17f

    /** The photo with room around it. */
    private fun Kit.around(l: Float, t: Float, r: Float, b: Float, f: Sheet.() -> Unit = {}): Comp {
        val s = Sheet(this, l + pw + r, t + ph + b, RectF(l, t, l + pw, t + ph))
        s.put(photo(), l, t); s.f(); return s.done()
    }

    /** The photo fills the picture. */
    private fun Kit.full(f: Sheet.() -> Unit) = around(0f, 0f, 0f, 0f, f = f)

    /** The photo with a margin and [part] in the middle below it, with [top] units of air above it and [bottom] below. Where nothing is to be shown, the sheet closes up. */
    private fun Kit.under(m: Float, top: Float, part: Block, bottom: Float): Comp {
        val b = part.fit(pw); if (b.h <= 0) return around(m, m, m, m)
        return around(m, m, m, top + b.h + bottom) { put(b, on.centerX(), on.bottom + top, .5f, 0f) }
    }

    /** A bar below the photo with a part at each end. [edge] is a thin border on the other sides. */
    private fun Kit.bar(height: Float, left: Block, right: Block, edge: Float = 0f, inset: Float = 50f): Comp { val b = room(height)
        return around(edge, edge, edge, b) { put(Ends.of(w - 2 * inset, left, right, maxH = b * .74f), w / 2, on.bottom + (b - edge * .35f) / 2, .5f, .5f) }
    }

    /** What stands beside the photo on a wide sheet: a scale for it, the width of its column, and the middle of the column on either side. */
    private class Side(val k: Float, val width: Float, val left: Float, val right: Float)

    /**
     * The photo and its details beside each other. An upright photo gets a sheet of 3:2, like the page of a book; a wide one a column at
     * its side. [at]: -1 the photo stands left, 0 in the middle, 1 right.
     */
    private fun Kit.page(at: Int, column: Float, f: Sheet.(Side) -> Unit): Comp {
        val tall = ph > pw * .95f
        val m = if (tall) margin(ph * .065f) else margin(58f)
        val h = ph + 2 * m
        val w: Float; val cw: Float; val gap: Float
        if (tall) { w = max(h * 1.5f, pw * 1.6f); cw = w * column; gap = if (at == 0) 0f else (w - pw - cw) * .34f }
        else { cw = 1500f * column * if (at == 0) .86f else 1f; gap = max(m, 62f); w = pw + if (at == 0) 2 * (cw + 2 * gap) else cw + 2 * gap + m }
        val x = when { at == 0 -> (w - pw) / 2; tall -> (w - pw - cw - gap) / 2 + if (at > 0) cw + gap else 0f; at > 0 -> w - m - pw; else -> m }
        val s = Sheet(this, w, h, RectF(x, m, x + pw, m + ph))
        s.put(photo(), x, m)
        val left = if (at == 0) x / 2 else if (tall) x - gap - cw / 2 else x / 2
        val right = if (at == 0) x + pw + x / 2 else if (tall) x + pw + gap + cw / 2 else x + pw + (w - x - pw) / 2
        s.f(Side(cw / 256f, cw, left, right)); return s.done()
    }

    // ------------------------------------------------------------------ parts

    private class Value(val label: String, val text: String)
    private val Kit.values: List<Value> get() = listOfNotNull(aperture?.let { Value(if (info.glass?.stop == "T") "T" else "F", it) }, focal?.let { Value("MM", it.removeSuffix("mm")) }, shutter?.let { Value("S", it) }, iso?.let { Value("ISO", it) })

    /** The small outlined label of a value. */
    private fun Kit.chip(label: String, h: Float): Block {
        val t = Txt(label, h * .4f, ink, faces.medium, .03f)
        return Shape(h * 1.7f, h) { x, y -> outline(if (darkGround) 0xB3FFFFFF.toInt() else 0xFF55585E.toInt(), h * .26f, max(1.5f, h * .04f)).invoke(this, RectF(x, y, x + h * 1.7f, y + h)); t.draw(this, x + (h * 1.7f - t.w) / 2, y + (h - t.h) / 2) }
    }
    /** The values beside each other, each below its label. */
    private fun Kit.chipRow(h: Float, gap: Float): Block = Row(values.map { v -> Col(listOf(chip(v.label, h), txt(v.text, h * .5f, ink, faces.medium)), h * .42f) }, gap)
    /** The values below each other, each beside its label, [w] units wide. */
    private fun Kit.chipColumn(w: Float, h: Float, gap: Float): Block = Col(values.map { v -> val c = chip(v.label, h); val t = txt(v.text, h * .66f, ink, faces.medium).fit(w * .5f)
        Shape(w, h) { x, y -> c.draw(this, x, y); t.draw(this, x + w * .76f - t.w / 2, y + (h - t.h) / 2) } }, gap)

    private fun Kit.settingsLine(size: Float, color: Int = ink, face: Typeface = faces.medium, join: String = "  ", spacing: Float = 0f) = line(settings, size, color, face, join, spacing)

    /** Two lines: the first one strong, the second one quiet. */
    private fun Kit.pair(first: Block, second: Block, gap: Float = 17f, align: Align = Align.START) = Col(listOf(first, second), gap, align)
    private fun Kit.head(text: String?, size: Float = HEAD, color: Int = ink) = txt(text, size, color, faces.semi)
    private fun Kit.quiet(text: String?, size: Float = TEXT, color: Int = soft) = txt(text, size, color, faces.regular)

    private fun disc(d: Float, color: Int, ring: Int = 0, thick: Float = 0f): Block = Shape(d, d) { x, y ->
        drawCircle(x + d / 2, y + d / 2, d / 2, paint(color)); if (thick > 0) drawCircle(x + d / 2, y + d / 2, d / 2 - thick / 2, paint(ring) { style = android.graphics.Paint.Style.STROKE; strokeWidth = thick })
    }
    /** The colours of the photo, from the one that covers most of it. */
    private fun Kit.colours(n: Int): List<Int> = palette.take(n).map { it.color }

    /** The name of a lens beside its maker's mark, with ZEISS' red T*. */
    private fun Kit.lensName(size: Float, color: Int = ink, face: Typeface = faces.semi): Block {
        val name = lensBeside ?: return Nothing; val at = name.indexOf("T*"); if (at < 0) return txt(name, size, color, face)
        return Row(listOf(txt(name.substring(0, at).trim(), size, color, face), txt("T*", size, Kit.T_RED, face), txt(name.substring(at + 2).trim(), size, color, face)), size * .27f)
    }

    /** How a shade fades out: slowly at both ends, so that no edge can be seen. */
    private val FADE = (0..12).map { val t = it / 12f; t to (1 + cos(Math.PI * t).toFloat()) / 2 }
    /** How far it runs out behind the letters at least, in parts of the photo. */
    private const val REACH = .4f

    /**
     * A shade on the photo behind white letters at [r]. It can be felt but not seen as a shape: it comes from the side of the photo that the letters are
     * nearest to, along the whole of it, as light falls off towards the edge of a picture, and it runs out over a long way behind them. Letters in the
     * middle stand in a wide oval instead.
     */
    private fun Sheet.dusk(r: RectF, dusk: Kit.Dusk) {
        if (dusk.strength < .02f) return; val c = kit.corner; val pw = on.width(); val ph = on.height()
        // How far the letters reach into the photo from its left, upper, right and lower side.
        val deep = listOf(r.right - on.left, r.bottom - on.top, on.right - r.left, on.bottom - r.top); val parts = deep.mapIndexed { i, d -> d / if (i % 2 == 0) pw else ph }; val side = parts.indices.minBy { parts[it] }
        val oval = parts[side] > .5f; val far = (if (oval) min(pw, ph) else if (side % 2 == 0) pw else ph) * REACH * (1 + dusk.strength)
        fun shades(even: Float, long: Float) = (listOf(1f) + FADE.map { it.second }).map { Shade.alpha(dusk.color, dusk.strength * it) }.toIntArray() to (listOf(0f) + FADE.map { (even + it.first * far) / long }).toFloatArray()
        put(Shape(pw, ph) { x, y ->
            val fall = if (oval) {
                val a = r.width() / 2; val b = r.height() / 2; val flat = (a + far) / (b + far); val even = hypot(a / flat, b); val (k, p) = shades(even, even + far)
                RadialGradient(0f, 0f, even + far, k, p, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(flat, 1f); postTranslate(x + r.centerX() - on.left, y + r.centerY() - on.top) }) }
            } else {
                val even = deep[side].coerceAtLeast(1f); val long = even + far; val (k, p) = shades(even, long)
                when (side) { 0 -> LinearGradient(x, 0f, x + long, 0f, k, p, Shader.TileMode.CLAMP); 1 -> LinearGradient(0f, y, 0f, y + long, k, p, Shader.TileMode.CLAMP)
                    2 -> LinearGradient(x + pw, 0f, x + pw - long, 0f, k, p, Shader.TileMode.CLAMP); else -> LinearGradient(0f, y + ph, 0f, y + ph - long, k, p, Shader.TileMode.CLAMP) }
            }
            drawRoundRect(RectF(x, y, x + pw, y + ph), c, c, paint(Color.BLACK) { shader = fall })
        }, on.left, on.top)
    }
    private fun at(b: Block, x: Float, y: Float, ax: Float, ay: Float) = RectF(x - b.w * ax, y - b.h * ay, x + b.w * (1 - ax), y + b.h * (1 - ay))

    /** Letters on the photo, in the colour that can be read there; white ones on a shade as strong as the photo behind them asks for. */
    private fun Sheet.written(x: Float, y: Float, ax: Float, ay: Float, room: Float = .86f, strength: Float = .42f, high: Float = .9f, f: (Int) -> Block) {
        fun sized(b: Block) = b.fit(on.width() * room, on.height() * high)
        val r = at(sized(f(Color.WHITE)).also { if (it.w <= 0) return }, x, y, ax, ay); val (ink, dark) = kit.lettersOn(inPhoto(r))
        if (ink == Color.WHITE) dusk(r, dark)
        put(sized(if (ink == Color.WHITE) kit.onPhoto(f(ink), strength) else f(ink)), x, y, ax, ay)
    }

    /** Letters in the size of the design; the whole mark grows with the text size, see [stamp]. */
    private fun word(text: String?, size: Float, color: Int, face: Typeface, spacing: Float = 0f): Block = if (text.isNullOrBlank()) Nothing else Txt(text, size, color, face, spacing)

    /**
     * A mark on the photo or video itself, as the camera apps of gimbal and phone makers write it, at the place that the person chose.
     * [part] gets the colour of the letters and the side to which its lines lean. White letters always keep a soft dark edge, because the picture behind them can move.
     * Its size follows the short side of the picture, as on those makers' phones: on an upright video it is as large as on a lying one.
     */
    private fun Kit.stamp(edge: Float = 58f, shaded: Boolean = true, part: Sheet.(color: Int, lean: Align, area: RectF) -> Block): Comp = full {
        val spot = style.spot ?: template.spot; val lean = if (spot.x < .4f) Align.START else if (spot.x > .6f) Align.END else Align.CENTER
        val upright = (ph / pw).coerceIn(1f, 1.6f); val m = margin(edge) * upright
        fun sized(b: Block) = b.scaled(textScale * upright).fit(max(pw - 2 * m, pw * .3f), max(ph - 2 * m, ph * .3f) * .8f)
        val x = m + (pw - 2 * m) * spot.x; val y = m + (ph - 2 * m) * spot.y
        val room = sized(part(Color.WHITE, lean, RectF(0f, 0f, 1f, 1f))); if (room.w <= 0) return@full
        val box = at(room, x, y, spot.x, spot.y); val area = inPhoto(box); val (ink, dark) = lettersOn(area)
        if (shaded) dusk(box, dark)
        val b = part(ink, lean, area); put(sized(if (ink == Color.WHITE && shaded) onPhoto(b, .38f) else b), x, y, spot.x, spot.y)
    }
    /** "Shot on" stands only before a camera or a mark; words of the person's own stand anywhere. */
    private fun Kit.shotOn(size: Float, color: Int, face: Typeface, spacing: Float = 0f): Block =
        if (style.texts[Slot.TITLE] == null && camera == null && chosen(Mark.SONY) == Mark.NONE) Nothing else word(slot(Slot.TITLE), size, color, face, spacing)
    /** "SONY FX30": the maker's name as its own mark, the model beside it in letters of the same height. */
    private fun Kit.model(h: Float, c: Int, face: Typeface = faces.medium, own: Mark = Mark.SONY): Block = Row(listOf(mark(h, c, own), word(camera, h / Txt.capHeight(face), c, face)), h * .66f)
    /** The maker's mark and the model in one line, as DJI sets them below its own pictures: the name clear, a generation after it lighter ("α7" "IV", "RX100" "VII"). On a photo thin letters would get lost. */
    private fun Kit.label(h: Float, c: Int, name: Typeface = faces.medium, generation: Typeface = faces.light): Block {
        val n = camera.orEmpty(); val cut = n.lastIndexOf(' '); val later = if (cut > 0 && GENERATION.matches(n.substring(cut + 1))) n.substring(cut + 1) else null
        fun part(text: String, face: Typeface) = word(text, h / Txt.capHeight(face), c, face, .03f)
        return Row(listOf(mark(h, c), if (later == null) part(n, name) else Row(listOf(part(n.substring(0, cut), name), part(later, generation)), h * .52f)), h * .64f)
    }
    private val GENERATION = Regex("[IVX]+|[2-9]")
    /** Size and speed of a recording as Sony writes them, "4K 59.94p"; for a photo its size. */
    private val Kit.format: String? get() {
        val m = photo.movie ?: return if (photo.example) "4K 59.94p" else (photo.width.toLong() * photo.height / 1e6).let { if (it >= 1) "${it.roundToInt()} MP" else null }
        val long = max(photo.width, photo.height); val short = min(photo.width, photo.height)
        val size = when { long == 7680 -> "8K"; long == 4096 && short == 2160 -> "DCI 4K"; long == 3840 -> "4K"; long == 1920 -> "HD"; else -> "$long × $short" }
        return if (m.fps <= 0) size else size + " " + String.format(Locale.US, "%.2f", m.fps).trimEnd('0').trimEnd('.') + "p"
    }

    private fun t(id: String, title: String, c: Category, g: Ground = Ground.WHITE, uses: Set<Control> = ALL, badge: Badge? = null, texts: Map<Slot, String> = emptyMap(), tone: Float = .88f, spot: Spot = Spot.BOTTOM_LEFT, corner: Float = 0f, shadow: Float = 0f, f: Kit.() -> Comp) =
        FrameTemplate(id, title, c, g, uses, badge, texts, tone, spot, corner, shadow, f)

    // ------------------------------------------------------------------ the frames

    val all: List<FrameTemplate> = buildList {
        // ---- camera and lens
        val gear = ALL + Control.DEVICE; val stripe = INFO + BAR + Control.DEVICE
        add(t("gear_pair", "Camera with its lens", Category.GEAR, uses = gear - Control.MARK, badge = Badge.HOT, corner = 14f, shadow = .42f) {
            val names = Row(listOf(head(camera, 25f), rule(22f, 1.6f, 0xFFC4C6CB.toInt()), txt(lens, 25f, ink, faces.light)), 18f)
            under(margin(96f), 66f, Col(listOf(device(214f, 128f, Device.BOTH), Gap(1f, 22f), names, settingsLine(TINY + 1, soft, faces.regular)), 22f), 78f)
        })
        add(t("gear_lens", "Lens portrait", Category.GEAR, uses = gear, badge = Badge.NEW, corner = 8f) {
            val m = margin(48f)
            around(m, m, m, 214f) {
                val own = if (lensOwn == Mark.SONY) mark(17f) else mark(15f, own = lensOwn)
                val left = Row(listOf(device(230f, 150f, Device.LENS), Col(listOf(own, lensName(26f)), 19f, Align.START)), 44f)
                put(Ends.of(pw, left, Col(listOf(txt(camera, TEXT, ink, faces.medium), settingsLine(TINY, soft, faces.regular)), 17f, Align.END), maxH = 160f), on.centerX(), on.bottom + 107f, .5f, .5f)
            }
        })
        add(t("gear_master", "G Master stripe", Category.GEAR, uses = stripe) {
            val b = room(176f)
            around(0f, 0f, 0f, b) {
                put(Shape(w, 5f) { x, y -> drawRect(x, y, x + this@around.w, y + 5f, paint(Kit.G_ORANGE)) }, 0f, on.bottom)
                val left = Row(listOf(device(210f, 130f, Device.LENS), mark(19f, own = lensOwn)), 46f)
                put(Ends.of(w - 100f, left, Col(listOf(lensName(24f), line(listOf(camera, settings.joinToString("  ").ifEmpty { null }), TINY + 1, soft, faces.regular, "   ")), 17f, Align.END), maxH = b * .76f), w / 2, on.bottom + b / 2 + 3f, .5f, .5f)
            }
        })
        add(t("gear_zeiss", "ZEISS blue", Category.GEAR, uses = stripe, badge = Badge.HOT) {
            val b = room(172f)
            around(0f, 0f, 0f, b) {
                // Large only for ZEISS itself: another lens in this frame stands beside the mark of its own maker.
                val sign = if (style.mark == Mark.AUTO && lensOwn == Mark.ZEISS) shield(92f * markScale.coerceAtMost(1.3f)) else mark(24f, own = lensOwn)
                val names = Col(listOf(lensName(27f).let { if (it.w > 0) it else head(camera) }, line(listOf(camera, settings.joinToString("  ").ifEmpty { null }), TINY + 1, soft, faces.regular, "   ")), 18f, Align.START)
                put(Ends.of(w - 100f, Row(listOf(sign, names), 36f), device(220f, 132f, Device.LENS), maxH = b * .78f), w / 2, on.bottom + b / 2, .5f, .5f)
            }
        })
        add(t("gear_cinema", "Cinema camera", Category.GEAR, Ground.BLACK, stripe) {
            val b = room(max(88f, ph * .1f)); val low = b + room(74f)
            around(0f, b, 0f, low) {
                // Cinema Line or CineAlta, as Sony counts the camera; other cameras show Sony's name.
                val line = info.body?.mark ?: Mark.CINEMA_LINE; val light = 0xFFEDEEF0.toInt()
                put(Ends.of(w - 100f, if (style.mark == Mark.AUTO && line != Mark.SONY) brand(line, 15f * markScale, light) else mark(18f, light), txt(dateTime, 16f, 0xFF8D9097.toInt(), faces.mono, .02f)), w / 2, b / 2, .5f, .5f)
                fun cell(name: String, value: String?): Block = if (value == null) Nothing else Col(listOf(txt(name, 12.5f, 0xFF83868D.toInt(), faces.medium, .14f), txt(value, 24f, Color.WHITE, faces.light)), 17f, Align.START)
                val left = Row(listOf(device(180f, 116f, Device.BODY), Col(listOf(head(camera, 27f), quiet(lens, TINY + 1)), 17f, Align.START)), 34f)
                put(Ends.of(w - 100f, left, Row(listOf(cell("FOCAL", focal), cell("IRIS", opening()), cell("SHUTTER", shutter), cell("ISO", iso)), 54f, Align.START), maxH = low * .755f), w / 2, on.bottom + low / 2, .5f, .5f)
            }
        })
        add(t("gear_alpha", "Alpha", Category.GEAR, uses = stripe) {
            val b = room(178f)
            around(0f, 0f, 0f, b) {
                val name = txt(camera?.removePrefix("α")?.trim(), 78f, ink, faces.light)
                // The α belongs to the names of Alpha cameras only: an FX30 or a VENICE 2 stands below the sign of its own line.
                val alpha = camera?.startsWith("α") != false
                val left = if (style.mark != Mark.AUTO) Row(listOf(mark(30f), name), 20f) else if (alpha) Row(listOf(mark(33f, own = Mark.ALPHA), name), 20f) else Col(listOf(mark(15f, own = info.body?.mark ?: Mark.SONY), name), 20f, Align.START)
                val right = Row(listOf(Col(listOf(settingsLine(22f, ink, faces.medium), quiet(lens ?: dateTime, TINY + 1)), 17f, Align.END), device(190f, 118f, Device.BODY)), 40f)
                put(Ends.of(w - 100f, left, right, maxH = b * .73f), w / 2, on.bottom + b / 2, .5f, .5f)
            }
        })

        // ---- "Shot on …", written on the photo or video itself
        val marked = INFO + setOf(Control.SPOT, Control.LETTERS, Control.MARGIN)
        val shot = mapOf(Slot.TITLE to "SHOT ON"); val shotOn = mapOf(Slot.TITLE to "Shot on")
        add(t("shot_classic", "Two lines", Category.SHOT_ON, Ground.BLACK, marked, badge = Badge.HOT, texts = shot) {
            stamp { c, lean, _ -> Col(listOf(shotOn(18f, c, faces.medium, .2f), model(25f, c)), 21f, lean) }
        })
        // DJI's two ways to show which of its cameras was used: on the picture itself, or on a light bar below it.
        add(t("shot_mark", "Logo and camera", Category.SHOT_ON, Ground.BLACK, marked, badge = Badge.NEW, spot = Spot.BOTTOM) { stamp { c, _, _ -> label(22f, c, faces.semi, faces.regular) } })
        add(t("shot_bar", "Camera bar", Category.SHOT_ON, Ground.GREY, INFO + BAR, badge = Badge.NEW) { val b = room(108f); around(0f, 0f, 0f, b) { put(label(21f, ink).scaled(textScale).fit(pw * .8f, b * .7f), on.centerX(), on.bottom + b / 2, .5f, .5f) } })
        add(t("shot_line", "One line", Category.SHOT_ON, Ground.BLACK, marked, texts = shot, spot = Spot.BOTTOM) {
            stamp { c, _, _ -> Row(listOf(mark(20f, c), rule(34f, 1.6f, Shade.alpha(c, .6f)), Row(listOf(shotOn(25f, c, faces.light, .1f), word(camera, 25f, c, faces.semi, .06f)), 13f)), 26f) }
        })
        add(t("shot_details", "With lens and settings", Category.SHOT_ON, Ground.BLACK, marked, badge = Badge.NEW, texts = shotOn) {
            stamp { c, lean, _ ->
                val s = Shade.alpha(c, .9f)
                val text = Col(listOf(Row(listOf(shotOn(27f, c, faces.regular), model(20f, c, faces.semi)), 14f), word(lens, 21f, s, faces.regular), word(settings.joinToString("   "), 21f, s, faces.medium)), 20f, lean)
                val line = Shape(3.2f, text.h) { x, y -> drawRoundRect(RectF(x, y, x + 3.2f, y + text.h), 1.6f, 1.6f, paint(c)) }
                if (text.h <= 0 || lean == Align.CENTER) text else Row(if (lean == Align.START) listOf(line, text) else listOf(text, line), 24f)
            }
        })
        add(t("shot_camera", "With the camera", Category.SHOT_ON, Ground.BLACK, marked + Control.DEVICE, badge = Badge.HOT, texts = shot) {
            stamp(50f) { c, lean, _ ->
                val gear = device(214f, 122f, Device.BODY)
                val text = Col(listOf(shotOn(17f, c, faces.medium, .2f), model(23f, c), word(lens, 18.5f, Shade.alpha(c, .9f), faces.regular)), 19f, if (lean == Align.CENTER && gear !== Nothing) Align.START else lean)
                Row(if (lean == Align.END) listOf(text, gear) else listOf(gear, text), 30f)
            }
        })
        add(t("shot_name", "With your portrait", Category.SHOT_ON, Ground.BLACK, marked + Control.AVATAR, badge = Badge.NEW, texts = shotOn + mapOf(Slot.AUTHOR to "Đắc Nhân")) {
            stamp(50f) { c, lean, _ ->
                val face = avatar(88f)
                val text = Col(listOf(word(author, 30f, c, faces.semi), Row(listOf(shotOn(20f, Shade.alpha(c, .92f), faces.regular), model(14.5f, c)), 11f)), 21f, if (lean == Align.CENTER) Align.START else lean)
                Row(if (lean == Align.END) listOf(text, face) else listOf(face, text), 24f)
            }
        })
        add(t("shot_time", "Time and date", Category.SHOT_ON, Ground.BLACK, marked, texts = shot) {
            stamp { c, lean, _ ->
                val clock = word(time(), 92f, c, faces.light, -.01f)
                val text = Col(listOf(word(date("yyyy.MM.dd"), 23f, c, faces.medium, .05f), Row(listOf(shotOn(16f, Shade.alpha(c, .92f), faces.medium, .14f), model(14f, c)), 12f)), 21f, if (lean == Align.CENTER) Align.START else lean)
                Row(if (lean == Align.END) listOf(text, rule(66f, 1.8f, Shade.alpha(c, .6f)), clock) else listOf(clock, rule(66f, 1.8f, Shade.alpha(c, .6f)), text), 26f)
            }
        })
        add(t("shot_cinema", "Film credits", Category.SHOT_ON, Ground.BLACK, marked, texts = shot, spot = Spot.BOTTOM) {
            // Cinema Line or CineAlta, as Sony counts the camera; other cameras show Sony's name.
            stamp { c, lean, _ -> Col(listOf(shotOn(15f, Shade.alpha(c, .92f), faces.medium, .42f), word(camera, 52f, c, faces.light, .22f), mark(14f, c, info.body?.mark ?: Mark.SONY)), 25f, lean) }
        })
        add(t("shot_format", "Recording data", Category.SHOT_ON, Ground.BLACK, marked - Control.MARK, spot = Spot.TOP_LEFT) {
            stamp(50f) { c, lean, _ ->
                val data = Row(listOf(word(camera, 29f, c, faces.technical, .03f), word(format, 29f, c, faces.technical, .03f)), 19f); val top = if (data.w <= 0) Nothing else Row(listOf(disc(17f, 0xFFE5322D.toInt()), data), 19f)
                Col(listOf(top, word(listOfNotNull(iso?.let { "ISO $it" }, shutter, opening("F"), focal).joinToString("   "), 24f, Shade.alpha(c, .94f), faces.technical, .03f)), 21f, lean)
            }
        })
        add(t("shot_glass", "Glass label", Category.SHOT_ON, Ground.BLUR_DARK, marked + Control.GLASS, badge = Badge.NEW, texts = shot) {
            stamp(44f, shaded = false) { _, _, area ->
                val pane = pane(area); val c = pane.ink
                val inner = Row(listOf(mark(20f, c), rule(46f, 1.6f, Shade.alpha(c, .4f)), Col(listOf(shotOn(14.5f, pane.quiet(.86f), faces.medium, .18f), word(camera, 27f, c, faces.semi)), 15f, Align.START)), 25f)
                if (inner.w <= 0) Nothing else glass(inner, inner.w + 76f, 98f, 34f, on, pane)
            }
        })

        // ---- white border
        fun inside(part: Kit.(Int) -> Block): Kit.() -> Comp = { val m = margin(38f); around(m, m, m, m) { written(on.centerX(), on.bottom - 38f, .5f, 1f) { part(it) } } }
        add(t("white_settings", "Border and details", Category.WHITE, badge = Badge.HOT, uses = ALL + Control.LETTERS, corner = 14f, f = inside { c -> Col(listOf(mark(22f, c), settingsLine(TINY + 1, c, spacing = .02f)), 19f) }))
        add(t("white_plain", "Border only", Category.WHITE, uses = LOOK) { val m = margin(46f); around(m, m, m, m) })
        add(t("white_mark", "Border and logo", Category.WHITE, uses = LOOK + Control.MARK + Control.LETTERS, corner = 14f, f = inside { c -> mark(25f, c) }))
        add(t("white_line", "Border and settings", Category.WHITE, uses = LOOK + Control.FIELDS + Control.TEXT_SIZE + Control.LETTERS, corner = 14f, f = inside { c -> settingsLine(20f, c, join = "   ", spacing = .02f) }))

        // ---- blurred background
        fun blurred(second: Kit.() -> Block): Kit.() -> Comp = { under(margin(84f), 54f, Col(listOf(Row(listOf(mark(25f), txt(camera, 27f, ink, faces.regular)), 24f), second()), 25f), 62f) }
        add(t("blur_date", "Simple date", Category.BLUR, Ground.BLUR_DARK, badge = Badge.HOT, corner = 20f, shadow = .8f, f = blurred { quiet(dateTime) }))
        add(t("blur_details", "Blurred background", Category.BLUR, Ground.BLUR_DARK, badge = Badge.HOT, corner = 20f, shadow = .8f, f = blurred { settingsLine(TEXT, soft, faces.regular) }))
        add(t("blur_plain", "Blurred border", Category.BLUR, Ground.BLUR_DARK, LOOK, corner = 20f, shadow = .8f) {
            if (ph < pw * .95f) { val m = margin(84f); return@t around(m, m, m, m) }
            // An upright photo stands on a wide ground.
            val m = margin(ph * .055f); val h = ph + 2 * m; val side = max(m, (h * 1.42f - pw) / 2); around(side, m, side, m)
        })

        // ---- with the camera
        add(t("device_viewfinder", "Viewfinder", Category.DEVICE, Ground.PHOTO, INFO + BAR, badge = Badge.NEW, tone = .93f) {
            val cam = viewfinder(520f, 330f).let { if (it.w > 0) it else device(400f, 250f) }
            val text = Col(listOf(mark(20f), Gap(1f, 12f), txt(camera, 50f, ink, faces.light), quiet(lens, 19f), Gap(1f, 10f), settingsLine(20f, ink), quiet(dateTime, TINY)), 21f, Align.START)
            val row = Row(listOf(cam, rule(210f, 1.6f, faint), text), 62f).fit(pw - 100f)
            val top = if (row.h > 0) row.h + room(128f) else 0f
            around(0f, top, 0f, 0f) { put(row, w / 2, top / 2, .5f, .5f) }
        })
        val plain = gear - Control.MARK
        add(t("device_below", "Camera below", Category.DEVICE, uses = plain, badge = Badge.HOT, corner = 14f, shadow = .5f) {
            under(margin(109f), 72f, Col(listOf(device(214f, 126f), settingsLine(24f, 0xFF3C3E43.toInt().let { if (darkGround) ink else it }, faces.medium, "  ·  ")), 50f), 82f)
        })
        add(t("device_stand", "Camera stand", Category.DEVICE, uses = plain, badge = Badge.HOT, corner = 8f) {
            under(margin(40f), 44f, Row(listOf(device(220f, 128f), rule(84f, 1.6f, 0xFFD5D7DB.toInt().let { if (darkGround) faint else it }), chipRow(38f, 62f)), 62f), 46f)
        })
        fun shown(at: Int): Kit.() -> Comp = { page(at, .2f) { s ->
            put(Col(listOf(device(s.width, h * .3f), Gap(1f, 6f * s.k), txt(camera, 27f * s.k, ink, faces.semi).fit(s.width), Gap(1f, 10f * s.k), chipColumn(s.width * .78f, 40f * s.k, 34f * s.k)), 22f * s.k).fit(s.width * 1.1f, h * .88f), if (at < 0) s.right else s.left, h / 2, .5f, .5f)
        } }
        add(t("device_right", "Camera on the right", Category.DEVICE, uses = plain, corner = 14f, shadow = .5f, f = shown(-1)))
        add(t("device_left", "Camera on the left", Category.DEVICE, uses = plain, corner = 14f, shadow = .5f, f = shown(1)))
        add(t("device_both_sides", "Camera and settings", Category.DEVICE, uses = plain, corner = 14f, shadow = .5f) { page(0, .19f) { s ->
            put(Col(listOf(device(s.width, h * .3f), Gap(1f, 8f * s.k), txt(camera, 29f * s.k, ink, faces.semi), quiet(lens, 17f * s.k).fit(s.width)), 20f * s.k).fit(s.width * 1.1f, h * .88f), s.left, h / 2, .5f, .5f)
            put(chipColumn(s.width * .78f, 40f * s.k, 36f * s.k).fit(s.width, h * .88f), s.right, h / 2, .5f, .5f)
        } })

        // ---- picture frames
        add(t("image_space", "Classic space", Category.IMAGE, texts = mapOf(Slot.TITLE to ""), badge = Badge.HOT) {
            val own = slot(Slot.TITLE).ifBlank { null }
            val first = Row(listOf(Row(if (own != null) listOf(head(own, 25f)) else listOf(head(camera, 25f), txt(lens, 25f, ink, faces.light)), 13f), rule(24f, 1.6f, soft), mark(16f)), 17f)
            under(margin(38f), 70f, Col(listOf(first, line(listOf(settings.joinToString("  ").ifEmpty { null }, date()), TINY, soft, faces.regular, "   |   ")), 25f), 72f)
        })
        add(t("image_centre", "In the picture", Category.IMAGE, Ground.BLACK, INFO + Control.LETTERS) {
            full { written(on.centerX(), on.bottom - 58f, .5f, 1f, .8f) { c -> Col(listOf(mark(27f, c), txt(camera, 20f, c, faces.medium, .1f), settingsLine(TINY + 1, Shade.alpha(c, .92f), faces.regular, "   ", .03f)), 22f) } }
        })
        add(t("image_gradient", "Gradient border", Category.IMAGE, Ground.GRADIENT, ALL - Control.MARK, badge = Badge.NEW, corner = 18f, shadow = .55f) {
            under(margin(78f), 56f, Col(listOf(Row(listOf(head(camera, 25f), txt(lens, 25f, ink, faces.light)), 13f), settingsLine(TINY + 1, soft, faces.medium)), 23f), 62f)
        })

        // ---- liquid glass
        add(t("glass_bar", "Liquid glass", Category.GLASS, Ground.BLUR_DARK, PANE, badge = Badge.HOT) {
            full {
                val gw = pw - 84f; val gh = 120f; val pane = pane(RectF(.04f, .82f, .96f, .97f)); val c = pane.ink; val s = pane.quiet(.8f)
                val left = Col(listOf(txt(camera, 27f, c, faces.semi), txt(dateTime, TINY, s, faces.regular)), 17f, Align.START)
                val right = Row(listOf(mark(21f, c), rule(56f, 1.6f, Shade.alpha(c, .45f)), Col(listOf(settingsLine(22f, c, faces.semi), txt(coordinates ?: lens, TINY, s, faces.regular)), 17f, Align.START)), 24f)
                if (left.w + right.w > 0) put(glass(Ends.of(gw - 84f, left, right, maxH = 80f), gw, gh, 38f, on, pane), on.centerX(), on.bottom - 42f, .5f, 1f)
            }
        })
        add(t("glass_travel", "Travel glass", Category.GLASS, Ground.BLUR_DARK, PANE, texts = mapOf(Slot.PLACE to "Hà Nội", Slot.LINE to "Việt Nam")) {
            full {
                val pane = pane(RectF(.04f, .66f, .45f, .97f)); val c = pane.ink; val s = pane.quiet(.8f)
                val inner = Col(listOf(txt(place ?: camera, 60f, c, faces.serif), txt(slot(Slot.LINE).uppercase(), 15f, s, faces.medium, .24f), Gap(1f, 6f), rule(46f, 1.6f, Shade.alpha(c, .6f), false), Gap(1f, 6f), txt(dateTime, TINY, c, faces.regular, .03f), txt(coordinates, TINY, s, faces.regular, .03f), Row(listOf(mark(14f, c), txt(camera.takeIf { place != null }, TINY, s, faces.regular)), 14f)), 17f, Align.START).fit(pw * .6f, ph * .62f)
                if (inner.w > 0) put(glass(inner, max(330f, inner.w + 96f), inner.h + 92f, 40f, on, pane), 48f, on.bottom - 48f, 0f, 1f)
            }
        })
        add(t("glass_minimal", "Minimal glass", Category.GLASS, Ground.BLUR_DARK, PANE, badge = Badge.NEW) {
            full {
                val pane = pane(RectF(.25f, .87f, .75f, .97f)); val c = pane.ink
                val inner = Row(listOf(mark(17f, c), rule(22f, 1.6f, Shade.alpha(c, .45f)), settingsLine(19f, c, faces.medium)), 24f).fit(pw * .8f)
                if (inner.w > 0) put(glass(inner, inner.w + 80f, 68f, 34f, on, pane), on.centerX(), on.bottom - 46f, .5f, 1f)
            }
        })
        add(t("glass_three", "Three columns", Category.GLASS, Ground.BLUR_DARK, PANE) {
            full {
                val gw = min(pw - 84f, 900f); val pane = pane(RectF(.15f, .78f, .85f, .97f)); val c = pane.ink; val s = pane.quiet(.72f)
                fun cell(name: String, value: String?) = if (value == null) null else Col(listOf(txt(value, 34f, c, faces.light), txt(name, 13f, s, faces.medium, .16f)), 19f)
                val cells = listOfNotNull(cell("APERTURE", opening()), cell("SHUTTER", shutter), cell("ISO", iso))
                val top = Row(listOf(mark(15f, c), txt(camera, 19f, c, faces.medium)), 16f).fit(gw * .8f)
                val inner = Shape(gw, 150f) { x, y ->
                    top.draw(this, x + (gw - top.w) / 2, y + 12f)
                    cells.forEachIndexed { i, b -> val cw = (gw - 40f) / cells.size; val f = b.fit(cw - 24f, 80f); f.draw(this, x + 20f + cw * i + (cw - f.w) / 2, y + 78f); if (i > 0) rule(54f, 1.4f, Shade.alpha(c, .32f)).draw(this, x + 20f + cw * i, y + 80f) }
                }
                // Without any setting the pane closes up around the camera's name.
                val b = if (cells.isNotEmpty()) glass(inner, gw, 190f, 42f, on, pane) else if (top.w > 0) glass(top, top.w + 80f, 68f, 34f, on, pane) else Nothing
                put(b, on.centerX(), on.bottom - 46f, .5f, 1f)
            }
        })
        add(t("glass_palette", "Glass palette", Category.GLASS, Ground.BLUR_DARK, PANE - Control.FIELDS - Control.MARK, badge = Badge.NEW) {
            full {
                val tall = ph > pw * .95f; val gw = pw - 2 * if (tall) 70f else 60f; val across = if (tall) 3 else 6; val d = if (tall) 128f else 84f
                val pane = pane(RectF(.06f, if (tall) .7f else .74f, .94f, .97f)); val c = pane.ink
                val cells = colours(6).map { col -> Col(listOf(disc(d, col, 0x40FFFFFF, 1.6f), txt(Shade.hex(col), if (tall) 21f else 16f, c, faces.medium, .08f)), if (tall) 27f else 20f) }
                val inner = Col(cells.chunked(across).map { r -> Shape(gw - 60f, r.maxOf { it.h }) { x, y -> val cw = (gw - 60f) / across; r.forEachIndexed { i, b -> b.draw(this, x + cw * i + (cw - b.w) / 2, y) } } }, 48f)
                put(glass(inner, gw, inner.h + if (tall) 116f else 84f, 44f, on, pane), on.centerX(), on.bottom - if (tall) 70f else 60f, .5f, 1f)
            }
        })

        // ---- information bar
        add(t("bar_two_lines", "Classic, two lines", Category.BAR, uses = INFO + BAR, badge = Badge.HOT) {
            bar(142f, pair(head(camera, 33f), quiet(lens ?: dateTime, 24f), 19f), Row(listOf(mark(23f), rule(70f, 1.6f, 0xFFDCDEE2.toInt().let { if (darkGround) faint else it }), pair(settingsLine(29f, ink, faces.semi), quiet(dateTime, 24f), 19f)), 24f))
        })
        add(t("bar_both_sides", "Both sides", Category.BAR, uses = INFO + BAR) {
            bar(116f, head(camera, 27f), Col(listOf(mark(17f), Row(listOf(disc(8f, Kit.ORANGE), settingsLine(TINY, soft, faces.regular)), 11f)), 17f, Align.END), edge = 14f, inset = 40f)
        })
        add(t("bar_one_line", "One line", Category.BAR, uses = INFO + BAR) {
            val b = room(94f)
            around(0f, 0f, 0f, b) {
                val mid = on.bottom + b / 2
                put(mark(19f).fit(pw * .24f, 60f), on.centerX(), mid, .5f, .5f); put(head(camera, 21f).fit(pw * .32f), 50f, mid, 0f, .5f); put(settingsLine(TINY + 1, soft, faces.regular).fit(pw * .33f), w - 50f, mid, 1f, .5f)
            }
        })
        add(t("bar_mark", "Logo only", Category.BAR, uses = BAR + Control.MARK) { val b = room(122f); around(0f, 0f, 0f, b) { put(mark(25f), on.centerX(), on.bottom + b / 2, .5f, .5f) } })
        add(t("bar_on_photo", "On the photo", Category.BAR, Ground.BLACK, INFO + Control.LETTERS) {
            full {
                written(w / 2, on.bottom - 48f, .5f, 1f, 1f) { c ->
                    val left = Col(listOf(txt(camera, HEAD, c, faces.semi), txt(lens ?: dateTime, 19f, Shade.alpha(c, .9f), faces.regular)), 17f, Align.START); val right = Col(listOf(mark(21f, c), settingsLine(19f, c, faces.medium)), 19f, Align.END)
                    Ends.of(w - 108f, left, right)
                }
            }
        })

        // ---- beside the photo
        fun Kit.details(s: Side) = Col(listOf(mark(45f * s.k), Gap(1f, 22f * s.k), chipColumn(s.width, 53f * s.k, 58f * s.k)), 32f * s.k, Align.CENTER)
        fun beside(at: Int): Kit.() -> Comp = { page(at, .17f) { s -> put(details(s).fit(s.width * 1.05f, h * .84f), if (at < 0) s.right else s.left, h / 2, .5f, .5f) } }
        add(t("side_glass", "Frosted side", Category.SIDE, Ground.BLUR_DARK, badge = Badge.HOT, corner = 14f, shadow = .5f, f = beside(1)))
        add(t("side_left", "Space on the left", Category.SIDE, corner = 14f, shadow = .5f, f = beside(1)))
        add(t("side_classic", "Logo left, settings right", Category.SIDE, corner = 14f, shadow = .5f) { page(0, .15f) { s ->
            put(Col(listOf(mark(38f * s.k), txt(camera, 27f * s.k, soft, faces.regular)), 30f * s.k).fit(s.width), s.left, h / 2, .5f, .5f); put(chipColumn(s.width, 53f * s.k, 58f * s.k).fit(s.width, h * .84f), s.right, h / 2, .5f, .5f)
        } })
        add(t("side_right", "Space on the right", Category.SIDE, corner = 14f, shadow = .5f, f = beside(-1)))
        add(t("side_strip", "Three boxes", Category.SIDE) {
            under(margin(16f), 40f, Col(listOf(Row(listOf(head(camera, 24f), rule(22f, 1.6f, 0xFFC4C6CB.toInt()), mark(17f)), 17f), chipRow(35f, 66f)), 31f), 40f)
        })

        // ---- cards
        add(t("card_classic", "Classic card", Category.CARD) { under(margin(14f), 34f, Col(listOf(mark(20f), settingsLine(TINY, soft, faces.regular, "   ")), 19f), 40f) })
        add(t("card_mark", "Card with logo", Category.CARD, uses = LOOK + Control.MARK) { under(margin(14f), 38f, mark(23f), 46f) })
        add(t("card_settings", "Card with settings", Category.CARD, uses = ALL - Control.MARK) { under(margin(14f), 36f, settingsLine(TEXT, ink, faces.medium, "    "), 44f) })
        add(t("card_row", "Card with camera name", Category.CARD, badge = Badge.HOT) { under(margin(14f), 38f, Row(listOf(mark(21f), txt(camera, 25f, ink, faces.medium)), 24f), 46f) })

        // ---- colours of the photo
        add(t("color_classic", "Classic colours", Category.COLOR, uses = LOOK + Control.TEXT_SIZE, badge = Badge.HOT) {
            around(margin(14f), margin(14f), margin(14f), 196f) { val c = colours(5); val step = w / c.size
                c.forEachIndexed { i, col -> put(disc(76f, col), step * (i + .5f), on.bottom + 80f, .5f, .5f); put(txt(Shade.hex(col), TINY, soft, faces.regular, .03f), step * (i + .5f), on.bottom + 148f, .5f, .5f) } }
        })
        add(t("color_fine", "Fine colours", Category.COLOR, uses = ALL - Control.MARK, badge = Badge.NEW) {
            val m = margin(48f)
            around(m, m, m, 142f) { put(Ends.of(pw, pair(head(camera, 24f), settingsLine(TINY, soft, faces.regular)), Row(colours(5).map { disc(42f, it) }, 17f)), on.centerX(), on.bottom + 71f, .5f, .5f) }
        })
        add(t("color_base", "Colour strip", Category.COLOR, uses = LOOK + Control.TEXT_SIZE) {
            val m = margin(48f)
            around(m, m, m, 196f) { val c = colours(6); val gap = 10f; val cw = (pw - gap * (c.size - 1)) / c.size
                c.forEachIndexed { i, col -> val x = on.left + (cw + gap) * i; put(Shape(cw, 84f) { a, b -> drawRect(a, b, a + cw, b + 84f, paint(col)) }, x, on.bottom + 26f); put(txt(Shade.hex(col), 17f, soft, faces.mono), x, on.bottom + 130f) } }
        })
        add(t("color_art", "Art colour card", Category.COLOR, uses = ALL - Control.MARK, texts = mapOf(Slot.TITLE to "Màu của nắng"), corner = 14f) {
            val m = margin(62f)
            around(m, 206f, m, 164f) {
                put(Col(listOf(txt(slot(Slot.TITLE), 54f, ink, faces.regular), quiet(date("MMMM yyyy"), 18f)), 26f, Align.START).fit(pw), on.left, 106f, 0f, .5f)
                val c = palette.take(6).sortedByDescending { it.share }; val total = c.sumOf { it.share.toDouble() }.toFloat().coerceAtLeast(.01f); val sw = pw * .33f
                val strip = Shape(sw, 24f) { x, y -> var at = x; c.forEach { s -> val e = at + sw * s.share / total; drawRect(at, y, e + .6f, y + 24f, paint(s.color)); at = e } }
                put(Ends.of(pw, strip, pair(txt(camera, 24f, ink, faces.medium), settingsLine(TINY, soft, faces.regular), align = Align.END)), on.centerX(), on.bottom + 80f, .5f, .5f)
            }
        })

        // ---- travel tickets
        fun Kit.digits() = photo.name.filter { it.isDigit() }.takeLast(5).ifEmpty { "00001" }
        fun Kit.number() = "NO." + digits()
        /** A real bar code (Code 128) of the photo's number. */
        fun Kit.code(w: Float, h: Float, color: Int) = Barcode(digits(), w, h, color)
        add(t("ticket_classic", "Old ticket", Category.TICKET, Ground.PHOTO, INFO + setOf(Control.GROUND, Control.SHADOW) - Control.MARK, badge = Badge.HOT, texts = mapOf(Slot.PLACE to "HÀ NỘI"), tone = .86f, shadow = .3f) {
            val stub = 520f; val notch = 47f; val pad = 104f; val x0 = pw * .158f; val y0 = x0 * if (ph > pw * .95f) 1.1f else 1.35f; val deep = tone(.55f, .105f)
            val s = Sheet(this, pw + 2 * x0, ph + stub + 2 * y0, RectF(x0, y0, x0 + pw, y0 + ph)); val cut = y0 + ph; val end = cut + stub
            val form = Path().apply { addRoundRect(RectF(x0, y0, x0 + pw, end), 46f, 46f, Path.Direction.CW); op(Path().apply { addCircle(x0, cut, notch, Path.Direction.CW); addCircle(x0 + pw, cut, notch, Path.Direction.CW) }, Path.Op.DIFFERENCE) }
            s.put(Shadowed(Shape(s.w, s.h) { x, y -> save(); translate(x, y); drawPath(form, paint(Color.WHITE)); restore() }, 40f, 18f, (shadow * .67f).coerceAtMost(.8f)), 0f, 0f)
            s.put(Shape(s.w, s.h) { x, y -> save(); translate(x, y); clipPath(form); photo(corner = 0f, shadow = 0f).draw(this, x0, y0); restore() }, 0f, 0f)
            s.put(dashes(pw - 2 * notch - 24f, 15f, 13f, 5f, Color.WHITE), x0 + pw / 2, cut + .5f, .5f, 1f)
            s.put(Col(listOf(txt((place ?: camera)?.uppercase(), 86f, deep, faces.bold, .05f), txt(date("yyyy-MM"), 52f, deep, faces.medium, .02f)), 58f, Align.START).fit(pw - 2 * pad, 230f), x0 + pad, cut + 92f)
            val code = code(392f, 80f, deep)
            s.put(txt(number(), 34f, deep, faces.medium, .05f), x0 + pad, end - 88f, 0f, 1f)
            s.put(Col(listOf(txt(("SONY " + (camera ?: "")).trim().uppercase(), 34f, deep, faces.medium, .05f).fit(392f), code), 28f, Align.START), x0 + pw - pad, end - 88f, 1f, 1f)
            s.done()
        })
        add(t("ticket_train", "Train ticket", Category.TICKET, Ground.PHOTO, INFO + setOf(Control.GROUND, Control.SHADOW), texts = mapOf(Slot.PLACE to "ĐÀ LẠT", Slot.LINE to "Lâm Đồng"), tone = .9f, shadow = .45f) {
            val stub = 470f; val notch = 34f; val pad = 68f; val m = 150f; val tall = ph > pw * .95f; val y0 = if (tall) 190f else 330f
            val paper = tone(.975f, .018f); val deep = tone(.36f, .075f); val mid = tone(.52f, .07f)
            val s = Sheet(this, pw + stub + 2 * m, ph + 2 * y0, RectF(m, y0, m + pw, y0 + ph)); val cut = m + pw; val end = y0 + ph
            val form = Path().apply { addRoundRect(RectF(m, y0, cut + stub, end), 38f, 38f, Path.Direction.CW); op(Path().apply { addCircle(cut, y0, notch, Path.Direction.CW); addCircle(cut, end, notch, Path.Direction.CW) }, Path.Op.DIFFERENCE) }
            s.put(Shadowed(Shape(s.w, s.h) { x, y -> save(); translate(x, y); drawPath(form, paint(paper)); restore() }, 48f, 24f, (shadow * .67f).coerceAtMost(.8f)), 0f, 0f)
            s.put(Shape(s.w, s.h) { x, y -> save(); translate(x, y); clipPath(form); clipRect(m, y0, cut, end); photo(corner = 0f, shadow = 0f).draw(this, m, y0); restore() }, 0f, 0f)
            s.put(dashes(ph - 2 * notch - 24f, 15f, 13f, 5f, paper, vertical = true), cut + .5f, y0 + ph / 2, 1f, .5f)
            val name = (place ?: camera ?: "SONY").uppercase().split(' ').filter { it.isNotBlank() }.let { if (it.size in 2..3 && place != null) it else listOf(it.joinToString(" ")) }
            val top = Col(name.map { txt(it, 92f, deep, faces.bold, .02f) }, 32f, Align.START).let { n -> Col(listOf(n, Gap(1f, 3f), txt(slot(Slot.LINE), 27f, mid, faces.regular), Gap(1f, 4f), txt(date("yyyy.MM.dd"), 37f, deep, faces.medium, .02f), txt(time(), 27f, mid, faces.regular, .02f)), 27f, Align.START) }
            s.put(top.fit(stub - 2 * pad + 10f, ph * .56f), cut + pad, y0 + 78f)
            s.put(Col(listOf(mark(20f, deep), txt(camera, 22f, deep, faces.medium), settingsLine(17f, mid, faces.regular).fit(stub - 2 * pad), Gap(1f, 6f), code(stub - 2 * pad, 72f, deep), txt(number(), 18f, mid, faces.regular, .08f)), 20f, Align.START).fit(stub - 2 * pad, ph * .4f), cut + pad, end - 74f, 0f, 1f)
            s.done()
        })

        // ---- light and colour
        add(t("light_four", "Four colours", Category.LIGHT, Ground.BLACK, setOf(Control.MARK), badge = Badge.NEW) {
            full {
                val chosen = palette.sortedByDescending { it.share * (.2f + Shade.lab(it.color).let { l -> hypot(l[1], l[2]) }) }.take(4).map { it.color }
                val b = Shadowed(Col(listOf(Row(chosen.map { disc(46f, it, Color.WHITE, 3.5f) }, 24f), mark(15f, Color.WHITE)), 30f), 14f, 4f, .35f); val r = at(b, on.centerX(), on.bottom - 58f, .5f, 1f)
                dusk(r, dusk(inPhoto(r))); put(b, on.centerX(), on.bottom - 58f, .5f, 1f)
            }
        })
        add(t("light_walk", "Colour walk", Category.LIGHT, Ground.PHOTO, INFO + Control.GROUND - Control.MARK, badge = Badge.HOT, texts = mapOf(Slot.PLACE to "Hà Nội"), tone = .43f) {
            val top = min(ph * .84f, pw * .8f)
            around(0f, top, 0f, 0f) { put(Col(listOf(txt(place ?: camera, 25f, ink, faces.medium, .12f), txt(info.taken?.takeIf { shows(Field.TIME) }?.let { java.time.format.DateTimeFormatter.ofPattern("hh:mm a", java.util.Locale.US).format(it) } ?: date(), 18f, soft, faces.regular, .14f)), 27f).fit(pw * .8f), w / 2, top / 2, .5f, .5f) }
        })

        // ---- in the corner
        fun cornerText(right: Boolean, bottom: Boolean): Kit.() -> Comp = {
            full {
                written(if (right) on.right - 60f else 60f, if (bottom) on.bottom - 58f else 58f, if (right) 1f else 0f, if (bottom) 1f else 0f, .4f, .35f, .6f) { c ->
                    val lines = listOfNotNull(focal, opening("F"), shutter, iso?.let { "ISO $it" }).map { txt(it, 33f, c, faces.technical, .02f) }
                    Col(lines + listOf(if (mark(1f).w > 0) Gap(1f, 1f) else Nothing, mark(19f, c)), 40f, if (right) Align.END else Align.START)
                }
            }
        }
        val inCorner = INFO + Control.LETTERS
        add(t("corner_top_left", "Top left", Category.CORNER, Ground.BLACK, inCorner, f = cornerText(false, false)))
        add(t("corner_top_right", "Top right", Category.CORNER, Ground.BLACK, inCorner, f = cornerText(true, false)))
        add(t("corner_bottom_left", "Bottom left", Category.CORNER, Ground.BLACK, inCorner, badge = Badge.HOT, f = cornerText(false, true)))
        add(t("corner_bottom_right", "Bottom right", Category.CORNER, Ground.BLACK, inCorner, f = cornerText(true, true)))

        // ---- film subtitles
        val movie = setOf(Control.MARK, Control.TEXT_SIZE, Control.FIELDS)
        fun Kit.subtitles() = onPhoto(Shadowed(Col(listOf(txt(slot(Slot.TITLE), 33f, Color.WHITE, faces.medium, .01f), txt(slot(Slot.LINE), 22f, Color.WHITE, faces.medium, .01f)), 23f), 2.5f, 1f, .7f), .6f)
        /** The subtitles, white as in the cinema. They have a dark edge of their own, so a weaker shade is enough. */
        fun Sheet.spoken(above: Float) { val b = kit.subtitles().fit(on.width() * .88f); val r = at(b, on.centerX(), on.bottom - above, .5f, 1f); dusk(r, kit.dusk(inPhoto(r))); put(b, on.centerX(), on.bottom - above, .5f, 1f) }
        fun Kit.credits(w: Float) = Ends.of(w, Row(listOf(mark(12f, 0xFF9A9DA4.toInt()), txt(camera, 15f, 0xFF83868D.toInt(), faces.regular)), 14f), settingsLine(15f, 0xFF83868D.toInt(), faces.regular))
        add(t("movie_subtitles", "Film subtitles", Category.MOVIE, Ground.BLACK, movie, badge = Badge.HOT, texts = mapOf(Slot.TITLE to "Có những ngày chỉ cần đi thật chậm", Slot.LINE to "Some days are made for walking slowly")) {
            val b = ph * .115f
            around(0f, b, 0f, b) { spoken(40f); put(credits(w - 80f), w / 2, h - b / 2, .5f, .5f) }
        })
        add(t("movie_wide", "Wide screen", Category.MOVIE, Ground.BLACK, movie, texts = mapOf(Slot.TITLE to "Ánh sáng cuối ngày", Slot.LINE to "The last light of the day")) {
            // 2.39:1 as in the cinema; a photo that is higher than that loses its upper and lower edge in this frame only.
            val crop = middle(2.39f); val vh = ph * crop.height(); val vw = pw * crop.width(); val b = vh * .2f
            val s = Sheet(this, vw, vh + 2 * b, RectF(0f, b, vw, b + vh))
            s.seen = crop; s.put(photo(vw, vh, 0f, 0f, crop), 0f, b); s.spoken(34f)
            s.put(credits(vw - 80f), vw / 2, s.h - b / 2, .5f, .5f)
            s.done()
        })

        // ---- with your name
        val person = ALL + Control.AVATAR
        val me = mapOf(Slot.AUTHOR to "Đắc Nhân")
        fun Kit.who(d: Float, size: Float, color: Int = ink) = Row(listOf(avatar(d), txt(author ?: camera, size, color, faces.medium)), d * .3f)
        add(t("author_card", "Name card", Category.AUTHOR, uses = INFO + BAR + Control.AVATAR, badge = Badge.HOT, texts = me) {
            bar(112f, who(56f, 22f), Row(listOf(txt(camera.takeIf { author != null }, 19f, ink, faces.regular), mark(15f), rule(34f, 1.6f, 0xFFDCDEE2.toInt().let { if (darkGround) faint else it }), settingsLine(TINY, ink, faces.medium)), 20f), edge = 14f, inset = 42f)
        })
        add(t("author_top", "Name above", Category.AUTHOR, uses = person + Control.LETTERS, texts = me, corner = 14f, shadow = .4f) {
            val m = margin(30f)
            around(m, 110f, m, 92f) {
                put(who(50f, TEXT).fit(pw * .8f), on.centerX(), 56f, .5f, .5f); put(mark(17f), on.centerX(), on.bottom + 49f, .5f, .5f)
                written(on.centerX(), on.bottom - 32f, .5f, 1f, .8f) { settingsLine(TINY + 1, it, spacing = .02f) }
            }
        })
        add(t("author_simple", "Simple name", Category.AUTHOR, uses = person, texts = me, corner = 14f) {
            val m = margin(48f); val d = 124f
            around(m, m, m, 226f) {
                put(disc(d + 16f, base), on.centerX(), on.bottom, .5f, .5f); put(avatar(d), on.centerX(), on.bottom, .5f, .5f)
                put(Col(listOf(head(author ?: camera, 26f), Row(listOf(mark(13f, soft), settingsLine(TINY, soft, faces.regular)), 18f)), 22f).fit(pw), on.centerX(), on.bottom + 98f, .5f, 0f)
            }
        })
        add(t("author_inside", "Name in the photo", Category.AUTHOR, uses = person + Control.LETTERS, badge = Badge.NEW, texts = me, corner = 14f) {
            val m = margin(22f)
            around(m, m, m, m) {
                written(on.centerX(), on.top + 36f, .5f, 0f, .8f, .5f) { who(46f, 21f, it) }
                written(on.centerX(), on.bottom - 34f, .5f, 1f, .8f, .5f) { c -> Col(listOf(mark(19f, c), settingsLine(18f, c, spacing = .02f)), 18f) }
            }
        })
        add(t("author_immersive", "Blurred with name", Category.AUTHOR, Ground.BLUR_DARK, person, texts = me, corner = 20f, shadow = .8f) {
            val m = margin(84f)
            around(m, 176f, m, 128f) {
                put(Ends.of(pw, Row(listOf(avatar(72f), pair(txt(author ?: camera, 25f, ink, faces.semi), quiet(dateTime, TINY), 15f)), 22f), mark(20f)), on.centerX(), 98f, .5f, .5f)
                put(Ends.of(pw, line(listOf(camera.takeIf { author != null }, lens), 19f, ink, faces.regular, "   "), settingsLine(19f, ink, faces.regular)), on.centerX(), on.bottom + 62f, .5f, .5f)
            }
        })

        // ---- graduation
        add(t("graduation_script", "Graduation, handwritten", Category.GRADUATION, uses = ALL, badge = Badge.NEW, texts = mapOf(Slot.TITLE to "Tốt nghiệp", Slot.LINE to "Thanh xuân của chúng mình")) {
            val m = margin(38f); val bh = 222f
            around(m, m, m, bh) {
                // The lettering lies on a breath of its own colour.
                if (ground == Ground.WHITE) put(Shape(w, bh) { x, y -> val r = RectF(x, y, x + this@around.w, y + bh); drawRect(r, paint(Color.BLACK) { shader = LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(Color.WHITE, Color.WHITE, tone(.95f, .03f)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) }) }, 0f, on.bottom)
                val left = Col(listOf(head(slot(Slot.LINE), 25f), line(listOf(place, date("dd.MM.yyyy")), TINY + 1, soft, faces.regular, "   "), Row(listOf(mark(13f), quiet(camera, TINY)), 14f)), 20f, Align.START)
                put(Ends.of(pw - 24f, left, Tilted(txt(slot(Slot.TITLE), 118f, if (darkGround) ink else tone(.5f, .12f), faces.script), -4f), maxH = 170f), on.centerX(), on.bottom + (bh - m * .3f) / 2, .5f, .5f)
            }
        })
        add(t("graduation_year", "Graduation year", Category.GRADUATION, Ground.PAPER, ALL, texts = mapOf(Slot.TITLE to "Lễ tốt nghiệp", Slot.LINE to "Hẹn gặp lại nhé"), shadow = .3f) {
            val m = margin(62f)
            around(m, m, m, 236f) {
                val left = Col(listOf(txt(slot(Slot.TITLE), 54f, ink, faces.serif), txt(slot(Slot.LINE), 24f, soft, faces.serifItalic), Row(listOf(mark(12f, soft), settingsLine(15f, soft, faces.regular)), 16f)), 25f, Align.START)
                put(Ends.of(pw, left, txt(info.taken?.year?.toString().takeIf { shows(Field.DATE) }, 190f, if (darkGround) 0x4DFFFFFF else tone(.8f, .06f), faces.serif), maxH = 176f), on.centerX(), on.bottom + 114f, .5f, .5f)
            }
        })
    }

    private val byId = all.associateBy { it.id }
    operator fun get(id: String): FrameTemplate = byId[id] ?: all.first()
    fun of(c: Category) = all.filter { it.category == c }
}
