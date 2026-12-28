package app.scai.core.connection

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.connection.Hotspot.Link
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.sony.SimulatedSonyCamera
import java.net.InetAddress
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A camera on the phone's own hotspot, and what happens to the app's connections when a Wi-Fi network is gone.
 * The simulated camera answers at one address of this computer: SIMULATOR evidence, not a phone's hotspot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HotspotTest {
    private val app: ScaiApplication = ApplicationProvider.getApplicationContext()
    private val conn = app.graph.connection.apply { findHotspot = { null } }
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)

    /** The names are those phones use: Pixel (wlan1, wlan2), Samsung (swlan0), MediaTek (ap0), Qualcomm (softap0, wigig0). */
    @Test fun theHotspotIsTheWifiLinkAndroidDoesNotList() {
        val others = listOf(Link("rmnet_data1", "10.21.4.7"), Link("ccmni0", "10.3.0.9"), Link("tun0", "10.8.0.2"), Link("rndis0", "192.168.42.129"),
            Link("bt-pan", "192.168.44.1"), Link("p2p-wlan0-0", "192.168.49.1"), Link("eth0", "192.168.0.7"), Link("dummy0", "192.168.9.9"))
        assertNull(Hotspot.pick(others, emptySet()))
        for (name in listOf("wlan1", "wlan2", "swlan0", "ap0", "softap0", "wigig0", "ap_br_wlan2")) {
            val own = Link(name, "192.168.43.1")
            assertEquals(own, Hotspot.pick(others + Link("wlan0", "192.168.1.20") + own, setOf("wlan0", "rmnet_data1")))
        }
        assertNull("the Wi-Fi network the phone has joined", Hotspot.pick(others + Link("wlan0", "192.168.1.20"), setOf("wlan0")))
        assertEquals("Wi-Fi is off and wlan0 itself is the hotspot", "wlan0", Hotspot.pick(others + Link("wlan0", "192.168.173.1"), emptySet())?.name)
    }

    @Test fun theAddressesInAHotspot() {
        val own = Link("swlan0", "192.168.43.1")
        assertTrue(own.contains("192.168.43.77"))
        for (host in listOf("192.168.4.77", "192.168.43.0", "192.168.43.255", "192.168.43.7.1", "192.168.43.", "camera.local", "")) assertFalse(host, own.contains(host))
        assertEquals(253, own.others().size)
        assertFalse("the phone itself", "192.168.43.1" in own.others())
    }

    @Test fun theAddressesNearThePhonesOwn() {
        val home = Hotspot.neighbours("192.168.1.20", 24)
        assertEquals(253, home.size)
        assertEquals("192.168.1.1", home.first())
        assertEquals("192.168.1.254", home.last())
        assertFalse("192.168.1.20" in home)
        assertEquals("a larger network", home, Hotspot.neighbours("192.168.1.20", 16))
        assertEquals("a small one", listOf("172.20.10.1") + (3..14).map { "172.20.10.$it" }, Hotspot.neighbours("172.20.10.2", 28))
        assertEquals("over 127 in the first number", "192.168.255.254", Hotspot.neighbours("192.168.255.1", 24).last())
        assertTrue("alone", Hotspot.neighbours("10.0.0.7", 32).isEmpty())
    }

    @Test fun onlyAddressesThatAnswerAreReported() = ServerSocket(0, 5, InetAddress.getByName("127.0.0.77")).use { server ->
        assertEquals(listOf("127.0.0.77"), runBlocking { Hotspot.answering(Link("lo", "127.0.0.1").others(), server.localPort) })
    }

    /** Without any Wi-Fi network the search used to end at once with "This phone is not on Wi-Fi". */
    @Test fun aCameraOnTheHotspotIsFoundAndConnected() {
        shadowOf(connectivity).clearAllNetworks()
        conn.findHotspot = { Link("swlan0", "127.0.0.1") }
        SimulatedSonyCamera(listenPort = 15740, listenAddress = "127.0.0.9").use {
            runBlocking { conn.discoverWifi(autoConnect = true) }
            assertEquals(listOf("127.0.0.9"), conn.discovered.value.map { c -> c.host })
            assertTrue("${conn.state.value}", conn.state.value is LinkState.Connected)
            assertTrue(conn.hotspotOn.value)
            runBlocking { conn.disconnect() }
        }
    }

    /** With the hotspot on, the camera's setting is the likely fault, not the phone's Wi-Fi. */
    @Test fun aSilentCameraOnTheHotspotIsNotBlamedOnTheWifi() {
        shadowOf(connectivity).clearAllNetworks()
        val camera = DiscoveredCamera("127.0.0.8", "Sony camera", "", null, true, "ptpip://127.0.0.8")
        runBlocking { conn.connectWifi(camera) }
        assertEquals(ConnectionPolicy.NO_WIFI.title, (conn.state.value as LinkState.Failed).title)
        conn.findHotspot = { Link("swlan0", "127.0.0.1") }
        runBlocking { conn.connectWifi(camera) }
        assertNotEquals(ConnectionPolicy.NO_WIFI.title, (conn.state.value as LinkState.Failed).title)
    }

    private val wifi get() = connectivity.allNetworks.first { connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }

    /** Some phones stay on a Wi-Fi network while their hotspot is on. Connections bound to that network do not reach the hotspot. */
    @Test fun theWifiNetworkIsNotUsedForACameraOnTheHotspot() {
        conn.findHotspot = { Link("swlan0", "127.0.0.1") }
        runBlocking { conn.probeHost("127.0.0.8") }
        assertNull(connectivity.boundNetworkForProcess)
        conn.findHotspot = { Link("swlan0", "192.168.43.1") }
        runBlocking { conn.probeHost("127.0.0.8") }
        assertEquals(wifi, connectivity.boundNetworkForProcess)
    }

    /**
     * Found on the emulator: after Wi-Fi was switched off, every further attempt failed with "Machine is not on the network",
     * even though the camera could be reached another way, until the app was restarted.
     */
    @Test fun aWifiNetworkThatIsGoneIsLetGo() {
        val gone = wifi
        runBlocking { conn.probeHost("127.0.0.8") }
        assertEquals("connections go over Wi-Fi", gone, connectivity.boundNetworkForProcess)
        shadowOf(connectivity).networkCallbacks.toList().forEach { it.onLost(gone) }
        assertNull("still bound to a network that is gone", connectivity.boundNetworkForProcess)
        shadowOf(connectivity).clearAllNetworks()
        runBlocking { conn.probeHost("127.0.0.8") }
        assertNull(connectivity.boundNetworkForProcess)
    }
}
