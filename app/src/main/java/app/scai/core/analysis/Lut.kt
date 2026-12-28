package app.scai.core.analysis

import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.exp

enum class LutErrorKind {
    Empty, ReadFailed, TooLarge, LineTooLong, InvalidTitle, DuplicateKeyword, InvalidSize, InvalidDomain,
    KeywordAfterData, UnsupportedKeyword, InvalidData, MissingSize, WrongEntryCount, CombinedUnsupported,
}

class LutException(val kind: LutErrorKind, val line: Int = 0) : Exception("$kind at line $line")

/** A parsed .cube LUT (1D or 3D). Data is RGB floats, red varying fastest. */
class Lut(
    val title: String,
    val is3d: Boolean,
    val size: Int,
    private val data: FloatArray,
    private val domainMin: FloatArray,
    private val domainMax: FloatArray,
) {
    val kindLabel get() = if (is3d) "3D" else "1D"
    /** Input domain (DOMAIN_MIN / DOMAIN_MAX), per channel. */
    val domainLow: List<Float> get() = domainMin.toList()
    val domainHigh: List<Float> get() = domainMax.toList()
    /** Number of table entries (size³ for 3D). */
    val entries: Int get() = data.size / 3

    /**
     * 1D LUTs act per channel on 8-bit input, so the whole LUT reduces to three 256-entry tables
     * (computed with exactly the same interpolation and rounding); cached per intensity.
     */
    private class Tables(val k: Float, val t: Array<IntArray>)
    // One volatile reference holding the intensity together with its tables, so a band running on the
    // helper thread can never pair one intensity's key with another intensity's tables.
    @Volatile private var cached: Tables? = null

    private fun tables1d(k: Float): Array<IntArray> {
        cached?.takeIf { it.k == k }?.let { return it.t }
        val t = Array(3) { IntArray(256) }
        val probe = IntArray(256) { v -> (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        applyExact(probe, 256, k)
        for (v in 0 until 256) {
            val c = probe[v]
            t[0][v] = (c shr 16) and 0xFF; t[1][v] = (c shr 8) and 0xFF; t[2][v] = c and 0xFF
        }
        cached = Tables(k, t)
        return t
    }

    /** Applies the LUT to packed ARGB pixels in place, blended by [intensity] (0..1). */
    fun apply(px: IntArray, count: Int, intensity: Float) = apply(px, 0, count, intensity)

    /**
     * Pixels [from] until [to] only (Phase 10: two row bands run on two threads). Thread-safe for
     * disjoint ranges once [prepare] has run for this intensity (the 1D tables are built there).
     */
    fun apply(px: IntArray, from: Int, to: Int, intensity: Float) {
        if (intensity <= 0f) return
        if (!is3d) {
            val (tr, tg, tb) = tables1d(intensity.coerceAtMost(1f))
            for (i in from until to) {
                val c = px[i]
                px[i] = (c and -0x1000000) or (tr[(c shr 16) and 0xFF] shl 16) or (tg[(c shr 8) and 0xFF] shl 8) or tb[c and 0xFF]
            }
            return
        }
        val f = fast3d() ?: return applyExact(px, from, to, intensity)
        applyFast(f, px, from, to, intensity.coerceAtMost(1f))
    }

    /**
     * Fixed-point 3D path (Phase 10). Input is always 8-bit, so for each channel and each of the 256 codes
     * the grid offset and the interpolation fraction are precomputed once (exactly as [applyExact] computes
     * them, then quantised to 1/4096 of a cell); table values are stored as integers in 1/4096 units.
     * Trilinear interpolation then needs no float maths, clamping or division per pixel. Within 1 code of
     * [applyExact] (tested). Only built for LUTs up to [FAST_MAX_SIZE] points (memory); larger ones use
     * [applyExact].
     */
    private class Fast(val d: IntArray, val offR: IntArray, val offG: IntArray, val offB: IntArray,
                       val frR: IntArray, val frG: IntArray, val frB: IntArray, val sG: Int, val sB: Int)
    @Volatile private var fast: Fast? = null

    private fun fast3d(): Fast? {
        if (!is3d || size > FAST_MAX_SIZE) return null
        fast?.let { return it }
        synchronized(this) {
            fast?.let { return it }
            val n = size; val nm1 = (n - 1).toFloat()
            val d = IntArray(data.size) { i -> (data[i].coerceIn(-4f, 4f) * ONE + 0.5f).toInt() }
            val off = Array(3) { IntArray(256) }; val fr = Array(3) { IntArray(256) }
            val stride = intArrayOf(3, 3 * n, 3 * n * n)
            for (c in 0..2) {
                val sc = nm1 / (domainMax[c] - domainMin[c])
                for (v in 0 until 256) {
                    val fv = ((v * (1f / 255f) - domainMin[c]) * sc).coerceIn(0f, nm1)
                    val i = fv.toInt().coerceAtMost(n - 2)
                    off[c][v] = i * stride[c]
                    fr[c][v] = ((fv - i) * ONE + 0.5f).toInt().coerceIn(0, ONE)
                }
            }
            return Fast(d, off[0], off[1], off[2], fr[0], fr[1], fr[2], stride[1], stride[2]).also { fast = it }
        }
    }

    private fun applyFast(f: Fast, px: IntArray, from: Int, to: Int, intensity: Float) {
        val d = f.d; val sG = f.sG; val sB = f.sB
        val k = (intensity * 256f + 0.5f).toInt() // 0..256
        for (i in from until to) {
            val c = px[i]
            val r0 = (c shr 16) and 0xFF; val g0 = (c shr 8) and 0xFF; val b0 = c and 0xFF
            val base = f.offR[r0] + f.offG[g0] + f.offB[b0]
            val dr = f.frR[r0]; val dg = f.frG[g0]; val db = f.frB[b0]
            var r = lerp3(d, base, sG, sB, dr, dg, db)
            var g = lerp3(d, base + 1, sG, sB, dr, dg, db)
            var b = lerp3(d, base + 2, sG, sB, dr, dg, db)
            if (k < 256) {
                // Blend before clamping, as [applyExact] does (LUT values may lie outside 0..1).
                val sr = TO_UNITS[r0]; val sg = TO_UNITS[g0]; val sb = TO_UNITS[b0]
                r = sr + (((r - sr) * k) shr 8); g = sg + (((g - sg) * k) shr 8); b = sb + (((b - sb) * k) shr 8)
            }
            px[i] = (c and -0x1000000) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
        }
    }

    /** Trilinear interpolation in 1/4096 units; [p] = index of corner 000 for this channel. */
    private fun lerp3(d: IntArray, p: Int, sG: Int, sB: Int, dr: Int, dg: Int, db: Int): Int {
        val p010 = p + sG; val p001 = p + sB; val p011 = p001 + sG
        val c00 = d[p] + (((d[p + 3] - d[p]) * dr) shr 12)
        val c10 = d[p010] + (((d[p010 + 3] - d[p010]) * dr) shr 12)
        val c01 = d[p001] + (((d[p001 + 3] - d[p001]) * dr) shr 12)
        val c11 = d[p011] + (((d[p011 + 3] - d[p011]) * dr) shr 12)
        val c0 = c00 + (((c10 - c00) * dg) shr 12)
        val c1 = c01 + (((c11 - c01) * dg) shr 12)
        return c0 + (((c1 - c0) * db) shr 12)
    }

    private fun to8(v: Int): Int { val x = (v * 255 + ONE / 2) shr 12; return if (x < 0) 0 else if (x > 255) 255 else x }

    /** Builds the cached 1D tables / 3D fixed-point tables before banded use. */
    @Synchronized fun prepare(intensity: Float) { if (intensity <= 0f) return; if (is3d) fast3d() else tables1d(intensity.coerceAtMost(1f)) }

    /** Reference implementation (per-pixel interpolation); used for 3D LUTs and to build 1D tables. */
    internal fun applyExact(px: IntArray, count: Int, intensity: Float) = applyExact(px, 0, count, intensity)

    internal fun applyExact(px: IntArray, from: Int, to: Int, intensity: Float) {
        if (intensity <= 0f) return
        val n = size
        val nm1 = (n - 1).toFloat()
        val sr = nm1 / (domainMax[0] - domainMin[0]); val sg = nm1 / (domainMax[1] - domainMin[1]); val sb = nm1 / (domainMax[2] - domainMin[2])
        val inv255 = 1f / 255f
        val k = intensity
        for (i in from until to) {
            val c = px[i]
            val r0 = ((c shr 16) and 0xFF) * inv255
            val g0 = ((c shr 8) and 0xFF) * inv255
            val b0 = (c and 0xFF) * inv255
            var ro: Float; var go: Float; var bo: Float
            if (is3d) {
                val fr = ((r0 - domainMin[0]) * sr).coerceIn(0f, nm1)
                val fg = ((g0 - domainMin[1]) * sg).coerceIn(0f, nm1)
                val fb = ((b0 - domainMin[2]) * sb).coerceIn(0f, nm1)
                val ir = fr.toInt().coerceAtMost(n - 2); val ig = fg.toInt().coerceAtMost(n - 2); val ib = fb.toInt().coerceAtMost(n - 2)
                val dr = fr - ir; val dg = fg - ig; val db = fb - ib
                val nn = n * n
                val i000 = 3 * (ir + ig * n + ib * nn)
                val i100 = i000 + 3; val i010 = i000 + 3 * n; val i110 = i010 + 3
                val i001 = i000 + 3 * nn; val i101 = i001 + 3; val i011 = i001 + 3 * n; val i111 = i011 + 3
                ro = tri(data, 0, i000, i100, i010, i110, i001, i101, i011, i111, dr, dg, db)
                go = tri(data, 1, i000, i100, i010, i110, i001, i101, i011, i111, dr, dg, db)
                bo = tri(data, 2, i000, i100, i010, i110, i001, i101, i011, i111, dr, dg, db)
            } else {
                ro = lin1d(((r0 - domainMin[0]) * sr).coerceIn(0f, nm1), 0)
                go = lin1d(((g0 - domainMin[1]) * sg).coerceIn(0f, nm1), 1)
                bo = lin1d(((b0 - domainMin[2]) * sb).coerceIn(0f, nm1), 2)
            }
            if (k < 1f) { ro = r0 + (ro - r0) * k; go = g0 + (go - g0) * k; bo = b0 + (bo - b0) * k }
            val r = (ro * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = (go * 255f + 0.5f).toInt().coerceIn(0, 255)
            val b = (bo * 255f + 0.5f).toInt().coerceIn(0, 255)
            px[i] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun lin1d(f: Float, ch: Int): Float {
        val i = f.toInt().coerceAtMost(size - 2)
        val d = f - i
        return data[3 * i + ch] * (1 - d) + data[3 * (i + 1) + ch] * d
    }

    private fun tri(
        d: FloatArray, ch: Int, i000: Int, i100: Int, i010: Int, i110: Int, i001: Int, i101: Int, i011: Int, i111: Int,
        dr: Float, dg: Float, db: Float,
    ): Float {
        val c00 = d[i000 + ch] + (d[i100 + ch] - d[i000 + ch]) * dr
        val c10 = d[i010 + ch] + (d[i110 + ch] - d[i010 + ch]) * dr
        val c01 = d[i001 + ch] + (d[i101 + ch] - d[i001 + ch]) * dr
        val c11 = d[i011 + ch] + (d[i111 + ch] - d[i011 + ch]) * dr
        val c0 = c00 + (c10 - c00) * dg
        val c1 = c01 + (c11 - c01) * dg
        return c0 + (c1 - c0) * db
    }

    companion object {
        const val MAX_BYTES = 64 * 1024 * 1024
        /** Largest 3D LUT given the fixed-point path (65³ × 3 ints ≈ 3.3 MB); larger ones use the float path. */
        const val FAST_MAX_SIZE = 65
        private const val ONE = 4096
        /** 8-bit code → 1/4096 units. */
        private val TO_UNITS = IntArray(256) { (it * ONE + 127) / 255 }
        private const val MAX_LINE = 1024

        /** Parses a .cube file. Strict: refuses anything it cannot apply exactly. */
        fun parse(bytes: ByteArray): Lut {
            if (bytes.isEmpty()) throw LutException(LutErrorKind.Empty)
            if (bytes.size > MAX_BYTES) throw LutException(LutErrorKind.TooLarge)
            val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF") // UTF-8 byte-order mark
            var title = ""
            var titleSeen = false
            var size1 = 0; var size3 = 0
            var dMin = floatArrayOf(0f, 0f, 0f); var dMax = floatArrayOf(1f, 1f, 1f)
            var domainMinSeen = false; var domainMaxSeen = false
            val seen = HashSet<String>()
            var values: FloatArray? = null
            var count = 0
            var lineNo = 0
            for (raw in text.lineSequence()) {
                lineNo++
                if (raw.length > MAX_LINE) throw LutException(LutErrorKind.LineTooLong, lineNo)
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val first = line[0]
                if (first.isLetter()) {
                    val key = line.substringBefore(' ').substringBefore('\t').uppercase()
                    val rest = line.substring(key.length).trim()
                    if (values != null && count > 0) throw LutException(LutErrorKind.KeywordAfterData, lineNo)
                    if (!seen.add(key)) throw LutException(LutErrorKind.DuplicateKeyword, lineNo)
                    when (key) {
                        "TITLE" -> {
                            if (!(rest.length >= 2 && rest.startsWith('"') && rest.endsWith('"'))) throw LutException(LutErrorKind.InvalidTitle, lineNo)
                            title = rest.substring(1, rest.length - 1); titleSeen = true
                        }
                        "LUT_1D_SIZE" -> size1 = rest.toIntOrNull()?.takeIf { it in 2..65536 } ?: throw LutException(LutErrorKind.InvalidSize, lineNo)
                        "LUT_3D_SIZE" -> size3 = rest.toIntOrNull()?.takeIf { it in 2..256 } ?: throw LutException(LutErrorKind.InvalidSize, lineNo)
                        "DOMAIN_MIN" -> { dMin = triple(rest, lineNo); domainMinSeen = true }
                        "DOMAIN_MAX" -> { dMax = triple(rest, lineNo); domainMaxSeen = true }
                        "LUT_1D_INPUT_RANGE", "LUT_3D_INPUT_RANGE" -> {
                            val p = rest.split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }
                            if (p.size != 2) throw LutException(LutErrorKind.InvalidDomain, lineNo)
                            dMin = floatArrayOf(p[0], p[0], p[0]); dMax = floatArrayOf(p[1], p[1], p[1])
                        }
                        else -> throw LutException(LutErrorKind.UnsupportedKeyword, lineNo)
                    }
                    continue
                }
                if (size1 > 0 && size3 > 0) throw LutException(LutErrorKind.CombinedUnsupported, lineNo)
                if (values == null) {
                    val entries = when { size3 > 0 -> size3 * size3 * size3; size1 > 0 -> size1; else -> throw LutException(LutErrorKind.MissingSize, lineNo) }
                    values = FloatArray(entries * 3)
                }
                val t = triple(line, lineNo)
                if (count * 3 + 2 >= values.size) throw LutException(LutErrorKind.WrongEntryCount, lineNo)
                values[count * 3] = t[0]; values[count * 3 + 1] = t[1]; values[count * 3 + 2] = t[2]
                count++
            }
            if (titleSeen && title.isEmpty()) title = ""
            if (size1 == 0 && size3 == 0) throw if (count == 0 && values == null && seen.isEmpty()) LutException(LutErrorKind.Empty) else LutException(LutErrorKind.MissingSize)
            val v = values ?: throw LutException(LutErrorKind.Empty)
            if (count * 3 != v.size) throw LutException(LutErrorKind.WrongEntryCount)
            for (i in 0..2) if (dMin[i] >= dMax[i]) throw LutException(LutErrorKind.InvalidDomain)
            if (domainMinSeen != domainMaxSeen) { /* one side only is allowed; defaults apply */ }
            return Lut(title, size3 > 0, if (size3 > 0) size3 else size1, v, dMin, dMax)
        }

        private fun triple(s: String, lineNo: Int): FloatArray {
            val p = s.split(Regex("\\s+"))
            if (p.size != 3) throw LutException(LutErrorKind.InvalidData, lineNo)
            return FloatArray(3) { p[it].toFloatOrNull()?.takeIf { f -> f.isFinite() } ?: throw LutException(LutErrorKind.InvalidData, lineNo) }
        }
    }
}

/** Tone-curve conversions to Rec.709 for monitoring (tone only; no gamut transform). */
object ToneCurves {
    private fun rec709Oetf(l: Double): Double {
        val x = softClip(l)
        return if (x < 0.018) 4.5 * x else 1.099 * x.pow(0.45) - 0.099
    }

    /** Gentle highlight roll-off above 0.8 so S-Log3/HLG highlights do not hard clip. */
    private fun softClip(l: Double): Double {
        if (l <= 0.8) return l.coerceAtLeast(0.0)
        val over = l - 0.8
        return 0.8 + 0.2 * (1 - exp(-over / 0.2))
    }

    fun slog3ToLinear(v: Double): Double {
        val code = v * 1023.0
        return if (code >= 171.2102946929) 10.0.pow((code - 420.0) / 261.5) * (0.18 + 0.01) - 0.01
        else (code - 95.0) * 0.01125 / (171.2102946929 - 95.0)
    }

    fun hlgToLinear(v: Double): Double {
        val a = 0.17883277; val b = 0.28466892; val c = 0.55991073
        val e = if (v <= 0.5) v * v / 3.0 else (exp((v - c) / a) + b) / 12.0
        // Map HLG reference white (75 %, E≈0.265) to ~90 % SDR linear.
        return e / 0.265 * 0.9
    }

    /** 256-entry lookup table mapping an 8-bit code value to an 8-bit Rec.709 value. */
    fun table(profile: app.scai.settings.InputProfile): IntArray? = when (profile) {
        app.scai.settings.InputProfile.Rec709 -> null
        app.scai.settings.InputProfile.SLog3 -> IntArray(256) { (rec709Oetf(slog3ToLinear(it / 255.0)) * 255 + 0.5).toInt().coerceIn(0, 255) }
        app.scai.settings.InputProfile.Hlg -> IntArray(256) { (rec709Oetf(hlgToLinear(it / 255.0)) * 255 + 0.5).toInt().coerceIn(0, 255) }
    }

    fun applyTable(px: IntArray, count: Int, t: IntArray) {
        for (i in 0 until count) {
            val c = px[i]
            px[i] = (c and -0x1000000) or (t[(c shr 16) and 0xFF] shl 16) or (t[(c shr 8) and 0xFF] shl 8) or t[c and 0xFF]
        }
    }

    /** Estimated exposure offset (stops) of a mean display value relative to 18 % grey in Rec.709. */
    fun evFromMeanLuma(mean: Double): Double {
        val v = (mean / 255.0).coerceIn(1e-4, 1.0)
        val lin = if (v < 0.081) v / 4.5 else ((v + 0.099) / 1.099).pow(1 / 0.45)
        return ln(lin / 0.18) / ln(2.0)
    }

    @Suppress("unused") private fun f(x: Double) = floor(x)
}
