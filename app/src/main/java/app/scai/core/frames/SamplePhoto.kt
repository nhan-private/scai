package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pictures for the frame gallery before the person chooses a photo of their own. SCAI draws them itself: they are landscapes made of
 * shapes, clearly no photographs, and the details below them are examples.
 */
object SamplePhoto {
    const val KEY = "sample:"
    private const val LONG = 900
    private val cache = HashMap<Int, FramePhoto>()

    /** Another picture and another camera for each place in the gallery; the camera fits the frame. */
    fun of(index: Int, t: FrameTemplate): FramePhoto {
        val key = when {
            t.id == "gear_zeiss" -> 101; t.id == "gear_cinema" -> 102; t.id == "gear_lens" -> 103
            // Frames with room at the side or wide bars look right around a wide photo only.
            t.category == Category.SIDE || t.category == Category.MOVIE || t.id in setOf("device_right", "device_left", "device_both_sides", "gear_pair", "gear_master", "gear_alpha") -> index % 4 * 2
            else -> index % 8
        }
        return synchronized(cache) { cache.getOrPut(key) { make(key) } }
    }

    private fun make(key: Int): FramePhoto {
        val scene = key % 4 + if (key > 100) 4 else 0; val upright = key < 100 && key % 2 == 1
        val w = if (upright) LONG * 2 / 3 else LONG; val h = if (upright) LONG else LONG * 2 / 3
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), w.toFloat(), h.toFloat(), key % 5) }
        return FramePhoto("$KEY$key", "DSC0${4100 + key}.JPG", b, w, h, INFOS[if (key > 100) key - 101 else 3 + scene])
    }

    private fun info(model: String, lens: String, f: Double, a: Double, s: Double, iso: Int) = PhotoInfo("SONY", model, lens, f, null, a, s, iso, LocalDateTime.of(2026, 10, 18, 17, 24), 21.0285, 105.8542)
    private val INFOS = listOf(
        info("ILCE-7M4", "ZEISS Batis 1.8/85", 85.0, 1.8, 1 / 500.0, 100),
        info("ILME-FX30", "E 15mm F1.4 G", 15.0, 1.4, 1 / 50.0, 800),
        info("ILCE-1M2", "FE 50mm F1.2 GM", 50.0, 1.2, 1 / 2000.0, 100),
        info("ILCE-7M5", "FE 24-70mm F2.8 GM II", 35.0, 2.8, 1 / 250.0, 200),
        info("ILCE-7CM2", "FE 40mm F2.5 G", 40.0, 2.5, 1 / 125.0, 400),
        info("ILCE-7RM5", "FE 70-200mm F2.8 GM OSS II", 135.0, 4.0, 1 / 800.0, 100),
        info("ILCE-6700", "Sonnar T* E 24mm F1.8 ZA", 24.0, 1.8, 1 / 1000.0, 100),
    )

    // sky from the top to the horizon, far to near hills, light
    private class Mood(val sky: IntArray, val hills: IntArray, val light: Int, val water: Boolean, val sunY: Float)
    private val MOODS = listOf(
        Mood(intArrayOf(0xFF2B2A5C.toInt(), 0xFFB3476B.toInt(), 0xFFF7A35C.toInt(), 0xFFFFE0A3.toInt()), intArrayOf(0xFF8F4C74.toInt(), 0xFF5D3560.toInt(), 0xFF2D2243.toInt()), 0xFFFFF1CF.toInt(), true, .44f),
        Mood(intArrayOf(0xFF5FA8D8.toInt(), 0xFFA9D5EA.toInt(), 0xFFEAF4EC.toInt()), intArrayOf(0xFF86B39A.toInt(), 0xFF5F9A4B.toInt(), 0xFFD0B53C.toInt(), 0xFF3F7434.toInt()), 0xFFFFFBE8.toInt(), false, .2f),
        Mood(intArrayOf(0xFF07142E.toInt(), 0xFF123A63.toInt(), 0xFF2D7C93.toInt(), 0xFFF0B27A.toInt()), intArrayOf(0xFF1E4A66.toInt(), 0xFF12304B.toInt(), 0xFF081828.toInt()), 0xFFFFE6C2.toInt(), true, .5f),
        Mood(intArrayOf(0xFFF3C9B5.toInt(), 0xFFF8E3D0.toInt(), 0xFFFDF3E6.toInt()), intArrayOf(0xFFC9B7B8.toInt(), 0xFF9E8E9E.toInt(), 0xFF6A6682.toInt(), 0xFF3C4263.toInt()), 0xFFFFFFFF.toInt(), false, .3f),
        Mood(intArrayOf(0xFF1E7FB8.toInt(), 0xFF69C3DE.toInt(), 0xFFD8F1EF.toInt()), intArrayOf(0xFF4E9C9A.toInt(), 0xFF1D6E78.toInt(), 0xFFE6C48D.toInt()), 0xFFFFFFFF.toInt(), true, .24f),
    )

    private fun draw(c: Canvas, w: Float, h: Float, mood: Int) {
        val m = MOODS[mood]; val horizon = h * if (m.water) .6f else .5f; val random = Random(7 + mood)
        c.drawRect(0f, 0f, w, h, paint(Color.BLACK) { shader = LinearGradient(0f, 0f, 0f, horizon, m.sky, null, Shader.TileMode.CLAMP) })
        val sx = w * .64f; val sy = h * m.sunY; val r = minOf(w, h) * .055f
        c.drawCircle(sx, sy, r * 9, paint(Color.BLACK) { shader = RadialGradient(sx, sy, r * 9, intArrayOf(Shade.alpha(m.light, .75f), Shade.alpha(m.light, .2f), Shade.alpha(m.light, 0f)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) })
        c.drawCircle(sx, sy, r, paint(m.light))
        repeat(4) { val cy = h * (.08f + .09f * it) + random.nextFloat() * h * .03f; val cx = random.nextFloat() * w; val cw = w * (.22f + random.nextFloat() * .2f); c.drawOval(RectF(cx - cw, cy, cx + cw, cy + h * .012f), paint(Shade.alpha(m.light, .3f))) }
        fun ridge(base: Float, height: Float, rough: Float, seed: Int): Path {
            val p = Path(); val o = seed * 1.7f; p.moveTo(-2f, h + 2); var x = -2f
            while (x <= w + 4) { val u = x / maxOf(w, h) * 2 * PI.toFloat(); p.lineTo(x, base - height * (.5f + .32f * sin(u * 1.1f + o) + .2f * sin(u * 2.7f + o * 2.3f) + rough * .1f * sin(u * 9f + o * 5) + rough * .05f * sin(u * 23f + o * 3))); x += 4f }
            p.lineTo(w + 4, h + 2); p.close(); return p
        }
        val far = if (m.water) m.hills.dropLast(1) else m.hills.toList()
        far.forEachIndexed { i, col ->
            val f = i / far.size.toFloat(); val base = horizon + if (m.water) 0f else (h - horizon) * f * 1.05f
            val hh = h * (.24f - .05f * i); val p = ridge(base, hh, 1f, i + mood * 3)
            c.drawPath(p, paint(Color.BLACK) { shader = LinearGradient(0f, base - hh, 0f, base + h * .22f, Shade.mix(col, m.light, .12f), Shade.mix(col, if (m.water) col else m.light, if (m.water) 0f else .3f), Shader.TileMode.CLAMP) })
            // Fields in steps on the nearer hills.
            if (!m.water && i > 0) { c.save(); c.clipPath(p); for (k in 1..7) c.drawPath(ridge(base + h * .05f * k, hh * (1 - .06f * k), .4f, i + mood * 3), paint(Shade.alpha(if (k % 2 == 0) m.light else Color.BLACK, .07f))); c.restore() }
        }
        if (m.water) {
            c.drawRect(0f, horizon, w, h, paint(Color.BLACK) { shader = LinearGradient(0f, horizon, 0f, h, intArrayOf(Shade.mix(m.sky.last(), m.hills[0], .35f), Shade.mix(m.sky[m.sky.size / 2], m.hills.last(), .45f), m.hills.last()), null, Shader.TileMode.CLAMP) })
            repeat(46) { val f = random.nextFloat(); val y = horizon + (h - horizon) * f * f; val lw = r * (1.2f + 3f * f) * (.4f + random.nextFloat()); val x = sx + (random.nextFloat() - .5f) * r * (2 + 5 * f); c.drawRoundRect(RectF(x - lw, y, x + lw, y + 1.4f + 3 * f), 2f, 2f, paint(Shade.alpha(m.light, .5f - .3f * f))) }
            // A small sailing boat.
            val bx = w * .3f; val by = horizon + (h - horizon) * .4f; val s = minOf(w, h) * .075f; val dark = Shade.mix(m.hills[0], Color.BLACK, .55f)
            c.drawPath(Path().apply { moveTo(bx - s * .8f, by); lineTo(bx + s * .8f, by); lineTo(bx + s * .5f, by + s * .26f); lineTo(bx - s * .55f, by + s * .26f); close() }, paint(dark))
            c.drawPath(Path().apply { moveTo(bx + s * .04f, by - s * .1f); lineTo(bx + s * .04f, by - s * 1.5f); lineTo(bx + s * .72f, by - s * .1f); close() }, paint(Shade.mix(dark, m.light, .7f)))
            c.drawPath(Path().apply { moveTo(bx - s * .06f, by - s * .1f); lineTo(bx - s * .06f, by - s * 1.2f); lineTo(bx - s * .55f, by - s * .1f); close() }, paint(Shade.mix(dark, m.light, .5f)))
        }
    }
}
