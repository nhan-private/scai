package app.scai.core.analysis

import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.ScopesSource
import kotlin.math.ln
import kotlin.math.pow

/**
 * The monitoring tools, one module each. Every tool reads real frame data (the decoded live-view
 * pixels at the processing resolution) — none of them draws a simulated trace.
 *
 * Conventions shared by all tools (documented in docs/MONITORING.md):
 *  - Pixels are 8-bit R'G'B' as decoded from the camera's JPEG / UVC stream (full range 0–255).
 *  - Luma is BT.709 Y' = 0.2126 R' + 0.7152 G' + 0.0722 B' (integer form, ±1 code value).
 *  - "IRE"/percent levels are percent of full scale (255 = 100 %), because camera live-view JPEGs
 *    are full range; there is no 16–235 legal range to map.
 */
enum class MonitorTool(val title: String) {
    HISTOGRAM("Histogram"), RGB_HISTOGRAM("RGB Histogram"), WAVEFORM("Waveform"), VECTORSCOPE("Vectorscope"),
    FALSE_COLOR("False Color"), ZEBRA("Zebra"), FOCUS_PEAKING("Focus Peaking"), LUT_PREVIEW("LUT preview"),
    LUT_MANAGEMENT("LUT management"), ANAMORPHIC("Anamorphic desqueeze"), EXPOSURE("Exposure monitoring"),
    MAGNIFICATION("Image magnification"), CLIP_WARNING("Highlight / shadow warning"), SHARPEN("Display sharpening");

    /** Whether the tool is switched on in [s] (management and magnification are always available). */
    fun enabled(s: MonitorSettings, lutLoaded: Boolean = true): Boolean = when (this) {
        HISTOGRAM -> s.histogram
        RGB_HISTOGRAM -> s.rgbHistogram
        WAVEFORM -> s.waveform
        VECTORSCOPE -> s.vectorscope
        FALSE_COLOR -> s.falseColor
        ZEBRA -> s.zebra
        FOCUS_PEAKING -> s.peaking
        LUT_PREVIEW -> s.lutFile != null && s.lutEnabled && lutLoaded
        LUT_MANAGEMENT, MAGNIFICATION -> true
        ANAMORPHIC -> s.anamorphic > 1.01f
        EXPOSURE -> s.exposureMeter
        CLIP_WARNING -> s.clipWarning
        SHARPEN -> s.sharpen > 0f
    }
}

/**
 * BT.709 luma of packed ARGB pixels (shared by all luma-based tools; computed once per frame).
 * 16-bit fixed-point coefficients (0.2126, 0.7152, 0.0722 × 65536) with rounding: within ±0.51
 * code of the exact value (the 0.4.0 8-bit truncating form was off by up to 1.2 codes).
 */
object LumaPlane {
    private const val KR = 13933; private const val KG = 46871; private const val KB = 4732 // sum 65536

    fun luma(c: Int): Int = (KR * ((c shr 16) and 0xFF) + KG * ((c shr 8) and 0xFF) + KB * (c and 0xFF) + 32768) shr 16

    fun compute(px: IntArray, n: Int, out: IntArray) = compute(px, 0, n, out)

    /** Luma of pixels [from] until [to] only (row bands can run on separate threads). */
    fun compute(px: IntArray, from: Int, to: Int, out: IntArray) {
        for (i in from until to) {
            val c = px[i]
            out[i] = (KR * ((c shr 16) and 0xFF) + KG * ((c shr 8) and 0xFF) + KB * (c and 0xFF) + 32768) shr 16
        }
    }
}

/** Luma and per-channel histograms (256 bins each). Buffers are owned by the caller. */
object HistogramTool {
    fun luma(luma: IntArray, n: Int, out: IntArray) {
        out.fill(0)
        for (i in 0 until n) out[luma[i]]++
    }

    fun rgb(px: IntArray, n: Int, r: IntArray, g: IntArray, b: IntArray) {
        r.fill(0); g.fill(0); b.fill(0)
        for (i in 0 until n) {
            val c = px[i]
            r[(c shr 16) and 0xFF]++; g[(c shr 8) and 0xFF]++; b[c and 0xFF]++
        }
    }
}

/**
 * Waveform monitor: for each output column, how many pixels of the corresponding image columns sit
 * at each level (0–255). Luma, RGB overlay or RGB parade. Output is an ARGB image
 * [width] × 256 (row 0 = 100 %), intensity proportional to pixel count.
 */
class WaveformTool {
    private var acc = IntArray(0)
    private var colMap = IntArray(0)
    private var mapW = -1
    private var mapWidth = -1

    fun render(px: IntArray, luma: IntArray, w: Int, h: Int, mode: ScopeMode, width: Int, out: IntArray) {
        val single = mode == ScopeMode.LUMA || mode == ScopeMode.RED || mode == ScopeMode.GREEN || mode == ScopeMode.BLUE
        val planes = if (single) 1 else 3
        val sz = width * 256 * planes
        if (acc.size != sz) acc = IntArray(sz)
        acc.fill(0)
        if (mapW != w || mapWidth != width) { colMap = IntArray(w) { it * width / w }; mapW = w; mapWidth = width }
        // Single R, G or B channel (Phase 10): the channel's own 8-bit value, no luma weighting.
        val shift = when (mode) { ScopeMode.RED -> 16; ScopeMode.GREEN -> 8; ScopeMode.BLUE -> 0; else -> -1 }
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val col = colMap[x]
                if (planes == 1) acc[col * 256 + (if (shift < 0) luma[row + x] else (px[row + x] shr shift) and 0xFF)]++
                else {
                    val c = px[row + x]
                    acc[col * 256 + ((c shr 16) and 0xFF)]++
                    acc[(width + col) * 256 + ((c shr 8) and 0xFF)]++
                    acc[(2 * width + col) * 256 + (c and 0xFF)]++
                }
            }
        }
        // Display gain: a column of h/width-scaled pixels at one level reaches full intensity.
        val perColumn = h.toFloat() * w / width
        val gain = (255f * 6f / perColumn).coerceIn(0.05f, 255f)
        when (mode) {
            ScopeMode.LUMA, ScopeMode.RED, ScopeMode.GREEN, ScopeMode.BLUE -> {
                val tint = when (mode) { ScopeMode.RED -> 0xFF5050; ScopeMode.GREEN -> 0x50FF6A; ScopeMode.BLUE -> 0x5A8CFF; else -> 0xDFFFE8 }
                for (col in 0 until width) for (lv in 0 until 256) {
                    val v = (acc[col * 256 + lv] * gain).toInt().coerceAtMost(255)
                    out[(255 - lv) * width + col] = if (v == 0) 0 else (v shl 24) or tint
                }
            }
            ScopeMode.RGB_OVERLAY -> for (col in 0 until width) for (lv in 0 until 256) {
                val r = (acc[col * 256 + lv] * gain).toInt().coerceAtMost(255)
                val g = (acc[(width + col) * 256 + lv] * gain).toInt().coerceAtMost(255)
                val b = (acc[(2 * width + col) * 256 + lv] * gain).toInt().coerceAtMost(255)
                val a = maxOf(r, g, b)
                out[(255 - lv) * width + col] = if (a == 0) 0 else (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            ScopeMode.RGB_PARADE -> {
                val third = width / 3
                for (ch in 0 until 3) for (c3 in 0 until third) for (lv in 0 until 256) {
                    // Each parade third shows the full image width of one channel, compressed 3:1.
                    var a = 0
                    for (k in 0 until 3) a += acc[(ch * width + (c3 * 3 + k).coerceAtMost(width - 1)) * 256 + lv]
                    val v = (a * gain / 3f).toInt().coerceAtMost(255)
                    val rgb = when (ch) { 0 -> 0xFF4D4D; 1 -> 0x4DFF6A; else -> 0x5A8CFF }
                    out[(255 - lv) * width + ch * third + c3] = if (v == 0) 0 else (v shl 24) or rgb
                }
                for (c in third * 3 until width) for (lv in 0 until 256) out[(255 - lv) * width + c] = 0
            }
        }
    }

    /** Raw counts of the last render (tests): pixels in output column [col] at [level] (luma mode). */
    fun count(col: Int, level: Int): Int = acc[col * 256 + level]
}

/**
 * Waveform graticule (Phase 10). The trace is always 8-bit code values 0–255 (row 0 = 255); the scale
 * only changes the labels: percent of full scale (0, 25, 50, 75, 100 %) or 8-bit codes (0, 64, 128,
 * 191, 255). Each line sits at code / 255 of the height, so a label and the trace agree exactly.
 */
object WaveformGraticule {
    /** (fraction of height from the bottom, label) for each graticule line. */
    fun lines(scale: app.scai.settings.WaveformScale): List<Pair<Float, String>> = when (scale) {
        app.scai.settings.WaveformScale.PERCENT -> listOf(0, 25, 50, 75, 100).map { it / 100f to "$it" }
        app.scai.settings.WaveformScale.CODE8 -> listOf(0, 64, 128, 191, 255).map { it / 255f to "$it" }
    }
}

/**
 * Vectorscope: BT.709 Cb/Cr of every (sampled) pixel plotted on a 256 × 256 plane (centre = no
 * chroma, edge = |Cb| or |Cr| of 0.5). 75 % colour bars land on [targets].
 */
class VectorscopeTool {
    private val acc = IntArray(256 * 256)

    /**
     * Accumulates every (sampled) pixel's BT.709 Cb/Cr into the 256 × 256 plane and, when [out] is not
     * null, renders it. [zoom] 2 magnifies the centre 2× for display only: the accumulator (and the
     * hue / saturation distributions derived from it) are always at 1×.
     */
    fun render(px: IntArray, w: Int, h: Int, out: IntArray?, zoom: Int = 1): Int {
        acc.fill(0)
        val step = if (w * h > 400_000) 2 else 1 // subsample both axes on large frames
        var samples = 0
        var y = 0
        while (y < h) {
            val row = y * w
            var x = 0
            while (x < w) {
                val c = px[row + x]
                // Same maths as [position], without allocating a Pair per pixel (Phase 06: this was
                // ~2.4 MB of garbage per analysed frame at 960 px).
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                val vx = (128 + ((-29 * r - 99 * g + 128 * b) shr 8)).coerceIn(0, 255)
                val vy = (128 - ((128 * r - 116 * g - 12 * b) shr 8)).coerceIn(0, 255)
                acc[vy * 256 + vx]++
                samples++
                x += step
            }
            y += step
        }
        if (out == null) return samples
        val gain = (180000f / samples.coerceAtLeast(1)).coerceIn(2f, 200f)
        for (i in 0 until 256 * 256) {
            val ox = i % 256; val oy = i / 256
            // Output pixel → accumulator cell (zoom about the centre).
            val cell = if (zoom == 2) (128 + (oy - 128) / 2) * 256 + (128 + (ox - 128) / 2) else i
            val v = (acc[cell] * gain).toInt().coerceAtMost(255)
            if (v == 0) { out[i] = 0; continue }
            val cb = (ox - 128) / 128f; val cr = (128 - oy) / 128f
            val r = (0.75f + 1.4f * cr).coerceIn(0.25f, 1f)
            val g = (0.75f - 0.34f * cb - 0.71f * cr).coerceIn(0.25f, 1f)
            val b = (0.75f + 1.77f * cb).coerceIn(0.25f, 1f)
            out[i] = (v shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
        }
        return samples
    }

    /**
     * Hue and saturation distributions of the last [render], from the accumulator (cost independent of
     * the frame size). Hue: [HUE_BINS] bins of 10° of the vectorscope angle (0° = +Cb axis, counter-
     * clockwise), pixels with saturation below [NEUTRAL_PERCENT] % are left out (no meaningful hue).
     * Saturation: [SAT_BINS] bins of 5 % of the vectorscope radius (100 % = scope edge, |Cb| or |Cr| =
     * 0.5); everything beyond 100 % lands in the last bin.
     */
    fun hueSaturation(hue: IntArray, sat: IntArray) {
        hue.fill(0); sat.fill(0)
        for (i in 0 until 256 * 256) {
            val n = acc[i]
            if (n == 0) continue
            val h = cellHue[i]
            if (h >= 0) hue[h] += n
            sat[cellSat[i]] += n
        }
    }
    fun count(x: Int, y: Int): Int = acc[y * 256 + x]

    companion object {
        const val HUE_BINS = 36
        const val SAT_BINS = 20
        const val NEUTRAL_PERCENT = 2.0

        /** Saturation of plane cell (x, y) in percent of the scope radius. */
        fun saturationPercent(x: Int, y: Int): Double { val dx = (x - 128).toDouble(); val dy = (128 - y).toDouble(); return kotlin.math.sqrt(dx * dx + dy * dy) / 128.0 * 100.0 }

        /** Vectorscope angle of plane cell (x, y) in degrees, 0..360 (0 = +Cb, counter-clockwise). */
        fun hueDegrees(x: Int, y: Int): Double = (Math.toDegrees(kotlin.math.atan2((128 - y).toDouble(), (x - 128).toDouble())) + 360.0) % 360.0

        private val cellHue = IntArray(256 * 256) { i ->
            val x = i % 256; val y = i / 256
            if (saturationPercent(x, y) < NEUTRAL_PERCENT) -1 else (hueDegrees(x, y) / (360.0 / HUE_BINS)).toInt().coerceIn(0, HUE_BINS - 1)
        }
        private val cellSat = IntArray(256 * 256) { i -> (saturationPercent(i % 256, i / 256) / (100.0 / SAT_BINS)).toInt().coerceIn(0, SAT_BINS - 1) }

        /** Plane position (x, y) of an R'G'B' colour: x = 128 + Cb·256, y = 128 − Cr·256 (BT.709). */
        fun position(r: Int, g: Int, b: Int): Pair<Int, Int> {
            val cb = (-29 * r - 99 * g + 128 * b) shr 8
            val cr = (128 * r - 116 * g - 12 * b) shr 8
            return (128 + cb).coerceIn(0, 255) to (128 - cr).coerceIn(0, 255)
        }

        /** 75 % colour bar targets (BT.709) as (name, x, y). */
        fun targets(): List<Triple<String, Float, Float>> = listOf(
            "R" to Triple(191, 0, 0), "Mg" to Triple(191, 0, 191), "B" to Triple(0, 0, 191),
            "Cy" to Triple(0, 191, 191), "G" to Triple(0, 191, 0), "Yl" to Triple(191, 191, 0),
        ).map { (name, rgb) -> val (x, y) = position(rgb.first, rgb.second, rgb.third); Triple(name, x.toFloat(), y.toFloat()) }
    }
}

/** False colour: exposure bands of luma (percent of full scale) mapped to fixed colours. */
object FalseColorTool {
    data class Band(val fromPercent: Int, val toPercent: Int, val color: Int, val label: String)

    private const val PURPLE = 0xFF6B2FA8.toInt(); private const val BLUE = 0xFF1D4ED8.toInt()
    private const val GREEN = 0xFF22C55E.toInt(); private const val PINK = 0xFFF472B6.toInt()
    private const val YELLOW = 0xFFFDE68A.toInt(); private const val RED = 0xFFEF4444.toInt()

    /** The Rec.709 (display-referred) scale, shown as a legend. Mid-tones outside a band keep their (dimmed) grey level. */
    val bands = listOf(
        Band(0, 2, PURPLE, "Crushed black"),
        Band(3, 9, BLUE, "Near black"),
        Band(38, 44, GREEN, "Mid grey (18%)"),
        Band(52, 58, PINK, "Skin / +1 stop"),
        Band(93, 97, YELLOW, "Near clip"),
        Band(98, 100, RED, "Clipped"),
    )

    private fun grey(l: Int) = (l * 0.85f).toInt().let { gl -> (0xFF shl 24) or (gl shl 16) or (gl shl 8) or gl }

    private val table = IntArray(256) { l ->
        val p = l * 100 / 255
        bands.firstOrNull { p in it.fromPercent..it.toPercent }?.color ?: grey(l)
    }

    /**
     * Phase 17.5: false colour for a **log or HLG camera signal** (scopes measuring the signal, before any
     * conversion). The Rec.709 bands above are display levels and land in the wrong place on a log signal
     * (S-Log3 +1 stop is ≈48 %, not 52–58 %). Following the method of ARRI's "LogC False Color" specification
     * (2025-02-04) — zones defined in scene-linear stops relative to 18 % grey and applied to the encoded
     * signal — each code value is decoded with the camera curve (Sony S-Log3 / BT.2100 HLG, see [ToneCurves])
     * and classified:
     *  - green: 18 % grey ± 1/6 stop; pink: +1 stop ± 1/6 stop (ARRI's LogC3 tables give about −0.15/+0.13 stop);
     *  - purple: no scene light (at or below the curve's black code);
     *  - red: the top of the 8-bit signal (253–255), i.e. the signal itself is clipped.
     * ARRI's yellow/blue zones depend on each sensor's clip point and noise floor, which Sony does not publish
     * per body, so they are not drawn for log signals rather than guessed.
     */
    private val logTables = HashMap<InputProfile, Pair<IntArray, List<Band>>>()

    private fun stopsOf(curve: InputProfile, l: Int): Double {
        val v = l / 255.0
        val lin = when (curve) {
            InputProfile.SLog3 -> ToneCurves.slog3ToLinear(v)
            InputProfile.Hlg -> ToneCurves.hlgToLinear(v)
            InputProfile.Rec709 -> if (v < 0.081) v / 4.5 else ((v + 0.099) / 1.099).pow(1 / 0.45)
        }
        return if (lin <= 0.001) Double.NEGATIVE_INFINITY else ln(lin / 0.18) / ln(2.0)
    }

    private fun build(curve: InputProfile): Pair<IntArray, List<Band>> {
        val zones = listOf(
            Triple(PURPLE, "No scene light (black)") { st: Double, l: Int -> st == Double.NEGATIVE_INFINITY && l < 128 },
            Triple(GREEN, "Mid grey (18%)") { st: Double, _: Int -> kotlin.math.abs(st) <= 1.0 / 6 },
            Triple(PINK, "+1 stop") { st: Double, _: Int -> kotlin.math.abs(st - 1.0) <= 1.0 / 6 },
            Triple(RED, "Signal clipped") { _: Double, l: Int -> l >= 253 },
        )
        val t = IntArray(256)
        val hit = HashMap<Int, IntArray>() // colour -> [min l, max l]
        for (l in 0 until 256) {
            val st = stopsOf(curve, l)
            val z = zones.lastOrNull { it.third(st, l) }
            t[l] = z?.first ?: grey(l)
            if (z != null) hit.getOrPut(z.first) { intArrayOf(l, l) }.let { it[0] = minOf(it[0], l); it[1] = maxOf(it[1], l) }
        }
        val legend = zones.mapNotNull { (c, label, _) -> hit[c]?.let { Band(it[0] * 100 / 255, it[1] * 100 / 255, c, label) } }
        return t to legend
    }

    private fun forCurve(curve: InputProfile) =
        if (curve == InputProfile.Rec709) table to bands else synchronized(logTables) { logTables.getOrPut(curve) { build(curve) } }

    /** Colour table for a signal encoded with [curve] (see [ExposureTool.curveFor]). */
    fun tableFor(curve: InputProfile): IntArray = forCurve(curve).first

    /** Legend for [curve]; percent ranges are 8-bit code ranges of each zone. */
    fun bandsFor(curve: InputProfile): List<Band> = forCurve(curve).second

    fun color(l: Int): Int = table[l]

    fun render(luma: IntArray, n: Int, out: IntArray) = render(luma, 0, n, out)

    /** Pixels [from] until [to] only. */
    fun render(luma: IntArray, from: Int, to: Int, out: IntArray, t: IntArray = table) { for (i in from until to) out[i] = t[luma[i]] }
}

/**
 * Zebra stripes on pixels at or above [highPercent] (and optionally at or below [lowPercent]).
 *
 * The stripes on highlights are dark: what they mark is bright, up to pure white, and white stripes (used until 0.7.1)
 * cannot be seen there. Their width follows the width of the picture, so they look alike at every size a camera sends.
 */
object ZebraTool {
    const val HIGH = 0xD9000000.toInt()
    const val LOW = 0xCC3D7BFF.toInt()

    /** One stripe and the gap after it, in pixels of a picture [w] pixels wide; the stripe takes 3 of 8 parts. */
    fun period(w: Int) = (w / 72).coerceAtLeast(8)

    /** Writes stripes into [overlay] (transparent elsewhere). [phase] (0 until [period]) moves the stripes. */
    fun render(luma: IntArray, w: Int, h: Int, highPercent: Int, lowPercent: Int, phase: Int, overlay: IntArray) =
        render(luma, w, h, highPercent, lowPercent, phase, overlay, 0, h)

    /** Rows [y0] until [y1] only. */
    fun render(luma: IntArray, w: Int, h: Int, highPercent: Int, lowPercent: Int, phase: Int, overlay: IntArray, y0: Int, y1: Int) {
        val hi = (highPercent * 255 + 50) / 100
        val lo = if (lowPercent > 0) (lowPercent * 255 + 50) / 100 else -1
        val period = period(w); val stripe = (period * 3 + 4) / 8
        for (y in y0 until minOf(y1, h)) {
            val row = y * w
            var at = (y + phase) % period
            for (x in 0 until w) {
                val l = luma[row + x]
                overlay[row + x] = if (at >= stripe) 0 else if (l >= hi) HIGH else if (l <= lo) LOW else 0
                if (++at == period) at = 0
            }
        }
    }
}

/**
 * Focus peaking: luma gradient (horizontal, vertical, diagonal central differences) above a
 * sensitivity-derived threshold, drawn in [color] over the overlay. Sensitivity 0 = only very hard
 * edges, 1 = soft edges too.
 *
 * Noise filter (Phase 09, default on): an edge pixel is drawn only when at least one of its eight
 * neighbours is an edge pixel too. Real edges are lines, so they keep their marks; sensor noise and
 * JPEG block artefacts that cross the threshold on single pixels are dropped. It needs the whole edge
 * mask first, so it runs as two passes ([mask], then [draw]).
 */
object PeakingTool {
    fun threshold(sensitivity: Float): Int = (110 - sensitivity.coerceIn(0f, 1f) * 85).toInt()

    /** Unfiltered single pass (every pixel above the threshold is marked). */
    fun render(luma: IntArray, w: Int, h: Int, sensitivity: Float, color: Int, overlay: IntArray) =
        render(luma, w, h, sensitivity, color, overlay, 0, h)

    /** Rows [y0] until [y1] only; reads luma of the neighbouring rows, so the whole luma plane must be ready. */
    fun render(luma: IntArray, w: Int, h: Int, sensitivity: Float, color: Int, overlay: IntArray, y0: Int, y1: Int) {
        val thr = threshold(sensitivity)
        val col = color or -0x1000000
        for (y in maxOf(1, y0) until minOf(h - 1, y1)) {
            val row = y * w
            for (x in 1 until w - 1) if (isEdge(luma, row + x, w, thr)) overlay[row + x] = col
        }
    }

    /** Both passes on one thread, with the noise filter. [mask] must hold w × h bytes. */
    fun renderFiltered(luma: IntArray, w: Int, h: Int, sensitivity: Float, color: Int, overlay: IntArray, mask: ByteArray) {
        mask(luma, w, h, sensitivity, mask, 0, h)
        draw(mask, w, h, color, overlay, 0, h)
    }

    /** Pass 1: edge mask of rows [y0] until [y1] (1 = above the threshold; border pixels are 0). */
    fun mask(luma: IntArray, w: Int, h: Int, sensitivity: Float, mask: ByteArray, y0: Int, y1: Int) {
        val thr = threshold(sensitivity)
        for (y in y0 until minOf(h, y1)) {
            val row = y * w
            if (y == 0 || y == h - 1) { mask.fill(0, row, row + w); continue }
            mask[row] = 0; mask[row + w - 1] = 0
            for (x in 1 until w - 1) mask[row + x] = if (isEdge(luma, row + x, w, thr)) 1 else 0
        }
    }

    /** Pass 2: draws mask pixels of rows [y0] until [y1] that have at least one edge neighbour. Needs the whole mask. */
    fun draw(mask: ByteArray, w: Int, h: Int, color: Int, overlay: IntArray, y0: Int, y1: Int) {
        val col = color or -0x1000000
        for (y in maxOf(1, y0) until minOf(h - 1, y1)) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                if (mask[i].toInt() == 0) continue
                val up = i - w; val dn = i + w
                if ((mask[up - 1] + mask[up] + mask[up + 1] + mask[i - 1] + mask[i + 1] + mask[dn - 1] + mask[dn] + mask[dn + 1]) > 0)
                    overlay[i] = col
            }
        }
    }

    private fun isEdge(luma: IntArray, i: Int, w: Int, thr: Int): Boolean {
        val gx = luma[i + 1] - luma[i - 1]
        val gy = luma[i + w] - luma[i - w]
        val gd = (abs(luma[i + w + 1] - luma[i - w - 1]) + abs(luma[i + w - 1] - luma[i - w + 1])) shr 1
        return Math.max(Math.max(abs(gx), abs(gy)), gd) > thr
    }

    /**
     * Branch-free |v| (Phase 14). The sign of a luma difference is data-dependent and unpredictable, and a
     * branching abs made the edge test's speed depend on what the JIT had seen before: 2 ms on one
     * thread when measured alone, 9–27 ms after other tests had run in the same JVM (host). Same result.
     */
    private fun abs(v: Int): Int { val m = v shr 31; return (v xor m) - m }
}

/**
 * Highlight and shadow warning: solid colour on every pixel at or above [highPercent] / at or below
 * [lowPercent] of full scale (luma). Unlike zebra (striped, at a user level such as 70 % skin or
 * 95 %), this marks clipping-risk areas in full so small specular clips are not missed between stripes.
 */
object ClipWarningTool {
    const val HIGH = 0xD9FF1744.toInt()
    const val LOW = 0xD92962FF.toInt()

    fun level(percent: Int) = (percent * 255 + 50) / 100

    /** Writes warnings into rows [y0] until [y1] of [overlay]; other pixels are left as they are. */
    fun render(luma: IntArray, w: Int, h: Int, highPercent: Int, lowPercent: Int, overlay: IntArray, y0: Int = 0, y1: Int = h) {
        val hi = level(highPercent)
        val lo = if (lowPercent > 0) level(lowPercent) else -1
        for (i in y0 * w until minOf(y1, h) * w) {
            val l = luma[i]
            if (l >= hi) overlay[i] = HIGH else if (l <= lo) overlay[i] = LOW
        }
    }
}

/**
 * Display sharpening (unsharp, 4-neighbour Laplacian): out = c + amount · (4c − up − down − left − right)
 * per channel, clamped. Amount 1 equals the classic 3 × 3 sharpen kernel. It works on the picture that
 * is shown only; the tools always measure the unsharpened pixels. It also amplifies JPEG block noise,
 * which is why it is off by default.
 */
object SharpenTool {
    /** Rows [y0] until [y1] of [dst] from [src] (the whole of [src] must be ready). Border pixels are copied. */
    fun apply(src: IntArray, dst: IntArray, w: Int, h: Int, amount: Float, y0: Int = 0, y1: Int = h) {
        val k = (amount.coerceIn(0f, 1f) * 256).toInt()
        for (y in y0 until minOf(h, y1)) {
            val row = y * w
            if (y == 0 || y == h - 1 || k == 0) { System.arraycopy(src, row, dst, row, w); continue }
            dst[row] = src[row]; dst[row + w - 1] = src[row + w - 1]
            for (x in 1 until w - 1) {
                val i = row + x
                val c = src[i]; val u = src[i - w]; val d = src[i + w]; val l = src[i - 1]; val r = src[i + 1]
                dst[i] = (c and -0x1000000) or
                    (ch(c, u, d, l, r, 16, k) shl 16) or (ch(c, u, d, l, r, 8, k) shl 8) or ch(c, u, d, l, r, 0, k)
            }
        }
    }

    private fun ch(c: Int, u: Int, d: Int, l: Int, r: Int, sh: Int, k: Int): Int {
        val cv = (c shr sh) and 0xFF
        val lap = 4 * cv - ((u shr sh) and 0xFF) - ((d shr sh) and 0xFF) - ((l shr sh) and 0xFF) - ((r shr sh) and 0xFF)
        val v = cv + ((k * lap + 128) shr 8)
        return if (v < 0) 0 else if (v > 255) 255 else v
    }
}

data class ExposureReading(
    /** Mean luma code value (0–255). */
    val meanLuma: Double,
    /** Stops relative to 18 % grey, from the average of linear light (see [ExposureTool]). */
    val evOffset: Double,
    val clippedPercent: Double,
    val crushedPercent: Double,
    /** Transfer curve used to linearise: "Rec.709", "S-Log3" or "HLG". */
    val curve: String,
)

/**
 * Exposure monitoring from the luma histogram: average **linear** light (each level linearised by
 * the signal's transfer curve, then averaged) relative to 18 % grey, plus clipped/crushed shares.
 * Averaging code values first would bias the meter (the curves are non-linear).
 */
object ExposureTool {
    private val tables = HashMap<InputProfile, DoubleArray>()

    private fun linear(profile: InputProfile): DoubleArray = synchronized(tables) {
        tables.getOrPut(profile) {
            DoubleArray(256) { l ->
                val v = l / 255.0
                when (profile) {
                    InputProfile.Rec709 -> if (v < 0.081) v / 4.5 else ((v + 0.099) / 1.099).pow(1 / 0.45)
                    InputProfile.SLog3 -> ToneCurves.slog3ToLinear(v).coerceAtLeast(0.0)
                    InputProfile.Hlg -> ToneCurves.hlgToLinear(v)
                }
            }
        }
    }

    fun measure(lumaHist: IntArray, n: Int, profile: InputProfile = InputProfile.Rec709): ExposureReading {
        val lin = linear(profile)
        var sum = 0L; var linSum = 0.0; var clipped = 0; var crushed = 0
        for (l in 0 until 256) {
            val c = lumaHist[l]
            if (c == 0) continue
            sum += c.toLong() * l
            linSum += c * lin[l]
            if (l >= 253) clipped += c else if (l <= 2) crushed += c
        }
        val count = n.coerceAtLeast(1)
        val meanLin = (linSum / count).coerceAtLeast(1e-5)
        return ExposureReading(sum.toDouble() / count, ln(meanLin / 0.18) / ln(2.0),
            clipped * 100.0 / count, crushed * 100.0 / count,
            when (profile) { InputProfile.Rec709 -> "Rec.709"; InputProfile.SLog3 -> "S-Log3"; InputProfile.Hlg -> "HLG" })
    }

    /** Curve used for exposure when the scopes measure [source] of a [profile] signal. */
    fun curveFor(source: ScopesSource, profile: InputProfile): InputProfile =
        if (source == ScopesSource.Signal) profile else InputProfile.Rec709
}
