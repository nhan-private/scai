package app.scai.core.compat

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.Verification
import app.scai.core.diag.DeviceHealthSummary
import app.scai.core.diag.TelemetrySnapshot

/**
 * Evidence categories of the Phase 15 compatibility matrix. They keep three kinds of evidence apart:
 * physical hardware tests, Sony documentation, and SCAI's own automated tests.
 *
 * [SOFTWARE_VERIFIED] describes a protocol path in SCAI (tested against a simulator), never a camera
 * model: a simulator proves how SCAI talks, not how a Sony body answers. A model without a hardware
 * result is therefore at best [DOCUMENTED_SUPPORT].
 */
enum class EvidenceLevel(val label: String, val meaning: String) {
    FULLY_VERIFIED("FULLY VERIFIED", "Tested successfully on physical hardware."),
    PARTIALLY_VERIFIED("PARTIALLY VERIFIED", "Some functions tested successfully; others remain unverified."),
    DOCUMENTED_SUPPORT("DOCUMENTED SUPPORT", "Supported by reliable documentation but not physically tested."),
    SOFTWARE_VERIFIED("SOFTWARE VERIFIED", "Code-level or automated tests passed without physical camera validation."),
    NOT_VERIFIED("NOT VERIFIED", "Insufficient evidence."),
    UNSUPPORTED("UNSUPPORTED", "Confirmed technical incompatibility."),
}

object EvidenceClassifier {

    /** Category of one feature row of [model] (rows from [CompatibilityRegistry.features], so hardware results are already applied). */
    fun of(model: CameraModel?, row: FeatureRow): EvidenceLevel = when {
        row.source.startsWith(HARDWARE_SOURCE) -> when (row.verification) {
            Verification.FULL -> EvidenceLevel.FULLY_VERIFIED
            Verification.PARTIAL -> EvidenceLevel.PARTIALLY_VERIFIED
            Verification.UNSUPPORTED -> EvidenceLevel.UNSUPPORTED
            Verification.NOT_VERIFIED -> EvidenceLevel.NOT_VERIFIED
        }
        row.support == Support.CAMERA || row.support == Support.PLATFORM -> EvidenceLevel.UNSUPPORTED
        model == null -> EvidenceLevel.NOT_VERIFIED
        else -> EvidenceLevel.DOCUMENTED_SUPPORT
    }

    /**
     * Overall category of a model: FULLY VERIFIED only when every supported row passed on hardware,
     * PARTIALLY VERIFIED when at least one did, UNSUPPORTED when nothing is usable, else DOCUMENTED SUPPORT
     * (or NOT VERIFIED for a model SCAI does not know).
     */
    fun model(model: CameraModel?, registry: CompatibilityRegistry = CompatibilityRegistry.Default): EvidenceLevel {
        if (model == null) return EvidenceLevel.NOT_VERIFIED
        val levels = registry.features(model).map { of(model, it) }
        val usable = levels.filter { it != EvidenceLevel.UNSUPPORTED }
        return when {
            usable.isEmpty() -> EvidenceLevel.UNSUPPORTED
            usable.all { it == EvidenceLevel.FULLY_VERIFIED } -> EvidenceLevel.FULLY_VERIFIED
            usable.any { it == EvidenceLevel.FULLY_VERIFIED || it == EvidenceLevel.PARTIALLY_VERIFIED } -> EvidenceLevel.PARTIALLY_VERIFIED
            else -> EvidenceLevel.DOCUMENTED_SUPPORT
        }
    }

    /** Category of one connection of [model]: documented when listed, unsupported when Sony does not list it. */
    fun connection(model: CameraModel?, conn: Conn, registry: CompatibilityRegistry = CompatibilityRegistry.Default): EvidenceLevel {
        if (model == null) return EvidenceLevel.NOT_VERIFIED
        val hw = registry.results.filter { it.modelCode.equals(model.code, true) && it.connection == conn }
        return when {
            hw.any { it.state == Verification.FULL } && hw.none { it.state != Verification.FULL } -> EvidenceLevel.FULLY_VERIFIED
            hw.any { it.state == Verification.FULL || it.state == Verification.PARTIAL } -> EvidenceLevel.PARTIALLY_VERIFIED
            conn in model.connections -> EvidenceLevel.DOCUMENTED_SUPPORT
            else -> EvidenceLevel.UNSUPPORTED
        }
    }

    /** Prefix of [FeatureRow.source] for rows raised by a hardware result. */
    const val HARDWARE_SOURCE = "Hardware test "
}

/**
 * What one diagnostics export says about a real session. It is read from the export's
 * `key=value` blocks (telemetry v2, device health v1). It records measurements; it never decides
 * that a feature works. A person reviews it and then adds a [HardwareResult] with the export file name.
 */
data class HardwareEvidence(
    val appVersion: String?,
    val phone: String?,
    val androidApi: Int?,
    val cameraModel: String?,
    val firmware: String?,
    val connection: ConnectionKind?,
    val link: String?,
    val protocolLevel: Int?,
    val frameSize: String?,
    /** Camera request loop: frames per second the loop obtained (null on backends that do not measure it). */
    val loopFps: Double?,
    val presentedFps: Double?,
    val receivedFps: Double?,
    val dropRatio: Double?,
    val decodeMs: Double?,
    val arrivalToDisplayMs: Double?,
    val framesDisplayed: Long?,
    val corruptFrames: Long?,
    val verdict: String?,
    val sessionMinutes: Double?,
    val batteryPercentPerHour: Double?,
    val thermalWorst: Int?,
    val tempRiseC: Double?,
    val threadsStart: Int?,
    val threadsNow: Int?,
) {
    val knownModel: CameraModel? get() = cameraModel?.let { CameraDatabase.find(it) }
    val registryConnection: Conn? get() = connection?.let { CompatibilityRegistry.connOf(it) }

    /**
     * Measured facts that a reviewer can turn into a [HardwareResult]. Only live view has an objective
     * rule here (frames reached the screen without corruption); everything else needs a person's report.
     */
    fun liveViewObserved(): Boolean = (framesDisplayed ?: 0) >= MIN_FRAMES && (corruptFrames ?: 0) == 0L && (presentedFps ?: 0.0) > 0.0

    /** Problems that make the export unusable as evidence. */
    fun problems(): List<String> = buildList {
        if (cameraModel.isNullOrBlank()) add("no camera model (export taken without a session?)")
        else if (knownModel == null) add("camera model \"$cameraModel\" is not in the compatibility database")
        if (connection == null) add("no connection kind")
        if (firmware.isNullOrBlank()) add("no firmware version")
        if ((framesDisplayed ?: 0) < MIN_FRAMES) add("fewer than $MIN_FRAMES frames displayed")
    }

    companion object {
        const val MIN_FRAMES = 20L

        /** Parses an export. Returns null when it holds no telemetry block. */
        fun parse(text: String): HardwareEvidence? {
            val t = TelemetrySnapshot.parse(text) ?: return null
            val h = block(text, DeviceHealthSummary.BEGIN, DeviceHealthSummary.END) ?: emptyMap()
            fun s(m: Map<String, String>, k: String) = m[k]?.takeIf { it.isNotBlank() && it != TelemetrySnapshot.NA }
            fun d(m: Map<String, String>, k: String) = s(m, k)?.toDoubleOrNull()
            fun l(m: Map<String, String>, k: String) = s(m, k)?.toLongOrNull()
            fun i(m: Map<String, String>, k: String) = s(m, k)?.toIntOrNull()
            return HardwareEvidence(
                appVersion = s(t, "app.version"), phone = s(t, "phone.model"), androidApi = i(t, "phone.api"),
                cameraModel = s(t, "camera.model"), firmware = s(t, "camera.firmware"),
                connection = s(t, "camera.connection")?.let { n -> ConnectionKind.entries.firstOrNull { it.name == n } },
                link = s(t, "camera.link"), protocolLevel = i(t, "camera.protocol_level"), frameSize = s(t, "loop.frame_size"),
                loopFps = d(t, "loop.frames_per_s"), presentedFps = d(t, "pipe.presented_fps"), receivedFps = d(t, "pipe.received_fps"),
                dropRatio = d(t, "pipe.drop_ratio"), decodeMs = d(t, "pipe.decode_ms"), arrivalToDisplayMs = d(t, "pipe.arrival_to_display_ms"),
                framesDisplayed = l(t, "pipe.displayed"), corruptFrames = l(t, "pipe.corrupt"), verdict = s(t, "verdict"),
                sessionMinutes = d(h, "session.minutes"), batteryPercentPerHour = d(h, "battery.percent_per_hour"),
                thermalWorst = i(h, "thermal.status_worst"), tempRiseC = d(h, "battery.temp_rise_c"),
                threadsStart = i(h, "app.threads_start"), threadsNow = i(h, "app.threads_now"),
            )
        }

        private fun block(text: String, begin: String, end: String): Map<String, String>? {
            val lines = text.lines()
            val start = lines.indexOf(begin).takeIf { it >= 0 } ?: return null
            val out = LinkedHashMap<String, String>()
            for (line in lines.drop(start + 1)) {
                if (line == end) return out
                val i = line.indexOf('=')
                if (i > 0) out[line.substring(0, i)] = line.substring(i + 1)
            }
            return null
        }
    }
}
