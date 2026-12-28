package app.scai.core.connection

import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.compat.CameraDatabase
import app.scai.core.ptp.PtpException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException

class ConnectionPolicyTest {
    private object DummySession : CameraSession {
        override val kind = ConnectionKind.USB_PTP_REMOTE
        override val identity = CameraIdentity("Sony", "ILME-FX30")
        override val capabilities = MutableStateFlow<Set<Capability>>(emptySet())
        override val status = MutableStateFlow(CameraStatus())
        override val properties = MutableStateFlow<List<CameraProp>>(emptyList())
        override val events = MutableSharedFlow<SessionEvent>()
        override fun liveView(): Flow<LiveFrame> = emptyFlow()
        override suspend fun setProperty(id: PropId, code: String, key: String) {}
        override suspend fun stepProperty(id: PropId, code: String, delta: Int) {}
        override suspend fun halfPress(pressed: Boolean) {}
        override suspend fun capture() {}
        override suspend fun startRecording() {}
        override suspend fun stopRecording() {}
        override suspend fun touchFocus(x: Float, y: Float) {}
        override suspend fun driveFocus(step: Int) {}
        override suspend fun close() {}
    }

    private val usbA = ConnectionTarget.Usb("/dev/bus/usb/001/002")
    private val usbB = ConnectionTarget.Usb("/dev/bus/usb/001/003")
    private val wifi = ConnectionTarget.Wifi("192.168.122.1", remoteApi = false)

    @Test fun duplicateConnectionsArePrevented() {
        val connected = LinkState.Connected(DummySession)
        val connecting = LinkState.Connecting(ConnectionKind.USB_PTP_REMOTE, "x")
        assertEquals(ConnectionPolicy.Decision.ALREADY_CONNECTED, ConnectionPolicy.onConnectRequest(connected, usbA, usbA))
        assertEquals(ConnectionPolicy.Decision.ALREADY_CONNECTING, ConnectionPolicy.onConnectRequest(connecting, usbA, usbA))
        // A different camera, or the same one after a failure/disconnect, connects.
        assertEquals(ConnectionPolicy.Decision.CONNECT, ConnectionPolicy.onConnectRequest(connected, usbA, usbB))
        assertEquals(ConnectionPolicy.Decision.CONNECT, ConnectionPolicy.onConnectRequest(connected, usbA, wifi))
        assertEquals(ConnectionPolicy.Decision.CONNECT, ConnectionPolicy.onConnectRequest(LinkState.Idle, usbA, usbA))
        assertEquals(ConnectionPolicy.Decision.CONNECT, ConnectionPolicy.onConnectRequest(LinkState.Failed(null, "t", "m"), usbA, usbA))
        // The reconnect loop itself must be able to connect.
        assertEquals(ConnectionPolicy.Decision.CONNECT,
            ConnectionPolicy.onConnectRequest(LinkState.Reconnecting(ConnectionKind.USB_PTP_REMOTE, 1, "lost"), usbA, usbA))
    }

    @Test fun reconnectBackoffIsExponentialAndCapped() {
        assertEquals(listOf(1000L, 2000L, 4000L, 8000L, 8000L, 8000L),
            (1..ConnectionPolicy.MAX_RECONNECT_ATTEMPTS).map { ConnectionPolicy.reconnectDelayMs(it) })
    }

    @Test fun reconnectOnlyWhenItCanSucceed() {
        assertFalse(ConnectionPolicy.shouldReconnect(userDisconnected = true, wifi, true))
        assertFalse(ConnectionPolicy.shouldReconnect(false, null, true))
        assertFalse("unplugged cable is not retried", ConnectionPolicy.shouldReconnect(false, usbA, usbDevicePresent = false))
        assertTrue(ConnectionPolicy.shouldReconnect(false, usbA, usbDevicePresent = true))
        assertTrue(ConnectionPolicy.shouldReconnect(false, wifi, usbDevicePresent = false))
    }

    @Test fun usbFailuresPointToTheCameraSetting() {
        val streaming = ConnectionPolicy.diagnose(ConnectionKind.USB_PTP_REMOTE, IllegalStateException(ConnectionPolicy.USB_STREAMING_MARKER))
        assertTrue(streaming.title.contains("USB Streaming"))
        val claim = ConnectionPolicy.diagnose(ConnectionKind.USB_PTP_REMOTE, PtpException("Could not claim the camera's USB interface."))
        assertTrue(claim.title.contains("Another app"))
        val notRemote = ConnectionPolicy.diagnose(ConnectionKind.USB_PTP_REMOTE, UnsupportedByCameraException("Camera is not in PC Remote mode"))
        assertTrue(notRemote.message.contains("USB Connection Mode"))
        assertTrue(notRemote.message.contains("Remote Shooting"))
        val timeout = ConnectionPolicy.diagnose(ConnectionKind.USB_PTP_REMOTE, PtpException("USB read timed out or failed"))
        assertTrue(timeout.message.contains("cable"))
    }

    @Test fun wifiFailuresPointToAccessAuthentication() {
        val rejected = ConnectionPolicy.diagnose(ConnectionKind.WIFI_PTP_IP, PtpException("Camera rejected the PTP/IP connection (reason 0x00000001)."))
        assertTrue(rejected.message.contains("Access Authen."))
        assertTrue(rejected.message.contains("pair once"))
        val refused = ConnectionPolicy.diagnose(ConnectionKind.WIFI_PTP_IP, ConnectException("Connection refused"))
        assertTrue(refused.title.contains("Remote shooting is off"))
        val unreachable = ConnectionPolicy.diagnose(ConnectionKind.WIFI_PTP_IP, SocketTimeoutException("connect timed out"))
        assertTrue(unreachable.title.contains("cannot be reached"))
        assertTrue(ConnectionPolicy.diagnose(ConnectionKind.WIFI_REMOTE_API, Exception("x")).message.contains("FX30"))
    }

    /** Found on the emulator with Wi-Fi switched off: the page said to check the camera. */
    @Test fun aPhoneWithoutWifiIsNamedAfterTheLastAttempt() {
        assertEquals(ConnectionPolicy.NO_WIFI, ConnectionPolicy.lostOverWifi("Lost contact with the camera", onWifi = false))
        assertTrue(ConnectionPolicy.lostOverWifi("Lost contact with the camera", onWifi = true).message.contains("6 times"))
    }

    @Test fun permissionsPerAndroidVersion() {
        assertTrue(ConnectionPermissions.usb(36).isEmpty())
        for (sdk in 29..32) assertTrue("no location question for a Wi-Fi search", ConnectionPermissions.wifi(sdk).isEmpty())
        assertEquals(listOf(ConnectionPermissions.NEARBY_WIFI), ConnectionPermissions.wifi(33))
        assertEquals(listOf(ConnectionPermissions.FINE_LOCATION), ConnectionPermissions.bluetooth(30))
        assertEquals(listOf(ConnectionPermissions.BT_SCAN, ConnectionPermissions.BT_CONNECT), ConnectionPermissions.bluetooth(31))
    }

    @Test fun modelsAreIdentifiedFromReportedNames() {
        assertEquals("FX30", CameraDatabase.find("ILME-FX30")?.name)
        assertEquals("α7 IV", CameraDatabase.find("ILCE-7M4")?.name)
        assertEquals(null, CameraDatabase.find("Some Other Camera"))
    }

    @Test fun usbModeLabelsUseCameraMenuNames() {
        assertTrue(ConnectionPolicy.modeLabel(UsbCameraMode.PC_REMOTE_OR_MTP).contains("Remote Shooting"))
        assertTrue(ConnectionPolicy.modeLabel(UsbCameraMode.MASS_STORAGE).contains("Mass Storage"))
    }
}
