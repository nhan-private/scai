package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.SessionEvent
import app.scai.core.connection.ConnectionPolicy
import app.scai.core.log.ProtocolTrace
import app.scai.core.log.TracingPtpTransport
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.ConnectException
import java.net.ServerSocket
import java.util.UUID

/**
 * Protocol-level connection tests over real TCP sockets against [SimulatedSonyCamera]:
 * handshake rejection, unreachable camera, link loss detection and repeated connect/disconnect.
 * They prove SCAI's handling of these situations, not that a physical FX30 behaves the same.
 */
class ConnectionStabilityTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private val guid = UUID.fromString("00000000-0000-4000-8000-00000000c0de")

    private fun connect(sim: SimulatedSonyCamera, trace: ProtocolTrace? = null): SonyPtpCamera = runBlocking {
        val raw = PtpIpTransport.connect("127.0.0.1", guid, "SCAI test", port = sim.port)
        val t = if (trace != null) TracingPtpTransport(raw, trace) else raw
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 })
            .also { it.start() }
    }

    @Test fun rejectedHandshakeExplainsAccessAuthentication() {
        SimulatedSonyCamera().use { sim ->
            sim.rejectInitReason = 0x2019 // e.g. "busy/authentication required" — any InitFail
            try { PtpIpTransport.connect("127.0.0.1", guid, "SCAI test", port = sim.port); fail() } catch (e: PtpException) {
                assertTrue(e.message!!.contains("0x00002019"))
                val d = ConnectionPolicy.diagnose(ConnectionKind.WIFI_PTP_IP, e)
                assertTrue(d.message.contains("Access Authen."))
            }
        }
    }

    @Test fun cameraNotListeningIsReportedAsRemoteShootingOff() {
        val port = ServerSocket(0).use { it.localPort } // a port nobody listens on
        try { PtpIpTransport.connect("127.0.0.1", guid, "SCAI test", port = port, timeoutMs = 2000); fail() } catch (e: ConnectException) {
            assertTrue(ConnectionPolicy.diagnose(ConnectionKind.WIFI_PTP_IP, e).title.contains("Remote shooting is off"))
        }
    }

    @Test fun lostLinkIsDetectedAndReported() {
        SimulatedSonyCamera().use { sim ->
            val cam = connect(sim)
            val lost = scope.async { cam.events.first { it is SessionEvent.Disconnected } }
            Thread.sleep(300)
            sim.dropLink()
            val ev = runBlocking { withTimeout(15_000) { lost.await() } } as SessionEvent.Disconnected
            assertTrue(ev.reason.startsWith("Lost contact"))
            assertTrue(cam.status.value.lastError != null)
            runBlocking { cam.close() }
        }
    }

    @Test fun repeatedConnectDisconnectCyclesStayStable() {
        SimulatedSonyCamera().use { sim ->
            repeat(5) { i ->
                val cam = connect(sim)
                assertEquals("ILCE-7M4", cam.identity.model)
                assertTrue("cycle $i: properties", cam.properties.value.isNotEmpty())
                runBlocking { cam.close() }
                // Wait for the simulator to finish the previous session before the next connect.
                val end = System.currentTimeMillis() + 3000
                while (sim.connections < i + 1 && System.currentTimeMillis() < end) Thread.sleep(10)
            }
            assertEquals(5, sim.connections)
        }
    }

    @Test fun handshakeIsRecordedInProtocolTrace() {
        SimulatedSonyCamera().use { sim ->
            val trace = ProtocolTrace()
            val cam = connect(sim, trace)
            val ops = trace.snapshot().map { it.code }
            // GetDeviceInfo, OpenSession, SDIO phases 1/2, ext info, SDIO phase 3, properties.
            assertTrue(ops.containsAll(listOf(PtpOp.GetDeviceInfo, PtpOp.OpenSession, PtpOp.SonySdioConnect,
                PtpOp.SonyGetSdioExtDeviceInfo, PtpOp.SonyGetAllDevicePropData)))
            assertEquals(3, trace.snapshot().count { it.code == PtpOp.SonySdioConnect })
            runBlocking { cam.close() }
        }
    }
}
