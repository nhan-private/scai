package app.scai.core.analysis

import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode

/** Results of analysing one frame. Arrays are owned by the analyzer and reused between frames. */
class ScopeData(
    val lumaHist: IntArray,
    val rHist: IntArray,
    val gHist: IntArray,
    val bHist: IntArray,
    val histMax: Int,
    /** ARGB image, [waveW] × 256 (row 0 = 100 %). */
    val waveform: IntArray?,
    val waveW: Int,
    /** ARGB image, 256 × 256 centred on (128,128). */
    val vectorscope: IntArray?,
    val meanLuma: Double,
    val clippedPercent: Double,
    val crushedPercent: Double,
    val evOffset: Double,
)

/**
 * Real per-pixel analysis of the live camera image at the processing resolution.
 * Thread-confined: call [analyze] from one worker thread.
 */
class FrameAnalyzer {
    private var luma = IntArray(0)
    private val lumaHist = IntArray(256)
    private val rHist = IntArray(256)
    private val gHist = IntArray(256)
    private val bHist = IntArray(256)
    private var waveAcc = IntArray(0)
    private var waveImg = IntArray(0)
    private val vecAcc = IntArray(256 * 256)
    private val vecImg = IntArray(256 * 256)
    private var frame = 0

    /**
     * @param px source pixels (display-referred, after profile/LUT if the user chose to analyse those)
     * @param overlay output ARGB overlay (zebra / peaking / false colour), same size as [px]; may be null
     * @return scope data, or null if no scope or meter is enabled
     */
    fun analyze(px: IntArray, w: Int, h: Int, s: MonitorSettings, overlay: IntArray?, falseColorOut: IntArray?): ScopeData? {
        val n = w * h
        if (luma.size < n) luma = IntArray(n)
        frame++
        val needHist = s.histogram || s.exposureMeter
        val needWave = s.waveform
        val needVec = s.vectorscope
        if (needHist) { lumaHist.fill(0); rHist.fill(0); gHist.fill(0); bHist.fill(0) }
        val waveW = minOf(w, 360)
        if (needWave) {
            val sz = waveW * 256 * (if (s.scopeMode == ScopeMode.LUMA) 1 else 3)
            if (waveAcc.size != sz) { waveAcc = IntArray(sz); waveImg = IntArray(waveW * 256) }
            waveAcc.fill(0)
        }
        if (needVec) vecAcc.fill(0)
        val zebraHi = s.zebraLevel * 255 / 100
        val zebraLo = if (s.zebraLowLevel > 0) s.zebraLowLevel * 255 / 100 else -1
        val doZebra = s.zebra && overlay != null
        val doFalse = s.falseColor && falseColorOut != null
        val phase = (frame / 2) % 8
        var sum = 0L
        var clipped = 0
        var crushed = 0
        val stepVec = if (n > 400_000) 2 else 1

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val c = px[i]
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                val l = (54 * r + 183 * g + 19 * b) shr 8 // Rec.709 luma
                luma[i] = l
                sum += l
                if (l >= 253) clipped++ else if (l <= 2) crushed++
                if (needHist) { lumaHist[l]++; rHist[r]++; gHist[g]++; bHist[b]++ }
                if (needWave) {
                    val col = x * waveW / w
                    when (s.scopeMode) {
                        ScopeMode.LUMA -> waveAcc[col * 256 + l]++
                        else -> { waveAcc[col * 256 + r]++; waveAcc[(waveW + col) * 256 + g]++; waveAcc[(2 * waveW + col) * 256 + b]++ }
                    }
                }
                if (needVec && (x % stepVec == 0)) {
                    // BT.709 Cb/Cr scaled to ±128
                    val cb = (-29 * r - 99 * g + 128 * b) shr 8
                    val cr = (128 * r - 116 * g - 12 * b) shr 8
                    val vx = (128 + cb).coerceIn(0, 255); val vy = (128 - cr).coerceIn(0, 255)
                    vecAcc[vy * 256 + vx]++
                }
                if (overlay != null) {
                    overlay[i] = if (doZebra && (l >= zebraHi || (zebraLo >= 0 && l <= zebraLo)) && ((x + y + phase) and 7) < 3) {
                        if (l >= zebraHi) ZEBRA_HI else ZEBRA_LO
                    } else 0
                }
                if (doFalse) falseColorOut!![i] = falseColor(l)
            }
        }

        if (s.peaking && overlay != null) peaking(w, h, s.peakingSensitivity, s.peakingColor, overlay)

        if (!(needHist || needWave || needVec)) return null
        val mean = sum.toDouble() / n
        val wave = if (needWave) renderWave(waveW, s.scopeMode, h) else null
        val vec = if (needVec) renderVec(n / stepVec) else null
        return ScopeData(
            lumaHist.copyOf(), rHist.copyOf(), gHist.copyOf(), bHist.copyOf(),
            maxOf(lumaHist.max(), 1), wave, waveW, vec, mean,
            clipped * 100.0 / n, crushed * 100.0 / n, ToneCurves.evFromMeanLuma(mean),
        )
    }

    /** Focus peaking: central-difference gradient on luma with a sensitivity-derived threshold. */
    private fun peaking(w: Int, h: Int, sensitivity: Float, color: Int, overlay: IntArray) {
        val thr = (110 - sensitivity * 85).toInt()
        val col = color or -0x1000000
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val gx = luma[i + 1] - luma[i - 1]
                val gy = luma[i + w] - luma[i - w]
                val gd1 = luma[i + w + 1] - luma[i - w - 1]
                val gd2 = luma[i + w - 1] - luma[i - w + 1]
                val mag = maxOf(abs(gx), abs(gy), (abs(gd1) + abs(gd2)) shr 1)
                if (mag > thr) overlay[i] = col
            }
        }
    }

    private fun abs(v: Int) = if (v < 0) -v else v

    private fun renderWave(waveW: Int, mode: ScopeMode, h: Int): IntArray {
        // Gain so a column with uniform content saturates gracefully.
        val gain = (2200f / h).coerceIn(1f, 40f)
        val img = waveImg
        when (mode) {
            ScopeMode.LUMA -> for (col in 0 until waveW) for (lv in 0 until 256) {
                val v = (waveAcc[col * 256 + lv] * gain).toInt().coerceAtMost(255)
                img[(255 - lv) * waveW + col] = if (v == 0) 0 else (v shl 24) or 0xDFFFE8
            }
            ScopeMode.RGB_OVERLAY -> for (col in 0 until waveW) for (lv in 0 until 256) {
                val r = (waveAcc[col * 256 + lv] * gain).toInt().coerceAtMost(255)
                val g = (waveAcc[(waveW + col) * 256 + lv] * gain).toInt().coerceAtMost(255)
                val b = (waveAcc[(2 * waveW + col) * 256 + lv] * gain).toInt().coerceAtMost(255)
                val a = maxOf(r, g, b)
                img[(255 - lv) * waveW + col] = if (a == 0) 0 else (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            ScopeMode.RGB_PARADE -> {
                val third = waveW / 3
                for (ch in 0 until 3) for (c3 in 0 until third) for (lv in 0 until 256) {
                    // Each parade third shows the full width of one channel, compressed 3:1.
                    var acc = 0
                    for (k in 0 until 3) acc += waveAcc[(ch * waveW + (c3 * 3 + k).coerceAtMost(waveW - 1)) * 256 + lv]
                    val v = (acc * gain / 2).toInt().coerceAtMost(255)
                    val rgb = when (ch) { 0 -> 0xFF4D4D; 1 -> 0x4DFF6A; else -> 0x5A8CFF }
                    img[(255 - lv) * waveW + ch * third + c3] = if (v == 0) 0 else (v shl 24) or rgb
                }
            }
        }
        return img.copyOf()
    }

    private fun renderVec(samples: Int): IntArray {
        val gain = (180000f / samples.coerceAtLeast(1)).coerceIn(2f, 200f)
        for (y in 0 until 256) for (x in 0 until 256) {
            val v = (vecAcc[y * 256 + x] * gain).toInt().coerceAtMost(255)
            if (v == 0) { vecImg[y * 256 + x] = 0; continue }
            // Tint each point with its hue so the trace reads like a colour vectorscope.
            val cb = (x - 128) / 128f; val cr = (128 - y) / 128f
            val r = (0.75f + 1.4f * cr).coerceIn(0.25f, 1f)
            val g = (0.75f - 0.34f * cb - 0.71f * cr).coerceIn(0.25f, 1f)
            val b = (0.75f + 1.77f * cb).coerceIn(0.25f, 1f)
            vecImg[y * 256 + x] = (v shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
        }
        return vecImg.copyOf()
    }

    companion object {
        private const val ZEBRA_HI = 0xE6FFFFFF.toInt()
        private const val ZEBRA_LO = 0xCC3D7BFF.toInt()

        /** IRE bands → colours; mid-tones keep their grey level so the image stays readable. */
        fun falseColor(l: Int): Int {
            val ire = l * 100 / 255
            return when {
                ire < 3 -> 0xFF6B2FA8.toInt()      // crushed black
                ire < 10 -> 0xFF1D4ED8.toInt()     // near black
                ire in 38..44 -> 0xFF22C55E.toInt() // 18 % grey
                ire in 52..58 -> 0xFFF472B6.toInt() // skin / +1 stop
                ire in 93..97 -> 0xFFFDE68A.toInt() // highlights approaching clip
                ire > 97 -> 0xFFEF4444.toInt()      // clipped
                else -> { val gl = (l * 0.85f).toInt(); (0xFF shl 24) or (gl shl 16) or (gl shl 8) or gl }
            }
        }

        /** Vectorscope target positions (75 % bars, BT.709) as (x, y) in 0..255 space. */
        fun vectorTargets(): List<Triple<String, Float, Float>> = listOf(
            "R" to Triple(191, 0, 0), "Mg" to Triple(191, 0, 191), "B" to Triple(0, 0, 191),
            "Cy" to Triple(0, 191, 191), "G" to Triple(0, 191, 0), "Yl" to Triple(191, 191, 0),
        ).map { (name, rgb) ->
            val (r, g, b) = rgb
            val cb = (-29 * r - 99 * g + 128 * b) shr 8
            val cr = (128 * r - 116 * g - 12 * b) shr 8
            Triple(name, 128f + cb, 128f - cr)
        }
    }
}
