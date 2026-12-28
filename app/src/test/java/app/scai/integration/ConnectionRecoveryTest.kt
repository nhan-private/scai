package app.scai.integration

import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.camera.ConnectionKind
import app.scai.core.connection.LinkState
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork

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

    private val camera = DiscoveredCamera("127.0.0.1", "Simulated camera", "ILCE-SIM", null, true, "ptpip://127.0.0.1")

    private fun connect() {
        runBlocking { conn.connectWifi(camera) }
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

    /** Stop pressed while the camera has not answered yet: SCAI stops at once, and the late answer does not connect it. */
    @Test fun stopDuringAnAttemptStaysDisconnected() {
        connect()
        sim.answerDelayMs = 2_000
        sim.dropLink()
        waitFor("an attempt under way") { (conn.state.value as? LinkState.Connecting)?.again == true }
        val seen = java.util.Collections.synchronizedList(ArrayList<LinkState>())
        val watch = CoroutineScope(Dispatchers.Default).launch { conn.state.collect { seen += it } }
        val stop = thread { runBlocking { conn.disconnect() } }
        waitFor("stopped at once", 1_000) { conn.state.value == LinkState.Idle }
        stop.join(10_000)
        Thread.sleep(1_500)
        watch.cancel()
        assertEquals(LinkState.Idle, conn.state.value)
        assertEquals(null, conn.session.value)
        assertTrue("shown after Stop: $seen", seen.none { it is LinkState.Connected || it is LinkState.Reconnecting })
    }

    /** An automatic attempt that failed must not look like one under way, or the person's next request is ignored as a duplicate. */
    @Test fun aFailedAttemptDoesNotBlockTheNextRequest() {
        sim.close()
        val epoch = conn.javaClass.getDeclaredField("connectEpoch").apply { isAccessible = true }.get(conn) as AtomicInteger
        runBlocking { conn.connectWifi(camera, reconnectEpoch = epoch.get()) }
        assertEquals(LinkState.Idle, conn.state.value)
        sim = SimulatedSonyCamera(listenPort = 15740)
        connect()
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
        repeat(5) { runBlocking { conn.connectWifi(camera) } }
        Thread.sleep(300)
        assertEquals(handshakes, sim.connections)
        assertTrue(conn.state.value is LinkState.Connected)
    }

    @Test fun cameraGoneIsReportedAndFoundAgainWhenItIsBack() {
        connect()
        sim.close() // camera switched off: nothing listens any more
        waitFor("gave up", 45_000) { conn.state.value is LinkState.Failed }
        val s = conn.state.value as LinkState.Failed
        assertTrue(s.message, s.message.contains("6 times"))

        // On again after the last attempt, e.g. with a new battery: found without a tap.
        val counted = conn.reconnectCount.value
        sim = SimulatedSonyCamera(listenPort = 15740)
        waitFor("found again", 25_000) { conn.state.value is LinkState.Connected }
        assertEquals("one new session", 1, sim.connections)
        assertEquals(counted + 1, conn.reconnectCount.value)
    }

    /** The phone was off Wi-Fi: joining a network ends the wait, and the attempts start again. */
    @Test fun joiningWifiEndsTheWait() {
        connect()
        sim.close()
        waitFor("the 8 s wait", 15_000) { (conn.state.value as? LinkState.Reconnecting)?.attempt == 4 }
        joinWifi()
        waitFor("attempts from the start") { (conn.state.value as? LinkState.Reconnecting)?.attempt == 1 }
        waitFor("a long wait again", 15_000) { (conn.state.value as? LinkState.Reconnecting)?.attempt == 4 }
        sim = SimulatedSonyCamera(listenPort = 15740)
        val t0 = System.currentTimeMillis()
        joinWifi()
        waitFor("reconnected", 6_000) { conn.state.value is LinkState.Connected }
        val ms = System.currentTimeMillis() - t0
        assertTrue("took $ms ms", ms < 6_000)
    }

    /** "Try again" either tries the last camera or says that there is none, so that the screen can offer the search. */
    @Test fun tryAgainNeedsACameraToTry() {
        assertEquals("no camera chosen yet", false, conn.retry(LinkState.Failed(ConnectionKind.WIFI_REMOTE_API, "t", "m")))
        assertEquals("no camera on the cable", false, conn.retry(LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, "t", "m")))
        connect()
        runBlocking { conn.disconnect() }
        assertEquals(true, conn.retry(LinkState.Failed(ConnectionKind.WIFI_PTP_IP, "t", "m")))
        waitFor("connected again") { conn.state.value is LinkState.Connected }
    }

    private fun joinWifi() {
        val network = ShadowNetwork.newInstance(7)
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).networkCallbacks.forEach { it.onAvailable(network) }
    }
}
