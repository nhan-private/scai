package app.scai.core.analysis

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** Exact test images (ARGB) for validating the monitoring tools. */
object TestPatterns {
    fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** 75 % colour bars (white, yellow, cyan, green, magenta, red, blue), each [barW] wide. */
    val bars75 = listOf(
        "W" to Triple(191, 191, 191), "Yl" to Triple(191, 191, 0), "Cy" to Triple(0, 191, 191), "G" to Triple(0, 191, 0),
        "Mg" to Triple(191, 0, 191), "R" to Triple(191, 0, 0), "B" to Triple(0, 0, 191),
    )

    fun bars(barW: Int, h: Int): IntArray {
        val w = barW * bars75.size
        return IntArray(w * h) { i -> val (r, g, b) = bars75[(i % w) / barW].second; rgb(r, g, b) }
    }

    /** Horizontal grey ramp: column x has value x·255/(w−1). */
    fun ramp(w: Int, h: Int) = IntArray(w * h) { i -> val v = (i % w) * 255 / (w - 1); rgb(v, v, v) }

    /** Uniform grey patch. */
    fun patch(w: Int, h: Int, v: Int) = IntArray(w * h) { rgb(v, v, v) }

    /** Vertical edge at x = w/2 from [lo] to [hi], softened over [blur] pixels (0 = hard). */
    fun edge(w: Int, h: Int, lo: Int, hi: Int, blur: Int = 0) = IntArray(w * h) { i ->
        val x = i % w
        val t = if (blur == 0) (if (x < w / 2) 0f else 1f) else ((x - (w / 2 - blur / 2)).toFloat() / blur).coerceIn(0f, 1f)
        val v = (lo + (hi - lo) * t).roundToInt(); rgb(v, v, v)
    }

    fun noise(w: Int, h: Int, base: Int, amplitude: Int, seed: Int = 1): IntArray {
        val r = Random(seed)
        return IntArray(w * h) { val v = (base + r.nextInt(-amplitude, amplitude + 1)).coerceIn(0, 255); rgb(v, v, v) }
    }

    /** Exact BT.709 luma of 8-bit R'G'B' (reference for the integer implementation). */
    fun bt709Luma(r: Int, g: Int, b: Int) = 0.2126 * r + 0.7152 * g + 0.0722 * b

    /** Exact BT.709 Cb/Cr (−0.5..0.5) of 8-bit R'G'B'. */
    fun bt709CbCr(r: Int, g: Int, b: Int): Pair<Double, Double> {
        val y = bt709Luma(r, g, b) / 255.0
        return ((b / 255.0 - y) / 1.8556) to ((r / 255.0 - y) / 1.5748)
    }

    /** Rec.709 OETF: scene-linear (0..1) → 8-bit code. */
    fun rec709Code(linear: Double) = ((if (linear < 0.018) 4.5 * linear else 1.099 * linear.pow(0.45) - 0.099) * 255).roundToInt()
}
