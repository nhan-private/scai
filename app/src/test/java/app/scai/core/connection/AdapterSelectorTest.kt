package app.scai.core.connection

import app.scai.core.camera.ConnectionKind
import app.scai.core.ptp.PtpOp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Adapter choice from what the device reports. Pure: no USB or Wi-Fi involved. */
class AdapterSelectorTest {
    @Test fun videoInterfaceMeansUsbStreaming() {
        assertEquals(AdapterSelector.UsbStage1.UsbStreaming, AdapterSelector.usbStage1(hasVideoInterface = true))
        assertEquals(AdapterSelector.UsbStage1.ReadDeviceInfo, AdapterSelector.usbStage1(hasVideoInterface = false))
    }

    @Test fun sdioConnectSelectsSonyRemoteElseCardAccess() {
        assertEquals(ConnectionKind.USB_PTP_REMOTE, AdapterSelector.usbStage2(setOf(PtpOp.GetDeviceInfo, PtpOp.SonySdioConnect)))
        assertEquals(ConnectionKind.USB_MTP, AdapterSelector.usbStage2(setOf(PtpOp.GetDeviceInfo, PtpOp.GetObject)))
        assertEquals(ConnectionKind.USB_MTP, AdapterSelector.usbStage2(emptySet()))
    }

    @Test fun wifiFollowsDiscovery() {
        assertEquals(ConnectionKind.WIFI_REMOTE_API, AdapterSelector.wifi("http://192.168.122.1:8080/sony"))
        assertEquals(ConnectionKind.WIFI_PTP_IP, AdapterSelector.wifi(null))
    }

    @Test fun descriptorsMatchTheChosenKind() {
        assertEquals("sony-ptp", AdapterSelector.descriptor(ConnectionKind.USB_PTP_REMOTE).id)
        assertEquals("ptp-card", AdapterSelector.descriptor(ConnectionKind.USB_MTP).id)
        assertEquals("remote-api", AdapterSelector.descriptor(ConnectionKind.WIFI_REMOTE_API).id)
        assertEquals("uvc", AdapterSelector.descriptor(ConnectionKind.USB_STREAMING).id)
        assertEquals("ble-remote", AdapterSelector.descriptor(ConnectionKind.BLUETOOTH).id)
    }
}
