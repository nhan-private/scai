package app.scai.core.camera

/**
 * The positions of a Sony mode dial, in the order of the dial. The [ValueTag] of a shooting mode is the [tag] of its kind,
 * where needed followed by how it exposes or by the scene: "expo.movie.A", "expo.scene.sunset".
 *
 * Sources: the mode pages of Sony's help guides, and for the values libgphoto2's table of exposure programs
 * (docs/SHOOTING_MODES.md).
 */
enum class ModeKind(
    val tag: String,
    /** On a button. */
    val label: String,
    /** In full. */
    val title: String,
    /** The main button starts and stops a recording instead of taking a photo. */
    val rolls: Boolean = false,
) {
    AUTO("expo.auto", "Auto", "Intelligent Auto"),
    AUTO_PLUS("expo.autoplus", "Auto+", "Superior Auto"),
    P("expo.P", "P", "Program auto (P)"),
    A("expo.A", "A", "Aperture priority (A)"),
    S("expo.S", "S", "Shutter priority (S)"),
    M("expo.M", "M", "Manual exposure (M)"),
    /** Photos, without saying with which exposure mode. */
    STILL("expo.still", "Photo", "Photo"),
    PANORAMA("expo.pano", "Panorama", "Sweep Panorama"),
    SCENE("expo.scene", "Scenes", "Scene selection"),
    MOVIE("expo.movie", "Video", "Video", rolls = true),
    /** Flexible exposure; the camera does not say whether for movies or for S&Q. */
    FLEXIBLE("expo.flexible", "F", "Flexible exposure (F)", rolls = true),
    SQ("expo.sq", "S&Q", "Slow and quick motion (S&Q)", rolls = true),
    HFR("expo.hfr", "HFR", "High frame rate (HFR)", rolls = true),
    INTERVAL("expo.interval", "Interval REC", "Interval recording (Interval REC)", rolls = true),
    TIMELAPSE("expo.timelapse", "Timelapse", "Photos at intervals (Timelapse)", rolls = true),
    LOOP("expo.loop", "Loop", "Loop recording", rolls = true),
    RECALL("expo.recall", "MR", "Memory recall (MR)"),
    ;

    /** Tag of one variant of this kind. */
    fun tag(detail: String): String = "$tag.$detail"

    companion object {
        /** Null for a value whose meaning is not known. */
        fun of(tag: String?): ModeKind? = tag?.let { t -> entries.firstOrNull { t == it.tag || t.startsWith(it.tag + ".") } }

        /** "P", "auto", "sunset"; null when the kind says it all. */
        fun detail(tag: String?): String? = of(tag)?.let { k -> tag!!.removePrefix(k.tag).removePrefix(".").ifEmpty { null } }

        /** The mode the camera reports. Older Wi-Fi cameras keep photo or movie and the exposure mode apart. */
        fun current(props: List<CameraProp>): ModeKind? {
            val shoot = of(props.firstOrNull { it.id == PropId.SHOOT_MODE }?.currentTag)
            if (shoot != null && shoot != STILL) return shoot
            return of(props.firstOrNull { it.id == PropId.EXPOSURE_MODE }?.currentTag) ?: shoot
        }
    }
}
