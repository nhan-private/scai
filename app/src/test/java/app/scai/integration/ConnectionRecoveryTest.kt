package app.scai.integration

import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.connection.LinkState
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 16 connection recovery with the real ConnectionManager over PTP/IP (port 15740) to the simulator.
 * SIMULATOR evidence: shows SCAI's state machine, not a camera's behaviour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConnectionRecoveryTest {
    private lateinit var app: ScaiApplication
    private lateinit var sim: SimulatedSonyCamera
    private val conn get() = app.graph.connection

    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(20) }
        assertTrue("timed out waiting for: $what (state ${conn.state.value})", cond())
    }

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        sim = SimulatedSonyCamera(listenPort = 15740)
    }

    @After fun tearDown() { runBlocking { conn.disconnect() }; sim.close() }

    private fun connect() {
        runBlocking { conn.connectWifi(DiscoveredCamera("127.0.0.1", "Simulated camera", "ILCE-SIM", null, true, "ptpip://127.0.0.1")) }
        waitFor("connected") { conn.state.value is LinkState.Connected }
    }

    /** P16-D2: before the fix, the reconnect attempt after the back-off reset the user's disconnect and reconnected. */
    @Test fun disconnectDuringReconnectBackoffStaysDisconnected() {
        connect()
        val handshakes = sim.connections
        sim.dropLink()
        waitFor("reconnecting") { conn.state.value is LinkState.Reconnecting }
        runBlocking { conn.disconnect() }
        Thread.sleep(4500) // longer than the first two back-off delays (1 s + 2 s)
        assertEquals("no reconnect after the user disconnected", handshakes, sim.connections)
        assertEquals(LinkState.Idle, conn.state.value)
    }

    @Test fun droppedLinkReconnectsWithinTheBackoffBudget() {
        connect()
        val handshakes = sim.connections
        val t0 = System.currentTimeMillis()
        sim.dropLink()
        waitFor("reconnected", 20_000) { sim.connections > handshakes && conn.state.value is LinkState.Connected }
        val ms = System.currentTimeMillis() - t0
        assertTrue("recovery took $ms ms", ms < 10_000)
        assertEquals("exactly one new session", handshakes + 1, sim.connections)
    }

    @Test fun repeatedConnectRequestsDoNotOpenDuplicateSessions() {
        connect()
        val handshakes = sim.connections
        repeat(5) { runBlocking { conn.connectWifi(DiscoveredCamera("127.0.0.1", "Simulated camera", "ILCE-SIM", null, true, "ptpip://127.0.0.1")) } }
        Thread.sleep(300)
        assertEquals(handshakes, sim.connections)
        assertTrue(conn.state.value is LinkState.Connected)
    }

    @Test fun cameraGoneExhaustsBoundedRetriesAndReportsFailure() {
        connect()
        sim.close() // camera switched off: nothing listens any more
        waitFor("gave up", 45_000) { conn.state.value is LinkState.Failed }
        val s = conn.state.value as LinkState.Failed
        assertTrue(s.message, s.message.contains("6 times"))
    }
}
