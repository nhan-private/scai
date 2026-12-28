package app.scai.core.connection

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.camera.ConnectionKind
import app.scai.core.connection.Hotspot.Link
import app.scai.core.ptp.PtpException
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.ui.ScriptedCamera
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Searching for a camera and joining its Wi-Fi: with another camera already connected, with no answer, and with a VPN on.
 * SIMULATOR evidence: shows SCAI's own behaviour, not a camera's or a VPN app's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchAndJoinTest {
    private val app: ScaiApplication = ApplicationProvider.getApplicationContext()
    private val conn = app.graph.connection.apply { findHotspot = { null } }
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val said = CopyOnWriteArrayList<String>()
    private val listening = CoroutineScope(Dispatchers.Unconfined).also { s -> s.launch { conn.messages.collect { said += it } } }

    @After fun tearDown() { listening.cancel(); runBlocking { conn.disconnect() } }

    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(20) }
        assertTrue("timed out waiting for: $what (state ${conn.state.value})", cond())
    }

    /** Asks to join the camera's network, as the button does; returns what Android calls when it has an answer. */
    private fun join(): ConnectivityManager.NetworkCallback {
        val before = shadowOf(connectivity).networkCallbacks.toSet()
        conn.joinCameraWifi("DIRECT-abE0:ILME-FX30", "password1")
        return (shadowOf(connectivity).networkCallbacks - before).single()
    }

    /** The search ended with "This phone is not on Wi-Fi", and with it the live view and the controls of the camera on the cable. */
    @Test fun aSearchWithoutWifiLeavesTheConnectedCameraAlone() {
        val cam = ScriptedCamera.session()
        conn.attachForTest(cam)
        shadowOf(connectivity).clearAllNetworks()
        runBlocking { conn.discoverWifi() }
        assertSame(cam, (conn.state.value as LinkState.Connected).session)
        assertEquals(listOf(ConnectionPolicy.NO_WIFI.title), said.toList())
    }

    @Test fun aRefusedWifiLeavesTheConnectedCameraAlone() {
        val cam = ScriptedCamera.session()
        conn.attachForTest(cam)
        val android = join()
        assertSame("connected while Android asks", cam, (conn.state.value as LinkState.Connected).session)
        android.onUnavailable()
        assertSame(cam, (conn.state.value as LinkState.Connected).session)
        assertEquals(listOf("Could not join the camera's Wi-Fi"), said.toList())
    }

    /** From the cable to the camera's Wi-Fi without disconnecting first: the page used to stay at "Connecting" for good. */
    @Test fun joiningReplacesTheCameraOnTheCable() {
        conn.attachForTest(ScriptedCamera.session())
        val cable = conn.session.value
        conn.findHotspot = { Link("swlan0", "127.0.0.1") } // the way to the simulated camera
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            join().onAvailable(ShadowNetwork.newInstance(9))
            waitFor("the camera on Wi-Fi") { (conn.state.value as? LinkState.Connected)?.session?.kind == ConnectionKind.WIFI_PTP_IP }
            assertNotSame(cable, conn.session.value)
            runBlocking { conn.disconnect() }
        }
    }

    /** Phone and camera on the same router, and the camera does not announce itself: it had to be typed in as an IP address. */
    @Test fun aSilentCameraOnTheSameNetworkIsFound() {
        conn.addressIn = { "127.0.0.1" to 24 }
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            runBlocking { conn.discoverWifi() }
            assertEquals(listOf("127.0.0.9"), conn.discovered.value.map { c -> c.host })
            assertTrue("found with a button to connect, not connected on its own", conn.state.value !is LinkState.Connected)
            runBlocking { conn.connectWifi(conn.discovered.value.single()) }
            assertTrue("${conn.state.value}", conn.state.value is LinkState.Connected)
        }
    }

    /** Then the addresses could belong to the network at the other end of the VPN. */
    @Test fun nobodyIsAskedByAddressWhileAVpnTakesTheConnections() {
        conn.addressIn = { "127.0.0.1" to 24 }
        conn.bindProcess = { it == null }
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            runBlocking { conn.discoverWifi() }
            assertEquals(emptyList<DiscoveredCamera>(), conn.discovered.value)
        }
    }

    /** The second time with the same camera: "Joining" was taken for an attempt that is already running, and nothing followed. */
    @Test fun theSameCameraCanBeJoinedAgain() {
        conn.findHotspot = { Link("swlan0", "127.0.0.1") }
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            repeat(2) { time ->
                join().onAvailable(ShadowNetwork.newInstance(9 + time))
                waitFor("connected, time ${time + 1}") { conn.state.value is LinkState.Connected }
                runBlocking { conn.disconnect() }
            }
        }
    }

    /** Android refuses such a password with an exception, which closed the app. */
    @Test fun aPasswordAndroidDoesNotTakeIsReported() {
        conn.joinCameraWifi("DIRECT-abE0:ILME-FX30", "mật khẩu 123")
        assertEquals("Could not join the camera's Wi-Fi", (conn.state.value as LinkState.Failed).title)
    }

    /** On the camera's network, but remote shooting is off there: the page used to stay at "Connecting" for good. */
    @Test fun aNetworkWithoutACameraIsReported() {
        val android = join()
        assertTrue("${conn.state.value}", conn.state.value is LinkState.Connecting)
        android.onAvailable(ShadowNetwork.newInstance(9))
        waitFor("an answer") { conn.state.value is LinkState.Failed }
        assertEquals(ConnectionPolicy.NO_ANSWER.title, (conn.state.value as LinkState.Failed).title)
    }

    @Test fun cancelledJoiningStaysCancelled() {
        val android = join()
        runBlocking { conn.disconnect() }
        assertEquals(LinkState.Idle, conn.state.value)
        android.onAvailable(ShadowNetwork.newInstance(9)); android.onUnavailable()
        Thread.sleep(1_600)
        assertEquals(LinkState.Idle, conn.state.value)
    }

    /** While a VPN is on, Android does not let an app choose the Wi-Fi network. A VPN that leaves local addresses alone still lets SCAI through. */
    @Test fun aVpnThatLeavesLocalAddressesAloneDoesNotStopTheConnection() {
        val asked = CopyOnWriteArrayList<Boolean>()
        conn.bindProcess = { asked += (it == null); it == null }
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            runBlocking { conn.connectWifi(DiscoveredCamera("127.0.0.9", "Sony camera (PC Remote)", "", null, true, "ptpip://127.0.0.9")) }
            assertTrue("${conn.state.value}", conn.state.value is LinkState.Connected)
            runBlocking { conn.disconnect() }
        }
        assertEquals("asked for Wi-Fi, refused, back to the normal way", listOf(false, true), asked.take(2))
    }

    @Test fun aSearchThatFindsNothingNamesTheVpn() {
        assertEquals(false, conn.vpnOn())
        val vpn = ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_VPN) }
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, vpn)
        assertEquals(true, conn.vpnOn())
        conn.findHotspot = { Link("swlan0", "127.0.0.1") }
        runBlocking { conn.discoverWifi() }
        assertEquals(ConnectionPolicy.VPN.title, (conn.state.value as LinkState.Failed).title)
        assertNull(conn.session.value)
    }

    /** The phone's side is named first, but not when a camera has answered. */
    @Test fun whoseFaultAFailedConnectionIs() {
        fun title(t: Throwable, onWifi: Boolean = true, vpn: Boolean = false) = ConnectionPolicy.diagnoseWifi(ConnectionKind.WIFI_PTP_IP, t, onWifi, vpn).title
        val blocked = SocketException("Binding socket to network 100 failed: EPERM (Operation not permitted)")
        val refused = ConnectException("failed to connect to /192.168.1.7 (port 15740): connect failed: ECONNREFUSED (Connection refused)")
        for (e in listOf<IOException>(blocked, refused, SocketTimeoutException("connect timed out"))) {
            assertEquals(ConnectionPolicy.VPN.title, title(e, vpn = true))
            assertEquals(ConnectionPolicy.NO_WIFI.title, title(e, onWifi = false, vpn = true))
        }
        assertEquals("The camera refused the connection", title(PtpException("Camera rejected the PTP/IP connection (reason 0x00000001)."), vpn = true))
        assertEquals("Remote shooting is off on the camera", title(refused))
        assertEquals("The camera cannot be reached", title(SocketTimeoutException("connect timed out")))
        // It picked up and hung up again. "The Wi-Fi dropped" would send the user looking in the wrong place.
        for (e in listOf<IOException>(EOFException(), SocketException("Connection reset")))
            assertEquals("The camera refused the connection", title(e))
        assertEquals("The Wi-Fi connection dropped", title(SocketException("Software caused connection abort")))
    }
}
