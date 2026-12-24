package app.scai.core.sony

/**
 * What one shutter press does in the camera's current drive mode, derived only from the drive
 * value the camera reports (codes as tabulated by libgphoto2, see [SonyValues]).
 *
 * @param frames exposures the camera takes for one press (each may yield RAW + JPEG objects)
 * @param holdShutter true when the camera only completes the set while the shutter is held
 *   (continuous exposure bracket); SCAI then holds the remote shutter until the set arrives
 */
data class DrivePlan(val frames: Int, val holdShutter: Boolean, val kind: Kind) {
    enum class Kind { SINGLE, CONTINUOUS, SELF_TIMER, SELF_TIMER_MULTI, BRACKET_CONTINUOUS, BRACKET_SINGLE, BRACKET_WB, BRACKET_DRO, UNKNOWN }
}

object SonyDrive {
    /** Exposure-bracket step codes (low byte); continuous = step, single = step − 1. */
    private val bracketSteps = setOf(0x37L, 0x57L, 0x77L, 0x11L, 0x21L, 0x31L)

    fun plan(raw: Long?): DrivePlan = when {
        raw == null -> DrivePlan(1, false, DrivePlan.Kind.UNKNOWN)
        raw == 0x0001L -> DrivePlan(1, false, DrivePlan.Kind.SINGLE)
        raw == 0x0002L || (raw in 0x8010L..0x8015L && raw != 0x8011L) -> DrivePlan(1, false, DrivePlan.Kind.CONTINUOUS)
        raw in setOf(0x8003L, 0x8004L, 0x8005L) -> DrivePlan(1, false, DrivePlan.Kind.SELF_TIMER)
        raw in setOf(0x8008L, 0x800CL, 0x800EL) -> DrivePlan(3, false, DrivePlan.Kind.SELF_TIMER_MULTI)
        raw in setOf(0x8009L, 0x800DL, 0x800FL) -> DrivePlan(5, false, DrivePlan.Kind.SELF_TIMER_MULTI)
        // WB / DRO bracket: one exposure (one press) produces three images.
        raw == 0x8018L || raw == 0x8028L -> DrivePlan(3, false, DrivePlan.Kind.BRACKET_WB)
        raw == 0x8019L || raw == 0x8029L -> DrivePlan(3, false, DrivePlan.Kind.BRACKET_DRO)
        (raw and 0xF000L) == 0x8000L && ((raw shr 8) and 0xFL) in setOf(3L, 5L, 9L) -> {
            val shots = ((raw shr 8) and 0xFL).toInt()
            val low = raw and 0xFFL
            when {
                low in bracketSteps -> DrivePlan(shots, true, DrivePlan.Kind.BRACKET_CONTINUOUS)
                (low + 1) in bracketSteps -> DrivePlan(1, false, DrivePlan.Kind.BRACKET_SINGLE)
                else -> DrivePlan(1, false, DrivePlan.Kind.UNKNOWN)
            }
        }
        else -> DrivePlan(1, false, DrivePlan.Kind.UNKNOWN)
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
