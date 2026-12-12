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
            pp == null -> WorkflowItem("Picture Profile", SupportLevel.UNSUPPORTED, "not reported by the camera on this connection or in its current mode")
            !pp.writable -> WorkflowItem("Picture Profile", SupportLevel.PARTIAL, "reported read-only in the current mode")
            rawOnly(pp) -> WorkflowItem("Picture Profile", SupportLevel.PARTIAL, "selectable, but the camera reports the slots as raw codes; SCAI cannot name them")
            else -> WorkflowItem("Picture Profile", SupportLevel.FULL, "reported and changeable")
        })
        // A picture-profile slot is user-configurable on the camera (gamma, colour mode, …); its number
        // does not say which gamma it holds, and SCAI knows no property that reports the gamma itself.
        add(WorkflowItem("S-Log2 / S-Log3 / S-Cinetone / HLG", SupportLevel.UNSUPPORTED,
            "the gamma inside a picture-profile slot is set on the camera and is not reported over PTP; " +
                "SCAI can select a slot (when reported) but cannot tell or set which gamma it uses"))
        add(WorkflowItem("Gamma / colour mode", SupportLevel.UNSUPPORTED, "no documented PTP property for gamma or colour mode is known to SCAI"))
        add(WorkflowItem("Cine EI", SupportLevel.UNSUPPORTED, "no documented PTP property code for Cine EI is known to SCAI"))
        add(WorkflowItem("Cine EI Quick", SupportLevel.UNSUPPORTED, "no documented PTP property code for Cine EI Quick is known to SCAI"))
        add(WorkflowItem("Base ISO", SupportLevel.UNSUPPORTED, "no documented PTP property code for base ISO is known to SCAI"))
        val ei = prop(properties, PropId.EXPOSURE_INDEX)
        add(when {
            ei == null -> WorkflowItem("Exposure Index (EI)", SupportLevel.UNSUPPORTED, "not reported by the camera on this connection or in its current mode")
            !ei.writable -> WorkflowItem("Exposure Index (EI)", SupportLevel.PARTIAL, "reported read-only (shown, not changeable)")
            else -> WorkflowItem("Exposure Index (EI)", SupportLevel.FULL, "reported and changeable")
        })
        val rec = prop(properties, PropId.MOVIE_QUALITY)
        add(when {
            rec == null -> WorkflowItem("Recording frame rate / resolution / bitrate", SupportLevel.UNSUPPORTED, "movie record setting not reported")
            rawOnly(rec) -> WorkflowItem("Recording frame rate / resolution / bitrate", SupportLevel.PARTIAL,
                "one combined Sony setting; values are raw codes, so frame rate, resolution and bitrate cannot be named or set separately")
            else -> WorkflowItem("Recording frame rate / resolution / bitrate", SupportLevel.PARTIAL,
                "one combined Sony setting (as named by the camera); not separately adjustable")
        })
        val fmt = prop(properties, PropId.MOVIE_FORMAT)
        add(when {
            fmt == null -> WorkflowItem("Codec / recording format", SupportLevel.UNSUPPORTED, "movie file format not reported")
            rawOnly(fmt) -> WorkflowItem("Codec / recording format", SupportLevel.PARTIAL, "selectable; values are raw codes SCAI cannot name")
            else -> WorkflowItem("Codec / recording format", if (fmt.writable) SupportLevel.FULL else SupportLevel.PARTIAL,
                if (fmt.writable) "reported and changeable" else "reported read-only")
        })
        add(WorkflowItem("Project frame rate", SupportLevel.UNSUPPORTED, "no documented PTP property code for the project (system) frame rate is known to SCAI"))
        val sq = modes.filter { ValueTag.isSqMode(it.tag) }
        add(when {
            sq.isEmpty() -> WorkflowItem("Slow & Quick Motion", SupportLevel.UNSUPPORTED, "the camera lists no S&Q exposure mode")
            else -> WorkflowItem("Slow & Quick Motion", SupportLevel.PARTIAL,
                "S&Q modes can be selected (${sq.joinToString { it.label }}); the S&Q frame rate has no known PTP property")
        })
        add(WorkflowItem("Start / stop recording", if (Capability.MOVIE_RECORD in capabilities) SupportLevel.FULL else SupportLevel.UNSUPPORTED,
            if (Capability.MOVIE_RECORD in capabilities) "camera reports movie recording on this connection" else "not available on this connection"))
        add(WorkflowItem("LUT Preview", SupportLevel.FULL, "SCAI display only (Phase 10); nothing is sent to the camera or written to its files"))
    }

    private fun extras(properties: List<CameraProp>): List<WorkflowItem> = listOf(
        WorkflowItem("Exposure lock (AEL)", SupportLevel.UNSUPPORTED,
            "SCAI knows only the AE-lock indication property (0xD217), whose values are not documented; no command to lock exposure is known"),
        prop(properties, PropId.EXPOSURE_MODE).let { m ->
            if (m == null) WorkflowItem("Photo / video mode switch", SupportLevel.UNSUPPORTED, "exposure mode not reported")
            else if (!m.writable) WorkflowItem("Photo / video mode switch", SupportLevel.PARTIAL, "exposure mode is read-only (set by the camera's mode dial)")
            else WorkflowItem("Photo / video mode switch", SupportLevel.FULL, "by selecting one of the exposure modes the camera lists")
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
