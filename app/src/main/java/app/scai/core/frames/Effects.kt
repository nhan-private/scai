package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Three box blurs in each direction, which is close to a Gaussian blur. Works on premultiplied colours, so that nothing fringes at a transparent edge. */
internal object Blur {
    fun run(px: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3) {
        if (radius < 1 || w < 2 || h < 2) return
        val tmp = IntArray(px.size)
        repeat(passes) { lines(px, tmp, w, h, min(radius, w - 1), 1, w); lines(tmp, px, h, w, min(radius, h - 1), w, 1) }
    }

    /** Blurs [count] lines of [n] pixels; [step] is the way to the next pixel, [line] the way to the next line. */
    private fun lines(src: IntArray, dst: IntArray, n: Int, count: Int, r: Int, step: Int, line: Int) {
        val window = 2 * r + 1
        for (l in 0 until count) {
            val o = l * line; val last = o + (n - 1) * step
            var a = 0; var red = 0; var g = 0; var b = 0
            fun add(c: Int, k: Int) { a += (c ushr 24) * k; red += (c shr 16 and 255) * k; g += (c shr 8 and 255) * k; b += (c and 255) * k }
            add(src[o], r + 1)
            for (i in 1..r) add(src[min(o + i * step, last)], 1)
            for (i in 0 until n) {
                val at = o + i * step
                dst[at] = ((a + r) / window shl 24) or ((red + r) / window shl 16) or ((g + r) / window shl 8) or ((b + r) / window)
                add(src[min(at + (r + 1) * step, last)], 1)
                add(src[max(at - r * step, o)], -1)
            }
        }
    }

    /** The same for a field of numbers; [sigma] is the width of the blur in cells. */
    fun soft(a: FloatArray, w: Int, h: Int, sigma: Float) {
        val r = ((sqrt(1 + 4 * sigma * sigma) - 1) / 2).roundToInt(); if (r < 1) return
        val t = FloatArray(max(w, h))
        fun line(o: Int, step: Int, n: Int) {
            var s = 0.0; for (i in 0..min(r, n - 1)) s += a[o + i * step]
            for (i in 0 until n) { t[i] = (s / (2 * r + 1)).toFloat(); if (i + r + 1 < n) s += a[o + (i + r + 1) * step]; if (i - r >= 0) s -= a[o + (i - r) * step] }
            for (i in 0 until n) a[o + i * step] = max(0f, t[i])
        }
        repeat(3) { for (y in 0 until h) line(y * w, 1, w); for (x in 0 until w) line(x, w, h) }
    }

    /** A blurred small copy; drawn larger it stays smooth. [radius] counts in parts of the longer edge. */
    fun copy(src: Bitmap, long: Int, radius: Float): Bitmap {
        val f = min(1f, long.toFloat() / max(src.width, src.height))
        val w = max(2, (src.width * f).roundToInt()); val h = max(2, (src.height * f).roundToInt())
        val small = Raster.scaled(src, w, h)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        run(px, w, h, max(1, (max(w, h) * radius).roundToInt()))
        return Raster.bitmap(px, w, h)
    }
}

internal object Raster {
    fun bitmap(px: IntArray, w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }

    /**
     * [src] with [w] x [h] pixels. Getting smaller, every pixel of the picture takes part; getting larger, edges stay crisp instead of
     * turning into a blur (Lanczos, three lobes). Works on premultiplied colours, so that the rim of a cut-out product stays clean.
     */
    fun sized(src: Bitmap, w: Int, h: Int): Bitmap {
        if (src.width == w && src.height == h) return src
        val px = IntArray(src.width * src.height).also { src.getPixels(it, 0, src.width, 0, 0, src.width, src.height) }
        return bitmap(sized(px, src.width, src.height, w, h), w, h)
    }

    internal fun sized(px: IntArray, sw: Int, sh: Int, w: Int, h: Int): IntArray {
        // First the lines, then the columns; four channels beside each other.
        val across = weights(sw, w); val down = weights(sh, h)
        val mid = FloatArray(w * sh * 4); val line = FloatArray(sw * 4)
        for (y in 0 until sh) {
            for (x in 0 until sw) { val c = px[y * sw + x]; val a = c ushr 24; val f = a / 255f; val o = x * 4; line[o] = a.toFloat(); line[o + 1] = (c shr 16 and 255) * f; line[o + 2] = (c shr 8 and 255) * f; line[o + 3] = (c and 255) * f }
            for (x in 0 until w) {
                val k = across[x]; var a = 0f; var r = 0f; var g = 0f; var b = 0f
                for (i in k.f.indices) { val o = (k.from + i) * 4; val f = k.f[i]; a += line[o] * f; r += line[o + 1] * f; g += line[o + 2] * f; b += line[o + 3] * f }
                val o = (y * w + x) * 4; mid[o] = a; mid[o + 1] = r; mid[o + 2] = g; mid[o + 3] = b
            }
        }
        val out = IntArray(w * h); val sum = FloatArray(w * 4)
        for (y in 0 until h) {
            sum.fill(0f); val k = down[y]
            for (i in k.f.indices) { val f = k.f[i]; val o = (k.from + i) * w * 4; for (j in sum.indices) sum[j] += mid[o + j] * f }
            for (x in 0 until w) {
                val a = sum[x * 4].coerceIn(0f, 255f); if (a < .5f) continue
                fun v(i: Int) = (sum[x * 4 + i] * 255f / a).roundToInt().coerceIn(0, 255)
                out[y * w + x] = (a.roundToInt() shl 24) or (v(1) shl 16) or (v(2) shl 8) or v(3)
            }
        }
        return out
    }

    private class Weights(val from: Int, val f: FloatArray)
    private fun weights(from: Int, to: Int): Array<Weights> {
        val step = from.toFloat() / to; val wide = max(1f, step); val reach = 3f * wide
        return Array(to) { i ->
            val centre = (i + .5f) * step; val a = max(0, kotlin.math.floor(centre - reach).toInt()); val b = min(from, kotlin.math.ceil(centre + reach).toInt())
            val f = FloatArray(max(1, b - a)) { j -> lanczos((a + j + .5f - centre) / wide) }; val sum = f.sum(); for (j in f.indices) f[j] /= sum
            Weights(min(a, from - 1), f)
        }
    }
    private fun lanczos(x: Float): Float { if (abs(x) < 1e-5f) return 1f; if (abs(x) >= 3f) return 0f; val p = (Math.PI * x).toFloat(); return 3f * kotlin.math.sin(p) * kotlin.math.sin(p / 3f) / (p * p) }

    /** Halves the picture until the last step: a single large step would skip pixels and flicker with fine patterns. */
    fun scaled(src: Bitmap, w: Int, h: Int): Bitmap {
        var b = src
        while (b.width > w * 2 && b.height > h * 2) b = Bitmap.createScaledBitmap(b, max(w, b.width / 2), max(h, b.height / 2), true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, null, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return out
    }
}

internal object Shade {
    fun luminance(c: Int): Float {
        fun l(v: Int) = (v / 255f).let { if (it <= .04045f) it / 12.92f else ((it + .055f) / 1.055f).pow(2.4f) }
        return .2126f * l(Color.red(c)) + .7152f * l(Color.green(c)) + .0722f * l(Color.blue(c))
    }
    fun contrast(a: Int, b: Int): Float { val x = luminance(a); val y = luminance(b); return (max(x, y) + .05f) / (min(x, y) + .05f) }
    fun mix(a: Int, b: Int, f: Float): Int {
        fun m(x: Int, y: Int) = (x + (y - x) * f).roundToInt().coerceIn(0, 255)
        return Color.argb(m(Color.alpha(a), Color.alpha(b)), m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
    }
    fun alpha(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a * 255).roundToInt().coerceIn(0, 255) shl 24)
    fun hex(c: Int): String = "#%06X".format(java.util.Locale.US, c and 0xFFFFFF)

    /** A colour of a given lightness (0..1), strength and hue (OKLCh); the strength gives way where the screen has no such colour. */
    fun tone(lightness: Float, chroma: Float, hue: Float): Int {
        var c = chroma
        while (true) {
            val a = c * kotlin.math.cos(hue); val b = c * kotlin.math.sin(hue)
            val x = (lightness + .3963378f * a + .2158038f * b).pow(3); val y = (lightness - .1055613f * a - .0638542f * b).pow(3); val z = (lightness - .0894842f * a - 1.2914855f * b).pow(3)
            val v = floatArrayOf(4.0767417f * x - 3.3077116f * y + .2309699f * z, -1.2684380f * x + 2.6097574f * y - .3413194f * z, -.0041961f * x - .7034186f * y + 1.7076147f * z)
            if (c <= .004f || v.all { it in -.001f..1.001f }) {
                fun g(l: Float) = l.coerceIn(0f, 1f).let { if (it <= .0031308f) it * 12.92f else 1.055f * it.pow(1 / 2.4f) - .055f } * 255
                return Color.rgb(g(v[0]).roundToInt(), g(v[1]).roundToInt(), g(v[2]).roundToInt())
            }
            c -= .004f
        }
    }

    /** The colour in OKLab, where equal steps look equally large. */
    fun lab(c: Int): FloatArray {
        fun l(v: Int) = (v / 255f).let { if (it <= .04045f) it / 12.92f else ((it + .055f) / 1.055f).pow(2.4f) }
        val r = l(Color.red(c)); val g = l(Color.green(c)); val b = l(Color.blue(c))
        val x = cbrt(.4122215f * r + .5363325f * g + .0514459f * b); val y = cbrt(.2119035f * r + .6806995f * g + .1073970f * b); val z = cbrt(.0883025f * r + .2817188f * g + .6299787f * b)
        return floatArrayOf(.2104543f * x + .7936178f * y - .0040720f * z, 1.9779985f * x - 2.4285922f * y + .4505937f * z, .0259040f * x + .7827718f * y - .8086758f * z)
    }
}

/** A colour of the photo and a place in it (0..1) where it is found. */
data class Swatch(val color: Int, val share: Float, val x: Float, val y: Float)

/** The main colours of a photo. The same photo always gives the same colours. */
internal object Palette {
    fun of(src: Bitmap, count: Int = 6): List<Swatch> {
        val w = 72; val h = max(8, 72 * src.height / max(1, src.width)).coerceAtMost(144)
        val px = IntArray(w * h).also { Raster.scaled(src, w, h).getPixels(it, 0, w, 0, 0, w, h) }
        val lab = Array(px.size) { Shade.lab(px[it]) }
        fun d(a: FloatArray, b: FloatArray): Float { val x = a[0] - b[0]; val y = (a[1] - b[1]) * 1.6f; val z = (a[2] - b[2]) * 1.6f; return x * x + y * y + z * z }
        // Farthest-first start: small areas of a strong colour get a group of their own.
        val centres = ArrayList<FloatArray>()
        val mean = FloatArray(3).also { m -> lab.forEach { v -> for (i in 0..2) m[i] += v[i] / lab.size } }
        centres += lab.minBy { d(it, mean) }.copyOf()
        val near = FloatArray(px.size) { d(lab[it], centres[0]) }
        while (centres.size < count + 3) {
            val i = near.indices.maxBy { near[it] }
            if (near[i] < .0009f) break
            centres += lab[i].copyOf()
            for (j in near.indices) near[j] = min(near[j], d(lab[j], centres.last()))
        }
        val own = IntArray(px.size)
        repeat(12) {
            for (i in own.indices) own[i] = centres.indices.minBy { d(lab[i], centres[it]) }
            val sum = Array(centres.size) { FloatArray(4) }
            for (i in own.indices) { val s = sum[own[i]]; for (k in 0..2) s[k] += lab[i][k]; s[3] += 1f }
            for (c in centres.indices) if (sum[c][3] > 0) for (k in 0..2) centres[c][k] = sum[c][k] / sum[c][3]
        }
        val size = IntArray(centres.size).also { n -> own.forEach { n[it]++ } }
        val chosen = ArrayList<Int>()
        fun weight(c: Int) = sqrt(size[c].toFloat() / px.size) * (.35f + 3.2f * sqrt(centres[c][1] * centres[c][1] + centres[c][2] * centres[c][2]))
        for (c in centres.indices.filter { size[it] > px.size / 400 }.sortedByDescending(::weight)) {
            if (chosen.size < count && chosen.all { d(centres[it], centres[c]) > .0022f }) chosen += c
        }
        return chosen.map { c ->
            // The place where the colour stands purest, away from the edges when it is also found further inside.
            val i = own.indices.filter { own[it] == c }.minBy { i ->
                val x = (i % w + .5f) / w; val y = (i / w + .5f) / h
                d(lab[i], centres[c]) + max(0f, .12f - min(min(x, 1 - x), min(y, 1 - y))) * .08f
            }
            Swatch(px[i] or (255 shl 24), size[c].toFloat() / px.size, (i % w + .5f) / w, (i / w + .5f) / h)
        }.sortedByDescending { Shade.lab(it.color)[0] }
    }
}

/**
 * Takes a product off its white ground, for pictures of cameras and lenses made for shops. White is removed from the edge inwards,
 * so that a white lens barrel or a silver camera stays whole; the rim keeps its soft edge.
 */
object CutOut {
    /** [x], [y]: where the part lies in the whole picture. */
    class Part(val pixels: IntArray, val width: Int, val height: Int, val area: Int, val x: Int, val y: Int) { fun bitmap(): Bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888) }

    fun of(b: Bitmap, floor: Int = b.height, open: Boolean = false, rings: Boolean = false, veil: Boolean = false): List<Part> { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); return parts(px, b.width, b.height, floor, open, rings, veil) }

    /** A picture that is transparent around the product already: only the empty edge goes. */
    fun trimmed(b: Bitmap): Part? {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 > 8) { x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        if (x1 < x0) return null
        val pw = x1 - x0 + 1; val ph = y1 - y0 + 1
        return Part(IntArray(pw * ph) { i -> px[(y0 + i / pw) * w + x0 + i % pw] }, pw, ph, pw * ph, x0, y0)
    }

    /**
     * One lens of a picture that shows several, or that stands on a mirror: only what lies inside the outline counts, and there the white is
     * taken off as usual. Null when this is not the picture that the outline was made for.
     */
    internal fun inside(b: Bitmap, o: Outline, veil: Boolean = false): Part? {
        val f = b.width.toFloat() / o.width; if (abs(b.height - o.height * f) > 2f) return null
        val way = Path().apply { for (i in o.points.indices step 2) if (i == 0) moveTo(o.points[0] * f, o.points[1] * f) else lineTo(o.points[i] * f, o.points[i + 1] * f); close() }
        val box = RectF().also { @Suppress("DEPRECATION") way.computeBounds(it, true) }
        val x0 = max(0, box.left.toInt() - EDGE); val y0 = max(0, box.top.toInt() - EDGE); val w = min(b.width, box.right.toInt() + EDGE) - x0; val h = min(b.height, box.bottom.toInt() + EDGE) - y0
        val px = IntArray(w * h); b.getPixels(px, 0, w, x0, y0, w, h)
        val cover = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).let { m -> Canvas(m).run { translate(-x0.toFloat(), -y0.toFloat()); drawPath(way, Paint(Paint.ANTI_ALIAS_FLAG)) }; IntArray(w * h).also { m.getPixels(it, 0, w, 0, 0, w, h) } }
        val all = px.copyOf(); for (i in px.indices) if (cover[i] ushr 24 < 6) px[i] = Color.WHITE
        val p = parts(px, w, h, open = o.open, veil = veil).firstOrNull() ?: return null
        for (y in 0 until p.height) for (x in 0 until p.width) {
            val i = y * p.width + x; val j = (y + p.y) * w + x + p.x; if (p.pixels[i] ushr 24 == 0) continue
            // Where the outline and not the white ground ends the lens, its edge is as bright as it looks.
            val c = if (whiteNear(all, x + p.x, y + p.y, w, h, veil)) p.pixels[i] else all[j] or (255 shl 24)
            p.pixels[i] = ((c ushr 24) * (cover[j] ushr 24) / 255 shl 24) or (c and 0xFFFFFF)
        }
        return Part(p.pixels, p.width, p.height, p.area, p.x + x0, p.y + y0)
    }
    private fun white(c: Int): Boolean { val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val lo = min(r, min(g, b)); return lo >= WHITE && max(r, max(g, b)) - lo <= 9 }
    private fun whiteNear(px: IntArray, x: Int, y: Int, w: Int, h: Int, veil: Boolean): Boolean {
        for (dy in -2..2) for (dx in -2..2) { val nx = x + dx; val ny = y + dy; if (nx in 0 until w && ny in 0 until h && px[ny * w + nx].let { white(it) || veil && light(it) >= 245 }) return true }
        return false
    }

    /**
     * The separate products of the picture, largest first: Sony shows some cameras in two colours at once. Captions are left out.
     * From the row [floor] down lies the shadow that the product throws on the ground; it becomes a shadow on any ground. [open]: the ground
     * also shows through the openings of the product, such as the one below a handle. [rings]: and through the rings of a camera's strap.
     * [veil]: the picture's compression has left nearly white pixels all around the product.
     */
    fun parts(px: IntArray, w: Int, h: Int, floor: Int = h, open: Boolean = false, rings: Boolean = false, veil: Boolean = false): List<Part> {
        val outside = BooleanArray(px.size)
        val queue = IntArray(px.size); var head = 0; var tail = 0
        fun visit(i: Int) { if (!outside[i] && white(px[i])) { outside[i] = true; queue[tail++] = i } }
        for (x in 0 until w) { visit(x); visit((h - 1) * w + x) }
        for (y in 0 until h) { visit(y * w); visit(y * w + w - 1) }
        while (head < tail) {
            val i = queue[head++]; val x = i % w; val y = i / w
            if (x > 0) visit(i - 1); if (x < w - 1) visit(i + 1); if (y > 0) visit(i - w); if (y < h - 1) visit(i + w)
        }
        for (i in floor.coerceAtMost(h) * w until px.size) if (light(px[i]) >= 250) outside[i] = true
        if (veil) {
            // From the ground inwards, not further than the veil can reach: a light on the product stays.
            tail = 0; for (i in px.indices) if (outside[i]) queue[tail++] = i
            head = 0
            repeat(VEIL) {
                val end = tail
                fun lift(j: Int) { if (!outside[j] && light(px[j]) >= 238) { outside[j] = true; queue[tail++] = j } }
                while (head < end) { val i = queue[head++]; val x = i % w; if (x > 0) lift(i - 1); if (x < w - 1) lift(i + 1); if (i >= w) lift(i - w); if (i < px.size - w) lift(i + w) }
            }
        }
        val seen = BooleanArray(px.size)
        /** Pure white around [start] that the product encloses: its pixels are the first [tail] of the queue. */
        fun enclosed(start: Int) {
            head = 0; tail = 0; queue[tail++] = start; seen[start] = true
            fun go(j: Int) { if (!outside[j] && !seen[j] && white(px[j])) { seen[j] = true; queue[tail++] = j } }
            while (head < tail) { val i = queue[head++]; val x = i % w; if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (i >= w) go(i - w); if (i < px.size - w) go(i + w) }
        }
        if (open) for (start in px.indices) if (!outside[start] && !seen[start] && white(px[start])) {
            enclosed(start)
            // Smaller ones are lights on metal and white letters.
            if (tail >= OPENING) for (i in 0 until tail) outside[queue[i]] = true
        }
        // Close to a dark product the picture's compression leaves grey specks in the white: they belong to the ground as well. Beside a
        // white lens there is nothing dark, and its pale edge stays.
        repeat(4) {
            val more = ArrayList<Int>()
            for (i in px.indices) {
                if (outside[i] || light(px[i]) < 226) continue
                val x = i % w; val y = i / w
                val beside = x > 0 && outside[i - 1] || x < w - 1 && outside[i + 1] || y > 0 && outside[i - w] || y < h - 1 && outside[i + w]
                if (beside && nearDark(px, x, y, w, h)) more += i
            }
            more.forEach { outside[it] = true }
        }
        // Everything outside belongs to the ground; what is left falls into connected parts.
        val label = IntArray(px.size); var n = 0
        class Box(var area: Int = 0, var x0: Int = w, var y0: Int = h, var x1: Int = -1, var y1: Int = -1)
        val boxes = ArrayList<Box>()
        for (start in px.indices) {
            if (outside[start] || label[start] != 0) continue
            n++; val box = Box(); boxes += box
            head = 0; tail = 0; queue[tail++] = start; label[start] = n
            while (head < tail) {
                val i = queue[head++]; val x = i % w; val y = i / w
                box.area++; box.x0 = min(box.x0, x); box.x1 = max(box.x1, x); box.y0 = min(box.y0, y); box.y1 = max(box.y1, y)
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until w && ny in 0 until h) { val j = ny * w + nx; if (!outside[j] && label[j] == 0) { label[j] = n; queue[tail++] = j } }
                }
            }
        }
        // Pieces whose boxes lie over each other are one product: white glass can cut a lens in two.
        val of = IntArray(boxes.size) { it }
        for (i in boxes.indices.sortedByDescending { boxes[it].area }) for (j in boxes.indices) {
            val a = boxes[of[i]]; val b = boxes[j]
            if (of[j] != j || of[i] == j || b.area > a.area || b.area * 50 < a.area) continue // specks are dropped
            val over = max(0, min(a.x1, b.x1) - max(a.x0, b.x0) + 1) * max(0, min(a.y1, b.y1) - max(a.y0, b.y0) + 1)
            if (over * 3 > (b.x1 - b.x0 + 1) * (b.y1 - b.y0 + 1)) { a.area += b.area; a.x0 = min(a.x0, b.x0); a.x1 = max(a.x1, b.x1); a.y0 = min(a.y0, b.y0); a.y1 = max(a.y1, b.y1); of[j] = of[i] }
        }
        val whole = boxes.indices.filter { of[it] == it }
        val largest = whole.maxOfOrNull { boxes[it].area } ?: return emptyList()
        if (largest < px.size / 200) return emptyList()
        return whole.filter { boxes[it].area >= largest * .3f }.sortedByDescending { boxes[it].area }.map { index ->
            val b = boxes[index]
            val pw = b.x1 - b.x0 + 1; val ph = b.y1 - b.y0 + 1
            // The rings of the strap hang at both sides in the upper half: small white fields, about as wide as high.
            if (rings) for (y in b.y0..b.y0 + ph * 3 / 5) for (x in b.x0..b.x1) {
                val start = y * w + x; if (x in b.x0 + pw * 3 / 40..b.x1 - pw * 3 / 40 || outside[start] || seen[start] || !white(px[start])) continue
                enclosed(start)
                var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
                for (i in 0 until tail) { val q = queue[i]; x0 = min(x0, q % w); x1 = max(x1, q % w); y0 = min(y0, q / w); y1 = max(y1, q / w) }
                val rw = x1 - x0 + 1; val rh = y1 - y0 + 1
                if (tail >= 18 && rw * 5 > rh * 3 && rh * 5 > rw * 3 && tail * 20 > rw * rh * 9 && (x1 < b.x0 + pw * 2 / 25 || x0 > b.x1 - pw * 2 / 25)) for (i in 0 until tail) { outside[queue[i]] = true; label[queue[i]] = 0 }
            }
            val out = IntArray(pw * ph)
            for (y in 0 until ph) for (x in 0 until pw) {
                val i = (y + b.y0) * w + x + b.x0
                if (label[i] > 0 && of[label[i] - 1] == index) out[y * pw + x] = if (y + b.y0 >= floor) (255 - light(px[i])) shl 24 else rim(px, outside, i, w, h)
            }
            Part(out, pw, ph, b.area, b.x0, b.y0)
        }
    }

    /** Pixels at the rim were mixed with white by the camera or the scaling: the white is taken out again and becomes transparency. */
    private fun rim(px: IntArray, outside: BooleanArray, i: Int, w: Int, h: Int): Int {
        val x = i % w; val y = i / w
        var edge = false; var dark = 255
        for (dy in -2..2) for (dx in -2..2) {
            val nx = x + dx; val ny = y + dy
            if (nx !in 0 until w || ny !in 0 until h) continue
            val j = ny * w + nx
            if (outside[j]) { if (abs(dx) + abs(dy) <= 2) edge = true } else dark = min(dark, light(px[j]))
        }
        val c = px[i] or (255 shl 24)
        if (!edge) return c
        val l = light(c)
        if (l <= dark + 4 || dark > 215) return c
        val a = ((255f - l) / (255f - dark)).coerceIn(0f, 1f)
        fun out(v: Int) = ((v - 255 * (1 - a)) / max(a, .02f)).roundToInt().coerceIn(0, 255)
        return ((a * 255).roundToInt() shl 24) or (out(c shr 16 and 255) shl 16) or (out(c shr 8 and 255) shl 8) or out(c and 255)
    }

    private fun light(c: Int) = ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10
    private fun nearDark(px: IntArray, x: Int, y: Int, w: Int, h: Int): Boolean {
        for (dy in -5..5) for (dx in -5..5) { val nx = x + dx; val ny = y + dy; if (nx in 0 until w && ny in 0 until h && light(px[ny * w + nx]) < 90) return true }
        return false
    }
    private const val WHITE = 253
    private const val OPENING = 90
    private const val EDGE = 6
    private const val VEIL = 10
}
