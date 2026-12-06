package app.scai.core.compat

import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProfiles
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.Verification
import app.scai.core.ptp.LinkSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** T-CP-1 and the "registry never claims verification without evidence" rule. */
class CompatibilityRegistryTest {
    private val fx30 = CameraDatabase.find("ILME-FX30")!!

    @Test fun everyRowHasAStateAndASource() {
        for (m in CameraDatabase.models + listOf<CameraModel?>(null)) {
            for (row in CompatibilityRegistry.Default.features(m)) {
                assertTrue("${m?.code}: ${row.feature}", row.source.isNotBlank())
            }
        }
    }

    @Test fun nothingIsVerifiedWithoutAHardwareResult() {
        assertTrue("no hardware results are recorded yet", HardwareResults.ALL.isEmpty())
        for (m in CameraDatabase.models) for (row in CompatibilityRegistry.Default.features(m)) {
            assertTrue("${m.code}: ${row.feature} is ${row.verification}",
                row.verification == Verification.NOT_VERIFIED || row.verification == Verification.UNSUPPORTED)
        }
    }

    @Test fun documentedUnsupportedRowsAreUnsupported() {
        for (row in CameraDatabase.features(fx30)) {
            val unsupported = row.support == Support.CAMERA || row.support == Support.PLATFORM
            assertEquals(row.feature, unsupported, row.verification == Verification.UNSUPPORTED)
        }
    }

    @Test fun liveViewRowMakesNoResolutionClaim() {
        for (m in CameraDatabase.models) for (row in CameraDatabase.features(m)) {
            assertFalse(row.note, row.note.contains("VGA"))
        }
        val lv = CameraDatabase.features(fx30).first { it.feature == "Live view" }
        assertEquals(Verification.NOT_VERIFIED, lv.verification)
    }

    @Test fun hardwareResultRaisesOnlyItsOwnModelAndFeature() {
        val r = HardwareResult("ILME-FX30", Conn.USB_PC_REMOTE, "Live view", Verification.PARTIAL, "2.01", "h3-fx30-usb.txt")
        val reg = CompatibilityRegistry(listOf(r))
        val rows = reg.features(fx30)
        assertEquals(Verification.PARTIAL, rows.first { it.feature == "Live view" }.verification)
        assertTrue(rows.first { it.feature == "Live view" }.source.contains("h3-fx30-usb.txt"))
        assertEquals(Verification.NOT_VERIFIED, rows.first { it.feature.startsWith("Exposure controls") }.verification)
        val other = CameraDatabase.find("ILCE-7M4")!!
        assertEquals(Verification.NOT_VERIFIED, reg.features(other).first { it.feature == "Live view" }.verification)
    }

    @Test fun hardwareResultResultForAnUndocumentedConnectionIsIgnored() {
        val r = HardwareResult("ILME-FX30", Conn.WIFI_REMOTE_API, "Live view", Verification.FULL, "2.01", "x.txt")
        assertFalse(Conn.WIFI_REMOTE_API in fx30.connections)
        assertEquals(Verification.NOT_VERIFIED, CompatibilityRegistry(listOf(r)).features(fx30).first { it.feature == "Live view" }.verification)
    }

    @Test(expected = IllegalArgumentException::class) fun hardwareResultMustStateAnOutcome() {
        HardwareResult("ILME-FX30", Conn.USB_PC_REMOTE, "Live view", Verification.NOT_VERIFIED, "2.01", "x.txt")
    }

    @Test(expected = IllegalArgumentException::class) fun hardwareResultNeedsEvidence() {
        HardwareResult("ILME-FX30", Conn.USB_PC_REMOTE, "Live view", Verification.FULL, "2.01", " ")
    }

    @Test fun recordedEvidenceFilesExist() {
        val dir = listOf(File("docs/evidence"), File("../docs/evidence")).firstOrNull { it.isDirectory }
        for (r in HardwareResults.ALL) assertTrue(r.evidenceFile, dir != null && File(dir, r.evidenceFile).isFile)
    }

    @Test fun statementForConnectedProfile() {
        val p = CameraProfiles.build(CameraIdentity("Sony", "ILME-FX30"), ConnectionKind.USB_PTP_REMOTE, emptySet(), emptyMap(), emptyList(), LinkSpeed.USB_SUPER_SPEED, null, 300)
        val st = CompatibilityRegistry.Default.statement(p)
        assertEquals("FX30", st.model?.name)
        assertEquals(true, st.connectionDocumented)
        assertFalse(st.anyVerified)
        val unknown = CompatibilityRegistry.Default.statement(p.copy(identity = CameraIdentity("Other", "XYZ-1")))
        assertNull(unknown.model)
        assertNull(unknown.connectionDocumented)
    }

    @Test fun everyConnectionKindMapsToARegistryConnection() {
        for (k in ConnectionKind.entries) CompatibilityRegistry.connOf(k)
    }
}
