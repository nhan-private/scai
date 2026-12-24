package app.scai.core.compat

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.Verification
import app.scai.core.diag.DeviceHealthSample
import app.scai.core.diag.DeviceHealthSummary
import app.scai.core.diag.TelemetrySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EvidenceClassifierTest {
    private val fx30 = CameraDatabase.find("ILME-FX30")!!

    @Test fun withoutHardwareResultsNoModelIsVerified() {
        assertTrue(HardwareResults.ALL.isEmpty())
        for (m in CameraDatabase.models) {
            val level = EvidenceClassifier.model(m)
            assertFalse(m.code, level == EvidenceLevel.FULLY_VERIFIED || level == EvidenceLevel.PARTIALLY_VERIFIED)
            for (row in CompatibilityRegistry.Default.features(m)) {
                val l = EvidenceClassifier.of(m, row)
                assertTrue("${m.code} ${row.feature} $l", l == EvidenceLevel.DOCUMENTED_SUPPORT || l == EvidenceLevel.UNSUPPORTED)
            }
        }
    }

    @Test fun softwareVerifiedIsNeverAssignedToAModel() {
        for (m in CameraDatabase.models) assertTrue(EvidenceClassifier.model(m) != EvidenceLevel.SOFTWARE_VERIFIED)
    }

    @Test fun fx30IsDocumentedSupportOnly() {
        assertEquals(EvidenceLevel.DOCUMENTED_SUPPORT, EvidenceClassifier.model(fx30))
        assertEquals(EvidenceLevel.DOCUMENTED_SUPPORT, EvidenceClassifier.connection(fx30, Conn.USB_PC_REMOTE))
        assertEquals(EvidenceLevel.UNSUPPORTED, EvidenceClassifier.connection(fx30, Conn.WIFI_REMOTE_API))
    }

    @Test fun unknownModelIsNotVerified() {
        assertEquals(EvidenceLevel.NOT_VERIFIED, EvidenceClassifier.model(null))
        val row = CompatibilityRegistry.Default.features(null).first { it.support == Support.FULL || it.support == Support.PARTIAL }
        assertEquals(EvidenceLevel.NOT_VERIFIED, EvidenceClassifier.of(null, row))
    }

    @Test fun hardwareResultRaisesOnlyItsRowAndConnection() {
        val reg = CompatibilityRegistry(listOf(HardwareResult("ILME-FX30", Conn.USB_PC_REMOTE, "Live view", Verification.FULL, "x", "fx30-usb.txt")))
        val rows = reg.features(fx30)
        assertEquals(EvidenceLevel.FULLY_VERIFIED, EvidenceClassifier.of(fx30, rows.first { it.feature == "Live view" }))
        assertEquals(EvidenceLevel.DOCUMENTED_SUPPORT, EvidenceClassifier.of(fx30, rows.first { it.feature.startsWith("Exposure") }))
        assertEquals(EvidenceLevel.PARTIALLY_VERIFIED, EvidenceClassifier.model(fx30, reg))
        assertEquals(EvidenceLevel.FULLY_VERIFIED, EvidenceClassifier.connection(fx30, Conn.USB_PC_REMOTE, reg))
        assertEquals(EvidenceLevel.DOCUMENTED_SUPPORT, EvidenceClassifier.connection(fx30, Conn.WIFI_PTP_IP, reg))
    }

    @Test fun hardwareFailureIsUnsupported() {
        val reg = CompatibilityRegistry(listOf(HardwareResult("ILME-FX30", Conn.USB_PC_REMOTE, "Touch AF", Verification.UNSUPPORTED, "x", "e.txt")))
        assertEquals(EvidenceLevel.UNSUPPORTED, EvidenceClassifier.of(fx30, reg.features(fx30).first { it.feature == "Touch AF" }))
    }

    // ------------------------------------------------------------ diagnostics export import

    private fun telemetry(model: String?, displayed: Long, corrupt: Long = 0) = TelemetrySnapshot(
        appVersion = "0.6.2-beta (10)", phone = "Test Phone", androidApi = 35, cameraModel = model, firmware = "9.99",
        connection = ConnectionKind.USB_PTP_REMOTE.name, linkSpeed = "HIGH", protocolLevel = 300, camera = null,
        presentedFps = 24.5f, receivedFps = 25f, dropRatio = 0.02f, decodeMillis = 6.5f, analysisMillis = 3f,
        arrivalToDisplayMillis = 11f, frameAgeMillis = 40, pipelineReceived = displayed + 2, pipelineDisplayed = displayed,
        corruptFrames = corrupt, bitmapAllocations = 3, mainThreadFrames = 0,
    )

    private fun sample(at: Long, pct: Int, temp: Float) = DeviceHealthSample(at, pct, temp, false, null, 1, 0.4f, at / 10, 30L shl 20, 256L shl 20, 20L shl 20, 60, 120)

    private fun export(model: String?, displayed: Long, corrupt: Long = 0) = buildString {
        appendLine("SCAI diagnostics — test"); appendLine("Camera: something")
        append(telemetry(model, displayed, corrupt).toKeyValue())
        append(DeviceHealthSummary(sample(0, 90, 30f), sample(30 * 60_000L, 80, 34.5f), 2, 35f, 8).toKeyValue())
        appendLine("--- log ---")
    }

    @Test fun exportRoundTrip() {
        val e = HardwareEvidence.parse(export("ILME-FX30", 500))
        assertNotNull(e); e!!
        assertEquals("ILME-FX30", e.cameraModel); assertEquals("9.99", e.firmware)
        assertEquals(ConnectionKind.USB_PTP_REMOTE, e.connection); assertEquals(Conn.USB_PC_REMOTE, e.registryConnection)
        assertEquals(fx30, e.knownModel)
        assertEquals(24.5, e.presentedFps!!, 0.01); assertEquals(500L, e.framesDisplayed)
        assertNull("the request loop was not measured", e.loopFps)
        assertEquals(30.0, e.sessionMinutes!!, 0.01); assertEquals(20.0, e.batteryPercentPerHour!!, 0.01)
        assertEquals(2, e.thermalWorst); assertEquals(4.5, e.tempRiseC!!, 0.01)
        assertTrue(e.liveViewObserved()); assertTrue(e.problems().isEmpty())
    }

    @Test fun exportWithoutTelemetryIsRejected() {
        assertNull(HardwareEvidence.parse("SCAI diagnostics\n--- log ---\n"))
    }

    @Test fun weakExportsAreFlagged() {
        val none = HardwareEvidence.parse(export(null, 3))!!
        assertFalse(none.liveViewObserved())
        assertTrue(none.problems().any { it.contains("no camera model") })
        assertTrue(none.problems().any { it.contains("frames displayed") })
        val unknown = HardwareEvidence.parse(export("ILCE-7SM4", 500))!!
        assertTrue(unknown.problems().any { it.contains("not in the compatibility database") })
        val corrupt = HardwareEvidence.parse(export("ILME-FX30", 500, corrupt = 4))!!
        assertFalse(corrupt.liveViewObserved())
    }
}
