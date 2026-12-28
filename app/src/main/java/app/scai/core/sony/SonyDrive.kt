package app.scai.core.sony

/**
 * What one shutter press does in the camera's current drive mode, derived only from the drive
 * value the camera reports (codes as tabulated by libgphoto2, see [SonyFormat]).
 *
 * @param frames exposures the camera takes for one press (each may yield RAW + JPEG objects)
 * @param holdShutter true when the camera only completes the set while the shutter is held
 *   (continuous exposure bracket); SCAI then holds the remote shutter until the set arrives
 */
data class DrivePlan(val frames: Int, val holdShutter: Boolean, val kind: Kind) {
    enum class Kind { SINGLE, CONTINUOUS, SELF_TIMER, SELF_TIMER_MULTI, BRACKET_CONTINUOUS, BRACKET_SINGLE, BRACKET_WB, BRACKET_DRO, UNKNOWN }
}

/**
 * One set of the exposure bracket: [frames] pictures, [step] EV apart. [oneSided] is 0 for the usual sets around the measured
 * exposure, +1 or −1 for the pairs that newer bodies offer (one picture as measured, one brighter or darker).
 */
class ExposureBracket(val code: Long, val continuous: Boolean, val step: String, val frames: Int, val oneSided: Int = 0)

object SonyDrive {
    /**
     * Exposure brackets as libgphoto2 tabulates them (config.c, sony3_capturemode and capture_mode). Low byte: the step of a
     * continuous set, one less for a set that takes a press per picture, eight more for a pair towards minus.
     */
    val brackets: List<ExposureBracket> = buildList {
        val steps = listOf("0.3" to 0x37L, "0.5" to 0x57L, "0.7" to 0x77L, "1.0" to 0x11L, "1.3" to 0x41L, "1.5" to 0x61L, "1.7" to 0x81L,
            "2.0" to 0x21L, "2.3" to 0x51L, "2.5" to 0x71L, "2.7" to 0x91L, "3.0" to 0x31L)
        for ((step, low) in steps) for (continuous in listOf(true, false)) {
            val c = if (continuous) low else low - 1
            for (frames in listOf(3, 5, 7, 9)) if (frames <= 5 || step.toDouble() <= if (frames == 7) 2.0 else 1.0)
                add(ExposureBracket(0x8000L or (frames.toLong() shl 8) or c, continuous, step, frames))
            add(ExposureBracket(0xC200L or c, continuous, step, 2, oneSided = 1))
            add(ExposureBracket(0xC200L or (c + 8), continuous, step, 2, oneSided = -1))
        }
    }
    private val bracketByCode = brackets.associateBy { it.code }

    /** The drive mode itself: 3.00 sends 32 bits and puts the kind (continuous, self-timer, bracket…) in the upper half. */
    fun code(raw: Long): Long = raw and 0xFFFF

    fun plan(raw: Long?): DrivePlan = when (val code = code(raw ?: 0L)) {
        0x0001L -> DrivePlan(1, false, DrivePlan.Kind.SINGLE)
        0x0002L, in 0x8010L..0x8017L, in 0x8030L..0x8032L -> DrivePlan(1, false, DrivePlan.Kind.CONTINUOUS)
        0x8003L, 0x8004L, 0x8005L -> DrivePlan(1, false, DrivePlan.Kind.SELF_TIMER)
        0x8008L, 0x800CL, 0x800EL -> DrivePlan(3, false, DrivePlan.Kind.SELF_TIMER_MULTI)
        0x8009L, 0x800DL, 0x800FL -> DrivePlan(5, false, DrivePlan.Kind.SELF_TIMER_MULTI)
        // WB / DRO bracket: one exposure (one press) produces three images.
        0x8018L, 0x8028L -> DrivePlan(3, false, DrivePlan.Kind.BRACKET_WB)
        0x8019L, 0x8029L -> DrivePlan(3, false, DrivePlan.Kind.BRACKET_DRO)
        else -> bracketByCode[code]?.let {
            if (it.continuous) DrivePlan(it.frames, true, DrivePlan.Kind.BRACKET_CONTINUOUS) else DrivePlan(1, false, DrivePlan.Kind.BRACKET_SINGLE)
        } ?: DrivePlan(1, false, DrivePlan.Kind.UNKNOWN)
    }

    /** Exposure time in ms from Sony's shutter value (numerator << 16 | denominator); null for Bulb/unknown. */
    fun exposureMs(raw: Long?): Long? {
        if (raw == null || raw == 0L) return null
        val num = (raw shr 16) and 0xFFFFL; val den = raw and 0xFFFFL
        if (num == 0L || den == 0L) return null
        return num * 1000 / den
    }

    /**
     * How long the shutter stays held, or the drain keeps waiting, with no new image before SCAI
     * decides the set is complete: at least 1.5 s, and longer than two exposures.
     */
    fun quietMs(exposureMs: Long?): Long = maxOf(1500L, 2 * (exposureMs ?: 0L) + 1000L)
}
