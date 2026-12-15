package app.scai.core.compat

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Writes the Phase 15 compatibility matrix from SCAI's own tables to `build/phase15/compatibility-matrix.md`,
 * so the documented matrix is generated from the same data the app uses (not typed by hand).
 */
class CompatibilityMatrixExportTest {
    @Test fun writeMatrix() {
        val reg = CompatibilityRegistry.Default
        val conns = listOf(Conn.USB_PC_REMOTE, Conn.USB_MTP, Conn.USB_STREAMING, Conn.WIFI_PTP_IP, Conn.WIFI_REMOTE_API, Conn.BLE_REMOTE)
        fun short(l: EvidenceLevel) = when (l) {
            EvidenceLevel.FULLY_VERIFIED -> "FULLY VERIFIED"; EvidenceLevel.PARTIALLY_VERIFIED -> "PARTIALLY VERIFIED"
            EvidenceLevel.DOCUMENTED_SUPPORT -> "DOC"; EvidenceLevel.SOFTWARE_VERIFIED -> "SOFTWARE VERIFIED"
            EvidenceLevel.NOT_VERIFIED -> "NOT VERIFIED"; EvidenceLevel.UNSUPPORTED -> "—"
        }
        fun feat(m: CameraModel, prefix: String) = reg.features(m).firstOrNull { it.feature.startsWith(prefix) }?.let { short(EvidenceClassifier.of(m, it)) } ?: "?"
        val out = buildString {
            appendLine("| Code | Model | Generation | Year | Overall | USB PC Remote | USB MTP | USB Streaming | Wi-Fi PTP/IP | Wi-Fi Remote API | Bluetooth | Live view | Exposure | Picture Profile | Touch AF | Movie rec | Card import |")
            appendLine("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|")
            for (m in CameraDatabase.models) {
                append("| ${m.code} | ${m.name} | ${m.generation.name} | ${m.year} | ${EvidenceClassifier.model(m).label} |")
                conns.forEach { append(" ${short(EvidenceClassifier.connection(m, it))} |") }
                listOf("Live view", "Exposure", "Picture Profile", "Touch AF", "Movie record", "Card browsing").forEach { append(" ${feat(m, it)} |") }
                appendLine()
            }
        }
        val f = File("build/phase15/compatibility-matrix.md"); f.parentFile.mkdirs(); f.writeText(out)
        assertTrue(out.lines().size > CameraDatabase.models.size)
    }
}
