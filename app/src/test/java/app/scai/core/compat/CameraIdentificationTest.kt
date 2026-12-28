package app.scai.core.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 15: model identification and database consistency. These are CODE-level checks of SCAI's
 * own tables; they say nothing about how a physical camera identifies itself.
 */
class CameraIdentificationTest {

    @Test fun everyCodeIdentifiesItsOwnModel() {
        for (m in CameraDatabase.models) assertEquals(m.code, CameraDatabase.find(m.code)?.code)
    }

    @Test fun codesAreUnique() {
        val dup = CameraDatabase.models.groupBy { it.code.uppercase() }.filter { it.value.size > 1 }.keys
        assertTrue("duplicate codes $dup", dup.isEmpty())
    }

    /** P15-D1: the old first-prefix rule read every unknown "ILCE-7…" string as the 2013 α7. */
    @Test fun unknownLaterModelIsNotMistakenForAnOlderPrefix() {
        assertNull(CameraDatabase.find("ILCE-7SM4"))
        assertNull(CameraDatabase.find("ILCE-7RM9"))
        assertEquals("ILME-FX2", CameraDatabase.find("ILME-FX2B")?.code)
        assertEquals("ILME-FX5", CameraDatabase.find("ILME-FX5B")?.code)
        assertNull(CameraDatabase.find("ILCE-9M4"))
        assertNull(CameraDatabase.find("ILME-FX30M2"))
        assertNull(CameraDatabase.find("DSC-RX100M8"))
        assertNull(CameraDatabase.find("ILCE-6800"))
    }

    @Test fun alpha7VIsKnownFromItsHelpGuide() {
        val m = CameraDatabase.find("ILCE-7M5")
        assertNotNull(m); m!!
        assertEquals("α7 V", m.name)
        assertEquals(Generation.CREATORS, m.generation)
        assertTrue(Conn.USB_PC_REMOTE in m.connections)
        assertNotNull(m.helpGuide)
    }

    @Test fun separatorSuffixAndMarketingNamesStillMatch() {
        assertEquals("ILCE-7M4", CameraDatabase.find("ILCE-7M4 (2)")?.code)
        assertEquals("ILCE-7M4", CameraDatabase.find("  ilce-7m4  ")?.code)
        assertEquals("ILME-FX30", CameraDatabase.find("FX30")?.code)
        assertEquals("ILCE-7M4", CameraDatabase.find("α7 IV")?.code)
        assertEquals("ILCE-7RM4A", CameraDatabase.find("ILCE-7RM4A")?.code)
        assertNull(CameraDatabase.find(""))
    }

    @Test fun longestPrefixWinsWhenSeveralMatch() {
        // "ILCE-7RM4A_x": both ILCE-7RM4 and ILCE-7RM4A are not separator-prefixes of it except ILCE-7RM4A.
        assertEquals("ILCE-7RM4A", CameraDatabase.find("ILCE-7RM4A_x")?.code)
    }

    @Test fun phase15PriorityModelsArePresent() {
        for (code in listOf("ILME-FX30", "ILME-FX3", "ILME-FX6V", "ILCE-1", "ILCE-1M2", "ILCE-7M3", "ILCE-7M4", "ILCE-7M5", "ILCE-7SM3",
            "ILCE-7RM5", "ILCE-9", "ILCE-9M2", "ILCE-9M3", "ILCE-6700", "ILCE-6400", "ILCE-6000")) {
            assertNotNull(code, CameraDatabase.find(code))
        }
    }

    @Test fun generationsAgreeWithTheirConnections() {
        for (m in CameraDatabase.models) {
            if (Conn.WIFI_PTP_IP in m.connections) assertEquals("${m.code}: Wi-Fi PTP/IP is a Creators-era protocol", Generation.CREATORS, m.generation)
            if (Conn.WIFI_REMOTE_API in m.connections) assertTrue("${m.code}: Remote API", m.generation == Generation.REMOTE_API || m.generation == Generation.PC_REMOTE)
            if (m.generation == Generation.LEGACY) {
                assertFalse(m.code, Conn.WIFI_REMOTE_API in m.connections)
                assertFalse(m.code, Conn.WIFI_PTP_IP in m.connections)
            }
            assertTrue(m.code, m.connections.isNotEmpty())
        }
    }
}
