package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Typefaces of the frames; all of them hold the Vietnamese letters. */
internal class Faces(val regular: Typeface, val medium: Typeface, val bold: Typeface, val serif: Typeface, val serifItalic: Typeface, val technical: Typeface, val script: Typeface, val mono: Typeface, val narrow: Typeface)

/** Draws the photo itself: the small copy in a preview, the full file when it is saved. */
internal fun interface PhotoPainter { fun draw(c: Canvas, to: RectF, crop: RectF) }

/** Pictures of the gear that are on the phone; null where there is none, and the frame draws a stand-in. */
interface Pictures {
    fun of(gear: Gear): Bitmap?
    fun own(name: String?): Bitmap?
    object None : Pictures { override fun of(gear: Gear): Bitmap? = null; override fun own(name: String?): Bitmap? = null }
}

/** A finished layout: size, ground and parts at their places. */
internal class Comp(val w: Float, val h: Float, val back: (Canvas.(RectF) -> Unit)?, val items: List<Placed>)
internal class Placed(val block: Block, val x: Float, val y: Float)

/**
 * What a frame is made from: the photo, its details, the person's changes and the ready-made parts. The photo is 1000 units wide or
 * 833 units high, whichever makes it larger, so text of a given size stays readable in every shape of photo.
 */
internal class Kit(val photo: FramePhoto, val info: PhotoInfo, val style: FrameStyle, val template: FrameTemplate, val faces: Faces, private val pictures: Pictures, private val painter: PhotoPainter, private val locale: Locale) {
    val pw: Float; val ph: Float
    init {
        val u = min(photo.width.toFloat(), photo.height * 1.2f)
        pw = photo.width / u * 1000; ph = photo.height / u * 1000
    }

    // ---- what the person set
    private fun factor(v: Float, low: Float, high: Float) = if (v < .5f) low + (1 - low) * v * 2 else 1 + (high - 1) * (v - .5f) * 2
    val markScale = factor(style.markSize, .5f, 1.9f)
    val deviceScale = factor(style.deviceSize, .55f, 1.55f)
    val textScale = factor(style.textSize, .65f, 1.5f)
    /** A margin of [v] units as designed. */
    fun margin(v: Float) = v * factor(style.margin, 0f, 2.4f)
    /** Corners of the photo: [designed] units unless the person chose. */
    fun corner(designed: Float) = style.corner?.let { it * 110f } ?: designed

    // ---- colours
    val ground: Ground = style.ground ?: template.ground
    val palette: List<Swatch> by lazy { photo.palette }
    private val mean: Int by lazy { photo.palette.maxByOrNull { it.share }?.color ?: Color.GRAY }
    val base: Int by lazy {
        when (ground) {
            Ground.WHITE -> Color.WHITE; Ground.PAPER -> 0xFFF6F2EA.toInt(); Ground.GREY -> 0xFFE7E8EA.toInt(); Ground.BLACK -> 0xFF0B0B0D.toInt()
            Ground.BLUR_LIGHT -> Shade.mix(mean, Color.WHITE, .62f); Ground.BLUR_DARK -> Shade.mix(mean, Color.BLACK, .55f)
            Ground.GRADIENT, Ground.PHOTO -> deep; Ground.COLOR -> style.color or (255 shl 24)
        }
    }
    /** A strong colour of the photo, toned so that text can stand on it. */
    val deep: Int by lazy {
        val pick = palette.maxByOrNull { s -> Shade.lab(s.color).let { l -> kotlin.math.hypot(l[1], l[2]) * 3 + kotlin.math.sqrt(s.share) - kotlin.math.abs(l[0] - .5f) } }?.color ?: mean
        val l = Shade.luminance(pick)
        if (l > .55f) Shade.mix(pick, Color.WHITE, .35f) else if (l > .16f) Shade.mix(pick, Color.BLACK, .42f) else pick
    }
    val darkGround: Boolean by lazy { Shade.luminance(base) < .32f }
    /** Text on the ground. */
    val ink: Int by lazy { if (darkGround) Color.WHITE else 0xFF141518.toInt() }
    val soft: Int by lazy { if (darkGround) 0xFFC9CCD2.toInt() else 0xFF6B6F77.toInt() }
    val faint: Int by lazy { if (darkGround) 0x55FFFFFF else 0x33000000 }

    val back: Canvas.(RectF) -> Unit = { r ->
        when (ground) {
            Ground.BLUR_LIGHT, Ground.BLUR_DARK -> {
                val b = photo.ground
                val f = max(r.width() / b.width, r.height() / b.height) * 1.08f
                save(); clipRect(r); drawBitmap(b, null, RectF(r.centerX() - b.width * f / 2, r.centerY() - b.height * f / 2, r.centerX() + b.width * f / 2, r.centerY() + b.height * f / 2), paint(Color.BLACK)); restore()
                drawRect(r, paint(if (ground == Ground.BLUR_LIGHT) 0x8CFFFFFF.toInt() else 0x80000000.toInt()))
            }
            Ground.GRADIENT -> drawRect(r, paint(Color.BLACK) { shader = gradient(r, *gradientColors, angle = 58f) })
            else -> drawRect(r, paint(base))
        }
    }
    private val gradientColors: IntArray by lazy {
        val c = palette.sortedByDescending { it.share }.take(3).map { s -> if (darkGround) Shade.mix(s.color, Color.BLACK, .38f) else Shade.mix(s.color, Color.WHITE, .3f) }
        if (c.size > 1) c.sortedBy { Shade.luminance(it) }.toIntArray() else intArrayOf(base, base)
    }

    // ---- text
    fun shows(f: Field) = f !in style.hidden
    /** A text of the person. The example place and name of a design are shown only on SCAI's own example pictures: a real photo must not claim them. */
    fun slot(s: Slot): String = style.texts[s] ?: (if (photo.example || s == Slot.TITLE || s == Slot.LINE && Slot.PLACE !in template.texts) template.texts[s] else null) ?: ""

    val camera: String? get() = info.cameraName?.takeIf { shows(Field.MODEL) }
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
    val dateTime: String? get() = listOfNotNull(date(), time()).joinToString(" ").ifEmpty { null }

    /** "35mm  f/1.8  1/125s  ISO100"; only what the file says. */
    val settings: List<String> get() = listOfNotNull(focal, aperture?.let { "f/$it" }, shutter?.let { if (it.endsWith("″")) it else it + "s" }, iso?.let { "ISO$it" })

    fun txt(text: String?, size: Float, color: Int = ink, face: Typeface = faces.medium, spacing: Float = 0f, line: Float = 1.28f): Block =
        if (text.isNullOrBlank()) Nothing else Txt(text, legible(size) * textScale, color, face, spacing, line)

    /** Small lines are drawn a little larger than they are written down in the designs: people look at the pictures on a phone. */
    private fun legible(size: Float) = size + max(0f, 30f - size) * .3f

    fun line(parts: List<String?>, size: Float, color: Int = ink, face: Typeface = faces.medium, join: String = "  "): Block = txt(parts.filterNot { it.isNullOrBlank() }.joinToString(join), size, color, face)

    // ---- marks
    private fun auto(aboutLens: Boolean): Mark = if (!aboutLens) Mark.SONY else when (info.glass?.line ?: if (info.body?.zeissLens == true) LensLine.ZEISS else null) {
        LensLine.G_MASTER -> Mark.G_MASTER; LensLine.G -> Mark.G; LensLine.ZEISS -> Mark.ZEISS; else -> Mark.SONY
    }

    /** The mark, [h] units high as designed for the word mark. [aboutLens]: the frame shows the lens, so its own mark fits better. */
    fun mark(h: Float, color: Int = ink, aboutLens: Boolean = false): Block {
        // Other makers' cameras do not get Sony's name by themselves.
        val m = style.mark.let { if (it == Mark.AUTO) (if (info.body == null && !info.make.orEmpty().contains("sony", true)) Mark.NONE else auto(aboutLens)) else it }
        return brand(m, h * markScale, color)
    }

    fun brand(m: Mark, h: Float, color: Int = ink): Block = when (m) {
        Mark.AUTO, Mark.NONE -> Nothing
        Mark.SONY -> Emblem(SONY, h, color)
        Mark.ALPHA -> Txt("α", h * 2.1f, ALPHA_ORANGE, faces.bold, line = .8f)
        Mark.G_MASTER -> Row(listOf(gBadge(h * 1.5f, G_ORANGE), Txt("MASTER", h * 1.02f, color, faces.medium, .14f)), h * .42f)
        Mark.G -> gBadge(h * 1.5f, if (Shade.luminance(color) > .5f) 0xFF3A3D43.toInt() else 0xFF1C1D20.toInt())
        Mark.ZEISS -> zeissBadge(h * 2f)
        Mark.CINEMA_LINE -> Txt("CINEMA LINE", h * 1.05f, color, faces.medium, .22f)
        Mark.OWN -> pictures.own(style.ownMark)?.let { Picture(it, h * 1.9f).fit(h * 9, h * 1.9f) } ?: Nothing
    }

    private fun gBadge(side: Float, color: Int): Block = Boxed(Txt("G", side * .82f, Color.WHITE, faces.bold, line = 1f), side, side).let { g -> Shape(side, side) { x, y -> drawRoundRect(RectF(x, y, x + side, y + side), side * .12f, side * .12f, paint(color)); g.draw(this, x, y) } }

    private fun zeissBadge(side: Float): Block {
        val word = Txt("ZEISS", side * .3f, Color.WHITE, faces.bold, .02f, 1f).fit(side * .84f)
        return Shape(side, side) { x, y ->
            // A blue field with a curved lower edge, like the front of a lens.
            val p = Path().apply { moveTo(x, y); lineTo(x + side, y); lineTo(x + side, y + side * .82f); quadTo(x + side / 2, y + side * 1.14f, x, y + side * .82f); close() }
            drawPath(p, paint(ZEISS_BLUE)); word.draw(this, x + (side - word.w) / 2, y + (side * .94f - word.h) / 2)
        }
    }

    // ---- pictures of the gear
    /** The camera, the lens or both, not larger than the given room. */
    fun device(maxW: Float, maxH: Float, designed: Device = Device.BODY, shadow: Boolean = true): Block {
        val w = maxW * deviceScale; val h = maxH * deviceScale
        fun soft(b: Block) = if (!shadow || b === Nothing) b else Shadowed(b, h * .06f, h * .035f, if (darkGround) .5f else .3f)
        return when (style.device ?: designed) {
            Device.NONE -> Nothing
            Device.OWN -> pictures.own(style.ownDevice)?.let { soft(Picture(it, h).fit(w, h)) } ?: Nothing
            Device.BODY -> body(h)?.let { soft(it.fit(w, h)) } ?: Nothing
            Device.LENS -> lens(h)?.let { soft(it.fit(w, h)) } ?: body(h)?.let { soft(it.fit(w, h)) } ?: Nothing
            Device.BOTH -> {
                val b = body(h); val l = lens(h * .66f)
                if (b == null || l == null) (b ?: l)?.let { soft(it.fit(w, h)) } ?: Nothing
                else { val sb = soft(b.fit(w * .8f, h)); val sl = soft(l.fit(w * .5f, h * .66f)); val overlap = sl.w * .24f
                    Shape(sb.w + sl.w - overlap, sb.h) { x, y -> sb.draw(this, x, y); sl.draw(this, x + sb.w - overlap, y + sb.h - sl.h) }.fit(w, h) }
            }
        }
    }

    fun body(h: Float): Block? = info.body?.let { b -> pictures.of(b)?.let { Picture(it, h) } ?: DrawnGear.body(b, h, faces) } ?: if (info.model != null) DrawnGear.body(null, h, faces) else null
    fun lens(h: Float): Block? = info.glass?.let { l -> pictures.of(l)?.let { Picture(it, h) } ?: DrawnGear.lens(l, h, faces) } ?: if (info.lens != null) DrawnGear.lens(null, h, faces) else null

    fun avatar(side: Float): Block {
        val b = pictures.own(style.avatar)
        val letter = author?.trim()?.split(' ')?.lastOrNull()?.firstOrNull()?.uppercase() ?: "S"
        return Shape(side, side) { x, y ->
            val r = side / 2
            if (b == null) {
                drawCircle(x + r, y + r, r, paint(Color.BLACK) { shader = gradient(RectF(x, y, x + side, y + side), Shade.mix(deep, Color.WHITE, .25f), Shade.mix(deep, Color.BLACK, .2f)) })
                val t = Txt(letter, side * .5f, Color.WHITE, faces.bold, line = 1f); t.draw(this, x + (side - t.w) / 2, y + (side - t.h) / 2)
            } else {
                save(); clipPath(Path().apply { addCircle(x + r, y + r, r, Path.Direction.CW) })
                val f = max(side / b.width, side / b.height); val w = b.width * f; val h = b.height * f
                drawBitmap(b, null, RectF(x + r - w / 2, y + r - h / 2, x + r + w / 2, y + r + h / 2), paint(Color.BLACK)); restore()
            }
        }
    }

    // ---- the photo
    /** The photo, [w] units wide. [crop] is the part that is shown, in parts of the photo. */
    fun photo(w: Float = pw, h: Float = ph, corner: Float = corner(0f), shadow: Float = 0f, crop: RectF = RectF(0f, 0f, 1f, 1f)): Block {
        val raw = Shape(w, h) { x, y ->
            val r = RectF(x, y, x + w, y + h)
            if (corner > .5f) { save(); clipPath(Path().apply { addRoundRect(r, corner, corner, Path.Direction.CW) }); painter.draw(this, r, crop); restore() } else painter.draw(this, r, crop)
        }
        val strength = shadow * factor(style.shadow, 0f, 1.7f)
        if (strength <= .01f) return raw
        // The shadow needs only the outline, not a second drawing of the photo.
        val form = Shape(w, h) { x, y -> drawRoundRect(RectF(x, y, x + w, y + h), corner, corner, paint(Color.BLACK)) }
        val under = Shadowed(form, 34f, 16f, strength.coerceAtMost(.85f))
        return Shape(w, h) { x, y -> under.draw(this, x, y); raw.draw(this, x, y) }
    }

    /** A crop with the shape [ratio] out of the middle. */
    fun middle(ratio: Float): RectF { val a = pw / ph; return if (a > ratio) RectF(.5f - ratio / a / 2, 0f, .5f + ratio / a / 2, 1f) else RectF(0f, .5f - a / ratio / 2, 1f, .5f + a / ratio / 2) }

    /**
     * A pane of thick glass over the photo, which lies at [on]: the picture behind is blurred and slightly enlarged, the rim bends it
     * inwards and catches light at the upper left and the lower right.
     */
    fun glass(inner: Block, w: Float, h: Float, corner: Float, on: RectF, dark: Boolean = false, tint: Float = if (dark) .2f else .26f): Block = Shape(w, h) { x, y ->
        val r = RectF(x, y, x + w, y + h)
        Shadowed(Shape(w, h) { sx, sy -> drawRoundRect(RectF(sx, sy, sx + w, sy + h), corner, corner, paint(Color.BLACK)) }, 22f, 9f, .3f).let { s ->
            save(); clipOutPath(Path().apply { addRoundRect(RectF(r.left + 1, r.top + 1, r.right - 1, r.bottom - 1), corner, corner, Path.Direction.CW) }); s.draw(this, x, y); restore()
        }
        fun behind(b: Bitmap, f: Float) { val m = RectF(r.centerX() - (r.centerX() - on.left) * f, r.centerY() - (r.centerY() - on.top) * f, r.centerX() + (on.right - r.centerX()) * f, r.centerY() + (on.bottom - r.centerY()) * f); drawBitmap(b, null, m, paint(Color.BLACK)) }
        fun shape(i: Float) = Path().apply { addRoundRect(RectF(r.left + i, r.top + i, r.right - i, r.bottom - i), max(1f, corner - i), max(1f, corner - i), Path.Direction.CW) }
        save(); clipPath(shape(0f)); drawRect(r, paint(base)); behind(photo.haze, 1.05f); restore()
        // The rim: three rings, each bending the picture a little more than the one inside it.
        val rim = min(h * .13f, 15f)
        for (i in 0..2) { save(); clipPath(shape(rim * i / 3)); clipOutPath(shape(rim * (i + 1) / 3)); behind(photo.mist, .72f + i * .1f); restore() }
        drawRoundRect(r, corner, corner, paint(if (dark) Shade.alpha(Color.BLACK, tint) else Shade.alpha(Color.WHITE, tint)))
        drawRoundRect(r, corner, corner, paint(Color.WHITE) { shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(if (dark) 0x26FFFFFF else 0x4DFFFFFF, 0x00FFFFFF, if (dark) 0x14FFFFFF else 0x26FFFFFF), floatArrayOf(0f, .45f, 1f), android.graphics.Shader.TileMode.CLAMP) })
        drawRoundRect(RectF(r.left + 1.1f, r.top + 1.1f, r.right - 1.1f, r.bottom - 1.1f), corner, corner,
            paint(Color.WHITE) { style = Paint.Style.STROKE; strokeWidth = 2.2f; shader = gradient(r, 0xE6FFFFFF.toInt(), 0x33FFFFFF, 0x26FFFFFF, 0x99FFFFFF.toInt(), angle = 32f) })
        inner.draw(this, x + (w - inner.w) / 2, y + (h - inner.h) / 2)
    }

    /** Light letters on a photo keep a soft dark edge, so that they can be read on snow and sky. */
    fun onPhoto(b: Block, strength: Float = .55f): Block = if (b.w <= 0) b else Shadowed(b, 13f, 2f, strength)

    /** How bright the photo is behind an area, 0..1. */
    fun brightness(area: RectF): Float = photo.brightness(area)

    companion object {
        const val ALPHA_ORANGE = 0xFFF0641E.toInt()
        const val G_ORANGE = 0xFFD9480F.toInt()
        const val ZEISS_BLUE = 0xFF1A3E9C.toInt()
        const val T_RED = 0xFFD5202C.toInt()

        /** Sony's word mark, from simple-icons 16.41.0 (CC0-1.0). The mark itself belongs to Sony; docs/PHOTO_FRAMES.md says how frames use it. */
        val SONY: Path by lazy { PathParser.createPathFromPathData(SONY_PATH) }
        private const val SONY_PATH = "M8.5505 9.8881c.921 0 1.6574.2303 2.2209.7423.3848.3485.5999.8454.5939 1.3665a1.9081 1.9081 0 0 1-.5939 1.3726c-.5272.4848-1.3483.7423-2.221.7423-.8725 0-1.6785-.2575-2.2148-.7423-.3908-.3485-.609-.8484-.603-1.3726 0-.518.2182-1.015.603-1.3665.5-.4545 1.3847-.7423 2.2149-.7423zm.003 3.6692c.4606 0 .8878-.1606 1.1878-.4575.2999-.2999.4332-.6605.4332-1.1029 0-.4242-.1484-.821-.4333-1.1029-.2938-.2908-.7332-.4545-1.1877-.4545s-.8938.1637-1.1907.4545c-.2848.2818-.4333.6787-.4333 1.103-.006.409.1485.806.4333 1.1029.2969.2939.7332.4575 1.1907.4575zm-4.8418-1.9665c.1605.0424.315.094.4666.1636a1.352 1.352 0 0 1 .3787.2576c.197.206.309.4817.306.7665a.9643.9643 0 0 1-.3787.7788 2.0662 2.0662 0 0 1-.709.3485 3.7231 3.7231 0 0 1-1.1938.1697c-.352 0-.5467-.0406-.8138-.0962l-.077-.016c-.294-.0666-.5817-.1575-.8575-.2787a.0695.0695 0 0 0-.0424-.0121c-.0454 0-.0818.0394-.0818.0848v.203H.1212v-1.4786h.5242a.7559.7559 0 0 0 .1363.418c.2121.2607.4394.3607.6575.4395.3666.1212.7514.1848 1.1362.1969.5526 0 .8756-.134.9455-.163l.009-.0037.0062-.0023c.0616-.0226.3119-.1143.3119-.3916 0-.2743-.2338-.334-.387-.373l-.022-.0058c-.1708-.046-.562-.0872-.9897-.1323l-.1526-.016c-.4848-.0515-.9696-.1273-1.1968-.1758-.4977-.1097-.6942-.2917-.816-.4045l-.0082-.0076A1.0192 1.0192 0 0 1 0 11.1608c0-.497.3394-.797.7575-.9817.4454-.2.9756-.288 1.4392-.288.8211.0031 1.4877.2697 1.727.394.097.0515.1455-.0121.1455-.0606v-.1484h.5272v1.2876h-.4727a.9056.9056 0 0 0-.2939-.4909 1.289 1.289 0 0 0-.297-.1787c-.3968-.1667-.821-.2515-1.2513-.2455-.4423 0-.8665.085-1.0786.2153-.1333.0818-.2.1848-.2.306 0 .1727.1454.2424.2182.2636.1967.0597.6328.103.972.1369.0736.0073.1426.0142.2036.0206.3272.0334 1.012.1243 1.315.2zm18.1673-.9966v-.4787H24v.4696h-.4757c-.1727 0-.2424.0334-.3727.1788l-1.4271 1.63a.098.098 0 0 0-.0182.0698v.7423a1.106 1.106 0 0 0 .0121.103.1496.1496 0 0 0 .1.0909.9368.9368 0 0 0 .1303.009h.4848v.4698h-2.5724v-.4697h.4606a.9343.9343 0 0 0 .1302-.0091.1627.1627 0 0 0 .1031-.091.5626.5626 0 0 0 .009-.1v-.7422c0-.0242 0-.0242-.0333-.0636a606.7592 606.7592 0 0 0-1.4119-1.6028c-.0758-.0788-.2061-.2061-.406-.2061h-.4576v-.4696h2.5876v.4696h-.3121c-.0697 0-.1182.0697-.0576.1455 0 0 .8696 1.0392.8787 1.0513.0091.0122.0152.0122.0273.003.0121-.009.8938-1.0453.8999-1.0543a.0912.0912 0 0 0-.0182-.1273.1095.1095 0 0 0-.0606-.0182zm-6.284-.0031h.4848c.2212 0 .2606.0848.2636.2909l.0273 1.5664-2.5815-2.324H11.944v.4697h.412c.297 0 .3182.1636.3182.309v2.2138c.0004.1285.0009.295-.1818.295h-.506v.4667h2.1634v-.4697h-.5273c-.212 0-.2211-.097-.2242-.303v-1.8816l2.9724 2.6511h.7575l-.0394-2.9966c.003-.218.0182-.2908.2424-.2908h.4726v-.4697H15.595Z"
    }
}
