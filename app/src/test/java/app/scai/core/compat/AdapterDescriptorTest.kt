package app.scai.core.compat

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LiveViewMethod
import app.scai.core.camera.ProtocolFamily
import app.scai.core.ptp.PtpOp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdapterDescriptorTest {
    private val ptpOps: Map<Int, String> = PtpOp::class.java.declaredFields
        .filter { it.type == Int::class.javaPrimitiveType && java.lang.reflect.Modifier.isStatic(it.modifiers) }
        .associate { it.isAccessible = true; it.getInt(null) to it.name }

    @Test fun everyConnectionKindHasExactlyOneAdapter() {
        for (k in ConnectionKind.entries) {
            assertEquals(k.name, 1, AdapterDescriptors.ALL.count { k in it.connections })
            assertEquals(ProtocolFamily.of(k), AdapterDescriptors.forKind(k).family)
        }
    }

    @Test fun liveViewMethodMatchesTheFamily() {
        for (d in AdapterDescriptors.ALL) {
            assertTrue(d.id, d.liveView == LiveViewMethod.of(d.family) || d.liveView == LiveViewMethod.NONE)
        }
    }

    /** No invented commands: every PTP code listed is a constant the code base defines and names. */
    @Test fun ptpCommandsAreDefinedProtocolConstants() {
        for (d in listOf(AdapterDescriptors.SONY_PTP, AdapterDescriptors.PTP_CARD)) for (c in d.commands) {
            val code = c.code.removePrefix("0x").toInt(16)
            assertEquals("${d.id} ${c.code}", c.name, ptpOps[code])
        }
    }

    @Test fun everyAdapterDocumentsLimitsAndErrors() {
        for (d in AdapterDescriptors.ALL) {
            assertTrue(d.id, d.unsupported.isNotEmpty())
            assertTrue(d.id, d.errorHandling.isNotBlank())
            assertTrue(d.id, d.selection.isNotBlank())
            assertTrue(d.id, Class.forName(d.implementation) != null)
        }
    }
}
