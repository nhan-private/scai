package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Typefaces of the frames; all of them hold the Vietnamese letters. [semi] and [bold] are cut for headings, [regular] and [medium] for small text. */
internal class Faces(
    val light: Typeface, val regular: Typeface, val medium: Typeface, val semi: Typeface, val bold: Typeface,
    val serif: Typeface, val serifItalic: Typeface, val technical: Typeface, val script: Typeface, val mono: Typeface, val narrow: Typeface,
)

/** Draws the photo itself: the small copy in a preview, the full file when it is saved. */
internal fun interface PhotoPainter { fun draw(c: Canvas, to: RectF, crop: RectF) }

/** The back of a camera; [screen] is where its display lies, in parts of the picture. */
class Back(val picture: Bitmap, val screen: RectF)

/** Pictures of the gear that are on the phone; null where there is none, and the frame does without. */
interface Pictures {
    fun of(gear: Gear): Bitmap?
    fun back(gear: Gear): Back?
    fun own(name: String?): Bitmap?
    object None : Pictures { override fun of(gear: Gear): Bitmap? = null; override fun back(gear: Gear): Back? = null; override fun own(name: String?): Bitmap? = null }
}

/** A finished layout: size, ground and parts at their places; [photo] is where the photo lies. */
internal class Comp(val w: Float, val h: Float, val back: (Canvas.(RectF) -> Unit)?, val items: List<Placed>, val photo: RectF? = null) {
    /** The products in it, which look for their own light before the first drawing; see [before]. */
    var products: List<Lifted> = emptyList()
    /** What there is to do once before this is drawn. */
    var before: () -> Unit = {}
    /** From the units of the design to the pixels of the canvas that it is being drawn on. */
    var space = Matrix()
    /** A place of this frame stays empty because the file does not say which camera took the photo. */
    var nameless = false
}
internal class Placed(val block: Block, val x: Float, val y: Float)

/**
 * What a frame is made from: the photo, its details, the person's changes and the ready-made parts. The photo is 1250 units wide, so a
 * size in a design is a part of its width; only a panorama is wider, because its text would become too large for its height.
 */
internal class Kit(val photo: FramePhoto, val info: PhotoInfo, val style: FrameStyle, val template: FrameTemplate, val faces: Faces, private val pictures: Pictures, private val painter: PhotoPainter, private val locale: Locale, private val moving: () -> Moving? = { null }) {
    val pw: Float; val ph: Float
    init { val u = unit(photo.width, photo.height); pw = photo.width / u; ph = photo.height / u }
    val upright: Boolean get() = ph > pw * 1.05f
    /** How far the whole design was moved to the middle of a sheet with another shape. */
    var moved = PointF()
    /** See [Comp.space]. */
    val space = Matrix()

    // ---- what the person set
    private fun factor(v: Float, low: Float, high: Float) = if (v < .5f) low + (1 - low) * v * 2 else 1 + (high - 1) * (v - .5f) * 2
    val markScale = factor(style.markSize, .5f, 1.9f)
    val deviceScale = factor(style.deviceSize, .55f, 1.55f)
    val textScale = factor(style.textSize, .65f, 1.5f)
    /** A margin of [v] units as designed. */
    fun margin(v: Float) = v * factor(style.margin, 0f, 2.4f)
    /** The height of a bar of [v] units as designed: its margin is the room above and below the text. */
    fun room(v: Float) = v * factor(style.margin, .72f, 1.55f)
    /** The corners of the photo in units and the strength of its shadow: as designed unless the person chose. */
    val corner: Float = style.corner?.let { it * ROUND } ?: template.corner
    val shadow: Float = style.shadow?.let { it * STRONG } ?: template.shadow

    // ---- colours
    val ground: Ground = style.ground ?: template.ground
    val palette: List<Swatch> by lazy { photo.palette }
    private val mean: Int by lazy { photo.palette.maxByOrNull { it.share }?.color ?: Color.GRAY }
    /** Hue and strength of the colour that the photo is remembered by; a photo without colours gives greys. */
    private val key: FloatArray by lazy {
        val best = palette.maxByOrNull { s -> Shade.lab(s.color).let { l -> hypot(l[1], l[2]) * sqrt(s.share.coerceAtLeast(.02f)) } }?.let { Shade.lab(it.color) } ?: floatArrayOf(.5f, 0f, 0f)
        floatArrayOf(atan2(best[2], best[1]), hypot(best[1], best[2]))
    }
    /** A tone in the hue of the photo: [lightness] 0..1; [chroma] is reached only if the photo itself has that much colour. */
    fun tone(lightness: Float, chroma: Float): Int = Shade.tone(lightness, min(chroma, key[1] * 1.15f), key[0])

    val base: Int by lazy {
        when (ground) {
            Ground.WHITE -> Color.WHITE; Ground.PAPER -> 0xFFF7F4EE.toInt(); Ground.GREY -> 0xFFECEDEF.toInt(); Ground.BLACK -> 0xFF0A0A0B.toInt()
            Ground.BLUR_LIGHT -> Shade.mix(mean, Color.WHITE, .6f); Ground.BLUR_DARK -> Shade.mix(mean, Color.BLACK, .45f)
            Ground.GRADIENT -> tone(.9f, .045f); Ground.PHOTO -> (if (template.ground == Ground.PHOTO) template.tone else .86f).let { tone(it, if (it > .89f) .022f else if (it < .4f) .045f else .06f) }; Ground.COLOR -> style.color or (255 shl 24)
        }
    }
    val darkGround: Boolean by lazy { Shade.luminance(base) < .32f }
    private val coloured: Boolean get() = ground == Ground.GRADIENT || ground == Ground.PHOTO
    /** Text on the ground; on a ground in a colour of the photo it is a deep tone of the same hue. */
    val ink: Int by lazy { if (darkGround) Color.WHITE else if (coloured) tone(.3f, .05f) else INK }
    val soft: Int by lazy { if (darkGround) 0xC7FFFFFF.toInt() else if (ground == Ground.WHITE || ground == Ground.GREY || ground == Ground.PAPER) GREY else if (coloured) tone(.47f, .05f) else Shade.mix(base, INK, .66f) }
    val faint: Int by lazy { if (darkGround) 0x4DFFFFFF else 0x2B000000 }

    val back: Canvas.(RectF) -> Unit = { r ->
        when (ground) {
            Ground.BLUR_LIGHT, Ground.BLUR_DARK -> {
                val b = photo.ground; val light = ground == Ground.BLUR_LIGHT
                val f = max(r.width() / b.width, r.height() / b.height) * 1.12f
                save(); clipRect(r)
                val veil = veil(light); val all = RectF(r.centerX() - b.width * f / 2, r.centerY() - b.height * f / 2, r.centerX() + b.width * f / 2, r.centerY() + b.height * f / 2)
                moving()?.ground(this, all) ?: drawBitmap(b, null, all, paint(Color.BLACK) { colorFilter = VIVID })
                drawRect(r, paint(veil)); restore()
            }
            Ground.GRADIENT -> { drawRect(r, paint(Color.BLACK) { shader = gradient(r, *gradientColors, angle = 58f) }); grain(r) }
            else -> drawRect(r, paint(base))
        }
    }
    /** No more of a veil than the letters need: the ground stays the photo, with its own light. */
    private fun veil(light: Boolean): Int {
        val v = photo.brightness(RectF(.15f, .62f, .85f, 1f)).pow(1 / 2.2f)
        return if (light) Shade.alpha(Color.WHITE, ((.86f - v) / (1f - v).coerceAtLeast(.05f)).coerceIn(.2f, .7f)) else Shade.alpha(Color.BLACK, (1f - .47f / v.coerceAtLeast(.05f)).coerceIn(.08f, .55f))
    }
    /** Two colours of the photo itself, brought to one lightness so that they run into each other quietly. */
    private val gradientColors: IntArray by lazy {
        // The colour of the photo and the one that differs most from it, both hardly more than a breath.
        val all = palette.filter { it.share > .02f }.map { Shade.lab(it.color) }; val first = key
        val other = all.maxByOrNull { l -> hypot(l[1] - first[1] * cos(first[0]), l[2] - first[1] * sin(first[0])) }?.let { floatArrayOf(atan2(it[2], it[1]), hypot(it[1], it[2])) } ?: first
        fun soft(light: Float, k: FloatArray) = Shade.tone(light, min(k[1] * .55f, .042f), k[0])
        intArrayOf(soft(.9f, first), soft(.945f, floatArrayOf(first[0], first[1] * .4f)), soft(.915f, other))
    }
    /** A trace of noise: without it a large soft gradient shows steps once it is saved as a JPEG. */
    private fun Canvas.grain(r: RectF) = drawRect(r, paint(Color.BLACK) { shader = BitmapShader(GRAIN, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); alpha = 5 })

    // ---- text
    fun shows(f: Field) = f !in style.hidden
    /** A text of the person. The example place and name of a design are shown only on SCAI's own example pictures: a real photo must not claim them. */
    fun slot(s: Slot): String = style.texts[s] ?: (if (photo.example || s == Slot.TITLE || s == Slot.LINE && Slot.PLACE !in template.texts) template.texts[s] else null) ?: ""

    /** Whether this frame wanted the camera's name, its maker's mark or its picture, and the file does not name its camera. */
    var nameless = false; private set
    private fun <T> T.ofCamera(): T { if (info.cameraName == null) nameless = true; return this }

    val camera: String? get() = if (shows(Field.MODEL)) info.cameraName.ofCamera() else null
    val lens: String? get() = info.lensName?.takeIf { shows(Field.LENS) }
    val focal: String? get() = info.focalText?.takeIf { shows(Field.FOCAL) }
    val aperture: String? get() = info.apertureText?.takeIf { shows(Field.APERTURE) }
    val shutter: String? get() = info.exposureText?.takeIf { shows(Field.SHUTTER) }
    val iso: String? get() = info.isoText?.takeIf { shows(Field.ISO) }
    val author: String? get() = slot(Slot.AUTHOR).ifBlank { null }?.takeIf { shows(Field.AUTHOR) }
    val place: String? get() = slot(Slot.PLACE).ifBlank { null }?.takeIf { shows(Field.PLACE) }
    val coordinates: String? get() = info.coordinates?.takeIf { shows(Field.COORDINATES) }

    fun date(pattern: String = "yyyy.MM.dd"): String? = info.taken?.takeIf { shows(Field.DATE) }?.let { DateTimeFormatter.ofPattern(pattern, locale).format(it) }
    fun time(): String? = info.taken?.takeIf { shows(Field.TIME) }?.let { DateTimeFormatter.ofPattern("HH:mm", Locale.US).format(it) }
    val dateTime: String? get() = listOfNotNull(date(), time()).joinToString("  ").ifEmpty { null }

    /** "f/1.8" or "F1.8"; a cinema lens says "T3.1". */
    fun opening(before: String = "f/"): String? = aperture?.let { (if (info.glass?.stop == "T") "T" else before) + it }
    /** "35mm", "f/1.8", "1/125s", "ISO 100"; only what the file says. */
    val settings: List<String> get() = listOfNotNull(focal, opening(), shutter?.let { if (it.endsWith("″")) it else it + "s" }, iso?.let { "ISO $it" })

    fun txt(text: String?, size: Float, color: Int = ink, face: Typeface = faces.medium, spacing: Float = 0f): Block =
        if (text.isNullOrBlank()) Nothing else Txt(text, size * textScale, color, face, spacing)
    fun line(parts: List<String?>, size: Float, color: Int = ink, face: Typeface = faces.medium, join: String = "  ", spacing: Float = 0f): Block = txt(parts.filterNot { it.isNullOrBlank() }.joinToString(join), size, color, face, spacing)

    // ---- marks
    private val lensLine: LensLine? get() = info.glass?.line ?: if (info.body?.zeissLens == true) LensLine.ZEISS else null
    /** Other makers' cameras do not get Sony's name by themselves. */
    private val foreign: Boolean get() = info.body == null && !info.make.orEmpty().contains("sony", true)
    /** The mark that a frame shows unless the person chose another. */
    fun chosen(own: Mark): Mark = style.mark.let { if (it != Mark.AUTO) it else if (foreign) Mark.NONE.ofCamera() else own }
    /** The mark of the lens in use: G Master, G, ZEISS or the name of another maker; Sony's name for any other lens. */
    val lensOwn: Mark get() = when (lensLine) {
        LensLine.G_MASTER -> Mark.G_MASTER; LensLine.G -> Mark.G; LensLine.ZEISS -> Mark.ZEISS
        LensLine.SIGMA -> Mark.SIGMA; LensLine.TAMRON -> Mark.TAMRON; LensLine.VILTROX -> Mark.VILTROX; LensLine.ARRI -> Mark.ARRI
        else -> Mark.SONY
    }
    /** The name of the lens beside its own mark: where the maker's mark stands, the name does not repeat it. */
    val lensBeside: String? get() = lens?.let { name -> info.glass?.takeIf { info.lensText == null && it.maker != Maker.SONY && chosen(lensOwn) == lensOwn }?.plain ?: name }

    /** The mark, [h] units high as designed for the word mark. */
    fun mark(h: Float, color: Int = ink, own: Mark = Mark.SONY): Block = brand(chosen(own), h * markScale, color)

    fun brand(m: Mark, h: Float, color: Int = ink): Block = when (m) {
        Mark.AUTO, Mark.NONE -> Nothing
        Mark.SONY -> Emblem(Marks.SONY, h, color)
        Mark.ALPHA -> Emblem(Marks.ALPHA, h * 1.7f, color)
        Mark.G_MASTER -> { val b = h * 1.9f; Row(listOf(badge(b, G_ORANGE), Emblem(Marks.MASTER, b * .345f, color)), b * .19f) }
        Mark.G -> badge(h * 1.8f, if (Shade.luminance(color) > .5f) 0xFF3B3D42.toInt() else 0xFF17181A.toInt())
        Mark.ZEISS -> shield(h * 2.5f)
        Mark.CINEMA_LINE -> Txt("Cinema Line", h * 1.5f, color, faces.light, .16f)
        Mark.CINE_ALTA -> Row(listOf(ribbon(h * 2.1f), Emblem(Marks.CINE_WORD, h * 1.02f, color)), h * .62f)
        Mark.SIGMA -> Emblem(Marks.SIGMA, h * 1.1f, color)
        Mark.TAMRON -> Emblem(Marks.TAMRON, h * .92f, color)
        Mark.VILTROX -> Emblem(Marks.VILTROX, h * .95f, color)
        Mark.ARRI -> Emblem(Marks.ARRI, h * 1.25f, color)
        Mark.OWN -> pictures.own(style.ownMark)?.let { Picture(it, h * 1.9f).fit(h * 9, h * 1.9f) } ?: Nothing
    }

    private fun badge(h: Float, color: Int): Block { val f = h / Marks.G_HEIGHT
        return Shape(Marks.G_WIDTH * f, h) { x, y -> save(); translate(x, y); scale(f, f); drawPath(Marks.G_FIELD, paint(color)); drawPath(Marks.G_LETTER, paint(Color.WHITE)); restore() } }

    /** The gold ribbon of the CineAlta cameras. */
    private fun ribbon(h: Float): Block { val f = h / Marks.CINE_HEIGHT
        return Shape(Marks.CINE_WIDTH * f, h) { x, y ->
            save(); translate(x, y); scale(f, f); translate(-Marks.CINE_X, -Marks.CINE_Y)
            // One gold below everything: no gap shows where two turns meet.
            Marks.CINE_RIBBON.forEach { t -> drawPath(t.path, paint(0xFFC9942B.toInt()) { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 1.4f }) }
            Marks.CINE_RIBBON.forEach { t -> drawPath(t.path, paint(Color.WHITE) { shader = LinearGradient(t.from.x, t.from.y, t.to.x, t.to.y, t.colors, t.at, Shader.TileMode.CLAMP) }) }
            restore()
        } }

    fun shield(h: Float): Block { val f = h / Marks.ZEISS_HEIGHT
        return Shape(Marks.ZEISS_WIDTH * f, h) { x, y -> save(); translate(x, y); scale(f, f); drawPath(Marks.ZEISS_FIELD, paint(ZEISS_BLUE)); translate(Marks.ZEISS_X, Marks.ZEISS_Y); scale(Marks.ZEISS_SCALE, Marks.ZEISS_SCALE); drawPath(Marks.ZEISS, paint(Color.WHITE)); restore() } }

    // ---- pictures of the gear
    /** The camera, the lens or both as the maker shows them, not larger than the given room; nothing when there is no picture. */
    fun device(maxW: Float, maxH: Float, designed: Device = Device.BODY): Block {
        val w = maxW * deviceScale; val h = maxH * deviceScale
        return when (style.device ?: designed) {
            Device.NONE -> Nothing
            Device.OWN -> pictures.own(style.ownDevice)?.let { product(it, w, h) } ?: Nothing
            Device.BODY -> info.body.ofCamera()?.let(pictures::of)?.let { product(it, w, h) } ?: Nothing
            Device.LENS -> (info.glass?.let(pictures::of) ?: info.body?.takeIf { it.zeissLens }?.let(pictures::of))?.let { product(it, w, h) } ?: Nothing
            Device.BOTH -> pair(w, h, h * .3f)
        }
    }
    /** Camera and lens beside each other on one line, as they would stand on a table. */
    fun pair(w: Float, h: Float, gap: Float): Block {
        val b = info.body.ofCamera()?.let(pictures::of); val l = info.glass?.let(pictures::of)
        if (b == null || l == null) return (b ?: l)?.let { product(it, w, h) } ?: Nothing
        return Row(listOf(product(b, w, h), product(l, w * .7f, h * 1.02f)), gap, Align.END).fit(w * 1.7f, h * 1.02f)
    }
    /** The products of this frame, which look for their own light on the ground before anything is drawn. */
    val lifted = ArrayList<Lifted>()
    private fun lift(b: Block) = Lifted(b).also { lifted += it }
    private fun product(b: Bitmap, w: Float, h: Float): Lifted = lift(Picture(b, h).fit(w, h))

    /** The back of the camera with this photo on its display; nothing for a camera whose back Sony does not show. */
    fun viewfinder(maxW: Float, maxH: Float): Block {
        val b = info.body.ofCamera()?.let(pictures::back) ?: return Nothing
        val p = Picture(b.picture, maxH * deviceScale).fit(maxW * deviceScale, maxH * deviceScale)
        return lift(Shape(p.w, p.h) { x, y ->
            p.draw(this, x, y)
            val s = RectF(x + b.screen.left * p.w, y + b.screen.top * p.h, x + b.screen.right * p.w, y + b.screen.bottom * p.h)
            // The black field covers the display with its edge; the photo lies in it as large as it goes, like in playback on the camera.
            val e = s.width() * .008f; drawRect(s.left - e, s.top - e, s.right + e, s.bottom + e, paint(0xFF060607.toInt()))
            val f = min(s.width() / pw, s.height() / ph); val w = pw * f; val h = ph * f
            painter.draw(this, RectF(s.centerX() - w / 2, s.centerY() - h / 2, s.centerX() + w / 2, s.centerY() + h / 2), RectF(0f, 0f, 1f, 1f))
        })
    }

    /** The person's portrait, or the first letter of the name on a plain colour. */
    fun avatar(side: Float): Block {
        // The example's portrait belongs to the example's name; beside another name stands its first letter.
        val b = pictures.own(style.avatar) ?: if (photo.example && author == template.texts[Slot.AUTHOR]) photo.portrait else null
        val letter = author?.trim()?.split(' ')?.lastOrNull()?.firstOrNull()?.uppercase() ?: "S"
        return Shape(side, side) { x, y ->
            val r = side / 2
            if (b == null) { drawCircle(x + r, y + r, r, paint(tone(.42f, .08f))); val t = Txt(letter, side * .44f, Color.WHITE, faces.medium); t.draw(this, x + (side - t.w) / 2, y + (side - t.h) / 2) }
            else {
                save(); clipPath(Path().apply { addCircle(x + r, y + r, r, Path.Direction.CW) })
                val f = max(side / b.width, side / b.height); val p = Picture(b, b.height * f)
                p.draw(this, x + r - p.w / 2, y + r - p.h / 2); restore()
            }
        }
    }

    // ---- the photo
    /** The photo, [w] units wide. [crop] is the part that is shown, in parts of the photo. */
    fun photo(w: Float = pw, h: Float = ph, corner: Float = this.corner, shadow: Float = this.shadow, crop: RectF = RectF(0f, 0f, 1f, 1f)): Block {
        val raw = Shape(w, h) { x, y ->
            val r = RectF(x, y, x + w, y + h)
            if (corner > .5f) { save(); clipPath(Path().apply { addRoundRect(r, corner, corner, Path.Direction.CW) }); painter.draw(this, r, crop); restore() } else painter.draw(this, r, crop)
            // A white sky must not run out into a white border.
            if (pale) { val i = .6f; drawRoundRect(RectF(r.left + i, r.top + i, r.right - i, r.bottom - i), corner, corner, paint(0x1F000000) { style = Paint.Style.STROKE; strokeWidth = 1.2f }) }
        }
        if (shadow <= .01f) return raw
        // Two shadows: a wide one that lifts the photo and a narrow one that keeps its edge clear.
        val form = Shape(w, h) { x, y -> drawRoundRect(RectF(x, y, x + w, y + h), corner, corner, paint(Color.BLACK)) }
        val far = Shadowed(form, 52f, 24f, (shadow * .8f).coerceAtMost(.85f), only = true); val near = Shadowed(form, 13f, 5f, (shadow * .4f).coerceAtMost(.5f), only = true)
        // Only where they show: under the photo of a large file they would be most of the work.
        val hidden = corner * .3f + 1.5f
        return Shape(w, h) { x, y ->
            save(); clipOutRect(x + hidden, y + hidden, x + w - hidden, y + h - hidden); far.draw(this, x, y); near.draw(this, x, y); restore()
            raw.draw(this, x, y)
        }
    }
    private val pale: Boolean by lazy { !darkGround && Shade.luminance(base) > .8f && listOf(RectF(0f, 0f, 1f, .04f), RectF(0f, .96f, 1f, 1f), RectF(0f, 0f, .04f, 1f), RectF(.96f, 0f, 1f, 1f)).any { photo.brightness(it) > .72f } }

    /** A crop with the shape [ratio] out of the middle, on whole pixels of the photo. */
    fun middle(ratio: Float): RectF {
        val a = pw / ph
        fun edge(part: Float, pixels: Int) = ((1 - part) / 2 * pixels).roundToInt() / pixels.toFloat()
        return if (a > ratio) edge(ratio / a, photo.width).let { RectF(it, 0f, 1 - it, 1f) } else edge(a / ratio, photo.height).let { RectF(0f, it, 1f, 1 - it) }
    }

    /** Glass that is dark behind white letters or light behind dark ones, how strongly it is tinted, and how sharply the photo shows through it (0 = soft, 1 = nearly sharp). */
    class Pane(val dark: Boolean, val tint: Float, val clear: Float = 0f) {
        val ink: Int get() = if (dark) Color.WHITE else 0xFF16181C.toInt()
        /** For small words beside the main ones: quieter by [a], but less so on clear glass, where the photo is in the way. */
        fun quiet(a: Float): Int = Shade.alpha(ink, a + (1 - a) * clear * .9f)
    }

    /**
     * The glass for an area of the photo: as clear as the letters on it allow. The picture of a video changes, so there it is tinted enough for any.
     * The person can have it milkier, up to a pane that hides the photo, or clearer; on clear glass the letters get a soft edge of their own.
     */
    fun pane(area: RectF): Pane {
        val (low, high) = photo.extremes(area); val g = low.pow(1 / 2.2f)
        val dark = when (style.letters) { Letters.WHITE -> true; Letters.BLACK -> false; Letters.AUTO -> brightness(area) < .42f }
        fun white(from: Float) = (from - g) / (1 - g).coerceAtLeast(.01f)
        val designed = if (moves) .46f else if (dark) needed(high).coerceIn(.16f, .5f) else white(.48f).coerceIn(.3f, .48f)
        val milky = (1 - style.glass * 2).coerceIn(0f, 1f); val clear = (style.glass * 2 - 1).coerceIn(0f, 1f); if (clear <= 0f) return Pane(dark, designed + (.93f - designed) * milky)
        // A photo that is seen sharply disturbs small letters more than a soft one: a trace of tint stays.
        val least = min(designed, if (moves) .34f else if (dark) needed(high, .245f).coerceIn(.06f, .47f) else white(.44f).coerceIn(.08f, .44f))
        return Pane(dark, designed + (least - designed) * clear, clear)
    }

    /**
     * A pane of thick glass over the photo, which lies at [photo]: the picture behind is blurred and slightly enlarged, the rim bends it
     * inwards and catches light at the upper left and the lower right.
     */
    fun glass(inner: Block, w: Float, h: Float, corner: Float, photo: RectF, pane: Pane): Block = Shape(w, h) { x, y ->
        val dark = pane.dark
        // A pane that is drawn larger or smaller has units of its own; the photo behind it stays where it lies.
        val own = Matrix().also { here -> matrix(here); if (!here.invert(here)) here.reset() else here.preConcat(space) }
        val r = RectF(x, y, x + w, y + h); val on = RectF(photo).apply { offset(moved.x, moved.y); own.mapRect(this) }; val photo = this@Kit.photo
        Shadowed(Shape(w, h) { sx, sy -> drawRoundRect(RectF(sx, sy, sx + w, sy + h), corner, corner, paint(Color.BLACK)) }, 30f, 12f, .26f, only = true).let { s ->
            save(); clipOutPath(Path().apply { addRoundRect(RectF(r.left + 1, r.top + 1, r.right - 1, r.bottom - 1), corner, corner, Path.Direction.CW) }); s.draw(this, x, y); restore()
        }
        fun larger(f: Float) = RectF(r.centerX() - (r.centerX() - on.left) * f, r.centerY() - (r.centerY() - on.top) * f, r.centerX() + (on.right - r.centerX()) * f, r.centerY() + (on.bottom - r.centerY()) * f)
        fun behind(b: Bitmap, f: Float, a: Float = 1f) = drawBitmap(b, null, larger(f), paint(Color.BLACK) { colorFilter = VIVID; alpha = (a * 255).roundToInt() })
        // The clearer the glass, the sharper the photo behind it: from a soft copy over a finer one to the photo itself.
        val fine = (pane.clear * 2).coerceAtMost(1f); val sharp = (pane.clear * 2 - 1).coerceAtLeast(0f)
        fun itself(a: Float) { val m = larger(HAZE); if (a < 1f) saveLayerAlpha(r, (a * 255).roundToInt()) else save(); painter.draw(this, r, RectF((r.left - m.left) / m.width(), (r.top - m.top) / m.height(), (r.right - m.left) / m.width(), (r.bottom - m.top) / m.height())); restore() }
        fun shape(i: Float) = Path().apply { addRoundRect(RectF(r.left + i, r.top + i, r.right - i, r.bottom - i), max(1f, corner - i), max(1f, corner - i), Path.Direction.CW) }
        val rim = min(h * .1f, 12f); val live = moving()
        if (live != null) live.glass(this, r, corner, rim, on, pane.clear)
        else {
            save(); clipPath(shape(0f)); drawRect(r, paint(base)); if (fine < 1f) behind(photo.haze, HAZE); if (fine > 0f && sharp < 1f) behind(photo.mist, HAZE, fine); if (sharp > 0f) itself(sharp); restore()
            // The rim: rings that bend the picture more and more towards the edge.
            val rings = 5
            for (i in 0 until rings) { save(); clipPath(shape(rim * i / rings)); clipOutPath(shape(rim * (i + 1) / rings)); behind(photo.mist, RIM + i * RIM_STEP); restore() }
        }
        drawRoundRect(r, corner, corner, paint(Shade.alpha(if (dark) Color.BLACK else Color.WHITE, pane.tint)))
        drawRoundRect(r, corner, corner, paint(Color.WHITE) { shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(if (dark) 0x24FFFFFF else 0x47FFFFFF, 0x00FFFFFF, if (dark) 0x0FFFFFFF else 0x1FFFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
        drawRoundRect(RectF(r.left + .8f, r.top + .8f, r.right - .8f, r.bottom - .8f), corner, corner,
            paint(Color.WHITE) { style = Paint.Style.STROKE; strokeWidth = 1.6f; shader = gradient(r, 0xD9FFFFFF.toInt(), 0x2EFFFFFF, 0x1FFFFFFF, 0x8CFFFFFF.toInt(), angle = 32f) })
        // What stands on clear glass brings its own soft ground: a narrow one that follows the letters and a wide one.
        val edge = if (dark) Color.BLACK else Color.WHITE
        (if (pane.clear <= 0f) inner else Shadowed(Shadowed(inner, 5f, 0f, .9f * pane.clear, edge), 22f, 0f, .8f * pane.clear, edge)).draw(this, x + (w - inner.w) / 2, y + (h - inner.h) / 2)
    }

    /** Light letters on a photo keep a soft dark edge, so that they can be read on water and sky: a wide one and a narrow one. */
    fun onPhoto(b: Block, strength: Float = .42f): Block = if (b.w <= 0) b else Shadowed(Shadowed(b, 4f, 1f, strength * .75f), 18f, 2f, strength)

    /** A video: what stands behind the letters changes. */
    val moves: Boolean get() = photo.movie != null
    /** How bright the photo is behind an area, 0..1. */
    fun brightness(area: RectF): Float = photo.brightness(area)

    /** A shade behind letters: its colour and how much of it covers the photo. */
    class Dusk(val color: Int, val strength: Float)

    /**
     * Letters on the photo that stay readable everywhere: their colour, and the shade that has to be behind them so that white stands out at
     * least 4:1 even from the brightest part. A video gets white letters and always a little shade, because its picture changes.
     */
    fun lettersOn(area: RectF): Pair<Int, Dusk> {
        val (dark, bright) = photo.extremes(area)
        val ink = when (style.letters) { Letters.WHITE -> Color.WHITE; Letters.BLACK -> INK; Letters.AUTO -> if (!moves && dark > .4f) INK else Color.WHITE }
        return ink to if (ink == Color.WHITE) dusk(area, bright) else Dusk(Color.BLACK, 0f)
    }
    /** The shade behind white letters in this area. */
    fun dusk(area: RectF, bright: Float = photo.extremes(area).second): Dusk {
        // A dark tone of the photo's own colour: a blue sky gets deeper, not grey. Of a video only one picture is known, so it stays closer to black.
        val c = Shade.lab(photo.colour(area)); val tone = Shade.tone(.2f, min(.085f, hypot(c[1], c[2]) * if (moves) .5f else 1.2f), atan2(c[2], c[1]))
        fun seen(luminance: Float) = luminance.pow(1 / 2.2f)
        val s = if (bright <= READABLE) 0f else (seen(bright) - seen(READABLE)) / (seen(bright) - seen(Shade.luminance(tone)))
        return Dusk(tone, s.coerceIn(if (moves) .24f else 0f, .62f))
    }
    /** How dark a shade has to be so that white letters stand out 4:1 from a ground of this brightness. */
    private fun needed(bright: Float, readable: Float = READABLE) = if (bright <= readable) 0f else 1 - (readable / bright).pow(1 / 2.2f)

    companion object {
        /** Units of the roundest corner and the strength of the strongest shadow that can be chosen. */
        const val ROUND = 130f; const val STRONG = 1.4f
        const val INK = 0xFF1D1D1F.toInt()
        /** The brightest ground from which white stands out 4:1. */
        private const val READABLE = .2125f
        const val GREY = 0xFF85888F.toInt()
        const val ORANGE = 0xFFF0641E.toInt()
        const val G_ORANGE = 0xFFCC4900.toInt()
        const val ZEISS_BLUE = 0xFF004098.toInt()
        const val T_RED = 0xFFD5202C.toInt()

        /** How much larger the picture is seen through glass, and how the rim makes it smaller: at the very edge, and from ring to ring. */
        const val HAZE = 1.05f; const val RIM = .7f; const val RIM_STEP = .06f

        /** Pixels of the photo per unit of a design. */
        fun unit(width: Int, height: Int): Float = min(width.toFloat(), height * 1.6f) / 1250f

        /** The colours of a blurred ground: blur makes them duller. */
        const val VIVIDNESS = 1.22f
        private val VIVID = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(VIVIDNESS) })
        private val GRAIN: Bitmap by lazy { val n = 128; val r = kotlin.random.Random(7); Raster.bitmap(IntArray(n * n) { r.nextInt(256).let { v -> (255 shl 24) or (v shl 16) or (v shl 8) or v } }, n, n) }
    }
}
