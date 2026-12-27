package app.scai.core.camera

/**
 * Per-feature support of the camera control engine for the connected session (Phase 07).
 *
 * Two separate questions are answered:
 * 1. [SupportLevel]: what the camera reports on *this* connection, in *its current mode*. Derived only
 *    from the session's reported properties and capabilities, never from the model name.
 * 2. Hardware verification: whether the feature was confirmed on a physical body. No feature is
 *    verified yet ([FeatureSupport.hardwareVerified] is always false until evidence is recorded in the
 *    compatibility registry), so every row reads "NOT VERIFIED" as well.
 */
enum class SupportLevel {
    /** Reported and changeable now. */
    FULL,
    /** Reported but limited now: read-only in this mode, relative steps only, or only part of the setting. */
    PARTIAL,
    /** Not reported on this connection / in this mode, or SCAI has no verified command for it. */
    UNSUPPORTED,
}

enum class ControlModule { EXPOSURE, FOCUS, WHITE_BALANCE, PHOTO, VIDEO }

/**
 * A user-facing control feature. [props] are the properties that carry it (all must be present for
 * [SupportLevel.FULL]); [capability] is used instead when the feature is an operation, not a
 * property. [missingCommand] marks features SCAI cannot control because no documented or tested
 * command is known; they are never shown as controls.
 */
enum class ControlFeature(
    val label: String,
    val module: ControlModule,
    val props: List<PropId> = emptyList(),
    val capability: Capability? = null,
    val missingCommand: String? = null,
    /** With [capability]: the feature is only partly under SCAI's control even when reported. */
    val partialNote: String? = null,
) {
    EXPOSURE_MODE("Exposure mode (Auto / P / A / S / M)", ControlModule.EXPOSURE, listOf(PropId.EXPOSURE_MODE)),
    ISO("ISO", ControlModule.EXPOSURE, listOf(PropId.ISO)),
    APERTURE("Aperture", ControlModule.EXPOSURE, listOf(PropId.APERTURE)),
    SHUTTER("Shutter speed", ControlModule.EXPOSURE, listOf(PropId.SHUTTER)),
    EXPOSURE_COMP("Exposure compensation", ControlModule.EXPOSURE, listOf(PropId.EXPOSURE_COMP)),
    EXPOSURE_INDEX("Exposure index", ControlModule.EXPOSURE, listOf(PropId.EXPOSURE_INDEX)),
    METERING("Metering mode", ControlModule.EXPOSURE, listOf(PropId.METERING)),

    FOCUS_MODE("Focus mode (AF-S / AF-A / AF-C / DMF / MF, as offered)", ControlModule.FOCUS, listOf(PropId.FOCUS_MODE)),
    FOCUS_AREA("Focus area", ControlModule.FOCUS, listOf(PropId.FOCUS_AREA)),
    TOUCH_FOCUS("Focus point / touch-to-focus", ControlModule.FOCUS, capability = Capability.TOUCH_AF),
    MANUAL_FOCUS_DRIVE("Manual focus drive (near / far)", ControlModule.FOCUS, capability = Capability.MANUAL_FOCUS_DRIVE),
    AF_TRACKING("AF tracking sensitivity", ControlModule.FOCUS, listOf(PropId.AF_TRACKING)),
    FOCUS_MAGNIFIER("Focus magnifier", ControlModule.FOCUS, capability = Capability.FOCUS_MAGNIFY,
        partialNote = "the camera's magnifier is used as libgphoto2 documents it: with keys (0xD2CB/0xD2CC), whose state SCAI does not read back, or with the setting 0xD254 in protocol 3.00"),

    WHITE_BALANCE("White balance (Auto / presets)", ControlModule.WHITE_BALANCE, listOf(PropId.WHITE_BALANCE)),
    KELVIN("Colour temperature (Kelvin)", ControlModule.WHITE_BALANCE, listOf(PropId.COLOR_TEMP)),
    WB_SHIFT("White balance shift (A–B, G–M)", ControlModule.WHITE_BALANCE, listOf(PropId.WB_SHIFT_AB, PropId.WB_SHIFT_GM)),
    CUSTOM_WB_CAPTURE("Custom white balance capture", ControlModule.WHITE_BALANCE,
        missingCommand = "libgphoto2 names custom-WB capture controls (0xD2DF–0xD2E1) but documents no working sequence; a stored custom setting can still be selected when the camera lists it"),

    DRIVE_MODE("Drive mode (single / continuous / self-timer / bracket)", ControlModule.PHOTO, listOf(PropId.DRIVE_MODE)),
    IMAGE_QUALITY("Image quality / file format (as listed by the camera)", ControlModule.PHOTO, listOf(PropId.IMAGE_QUALITY)),
    IMAGE_SIZE("Image size", ControlModule.PHOTO, listOf(PropId.IMAGE_SIZE)),
    ASPECT_RATIO("Aspect ratio", ControlModule.PHOTO, listOf(PropId.ASPECT_RATIO)),

    MOVIE_FORMAT("Movie file format (recording format / codec family)", ControlModule.VIDEO, listOf(PropId.MOVIE_FORMAT)),
    MOVIE_RECORD_SETTING("Movie record setting (resolution, frame rate and bitrate as one Sony setting)", ControlModule.VIDEO, listOf(PropId.MOVIE_QUALITY)),
    PICTURE_PROFILE("Picture profile (S-Log etc. only when the camera names its values)", ControlModule.VIDEO, listOf(PropId.PICTURE_PROFILE)),
    MOVIE_RECORD("Start / stop recording", ControlModule.VIDEO, capability = Capability.MOVIE_RECORD),
    CINE_EI("Cine EI / base ISO", ControlModule.VIDEO,
        missingCommand = "no documented PTP property code for Cine EI or base ISO is known to SCAI"),
}

data class FeatureSupport(
    val feature: ControlFeature,
    val level: SupportLevel,
    val reason: String,
    /** True only when confirmed on a physical camera (none yet). */
    val hardwareVerified: Boolean = false,
)

object ControlSupport {
    /** Label prefix used for values whose meaning is undocumented (see `SonyProps`). */
    const val RAW_CODE_PREFIX = "Code "

    /** Evaluates every [ControlFeature] against what the session reports right now. */
    fun evaluate(properties: List<CameraProp>, capabilities: Set<Capability>): List<FeatureSupport> =
        ControlFeature.entries.map { f -> evaluate(f, properties, capabilities) }

    fun evaluate(f: ControlFeature, properties: List<CameraProp>, capabilities: Set<Capability>): FeatureSupport {
        f.missingCommand?.let { return FeatureSupport(f, SupportLevel.UNSUPPORTED, it) }
        f.capability?.let { c ->
            return if (c in capabilities) {
                f.partialNote?.let { FeatureSupport(f, SupportLevel.PARTIAL, "camera reports $c on this connection; $it") }
                    ?: FeatureSupport(f, SupportLevel.FULL, "camera reports $c on this connection")
            }
            else FeatureSupport(f, SupportLevel.UNSUPPORTED, "camera does not report $c on this connection")
        }
        val found = f.props.mapNotNull { id -> properties.firstOrNull { it.id == id } }
        if (found.isEmpty()) return FeatureSupport(f, SupportLevel.UNSUPPORTED, "not reported by the camera on this connection or in its current mode")
        val missing = f.props.filter { id -> found.none { it.id == id } }
        val readOnly = found.filter { !it.writable }
        val stepOnly = found.filter { it.writable && it.stepOnly }
        val noChoices = found.filter { it.writable && !it.stepOnly && it.options.isEmpty() && it.numericRange == null }
        // Values shown as raw codes ("Code 0x…") can be selected, but the user cannot tell what they mean.
        val rawCodes = found.filter { it.writable && it.options.isNotEmpty() && it.options.all { o -> o.label.startsWith(RAW_CODE_PREFIX) } }
        val limits = buildList {
            if (missing.isNotEmpty()) add("only part reported (missing ${missing.joinToString()})")
            if (readOnly.isNotEmpty()) add("read-only in the current mode: ${readOnly.joinToString { it.label }}")
            if (stepOnly.isNotEmpty()) add("relative steps only: ${stepOnly.joinToString { it.label }}")
            if (noChoices.isNotEmpty()) add("no list of values reported: ${noChoices.joinToString { it.label }}")
            if (rawCodes.isNotEmpty()) add("values are raw camera codes whose meaning is not documented: ${rawCodes.joinToString { it.label }}")
        }
        return if (limits.isEmpty()) FeatureSupport(f, SupportLevel.FULL, "reported and changeable (${found.size} of ${f.props.size} properties)")
        else FeatureSupport(f, SupportLevel.PARTIAL, limits.joinToString("; "))
    }

    /** Plain-text table for the diagnostics report. */
    fun report(properties: List<CameraProp>, capabilities: Set<Capability>): String = buildString {
        appendLine("Control support (this connection, current mode; hardware verification: NOT VERIFIED for every feature):")
        for (s in evaluate(properties, capabilities)) {
            appendLine("  ${s.level.name.padEnd(11)} ${s.feature.module.name.padEnd(13)} ${s.feature.label}: ${s.reason}")
        }
    }
}
