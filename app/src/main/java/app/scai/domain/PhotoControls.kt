package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag

enum class PhotoSection(val title: String) {
    MODE("Exposure mode"), EXPOSURE("Exposure"), FOCUS("Focus"), WHITE_BALANCE("White balance"),
    METERING_DRO("Metering & dynamic range"), DRIVE("Drive"),
}

/** SCALE: ordered values with prev/next and a slider. CHOICE: a set of modes. */
enum class ControlKind { SCALE, CHOICE }

/** The photography settings SCAI presents, in display order. */
enum class PhotoSetting(val propId: PropId, val title: String, val section: PhotoSection, val kind: ControlKind) {
    EXPOSURE_MODE(PropId.EXPOSURE_MODE, "Exposure mode", PhotoSection.MODE, ControlKind.CHOICE),
    ISO(PropId.ISO, "ISO", PhotoSection.EXPOSURE, ControlKind.SCALE),
    APERTURE(PropId.APERTURE, "Aperture", PhotoSection.EXPOSURE, ControlKind.SCALE),
    SHUTTER(PropId.SHUTTER, "Shutter speed", PhotoSection.EXPOSURE, ControlKind.SCALE),
    EXPOSURE_COMP(PropId.EXPOSURE_COMP, "Exposure compensation", PhotoSection.EXPOSURE, ControlKind.SCALE),
    EXPOSURE_INDEX(PropId.EXPOSURE_INDEX, "Exposure index (EI)", PhotoSection.EXPOSURE, ControlKind.SCALE),
    FOCUS_MODE(PropId.FOCUS_MODE, "Focus mode", PhotoSection.FOCUS, ControlKind.CHOICE),
    FOCUS_AREA(PropId.FOCUS_AREA, "Focus area", PhotoSection.FOCUS, ControlKind.CHOICE),
    WHITE_BALANCE(PropId.WHITE_BALANCE, "White balance", PhotoSection.WHITE_BALANCE, ControlKind.CHOICE),
    COLOR_TEMP(PropId.COLOR_TEMP, "Colour temperature", PhotoSection.WHITE_BALANCE, ControlKind.SCALE),
    WB_SHIFT_AB(PropId.WB_SHIFT_AB, "WB shift A–B", PhotoSection.WHITE_BALANCE, ControlKind.SCALE),
    WB_SHIFT_GM(PropId.WB_SHIFT_GM, "WB shift G–M", PhotoSection.WHITE_BALANCE, ControlKind.SCALE),
    METERING(PropId.METERING, "Metering mode", PhotoSection.METERING_DRO, ControlKind.CHOICE),
    DRO(PropId.DRO, "DRO / Auto HDR", PhotoSection.METERING_DRO, ControlKind.CHOICE),
    DRIVE_MODE(PropId.DRIVE_MODE, "Drive mode", PhotoSection.DRIVE, ControlKind.CHOICE),
}

enum class Availability {
    /** The camera accepts changes now. */
    ADJUSTABLE,
    /** Reported but not changeable now (e.g. aperture in S mode); the value is still live. */
    READ_ONLY,
    /** Not in effect (e.g. Kelvin when white balance is not "colour temperature"). */
    INACTIVE,
}

data class OptionGroup(val title: String, val options: List<PropOption>)

data class PhotoControl(
    val setting: PhotoSetting,
    val prop: CameraProp,
    val availability: Availability,
    /** Why the control is read-only/inactive, or a hint (null when adjustable without remarks). */
    val note: String?,
    /** Values a slider / prev / next moves through (Auto excluded). */
    val scale: List<PropOption>,
    /** Position of the current value in [scale], −1 if the current value is not on it (e.g. AUTO). */
    val index: Int,
    val canPrev: Boolean,
    val canNext: Boolean,
    val showSlider: Boolean,
    /** The camera's Auto value for this setting (ISO AUTO, Auto WB), when offered. */
    val autoOption: PropOption?,
    val isAuto: Boolean,
    /** For CHOICE settings: the camera's values grouped by meaning (e.g. drive categories). */
    val groups: List<OptionGroup>,
    /** Standard modes this camera does NOT offer (information only; never selectable). */
    val notOffered: List<String>,
) {
    val adjustable: Boolean get() = availability == Availability.ADJUSTABLE
    val code: String get() = prop.code
}

/**
 * Builds the photography controls from the camera's reported properties (pure, unit-tested).
 * Only settings the camera reports appear; only values the camera offers are selectable.
 */
object PhotoControls {
    const val SLIDER_MIN_VALUES = 5

    fun build(props: List<CameraProp>): List<PhotoControl> {
        val byId = props.groupBy { it.id }
        val expo = byId[PropId.EXPOSURE_MODE]?.firstOrNull()?.currentTag
        val wb = byId[PropId.WHITE_BALANCE]?.firstOrNull()
        return PhotoSetting.entries.mapNotNull { s ->
            val p = byId[s.propId]?.firstOrNull() ?: return@mapNotNull null
            control(s, p, expo, wb)
        }
    }

    private fun control(s: PhotoSetting, p: CameraProp, expoTag: String?, wb: CameraProp?): PhotoControl {
        val auto = when (s) {
            PhotoSetting.ISO -> p.options.firstOrNull { it.tag == ValueTag.ISO_AUTO }
            PhotoSetting.WHITE_BALANCE -> p.options.firstOrNull { it.tag == ValueTag.WB_AUTO }
            else -> null
        }
        val isAuto = auto != null && p.currentKey == auto.key
        val scale = if (s.kind == ControlKind.SCALE) p.options.filter { it.key != auto?.key } else p.options
        val index = scale.indexOfFirst { it.key == p.currentKey }

        var availability = when {
            !p.enabled -> Availability.INACTIVE
            !p.writable -> Availability.READ_ONLY
            else -> Availability.ADJUSTABLE
        }
        var note: String? = when (availability) {
            Availability.INACTIVE -> "Disabled by the camera in its current mode"
            Availability.READ_ONLY -> readOnlyReason(s, expoTag)
            Availability.ADJUSTABLE -> null
        }
        // Kelvin only applies with colour-temperature white balance (when the WB value is known).
        if (s == PhotoSetting.COLOR_TEMP && wb?.currentTag != null && wb.currentTag != ValueTag.WB_COLOR_TEMP) {
            availability = Availability.INACTIVE
            note = "Choose colour-temperature white balance to set Kelvin"
        }
        if (availability == Availability.ADJUSTABLE && isAuto && s.kind == ControlKind.SCALE) note = "Auto — turn Auto off to choose a value"

        val steppable = availability == Availability.ADJUSTABLE && (!isAuto || s.kind == ControlKind.CHOICE)
        val canPrev = steppable && (p.stepOnly || index > 0)
        val canNext = steppable && (p.stepOnly || (index >= 0 && index < scale.lastIndex))
        return PhotoControl(
            setting = s, prop = p, availability = availability, note = note, scale = scale, index = index,
            canPrev = canPrev, canNext = canNext,
            showSlider = s.kind == ControlKind.SCALE && scale.size >= SLIDER_MIN_VALUES && !p.stepOnly,
            autoOption = auto, isAuto = isAuto,
            groups = if (s.kind == ControlKind.CHOICE) groups(s, p.options) else emptyList(),
            notOffered = notOffered(s, p.options),
        )
    }

    private fun readOnlyReason(s: PhotoSetting, expo: String?): String = when {
        s == PhotoSetting.APERTURE && (expo == ValueTag.EXPO_P || expo == ValueTag.EXPO_S || expo == ValueTag.EXPO_AUTO) ->
            "Set by the camera in ${modeName(expo)} mode"
        s == PhotoSetting.SHUTTER && (expo == ValueTag.EXPO_P || expo == ValueTag.EXPO_A || expo == ValueTag.EXPO_AUTO) ->
            "Set by the camera in ${modeName(expo)} mode"
        s == PhotoSetting.EXPOSURE_MODE -> "Changed on the camera (mode dial or MENU)"
        else -> "The camera does not allow changing this now"
    }

    private fun modeName(tag: String?) = when (tag) {
        ValueTag.EXPO_P -> "P"; ValueTag.EXPO_A -> "A"; ValueTag.EXPO_S -> "S"; ValueTag.EXPO_M -> "M"; else -> "Auto"
    }

    private val driveGroups = listOf(
        ValueTag.DRIVE_SINGLE to "Single shooting", ValueTag.DRIVE_CONTINUOUS to "Continuous shooting",
        ValueTag.DRIVE_SELF_TIMER to "Self-timer", ValueTag.DRIVE_BRACKET_EXPOSURE to "Exposure bracketing",
        ValueTag.DRIVE_BRACKET_WB to "White balance bracketing", ValueTag.DRIVE_BRACKET_DRO to "DRO bracketing",
    )

    private fun groups(s: PhotoSetting, options: List<PropOption>): List<OptionGroup> {
        if (s != PhotoSetting.DRIVE_MODE) return listOf(OptionGroup("", options))
        val out = driveGroups.mapNotNull { (tag, title) ->
            options.filter { it.tag == tag }.takeIf { it.isNotEmpty() }?.let { OptionGroup(title, it) }
        }
        val other = options.filter { o -> driveGroups.none { it.first == o.tag } }
        return if (other.isEmpty()) out else out + OptionGroup("Other modes reported by the camera", other)
    }

    /** Expected standard modes per setting (by tag) and their display names. */
    private val expected: Map<PhotoSetting, List<Pair<String, String>>> = mapOf(
        PhotoSetting.EXPOSURE_MODE to listOf(ValueTag.EXPO_P to "P", ValueTag.EXPO_A to "A", ValueTag.EXPO_S to "S", ValueTag.EXPO_M to "M"),
        PhotoSetting.FOCUS_MODE to listOf(ValueTag.FOCUS_AFS to "AF-S", ValueTag.FOCUS_AFA to "AF-A", ValueTag.FOCUS_AFC to "AF-C",
            ValueTag.FOCUS_DMF to "DMF", ValueTag.FOCUS_MF to "MF"),
        PhotoSetting.WHITE_BALANCE to listOf(ValueTag.WB_AUTO to "Auto", ValueTag.WB_DAYLIGHT to "Daylight", ValueTag.WB_SHADE to "Shade",
            ValueTag.WB_CLOUDY to "Cloudy", ValueTag.WB_INCANDESCENT to "Incandescent", ValueTag.WB_FLUORESCENT to "Fluorescent",
            ValueTag.WB_FLASH to "Flash", ValueTag.WB_CUSTOM to "Custom", ValueTag.WB_COLOR_TEMP to "Colour temperature"),
        PhotoSetting.METERING to listOf(ValueTag.METER_MULTI to "Multi", ValueTag.METER_CENTER to "Center-weighted",
            ValueTag.METER_SPOT to "Spot", ValueTag.METER_ENTIRE to "Entire screen avg.", ValueTag.METER_HIGHLIGHT to "Highlight"),
        PhotoSetting.DRO to listOf(ValueTag.DRO_OFF to "Off", ValueTag.DRO_AUTO to "Auto") +
            (1..5).map { ValueTag.DRO_LEVEL + it to "Lv$it" },
        PhotoSetting.DRIVE_MODE to driveGroups.map { it.first to it.second },
    )

    /**
     * Standard modes the camera does not offer. Only computed when at least one of the camera's
     * values has a known meaning; otherwise nothing can be said (values are simply unknown).
     */
    fun notOffered(s: PhotoSetting, options: List<PropOption>): List<String> {
        val exp = expected[s] ?: return emptyList()
        val tags = options.mapNotNull { it.tag }.toSet()
        if (tags.isEmpty()) return emptyList()
        return exp.filter { it.first !in tags }.map { it.second }
    }
}
