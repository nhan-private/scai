package app.scai.core.compat

import app.scai.core.camera.CameraProfile
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.Verification

/**
 * A hardware test result, recorded from a diagnostics export in `docs/evidence/`.
 * This is the only input that can raise a feature row to [Verification.FULL] or [Verification.PARTIAL].
 */
data class HardwareResult(
    val modelCode: String,
    val connection: Conn,
    /** Must equal a [FeatureRow.feature] text. */
    val feature: String,
    val state: Verification,
    val firmware: String,
    /** File name of the export under `docs/evidence/`. */
    val evidenceFile: String,
) {
    init {
        require(state != Verification.NOT_VERIFIED) { "A hardware result must state an outcome" }
        require(evidenceFile.isNotBlank()) { "A hardware result needs an evidence file" }
    }
}

/** Recorded hardware results. Empty: no SCAI feature has been tested on a physical camera yet. */
object HardwareResults {
    val ALL: List<HardwareResult> = emptyList()
}

/** Compatibility statement for the connected camera (Info / diagnostics). */
data class CompatibilityStatement(
    val model: CameraModel?,
    /** The registry lists the session's connection for this model. Null when the model is unknown or the kind has no registry equivalent. */
    val connectionDocumented: Boolean?,
    val rows: List<FeatureRow>,
) {
    val anyVerified: Boolean get() = rows.any { it.verification == Verification.FULL || it.verification == Verification.PARTIAL }
}

/**
 * Static compatibility knowledge ([CameraDatabase]) combined with recorded hardware results.
 *
 * The registry explains and restricts; it never grants. Capabilities come only from the session
 * (see [app.scai.core.camera.CameraProfiles]).
 */
class CompatibilityRegistry(private val results: List<HardwareResult> = HardwareResults.ALL) {

    fun lookup(model: String): CameraModel? = CameraDatabase.find(model)

    /** Feature rows for [model], with verification raised only where a hardware result exists. */
    fun features(model: CameraModel?): List<FeatureRow> {
        val rows = CameraDatabase.features(model)
        if (model == null) return rows
        return rows.map { row ->
            val r = results.firstOrNull { it.modelCode.equals(model.code, true) && it.feature == row.feature && it.connection in model.connections }
            if (r == null) row else row.copy(verification = r.state, source = "Hardware test ${r.evidenceFile} (${r.connection}, firmware ${r.firmware})")
        }
    }

    fun statement(profile: CameraProfile): CompatibilityStatement {
        val model = lookup(profile.identity.model)
        val conn = connOf(profile.connection)
        return CompatibilityStatement(
            model = model,
            connectionDocumented = if (model == null || conn == null) null else conn in model.connections,
            rows = features(model),
        )
    }

    companion object {
        val Default = CompatibilityRegistry()

        fun connOf(kind: ConnectionKind): Conn? = when (kind) {
            ConnectionKind.USB_PTP_REMOTE -> Conn.USB_PC_REMOTE
            ConnectionKind.USB_MTP -> Conn.USB_MTP
            ConnectionKind.USB_STREAMING -> Conn.USB_STREAMING
            ConnectionKind.WIFI_REMOTE_API -> Conn.WIFI_REMOTE_API
            ConnectionKind.WIFI_PTP_IP -> Conn.WIFI_PTP_IP
            ConnectionKind.BLUETOOTH -> Conn.BLE_REMOTE
        }
    }
}
