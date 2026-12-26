package app.scai.core.sony

import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.SonyAccess

/**
 * The four settings that a camera in protocol 2.00 does not take as a value: it only turns them up or down, like the dial on
 * the body. This says which values lie on the way and in which direction a value is. The rules are libgphoto2's (config.c:
 * _put_sony_value_, _put_Sony_ShutterSpeedMode2), which were tried on many Sony bodies: ISO goes along the camera's own list,
 * shutter speeds along the usual table, aperture and exposure compensation by size.
 */
internal object SonyNotches {
    /** At most this many turns for one change. */
    const val MAX_TURNS = 100

    fun applies(code: Int, level: Int): Boolean = level < SonyAccess.LEVEL_3 && code in codes
    private val codes = setOf(SonyCode.Iso, SonyCode.ShutterSpeed, SonyCode.FNumber, SonyCode.ExposureBias)

    /** The camera takes several notches at once for these; for the others libgphoto2 goes one by one. */
    fun canJump(code: Int): Boolean = code == SonyCode.Iso || code == SonyCode.ShutterSpeed

    /**
     * The values that can be chosen: the camera's own list or, when it only states between which limits it works, the usual
     * values between them. Empty when it says neither, as older bodies do for the shutter speed (0 to 4294967295).
     */
    fun scale(d: PtpPropDesc): List<PtpValue> {
        if (d.enumValues.isNotEmpty() || !d.isRange) return d.enumValues
        val min = d.rangeMin!!.asLong; val max = d.rangeMax!!.asLong
        val usual = when (d.code) {
            SonyCode.ShutterSpeed -> if (seconds(min) in SENSIBLE && seconds(max) in SENSIBLE) shutter.filter { s ->
                seconds(s) in minOf(seconds(min), seconds(max)) * 0.99..maxOf(seconds(min), seconds(max)) * 1.01 } else emptyList()
            SonyCode.FNumber -> if (min > 0 && max <= WIDEST_APERTURE_VALUE) aperture.filter { it in min..max } else emptyList()
            else -> emptyList()
        }
        if (usual.isEmpty()) return emptyList()
        // A lens can stand at a value that the table does not have.
        val now = d.current.asLong.takeIf { if (d.code == SonyCode.ShutterSpeed) seconds(it) in SENSIBLE else it in 1..WIDEST_APERTURE_VALUE }
        return (usual + listOfNotNull(now)).map { plain(d.code, it) }.distinct()
            .sortedBy { if (d.code == SonyCode.ShutterSpeed) -seconds(it) else it.toDouble() }.map { PtpValue.Num(it, d.dataType) }
    }

    /** One way of writing for shutter speeds, which come as 2/1 or 20/10: the shortest. */
    fun plain(code: Int, v: Long): Long {
        if (code != SonyCode.ShutterSpeed || num(v) == 0L || den(v) == 0L) return v
        var a = num(v); var b = den(v)
        while (b != 0L) { val rest = a % b; a = b; b = rest }
        return ((num(v) / a) shl 16) or (den(v) / a)
    }

    /** Notches from [now] to [target], positive for the direction the camera calls +1. 0 when it is there. */
    fun distance(d: PtpPropDesc, now: Long, target: Long): Int {
        if (plain(d.code, now) == plain(d.code, target)) return 0
        return when (d.code) {
            SonyCode.Iso -> {
                val list = d.enumValues.map { it.asLong }
                val from = list.indexOf(now); val to = list.indexOf(target)
                if (from >= 0 && to >= 0) to - from else if (isoRank(target) > isoRank(now)) 1 else -1
            }
            // Turning up makes the exposure shorter. Between two values of the table the nearer one counts.
            SonyCode.ShutterSpeed -> {
                val steps = shutterIndex(target) - shutterIndex(now)
                if (steps != 0) steps else if (seconds(target) < seconds(now)) 1 else -1
            }
            else -> if (target > now) 1 else -1
        }
    }

    /** AUTO has the highest number and comes first. */
    private fun isoRank(v: Long) = (v and 0xFFFFFF).let { if (it == 0xFFFFFFL) -1L else it }

    private fun shutterIndex(v: Long): Int {
        val s = seconds(v)
        return shutter.indices.minByOrNull { kotlin.math.abs(kotlin.math.ln(seconds(shutter[it]) / s)) } ?: 0
    }

    private fun num(v: Long) = (v shr 16) and 0xFFFF
    private fun den(v: Long) = v and 0xFFFF
    /** Bulb (0) is longer than any time. */
    private fun seconds(v: Long): Double = if (v == 0L) BULB else if (den(v) == 0L) 0.0 else num(v).toDouble() / den(v)
    private const val BULB = 65536.0
    private val SENSIBLE = 1.0 / 100_000..60.0
    private const val WIDEST_APERTURE_VALUE = 9_900L

    /** From slow to fast, as numerator shl 16 or denominator. */
    private val shutter: List<Long> =
        (listOf(30, 25, 20, 15, 13, 10, 8, 6, 5, 4).map { it to 1 } + listOf(32 to 10, 25 to 10, 2 to 1, 16 to 10, 13 to 10, 1 to 1, 8 to 10, 6 to 10, 5 to 10, 4 to 10) +
            listOf(3, 4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 50, 60, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000,
                2500, 3200, 4000, 5000, 6400, 8000, 10000, 12500, 16000, 20000, 25000, 32000).map { 1 to it })
            .map { (n, d) -> (n.toLong() shl 16) or d.toLong() }
    /** f-number × 100. */
    private val aperture: List<Long> = listOf(100, 110, 120, 140, 160, 180, 200, 220, 250, 280, 320, 350, 400, 450, 500, 560, 630, 710, 800, 900, 1000,
        1100, 1300, 1400, 1600, 1800, 2000, 2200, 2500, 2900, 3200, 3600, 4200, 4500, 5000, 5700, 6400).map { it.toLong() }
}
