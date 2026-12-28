package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A product that stands out from whatever lies behind it: a black camera on black, a white lens on white, a grey one on a blurred photo.
 * Before a frame is drawn, [look] compares the outline of the product with the ground around it. Where both are too much alike, a wide soft
 * light or a shadow lies on the ground, as on the backdrop of a studio; elsewhere nothing is added. The product itself is never changed.
 */
internal class Lifted(val inner: Block) : Block(inner.w, inner.h) {
    /** While this is set, the product is not drawn: the frame only finds out where it lies. */
    var search = false
    /** Where it lies in the small drawing of the frame. */
    var place: RectF? = null; private set
    var light: Backdrop? = null; private set
    private var at = RectF()
    private var onPhoto = false

    override fun draw(c: Canvas, x: Float, y: Float) {
        if (search) { place = RectF(x, y, x + w, y + h).also { @Suppress("DEPRECATION") c.matrix.mapRect(it) }; return }
        if (onPhoto) light?.draw(c, x, y, w)
        inner.draw(c, x, y)
    }

    /** [ground] is the frame without its products, drawn small ([scale] pixels for a unit); [photo] is where the photo lies in it. */
    fun look(ground: Bitmap, scale: Float, photo: RectF?) {
        val p = place ?: return; if (p.width() < 2 || p.height() < 2) return
        at = RectF(p.left / scale, p.top / scale, p.right / scale, p.bottom / scale); onPhoto = photo != null && RectF.intersects(photo, p)
        light = Contour(inner).backdrop(ground, p)
    }

    /** Draws the light on the ground of the sheet, below the photo and all letters. A product that lies on the photo keeps its light to itself. */
    fun shine(c: Canvas) { if (!onPhoto) light?.draw(c, at.left, at.top, at.width()) }
}

/** A light or a shadow behind a product: how strong it is around it. [pad] is the room around the product; everything counts in cells, [across] of them for the width of the product. */
internal class Backdrop(private val field: FloatArray, private val fw: Int, private val fh: Int, private val pad: Int, private val across: Float, val color: Int, val strength: Float) {
    private var drawn: Bitmap? = null; private var size = 0

    fun draw(c: Canvas, x: Float, y: Float, width: Float) {
        val cell = width / across; val v = FloatArray(9).also { @Suppress("DEPRECATION") c.matrix.getValues(it) }
        val w = (fw * cell * v[Matrix.MSCALE_X]).roundToInt().coerceIn(fw, 1000)
        val b = drawn?.takeIf { size == w } ?: picture(w, w * fh / fw).also { drawn = it; size = w }
        c.drawBitmap(b, null, RectF(x - pad * cell, y - pad * cell, x + (fw - pad) * cell, y + (fh - pad) * cell), paint(Color.BLACK))
    }

    /** A trace of noise keeps the long gradient free of steps. */
    private fun picture(w: Int, h: Int): Bitmap {
        val r = Random(11); val rgb = color and 0xFFFFFF
        return Raster.bitmap(IntArray(w * h) { i ->
            val sx = ((i % w + .5f) * fw / w - .5f).coerceIn(0f, fw - 1.001f); val sy = ((i / w + .5f) * fh / h - .5f).coerceIn(0f, fh - 1.001f)
            val x = sx.toInt(); val y = sy.toInt(); val u = sx - x; val v = sy - y; val o = y * fw + x
            val a = (field[o] * (1 - u) + field[o + 1] * u) * (1 - v) + (field[o + fw] * (1 - u) + field[o + fw + 1] * u) * v
            ((a * strength * 255 + r.nextFloat()).toInt().coerceIn(0, 255) shl 24) or rgb
        }, w, h)
    }
}

/** The outline of a product: places just outside of it and the colour (OKLab) that the product has beside them. */
internal class Contour(p: Block) {
    private val f = SIDE / max(p.w, p.h); private val high = p.h * f
    private val pad = (high * 1.7f).roundToInt().coerceIn(12, 150)
    private val w = (p.w * f).roundToInt() + 2 * pad; private val h = high.roundToInt() + 2 * pad
    private val form = FloatArray(w * h); private val at: IntArray; private val own: List<FloatArray>

    init {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(b).run { translate(pad.toFloat(), pad.toFloat()); scale(f, f); p.draw(this, 0f, 0f) }
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); b.recycle()
        for (i in px.indices) form[i] = (px[i] ushr 24) / 255f
        val places = ArrayList<Int>(); val colours = ArrayList<FloatArray>()
        for (y in pad - 3 until h - pad + 3) for (x in pad - 3 until w - pad + 3) {
            if (form[y * w + x] > .15f) continue
            var near = false; var n = 0; var r = 0; var g = 0; var u = 0
            for (dy in -6..6) for (dx in -6..6) {
                val c = px[(y + dy) * w + x + dx]; if (c ushr 24 < 230) continue
                n++; r += c shr 16 and 255; g += c shr 8 and 255; u += c and 255; if (dx * dx + dy * dy <= 4) near = true
            }
            if (near) { places += y * w + x; colours += seen(Color.rgb(r / n, g / n, u / n)) }
        }
        at = places.toIntArray(); own = colours
    }

    /** The colours of [b] just outside of the product, which lies at [p] in it. */
    private fun around(b: Bitmap, p: RectF): IntArray = IntArray(at.size) { i ->
        b.getPixel((p.left + (at[i] % w + .5f - pad) * p.width() / (w - 2 * pad)).toInt().coerceIn(0, b.width - 1), (p.top + (at[i] / w + .5f - pad) * p.height() / (h - 2 * pad)).toInt().coerceIn(0, b.height - 1))
    }

    /** A colour as a phone shows it in a bright room: the screen reflects some of its light, and dark tones come closer together. */
    private fun seen(c: Int): FloatArray = Shade.lab(c).also { it[0] = cbrt(Shade.luminance(c) + .03f) }

    /** How clearly the edge at [i] stands out from a ground [c]: 1 is plain to see, 0 is gone. */
    private fun clear(i: Int, c: Int): Float {
        val a = own[i]; val g = seen(c); val l = a[0] - g[0]; val u = a[1] - g[1]; val v = a[2] - g[2]
        return min(1f, sqrt(l * l + .5f * (u * u + v * v)) / PLAIN)
    }

    /** How clearly the whole outline stands out from [ground] (0..1) when the product lies at [place]. */
    fun clear(ground: Bitmap, place: RectF): Float = around(ground, place).let { c -> if (c.isEmpty()) 1f else c.indices.sumOf { clear(it, c[it]).toDouble() }.toFloat() / c.size }

    /** How much of the outline (0..1) can be seen on [ground]. */
    fun shown(ground: Bitmap, place: RectF): Float = around(ground, place).let { c -> if (c.isEmpty()) 1f else c.indices.count { clear(it, c[it]) > SEEN }.toFloat() / c.size }

    /** The light or the shadow that brings the product out on [ground]; null when it needs none. */
    fun backdrop(ground: Bitmap, place: RectF): Backdrop? {
        val behind = around(ground, place); if (behind.isEmpty()) return null
        var l = 0f; var a = 0f; var b = 0f; behind.forEach { val c = seen(it); l += c[0] / behind.size; a += c[1] / behind.size; b += c[2] / behind.size }
        // It has the colour of the ground, as if it fell on it.
        val hue = atan2(b, a); val chroma = hypot(a, b); val grey = chroma < .015f
        val white = if (grey) 0xFFDFE5EE.toInt() else Shade.tone(.93f, min(chroma * .7f, .06f), hue); val black = if (grey) 0xFF08090B.toInt() else Shade.tone(.13f, min(chroma * .7f, .05f), hue)
        fun with(field: FloatArray, bright: Boolean, s: Float) = Backdrop(field, w, h, pad, (w - 2 * pad).toFloat(), if (bright) white else black, s)

        /** How well the outline shows with [s] of light or shadow: how much of it can be seen at all, then how clearly. A strong light has its price. */
        fun worth(field: FloatArray, c: Int, s: Float, price: Float): Float {
            var seen = 0; var plain = 0f
            for (i in behind.indices) { val v = clear(i, Shade.mix(behind[i], c, (s * field[at[i]]).coerceAtMost(1f))); if (v > SEEN) seen++; plain += sqrt(v) }
            return (.6f * seen + .4f * plain) / behind.size - s * price
        }

        // On a dark ground everything stands before a light, as in a studio: a bright one behind black, a gentle one behind grey, which must not have the
        // same tone, and hardly any behind a product that is light all around.
        if (l < DARK) {
            val field = field(true); val lost = behind.indices.count { clear(it, behind[it]) <= SEEN } > .08f * behind.size
            return with(field, true, ((if (lost) 9 else 5)..19).map { it * .02f }.maxBy { worth(field, white, it, .2f) })
        }
        // On a light ground black stands out by itself. White keeps its own shading, and a small shadow puts it on the ground.
        val now = behind.indices.sumOf { clear(it, behind[it]).toDouble() }.toFloat() / behind.size
        if (l > LIGHT) return if (now < .945f) with(field(false), false, .22f) else null
        // Between them it depends: light or shadow, and no more of it than the outline needs.
        val dark = field(false); var best = worth(dark, black, 0f, 0f) + .03f; var found: Backdrop? = null
        for (bright in listOf(true, false)) {
            val c = if (bright) white else black; val field = if (bright) field(true) else dark
            for (k in 6..13) { val then = worth(field, c, k * .02f, .35f); if (then > best) { best = then; found = with(field, bright, k * .02f) } }
        }
        return found
    }

    /** How strong a light is around the product, about 1 at its outline: a wide one lies behind it, a shadow falls a little downwards. */
    private fun field(bright: Boolean): FloatArray {
        val close = form.copyOf().also { Blur.soft(it, w, h, high * if (bright) .28f else .1f) }; val wide = form.copyOf().also { Blur.soft(it, w, h, high * if (bright) .75f else .3f) }
        val f = if (bright) .35f else .6f; val down = if (bright) 0 else (high * .05f).roundToInt()
        val shape = FloatArray(w * h) { i -> if (i < down * w) 0f else f * close[i - down * w] + (1 - f) * wide[i - down * w] }
        val mean = at.sumOf { shape[it].toDouble() }.toFloat() / max(1, at.size)
        return FloatArray(w * h) { i -> val x = i % w; val y = i / w; shape[i] / mean * smooth(min(min(x, w - 1 - x), min(y, h - 1 - y)) / (pad * .6f)) }
    }
    private fun smooth(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        /** From this difference on an edge is plain to see; below this part of it, it is lost. */
        const val PLAIN = .12f; const val SEEN = .35f
        /** Grounds below the first lightness are dark (up to #484848), above the second one light (from #C0C0C0 on). */
        const val DARK = .45f; const val LIGHT = .82f
        const val SIDE = 84f
    }
}
