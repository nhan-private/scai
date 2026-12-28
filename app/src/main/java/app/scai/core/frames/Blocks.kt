package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Parts of a frame. A part knows its size and draws itself at a place; rows and columns put parts together. Sizes count in units of the
 * frame (see [Kit]), never in pixels, so that the small picture in the gallery and the saved file come out of the same drawing.
 */
internal abstract class Block(val w: Float, val h: Float) { abstract fun draw(c: Canvas, x: Float, y: Float) }

internal object Nothing : Block(0f, 0f) { override fun draw(c: Canvas, x: Float, y: Float) {} }
/** A line between two parts; a row or column leaves it out when there is nothing on one of its sides. */
internal class Divider(private val line: Block) : Block(line.w, line.h) { override fun draw(c: Canvas, x: Float, y: Float) = line.draw(c, x, y) }

internal fun visible(items: List<Block>, shown: (Block) -> Boolean): List<Block> {
    val out = ArrayList<Block>()
    items.filter(shown).forEach { b -> if (b is Divider || b is Gap) { if (out.isNotEmpty() && out.last() !is Divider) out += b } else out += b }
    while (out.isNotEmpty() && (out.last() is Divider || out.last() is Gap)) out.removeAt(out.lastIndex)
    return out
}

internal class Gap(w: Float, h: Float = 0f) : Block(w, h) { override fun draw(c: Canvas, x: Float, y: Float) {} }

internal fun paint(color: Int, f: Paint.() -> Unit = {}) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply { this.color = color; f() }

/**
 * One line of text. Its box is exactly as high as the capitals and as wide as the ink, so that letters line up with the edge of a photo
 * and distances in a design are distances between what the eye sees. Accents and descenders stand out of the box.
 */
internal class Txt(val text: String, val size: Float, color: Int, face: Typeface, spacing: Float = 0f) : Block(ink(text, size, face, spacing).width(), capHeight(face) * size) {
    private val p = pen(size, face, spacing).apply { this.color = color }
    private val left = ink(text, size, face, spacing).left + (if (spacing != 0f) edge * spacing * size else 0f)
    override fun draw(c: Canvas, x: Float, y: Float) { c.drawText(text, x - left, y + h, p) }

    companion object {
        private fun pen(size: Float, face: Typeface, spacing: Float) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; typeface = face; letterSpacing = spacing }
        private const val FINE = 200f
        /**
         * Android 15 no longer draws the half of the letter spacing that stood before the first letter, yet the bounds still count it. How far the
         * drawn letter lies from its bounds, in letter spacings, is therefore looked at once: 0 up to Android 14, −0.5 on Android 15.
         */
        private val edge: Float by lazy {
            val p = pen(40f, Typeface.DEFAULT, 1f); val r = android.graphics.Rect(); p.getTextBounds("H", 0, 1, r)
            val b = Bitmap.createBitmap(160, 60, Bitmap.Config.ARGB_8888); Canvas(b).drawText("H", 60f, 50f, p)
            val drawn = (0 until b.width).firstOrNull { x -> (0 until b.height).any { y -> Color.alpha(b.getPixel(x, y)) > 127 } }?.minus(60) ?: r.left
            b.recycle(); if (r.left - drawn > 10) -.5f else 0f
        }
        /** From the first to the last ink of the line, measured large because bounds come in whole pixels. */
        private fun ink(t: String, size: Float, face: Typeface, spacing: Float): RectF {
            if (t.isBlank()) return RectF()
            val r = android.graphics.Rect(); pen(FINE, face, spacing).getTextBounds(t, 0, t.length, r)
            return RectF(r.left / FINE * size, 0f, r.right / FINE * size, 0f)
        }
        private val caps = java.util.concurrent.ConcurrentHashMap<Typeface, Float>()
        internal fun capHeight(face: Typeface): Float = caps.getOrPut(face) { val r = android.graphics.Rect(); pen(FINE, face, 0f).getTextBounds("H", 0, 1, r); if (r.height() > 0) r.height() / FINE else .72f }
    }
}

internal class Shape(w: Float, h: Float, private val f: Canvas.(x: Float, y: Float) -> Unit) : Block(w, h) { override fun draw(c: Canvas, x: Float, y: Float) = c.f(x, y) }

/** A picture of a product or a logo. It is brought to the exact number of pixels first, so that it is as sharp in a small preview as in the file. */
internal class Picture(private val b: Bitmap, h: Float) : Block(h * b.width / b.height, h) {
    override fun draw(c: Canvas, x: Float, y: Float) {
        val v = FloatArray(9).also { @Suppress("DEPRECATION") c.matrix.getValues(it) }
        val sx = v[Matrix.MSCALE_X]; val sy = v[Matrix.MSCALE_Y]; val pw = (w * sx).roundToInt(); val ph = (h * sy).roundToInt()
        if (v[Matrix.MSKEW_X] != 0f || v[Matrix.MSKEW_Y] != 0f || pw < 2 || ph < 2) { c.drawBitmap(b, null, RectF(x, y, x + w, y + h), paint(Color.BLACK)); return }
        val p = Raster.sized(b, pw, ph)
        c.save(); c.setMatrix(null)
        c.drawBitmap(p, (x * sx + v[Matrix.MTRANS_X]).roundToInt().toFloat(), (y * sy + v[Matrix.MTRANS_Y]).roundToInt().toFloat(), null); c.restore()
    }
}

/** A drawing made of one shape, such as a word mark. */
internal class Emblem(private val path: Path, h: Float, private val color: Int) : Block(bounds(path).let { h * it.width() / it.height() }, h) {
    private val b = bounds(path)
    override fun draw(c: Canvas, x: Float, y: Float) {
        c.save(); c.translate(x, y); c.scale(h / b.height(), h / b.height()); c.translate(-b.left, -b.top)
        c.drawPath(path, paint(color)); c.restore()
    }
    private companion object { fun bounds(p: Path) = RectF().also { @Suppress("DEPRECATION") p.computeBounds(it, true) } }
}

internal enum class Align { START, CENTER, END }

internal class Row private constructor(private val shown: List<Block>, private val space: Float, private val align: Align, @Suppress("UNUSED_PARAMETER") ready: Unit) : Block(width(shown, space), shown.maxOfOrNull { it.h } ?: 0f) {
    constructor(items: List<Block>, gap: Float, align: Align = Align.CENTER) : this(visible(items) { it.w > 0 }, gap, align, Unit)
    override fun draw(c: Canvas, x: Float, y: Float) {
        var at = x
        shown.forEach { b -> b.draw(c, at, y + when (align) { Align.START -> 0f; Align.CENTER -> (h - b.h) / 2; Align.END -> h - b.h }); at += b.w + space }
    }
    private companion object { fun width(s: List<Block>, gap: Float) = s.sumOf { it.w.toDouble() }.toFloat() + gap * max(0, s.size - 1) }
}

internal class Col private constructor(private val shown: List<Block>, private val space: Float, private val align: Align, @Suppress("UNUSED_PARAMETER") ready: Unit) : Block(shown.maxOfOrNull { it.w } ?: 0f, height(shown, space)) {
    constructor(items: List<Block>, gap: Float, align: Align = Align.CENTER) : this(visible(items) { it.h > 0 && (it.w > 0 || it is Gap) }, gap, align, Unit)
    override fun draw(c: Canvas, x: Float, y: Float) {
        var at = y
        shown.forEach { b -> b.draw(c, x + when (align) { Align.START -> 0f; Align.CENTER -> (w - b.w) / 2; Align.END -> w - b.w }, at); at += b.h + space }
    }
    private companion object { fun height(s: List<Block>, gap: Float) = s.sumOf { it.h.toDouble() }.toFloat() + gap * max(0, s.size - 1) }
}

/** Two parts at the ends of a line that is [w] units wide. If they do not fit beside each other, both get smaller. */
internal class Ends private constructor(w: Float, private val a: Block, private val b: Block) : Block(w, max(a.h, b.h)) {
    override fun draw(c: Canvas, x: Float, y: Float) { a.draw(c, x, y + (h - a.h) / 2); b.draw(c, x + w - b.w, y + (h - b.h) / 2) }
    companion object {
        fun of(w: Float, left: Block, right: Block, gap: Float = 56f, maxH: Float = Float.MAX_VALUE): Block {
            val f = min(1f, (w - if (left.w > 0 && right.w > 0) gap else 0f) / max(1f, left.w + right.w))
            return Ends(w, left.fit(left.w * f, maxH), right.fit(right.w * f, maxH))
        }
    }
}

/** [inner] with space around it, on a ground of its own when [back] draws one. */
internal class Pad(private val inner: Block, private val l: Float, private val t: Float = l, r: Float = l, b: Float = t, private val back: (Canvas.(RectF) -> Unit)? = null) : Block(inner.w + l + r, inner.h + t + b) {
    override fun draw(c: Canvas, x: Float, y: Float) { back?.invoke(c, RectF(x, y, x + w, y + h)); inner.draw(c, x + l, y + t) }
}

/** [inner] in a box of a given size. */
internal class Boxed(private val inner: Block, w: Float, h: Float, private val ax: Align = Align.CENTER, private val ay: Align = Align.CENTER) : Block(w, h) {
    override fun draw(c: Canvas, x: Float, y: Float) {
        fun at(a: Align, room: Float) = when (a) { Align.START -> 0f; Align.CENTER -> room / 2; Align.END -> room }
        inner.draw(c, x + at(ax, w - inner.w), y + at(ay, h - inner.h))
    }
}

private class Scaled(private val inner: Block, private val f: Float) : Block(inner.w * f, inner.h * f) {
    override fun draw(c: Canvas, x: Float, y: Float) { c.save(); c.translate(x, y); c.scale(f, f); inner.draw(c, 0f, 0f); c.restore() }
}

/** Long names never run out of the frame: a part that is too large is drawn smaller, never cut. */
internal fun Block.fit(maxW: Float, maxH: Float = Float.MAX_VALUE): Block = min(if (w > 0) maxW / w else 1f, if (h > 0) maxH / h else 1f).let { if (it >= 1f) this else Scaled(this, max(it, .01f)) }
internal fun Block.scaled(f: Float): Block = if (f == 1f || w <= 0) this else Scaled(this, f)

/** [inner] turned by a quarter, reading from top to bottom. */
internal class Turned(private val inner: Block) : Block(inner.h, inner.w) {
    override fun draw(c: Canvas, x: Float, y: Float) { c.save(); c.translate(x + w, y); c.rotate(90f); inner.draw(c, 0f, 0f); c.restore() }
}

internal class Tilted(private val inner: Block, private val degrees: Float) : Block(inner.w, inner.h) {
    override fun draw(c: Canvas, x: Float, y: Float) { c.save(); c.rotate(degrees, x + w / 2, y + h / 2); inner.draw(c, x, y); c.restore() }
}

/**
 * A soft shadow in the shape of [inner] and, unless [only], [inner] itself. It is worked out in a small picture of a fixed size and drawn larger, so it looks the same in the
 * preview and in the file, on every version of Android.
 */
internal class Shadowed(private val inner: Block, private val radius: Float, private val dy: Float, private val strength: Float, private val tint: Int = Color.BLACK, private val only: Boolean = false) : Block(inner.w, inner.h) {
    private var soft: Bitmap? = null
    override fun draw(c: Canvas, x: Float, y: Float) {
        if (strength > 0f && radius > 0f && w > 0 && h > 0) {
            val f = min(1f, 260f / max(w, h)).coerceAtLeast(min(1f, 5f / radius)).coerceAtMost(900f / max(w, h))
            val pad = radius * 2.2f
            val b = soft ?: Bitmap.createBitmap(ceil((w + 2 * pad) * f).toInt() + 1, ceil((h + 2 * pad) * f).toInt() + 1, Bitmap.Config.ARGB_8888).let { s ->
                Canvas(s).run { scale(f, f); inner.draw(this, pad, pad) }
                val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
                for (i in px.indices) px[i] = px[i] and (255 shl 24)
                Blur.run(px, s.width, s.height, max(1, (radius * f * .55f).toInt()))
                Raster.bitmap(px, s.width, s.height)
            }.also { soft = it }
            c.drawBitmap(b, null, RectF(x - pad, y - pad + dy, x - pad + b.width / f, y - pad + dy + b.height / f),
                paint(Color.BLACK) { alpha = (strength.coerceIn(0f, 1f) * 255).toInt(); colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN) })
        }
        if (!only) inner.draw(c, x, y)
    }
}

internal fun rule(length: Float, thick: Float, color: Int, vertical: Boolean = true): Block =
    Divider(if (vertical) Shape(thick, length) { x, y -> drawRect(x, y, x + thick, y + length, paint(color)) } else Shape(length, thick) { x, y -> drawRect(x, y, x + length, y + thick, paint(color)) })

/** A dashed line, as where a ticket is torn off. */
internal fun dashes(length: Float, dash: Float, gap: Float, thick: Float, color: Int, vertical: Boolean = false): Block {
    val n = max(1, ((length + gap) / (dash + gap)).toInt()); val step = (length - dash) / max(1, n - 1)
    return if (vertical) Shape(thick, length) { x, y -> repeat(n) { drawRect(x, y + it * step, x + thick, y + it * step + dash, paint(color)) } } else Shape(length, thick) { x, y -> repeat(n) { drawRect(x + it * step, y, x + it * step + dash, y + thick, paint(color)) } }
}

internal fun panel(color: Int, corner: Float): Canvas.(RectF) -> Unit = { r -> drawRoundRect(r, corner, corner, paint(color)) }
internal fun outline(color: Int, corner: Float, thick: Float): Canvas.(RectF) -> Unit = { r -> val i = thick / 2; drawRoundRect(RectF(r.left + i, r.top + i, r.right - i, r.bottom - i), corner, corner, paint(color) { style = Paint.Style.STROKE; strokeWidth = thick }) }

internal fun gradient(r: RectF, vararg colors: Int, angle: Float = 45f): Shader {
    val m = Matrix().apply { setRotate(angle, r.centerX(), r.centerY()) }
    val half = max(r.width(), r.height()) / 2 * 1.2f
    val p = floatArrayOf(r.centerX() - half, r.centerY(), r.centerX() + half, r.centerY()).also(m::mapPoints)
    return LinearGradient(p[0], p[1], p[2], p[3], colors, null, Shader.TileMode.CLAMP)
}

/** Code 128 (set B), so that a scanner really reads the text on a ticket. */
internal class Barcode(text: String, w: Float, h: Float, private val color: Int) : Block(w, h) {
    private val bars = encode(text)
    override fun draw(c: Canvas, x: Float, y: Float) {
        val unit = w / bars.sum(); var at = x; val p = Paint().apply { color = this@Barcode.color; isAntiAlias = true }
        bars.forEachIndexed { i, n -> if (i % 2 == 0) c.drawRect(at, y, at + n * unit, y + h, p); at += n * unit }
    }

    internal companion object {
        fun encode(text: String): List<Int> {
            val values = text.filter { it.code in 32..126 }.ifEmpty { "SCAI" }.map { it.code - 32 }
            val check = values.foldIndexed(104) { i, sum, v -> sum + v * (i + 1) } % 103
            return (listOf(104) + values + check).flatMap { v -> WIDTHS.substring(v * 6, v * 6 + 6).map { it - '0' } } + listOf(2, 3, 3, 1, 1, 1, 2)
        }

        private const val WIDTHS = "212222222122222221121223121322131222122213122312132212221213221312231212112232122132122231113222123122123221223211221132221231213212223112312131311222321122321221312212322112322211" +
            "212123212321232121111323131123131321112313132113132311211313231113231311112133112331132131113123113321133121313121211331231131213113213311213131311123311321331121312113312311332111" +
            "314111221411431111111224111422121124121421141122141221112214112412122114122411142112142211241211221114413111241112134111111242121142121241114212124112124211411212421112421211" +
            "212141214121412121111143111341131141114113114311411113411311113141114131311141411131211412211214211232"
    }
}
