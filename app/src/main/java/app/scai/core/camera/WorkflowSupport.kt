package app.scai.core.camera

/**
 * Phase 11: what the connected camera offers for the photo and the video workflow, derived only from
 * what it reports now (properties, their values and capabilities), never from the model name.
 *
 * Hardware verification: NOT VERIFIED for every item. [FeatureSupport.hardwareVerified] stays false
 * until a physical body confirms it.
 */
enum class Workflow { PHOTO, VIDEO }

/** A shooting mode the camera lists in its exposure-mode values. */
data class WorkflowMode(val key: String, val label: String, val tag: String?)

data class WorkflowItem(val name: String, val level: SupportLevel, val reason: String, val hardwareVerified: Boolean = false)

data class WorkflowReport(
    /** Still-photo exposure modes the camera offers (Auto / P / A / S / M and scene modes). */
    val photoModes: List<WorkflowMode>,
    /** Movie, S&Q and HFR exposure modes the camera offers. */
    val videoModes: List<WorkflowMode>,
    /** The exposure mode the camera reports now, with its workflow (null when unknown). */
    val currentMode: WorkflowMode?,
    val currentWorkflow: Workflow?,
    /** Sony cinema features (Picture Profile, S-Log, Cine EI, frame rates, S&Q, LUT preview). */
    val cinema: List<WorkflowItem>,
    /** Exposure lock and other workflow items outside [ControlFeature]. */
    val extras: List<WorkflowItem>,
)

object WorkflowSupport {
    /** Workflow of an exposure-mode tag: movie / S&Q / HFR → VIDEO, still letters and Auto → PHOTO, unknown → null. */
    fun workflowOf(tag: String?): Workflow? = when {
        tag == null -> null
        ValueTag.isMovieMode(tag) || ValueTag.isSqMode(tag) || tag == ValueTag.EXPO_HFR -> Workflow.VIDEO
        tag == ValueTag.EXPO_AUTO || tag in setOf(ValueTag.EXPO_P, ValueTag.EXPO_A, ValueTag.EXPO_S, ValueTag.EXPO_M) -> Workflow.PHOTO
        else -> null
    }

    fun evaluate(properties: List<CameraProp>, capabilities: Set<Capability>): WorkflowReport {
        val mode = properties.firstOrNull { it.id == PropId.EXPOSURE_MODE }
        val options = mode?.options.orEmpty()
        // Untagged values (scene modes, "Code 0x…") are listed under photo only when they are not
        // known movie values: SCAI never guesses a workflow for an unknown value.
        val photo = options.filter { o -> workflowOf(o.tag) == Workflow.PHOTO || (o.tag == null && !o.label.startsWith(ControlSupport.RAW_CODE_PREFIX)) }
            .map { WorkflowMode(it.key, it.label, it.tag) }
        val video = options.filter { workflowOf(it.tag) == Workflow.VIDEO }.map { WorkflowMode(it.key, it.label, it.tag) }
        val current = mode?.let { m -> WorkflowMode(m.currentKey, m.valueLabel, m.currentTag) }
        return WorkflowReport(photo, video, current, workflowOf(mode?.currentTag), cinema(properties, capabilities, options), extras(properties))
    }

    private fun prop(properties: List<CameraProp>, id: PropId) = properties.firstOrNull { it.id == id }

    private fun rawOnly(p: CameraProp) = p.options.isNotEmpty() && p.options.all { it.label.startsWith(ControlSupport.RAW_CODE_PREFIX) }

    private fun cinema(properties: List<CameraProp>, capabilities: Set<Capability>, modes: List<PropOption>): List<WorkflowItem> = buildList {
        val pp = prop(properties, PropId.PICTURE_PROFILE)
        add(when {
            pp == null -> WorkflowItem("Picture Profile", SupportLevel.UNSUPPORTED, "The camera does not report it in this mode or on this connection.")
            !pp.writable -> WorkflowItem("Picture Profile", SupportLevel.PARTIAL, "You can see it, but not change it in the current mode.")
            rawOnly(pp) -> WorkflowItem("Picture Profile", SupportLevel.PARTIAL, "You can choose a slot, but the camera only gives code numbers, so SCAI cannot name them.")
            else -> WorkflowItem("Picture Profile", SupportLevel.FULL, "You can see and change it.")
        })
        // A picture-profile slot is user-configurable on the camera (gamma, colour mode, …); its number
        // does not say which gamma it holds, and SCAI knows no property that reports the gamma itself.
        add(WorkflowItem("S-Log2, S-Log3, S-Cinetone, HLG", SupportLevel.UNSUPPORTED,
            "The gamma inside a picture profile is set on the camera, and the camera does not report it. " +
                "SCAI can choose a profile, but cannot see or change its gamma."))
        add(WorkflowItem("Gamma and colour mode", SupportLevel.UNSUPPORTED, "Sony has not documented a way to read or change it from a phone."))
        add(WorkflowItem("Cine EI", SupportLevel.UNSUPPORTED, "Sony has not documented a way to read or change it from a phone."))
        add(WorkflowItem("Cine EI Quick", SupportLevel.UNSUPPORTED, "Sony has not documented a way to read or change it from a phone."))
        add(WorkflowItem("Base ISO", SupportLevel.UNSUPPORTED, "Sony has not documented a way to read or change it from a phone."))
        val ei = prop(properties, PropId.EXPOSURE_INDEX)
        add(when {
            ei == null -> WorkflowItem("Exposure Index (EI)", SupportLevel.UNSUPPORTED, "The camera does not report it in this mode or on this connection.")
            !ei.writable -> WorkflowItem("Exposure Index (EI)", SupportLevel.PARTIAL, "You can see it, but not change it in the current mode.")
            else -> WorkflowItem("Exposure Index (EI)", SupportLevel.FULL, "You can see and change it.")
        })
        val rec = prop(properties, PropId.MOVIE_QUALITY)
        add(when {
            rec == null -> WorkflowItem("Frame rate, resolution, bitrate", SupportLevel.UNSUPPORTED, "The camera does not report its recording quality.")
            rawOnly(rec) -> WorkflowItem("Frame rate, resolution, bitrate", SupportLevel.PARTIAL,
                "The camera has one combined setting and gives it as a code number, so the three cannot be shown or changed separately.")
            else -> WorkflowItem("Frame rate, resolution, bitrate", SupportLevel.PARTIAL,
                "The camera has one combined setting, so the three cannot be changed separately.")
        })
        val fmt = prop(properties, PropId.MOVIE_FORMAT)
        add(when {
            fmt == null -> WorkflowItem("Codec and file format", SupportLevel.UNSUPPORTED, "The camera does not report its movie file format.")
            rawOnly(fmt) -> WorkflowItem("Codec and file format", SupportLevel.PARTIAL, "You can choose one, but the camera only gives code numbers, so SCAI cannot name them.")
            else -> WorkflowItem("Codec and file format", if (fmt.writable) SupportLevel.FULL else SupportLevel.PARTIAL,
                if (fmt.writable) "You can see and change it." else "You can see it, but not change it in the current mode.")
        })
        add(WorkflowItem("Project frame rate", SupportLevel.UNSUPPORTED, "Sony has not documented a way to read or change it from a phone."))
        val sq = modes.filter { ValueTag.isSqMode(it.tag) }
        add(when {
            sq.isEmpty() -> WorkflowItem("Slow and quick motion (S&Q)", SupportLevel.UNSUPPORTED, "The camera lists no S&Q mode.")
            else -> WorkflowItem("Slow and quick motion (S&Q)", SupportLevel.PARTIAL,
                "You can choose these S&Q modes: ${sq.joinToString { it.label }}. Sony has not documented how to change the S&Q frame rate.")
        })
        add(WorkflowItem("Start and stop recording", if (Capability.MOVIE_RECORD in capabilities) SupportLevel.FULL else SupportLevel.UNSUPPORTED,
            if (Capability.MOVIE_RECORD in capabilities) "Works on this connection." else "Not available on this connection."))
        add(WorkflowItem("LUT preview", SupportLevel.FULL, "Only on this screen. Nothing is sent to the camera or written into your files."))
    }

    private fun extras(properties: List<CameraProp>): List<WorkflowItem> = listOf(
        WorkflowItem("Exposure lock (AEL)", SupportLevel.UNSUPPORTED,
            // Known: only the AE-lock indication property 0xD217, whose values are not documented.
            "Sony has not documented how to lock exposure from a phone."),
        prop(properties, PropId.EXPOSURE_MODE).let { m ->
            if (m == null) WorkflowItem("Switch between photo and movie", SupportLevel.UNSUPPORTED, "The camera does not report its mode.")
            else if (!m.writable) WorkflowItem("Switch between photo and movie", SupportLevel.PARTIAL, "The mode is set with the dial on the camera.")
            else WorkflowItem("Switch between photo and movie", SupportLevel.FULL, "Choose one of the modes the camera lists.")
        },
    )

    /** Plain-text section for the diagnostics report. */
    fun report(properties: List<CameraProp>, capabilities: Set<Capability>): String = buildString {
        val r = evaluate(properties, capabilities)
        appendLine("Workflow support (this connection, current mode; hardware verification: NOT VERIFIED):")
        appendLine("  current mode: ${r.currentMode?.label ?: "unknown"} (${r.currentWorkflow?.name ?: "workflow unknown"})")
        appendLine("  photo modes offered: ${r.photoModes.joinToString { it.label }.ifEmpty { "none reported" }}")
        appendLine("  video modes offered: ${r.videoModes.joinToString { it.label }.ifEmpty { "none reported" }}")
        for (i in r.cinema + r.extras) appendLine("  ${i.level.name.padEnd(11)} ${i.name}: ${i.reason}")
    }
}
