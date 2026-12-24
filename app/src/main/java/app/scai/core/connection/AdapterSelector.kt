package app.scai.core.connection

import app.scai.core.camera.ConnectionKind
import app.scai.core.compat.AdapterDescriptor
import app.scai.core.compat.AdapterDescriptors
import app.scai.core.ptp.PtpDeviceInfo
import app.scai.core.ptp.PtpOp

/**
 * Chooses the adapter from what the device actually reports (Phase 05, M01). Pure, so the
 * decision is unit-tested without USB or Wi-Fi hardware. ConnectionManager owns the I/O.
 */
object AdapterSelector {
    sealed interface UsbStage1 {
        /** The device exposes a USB video interface: USB Streaming mode, no PTP control. */
        data object UsbStreaming : UsbStage1
        /** Open the PTP transport and read DeviceInfo. */
        data object ReadDeviceInfo : UsbStage1
    }

    fun usbStage1(hasVideoInterface: Boolean): UsbStage1 =
        if (hasVideoInterface) UsbStage1.UsbStreaming else UsbStage1.ReadDeviceInfo

    /** After GetDeviceInfo: Sony SDIO remote control when 0x9201 is listed, else card access. */
    fun usbStage2(info: PtpDeviceInfo): ConnectionKind = usbStage2(info.operations)

    fun usbStage2(operations: Set<Int>): ConnectionKind =
        if (PtpOp.SonySdioConnect in operations) ConnectionKind.USB_PTP_REMOTE else ConnectionKind.USB_MTP

    /** A discovered Wi-Fi camera: Remote API when an API endpoint was found, else PTP/IP. */
    fun wifi(remoteApiBase: String?): ConnectionKind =
        if (remoteApiBase != null) ConnectionKind.WIFI_REMOTE_API else ConnectionKind.WIFI_PTP_IP

    fun descriptor(kind: ConnectionKind): AdapterDescriptor = AdapterDescriptors.forKind(kind)
}
